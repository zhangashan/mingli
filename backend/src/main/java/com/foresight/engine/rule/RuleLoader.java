package com.foresight.engine.rule;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.domain.Times;
import com.foresight.domain.Topic;
import com.foresight.dto.Citation;
import com.foresight.exception.RuleLoadException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;

public class RuleLoader {
    private static final Logger log = LoggerFactory.getLogger(RuleLoader.class);
    private static final Set<String> TYPES = Set.of("lookup", "composite", "heuristic");
    private static final Set<String> SCHOOLS = Set.of("ANY", "ZHENQUAN_GUANSHA", "DITIAN_SHISHANG");
    private static final Set<String> GENDERS = Set.of("ANY", "MALE", "FEMALE");
    private static final Set<String> STATUS = Set.of("draft", "reviewed", "verified");
    private static final Set<String> POLARITY = Set.of("POSITIVE", "NEUTRAL", "NEGATIVE", "CAUTION");
    private static final Set<String> LEVELS = Set.of("GOOD", "FAIR", "MIXED", "CAUTION");
    public static final Set<String> PHASE2_BOOKS = Set.of("原注滴天髓", "子平真诠评注", "滴天髓阐微", "渊海子平");
    public static final String SANMING_BOOK = "《三命通会》";
    public static final Set<String> BOOKS = Set.of("原注滴天髓", "子平真诠评注", "滴天髓阐微", "渊海子平", SANMING_BOOK);
    private static final Set<String> INTEGRATIONS = Set.of(Rule.ENHANCE, Rule.INDEPENDENT);

    public record RuleSet(String version, List<Rule> rules, JsonNode templates, LocalDateTime loadedAt) {}

    private final ObjectMapper om = new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    private final String base;
    private final boolean loadDraft;
    private final boolean verifySources;
    /** 引文源文件目录。 */
    private final String sourceBase;

    public RuleLoader(String base, boolean loadDraft, boolean verifySources) {
        this(base, dir(base) + "sources/", loadDraft, verifySources);
    }

    /** sourceBase 为独立的引文源文件目录，例如 classpath:rules/sanming/sources/。 */
    public RuleLoader(String base, String sourceBase, boolean loadDraft, boolean verifySources) {
        this.base = dir(base);
        this.sourceBase = dir(sourceBase);
        this.loadDraft = loadDraft;
        this.verifySources = verifySources;
    }

    private static String dir(String s) { return s.endsWith("/") ? s : s + "/"; }

    public JsonNode tree(String rel) {
        try { return om.readTree(bytes(rel)); }
        catch (IOException e) { throw fail("规则库解析失败 " + rel + ": " + e.getMessage()); }
    }

    private byte[] bytes(String rel) {
        return bytes(base, rel);
    }

    private static byte[] bytes(String root, String rel) {
        Resource r = new DefaultResourceLoader().getResource(root + rel);
        if (!r.exists()) throw fail("规则文件不存在: " + rel);
        try (InputStream in = r.getInputStream()) { return in.readAllBytes(); }
        catch (IOException e) { throw fail("无法读取 " + rel + ": " + e.getMessage()); }
    }

    private static RuleLoadException fail(String msg) {
        log.error("规则库校验失败: {}", msg);
        return new RuleLoadException(msg);
    }

    public RuleSet load() { return load(true); }

    /** 去掉命中内容红线的规则。 */
    public static List<Rule> publishable(com.foresight.output.ContentRedline redline, List<Rule> rules) {
        return rules.stream().filter(r -> {
            Rule.Then t = r.then();
            List<String> s = com.foresight.output.ContentRedline.texts(r.citations(), t.title(), t.textTemplate(), t.plainTextTemplate());
            if (t.tags() != null) s.addAll(t.tags());
            return !redline.withhold(r.id(), s);
        }).toList();
    }

    /** redact 为 false 时返回未过滤的全集，供调用方先校验再过滤。 */
    public RuleSet load(boolean redact) {
        try {
            JsonNode manifest = om.readTree(bytes("manifest.json"));
            String version = manifest.path("ruleSetVersion").asText("");
            if (version.isBlank()) throw fail("manifest.json 缺少 ruleSetVersion");
            if (!manifest.path("files").isArray()) throw fail("manifest.json 缺少 files");
            Map<String, List<String>> sources = new HashMap<>();
            if (verifySources) {
                manifest.path("sources").fields().forEachRemaining(e -> {
                    // phase2：{书名: 文件名}；《三命通会》：{文件名: {role, origin, volumes}}
                    String file = e.getValue().isObject() ? e.getKey() : e.getValue().asText();
                    String text = new String(bytes(sourceBase, file), StandardCharsets.UTF_8);
                    sources.put(e.getKey(), Arrays.asList(text.split("\\r?\\n", -1)));
                });
            }
            List<Rule> all = new ArrayList<>();
            Set<String> ids = new HashSet<>();
            for (JsonNode file : manifest.get("files")) {
                List<Rule> rules;
                try { rules = om.readValue(bytes(file.asText()), new TypeReference<List<Rule>>() {}); }
                catch (IOException e) { throw fail("规则文件格式错误 " + file.asText() + ": " + e.getMessage()); }
                for (Rule r : rules) {
                    try { validate(r, sources); } catch (NullPointerException e) { throw fail("规则 " + (r == null ? "?" : r.id()) + " 缺少必填字段"); }
                    if (!ids.add(r.id())) throw fail("规则 id 重复: " + r.id());
                    all.add(r);
                }
            }
            for (Rule r : all) for (String o : r.overrideIds()) if (!ids.contains(o)) throw fail("规则 " + r.id() + " 的 overrides 指向不存在的规则 " + o);
            List<Rule> active = all.stream().filter(r -> loadDraft || !r.status().equals("draft"))
                    .sorted(Comparator.comparing(Rule::priority).reversed()).toList();
            if (redact) active = publishable(com.foresight.output.ContentRedline.of("bazi"), active);
            Resource tpl = new DefaultResourceLoader().getResource(base + "templates/summary.json");
            JsonNode templates = tpl.exists() ? om.readTree(bytes("templates/summary.json")) : om.createObjectNode();
            int citations = active.stream().mapToInt(r -> r.citations().size()).sum();
            log.info("Loaded {} rules with {} citations (version {})", active.size(), citations, version);
            return new RuleSet(version, active, templates, Times.now());
        } catch (IOException e) {
            throw fail("规则库解析失败: " + e.getMessage());
        }
    }

    private void validate(Rule r, Map<String, List<String>> sources) {
        if (r == null || blank(r.id())) throw fail("存在缺少 id 的规则");
        String id = r.id();
        if (r.citations() == null || r.citations().isEmpty()) throw fail("规则 " + id + " 缺少 citations");
        for (Citation c : r.citations()) {
            if (c == null || blank(c.book()) || blank(c.chapter()) || blank(c.quote()) || c.lineStart() == null || c.lineEnd() == null)
                throw fail("规则 " + id + " 的 citation 字段不完整");
            if (!BOOKS.contains(c.book())) throw fail("规则 " + id + " 的书名无效: " + c.book());
            if (c.lineStart() < 1 || c.lineEnd() < c.lineStart()) throw fail("规则 " + id + " 的行号无效");
            if (verifySources) {
                String key = blank(c.source()) ? c.book() : c.source();
                List<String> src = sources.get(key);
                if (src == null) throw fail("规则 " + id + " 找不到原文 " + key);
                if (c.lineEnd() > src.size()) throw fail("规则 " + id + " 的行号超出原文");
                String text = String.join("\n", src.subList(c.lineStart() - 1, c.lineEnd()));
                if (!text.contains(c.quote())) throw fail("规则 " + id + " 的 quote 与原文第 " + c.lineStart() + " 行不一致");
            }
        }
        if (blank(r.name()) || blank(r.category())) throw fail("规则 " + id + " 缺少 name/category");
        if (r.topics() == null || r.topics().isEmpty()) throw fail("规则 " + id + " 缺少 topics");
        for (String t : r.topics()) {
            if (Arrays.stream(Topic.values()).noneMatch(x -> x.name().equals(t))) throw fail("规则 " + id + " 的 topic 无效: " + t);
        }
        if (r.integration() != null && !INTEGRATIONS.contains(r.integration())) throw fail("规则 " + id + " 的 integration 无效: " + r.integration());
        if (!TYPES.contains(r.ruleType())) throw fail("规则 " + id + " 的 ruleType 无效");
        if (!SCHOOLS.contains(r.school())) throw fail("规则 " + id + " 的 school 无效");
        if (!GENDERS.contains(r.gender())) throw fail("规则 " + id + " 的 gender 无效");
        if (!STATUS.contains(r.status())) throw fail("规则 " + id + " 的 status 无效");
        if (r.priority() == null || r.priority() < 0 || r.priority() > 100) throw fail("规则 " + id + " 的 priority 无效");
        try { ConditionEvaluator.validate(r.when(), id); }
        catch (IllegalArgumentException e) { throw fail("规则 " + id + " 的条件无效: " + e.getMessage()); }
        Rule.Then th = r.then();
        if (th == null || blank(th.title()) || blank(th.textTemplate()) || blank(th.section()) || th.score() == null)
            throw fail("规则 " + id + " 的 then 字段不完整");
        if (!POLARITY.contains(th.polarity())) throw fail("规则 " + id + " 的 polarity 无效");
        if (th.level() != null && !LEVELS.contains(th.level())) throw fail("规则 " + id + " 的 level 无效");
    }

    private static boolean blank(String s) { return s == null || s.isBlank(); }
}

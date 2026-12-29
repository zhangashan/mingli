package com.foresight.engine.hepan;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.dto.Citation;
import com.foresight.engine.qiongtong.QtRuleSet;
import com.foresight.engine.qiongtong.TiaoHouEngine;
import com.foresight.engine.rule.Rule;
import com.foresight.exception.RuleLoadException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 合盘模板与引文映射。引文只按规则 id 从已加载的古籍规则库中取，excerpt 必须是该规则某条引文的原文片段。
 * 取不到依据的条目不进入映射，引擎据此只输出事实。
 */
public final class HepanRules {
    private static final Logger log = LoggerFactory.getLogger(HepanRules.class);
    private static final Pattern PH = Pattern.compile("\\{([^}]*)}");

    public record Config(String version, Map<String, String> texts, List<Entry> rules) {}
    public record Entry(String key, List<Ref> refs, String conclusion, String plainText) {}
    public record Ref(String ruleId, String excerpt) {}
    public record Redline(List<String> words, List<String> patterns) {}
    public record Basis(List<String> ruleIds, List<Citation> citations, String conclusion, String plainText) {}

    private final Config config;
    private final Redline redline;
    private final List<Pattern> redlinePatterns;
    private final Map<String, Basis> basis = new LinkedHashMap<>();
    private final List<String> unresolved = new ArrayList<>();

    public HepanRules(Collection<Rule> library) {
        config = read("hepan-rules.json", Config.class);
        redline = read("redline.json", Redline.class);
        redlinePatterns = redline.patterns().stream().map(Pattern::compile).toList();
        Set<String> wanted = new HashSet<>();
        config.rules().forEach(e -> e.refs().forEach(r -> wanted.add(r.ruleId())));
        Map<String, Rule> index = new HashMap<>();
        for (Rule r : library) if (wanted.contains(r.id())) index.put(r.id(), r);
        for (Entry e : config.rules()) {
            Basis b = resolve(e, index);
            if (b == null) unresolved.add(e.key());
            else basis.put(e.key(), b);
        }
        if (!unresolved.isEmpty()) log.warn("合盘条目缺少可用引文，降级为仅列事实: {}", unresolved);
    }

    private static <T> T read(String name, Class<T> type) {
        try (InputStream in = HepanRules.class.getResourceAsStream("/rules/hepan/" + name)) {
            if (in == null) throw new RuleLoadException("缺少合盘配置 " + name);
            return new ObjectMapper().readValue(in, type);
        } catch (IOException e) {
            throw new RuleLoadException("合盘配置解析失败 " + name + ": " + e.getMessage());
        }
    }

    private Basis resolve(Entry e, Map<String, Rule> index) {
        if (e.refs().isEmpty() || violation(e.conclusion()) != null || violation(e.plainText()) != null) return null;
        List<String> ids = new ArrayList<>();
        List<Citation> cites = new ArrayList<>();
        for (Ref ref : e.refs()) {
            Rule r = index.get(ref.ruleId());
            if (r == null || r.citations() == null) return null;
            if (r.gender() != null && !"ANY".equals(r.gender())) return null;
            Citation c = r.citations().stream().filter(x -> x.quote() != null && x.quote().contains(ref.excerpt())).findFirst().orElse(null);
            if (c == null) return null;
            Citation cut = new Citation(c.book(), c.chapter(), c.lineStart(), c.lineEnd(), ref.excerpt(), c.note(), c.source(), c.volume());
            if (!clean(cut)) return null;
            if (!ids.contains(r.id())) ids.add(r.id());
            cites.add(cut);
        }
        return new Basis(List.copyOf(ids), List.copyOf(cites), e.conclusion(), e.plainText());
    }

    /** 调候依据直接取穷通调候总表；没有干净引文时返回 null。 */
    public Basis tiaoHou(QtRuleSet.Cell cell, String conclusion) {
        String plain = TiaoHouEngine.fill(cell.corePrinciple().plain(), cell, null);
        if (violation(plain) != null) return null;
        List<Citation> cites = cell.citations().stream().filter(this::clean).limit(1).toList();
        if (cites.isEmpty()) return null;
        return new Basis(List.of("QT-MATRIX-" + com.foresight.engine.qiongtong.QtTables.cellCode(cell.dayStem(), cell.monthBranch())),
                cites, conclusion, plain);
    }

    private boolean clean(Citation c) {
        return c.quote() != null && !c.quote().isBlank() && violation(c.quote()) == null
                && violation(c.chapter()) == null && violation(c.note()) == null && violation(c.book()) == null;
    }

    /** 命中红线时返回命中的词，否则 null。 */
    public String violation(String s) {
        if (s == null) return null;
        for (String w : redline.words()) if (s.contains(w)) return w;
        for (Pattern p : redlinePatterns) {
            Matcher m = p.matcher(s);
            if (m.find()) return m.group();
        }
        return null;
    }

    public String version() { return config.version(); }
    public Config config() { return config; }
    public Map<String, Basis> all() { return Collections.unmodifiableMap(basis); }
    public List<String> unresolved() { return List.copyOf(unresolved); }
    public Basis basis(String key) { return basis.get(key); }

    public String text(String key) {
        String t = config.texts().get(key);
        if (t == null) throw new IllegalStateException("缺少合盘文案 " + key);
        return t;
    }

    public String text(String key, Map<String, String> vars) { return fill(text(key), vars); }

    public static String fill(String template, Map<String, String> vars) {
        Matcher m = PH.matcher(template);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String v = vars.get(m.group(1));
            if (v == null) throw new IllegalStateException("合盘模板缺少变量 " + m.group(1));
            m.appendReplacement(sb, Matcher.quoteReplacement(v));
        }
        m.appendTail(sb);
        return sb.toString();
    }
}

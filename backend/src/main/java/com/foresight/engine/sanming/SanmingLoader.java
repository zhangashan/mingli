package com.foresight.engine.sanming;

import com.fasterxml.jackson.databind.JsonNode;
import com.foresight.dto.Citation;
import com.foresight.engine.feature.SanmingFeatures;
import com.foresight.engine.rule.Rule;
import com.foresight.engine.rule.RuleLoader;
import com.foresight.exception.RuleLoadException;

import java.util.*;

/** 加载《三命通会》规则库：{root}rules/manifest.json 与 {root}sources/，复用 RuleLoader 做通用校验与原文逐字比对。 */
public class SanmingLoader {
    public static final String DEFAULT_LOCATION = "classpath:rules/sanming/";
    private static final Set<String> VOLUMES = Set.of("卷一", "卷二", "卷三", "卷四", "卷五", "卷六", "卷七", "卷八", "卷九", "卷十", "卷十一", "卷十二");
    private static final List<String> MODULES = List.of(SanmingRuleSet.DAY_HOUR, SanmingRuleSet.NAYIN, SanmingRuleSet.SPECIAL, SanmingRuleSet.TOPICS);

    private final String root;

    public SanmingLoader(String root) { this.root = root.endsWith("/") ? root : root + "/"; }

    private static RuleLoadException fail(String msg) { return new RuleLoadException("《三命通会》规则库校验失败: " + msg); }

    public SanmingRuleSet load() {
        try {
            RuleLoader loader = new RuleLoader(root + "rules/", root + "sources/", true, true);
            JsonNode man = loader.tree("manifest.json");
            if (!man.path("sources").isObject() || man.path("sources").isEmpty()) throw fail("manifest.json 缺少 sources");
            man.path("sources").fields().forEachRemaining(e -> {
                if (!e.getValue().isObject()) throw fail("manifest.json sources 格式无效");
            });
            if (!man.path("modules").isArray()) throw fail("manifest.json 缺少 modules");
            Map<String, SanmingFeatures.Nayin> nayin = SanmingFeatures.parseNayin(loader.tree(man.at("/tables/nayin").asText("tables/nayin.json")));
            if (!nayin.equals(SanmingFeatures.nayinTable())) throw fail("纳音对照表与特征引擎不一致");

            RuleLoader.RuleSet set = loader.load(false);
            List<Rule> shown = RuleLoader.publishable(com.foresight.output.ContentRedline.of("sanming"), set.rules());
            if (man.path("totalRules").asInt(-1) != set.rules().size()) throw fail("规则总数与 manifest.totalRules 不符");

            Map<String, Integer> counts = new HashMap<>();
            Set<String> ids = new HashSet<>();
            for (Rule r : set.rules()) {
                validate(r);
                ids.add(r.id());
                counts.merge(r.module(), 1, Integer::sum);
            }
            List<SanmingRuleSet.ModuleMeta> metas = new ArrayList<>();
            for (JsonNode m : man.get("modules")) {
                String key = m.path("module").asText();
                int n = counts.getOrDefault(key, 0);
                if (!MODULES.contains(key) || metas.stream().anyMatch(x -> x.module().equals(key))) throw fail("模块无效: " + key);
                if (m.path("ruleCount").asInt(-1) != n) throw fail("模块 " + key + " 规则数与 manifest 不符");
                if (m.path("title").asText("").isBlank() || m.path("productForm").asText("").isBlank()) throw fail("模块 " + key + " 缺少 title/productForm");
                if (!integrationOf(key).equals(m.path("integration").asText())) throw fail("模块 " + key + " 的 integration 无效");
                metas.add(new SanmingRuleSet.ModuleMeta(key, m.get("title").asText(), integrationOf(key), m.get("productForm").asText(),
                        (int) shown.stream().filter(r -> key.equals(r.module())).count()));
            }
            if (metas.size() != MODULES.size()) throw fail("manifest.json 模块不全");

            Map<String, List<String>> syn = new HashMap<>();
            new RuleLoader(root, true, true).tree("synonyms.json").path("synonyms").fields().forEachRemaining(e -> {
                if (!ids.contains(e.getKey())) throw fail("synonyms.json 引用未知规则 " + e.getKey());
                List<String> l = new ArrayList<>();
                e.getValue().forEach(x -> l.add(x.asText()));
                syn.put(e.getKey(), List.copyOf(l));
            });
            return new SanmingRuleSet(set.version(), set.loadedAt(), metas, shown, nayin, syn);
        } catch (RuleLoadException e) {
            if (e.getMessage().startsWith("《三命通会》")) throw e;
            throw fail(e.getMessage());
        }
    }

    private static String integrationOf(String module) {
        return SanmingRuleSet.TOPICS.equals(module) ? Rule.ENHANCE : Rule.INDEPENDENT;
    }

    private static void validate(Rule r) {
        String id = r.id();
        if (r.module() == null || !MODULES.contains(r.module())) throw fail("规则 " + id + " 的 module 无效");
        if (!r.category().startsWith(r.module() + ".")) throw fail("规则 " + id + " 的 category 与 module 不一致");
        if (!integrationOf(r.module()).equals(r.integration())) throw fail("规则 " + id + " 的 integration 无效");
        if (r.then().level() == null) throw fail("规则 " + id + " 缺少 level");
        if (!("sanming_" + r.module()).equals(r.then().section())) throw fail("规则 " + id + " 的 section 无效");
        if (r.module().equals(SanmingRuleSet.DAY_HOUR) && !SanmingEngine.LAYERS.containsKey(r.category().substring("day_hour.".length())))
            throw fail("规则 " + id + " 的日时断层级无效");
        for (Citation c : r.citations()) {
            if (!RuleLoader.SANMING_BOOK.equals(c.book())) throw fail("规则 " + id + " 的书名无效");
            if (c.source() == null || c.source().isBlank()) throw fail("规则 " + id + " 缺少 citation.source");
            if (c.volume() == null || !VOLUMES.contains(c.volume())) throw fail("规则 " + id + " 的卷次无效");
        }
    }
}

package com.foresight.engine.liuyao;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.dto.Liuyao.*;
import com.foresight.engine.liuyao.LiuyaoRuleSet.Rule;
import org.junit.jupiter.api.Test;

import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.foresight.engine.liuyao.LiuyaoEngineTest.*;
import static org.junit.jupiter.api.Assertions.*;

class LiuyaoAnonymizerTest {
    static final Path ROOT = Path.of("src/main/resources/rules/liuyao");
    static final JsonNode CFG = read();
    static final String BOOK = CFG.get("titleMask").asText(), WHO = CFG.get("personMask").asText();
    static final Set<String> WORDS = new LinkedHashSet<>(), QUOTED = new LinkedHashSet<>(), KEPT = new HashSet<>();
    static final Map<Character, List<String>> FIRST = new HashMap<>();
    static final Pattern ENUM = Pattern.compile("[A-Z_]+");
    static {
        for (JsonNode t : CFG.get("titles")) { t.get("keywords").forEach(k -> WORDS.add(k.asText())); t.get("quotedOnly").forEach(k -> QUOTED.add(k.asText())); }
        for (JsonNode p : CFG.get("persons")) { WORDS.add(p.get("name").asText()); p.get("aliases").forEach(k -> WORDS.add(k.asText())); }
        CFG.at("/liuyao/keptTitles").forEach(k -> KEPT.add(k.asText()));
        for (String w : WORDS) FIRST.computeIfAbsent(w.charAt(0), c -> new ArrayList<>()).add(w);
    }
    static JsonNode read() {
        try { return new ObjectMapper().readTree(ROOT.resolveSibling("anonymize.json").toFile()); }
        catch (Exception e) { throw new IllegalStateException(e); }
    }
    static final Set<String> CLASSIC_IDS = SET.rules.stream().filter(Rule::classic).map(Rule::id).collect(Collectors.toSet());

    /** 独立于替换实现的扫描器。 */
    static final class Scan {
        final List<String> hits = new ArrayList<>();
        final Set<String> fields = new HashSet<>(), checked = new HashSet<>();
        void scan(Object o) { one(OM.valueToTree(o), "", false); }
        private void one(JsonNode n, String key, boolean classic) {
            if (n.isArray()) { n.forEach(x -> one(x, key, classic)); return; }
            if (n.isObject()) {
                boolean c = classic || CLASSIC_IDS.contains(n.path("ruleId").asText());
                n.properties().forEach(e -> { check("(key)", e.getKey(), c); one(e.getValue(), e.getKey(), c); });
                return;
            }
            if (n.isTextual()) { fields.add(key); check(key, n.asText(), classic); }
        }
        private void check(String key, String v, boolean classic) {
            if (!checked.add(key + '\0' + classic + v)) return;
            for (int i = 0; i < v.length(); i++) {
                List<String> c = FIRST.get(v.charAt(i));
                if (c != null) for (String w : c) if (v.startsWith(w, i)) hits.add(key + ": " + w);
            }
            if (v.indexOf('《') >= 0 || v.indexOf('〈') >= 0)
                for (String q : QUOTED) if (v.contains("《" + q + "》") || v.contains("〈" + q + "〉")) hits.add(key + ": 《" + q + "》");
            boolean prov = key.equals("book") || key.equals("sourceFile") || (key.equals("source") && !ENUM.matcher(v).matches());
            if (prov) {
                String s = v.startsWith("《") && v.endsWith("》") ? v.substring(1, v.length() - 1) : v;
                if (!s.equals(BOOK) && !KEPT.contains(s) && !(key.equals("sourceFile") && s.equals("六爻古籍合集"))) hits.add(key + " 出处未匿名: " + v);
            }
            if (!(classic && key.equals("quote")) && (v.contains("占卜") || v.contains("算命"))) hits.add(key + " 用词: " + v);
        }
        void done(String... need) {
            assertEquals(List.of(), hits);
            for (String f : need) assertTrue(fields.contains(f), "未覆盖字段 " + f);
        }
    }

    @Test
    void configCoversEverySource() throws Exception {
        Set<String> listed = new HashSet<>();
        CFG.at("/liuyao/keptFiles").forEach(f -> listed.add(f.asText()));
        CFG.get("titles").forEach(t -> t.get("files").forEach(f -> listed.add(f.asText())));
        try (Stream<Path> s = Files.walk(ROOT.resolve("sources"))) {
            for (Path p : s.filter(Files::isRegularFile).toList()) {
                String f = ROOT.resolve("sources").relativize(p).toString().replace('\\', '/');
                assertTrue(listed.contains(f), "名单未覆盖 " + f);
                if (!Anonymizer.INSTANCE.keptFiles.contains(f)) assertEquals("《" + BOOK + "》", Anonymizer.INSTANCE.source(LiuyaoLoader.title(f)), f);
            }
        }
        for (String w : WORDS) assertTrue(KEPT.stream().noneMatch(k -> k.contains(w)), w);
    }

    @Test
    void scannerCatchesLeaks() {
        Scan s = new Scan();
        s.scan(Map.of("note", "李洪成说", "text", "见《爻位取象》", "source", "《某书》"));
        assertEquals(3, s.hits.size());
    }

    @Test
    void replacement() {
        Anonymizer a = Anonymizer.INSTANCE;
        assertEquals(WHO + "体系", a.text("朱辰彬体系"));
        assertEquals(WHO + "的书", a.text("邵大师的书"));
        // 保留词更长时不拆开比对
        assertEquals("卜筮正宗", a.text("卜筮正宗"));
        // 长词优先：整体按书名替换，不留下「中级班」等残片
        assertEquals(BOOK + "载", a.text("大宗易六爻中级班（顽石版）李洪成载"));
        assertEquals("见《" + BOOK + "》与《增删卜易》", a.text("见《〈易隐〉高层断法破解》与《增删卜易》"));
        assertEquals("见《" + BOOK + "》，爻位取象与文艺", a.text("见《爻位取象》，爻位取象与文艺"));
        assertEquals("《增删卜易》野鹤老人、李文辉；王洪绪、刘伯温、京房、邵雍", a.text("《增删卜易》野鹤老人、李文辉；王洪绪、刘伯温、京房、邵雍"));
        String jia = WHO + "（甲）", yi = WHO + "（乙）", bing = WHO + "（丙）";
        assertEquals(WHO + "说，" + WHO + "又说", a.text("吕文艺说，吕氏又说"));
        assertEquals(jia + "与" + yi + "不同，" + bing + "同" + jia + "，" + yi + "不从",
                a.text("王炳中与吕文艺不同，李洪成同王炳中，吕氏不从"));
        assertEquals("占断与推演", a.text("占卜与算命"));
        assertEquals("占断与推演", a.quote("占卜与算命", false));
        assertEquals("古之占卜、算命", a.quote("古之占卜、算命", true));
    }

    @Test
    void internalDataUnchanged() {
        Rule r = SET.rules.stream().filter(x -> "吕文艺".equals(x.x() == null ? null : x.x().lineage())).findFirst().orElseThrow();
        assertTrue(r.sourceFile().contains("吕文艺"));
        assertEquals("六爻预测学理论全集", r.x().book());
        assertEquals(WHO, r.view(List.of()).lineage());
        assertTrue(SET.reference.dizhi().toString().contains(".txt"));
        assertTrue(SET.conflicts.get(0).note().contains("李洪成"));
    }

    @Test
    void relatedTitles() {
        Map<String, String> titles = new HashMap<>();
        for (Rule r : SET.rules) titles.put(r.id(), r.view(List.of()).title());
        for (JsonNode g : List.of(E.reference().guashen(), E.reference().numbers()))
            g.get("rules").forEach(x -> titles.put(x.get("id").asText(), x.get("title").asText()));
        int n = 0;
        for (Rule r : SET.rules) {
            Conclusion c = r.view(List.of());
            assertEquals(r.id(), c.ruleId());
            if (r.x() == null) { assertNull(c.relatedTo()); assertNull(c.relatedTitles()); continue; }
            assertEquals(r.x().relatedTo(), c.relatedTo());
            assertEquals(c.relatedTo().stream().map(titles::get).toList(), c.relatedTitles());
            n += c.relatedTitles().size();
        }
        assertEquals(821, n);
        for (SystemConflict c : E.reference().conflicts()) assertEquals(c.ruleIds().stream().map(titles::get).toList(), c.ruleTitles());
        assertTrue(E.reference().conflicts().get(0).note().startsWith(WHO + "（甲）"));
        assertTrue(E.reference().conflicts().get(0).note().contains(WHO + "（丙）"));
    }

    @Test
    void allRulesClean() {
        assertEquals(1738, SET.rules.size());
        Scan s = new Scan();
        for (Rule r : SET.rules) s.scan(r.view(List.of(1)));
        SET.xiang.values().forEach(x -> s.scan(x.view(1)));
        s.done("title", "text", "plainText", "source", "quote", "school", "schoolLabel", "condition", "book", "chapter",
                "lineage", "note", "conflicts", "relatedTitles", "timing", "timingRule");
    }

    /** when 的 summary 与 scenario 以 condition 字段输出。 */
    @Test
    void whenSummaryAndScenarioCovered() throws Exception {
        Map<String, Rule> byId = SET.rules.stream().collect(Collectors.toMap(Rule::id, r -> r));
        Map<String, Integer> seen = new HashMap<>();
        Scan s = new Scan();
        for (var mod : LiuyaoLoader.MODULES.values()) {
            for (JsonNode r : OM.readTree(ROOT.resolve("rules/" + mod.getKey()).toFile()).get("rules")) {
                if (com.foresight.output.ContentRedline.of("liuyao").registered().containsKey(r.get("id").asText())) continue;
                Rule x = byId.get(r.get("id").asText());
                String out = x.view(List.of()).condition();
                for (String k : List.of("summary", "scenario")) {
                    String raw = r.path("when").path(k).asText("");
                    if (raw.isEmpty() || x.descriptive() == null || !x.descriptive().contains(raw)) continue;
                    seen.merge(k, 1, Integer::sum);
                    if (!x.classic() && LiuyaoRuleSet.REWRITTEN_DESC.containsKey(x.descriptive())) assertEquals(Anonymizer.INSTANCE.text(LiuyaoRuleSet.REWRITTEN_DESC.get(x.descriptive())), out, x.id());
                    else assertTrue(out.contains(x.classic() ? Anonymizer.INSTANCE.text(raw) : Anonymizer.INSTANCE.modern(raw)), x.id());
                    s.scan(Map.of(k, out));
                }
            }
        }
        assertTrue(seen.getOrDefault("summary", 0) > 900 && seen.getOrDefault("scenario", 0) > 100, seen.toString());
        s.done("summary", "scenario");
        // 用含名单的合成文案确认同一出口确实替换
        for (Rule r : List.of(SET.rules.get(0), SET.rules.get(1000))) {
            Rule probe = new Rule(r.id(), r.module(), r.category(), r.section(), r.topic(), r.title(), r.level(), r.sourceLevel(),
                    r.text(), r.plain(), r.source(), r.sourceFile(), r.quote(), r.when(), "研习《笑傲千年六爻》时曲炜、李洪成",
                    r.side(), r.order(), r.timing(), r.timingRule(), r.x(), null);
            Map<String, String> t = new HashMap<>();
            if (r.x() != null) r.x().relatedTo().forEach(id -> t.put(id, "题"));
            assertEquals("研习《" + BOOK + "》时" + WHO + "（甲）、" + WHO + "（乙）", probe.published(t).view(List.of()).condition());
        }
        JsonNode ref = OM.readTree("{\"when\":{\"summary\":\"张鼎\",\"scenario\":\"《六爻详真》\"},\"schoolName\":\"朱辰彬体系\",\"schoolLabel\":\"李鹏\",\"sourceFile\":\"第一批/a.txt\"}");
        JsonNode out = Anonymizer.INSTANCE.tree(ref);
        assertEquals(WHO, out.at("/when/summary").asText());
        assertEquals("《" + BOOK + "》", out.at("/when/scenario").asText());
        assertEquals(BOOK, out.get("sourceFile").asText());
        assertEquals("第一批/a.txt", ref.get("sourceFile").asText());
        Scan t = new Scan();
        t.scan(out);
        t.done("summary", "scenario", "schoolName", "schoolLabel", "sourceFile");
    }

    @Test
    void metaClean() {
        Scan s = new Scan();
        s.scan(E.reference());
        s.scan(E.version());
        s.scan(E.topics());
        s.done("sourceFile", "source", "quote", "literatureNote", "summary", "point", "note", "ruleTitles",
                "condition", "schoolLabel", "description", "notes", "keywords");
        assertFalse(E.reference().methodNotes().isEmpty());
    }

    @Test
    void divineClean() {
        Scan s = new Scan();
        int n = 0, day = 1;
        for (Method m : Method.values()) for (TopicInfo t : E.topics()) for (School sc : School.values()) {
            Map<String, Object> q = m("method", m, "topic", t.code(), "school", sc, "datetime", "2026-0" + (1 + n % 9) + "-1" + (n / 9 % 10) + "T0" + (n % 10) + ":30");
            switch (m) {
                case COIN -> q.put("coins", List.of(7 + day % 3, 6, 8, 9 - n % 2, 7, 6 + n % 4));
                case NUMBER -> { q.put("num1", 10 + n); q.put("num2", 3 + n * 7); }
                case MANUAL -> { q.put("hexagramKey", "H" + String.format("%02d", 1 + n % 64)); q.put("movingLines", List.of(1 + n % 6, 1 + (n + 3) % 6)); }
                default -> {}
            }
            day++;
            DivineResult r = E.divine(OM.convertValue(q, DivineRequest.class), NOW);
            assertEquals(sc, r.school());
            assertEquals(sc == School.ZHU_CHENBIN ? WHO + "体系" : "通行口径", r.schoolName());
            r.sections().alternatives().forEach(c -> assertFalse(c.schoolLabel().isBlank()));
            s.scan(r);
            n++;
        }
        assertEquals(120, n);
        s.done("schoolName", "schoolLabel", "castingNotes", "condition", "source", "book", "lineage", "relatedTitles", "disclaimer");
        assertEquals("ZHU_CHENBIN", School.ZHU_CHENBIN.name());
    }
}

package com.foresight.engine.meihua;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.dto.Cezi;
import com.foresight.dto.Citation;
import com.foresight.exception.RuleLoadException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 《梅花易数》人卷测字规则库：三份整理稿、集成配置与字形表。加载时校验编号、页码、出处与红线。 */
public final class CeziRuleSet {
    public static final String SOURCE = "《梅花易数》（邵雍）";
    static final String CORE = "rules/core/ren_cezi_core.json", DICT = "rules/dict/ren_cezi_dict.json",
            PRACTICE = "rules/practice/ren_cezi_practice.json", CONFIG = "rules/cezi/cezi_integration.json",
            GLYPHS = "chars/glyphs.tsv";
    static final int N_CORE = 241, N_DICT = 308, N_PRACTICE = 101, COLUMNS = 11;

    /** 对外输出不得出现的内容。 */
    static final Pattern RED_LINE = Pattern.compile(String.join("|",
            "神煞", "煞", "天乙", "[驿驛][马馬]", "[马馬]星", "[禄祿]神", "[贵貴]神", "喜神", "凶神", "空亡", "[华華][盖蓋]", "咸池", "孤辰", "寡宿",
            "夭", "死亡", "必死", "死期", "早死", "身亡", "病死", "[寿壽]", "[丧喪]", "孝服",
            "淫", "娼", "[贱賤]", "妾", "偏室", "[克剋]夫", "妨夫", "[伤傷][妻子]", "刑妻", "刑克", "六害",
            "牢[狱獄]", "杖[责責]", "股票", "彩票", "[赌賭]博", "六壬", "符咒", "男喜", "胎[儿兒]", "[编編]者按"));

    record Rule(String id, String category, String label, String title, String level, String plain, boolean evaluable,
                MeihuaCondition when, Set<String> paths, JsonNode output, JsonNode data, List<Citation> citations) {
        Cezi.Entry view(String glyph, String basis) {
            return new Cezi.Entry(id, glyph, title, level, label, basis, plain, citations);
        }
        String str(String k) { return data.path(k).asText(""); }
    }

    record Topic(String code, String title, Set<String> categories, String core, List<String> notes, boolean health) {}
    record Choice(String code, String label, String kind, List<String> tags, List<String> forms, List<String> defects, List<String> features) {}
    record Match(List<String> any, List<String> all) {
        /** 命中的特征；未命中返回空表。 */
        List<String> hit(Set<String> f) {
            if (!all.isEmpty()) return f.containsAll(all) ? all : List.of();
            return any.stream().filter(f::contains).toList();
        }
    }
    record Form(Set<String> components, Rule rule) {}
    record Shape(String ch, String radical, String traditional, String structure, String flags, List<String> parts,
                 Set<String> components, String top, String bottom, int[] columns) {}

    private static final Logger log = LoggerFactory.getLogger(CeziRuleSet.class);
    private static final int[][] CORE_PAGES = {{2, 15}, {23, 31}, {52, 60}}, DICT_PAGES = {{16, 22}, {36, 51}, {68, 76}},
            PRACTICE_PAGES = {{32, 35}, {61, 67}, {77, 96}};
    private static final Set<String> LEVELS = Set.of("GOOD", "FAIR", "MIXED", "CAUTION", "CORE", "SUPPLEMENTARY", "REFERENCE");

    private final String root;
    private final ObjectMapper om = new ObjectMapper();

    String disclaimer, healthNotice;
    Cezi.Counts counts;
    final Map<String, String> withheld = new LinkedHashMap<>();
    private JsonNode rewrites;
    final Map<String, Rule> all = new LinkedHashMap<>();
    final List<Rule> core = new ArrayList<>(), dict = new ArrayList<>(), practice = new ArrayList<>();
    final Map<String, Topic> topics = new LinkedHashMap<>();
    final Map<String, Choice> styles = new LinkedHashMap<>(), spacings = new LinkedHashMap<>(), shapes = new LinkedHashMap<>(),
            omens = new LinkedHashMap<>(), directions = new LinkedHashMap<>();
    final Map<String, String> featureLabels = new HashMap<>(), radicalElements = new HashMap<>(), overrides = new HashMap<>();
    final Map<String, Match> matches = new HashMap<>();
    final Map<String, Set<String>> classes = new LinkedHashMap<>(), forms = new LinkedHashMap<>(), layouts = new LinkedHashMap<>(),
            radicalMatch = new LinkedHashMap<>();
    final List<Form> spiritForms = new ArrayList<>();
    final Rule[] columns = new Rule[COLUMNS];
    final Map<String, Double> average = new HashMap<>();
    Set<String> symmetric = Set.of();
    List<String> generalNotes = List.of();
    final Map<String, Set<String>> coreTopics = new HashMap<>();

    final Map<String, List<Rule>> byGlyph = new HashMap<>();
    final Map<String, Rule> byShape = new HashMap<>(), wangxiang = new HashMap<>(), waterSeason = new HashMap<>(),
            spiritStart = new HashMap<>(), spiritDuty = new HashMap<>(), nature = new HashMap<>(), images = new HashMap<>(),
            najia = new HashMap<>(), days = new HashMap<>(), methods = new HashMap<>();
    final Map<String, String> ganzhiElement = new HashMap<>(), changsheng = new HashMap<>(), spiritNames = new HashMap<>();
    private final Shape[] table = new Shape[0xA000 - 0x4E00];

    /** 放开模式下，withheld 条目照常输出，由内容显示控制按类别隐藏。 */
    private JsonNode release;
    final Set<String> released = new HashSet<>();
    final Map<String, Rule> companions = new HashMap<>();

    private CeziRuleSet(String root) { this.root = root.endsWith("/") ? root : root + "/"; }

    public static CeziRuleSet load(String root) { return load(root, null); }

    /** 放开 withheld 条目并载入补录。 */
    public static CeziRuleSet loadReleased(String root) {
        return load(root, com.foresight.output.ContentCatalog.INSTANCE.file("cezi"));
    }

    private static CeziRuleSet load(String root, JsonNode release) {
        CeziRuleSet s = new CeziRuleSet(root);
        s.release = release;
        try {
            s.read();
            return s;
        } catch (RuntimeException e) {
            RuleLoadException x = e instanceof RuleLoadException r ? r : fail(e.toString());
            log.error(x.getMessage());
            throw x;
        }
    }

    public Cezi.Counts counts() { return counts; }

    Shape shape(char c) { return c < 0x4E00 || c > 0x9FFF ? null : table[c - 0x4E00]; }

    /** 取对外可用的条目。 */
    Rule rule(String id) {
        Rule r = all.get(id);
        check(r != null, "引用未知条目 " + id);
        check(!withheld.containsKey(id), "引用了不对外的条目 " + id);
        return r;
    }

    static RuleLoadException fail(String m) { return new RuleLoadException("测字规则库校验失败: " + m); }
    private static void check(boolean ok, String m) { if (!ok) throw fail(m); }
    private static String req(JsonNode n, String k, String w) {
        JsonNode v = n.get(k);
        check(v != null && v.isTextual() && !v.asText().isBlank(), w + " 缺少 " + k);
        return v.asText();
    }
    private static List<String> list(JsonNode n) {
        List<String> l = new ArrayList<>();
        n.forEach(x -> l.add(x.asText()));
        return List.copyOf(l);
    }
    static List<String> chars(String s) { return s == null || s.isEmpty() ? List.of() : s.codePoints().distinct().mapToObj(Character::toString).toList(); }
    static List<String> seq(String s) { return s == null || s.isEmpty() ? List.of() : s.codePoints().mapToObj(Character::toString).toList(); }
    static void scan(String id, String s) {
        if (s == null) return;
        Matcher m = RED_LINE.matcher(s);
        if (m.find()) throw fail(id + " 含红线词「" + m.group() + "」");
    }

    private String text(String rel) {
        Resource r = new DefaultResourceLoader().getResource(root + rel);
        check(r.exists(), "文件不存在 " + rel);
        try (InputStream in = r.getInputStream()) { return new String(in.readAllBytes(), StandardCharsets.UTF_8); }
        catch (IOException e) { throw fail("无法读取 " + rel); }
    }
    private JsonNode json(String rel) {
        try {
            JsonNode n = om.readTree(text(rel));
            check(n != null && n.isObject(), rel + " 不是 JSON 对象");
            String v = n.has("dictVersion") ? n.path("dictVersion").asText() : n.path("ruleSetVersion").asText();
            check("1.0.0".equals(v), rel + " 版本不符: " + v);
            return n;
        } catch (IOException e) { throw fail("JSON 解析失败 " + rel); }
    }
    private static void page(String id, int p, int[][] ranges) {
        check(Arrays.stream(ranges).anyMatch(r -> p >= r[0] && p <= r[1]), id + " 页码越界: " + p);
    }
    private static String volume(int p) { return p < 52 ? "卷四" : "卷五"; }
    private static Citation cite(String chapter, int p, String quote) {
        return new Citation(SOURCE, chapter, null, null, quote, null, null, volume(p));
    }

    private List<JsonNode> entries(JsonNode arr, String kind, int n) {
        check(arr.isArray(), kind + " 组缺少条目");
        List<JsonNode> l = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int i = 0;
        for (JsonNode r : arr) {
            String id = req(r, "id", kind + " 组");
            check(seen.add(id), "编号重复 " + id);
            check(id.equals(String.format("MH-REN-%s-%03d", kind, ++i)), "编号不连续 " + id);
            l.add(r);
        }
        check(l.size() == n, kind + " 组条数应为 " + n + "，实为 " + l.size());
        return l;
    }

    private void add(List<Rule> into, JsonNode r, String cat, String label, String level, boolean ev, MeihuaCondition w, List<Citation> cs) {
        String id = r.get("id").asText();
        check(LEVELS.contains(level), id + " 等级无效");
        check(all.get(id) == null, "编号重复 " + id);
        JsonNode fix = rewrites.path(id);
        String title = fix.path("title").asText(req(r, "title", id)), plain = fix.path("text").asText(req(r, "text", id));
        if (release != null) plain = release.path("texts").path(id).asText(plain);
        req(r, "title", id); req(r, "text", id);
        Set<String> paths = new HashSet<>();
        if (w != null) w.collectPaths(paths);
        Rule rule = new Rule(id, cat, label, title, level, plain, ev, w, Set.copyOf(paths), r.path("output"), r.path("data"), List.copyOf(cs));
        all.put(id, rule);
        if (withheld.containsKey(id)) return;
        if (released.contains(id)) { into.add(rule); return; }
        for (String s : List.of(title, plain, label)) scan(id, s);
        for (Citation c : cs) { if (c.quote() != null) scan(id, c.quote()); scan(id, c.chapter()); }
        into.add(rule);
    }

    private static String chapterOf(int p, int n, String label) {
        if (p <= 35) return label;
        if (p <= 67) return "字画断法";
        if (n <= 80) return "四言独步";
        if (p <= 80) return "五言作用歌";
        if (p <= 85) return "六言剖断歌";
        return "五行六神辨别";
    }

    private static final Map<String, String> DICT_LABELS = Map.ofEntries(
            Map.entry("glyphExample", "字例"), Map.entry("glyphVerse", "字诀"), Map.entry("radicalImage", "偏旁取象"),
            Map.entry("strokeTrigram", "偏旁与卦位"), Map.entry("glyphElement", "字形五行"), Map.entry("strokeElement", "笔画五行"),
            Map.entry("wangxiang", "四时旺相"), Map.entry("seasonStroke", "四季水笔"), Map.entry("najia", "浑天甲子"), Map.entry("method", "看法"));
    private static final Map<String, String> PRACTICE_LABELS = Map.ofEntries(Map.entry("婚姻", "婚姻"), Map.entry("词讼", "纠纷"), Map.entry("疾病", "调养"), Map.entry("六甲", "杂占"), Map.entry("求谋", "求谋"), Map.entry("行人", "行人"), Map.entry("官贵", "功名"), Map.entry("失物", "失物"), Map.entry("功名", "功名"), Map.entry("通用拆字法", "拆字通法"), Map.entry("求财", "求财"), Map.entry("家宅", "家宅"));

    private void read() {
        JsonNode cfg = json(CONFIG), c = json(CORE), d = json(DICT), p = json(PRACTICE);
        cfg.path("withheld").properties().forEach(e -> {
            if (release == null) { withheld.put(e.getKey(), e.getValue().asText()); return; }
            check(com.foresight.output.ContentCatalog.INSTANCE.entry(e.getKey()) != null, e.getKey() + " 未标注内容类别");
            released.add(e.getKey());
        });
        rewrites = cfg.path("rewrites");
        check(SOURCE.equals(c.path("source").asText()) && SOURCE.equals(d.path("source").asText()), "出处不符");
        disclaimer = req(c, "disclaimer", CORE);

        Set<String> known = new HashSet<>();
        for (var e : c.at("/conditionSpec/paths").properties()) {
            if (e.getKey().contains("<五行>")) for (String el : MeihuaRuleSet.ELEMENTS) known.add(e.getKey().replace("<五行>", el));
            else known.add(e.getKey());
        }
        int ce = 0, pe = 0;
        Set<String> nonEv = new HashSet<>();
        for (JsonNode r : entries(c.path("rules"), "C", N_CORE)) {
            String id = r.get("id").asText();
            boolean ev = r.path("evaluable").asBoolean();
            check(ev == r.has("when"), id + " 的 evaluable 与 when 不一致");
            if (ev) ce++; else nonEv.add(id);
            List<Citation> cs = new ArrayList<>();
            StringBuilder q = new StringBuilder();
            check(!r.path("citations").isEmpty(), id + " 缺少引文");
            for (JsonNode x : r.path("citations")) {
                check(SOURCE.equals(x.path("source").asText()), id + " 出处不符");
                int pg = x.path("page").asInt();
                page(id, pg, CORE_PAGES);
                check(volume(pg).equals(x.path("volume").asText()), id + " 卷次不符");
                String part = req(x, "quote", id);
                q.append(part);
                cs.add(cite(req(x, "chapter", id), pg, part));
            }
            check(q.toString().equals(req(r, "quote", id)), id + " 引文拼接不一致");
            if (ev) topicsOf(id, r.get("when"));
            String cat = req(r, "category", id);
            add(core, r, cat, cat, req(r, "level", id), ev, ev ? MeihuaCondition.parse(r.get("when"), known) : null, cs);
        }
        Set<String> notes = new HashSet<>();
        c.path("methodNotes").forEach(n -> notes.add(n.path("id").asText()));
        check(notes.equals(nonEv), "methodNotes 与不可求值条目不一致");

        for (JsonNode r : entries(d.path("entries"), "D", N_DICT)) {
            String id = r.get("id").asText();
            int pg = r.path("page").asInt();
            page(id, pg, DICT_PAGES);
            if (r.has("pageEnd")) { check(r.get("pageEnd").asInt() >= pg, id + " 页码区间无效"); page(id, r.get("pageEnd").asInt(), DICT_PAGES); }
            check(SOURCE.equals(r.path("source").asText()), id + " 出处不符");
            check(r.path("data").isObject(), id + " 缺少 data");
            String cat = req(r, "category", id);
            add(dict, r, cat, DICT_LABELS.getOrDefault(cat, "字象辞典"), "REFERENCE", false, null,
                    List.of(cite(req(r, "chapter", id), pg, req(r, "quote", id))));
        }
        int n = 0;
        for (JsonNode r : entries(p.path("rules"), "P", N_PRACTICE)) {
            n++;
            String id = r.get("id").asText();
            int pg = r.path("page").asInt();
            page(id, pg, PRACTICE_PAGES);
            check(SOURCE.equals(r.path("source").asText()), id + " 出处不符");
            boolean ev = r.path("evaluable").asBoolean();
            if (ev) pe++;
            String cat = req(r, "category", id);
            check(PRACTICE_LABELS.containsKey(cat), id + " 分类未知");
            String label = released.contains(id) && (cat.equals("疾病") || cat.equals("六甲")) ? cat : PRACTICE_LABELS.get(cat);
            String level = req(r, "level", id);
            Citation src = cite(chapterOf(pg, n, label), pg, req(r, "quote", id));
            if (cat.equals("疾病") && !released.contains(id)) {
                // 健康专题只给调养倾向：保留出处，不输出原文里的病症断语。
                check(LEVELS.contains(level), id + " 等级无效");
                check(withheld.containsKey(id) || rewrites.path(id).has("text"), id + " 缺少调养改写");
                level = "REFERENCE";
                src = new Citation(SOURCE, src.chapter(), null, null, null, "此处列调养倾向，原文不逐字展示", null, src.volume());
            }
            add(practice, r, cat, label, level, ev, null, List.of(src));
        }
        for (String id : withheld.keySet()) check(all.containsKey(id), "withheld 引用未知条目 " + id);
        for (var e : rewrites.properties()) check(all.containsKey(e.getKey()), "rewrites 引用未知条目 " + e.getKey());
        int total = all.size();
        counts = new Cezi.Counts(N_CORE, ce, N_DICT, N_PRACTICE, pe, total, withheld.size(), total - withheld.size());
        index(d);
        config(cfg);
        if (release != null) releaseConfig();
        glyphs();
    }

    private void releaseConfig() {
        healthNotice = req(release, "healthNotice", "content/cezi");
        strings(release.path("features"), featureLabels);
        for (var e : release.path("match").properties()) {
            check(released.contains(e.getKey()), e.getKey() + " 不是放开的条目");
            Match m = new Match(list(e.getValue().path("any")), list(e.getValue().path("all")));
            for (List<String> l : List.of(m.any(), m.all())) for (String f : l) check(featureLabels.containsKey(f), "未知特征 " + f);
            matches.put(e.getKey(), m);
        }
        for (JsonNode t : release.path("topics")) {
            String code = req(t, "code", "专题");
            topics.put(code, new Topic(code, req(t, "title", code), Set.copyOf(list(t.path("categories"))), t.path("core").asText(null), List.of(), false));
        }
        for (var e : release.path("notes").properties()) {
            Topic t = topics.get(e.getKey());
            check(t != null, "未知专题 " + e.getKey());
            List<String> n = new ArrayList<>(t.notes());
            for (String id : list(e.getValue())) { rule(id); n.add(id); }
            topics.put(t.code(), new Topic(t.code(), t.title(), t.categories(), t.core(), List.copyOf(n), t.health()));
        }
        for (JsonNode x : release.path("extra")) {
            if (!x.has("anchor")) {
                String id = x.path("id").asText();
                Topic t = topics.get(req(x, "topic", id));
                check(t != null, id + " 专题未知");
                all.put(id, new Rule(id, "supplement", com.foresight.output.ContentCatalog.SECTION_TITLE, x.path("title").asText(),
                        x.path("level").asText(), x.path("text").asText(), false, null, Set.of(), x, x,
                        List.of(cite(req(x, "chapter", id), x.path("page").asInt(), req(x, "quote", id)))));
                List<String> n = new ArrayList<>(t.notes());
                n.add(id);
                topics.put(t.code(), new Topic(t.code(), t.title(), t.categories(), t.core(), List.copyOf(n), t.health()));
                continue;
            }
            Rule a = rule(req(x, "anchor", "补录"));
            String id = x.path("id").asText();
            Citation c = a.citations().get(0);
            Rule r = new Rule(id, a.category(), a.category(), x.path("title").asText(), x.path("level").asText(), x.path("text").asText(),
                    a.evaluable(), null, Set.of(), a.output(), a.data(),
                    List.of(new Citation(SOURCE, c.chapter(), null, null, x.path("quote").asText(), null, null, c.volume())));
            released.add(id);
            all.put(id, r);
            companions.put(a.id(), r);
        }
    }

    boolean releasing() { return release != null; }

    private void topicsOf(String id, JsonNode n) {
        if (n.path("path").asText().equals("topic")) {
            Set<String> t = coreTopics.computeIfAbsent(id, k -> new HashSet<>());
            if (n.path("value").isArray()) t.addAll(list(n.path("value"))); else t.add(n.path("value").asText());
        } else if (n.isContainerNode()) n.forEach(x -> topicsOf(id, x));
    }

    private void index(JsonNode d) {
        d.at("/conventions/sixSpirit").properties().forEach(e -> spiritNames.put(e.getKey(), e.getValue().asText()));
        for (Rule r : dict) {
            JsonNode x = r.data();
            String gua = x.at("/trigram/name").asText("");
            switch (r.category()) {
                case "glyphExample", "glyphVerse" -> byGlyph.computeIfAbsent(r.str("glyph"), k -> new ArrayList<>()).add(r);
                case "glyphElement" -> byShape.put(r.str("shape"), r);
                case "wangxiang" -> wangxiang.put(r.str("season"), r);
                case "seasonStroke" -> waterSeason.put(r.str("season"), r);
                case "sixSpiritStart" -> list(x.path("dayStems")).forEach(s -> spiritStart.put(s, r));
                case "sixSpiritDuty" -> { if (x.has("sixSpirit")) spiritDuty.put(r.str("sixSpirit"), r); }
                case "trigramNature" -> nature.put(gua, r);
                case "trigramImage" -> { if (!gua.isEmpty()) images.put(gua, r); }
                case "najia" -> najia.put(gua, r);
                case "jiaziDay" -> days.put(r.str("ganzhi"), r);
                case "method" -> methods.put(r.str("rule"), r);
                case "changsheng" -> list(x.path("elements")).forEach(e -> changsheng.put(e, r.str("branch")));
                case "stemBranchElement" -> {
                    list(x.path("stems")).forEach(s -> ganzhiElement.put(s, r.str("element")));
                    list(x.path("branches")).forEach(s -> ganzhiElement.put(s, r.str("element")));
                }
                default -> {}
            }
        }
        check(spiritNames.size() == 6 && wangxiang.size() == 5 && waterSeason.size() == 4 && spiritStart.size() == 10
                && nature.size() == 8 && images.size() == 8 && najia.size() == 8 && days.size() == 60
                && ganzhiElement.size() == 22 && changsheng.size() == 5 && byShape.size() == 5
                && methods.containsKey("HOUR_GENERATES_YONG") && methods.containsKey("SELF_OTHER"), "辞典索引不完整");
    }

    private static void strings(JsonNode n, Map<String, String> into) { n.properties().forEach(e -> into.put(e.getKey(), e.getValue().asText())); }
    private static void sets(JsonNode n, Map<String, Set<String>> into) { n.properties().forEach(e -> into.put(e.getKey(), new HashSet<>(chars(e.getValue().asText())))); }
    private static void choices(JsonNode n, Map<String, Choice> into) {
        for (JsonNode x : n) {
            String code = req(x, "code", "选项");
            into.put(code, new Choice(code, req(x, "label", code), x.path("kind").asText(""), list(x.path("tags")),
                    list(x.path("forms")), list(x.path("defects")), list(x.path("features"))));
        }
        check(!into.isEmpty(), "选项为空");
    }

    private void config(JsonNode cfg) {
        healthNotice = req(cfg, "healthNotice", CONFIG);
        generalNotes = list(cfg.path("generalNotes"));
        generalNotes.forEach(this::rule);
        for (JsonNode t : cfg.path("topics")) {
            String code = req(t, "code", "专题");
            List<String> notes = list(t.path("notes"));
            notes.forEach(this::rule);
            topics.put(code, new Topic(code, req(t, "title", code), Set.copyOf(list(t.path("categories"))),
                    t.path("core").asText(null), notes, t.path("health").asBoolean()));
        }
        check(topics.containsKey("GENERAL"), "缺少综合专题");
        choices(cfg.path("styles"), styles); choices(cfg.path("spacings"), spacings); choices(cfg.path("shapes"), shapes);
        choices(cfg.path("omens"), omens); choices(cfg.path("directions"), directions);
        for (String s : shapes.keySet()) check(byShape.containsKey(s), "未知字形 " + s);
        strings(cfg.path("features"), featureLabels);
        strings(cfg.path("radicalElements"), radicalElements);
        strings(cfg.path("traditionalOverrides"), overrides);
        sets(cfg.path("glyphClasses"), classes); sets(cfg.path("forms"), forms);
        sets(cfg.path("layouts"), layouts); sets(cfg.path("radicalMatch"), radicalMatch);
        radicalMatch.keySet().forEach(this::rule);
        symmetric = new HashSet<>(chars(cfg.path("symmetric").asText()));
        for (var e : cfg.path("practiceMatch").properties()) {
            Rule r = rule(e.getKey());
            check(r.evaluable() && r.id().startsWith("MH-REN-P"), e.getKey() + " 不是可求值的实务规则");
            Match m = new Match(list(e.getValue().path("any")), list(e.getValue().path("all")));
            check(m.any().isEmpty() != m.all().isEmpty(), e.getKey() + " 匹配式无效");
            for (List<String> l : List.of(m.any(), m.all())) for (String f : l) check(featureLabels.containsKey(f), "未知特征 " + f);
            matches.put(e.getKey(), m);
        }
        for (JsonNode f : cfg.path("sixSpirits")) spiritForms.add(new Form(new HashSet<>(chars(req(f, "components", "六神"))), rule(req(f, "dict", "六神"))));
        JsonNode cols = cfg.path("strokeColumns");
        check(cols.size() == COLUMNS, "笔画列数不符");
        for (int i = 0; i < COLUMNS; i++) {
            String id = cols.get(i).path("dict").asText(null);
            if (id == null) continue;
            columns[i] = rule(id);
            check(MeihuaRuleSet.ELEMENTS.contains(columns[i].str("element")), id + " 未系五行");
        }
        for (String e : MeihuaRuleSet.ELEMENTS) {
            double a = cfg.path("average").path(e).asDouble();
            check(a > 0, "缺少均值 " + e);
            average.put(e, a);
        }
        rule(CeziEngine.TRUE_ELEMENT_NOTE); rule(CeziEngine.WALK_WATER);
    }

    private void glyphs() {
        String[] lines = text(GLYPHS).split("\\r?\\n", -1);
        check(lines.length == table.length + 1, "字形表行数不符");
        for (int i = 0; i < table.length; i++) {
            String[] f = lines[i].split("\t", -1);
            check(f.length == 10 && f[0].equals(String.valueOf((char) (0x4E00 + i))) && "SLTHE".contains(f[3]) && f[3].length() == 1
                    && f[9].length() == COLUMNS, "字形表第 " + (i + 1) + " 行无效");
            int[] cols = new int[COLUMNS];
            for (int k = 0; k < COLUMNS; k++) cols[k] = f[9].charAt(k) - '0';
            table[i] = new Shape(f[0], f[1], f[2], f[3], f[4], seq(f[5]), new LinkedHashSet<>(seq(f[6])), f[7], f[8], cols);
        }
    }
}

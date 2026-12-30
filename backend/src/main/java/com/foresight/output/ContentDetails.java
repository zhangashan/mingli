package com.foresight.output;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.exception.RuleLoadException;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;

/**
 * 内容显示控制条目的可读详情，供管理后台「查看详情」使用。
 * 条目集合与 {@link ContentCatalog} 的登记完全一致：既有规则、各模块补录旧说、小六壬专题与断语、六爻与梅花的受控词条。
 * 文案按对外展示口径做匿名化处理，现代来源只保留匿名出处。
 */
public final class ContentDetails {

    /** 一条引文：典籍、篇章与原文。 */
    public record Cite(String book, String chapter, String quote) {}

    /** 条目的可读内容。 */
    public record Info(String kind, String kindName, String title, String text, String plainText, String condition,
                       String source, List<Cite> citations, boolean modern) {}

    private static final List<String> BAZI_FILES = List.of("overall", "career", "wealth", "marriage", "children", "annual",
            "parents", "siblings", "health", "personality", "migration");
    private static final List<String> LIUYAO_FILES = List.of(
            "batch2/core_supplement", "batch2/topics_supplement", "batch2/xiang_supplement",
            "batch3/classics_d1", "batch3/classics_d2", "batch3/core_b3", "batch3/topics_b3", "batch3/xiang_b3",
            "core/wangshuai_and_dongbian", "core/zhuanggua_spec",
            "topics/advanced_techniques", "topics/topics_rules", "topics/yingqi_rules",
            "xiang/liushen_liuqin", "xiang/numbers_and_guashan", "xiang/wuxing_industries", "xiang/yaowei_and_dizhi");
    private static final List<String> CEZI_FILES = List.of("core/ren_cezi_core", "practice/ren_cezi_practice", "dict/ren_cezi_dict");
    private static final Map<String, String> GENDER = Map.of("MALE", "男命", "FEMALE", "女命", "ANY", "不限性别");
    private static final Map<String, String> HEPAN_BASE = Map.of("dayGan", "日干", "yearZhi", "年支", "dayZhi", "日支", "monthZhi", "月支");


    private static final Map<String, String> BAZI_TOPIC = Map.ofEntries(Map.entry("OVERALL", "命盘总览"), Map.entry("YEAR", "流年运势"),
            Map.entry("DECADE", "十年大运"), Map.entry("MARRIAGE", "婚姻"), Map.entry("CHILDREN", "子女"), Map.entry("CAREER", "事业"),
            Map.entry("WEALTH", "财运"), Map.entry("PARENTS", "父母"), Map.entry("SIBLINGS", "兄弟"), Map.entry("HEALTH", "健康"),
            Map.entry("PERSONALITY", "性情"), Map.entry("MIGRATION", "迁移与外出"), Map.entry("TIAO_HOU", "穷通调候"));
    private static final Map<String, String> MEIHUA_TOPIC = Map.ofEntries(Map.entry("WEATHER", "天时"), Map.entry("AFFAIRS", "人事"),
            Map.entry("HOUSEHOLD", "家宅"), Map.entry("DWELLING", "屋舍"), Map.entry("MARRIAGE", "婚姻"), Map.entry("CHILDBIRTH", "生产"),
            Map.entry("DINING", "饮食"), Map.entry("PLANNING", "求谋"), Map.entry("CAREER", "求名"), Map.entry("WEALTH", "求财"),
            Map.entry("TRADE", "交易"), Map.entry("TRAVEL", "出行"), Map.entry("TRAVELER", "行人"), Map.entry("VISIT", "谒见"),
            Map.entry("LOST_ITEM", "失物"), Map.entry("HEALTH", "疾病"), Map.entry("DISPUTE", "官讼"), Map.entry("TOMB", "坟墓"), Map.entry("*", "通用"));
    private static final Map<String, String> LIUYAO_TOPIC = Map.ofEntries(Map.entry("general", "综合"), Map.entry("wealth", "求财"),
            Map.entry("career", "事业功名"), Map.entry("marriage", "婚姻感情"), Map.entry("housing", "家宅阳宅"), Map.entry("travel", "出行"),
            Map.entry("lost_item", "失物"), Map.entry("study", "学业考试"), Map.entry("cooperation", "合作谋事"), Map.entry("health", "健康参考"),
            Map.entry("auspicious_date", "择吉"), Map.entry("annual", "流年"), Map.entry("*", "通用"));
    private static final Map<String, String> CEZI_TOPIC = Map.of("GENERAL", "综合", "CAREER", "事业", "TRAVELER", "行人", "LOST_ITEM", "失物",
            "MARRIAGE", "婚姻", "HOUSEHOLD", "家宅", "CHILDBIRTH", "六甲", "HEALTH", "疾病", "VISIT", "访人");

    private static String topics(Map<String, String> names, List<String> codes) {
        if (codes.isEmpty()) return null;
        List<String> o = new ArrayList<>();
        for (String c : codes) o.add(names.getOrDefault(c, c));
        return "专题 " + String.join("、", o);
    }

    public static final ContentDetails INSTANCE = new ContentDetails();

    private final ObjectMapper om = new ObjectMapper();
    private final ContentCatalog cat = ContentCatalog.INSTANCE;
    private final SourceAnonymizer anon = SourceAnonymizer.INSTANCE;
    private final Map<String, Info> infos = new HashMap<>();

    private JsonNode read(String path) {
        try (InputStream in = ContentDetails.class.getClassLoader().getResourceAsStream("rules/" + path + ".json")) {
            if (in == null) throw new RuleLoadException("规则文件不存在 " + path);
            return om.readTree(in);
        } catch (IOException e) {
            throw new RuleLoadException("规则文件无法读取 " + path + ": " + e.getMessage());
        }
    }

    private static String str(JsonNode n, String k) {
        JsonNode v = n == null ? null : n.get(k);
        return v == null || v.isNull() || !v.isValueNode() ? null : v.asText();
    }

    private static String blank(String s) { return s == null || s.isBlank() ? null : s.strip(); }

    private String clean(String s) { return s == null ? null : blank(anon.text(s)); }

    private static String join(String sep, String... parts) {
        List<String> o = new ArrayList<>();
        for (String p : parts) if (blank(p) != null) o.add(p.strip());
        return o.isEmpty() ? null : String.join(sep, o);
    }

    private static String conditionText(JsonNode when) {
        if (when == null || when.isNull() || when.isMissingNode()) return null;
        if (when.isTextual()) return blank(when.asText());
        if (when.isObject() && when.size() == 1) {
            JsonNode v = when.properties().iterator().next().getValue();
            if (v.isTextual()) return blank(v.asText());
        }
        return null;
    }

    private List<Cite> cites(JsonNode arr) {
        List<Cite> o = new ArrayList<>();
        if (arr == null || !arr.isArray()) return o;
        for (JsonNode c : arr) {
            String book = join(" · ", anon.book(str(c, "book")), str(c, "volume"));
            String chapter = str(c, "chapter");
            if (book == null) book = anon.book(str(c, "source"));
            else if (chapter == null) chapter = null;
            if (c.has("page") && chapter == null) chapter = "第 " + c.path("page").asText() + " 页";
            o.add(new Cite(clean(book), clean(chapter), clean(str(c, "quote"))));
        }
        return o;
    }

    private static String sourceOf(List<Cite> cs) {
        LinkedHashSet<String> s = new LinkedHashSet<>();
        for (Cite c : cs) { String x = join(" · ", c.book(), c.chapter()); if (x != null) s.add(x); }
        return s.isEmpty() ? null : String.join("；", s);
    }

    private void put(String id, Info i) { infos.putIfAbsent(id, i); }

    private ContentDetails() {
        existing();
        supplements();
        xiaoliuren();
        terms();
        for (ContentCatalog.Entry e : cat.entries())
            infos.putIfAbsent(e.id(), new Info(kind(e.id()), kindName(kind(e.id())), e.id(), null, null, null, null, List.of(), false));
    }

    private static String kind(String id) {
        if (id.startsWith("SUP-")) return "SUPPLEMENT";
        if (id.startsWith("term:")) return "TERM";
        if (id.startsWith("xlr:/")) return "PASSAGE";
        if (id.startsWith("xlr:")) return "TOPIC";
        return "RULE";
    }

    private static String kindName(String kind) {
        return switch (kind) {
            case "SUPPLEMENT" -> "旧说补录";
            case "TERM" -> "受控词条";
            case "PASSAGE" -> "古籍断语";
            case "TOPIC" -> "占问专题";
            default -> "既有规则";
        };
    }

    // ---------------- 既有规则 ----------------

    private void existing() {
        Set<String> want = new HashSet<>();
        for (ContentCatalog.Entry e : cat.entries()) if (kind(e.id()).equals("RULE")) want.add(e.id());
        for (String f : BAZI_FILES) for (JsonNode r : read(f)) {
            String id = str(r, "id");
            if (id == null || !want.contains(id)) continue;
            JsonNode t = r.path("then");
            List<Cite> cs = cites(r.path("citations"));
            String cond = join("，", topics(BAZI_TOPIC, ContentCatalog.list(r.path("topics"))),
                    GENDER.getOrDefault(r.path("gender").asText("ANY"), null),
                    r.path("requiresHourPillar").asBoolean() ? "需时柱" : null);
            put(id, new Info("RULE", kindName("RULE"), clean(str(t, "title") != null ? str(t, "title") : str(r, "name")),
                    clean(str(t, "textTemplate")), clean(str(t, "plainTextTemplate")), cond, sourceOf(cs), cs, false));
        }
        for (String f : LIUYAO_FILES) {
            JsonNode d = read("liuyao/rules/" + f);
            for (JsonNode r : d.path("rules")) {
                String id = str(r, "id");
                if (id == null || !want.contains(id) || infos.containsKey(id)) continue;
                String book = str(r, "book");
                String src = book != null ? join(" · ", "《" + book.replaceAll("[《》]", "") + "》", r.has("page") ? "第 " + r.path("page").asText() + " 页" : null)
                        : anon.source(null, str(r, "sourceFile"));
                List<Cite> cs = str(r, "sourceQuote") == null ? List.of() : List.of(new Cite(clean(src), null, clean(str(r, "sourceQuote"))));
                String cond = join("，", topics(LIUYAO_TOPIC, str(r, "topic") == null ? List.of() : List.of(str(r, "topic"))), conditionText(r.get("when")));
                put(id, new Info("RULE", kindName("RULE"), clean(str(r, "title")), clean(str(r, "text")), clean(str(r, "plainText")),
                        clean(cond), clean(src), cs, false));
            }
        }
        JsonNode overrides = cat.file("cezi").path("texts");
        for (String f : CEZI_FILES) {
            JsonNode d = read("meihua/rules/" + f);
            for (String arr : List.of("rules", "entries")) for (JsonNode r : d.path(arr)) {
                String id = str(r, "id");
                if (id == null || !want.contains(id) || infos.containsKey(id)) continue;
                List<Cite> cs = cites(r.path("citations"));
                if (cs.isEmpty() && str(r, "quote") != null)
                    cs = List.of(new Cite("《梅花易数》", r.has("page") ? "第 " + r.path("page").asText() + " 页" : clean(str(r, "chapter")), clean(str(r, "quote"))));
                String text = overrides.has(id) ? overrides.path(id).asText() : str(r, "text");
                String cond = join(" · ", str(r, "category"), str(r, "chapter"));
                String src = sourceOf(cs);
                if (src == null) src = clean(str(r, "sourceNote") != null ? str(r, "sourceNote") : str(r, "source"));
                put(id, new Info("RULE", kindName("RULE"), clean(str(r, "title")), clean(text), clean(str(r, "plainText")),
                        clean(cond), src, cs, false));
            }
        }
        JsonNode zwIdx = read("ziwei/index");
        for (JsonNode fn : zwIdx.path("files")) {
            String name = fn.asText();
            String base = name.endsWith(".json") ? name.substring(0, name.length() - 5) : name;
            JsonNode d = read("ziwei/" + base);
            for (JsonNode r : d.path("rules")) {
                String id = str(r, "id");
                if (id == null || !want.contains(id) || infos.containsKey(id)) continue;
                boolean modern = r.path("modern").asBoolean(false);
                JsonNode t = r.path("then");
                List<Cite> cs = modern ? List.of(new Cite(anon.titleMask(), null, null)) : cites(r.path("citations"));
                String src = modern ? anon.titleMask() : sourceOf(cs);
                String cond = join("，", topics(BAZI_TOPIC, ContentCatalog.list(r.path("topics"))),
                        GENDER.getOrDefault(r.path("gender").asText("ANY"), null),
                        str(r, "category"));
                put(id, new Info("RULE", kindName("RULE"),
                        clean(str(t, "title") != null ? str(t, "title") : str(r, "name")),
                        clean(str(t, "textTemplate")), null, clean(cond), src, cs, modern));
            }
        }
    }

    // ---------------- 补录旧说 ----------------

    private void supplements() {
        for (String f : ContentCatalog.FILES) for (JsonNode r : cat.file(f)) put(str(r, "id"), supplement(f, r));
        for (JsonNode r : cat.file("cezi").path("extra")) put(str(r, "id"), supplement("cezi", r));
    }

    private Info supplement(String module, JsonNode r) {
        boolean modern = r.path("modern").asBoolean(false);
        List<Cite> cs = new ArrayList<>();
        String src;
        if (modern) {
            src = anon.titleMask() + " · 现代批注";
            cs.add(new Cite(anon.titleMask(), "现代批注", null));
        } else if (r.path("citations").isArray()) {
            cs.addAll(cites(r.path("citations")));
            src = sourceOf(cs);
        } else if (r.path("citation").isObject()) {
            cs.addAll(cites(om.createArrayNode().add(r.path("citation"))));
            src = sourceOf(cs);
        } else if (str(r, "quote") != null || str(r, "book") != null) {
            String book = module.equals("cezi") ? "《梅花易数》" : str(r, "book");
            String chapter = join(" · ", str(r, "chapter"), r.has("page") ? "第 " + r.path("page").asText() + " 页" : null);
            cs.add(new Cite(clean(book), clean(chapter), clean(str(r, "quote"))));
            src = join(" · ", clean(book), clean(chapter));
        } else src = null;
        String cond = switch (module) {
            case "qiongtong" -> join("，", str(r, "dayStem") + "日" + str(r, "monthBranch") + "月", GENDER.get(r.path("gender").asText("ANY")));
            case "meihua" -> topics(MEIHUA_TOPIC, str(r, "topic") == null ? List.of() : List.of(str(r, "topic")));
            case "liuyao" -> topics(LIUYAO_TOPIC, str(r, "topic") == null ? List.of() : List.of(str(r, "topic")));
            case "hepan" -> r.path("kind").asText().equals("DAY") ? "日柱：" + String.join("、", ContentCatalog.list(r.path("days")))
                    : "按双方" + HEPAN_BASE.getOrDefault(r.path("base").asText(), r.path("base").asText()) + "对照";
            case "cezi" -> join(" · ", topics(CEZI_TOPIC, str(r, "topic") == null ? List.of() : List.of(str(r, "topic"))), str(r, "chapter"));
            case "xiaoliuren" -> null;
            default -> join("，", r.path("topics").isArray() ? topics(BAZI_TOPIC, ContentCatalog.list(r.path("topics"))) : null,
                    GENDER.get(r.path("gender").asText("ANY")));
        };
        if (cond != null && module.equals("qiongtong") && str(r, "dayStem") == null) cond = null;
        return new Info("SUPPLEMENT", kindName("SUPPLEMENT"), clean(str(r, "title")), clean(str(r, "text")), clean(str(r, "plainText")),
                clean(cond), src, List.copyOf(cs), modern);
    }

    // ---------------- 小六壬 ----------------

    private void xiaoliuren() {
        JsonNode root = read("xiaoliuren/xiaoliuren-rules");
        Map<String, JsonNode> topics = new HashMap<>();
        for (JsonNode t : root.path("topics")) topics.put(t.path("id").asText(), t);
        for (ContentCatalog.Entry e : cat.entries()) {
            if (!e.module().equals("xiaoliuren") || !e.id().startsWith("xlr:")) continue;
            String rest = e.id().substring(4);
            if (!rest.startsWith("/")) {
                JsonNode t = topics.get(rest);
                if (t == null) continue;
                List<String> texts = new ArrayList<>(), plains = new ArrayList<>();
                List<Cite> cs = new ArrayList<>();
                collect(t, texts, plains, cs);
                put(e.id(), new Info("TOPIC", kindName("TOPIC"), "小六壬专题 · " + t.path("name").asText(rest),
                        String.join("\n", texts), plains.isEmpty() ? null : String.join("\n", plains),
                        clean(str(t, "section")), sourceOf(cs), cs, false));
            } else {
                JsonNode n = root;
                String[] seg = rest.substring(1).split("/");
                for (String s : seg) n = n.isArray() ? topicAt(n, s) : n.path(s);
                if (n == null || n.isMissingNode()) continue;
                List<Cite> cs = cites(om.createArrayNode().add(n.path("citation")));
                String title = seg.length >= 2 ? "小六壬 · " + topicName(topics, seg[1]) + " · " + seg[seg.length - 1] : e.id();
                put(e.id(), new Info("PASSAGE", kindName("PASSAGE"), title, clean(str(n, "text")), clean(str(n, "plainText")),
                        null, sourceOf(cs), cs, false));
            }
        }
    }

    private static JsonNode topicAt(JsonNode arr, String id) {
        for (JsonNode t : arr) if (t.path("id").asText().equals(id)) return t;
        return com.fasterxml.jackson.databind.node.MissingNode.getInstance();
    }

    private static String topicName(Map<String, JsonNode> topics, String id) {
        JsonNode t = topics.get(id);
        return t == null ? id : t.path("name").asText(id);
    }

    /** 收集专题下所有断语文本与引文，保持原有顺序并去重。 */
    private void collect(JsonNode n, List<String> texts, List<String> plains, List<Cite> cs) {
        if (n.isObject()) {
            if (n.has("text") && n.path("text").isTextual()) {
                String t = clean(n.path("text").asText());
                if (t != null && !texts.contains(t)) texts.add(t);
                String p = clean(str(n, "plainText"));
                if (p != null && !plains.contains(p)) plains.add(p);
                if (n.path("citation").isObject()) for (Cite c : cites(om.createArrayNode().add(n.path("citation")))) if (!cs.contains(c)) cs.add(c);
            }
            for (JsonNode v : n) collect(v, texts, plains, cs);
        } else if (n.isArray()) for (JsonNode v : n) collect(v, texts, plains, cs);
    }

    // ---------------- 受控词条 ----------------

    private void terms() {
        JsonNode ind = read("liuyao/rules/xiang/wuxing_industries");
        JsonNode tri = read("meihua/rules/dict/trigrams_8");
        JsonNode lyTopics = read("liuyao/rules/topics/topics_rules").path("topicDefinitions");
        for (ContentCatalog.Entry e : cat.entries()) {
            if (!e.id().startsWith("term:")) continue;
            String term = e.id().substring(5);
            String title = "词条「" + term + "」", text = null, cond = null, src = null;
            List<Cite> cs = new ArrayList<>();
            if (e.module().equals("liuyao")) {
                for (JsonNode el : ind.path("elements")) for (JsonNode c : el.path("categories"))
                    for (JsonNode it : c.path("items")) if (it.asText().equals(term)) {
                        text = "六爻「五行所属行业」参考中，" + el.path("wuxing").asText() + "所属「" + c.path("categoryName").asText() + "」下的行业词条。该类别隐藏时，此词条不再列出。";
                        cond = "五行所属行业 · " + el.path("wuxing").asText() + " · " + c.path("categoryName").asText();
                        src = "《五行所属行业》";
                    }
                if (text == null) for (JsonNode t : lyTopics) for (JsonNode a : t.path("auxSignals")) if (a.asText().equals(term)) {
                    text = "六爻「" + t.path("name").asText() + "」专题的辅助参考信号之一。该类别隐藏时，此信号不再列出。";
                    cond = "六爻专题 · " + t.path("name").asText() + " · 辅助信号";
                }
            } else if (e.module().equals("meihua")) {
                for (JsonNode t : tri.path("trigrams")) {
                    JsonNode people = t.path("categories").path("people");
                    for (JsonNode p : people) if (p.asText().equals(term)) {
                        List<String> all = ContentCatalog.list(people);
                        text = "梅花易数八卦万物属类，" + t.path("name").asText() + "卦「人物」类象：" + String.join("、", all) + "。该类别隐藏时，仅去掉「" + term + "」一词。";
                        cond = "八卦万物属类 · " + t.path("name").asText() + "卦 · 人物";
                    }
                    for (JsonNode c : t.path("citations")) if (c.path("quote").asText().contains(term)) {
                        String q = c.path("quote").asText();
                        if (text == null) text = "梅花易数八卦万物属类引文中出现的称谓。该类别隐藏时，仅去掉「" + term + "」一词。";
                        cond = "八卦万物属类 · " + t.path("name").asText() + "卦 · 人物";
                        cs.add(new Cite("《梅花易数》", clean(str(c, "section")), q));
                    }
                }
                src = cs.isEmpty() ? "《梅花易数》" : sourceOf(cs);
            }
            if (text == null) text = "受内容显示控制的词条。该类别隐藏时，此词条不再展示。";
            put(e.id(), new Info("TERM", kindName("TERM"), title, text, null, cond, src, List.copyOf(cs), false));
        }
    }

    public Info info(String id) { return infos.get(id); }
}

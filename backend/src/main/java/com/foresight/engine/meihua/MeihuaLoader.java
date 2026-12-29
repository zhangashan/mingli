package com.foresight.engine.meihua;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.dto.Citation;
import com.foresight.dto.Meihua;
import com.foresight.dto.Meihua.*;
import com.foresight.engine.meihua.MeihuaRuleSet.*;
import com.foresight.exception.RuleLoadException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.foresight.engine.meihua.MeihuaRuleSet.*;

/** 加载并校验梅花易数规则库：{root}rules/、{root}sources/、{root}chars/。 */
public class MeihuaLoader {
    public static final String DEFAULT_LOCATION = "classpath:rules/meihua/";
    static final String BOOK = "《梅花易数》";
    static final String CANON = "梅花易数-宋-邵雍.txt";
    static final Map<String, String> BOOKS = Map.of(
            CANON, BOOK,
            "先天八卦与后天八卦.txt", "《先天八卦与后天八卦》",
            "八卦深入了解.txt", "《八卦深入了解》",
            "卦辞.txt", "《周易·卦辞》",
            "64卦卦名信息含义.txt", "《64卦卦名信息含义》");
    static final int TI_YONG = 84, TOPICS = 260, PRACTICE = 57, CHARS = 0xA000 - 0x4E00;
    static final List<String> REQUIRED_METHODS = List.of("cm_time_ymdh", "cm_number_one", "cm_number_two", "cm_number_three",
            "cm_char_single", "cm_char_strokes", "cm_char_tones", "cm_char_count", "cm_houtian_duanfa");
    private static final Pattern LINES = Pattern.compile("(?:^|；)([^，；。]*?)[，至]*第(\\d+)(?:至(\\d+))?行");
    private static final Logger log = LoggerFactory.getLogger(MeihuaLoader.class);

    private final ObjectMapper om = new ObjectMapper();
    private final String root;
    private final Map<String, String[]> sources = new HashMap<>();
    private final Set<String> ids = new HashSet<>();

    String disclaimer;
    int citationCount;
    final List<Gua> guas = new ArrayList<>();
    final Map<String, Hexagram> hexagrams = new HashMap<>();
    final Map<String, Map<String, String>> matrix = new HashMap<>();
    final Map<String, String> generates = new HashMap<>(), controls = new HashMap<>(), elementNames = new HashMap<>();
    final Map<String, String> zhiElement = new HashMap<>();
    final Map<String, Term> terms = new HashMap<>();
    final Map<String, Relation> relations = new HashMap<>();
    final Map<String, CastMethod> methods = new HashMap<>();
    final Map<String, Map<String, String>> lookups = new HashMap<>();
    final List<JsonNode> examples = new ArrayList<>();
    final Map<String, Long> toneValues = new HashMap<>();
    final List<MeihuaRule> tiYong = new ArrayList<>(), topics = new ArrayList<>(), practice = new ArrayList<>();
    final Map<Meihua.Topic, List<MeihuaRule>> byTopic = new EnumMap<>(Meihua.Topic.class);
    final Map<Meihua.Topic, TopicInfo> topicInfo = new EnumMap<>(Meihua.Topic.class);
    String tones, leftStrokes;

    public MeihuaLoader(String root) { this.root = root.endsWith("/") ? root : root + "/"; }

    private static RuleLoadException fail(String msg) { return new RuleLoadException("梅花易数规则库校验失败: " + msg); }
    private static void check(boolean ok, String msg) { if (!ok) throw fail(msg); }

    private static String str(JsonNode n, String k, String where) {
        JsonNode v = n.get(k);
        check(v != null && v.isTextual() && !v.asText().isBlank(), where + " 缺少 " + k);
        return v.asText();
    }

    private static List<String> strs(JsonNode n, String where) {
        check(n != null && n.isArray() && !n.isEmpty(), where + " 应为非空数组");
        List<String> l = new ArrayList<>();
        n.forEach(x -> l.add(x.asText()));
        return List.copyOf(l);
    }

    private String read(String rel) {
        Resource r = new DefaultResourceLoader().getResource(root + rel);
        check(r.exists(), "文件不存在 " + rel);
        try (InputStream in = r.getInputStream()) {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(in.readAllBytes())).toString();
        } catch (IOException e) {
            throw fail("无法按 UTF-8 读取 " + rel + ": " + e.getMessage());
        }
    }

    private JsonNode json(String rel) {
        try {
            JsonNode n = om.readTree(read("rules/" + rel));
            check(n != null && n.isObject(), rel + " 不是 JSON 对象");
            String v = n.has("dictVersion") ? n.path("dictVersion").asText() : n.path("ruleSetVersion").asText();
            check("1.0.0".equals(v), rel + " 版本不符: " + v);
            return n;
        } catch (IOException e) {
            throw fail("JSON 解析失败 " + rel + ": " + e.getMessage());
        }
    }

    public MeihuaRuleSet load() {
        try {
            for (String s : BOOKS.keySet()) sources.put(s, read("sources/" + s).split("\\r?\\n", -1));
            JsonNode cast = json("core/casting_methods.json");
            JsonNode tri = json("dict/trigrams_8.json");
            JsonNode hex = json("dict/hexagrams_64.json");
            JsonNode ty = json("core/ti_yong_rules.json");
            JsonNode tp = json("core/topics_18.json");
            JsonNode yq = json("practice/yingqi_and_waiying.json");
            disclaimer = str(ty, "disclaimer", "ti_yong_rules.json");
            for (JsonNode d : List.of(cast, tri, hex, ty, tp)) countAndVerify(d, "引用");
            loadTables(cast);
            loadTrigrams(tri, cast.at("/tables/trigramsTable/rows"));
            loadHexagrams(hex, cast.path("hexagrams"));
            loadMethods(cast);
            loadSeasons(ty.path("seasonalModel"));
            loadTiYong(ty);
            loadTopics(tp);
            loadPractice(yq);
            redact();
            tones = read("chars/tones.txt").strip();
            leftStrokes = read("chars/left-strokes.txt").strip();
            check(tones.length() == CHARS && tones.matches("[0-4]+"), "声调表无效");
            check(leftStrokes.length() == CHARS, "单字拆分表无效");
            return new MeihuaRuleSet(this);
        } catch (RuleLoadException e) {
            log.error(e.getMessage());
            throw e;
        } catch (RuntimeException e) {
            RuleLoadException x = fail(e.toString());
            log.error(x.getMessage());
            throw x;
        }
    }

    private static boolean held(MeihuaRule r) {
        Conclusion c = r.view();
        var w = com.foresight.output.ModernRewrites.MEIHUA;
        return REDLINE.withhold(r.id(), com.foresight.output.ContentRedline.texts(c.citations(), w.apply(c.title()), w.apply(c.text()), w.apply(c.plainText())));
    }

    private void redact() {
        for (MeihuaRule r : tiYong) if (r.category().equals("ti_yong_relation")) REDLINE.require(r.id(), r.view().title(), r.view().text());
        tiYong.removeIf(MeihuaLoader::held);
        practice.removeIf(MeihuaLoader::held);
        Set<String> gone = new HashSet<>();
        for (MeihuaRule r : topics) if (held(r)) gone.add(r.id());
        if (gone.isEmpty()) return;
        topics.removeIf(r -> gone.contains(r.id()));
        byTopic.forEach((t, l) -> {
            l.removeIf(r -> gone.contains(r.id()));
            TopicInfo i = topicInfo.get(t);
            topicInfo.put(t, new TopicInfo(i.code(), i.title(), i.ignoreTiYong(), i.order(), i.ruleCode(), i.topicCode(),
                    i.topic(), i.name(), i.usesTiYong(), i.chapter(), i.roles(), i.plainText(), l.size()));
        });
    }

    private static final com.foresight.output.ContentRedline REDLINE = com.foresight.output.ContentRedline.of("meihua");

    // ------------------------------------------------------------------ citations

    private void countAndVerify(JsonNode n, String where) {
        if (n.isObject()) {
            if (n.has("id")) where = n.get("id").asText();
            for (var e : n.properties()) {
                if (e.getKey().equals("citations") && e.getValue().isArray()) {
                    for (JsonNode c : e.getValue()) { cite(c, where); citationCount++; }
                } else countAndVerify(e.getValue(), where);
            }
        } else if (n.isArray()) {
            for (JsonNode c : n) countAndVerify(c, where);
        }
    }

    private Citation cite(JsonNode c, String where) {
        String src = str(c, "source", where), quote = str(c, "quote", where);
        String chapter = str(c, c.has("chapter") ? "chapter" : "section", where);
        String[] lines = sources.get(src);
        check(lines != null, where + " 引文来源未知: " + src);
        int a = c.path("lineStart").asInt(), b = c.path("lineEnd").asInt();
        check(a >= 1 && a <= b && b <= lines.length, where + " 引文行号无效");
        String seg = String.join("\n", Arrays.asList(lines).subList(a - 1, b));
        check(seg.contains(quote), where + " 引文与原文不符（" + src + " 第" + a + "行）");
        return new Citation(c.has("book") ? str(c, "book", where) : BOOKS.get(src), chapter, a, b, quote, null, src, null);
    }

    private List<Citation> cites(JsonNode n, String where) {
        JsonNode arr = n.get("citations");
        check(arr != null && arr.isArray() && !arr.isEmpty(), where + " 缺少引文");
        List<Citation> l = new ArrayList<>();
        arr.forEach(c -> l.add(cite(c, where)));
        return List.copyOf(l);
    }

    /** 实务规则只有出处说明，正文含整理表述。引文取正文中能在所注行号内逐字找到的最长片段。 */
    private Citation practiceCite(JsonNode r, String id) {
        String book = str(r, "sourceBook", id), note = str(r, "sourceNote", id);
        check(book.contains(CANON), id + " 出处未包含原典");
        Matcher m = LINES.matcher(note);
        check(m.find(), id + " 出处缺少原典行号");
        int a = Integer.parseInt(m.group(2)), b = m.group(3) == null ? a : Integer.parseInt(m.group(3));
        check(a >= 1 && a <= b && b <= sources.get(CANON).length, id + " 出处行号无效");
        String chapter = m.group(1).strip();
        if (chapter.startsWith("原典")) chapter = chapter.substring(2);
        if (chapter.isEmpty()) chapter = a < 400 ? "卷一" : "原典";
        String text = str(r, "text", id);
        String[] lines = sources.get(CANON);
        Matcher all = Pattern.compile("第(\\d+)(?:至(\\d+))?行").matcher(note);
        List<Integer> refs = new ArrayList<>();
        while (all.find()) {
            int x = Integer.parseInt(all.group(1)), y = all.group(2) == null ? x : Integer.parseInt(all.group(2));
            check(x >= 1 && x <= y && y <= lines.length, id + " 出处行号无效");
            for (int i = x; i <= y; i++) refs.add(i);
        }
        String best = "";
        int at = a;
        for (String sep : new String[]{"[。；]", "[，。；：？！「」]"}) {
            for (String frag : text.split(sep)) {
                if (frag.length() < 5 || frag.length() <= best.length()) continue;
                for (int i : refs) if (lines[i - 1].contains(frag)) { best = frag; at = i; break; }
            }
            if (!best.isEmpty()) break;
        }
        check(!best.isEmpty(), id + " 在所注行号内找不到可对照的原文");
        return new Citation(BOOK, chapter, at, at, best, note, CANON, null);
    }

    // ------------------------------------------------------------------ dictionaries

    private static void copy(JsonNode n, Map<String, String> into, String where) {
        check(n.isObject() && !n.isEmpty(), where + " 缺失");
        n.properties().forEach(e -> into.put(e.getKey(), e.getValue().asText()));
    }

    private void loadTables(JsonNode cast) {
        JsonNode fe = cast.at("/tables/fiveElements");
        copy(fe.path("generates"), generates, "generates");
        copy(fe.path("controls"), controls, "controls");
        copy(fe.path("elements"), elementNames, "elements");
        for (String e : ELEMENTS) {
            check(ELEMENTS.contains(generates.get(e)) && ELEMENTS.contains(controls.get(e)) && elementNames.containsKey(e), "五行表不全: " + e);
            Map<String, String> row = new HashMap<>();
            copy(fe.path("relationMatrix").path(e), row, "relationMatrix." + e);
            for (String o : ELEMENTS) check(RELATIONS.contains(row.get(o)), "生克矩阵不全: " + e + "/" + o);
            matrix.put(e, row);
        }
        JsonNode br = cast.at("/tables/earthlyBranches/rows");
        check(br.size() == 12, "地支表应为 12 项");
        for (int i = 0; i < 12; i++) {
            JsonNode z = br.get(i);
            check(ZHI.get(i).equals(z.path("zhi").asText()) && z.path("num").asInt() == i + 1
                    && ELEMENTS.contains(z.path("element").asText()), "地支表无效: " + ZHI.get(i));
            zhiElement.put(ZHI.get(i), z.get("element").asText());
        }
        cast.path("lookups").properties().forEach(e -> {
            Map<String, String> m = new HashMap<>();
            copy(e.getValue(), m, e.getKey());
            check(CODES.containsAll(m.values()), "对照表含未知卦: " + e.getKey());
            lookups.put(e.getKey(), m);
        });
        check(lookups.containsKey("directionToTrigram") && Set.copyOf(lookups.get("directionToTrigram").values()).size() == 8, "后天方位表不全");
        check(lookups.containsKey("colorToTrigram"), "颜色表缺失");
    }

    private void loadTrigrams(JsonNode tri, JsonNode rows) {
        JsonNode arr = tri.path("trigrams");
        check(arr.isArray() && arr.size() == 8 && tri.path("count").asInt() == 8, "八卦应载入 8 项，实为 " + arr.size());
        check(rows.size() == 8, "先天八卦数表应为 8 项");
        Set<String> bins = new HashSet<>();
        for (int i = 0; i < 8; i++) {
            JsonNode t = arr.get(i), row = rows.get(i);
            String w = "八卦#" + (i + 1);
            int num = t.path("number").asInt();
            String name = str(t, "name", w), sym = str(t, "symbol", w), bin = str(t, "binary", w), el = str(t, "element", w);
            StringBuilder rb = new StringBuilder();
            row.path("lines").forEach(x -> rb.append(x.asInt()));
            String code = CODES.get(i);
            check(num == i + 1 && row.path("number").asInt() == num && code.equals(row.path("code").asText()), w + " 先天数或代码无效");
            check(bin.matches("[01]{3}") && bin.contentEquals(rb) && bins.add(bin), w + " 爻码无效");
            check(ELEMENTS.contains(el) && el.equals(row.path("element").asText()) && name.equals(row.path("name").asText()), w + " 与起卦表不一致");
            Map<String, List<String>> cats = new LinkedHashMap<>();
            t.path("categories").properties().forEach(e -> cats.put(e.getKey(), REDLINE.filter("trigram." + code, strs(e.getValue(), w + "." + e.getKey()))));
            check(!cats.isEmpty(), w + " 缺少类象");
            String elName = str(t, "elementName", w), yy = str(t, "yinYang", w), dir = str(t, "houtianDirection", w);
            String dirCode = str(row, "houtianDirection", w), nat = str(t, "nature", w), fam = str(t, "familyRole", w);
            Trigram view = new Trigram(code, num, name, sym, bin, el, elName, yy, dir, dirCode, nat, fam);
            TrigramInfo info = new TrigramInfo(num, code, name, sym, bin, el, elName, yy, str(t, "xiantianDirection", w), dir, dirCode,
                    str(t, "season", w), nat, fam, strs(row.get("timing"), w), strs(row.get("numbers"), w),
                    Collections.unmodifiableMap(cats), REDLINE.strip("trigram." + code, str(t, "text", w)),
                    REDLINE.strip("trigram." + code, str(t, "plainText", w)), REDLINE.strip("trigram." + code, cites(t, w)));
            guas.add(new Gua(num, code, el, bin, view, info));
        }
    }

    private Gua gua(JsonNode n, String w) {
        int i = n.path("number").asInt();
        check(i >= 1 && i <= 8, w + " 上下卦无效");
        return guas.get(i - 1);
    }

    private void loadHexagrams(JsonNode hex, JsonNode names) {
        JsonNode obj = hex.path("hexagrams");
        check(obj.isObject() && obj.size() == 64 && hex.path("count").asInt() == 64, "六十四卦应载入 64 项，实为 " + obj.size());
        Map<String, String> castNames = new HashMap<>();
        names.forEach(h -> castNames.put((CODES.indexOf(h.path("upper").asText()) + 1) + "-" + (CODES.indexOf(h.path("lower").asText()) + 1), h.path("name").asText()));
        Set<Integer> kw = new HashSet<>();
        for (var e : obj.properties()) {
            String k = e.getKey();
            JsonNode h = e.getValue();
            Gua u = gua(h.path("upperTrigram"), k), l = gua(h.path("lowerTrigram"), k);
            check(k.equals(u.number() + "-" + l.number()) && k.equals(h.path("key").asText()), "六十四卦键无效: " + k);
            String bin = str(h, "binary", k), name = str(h, "name", k), level = str(h, "level", k);
            check(bin.equals(l.binary() + u.binary()), k + " 爻码与上下卦不符");
            check(name.equals(castNames.get(k)), k + " 卦名与起卦表不一致");
            check(Set.of("GOOD", "FAIR", "MIXED", "CAUTION").contains(level), k + " level 无效");
            int n = h.path("kingWenNumber").asInt();
            check(n >= 1 && n <= 64 && kw.add(n), k + " 卦序无效");
            cites(h, k);
            REDLINE.require("hexagram." + k, h.path("summary").asText(), h.path("plainText").asText());
            hexagrams.put(k, new Hexagram(k, n, name, str(h, "fullName", k), bin, bin.chars().map(c -> c - '0').boxed().toList(),
                    u.view(), l.view(), str(h, "guaci", k), str(h, "summary", k), str(h, "plainText", k), level, strs(h.get("keywords"), k)));
        }
    }

    // ------------------------------------------------------------------ casting

    private Formula formula(JsonNode n, String w) {
        String op = str(n, "op", w);
        switch (op) {
            case "SUM_MOD" -> {
                int mod = n.path("modulus").asInt();
                check((mod == 8 || mod == 6) && n.path("zeroAs").asInt() == mod, w + " 取模参数无效");
                return new Formula(op, strs(n.get("terms"), w), mod, mod, null, null, null);
            }
            case "LOOKUP" -> {
                String table = str(n, "table", w);
                check(table.equals("identity") || lookups.containsKey(table), w + " 未知对照表");
                return new Formula(op, List.of(), 8, 8, str(n, "input", w), table, null);
            }
            case "CONST" -> {
                String c = str(n, "value", w);
                check(CODES.contains(c), w + " 未知卦");
                return new Formula(op, List.of(), 8, 8, null, null, c);
            }
            default -> throw fail(w + " 未知公式 " + op);
        }
    }

    private void loadMethods(JsonNode cast) {
        boolean huOk = false;
        for (JsonNode a : cast.path("algorithms")) {
            if (!a.path("id").asText().equals("alg_hu_gua")) continue;
            JsonNode ex = a.path("qianKunException");
            huOk = "[2,3,4]".equals(a.at("/lowerHu/lines").toString()) && "[3,4,5]".equals(a.at("/upperHu/lines").toString())
                    && ex.path("enabledByDefault").asBoolean() && "BIAN".equals(ex.path("sourceHexagram").asText())
                    && Set.copyOf(strs(ex.at("/appliesWhen/trigramIn"), "互卦")).equals(Set.of("QIAN", "KUN"));
        }
        check(huOk, "互卦算法与引擎不一致");
        for (JsonNode m : cast.path("methods")) {
            String id = str(m, "id", "起卦法");
            if (m.path("kind").asText().equals("DISPATCH")) continue;
            JsonNode tv = m.path("toneValues");
            Map<String, Integer> map = null;
            if (m.at("/split/map").isTextual()) {
                map = new HashMap<>();
                for (var e : m.path(m.at("/split/map").asText()).properties()) map.put(e.getKey(), e.getValue().asInt());
            }
            tv.properties().forEach(e -> toneValues.put(e.getKey(), e.getValue().asLong()));
            List<MeihuaCondition> rej = new ArrayList<>();
            List<String> why = new ArrayList<>();
            for (JsonNode r : m.path("rejectWhen")) {
                rej.add(cond(r, Set.of(r.path("path").asText()), id));
                why.add(str(r, "reason", id));
            }
            methods.put(id, new CastMethod(id, str(m, "title", id), str(m, "tradition", id), str(m, "basis", id),
                    m.at("/split/from").asText(null), map, formula(m.path("upper"), id), formula(m.path("lower"), id),
                    formula(m.path("moving"), id), rej, why));
        }
        for (String id : REQUIRED_METHODS) check(methods.containsKey(id), "缺少起卦法 " + id);
        cast.path("examples").forEach(e -> { check(methods.containsKey(e.path("methodId").asText()), "占例引用未知起卦法"); examples.add(e); });
        check(examples.size() == 14, "起卦占例应为 14 个，实为 " + examples.size());
    }

    private void loadSeasons(JsonNode model) {
        for (JsonNode t : model.path("terms")) {
            String w = str(t, "term", "月令");
            Map<String, String> st = new HashMap<>(), five = new HashMap<>();
            for (String s : List.of("WANG", "SHUAI", "PING")) strs(t.get(s), w).forEach(c -> st.put(c, s));
            copy(t.path("supplementaryFiveStates"), five, w);
            String el = str(t, "rulingElement", w);
            check(ELEMENTS.contains(el) && st.keySet().containsAll(CODES) && five.keySet().containsAll(ELEMENTS), w + " 旺衰表不全");
            Term term = new Term(w, str(t, "name", w), el, st, five);
            for (String z : strs(t.get("branches"), w)) check(ZHI.contains(z) && terms.put(z, term) == null, w + " 月支无效");
        }
        check(terms.size() == 12, "月令旺衰表未覆盖十二支");
    }

    // ------------------------------------------------------------------ rules

    private static MeihuaCondition cond(JsonNode n, Set<String> paths, String id) {
        try { return MeihuaCondition.parse(n, paths); }
        catch (IllegalArgumentException e) { throw fail("规则 " + id + ": " + e.getMessage()); }
    }

    private static JsonNode rules(JsonNode doc, int expected, String f) {
        JsonNode r = doc.path("rules");
        check(r.isArray() && r.size() == expected, f + " 应载入 " + expected + " 条规则，实为 " + r.size());
        return r;
    }


    private MeihuaRule rule(JsonNode r, JsonNode doc, String catField, boolean verbatim) {
        String id = str(r, "id", "规则");
        check(ids.add(id), "规则 id 重复: " + id);
        String level = str(r, "level", id), text = str(r, "text", id), cat = str(r, catField, id);
        check(doc.path("levels").has(level), id + " level 无效: " + level);
        List<Citation> cs = verbatim ? cites(r, id) : List.of(practiceCite(r, id));
        if (verbatim) check(cs.stream().anyMatch(c -> text.equals(c.quote())), id + " 正文与引文不一致");
        Conclusion v = new Conclusion(id, str(r, "title", id), level, text, str(r, "plainText", id), cs, cat);
        return new MeihuaRule(id, cat, r.path("priority").asInt(0), cond(r.get("when"), MeihuaFeatures.PATHS, id), v);
    }

    private static final Comparator<MeihuaRule> BY_PRIORITY = Comparator.comparingInt(MeihuaRule::priority).reversed();

    private void loadTiYong(JsonNode d) {
        for (JsonNode r : rules(d, TI_YONG, "ti_yong_rules.json")) {
            MeihuaRule x = rule(r, d, "category", true);
            check(d.path("categories").has(x.category()), x.id() + " 分类未知");
            tiYong.add(x);
            if (x.category().equals("ti_yong_relation")) {
                String code = r.at("/when/all/0/value").asText();
                check(RELATIONS.contains(code), x.id() + " 体用关系无效");
                Conclusion c = x.view();
                relations.put(code, new Relation(code, c.title(), c.level(), c.title(), c.text()));
            }
        }
        check(relations.size() == 5, "体用五种关系不全");
        tiYong.sort(BY_PRIORITY);
    }

    private void loadTopics(JsonNode d) {
        for (JsonNode r : rules(d, TOPICS, "topics_18.json")) {
            MeihuaRule x = rule(r, d, "kind", true);
            Meihua.Topic t = Meihua.Topic.parse(str(r, "topicCode", x.id()));
            check(t != null && t.ruleCode != null && t.title.equals(r.path("topic").asText()), x.id() + " 专题无效");
            topics.add(x);
            byTopic.computeIfAbsent(t, k -> new ArrayList<>()).add(x);
        }
        byTopic.values().forEach(l -> l.sort(BY_PRIORITY));
        topicInfo.put(Meihua.Topic.GENERAL, new TopicInfo(Meihua.Topic.GENERAL, "综合", false, 0, null, "GENERAL", "综合", "综合", true,
                null, Map.of("ti", "问事者", "yong", "所问之事"), "不限专题，按体用生克、本互变与卦气旺衰通观一卦。", 0));
        for (JsonNode n : d.path("topics")) {
            Meihua.Topic t = Meihua.Topic.parse(str(n, "topicCode", "专题"));
            check(t != null && t.ruleCode != null && t.title.equals(n.path("topic").asText()), "专题无效: " + n.path("topic"));
            int count = byTopic.getOrDefault(t, List.of()).size();
            check(count > 0 && count == n.path("ruleCount").asInt() && n.path("usesTiYong").isBoolean(), t.title + " 专题配置无效");
            boolean use = n.get("usesTiYong").asBoolean();
            check(use == (t != Meihua.Topic.TIAN_SHI), t.title + " 体用取舍无效");
            Map<String, String> roles = new LinkedHashMap<>();
            n.path("roles").properties().forEach(e -> roles.put(e.getKey(), e.getValue().asText()));
            cites(n, t.title);
            REDLINE.require("topic." + t, n.path("plainText").asText());
            topicInfo.put(t, new TopicInfo(t, t.title, !use, n.path("order").asInt(), t.ruleCode, t.name(), t.title, t.title, use,
                    str(n, "chapter", t.title), roles.isEmpty() ? null : roles, str(n, "plainText", t.title), count));
        }
        check(topicInfo.size() == 19, "专题应为 18 类");
    }

    private void loadPractice(JsonNode d) {
        check(d.path("totalRules").asInt() == PRACTICE, "yingqi_and_waiying.json totalRules 不符");
        for (JsonNode r : rules(d, PRACTICE, "yingqi_and_waiying.json")) {
            MeihuaRule x = rule(r, d, "category", false);
            check(Set.of("yingqi", "waiying_keying", "tiyong_advanced").contains(x.category()), x.id() + " 分类未知");
            practice.add(x);
        }
    }
}

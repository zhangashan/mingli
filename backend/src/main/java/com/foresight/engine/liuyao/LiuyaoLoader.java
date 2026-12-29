package com.foresight.engine.liuyao;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.foresight.dto.Liuyao.*;
import com.foresight.engine.liuyao.Board.*;
import com.foresight.engine.liuyao.LiuyaoRuleSet.*;
import com.foresight.exception.RuleLoadException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static com.foresight.engine.liuyao.Gz.*;

/**
 * 加载并校验六爻规则库：{root}rules/、{root}sources/、{root}engine-map.json。
 * 归一化：sourceFile 统一为相对 sources/ 的路径；level 统一为 GOOD/FAIR/MIXED/CAUTION；
 * 结构化 when 直接求值，其余（自由对象与字符串说明）按 engine-map.json 转为可求值条件，未能转写者仅作说明性参考。
 */
public class LiuyaoLoader {
    public static final String DEFAULT_LOCATION = "classpath:rules/liuyao/";
    /** 与任何取值相容的通配值，用于 step、motionLayer。 */
    static final Object ANY = new Object();
    private static final Logger log = LoggerFactory.getLogger(LiuyaoLoader.class);
    static final Map<String, String> LEVELS = Map.of("GOOD", "GOOD", "FAIR", "FAIR", "MIXED", "MIXED", "CAUTION", "CAUTION",
            "auspicious", "GOOD", "neutral", "FAIR", "mixed", "MIXED", "caution", "CAUTION");
    static final Map<String, Map.Entry<String, Integer>> MODULES = new LinkedHashMap<>();
    static {
        MODULES.put("wangshuaiDongbian", Map.entry("core/wangshuai_and_dongbian.json", 174));
        MODULES.put("topics", Map.entry("topics/topics_rules.json", 120));
        MODULES.put("yingqi", Map.entry("topics/yingqi_rules.json", 36));
        MODULES.put("advanced", Map.entry("topics/advanced_techniques.json", 57));
        MODULES.put("coreSupplement", Map.entry("batch2/core_supplement.json", 141));
        MODULES.put("xiangSupplement", Map.entry("batch2/xiang_supplement.json", 68));
        MODULES.put("topicsSupplement", Map.entry("batch2/topics_supplement.json", 85));
    }
    /** Gua 级字段，启动时确认每个结构化条件字段都有实现。 */
    private static final Set<String> CONTEXT_ONLY = Set.of("withinMonth", "reZhan", "singleCandidate");
    /** 请求中无法得知的占问情境。 */
    private static final Set<String> NO_CONTEXT = Set.of("解忧", "被动代占", "心态卦", "应期卦", "特指", "无六亲可配", "限时");
    private static final Set<String> OPTIONAL = Set.of(("monthDaySupport chongheTransition shiyingRelation guaBecomes changesInto "
            + "jianyaoMove staticWeakPoint soloMove compoundMode bondIsTrue shiTrend shiRole sanhePattern sanheStaticOne sanheStatus "
            + "sanheHasKong sanheHasDuplicate sanheClashed sanheToYong sanheCoreStrong sanheSuppressed shiyongInSanhe "
            + "changedRestrained changedKongOrPo moveFunction changeOutcome targetsShiyong hasInnerOuterConflict jinTuiOneWeak "
            + "bianDayChong fanyinKind bondType dupHasShiying dupHasMoving dupHasAbnormal duplicatesSimilar feifuRelation feiTrend "
            + "movingGeneratesFu feiDisabled highLowConflict duplicateCount").split(" "));

    private final ObjectMapper om = new ObjectMapper();
    private final String root;
    private final Map<String, String> sources = new HashMap<>(), squeezed = new HashMap<>();
    private final LiuyaoRuleSet set = new LiuyaoRuleSet();
    private final Set<String> used = new HashSet<>();
    private JsonNode map;
    private final Set<String> referenceOnly = new HashSet<>();

    public LiuyaoLoader(String root) { this.root = root.endsWith("/") ? root : root + "/"; }

    private static RuleLoadException fail(String msg) { return new RuleLoadException("六爻规则库校验失败: " + msg); }
    private static void check(boolean ok, String msg) { if (!ok) throw fail(msg); }

    private static String str(JsonNode n, String k, String where) {
        JsonNode v = n.get(k);
        check(v != null && v.isTextual() && !v.asText().isBlank(), where + " 缺少 " + k);
        return v.asText();
    }
    private static JsonNode arr(JsonNode n, int size, String where) {
        check(n != null && n.isArray() && (size < 0 ? !n.isEmpty() : n.size() == size),
                where + " 应载入 " + size + " 项，实为 " + (n == null ? 0 : n.size()));
        return n;
    }
    private static List<String> strs(JsonNode n) {
        List<String> l = new ArrayList<>();
        n.forEach(x -> l.add(x.asText()));
        return List.copyOf(l);
    }

    /** 直接按名称取流，避免文件名中的全角括号、空格等被 URL 转义破坏。 */
    private String read(String rel) {
        try (InputStream in = root.startsWith("classpath:")
                ? LiuyaoLoader.class.getClassLoader().getResourceAsStream(root.substring(10).replaceFirst("^/", "") + rel)
                : Files.newInputStream(Path.of(URI.create(root)).resolve(rel))) {
            check(in != null, "文件不存在 " + rel);
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(in.readAllBytes())).toString();
        } catch (java.nio.file.NoSuchFileException e) {
            throw fail("文件不存在 " + rel);
        } catch (IOException e) {
            throw fail("无法按 UTF-8 读取 " + rel + ": " + e.getMessage());
        }
    }

    private JsonNode json(String rel) {
        try {
            JsonNode n = om.readTree(read(rel));
            check(n != null && n.isObject(), rel + " 不是 JSON 对象");
            if (rel.startsWith("rules/")) {
                String v = n.has("schemaVersion") ? n.path("schemaVersion").asText() : n.at("/meta/version").asText();
                check("1.0.0".equals(v), rel + " 版本不符: " + v);
            }
            return n;
        } catch (IOException e) {
            throw fail("JSON 解析失败 " + rel + ": " + e.getMessage());
        }
    }

    // ------------------------------------------------------------ quotes

    static String normalizeFile(String f) {
        String p = f.strip().replace('\\', '/');
        check(!p.contains("../") && !p.startsWith("/"), "非法文献路径 " + f);
        if (p.startsWith("extracted/")) p = p.substring(10);
        return p.indexOf('/') < 0 ? "第二批/" + p : p;
    }

    static String title(String file) {
        String t = file.substring(file.indexOf('/') + 1).replaceFirst("\\.txt$", "").replaceAll("\\.(doc|top)$", "")
                .replaceAll("[\\s.]+$", "").replaceAll("【[^】]*】|（\\d+页）|\\(排版\\)", "").replace("_", "").replace("--", " ");
        t = t.replaceAll(" - .*$", "").replaceAll("\\s+", " ").strip();
        return t.matches("《[^》]*》") ? t : "《" + t.replace('《', '〈').replace('》', '〉') + "》";
    }

    private static String squeeze(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!Character.isWhitespace(c) && !Character.isSpaceChar(c) && Character.getType(c) != Character.PRIVATE_USE) b.append(c);
        }
        return b.toString();
    }

    /** 逐字回源；与规则审计脚本一致，允许空白差异及以「……」节略的分段。 */
    private String verify(String rawFile, String quote, String where) {
        check(rawFile != null, where + " 缺少 sourceFile");
        String f = normalizeFile(rawFile);
        String src = sources.computeIfAbsent(f, k -> read("sources/" + k));
        set.quotes++;
        if (src.contains(quote)) return f;
        String sq = squeezed.computeIfAbsent(f, k -> squeeze(src));
        int at = 0, parts = 0;
        for (String part : quote.split("……")) {
            String p = squeeze(part);
            if (p.isEmpty()) continue;
            at = sq.indexOf(p, at);
            check(at >= 0, where + " 的引文在 " + f + " 中找不到: " + part);
            at += p.length();
            parts++;
        }
        check(parts > 0, where + " 引文为空");
        set.tolerantQuotes++;
        return f;
    }

    private void verifyAll(JsonNode n, String inherited, String where) {
        if (n.isArray()) { for (JsonNode x : n) verifyAll(x, inherited, where); return; }
        if (!n.isObject()) return;
        String f = n.hasNonNull("sourceFile") ? n.get("sourceFile").asText() : inherited;
        if (n.has("sourceQuote")) verify(f, str(n, "sourceQuote", where), where);
        for (var e : n.properties()) if (!e.getKey().equals("meta")) verifyAll(e.getValue(), f, where + "." + e.getKey());
    }

    // ------------------------------------------------------------ load

    public LiuyaoRuleSet load() {
        try {
            map = json("engine-map.json");
            referenceOnly.addAll(strs(map.path("referenceOnly")));
            loadSpec(json("rules/core/zhuanggua_spec.json"));
            JsonNode topicDoc = null;
            Map<Side, Set<String>> sides = Map.of(Side.ZHU, new HashSet<>(strs(map.at("/school/zhu"))),
                    Side.STANDARD, new HashSet<>(strs(map.at("/school/standard"))), Side.OTHER, new HashSet<>(strs(map.at("/school/other"))));
            Set<String> ids = new HashSet<>();
            Set<String> provided = new HashSet<>(OPTIONAL);
            provided.addAll(CONTEXT_ONLY);
            Analysis probe = new Analysis(new Board(set, new int[]{9, 9, 8, 7, 8, 7}, 3, 0, 0),
                    new Analysis.Ctx("wealth", 2, false, false, null, null, 0, false));
            provided.addAll(probe.g.keySet());
            probe.lines.values().forEach(v -> provided.addAll(v.keySet()));
            for (var e : MODULES.entrySet()) {
                String mod = e.getKey(), file = e.getValue().getKey();
                JsonNode d = json("rules/" + file);
                if (mod.equals("topics")) topicDoc = d;
                boolean structured = mod.equals("wangshuaiDongbian") || mod.equals("coreSupplement");
                Set<String> fields = new HashSet<>();
                if (structured) {
                    d.path("fields").fieldNames().forEachRemaining(fields::add);
                    for (String k : fields) check(provided.contains(k), file + " 的条件字段未实现: " + k);
                }
                for (JsonNode r : arr(d.get("rules"), e.getValue().getValue(), file)) {
                    String id = str(r, "id", file);
                    check(ids.add(id), "规则 id 重复: " + id);
                    Side side = Side.SHARED;
                    for (var s : sides.entrySet()) if (s.getValue().contains(id)) side = s.getKey();
                    set.rules.add(rule(r, id, mod, structured ? fields : null, side));
                }
                set.modules.put(mod, e.getValue().getValue());
            }
            for (var s : sides.values()) for (String id : s) check(ids.contains(id), "engine-map 引用未知规则 " + id);
            map.path("triggers").fieldNames().forEachRemaining(id -> check(used.contains(id), "engine-map 引用未知规则 " + id));
            for (String id : referenceOnly) check(ids.contains(id), "engine-map 引用未知规则 " + id);
            int i = 0;
            for (JsonNode t : arr(topicDoc.get("topicDefinitions"), 12, "topicDefinitions")) {
                String code = str(t, "topic", "专题"), name = str(t, "name", code), def = str(t, "defaultYongshen", code);
                int target = LiuyaoEngine.defaultTarget(code, def, null);
                String dt = LiuyaoEngine.targetName(target);
                int cnt = (int) set.rules.stream().filter(r -> code.equals(r.topic())).count();
                set.topics.put(code, new TopicInfo(code.toUpperCase(Locale.ROOT), name, dt, LiuyaoEngine.TARGET_CODES.get(target),
                        def, str(t, "description", code), code, name, t.path("yuanshen").asText(), t.path("jishen").asText(),
                        t.path("choushen").asText(), strs(t.path("auxSignals")), t.path("dialecticalNotes").asText(), i++, cnt));
            }
            for (Rule r : set.rules) check(r.topic() == null || set.topics.containsKey(r.topic()), r.id() + " 专题未知 " + r.topic());
            loadXiang();
            set.documents = sources.size();
            sources.clear();
            squeezed.clear();
            log.info("liuyao_rules_loaded version={} hexagrams={} rules={} modules={} quotes={} tolerant={} evaluated={} documents={}",
                    LiuyaoRuleSet.VERSION, set.ordered.size(), set.rules.size(), set.modules, set.quotes, set.tolerantQuotes, set.rules.stream().filter(r -> r.when() != null).count(), set.documents);
            return set;
        } catch (RuleLoadException e) {
            throw e;
        } catch (RuntimeException e) {
            throw fail(e.toString());
        }
    }

    private void loadSpec(JsonNode d) {
        verifyAll(d, null, "zhuanggua_spec");
        for (JsonNode t : arr(d.get("eightTrigrams"), 8, "eightTrigrams")) {
            int n = t.path("order").asInt();
            StringBuilder bin = new StringBuilder();
            t.path("lines").forEach(x -> bin.append(x.asInt()));
            int bits = bits(bin.toString());
            int[] br = new int[6];
            for (int i = 0; i < 6; i++) br[i] = zi(t.path(i < 3 ? "innerBranches" : "outerBranches").get(i % 3).asText());
            String name = str(t, "name", "八卦");
            Trigram v = new Trigram(n, name, t.path("symbol").asText(), bin.toString(), t.path("element").asText(), t.path("nature").asText());
            set.tri[n] = new Tri(n, name, bits, wi(v.element()), gi(t.path("innerStem").asText()), gi(t.path("outerStem").asText()), br, v);
        }
        for (int z = 0; z < 12; z++) {
            JsonNode y = d.path("yuejianRichen");
            check(elem(z) == wi(y.path("branchElement").path(zhi(z)).asText()) && he(z) == zi(y.path("he").path(zhi(z)).asText())
                    && chong(z) == zi(y.path("chong").path(zhi(z)).asText()), "地支表不符 " + zhi(z));
            for (int e = 0; e < 5; e++)
                check(zhi(z).equals(d.at("/twelveStagesAndTombs/fiveElements/table").path(wx(e)).path(stage(e, z)).asText()), "长生表不符 " + wx(e));
            if (advance(z) >= 0) check(zhi(advance(z)).equals(d.at("/dongbian/advance").path(zhi(z)).asText()), "进神表不符");
        }
        for (int s = 0; s < 10; s++)
            check(LIUSHEN.get(SPIRIT_START[s]).equals(d.at("/sixSpirits/startByDayStem").path(gan(s)).asText()), "六神表不符");
        for (JsonNode x : arr(d.at("/xunkong/xunList"), 6, "xunList"))
            for (String day : strs(x.get("days"))) {
                int o = xunOffset(GAN.indexOf(day.charAt(0)), ZHI.indexOf(day.charAt(1)));
                check(strs(x.get("kong")).equals(List.of(zhi((o + 10) % 12), zhi((o + 11) % 12))), "旬空表不符 " + day);
            }
        for (JsonNode x : d.at("/fushenFeishen/relations")) set.tendencies.put(x.path("name").asText(), x.path("tendency").asText());
        Map<String, Tri> byName = new HashMap<>();
        for (int n = 1; n <= 8; n++) byName.put(set.tri[n].name(), set.tri[n]);
        for (JsonNode h : arr(d.get("sixtyFourHexagrams"), 64, "sixtyFourHexagrams")) {
            String id = str(h, "id", "卦");
            Tri up = byName.get(h.path("upperTrigram").asText()), lo = byName.get(h.path("lowerTrigram").asText()), pal = byName.get(h.path("palace").asText());
            int role = h.path("palaceOrder").asInt();
            JsonNode der = d.at("/najiaTable/palaceDerivation").get(role - 1);
            int bits = pal.bits() * 9;
            for (JsonNode p : der.path("flippedFromPure")) bits ^= 1 << (p.asInt() - 1);
            int shi = der.path("shiPosition").asInt(), ying = (shi + 2) % 6 + 1;
            check(bits == (lo.bits() | up.bits() << 3) && bits == bits(h.path("binary").asText()) && set.gua[bits] == null, id + " 宫序推导不符");
            Gua g0 = new Gua(id, "", "", bits, up, lo, pal, role, "", shi, ying, null);
            check(shi == h.path("shiPosition").asInt() && ying == h.path("yingPosition").asInt() && pal.elem() == wi(h.path("palaceElement").asText())
                    && g0.liuchong() == h.path("isLiuChong").asBoolean() && g0.liuhe() == h.path("isLiuHe").asBoolean()
                    && g0.youhun() == h.path("isYouhun").asBoolean() && g0.guihun() == h.path("isGuihun").asBoolean(), id + " 卦属性不符");
            for (JsonNode y : arr(h.get("yaoList"), 6, id)) {
                int p = y.path("position").asInt(), e = elem(g0.branch(p));
                check(g0.bit(p) == y.path("yinYang").asInt() && gan(g0.stem(p)).equals(y.path("stem").asText())
                        && zhi(g0.branch(p)).equals(y.path("branch").asText()) && LIUQIN.get(qin(pal.elem(), e)).equals(y.path("relative").asText()),
                        id + " 第" + p + "爻纳甲不符");
            }
            String key = up.number() + "-" + lo.number(), full = str(h, "name", id), sn = str(h, "shortName", id);
            HexagramInfo info = new HexagramInfo(key, id, sn, full, h.path("binary").asText(), up.name(), lo.name(), pal.name(),
                    wx(pal.elem()), h.path("palaceRole").asText(), shi, ying, g0.liuchong(), g0.liuhe(), g0.youhun(), g0.guihun());
            Gua g = new Gua(id, full, sn, bits, up, lo, pal, role, info.palaceRole(), shi, ying, info);
            set.gua[bits] = g;
            set.ordered.add(g);
            for (String k : List.of(key, id, sn, full, info.binary())) set.lookup.put(k, g);
        }
        arr(d.get("testCases"), 12, "testCases").forEach(set.testCases::add);
    }

    private static int bits(String s) {
        int v = 0;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == '1') v |= 1 << i;
        return v;
    }

    /** 几乎每卦皆中的逐爻定义类条目，只在用神、世爻上提示。 */
    private static final Set<String> BROAD = Set.of("isClashed", "hasLiuhe", "isTombBranch", "isMonthTomb", "canControlMoving",
            "monthDaySupport", "dayRelation", "stageConflict", "movePullPure", "movingCount", "targetsShiyong");

    private static String section(String mod, String cat, String id) {
        switch (mod) {
            case "topics": return "topicReadings";
            case "yingqi": return "yingqi";
            case "advanced": return "advanced";
            case "xiangSupplement": return "xiangInsights";
            case "topicsSupplement": return switch (cat) {
                case "yingqi" -> "yingqi"; case "advanced" -> "advanced"; default -> "topicReadings"; };
            default: break;
        }
        if (Set.of("LY_CORE_FF_019", "LY_CORE_FF_020", "LY_CORE_FF_021").contains(id)) return "advanced";
        if (cat.equals("core_methodology")) return id.equals("LY_CORE_FF_018") ? "wangshuai" : "advanced";
        return switch (cat) {
            case "yuejian_richen", "xunkong", "yuepo_ripo_andong", "rumu_chumu" -> "wangshuai";
            case "yingqi" -> "yingqi";
            case "quyong", "shiyong_guanxi", "jinggua_dufa", "feifu", "yinan_bianxi" -> "advanced";
            default -> "dongbian";
        };
    }

    private Rule rule(JsonNode r, String id, String mod, Set<String> fields, Side side) {
        String cat = r.has("ruleType") ? r.get("ruleType").asText() : r.has("category") ? r.get("category").asText() : str(r, "topic", id);
        String topic = r.hasNonNull("topic") ? r.get("topic").asText() : null;
        if (mod.equals("topicsSupplement") && (cat.equals("yingqi") || cat.equals("advanced")) && "general".equals(topic)) topic = null;
        String raw = str(r, "level", id);
        String level = mod.equals("xiangSupplement") && Set.of("core", "advanced", "reference").contains(raw) ? "FAIR" : LEVELS.get(raw);
        check(level != null, id + " level 无效: " + raw);
        String quote = str(r, "sourceQuote", id);
        String file = verify(str(r, "sourceFile", id), quote, id);
        set.ruleQuotes++;
        JsonNode w = r.get("when");
        check(w != null && (w.isObject() || (w.isTextual() && !w.asText().isBlank())), id + " 缺少 when");
        Condition c = null;
        String desc;
        List<String> timing = null;
        int order = 1;
        try {
            if (fields != null) {
                desc = w.path("summary").asText(null);
                boolean contextless = false, factual = false, hasRole = false, broad = false;
                for (JsonNode x : w.path("conditions")) {
                    String f = x.path("field").asText();
                    factual |= !f.equals("step") && !f.equals("motionLayer");
                    hasRole |= f.equals("role");
                    String val = x.path("value").asText("");
                    if (CONTEXT_ONLY.contains(f) || NO_CONTEXT.contains(val)) contextless = true;
                    broad |= BROAD.contains(f);
                }
                // 仅以分析阶段为条件或逐卦皆同的通用方法只作参考
                if (factual && !contextless && !referenceOnly.contains(id)) c = Condition.structured(w, fields, broad && !hasRole);
                else Condition.structured(w, fields, false);
                if (w.has("timing")) timing = strs(w.get("timing"));
                order = hasRole ? 0 : broad ? 2 : 1;
            } else {
                if (w.isTextual()) desc = w.asText();
                else {
                    StringJoiner j = new StringJoiner("；");
                    w.properties().forEach(e -> { if (!e.getValue().isBoolean() && !e.getKey().equals("conflictWith"))
                        j.add(e.getValue().isArray() ? String.join("、", strs(e.getValue())) : e.getValue().isTextual() ? e.getValue().asText() : e.getValue().toString()); });
                    desc = j.length() == 0 ? null : j.toString();
                }
                JsonNode t = map.path("triggers").get(id);
                if (t != null) {
                    c = Condition.mapped(t.asText());
                    used.add(id);
                    if (t.asText().equals("always")) order = 2;
                }
            }
        } catch (IllegalArgumentException e) {
            throw fail("规则 " + id + " 条件无效: " + e.getMessage());
        }
        return new Rule(id, mod, cat, section(mod, cat, id), topic, str(r, "title", id), level, raw, str(r, "text", id),
                str(r, "plainText", id), title(file), file, quote, c, desc, side, order, timing, r.path("timingRule").asText(null));
    }

    private void xiang(String key, String cat, String title, JsonNode n) {
        String text = n.has("text") ? n.get("text").asText() : n.path("summary").asText(n.path("coreNature").asText());
        set.xiang.put(key, new Xiang("LY-XIANG-" + n.path("id").asText(n.path("key").asText(key)), cat, title, text,
                n.path("plainText").asText(text), title(normalizeFile(n.path("sourceFile").asText())), n.path("sourceQuote").asText()));
    }

    private JsonNode named(JsonNode n) {
        if (n instanceof ObjectNode o && o.hasNonNull("sourceFile")) o.put("source", title(normalizeFile(o.get("sourceFile").asText())));
        for (JsonNode c : n) named(c);
        return n;
    }

    private void loadXiang() {
        JsonNode ls = json("rules/xiang/liushen_liuqin.json"), yw = json("rules/xiang/yaowei_and_dizhi.json"),
                ind = json("rules/xiang/wuxing_industries.json"), num = json("rules/xiang/numbers_and_guashan.json");
        for (JsonNode d : List.of(ls, yw, ind, num)) verifyAll(d, null, d.at("/meta/title").asText());
        for (JsonNode x : arr(ls.get("matrix"), 30, "六神六亲")) {
            String k = x.path("liushen").asText() + x.path("liuqin").asText();
            xiang(k, "liushen_liuqin", x.path("liushen").asText() + "临" + x.path("liuqin").asText(), x);
        }
        for (String a : LIUSHEN) for (String q : LIUQIN) check(set.xiang.containsKey(a + q), "缺少取象 " + a + q);
        for (JsonNode x : arr(yw.get("yaowei"), 6, "爻位")) xiang("pos" + x.path("position").asInt(), "yaowei", x.path("name").asText() + "取象", x);
        for (JsonNode x : arr(yw.get("dizhi"), 12, "地支")) xiang("zhi" + x.path("branch").asText(), "dizhi", "地支" + x.path("branch").asText() + "类象", x);
        int total = 0;
        for (JsonNode x : arr(ind.get("elements"), 5, "五行行业")) {
            total += x.path("industries").size();
            xiang("ind" + x.path("wuxing").asText(), "wuxing_industries", "五行属" + x.path("wuxing").asText() + "的行业", x);
        }
        check(total == 151, "行业条目应为 151，实为 " + total);
        for (JsonNode x : arr(num.at("/guashen/rules"), 16, "卦身规则")) xiang(x.path("id").asText(), "guashen", x.path("title").asText(), x);
        arr(num.at("/numbers/rules"), 13, "取数规则");
        set.xiangCounts.put("liushen", arr(ls.get("liushenOverview"), 6, "六神").size());
        set.xiangCounts.put("liushenLiuqin", 30);
        set.xiangCounts.put("yaowei", 6);
        set.xiangCounts.put("dizhi", 12);
        set.xiangCounts.put("zodiacInference", yw.at("/zodiacInference/rules").size());
        set.xiangCounts.put("industries", total);
        set.xiangCounts.put("numberRules", 13);
        set.xiangCounts.put("guashenRules", 16);
        ArrayNode tris = om.createArrayNode();
        for (int n = 1; n <= 8; n++) tris.add(om.valueToTree(set.tri[n].view()));
        Map<String, String> lv = new LinkedHashMap<>();
        lv.put("GOOD", "对所问之事偏有利"); lv.put("FAIR", "中性定义、方法或一般参考");
        lv.put("MIXED", "利弊并存或有待条件转化"); lv.put("CAUTION", "存在阻力，宜审慎");
        set.reference = new Reference(LiuyaoRuleSet.VERSION, named(ls.get("liushenOverview")), named(ls.get("matrix")),
                named(yw.get("yaowei")), named(yw.get("dizhi")), named(ind.get("elements")), ind.get("crossReference"),
                named(yw.get("zodiacInference")), named(num.get("numbers")), named(num.get("guashen")), tris,
                set.ordered.stream().map(Gua::info).toList(),
                set.rules.stream().filter(x -> x.when() == null).map(x -> x.view(List.of())).toList(), lv);
    }
}

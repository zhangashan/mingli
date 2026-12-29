package com.foresight.engine.qiongtong;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.foresight.domain.Times;
import com.foresight.dto.Citation;
import com.foresight.dto.TiaoHou;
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

import static com.foresight.engine.qiongtong.QtTables.*;

/** 加载并严格校验穷通调候规则库，口径与 verify_qiongtong.py 一致。 */
public class QtLoader {
    private static final Logger log = LoggerFactory.getLogger(QtLoader.class);
    public static final String BOOK = "穷通宝鉴评注";
    public static final String DEFAULT_LOCATION = "classpath:rules/qiongtong/";
    static final Set<String> PLACEHOLDERS = Set.of("dayStem", "monthBranch", "monthName", "luck");
    private static final Pattern PH = Pattern.compile("\\{([^}]*)}");
    private static final Pattern REDLINE = Pattern.compile(String.join("|",
            "神煞", "桃花", "咸池", "空亡", "天乙", "贵人", "驿马", "华盖", "红艳", "禄马", "孤辰", "寡宿", "魁罡",
            "夭", "死", "身亡", "亡身", "不禄", "寿", "丧", "命决难延", "不得善终", "早逝",
            "淫", "娼", "克夫", "刑夫", "女命", "妇命", "长舌", "尼寡", "孤寡",
            "残疾", "瞽", "目疾", "僧道", "盗贼",
            "命：", "命:", "总统", "总督", "尚书", "巡抚", "皇帝", "光绪", "乾隆", "咸丰", "同治"));
    private static final Pattern CITE_REDLINE = Pattern.compile("夭|淫|娼|克夫|刑夫|女命|桃花|咸池|空亡|神煞|残疾|僧道|不禄|身亡");
    private static final Comparator<QtRuleSet.Rule> ORDER = Comparator.comparingInt(QtRuleSet.Rule::priority).reversed()
            .thenComparing(QtRuleSet.Rule::id);

    private record Section(String chapter, int lineStart, int lineEnd) {}

    private final ObjectMapper om = new ObjectMapper();
    private final String base;
    private String[] src;
    private int citations;

    public QtLoader(String base) { this.base = base.endsWith("/") ? base : base + "/"; }

    public QtRuleSet load() {
        try {
            return doLoad();
        } catch (RuleLoadException e) {
            throw e;
        } catch (RuntimeException e) {
            throw fail("规则库格式错误: " + e);
        }
    }

    private QtRuleSet doLoad() {
        citations = 0;
        JsonNode man = json("rules/manifest.json");
        String version = text(man, "ruleSetVersion");
        if (blank(version)) throw fail("manifest.json 缺少 ruleSetVersion");
        if (!"TIAO_HOU".equals(text(man, "mode"))) throw fail("manifest.mode 应为 TIAO_HOU");
        JsonNode sources = man.path("sources");
        if (!sources.isObject() || sources.size() != 1 || !sources.path(BOOK).isTextual()) throw fail("manifest.sources 应仅含 " + BOOK);
        String raw = new String(bytes(rel(sources.get(BOOK).asText())), StandardCharsets.UTF_8);
        if (raw.startsWith("\uFEFF")) raw = raw.substring(1);
        String[] lines = raw.split("\\r?\\n", -1);
        src = new String[lines.length];
        for (int i = 0; i < lines.length; i++) src[i] = strip(lines[i]);

        JsonNode ls = man.path("levelScore");
        for (QtGrade g : QtGrade.values())
            if (!ls.path(g.label).isInt() || ls.get(g.label).intValue() != g.levelScore) throw fail("manifest.levelScore 与规范不符");

        String matrixPath = text(man, "matrix");
        JsonNode matrix = json(rel(blank(matrixPath) ? "../tiao-hou-matrix.json" : matrixPath));
        if (!version.equals(text(matrix, "ruleSetVersion"))) throw fail("总表与 manifest 版本不一致");
        if (!"TIAO_HOU".equals(text(matrix, "mode"))) throw fail("总表 mode 应为 TIAO_HOU");
        JsonNode entries = matrix.path("entries");
        if (!entries.isArray()) throw fail("总表缺少 entries");

        Map<String, QtRuleSet.Cell> draft = new LinkedHashMap<>();
        Map<String, List<Section>> sections = new HashMap<>();
        for (JsonNode e : entries) {
            String d = text(e, "dayStem"), m = text(e, "monthBranch");
            String o = "总表" + d + m;
            if (!isGan(d) || m == null || !MONTHS.contains(m)) throw fail(o + ": 日干或月令非法");
            String key = cellKey(d, m);
            if (draft.containsKey(key)) throw fail(o + ": 重复");
            String monthName = text(e, "monthName");
            if (!MONTH_NAMES.get(MONTHS.indexOf(m)).equals(monthName)) throw fail(o + ": monthName 错误");
            String climate = checkedText(o, "climate", e);
            List<String> pri = stems(o, e, "primaryStems", false), sec = stems(o, e, "secondaryStems", true), tab = stems(o, e, "tabooStems", true);
            Set<String> all = new HashSet<>(pri);
            all.addAll(sec); all.addAll(tab);
            if (all.size() != pri.size() + sec.size() + tab.size()) throw fail(o + ": 用神与忌神数组重叠");
            JsonNode cp = e.path("corePrinciple");
            var principle = new TiaoHou.CorePrinciple(checkedText(o, "classical", cp), checkedText(o, "plain", cp));
            JsonNode sr = e.path("sourceRef");
            JsonNode secs = sr.path("sections");
            if (!BOOK.equals(text(sr, "book")) || blank(text(sr, "chapter")) || !secs.isArray() || secs.isEmpty()) throw fail(o + ": sourceRef 无效");
            if (!range(sr)) throw fail(o + ": sourceRef 行号无效");
            List<Section> ss = new ArrayList<>();
            for (JsonNode s : secs) {
                if (blank(text(s, "chapter")) || !range(s)) throw fail(o + ": sourceRef.sections 无效");
                ss.add(new Section(text(s, "chapter"), s.get("lineStart").intValue(), s.get("lineEnd").intValue()));
            }
            sections.put(key, ss);
            List<Citation> cs = cites(o, e.get("citations"), ss);
            draft.put(key, new QtRuleSet.Cell(d, m, monthName, climate, pri, sec, tab, principle, cs, List.of(), List.of(), false));
        }
        for (String g : GAN) for (String m : MONTHS) if (!draft.containsKey(cellKey(g, m))) throw fail("总表缺少 " + g + m);

        JsonNode files = man.path("files");
        if (!files.isArray() || files.size() != 10) throw fail("manifest.files 与十天干文件不一致");
        List<QtRuleSet.Rule> rules = new ArrayList<>();
        Map<String, List<QtRuleSet.Rule>> byCell = new HashMap<>();
        Set<String> halfCells = new HashSet<>();
        Set<String> ids = new HashSet<>();
        Map<String, String> seenWhen = new HashMap<>();
        for (int i = 0; i < 10; i++) {
            String fn = String.format("%02d-%s.json", i + 1, PINYIN.get(i).toLowerCase(Locale.ROOT));
            if (!fn.equals(files.get(i).asText())) throw fail("manifest.files 与十天干文件不一致");
            JsonNode arr = json("rules/" + fn);
            if (!arr.isArray() || arr.isEmpty()) throw fail(fn + " 不是非空数组");
            if (man.path("ruleCounts").path(fn).asInt(-1) != arr.size()) throw fail(fn + ": manifest 计数不符");
            for (JsonNode r : arr) {
                String id = text(r, "id");
                if (blank(id)) throw fail(fn + ": 规则缺少 id");
                if (!ids.add(id)) throw fail("重复 id " + id);
                String d = text(r, "dayStem"), m = text(r, "monthBranch");
                if (!GAN.get(i).equals(d)) throw fail(id + ": 日干与文件 " + fn + " 不符");
                if (m == null || !MONTHS.contains(m)) throw fail(id + ": 日干月令非法");
                String key = cellKey(d, m);
                List<Citation> cs = cites(id, r.get("citations"), sections.get(key));
                if (!id.matches("QT-" + cellCode(d, m) + "-\\d{2}")) throw fail(id + ": id 格式不符");
                JsonNode p = r.path("priority");
                if (!p.isInt() || p.intValue() < 0 || p.intValue() > 100) throw fail(id + ": priority 非法");
                QtCategory cat = QtCategory.of(text(r, "category"));
                if (cat == null) throw fail(id + ": category 非法");
                QtGrade grade = QtGrade.of(text(r, "level"));
                if (grade == null) throw fail(id + ": level 非法");
                String tt = checkedText(id, "textTemplate", r), pt = checkedText(id, "plainTextTemplate", r);
                JsonNode w = r.get("when");
                Set<String> used = new HashSet<>();
                QtCondition cond;
                try { cond = QtCondition.compile(w, m, used); }
                catch (IllegalArgumentException ex) { throw fail(id + ": " + ex.getMessage()); }
                if (!QtCondition.feasible(d, m, w)) throw fail(id + ": 透干条件按五虎遁、五鼠遁无法成立");
                boolean luck = used.stream().anyMatch(QtCondition.LUCK_KEYS::contains);
                if (luck != (cat == QtCategory.luck_guidance)) throw fail(id + ": 岁运条件与 luck_guidance 类别不一致");
                String prev = seenWhen.putIfAbsent(key + canonical(w), id);
                if (prev != null) throw fail(id + ": 与 " + prev + " 条件重复");
                if (used.contains("monthHalf")) halfCells.add(key);
                var rule = new QtRuleSet.Rule(id, d, m, p.intValue(), cat, grade, cond, tt, pt, cs);
                rules.add(rule);
                byCell.computeIfAbsent(key, k -> new ArrayList<>()).add(rule);
            }
        }
        if (man.path("totalRules").asInt(-1) != rules.size()) throw fail("manifest.totalRules 不符");
        com.foresight.output.ContentRedline redline = com.foresight.output.ContentRedline.of("qiongtong");
        for (QtRuleSet.Cell c : draft.values())
            redline.require("总表" + c.dayStem() + c.monthBranch(), com.foresight.output.ContentRedline.texts(c.citations(), c.climate(), c.corePrinciple().classical(), c.corePrinciple().plain()));
        Set<String> held = new HashSet<>();
        for (QtRuleSet.Rule r : rules) {
            if (redline.withhold(r.id(), com.foresight.output.ContentRedline.texts(r.citations(), r.textTemplate(), r.plainTextTemplate()))) {
                held.add(r.id());
                citations -= r.citations().size();
            }
        }
        rules.removeIf(r -> held.contains(r.id()));

        Map<String, QtRuleSet.Cell> cells = new LinkedHashMap<>();
        for (var e : draft.entrySet()) {
            List<QtRuleSet.Rule> rs = byCell.getOrDefault(e.getKey(), List.of());
            if (rs.size() < 3) throw fail(e.getKey() + ": 规则少于 3 条");
            List<QtRuleSet.Rule> sorted = rs.stream().filter(r -> !held.contains(r.id())).sorted(ORDER).toList();
            QtRuleSet.Cell c = e.getValue();
            cells.put(e.getKey(), new QtRuleSet.Cell(c.dayStem(), c.monthBranch(), c.monthName(), c.climate(),
                    c.primaryStems(), c.secondaryStems(), c.tabooStems(), c.corePrinciple(), c.citations(),
                    sorted.stream().filter(r -> r.category() != QtCategory.luck_guidance).toList(),
                    sorted.stream().filter(r -> r.category() == QtCategory.luck_guidance).toList(),
                    halfCells.contains(e.getKey())));
        }
        log.info("Loaded TIAO_HOU {} cells, {} rules with {} citations (version {})", cells.size(), rules.size(), citations, version);
        return new QtRuleSet(version, List.copyOf(cells.values()), Collections.unmodifiableMap(cells), List.copyOf(rules), citations, Times.now());
    }

    private List<Citation> cites(String owner, JsonNode cs, List<Section> secs) {
        if (cs == null || !cs.isArray() || cs.isEmpty()) throw fail(owner + ": citations 为空");
        List<Citation> out = new ArrayList<>();
        for (JsonNode c : cs) {
            String book = text(c, "book"), ch = text(c, "chapter"), q = text(c, "quote");
            if (!BOOK.equals(book)) throw fail(owner + ": 未知书名 " + book);
            if (blank(ch)) throw fail(owner + ": 缺少 chapter");
            if (blank(q)) throw fail(owner + ": quote 为空");
            if (!range(c)) throw fail(owner + ": 行号无效");
            int a = c.get("lineStart").intValue(), b = c.get("lineEnd").intValue();
            StringBuilder seg = new StringBuilder();
            for (int i = a - 1; i < b; i++) seg.append(src[i]);
            StringBuilder qq = new StringBuilder();
            for (String l : q.split("\\r?\\n", -1)) qq.append(strip(l));
            String quote = qq.toString();
            if (seg.indexOf(quote) < 0) throw fail(owner + ": 引文未逐字命中 " + a + "-" + b);
            if (secs.stream().noneMatch(s -> s.chapter().equals(ch) && s.lineStart() <= a && b <= s.lineEnd()))
                throw fail(owner + ": 引文不在 sourceRef 篇目范围内 " + ch + " " + a);
            Matcher m = CITE_REDLINE.matcher(q);
            if (m.find()) throw fail(owner + ": 引文含不宜内容「" + m.group() + "」");
            JsonNode note = c.get("note");
            out.add(new Citation(book, ch, a, b, q, note == null || note.isNull() ? null : note.asText()));
            citations++;
        }
        return List.copyOf(out);
    }

    private boolean range(JsonNode n) {
        JsonNode a = n.path("lineStart"), b = n.path("lineEnd");
        return a.isInt() && b.isInt() && a.intValue() >= 1 && b.intValue() >= a.intValue() && b.intValue() <= src.length;
    }

    private static String checkedText(String owner, String field, JsonNode n) {
        String t = text(n, field);
        if (blank(t)) throw fail(owner + ": " + field + " 为空");
        Matcher r = REDLINE.matcher(t);
        if (r.find()) throw fail(owner + ": " + field + " 含红线词「" + r.group() + "」");
        Matcher m = PH.matcher(t);
        while (m.find()) if (!PLACEHOLDERS.contains(m.group(1))) throw fail(owner + ": " + field + " 非法占位符 {" + m.group(1) + "}");
        if (t.chars().filter(ch -> ch == '{').count() != t.chars().filter(ch -> ch == '}').count()) throw fail(owner + ": " + field + " 占位符括号不配对");
        return t;
    }

    private static List<String> stems(String owner, JsonNode n, String field, boolean allowEmpty) {
        JsonNode v = n.path(field);
        if (!v.isArray() || (!allowEmpty && v.isEmpty())) throw fail(owner + ": " + field + " 应为数组");
        List<String> out = new ArrayList<>();
        for (JsonNode x : v) {
            String g = x.isTextual() ? x.asText() : null;
            if (!isGan(g)) throw fail(owner + ": " + field + " 非法天干 " + x);
            if (out.contains(g)) throw fail(owner + ": " + field + " 有重复");
            out.add(g);
        }
        return List.copyOf(out);
    }

    private JsonNode canonical(JsonNode n) {
        if (n.isObject()) {
            ObjectNode o = om.createObjectNode();
            List<String> ks = new ArrayList<>();
            n.fieldNames().forEachRemaining(ks::add);
            Collections.sort(ks);
            for (String k : ks) o.set(k, canonical(n.get(k)));
            return o;
        }
        if (n.isArray()) {
            var a = om.createArrayNode();
            n.forEach(x -> a.add(canonical(x)));
            return a;
        }
        return n;
    }

    /** 与 Python str.strip() 一致，额外去掉不换行空格。 */
    static String strip(String s) {
        int a = 0, b = s.length();
        while (a < b && space(s.charAt(a))) a++;
        while (b > a && space(s.charAt(b - 1))) b--;
        return s.substring(a, b);
    }

    private static boolean space(char c) { return Character.isWhitespace(c) || Character.isSpaceChar(c) || c == '\u0085'; }

    private static String text(JsonNode n, String f) {
        JsonNode v = n == null ? null : n.get(f);
        return v != null && v.isTextual() ? v.asText() : null;
    }

    private static boolean blank(String s) { return s == null || strip(s).isEmpty(); }

    /** 相对 rules/ 的路径，规范化后不得越出规则库根目录。 */
    private static String rel(String p) {
        Deque<String> parts = new ArrayDeque<>();
        parts.add("rules");
        for (String s : p.replace('\\', '/').split("/")) {
            if (s.isEmpty() || s.equals(".")) continue;
            if (s.equals("..")) { if (parts.isEmpty()) throw fail("路径越界: " + p); parts.removeLast(); }
            else parts.add(s);
        }
        return String.join("/", parts);
    }

    private JsonNode json(String path) {
        try {
            JsonNode n = om.readTree(bytes(path));
            if (n == null || n.isMissingNode()) throw fail("规则文件为空: " + path);
            return n;
        } catch (IOException e) {
            throw fail("规则文件格式错误 " + path + ": " + e.getMessage());
        }
    }

    private byte[] bytes(String path) {
        Resource r = new DefaultResourceLoader().getResource(base + path);
        if (!r.exists()) throw fail("规则文件不存在: " + path);
        try (InputStream in = r.getInputStream()) { return in.readAllBytes(); }
        catch (IOException e) { throw fail("无法读取 " + path + ": " + e.getMessage()); }
    }

    private static RuleLoadException fail(String msg) {
        log.error("穷通调候规则库校验失败: {}", msg);
        return new RuleLoadException("穷通调候: " + msg);
    }
}

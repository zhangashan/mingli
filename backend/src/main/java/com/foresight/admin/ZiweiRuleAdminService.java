package com.foresight.admin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.output.ContentCatalog;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 紫微斗数规则库只读浏览，供管理后台「紫微规则库」页面使用。
 * 直接读取 classpath*:rules/ziwei/ 下的 JSON（不依赖引擎加载器），目录为空、文件缺失或格式异常时返回空结果并附带提示，不抛异常。
 * 现代著作来源只输出匿名编号（如 B3-M01、B2A-M08、M05），不输出书名、作者与原文摘句。
 */
@Service
public class ZiweiRuleAdminService {
    public static final String PATTERN = "classpath*:rules/ziwei/**/*.json";
    static final String MODERN_UNKNOWN = "现代著作（编号未标注）";

    public record CategoryRef(String key, String name, boolean hidden) {}
    public record Cite(String book, String chapter, String quote) {}
    public record Facet(String value, String name, int count) {}

    public record RuleView(String id, String name, String title, String text, String condition, JsonNode when,
                           String category, String categoryName, String section, String ruleType, String gender, String genderName,
                           List<String> topics, List<String> topicNames, List<String> stars, List<String> palaces, List<String> tags,
                           String polarity, String polarityName, Integer score, Integer priority, String status,
                           boolean modern, String sourceType, String sourceTypeName, String sourceCode, String sourceLabel,
                           String sourceBatch, String file, List<CategoryRef> contentCategories, boolean registered,
                           boolean hidden, List<String> hiddenBy, List<Cite> citations, String notes) {}

    public record Summary(int total, int classic, int modern, int hidden, int controlled, int files, int skippedFiles,
                          List<Facet> categories, List<Facet> sections, List<Facet> stars, List<Facet> palaces,
                          List<Facet> contentCategories, List<Facet> sources, List<Facet> batches, List<String> warnings) {}

    public record RulePage(List<RuleView> list, long total, int page, int size, Summary summary, Summary matched) {
        @com.fasterxml.jackson.annotation.JsonProperty("items")
        public List<RuleView> items() { return list; }
    }

    public record Query(String keyword, String category, String section, String star, String palace, String contentCategory,
                        String source, String batch, String sourceType, String hidden, Integer page, Integer size) {}

    private static final Map<String, String> CATEGORY_NAMES = Map.ofEntries(
            Map.entry("star.ming", "命宫主星"), Map.entry("pattern", "格局"), Map.entry("female", "女命"),
            Map.entry("child", "小儿"), Map.entry("limit.major", "大限"), Map.entry("limit.minor", "小限"), Map.entry("sihua", "四化"));
    private static final Map<String, String> SECTION_NAMES = Map.ofEntries(
            Map.entry("star", "命宫主星"), Map.entry("pattern", "格局"), Map.entry("female", "女命"), Map.entry("child", "小儿"),
            Map.entry("limit", "限运"), Map.entry("sihua", "四化"), Map.entry("ming", "命宫"), Map.entry("siblings", "兄弟宫"),
            Map.entry("marriage", "夫妻宫"), Map.entry("children", "子女宫"), Map.entry("wealth", "财帛宫"), Map.entry("health", "疾厄宫"),
            Map.entry("migration", "迁移宫"), Map.entry("friends", "交友宫"), Map.entry("career", "官禄宫"), Map.entry("fortune", "福德宫"),
            Map.entry("parents", "父母宫"), Map.entry("property", "田宅宫"));
    private static final Map<String, String> TOPIC_NAMES = Map.ofEntries(
            Map.entry("OVERALL", "命盘总览"), Map.entry("PERSONALITY", "性情"), Map.entry("CAREER", "事业"), Map.entry("WEALTH", "财运"),
            Map.entry("HEALTH", "健康"), Map.entry("MARRIAGE", "婚姻"), Map.entry("CHILDREN", "子女"), Map.entry("YEAR", "流年"),
            Map.entry("SIBLINGS", "兄弟"), Map.entry("PARENTS", "父母"), Map.entry("FORTUNE", "福德"), Map.entry("MIGRATION", "迁移"),
            Map.entry("FRIENDS", "交友"), Map.entry("PROPERTY", "田宅"));
    private static final Map<String, String> POLARITY_NAMES = Map.of(
            "POSITIVE", "吉", "NEGATIVE", "凶", "CAUTION", "谨慎", "NEUTRAL", "中性", "MIXED", "吉凶参半");
    private static final Map<String, String> GENDER_NAMES = Map.of("MALE", "男命", "FEMALE", "女命", "ANY", "不限性别");
    private static final Map<String, String> PALACE_BY_KEY = Map.ofEntries(
            Map.entry("ming", "命宫"), Map.entry("siblings", "兄弟宫"), Map.entry("spouse", "夫妻宫"), Map.entry("marriage", "夫妻宫"),
            Map.entry("children", "子女宫"), Map.entry("wealth", "财帛宫"), Map.entry("health", "疾厄宫"), Map.entry("migration", "迁移宫"),
            Map.entry("friends", "交友宫"), Map.entry("career", "官禄宫"), Map.entry("fortune", "福德宫"), Map.entry("parents", "父母宫"),
            Map.entry("property", "田宅宫"));
    static final List<String> PALACES = List.of("命宫", "兄弟宫", "夫妻宫", "子女宫", "财帛宫", "疾厄宫", "迁移宫", "交友宫", "奴仆宫",
            "官禄宫", "事业宫", "福德宫", "父母宫", "相貌宫", "田宅宫");
    static final List<String> STARS = List.of("紫微", "天机", "太阳", "武曲", "天同", "廉贞", "天府", "太阴", "贪狼", "巨门", "天相", "天梁",
            "七杀", "破军", "左辅", "右弼", "文昌", "文曲", "天魁", "天钺", "禄存", "天马", "擎羊", "陀罗", "火星", "铃星", "地空", "地劫");

    private static final Pattern CODE = Pattern.compile("^(B\\d{1,2}[A-Z]?-)?M\\d{1,3}$");
    private static final Pattern CODE_IN_TEXT = Pattern.compile("(?<![A-Z0-9])((?:B\\d{1,2}[A-Z]?-)?M\\d{1,3})(?![A-Z0-9])");
    private static final Pattern ID_BATCH_CODE = Pattern.compile("^ZW-(B\\d{1,2}[A-Z]?)(M\\d{1,3})(?:-|$)");
    private static final Pattern ID_CODE = Pattern.compile("^ZW-(M\\d{1,3})(?:-|$)");
    private static final Pattern ID_BATCH = Pattern.compile("^ZW-(B\\d{1,2}[A-Z]?)-");
    private static final Pattern PALACE_PATH = Pattern.compile("palaces\\.([^.]+)\\.");

    private final JdbcTemplate db;
    private final ResourcePatternResolver resolver;
    private final ObjectMapper om = new ObjectMapper();
    private final ContentCatalog catalog = ContentCatalog.INSTANCE;

    @Autowired
    public ZiweiRuleAdminService(JdbcTemplate db) {
        this(db, new PathMatchingResourcePatternResolver());
    }

    ZiweiRuleAdminService(JdbcTemplate db, ResourcePatternResolver resolver) {
        this.db = db;
        this.resolver = resolver;
    }

    // ---------------- 对外 ----------------

    public RulePage list(Query q) {
        int[] ps = AdminPages.page(q.page(), q.size());
        String kw = keyword(q.keyword());
        Boolean hidden = bool(q.hidden());
        Loaded all = load();
        List<RuleView> matched = all.rules.stream().filter(r -> matches(r, kw, q, hidden)).toList();
        int from = Math.min(matched.size(), ps[0] * ps[1]);
        int to = Math.min(matched.size(), from + ps[1]);
        return new RulePage(List.copyOf(matched.subList(from, to)), matched.size(), ps[0], ps[1], summarize(all.rules, all), summarize(matched, all));
    }

    public Summary summary() {
        Loaded all = load();
        return summarize(all.rules, all);
    }

    public RuleView detail(String id) {
        String key = id == null ? "" : id.trim();
        return load().rules.stream().filter(r -> r.id().equals(key)).findFirst()
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "紫微规则不存在"));
    }

    // ---------------- 加载 ----------------

    private static final class Loaded {
        final List<RuleView> rules = new ArrayList<>();
        final List<String> warnings = new ArrayList<>();
        int files;
        int skipped;
    }

    private record Raw(JsonNode node, String file, String batch) {}

    Loaded load() {
        Loaded out = new Loaded();
        Resource[] resources;
        try {
            resources = resolver.getResources(PATTERN);
        } catch (IOException e) {
            out.warnings.add("紫微规则目录无法读取");
            return out;
        }
        if (resources == null || resources.length == 0) {
            out.warnings.add("rules/ziwei/ 下暂无规则文件");
            return out;
        }
        Arrays.sort(resources, Comparator.comparing(ZiweiRuleAdminService::name));
        List<Raw> raws = new ArrayList<>();
        Set<String> indexFiles = new LinkedHashSet<>();
        boolean sawIndex = false;
        for (Resource res : resources) {
            String file = name(res);
            JsonNode doc;
            try (InputStream in = res.getInputStream()) {
                doc = om.readTree(in);
            } catch (Exception e) {
                out.skipped++;
                out.warnings.add(file + " 无法解析，已跳过");
                continue;
            }
            if (doc == null) { out.skipped++; continue; }
            JsonNode arr = rulesOf(doc);
            if (arr == null) {
                if (doc.isObject() && doc.path("files").isArray()) {
                    sawIndex = true;
                    doc.path("files").forEach(f -> indexFiles.add(base(f.asText())));
                }
                continue; // index.json、brightness.json 等非规则文件
            }
            out.files++;
            String batch = doc.isObject() ? text(doc, "batch") : null;
            for (JsonNode r : arr) if (r.isObject()) raws.add(new Raw(r, file, batch));
        }
        if (sawIndex) for (String f : indexFiles) {
            boolean found = Arrays.stream(resources).anyMatch(r -> base(name(r)).equals(f));
            if (!found) out.warnings.add("index.json 列出的 " + f + " 不存在");
        }
        Set<String> hiddenCats = hiddenCategories();
        Set<String> seen = new HashSet<>();
        for (Raw raw : raws) {
            String id = text(raw.node, "id");
            if (id == null) continue;
            if (!seen.add(id)) { out.warnings.add("规则编号重复，已忽略后出现的 " + id); continue; }
            try {
                out.rules.add(view(raw, hiddenCats));
            } catch (RuntimeException e) {
                out.warnings.add("规则 " + id + " 解析失败，已跳过");
            }
        }
        if (out.files == 0 && out.warnings.isEmpty()) out.warnings.add("rules/ziwei/ 下暂无规则文件");
        return out;
    }

    private Set<String> hiddenCategories() {
        try {
            return new HashSet<>(db.queryForList("select category from content_switches where hidden = true", String.class));
        } catch (RuntimeException e) {
            return Set.of();
        }
    }

    private static JsonNode rulesOf(JsonNode doc) {
        if (doc.isArray()) return doc;
        if (!doc.isObject()) return null;
        for (String k : List.of("rules", "items", "data")) if (doc.path(k).isArray()) return doc.path(k);
        return null;
    }

    private static String name(Resource r) {
        String n = r.getFilename();
        if (n != null) return n;
        String d = r.getDescription();
        int i = d.lastIndexOf('/');
        return i >= 0 ? d.substring(i + 1).replace("]", "") : d;
    }

    private static String base(String file) {
        String f = file == null ? "" : file.trim();
        int s = Math.max(f.lastIndexOf('/'), f.lastIndexOf('\\'));
        if (s >= 0) f = f.substring(s + 1);
        return f.endsWith(".json") ? f.substring(0, f.length() - 5) : f;
    }

    // ---------------- 单条转换 ----------------

    private RuleView view(Raw raw, Set<String> hiddenCats) {
        JsonNode r = raw.node;
        String id = text(r, "id");
        JsonNode then = r.path("then");
        JsonNode meta = r.path("meta");
        boolean modern = r.path("modern").asBoolean(false) || modernCitation(r);
        String category = text(r, "category");
        String section = text(then, "section");
        List<String> tags = strings(then.path("tags"));
        List<String> topics = strings(r.path("topics"));

        // 来源
        String code = modern ? sourceCode(r, meta, id) : null;
        String batch = first(batchOfCode(modern ? codeOf(text(meta, "sourceId")) : null), text(meta, "sourceBatch"), raw.batch, batchOfCode(code), batchOfId(id), modern ? null : "batch1");
        List<Cite> cites = new ArrayList<>();
        String label;
        if (modern) {
            label = code != null ? code : MODERN_UNKNOWN;
            cites.add(new Cite(label, null, null));
        } else {
            LinkedHashSet<String> books = new LinkedHashSet<>();
            for (JsonNode c : r.path("citations")) {
                String book = text(c, "book");
                if (book != null) books.add(book);
                cites.add(new Cite(book, text(c, "chapter"), text(c, "quote")));
            }
            label = books.isEmpty() ? "古籍" : String.join("、", books);
        }

        // 内容开关
        ContentCatalog.Entry e = catalog.entry(id);
        LinkedHashSet<String> cats = new LinkedHashSet<>();
        if (e != null) cats.addAll(e.categories()); else cats.addAll(strings(r.path("contentCategories")));
        List<CategoryRef> refs = new ArrayList<>();
        List<String> hiddenBy = new ArrayList<>();
        for (ContentCatalog.Category c : catalog.categories()) {
            if (!cats.contains(c.key())) continue;
            boolean h = hiddenCats.contains(c.key());
            refs.add(new CategoryRef(c.key(), c.label(), h));
            if (h && e != null) hiddenBy.add(c.label());
        }
        boolean hidden = !hiddenBy.isEmpty();

        String gender = r.path("gender").asText("ANY");
        String polarity = text(then, "polarity");
        return new RuleView(id, text(r, "name"), first(text(then, "title"), text(r, "name"), id), text(then, "textTemplate"),
                describe(r.path("when")), r.path("when").isMissingNode() ? null : r.path("when"),
                category, categoryName(category, section), section, text(r, "ruleType"), gender, GENDER_NAMES.getOrDefault(gender, gender),
                topics, topics.stream().map(t -> TOPIC_NAMES.getOrDefault(t, t)).toList(),
                stars(r, meta, tags, modern), palaces(r, meta, tags, category, section), tags,
                polarity, polarity == null ? null : POLARITY_NAMES.getOrDefault(polarity, polarity),
                then.path("score").isNumber() ? then.path("score").asInt() : null,
                r.path("priority").isNumber() ? r.path("priority").asInt() : null,
                text(r, "status"), modern, modern ? "MODERN" : "CLASSIC", modern ? "现代著作" : "古籍",
                code, label, batch, raw.file, refs, e != null, hidden, hiddenBy, cites,
                modern ? null : noteText(r.path("notes")));
    }

    private static boolean modernCitation(JsonNode r) {
        for (JsonNode c : r.path("citations")) {
            String b = text(c, "book");
            if (b != null && (b.contains("不知名著作") || b.contains("现代") || codeOf(b) != null)) return true;
        }
        return false;
    }

    private static String sourceCode(JsonNode r, JsonNode meta, String id) {
        for (String k : List.of("sourceId", "sourceCode", "source")) {
            String c = codeOf(text(meta, k));
            if (c != null) return c;
            c = codeOf(text(r, k));
            if (c != null) return c;
        }
        for (JsonNode c : r.path("citations")) {
            String b = text(c, "book");
            if (b == null) continue;
            Matcher m = CODE_IN_TEXT.matcher(b);
            if (m.find()) return m.group(1);
        }
        Matcher m = ID_BATCH_CODE.matcher(id);
        if (m.find()) return m.group(1) + "-" + m.group(2);
        m = ID_CODE.matcher(id);
        if (m.find()) return m.group(1);
        return null;
    }

    private static String codeOf(String s) {
        if (s == null) return null;
        String t = s.trim().toUpperCase(Locale.ROOT);
        return CODE.matcher(t).matches() ? t : null;
    }

    private static String batchOfCode(String code) {
        if (code == null) return null;
        int i = code.indexOf('-');
        if (i <= 0) return "batch1";
        String b = code.substring(0, i).toLowerCase(Locale.ROOT);
        if (b.startsWith("batch")) return b;
        return "batch" + (b.startsWith("b") ? b.substring(1) : b);
    }

    private static String batchOfId(String id) {
        Matcher m = ID_BATCH.matcher(id);
        if (m.find()) return "batch" + m.group(1).substring(1).toLowerCase(Locale.ROOT);
        if (id.startsWith("ZW-QS-") || id.startsWith("ZW-ZX-") || id.startsWith("ZW-CAST-")) return "batch1";
        return null;
    }

    private static final Map<String, String> PREFIX_NAMES = Map.ofEntries(
            Map.entry("method", "方法论"), Map.entry("balance", "平衡"), Map.entry("sihua", "四化"), Map.entry("children", "子女"),
            Map.entry("property", "田宅"), Map.entry("parents", "父母"), Map.entry("star", "星曜"), Map.entry("career", "事业"),
            Map.entry("case", "案例"), Map.entry("health", "健康"), Map.entry("feixing", "飞星"), Map.entry("pattern", "格局"),
            Map.entry("female", "女命"), Map.entry("child", "小儿"), Map.entry("limit", "限运"));

    private static String categoryName(String category, String section) {
        if (category != null && CATEGORY_NAMES.containsKey(category)) return CATEGORY_NAMES.get(category);
        if (category != null && category.contains(".") && !category.startsWith("ziwei.")) {
            String p = PREFIX_NAMES.get(category.substring(0, category.indexOf('.')));
            if (p != null) return p;
        }
        if (category != null && category.startsWith("ziwei.star.")) {
            String p = PALACE_BY_KEY.get(category.substring("ziwei.star.".length()));
            if (p != null) return "星曜入" + p;
        }
        if (section != null && SECTION_NAMES.containsKey(section)) return SECTION_NAMES.get(section);
        return category;
    }

    private static List<String> stars(JsonNode r, JsonNode meta, List<String> tags, boolean modern) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        String ms = text(meta, "star");
        if (ms != null) out.add(ms);
        collectValues(r.path("when"), out, STARS);
        for (JsonNode c : leaves(r.path("when"))) {
            String p = c.path("path").asText("");
            int i = p.indexOf("brightness.");
            if (i >= 0) {
                String s = p.substring(i + "brightness.".length());
                if (STARS.contains(s)) out.add(s);
            }
        }
        boolean moduleTag = tags.contains("星曜飞躔");
        for (String t : tags) {
            if (!STARS.contains(t)) continue;
            // 现代「星曜飞躔」规则的标签首位「紫微」是模块标记，只有条件或标题指向紫微时才算星曜
            if (t.equals("紫微") && (modern || moduleTag) && !out.contains("紫微") && !mentions(r, "紫微")) continue;
            out.add(t);
        }
        return List.copyOf(out);
    }

    /** 命宫地支取全部十二支，相当于恒真条件（batch2b 通用规则），不据此判定宫位。 */
    private static boolean allBranches(JsonNode c) {
        JsonNode v = c.get("value");
        return c.path("path").asText("").equals("ming.branch") && v != null && v.isArray() && v.size() >= 12;
    }

    private static boolean mentions(JsonNode r, String star) {
        String title = text(r.path("then"), "title");
        String name = text(r, "name");
        return (title != null && title.startsWith(star)) || (name != null && name.startsWith(star));
    }

    private static List<String> palaces(JsonNode r, JsonNode meta, List<String> tags, String category, String section) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        String mp = text(meta, "palace");
        if (mp != null) out.add(mp);
        for (JsonNode c : leaves(r.path("when"))) {
            String p = c.path("path").asText("");
            Matcher m = PALACE_PATH.matcher(p);
            if (m.find()) out.add(PALACE_BY_KEY.getOrDefault(m.group(1), m.group(1)));
            else if (p.startsWith("ming.") && !allBranches(c)) out.add("命宫");
            else if (p.startsWith("migration.")) out.add("迁移宫");
        }
        for (String t : tags) if (PALACES.contains(t)) out.add(t);
        if (out.isEmpty() && category != null && category.startsWith("ziwei.star.")) {
            String p = PALACE_BY_KEY.get(category.substring("ziwei.star.".length()));
            if (p != null) out.add(p);
        }
        if (out.isEmpty() && section != null && PALACE_BY_KEY.containsKey(section)) out.add(PALACE_BY_KEY.get(section));
        if (out.isEmpty() && category != null && category.equals("star.ming")) out.add("命宫");
        return List.copyOf(out);
    }

    private static void collectValues(JsonNode n, Set<String> out, List<String> dict) {
        if (n == null) return;
        if (n.isTextual()) { if (dict.contains(n.asText())) out.add(n.asText()); return; }
        if (n.isArray()) { n.forEach(x -> collectValues(x, out, dict)); return; }
        if (n.isObject()) {
            if (n.has("value")) collectValues(n.get("value"), out, dict);
            for (String k : List.of("all", "any", "not")) if (n.has(k)) collectValues(n.get(k), out, dict);
        }
    }

    private static List<JsonNode> leaves(JsonNode when) {
        List<JsonNode> out = new ArrayList<>();
        walk(when, out);
        return out;
    }

    private static void walk(JsonNode n, List<JsonNode> out) {
        if (n == null) return;
        if (n.isArray()) { n.forEach(x -> walk(x, out)); return; }
        if (!n.isObject()) return;
        if (n.has("path")) out.add(n);
        for (String k : List.of("all", "any", "not")) if (n.has(k)) walk(n.get(k), out);
    }

    // ---------------- 条件描述 ----------------

    static String describe(JsonNode when) {
        String s = describeNode(when, false);
        return s == null || s.isBlank() ? null : s;
    }

    private static String describeNode(JsonNode n, boolean nested) {
        if (n == null || n.isMissingNode() || n.isNull()) return null;
        if (n.isArray()) return join(n, "且", false);
        if (!n.isObject()) return null;
        if (n.has("path")) return leaf(n);
        List<String> parts = new ArrayList<>();
        if (n.path("all").isArray()) { String s = join(n.path("all"), "且", true); if (s != null) parts.add(s); }
        if (n.path("any").isArray()) { String s = join(n.path("any"), "或", true); if (s != null) parts.add(s); }
        if (n.has("not")) { String s = describeNode(n.get("not"), true); if (s != null) parts.add("非（" + s + "）"); }
        if (parts.isEmpty()) return null;
        String s = String.join("，且", parts);
        return nested && parts.size() > 1 ? "（" + s + "）" : s;
    }

    private static String join(JsonNode arr, String sep, boolean nested) {
        List<String> parts = new ArrayList<>();
        for (JsonNode x : arr) { String s = describeNode(x, true); if (s != null) parts.add(s); }
        if (parts.isEmpty()) return null;
        String s = String.join("，" + sep + " ", parts);
        return nested && parts.size() > 1 && sep.equals("或") ? "（" + s + "）" : s;
    }

    private static String leaf(JsonNode c) {
        String path = c.path("path").asText("");
        String op = c.path("op").asText("eq");
        JsonNode v = c.get("value");
        if (path.equals("chart.exists") && op.equals("eq")) {
            if (v != null && v.isBoolean() && !v.asBoolean()) return "无命盘";
            return "通用（不限命盘）";
        }
        String subject = pathName(path);
        String val = valueName(path, v);
        return switch (op) {
            case "contains" -> subject + "含" + val;
            case "in" -> subject + "为" + val + "之一";
            case "eq" -> v != null && v.isBoolean() ? (v.asBoolean() ? subject : "非" + subject) : subject + "为" + val;
            case "neq", "ne" -> subject + "不为" + val;
            case "gte", "ge" -> subject + "不少于" + val;
            case "lte", "le" -> subject + "不多于" + val;
            case "gt" -> subject + "大于" + val;
            case "lt" -> subject + "小于" + val;
            default -> subject + " " + op + " " + val;
        };
    }

    private static String pathName(String path) {
        Matcher m = PALACE_PATH.matcher(path);
        String palace = m.find() ? PALACE_BY_KEY.getOrDefault(m.group(1), m.group(1)) : null;
        if (palace != null && path.endsWith("hasStar")) return palace + "星曜";
        if (palace != null) return palace + " " + path.substring(path.lastIndexOf('.') + 1);
        if (path.contains("brightness.")) return path.substring(path.indexOf("brightness.") + "brightness.".length()) + "亮度";
        return switch (path) {
            case "ming.branch" -> "命宫地支";
            case "ming.stars" -> "命宫星曜";
            case "ming.meets" -> "命宫三方四正";
            case "ming.夹" -> "命宫夹宫";
            case "ming.void" -> "命宫空亡";
            case "ming.hasMalefic" -> "命宫见煞";
            case "ming.sihua" -> "命宫四化";
            case "ming.majorStarCount" -> "命宫主星数";
            case "migration.stars" -> "迁移宫星曜";
            case "gender" -> "性别";
            case "subject.isChild" -> "小儿";
            case "birth.monthBranch" -> "生月地支";
            case "birth.hourBranch" -> "生时地支";
            case "birth.yearBranch" -> "生年地支";
            case "chart.sunBranch" -> "太阳所在地支";
            case "chart.moonBranch" -> "太阴所在地支";
            case "chart.exists" -> "命盘存在";
            case "chart.hasFubiWithZiwei" -> "紫微与辅弼同会";
            default -> path;
        };
    }

    private static String valueName(String path, JsonNode v) {
        if (v == null || v.isNull()) return "空";
        if (v.isArray()) {
            List<String> xs = new ArrayList<>();
            v.forEach(x -> xs.add(valueName(path, x)));
            return String.join("、", xs);
        }
        if (v.isBoolean()) return v.asBoolean() ? "是" : "否";
        String s = v.asText();
        if (path.equals("gender")) return GENDER_NAMES.getOrDefault(s, s);
        if (path.endsWith("sihua") && s.length() == 1) return "化" + s;
        return s;
    }

    // ---------------- 筛选与统计 ----------------

    private static boolean matches(RuleView r, String kw, Query q, Boolean hidden) {
        if (kw != null && !haystack(r).contains(kw)) return false;
        if (set(q.category()) && !eq(r.category(), q.category()) && !eq(r.categoryName(), q.category())) return false;
        if (set(q.section()) && !eq(r.section(), q.section())) return false;
        if (set(q.star()) && !r.stars().contains(q.star().trim())) return false;
        if (set(q.palace()) && !r.palaces().contains(q.palace().trim())) return false;
        if (set(q.contentCategory())) {
            String c = q.contentCategory().trim();
            if (c.equalsIgnoreCase("NONE")) { if (!r.contentCategories().isEmpty()) return false; }
            else if (r.contentCategories().stream().noneMatch(x -> x.key().equalsIgnoreCase(c))) return false;
        }
        if (set(q.source())) {
            String s = q.source().trim();
            boolean hit = eq(r.sourceCode(), s) || eq(r.sourceLabel(), s)
                    || r.citations().stream().anyMatch(c -> eq(c.book(), s));
            if (!hit) return false;
        }
        if (set(q.batch()) && !eq(r.sourceBatch(), q.batch())) return false;
        if (set(q.sourceType()) && !r.sourceType().equalsIgnoreCase(q.sourceType().trim())) return false;
        if (hidden != null && r.hidden() != hidden) return false;
        return true;
    }

    private static String haystack(RuleView r) {
        StringBuilder b = new StringBuilder();
        for (String s : Arrays.asList(r.id(), r.name(), r.title(), r.text(), r.condition(), r.category(), r.categoryName(),
                r.sourceLabel(), r.sourceBatch(), r.notes())) if (s != null) b.append(s).append('\n');
        for (List<String> l : List.of(r.stars(), r.palaces(), r.tags(), r.topicNames())) for (String s : l) b.append(s).append('\n');
        for (CategoryRef c : r.contentCategories()) b.append(c.key()).append(' ').append(c.name()).append('\n');
        for (Cite c : r.citations()) for (String s : Arrays.asList(c.book(), c.chapter(), c.quote())) if (s != null) b.append(s).append('\n');
        return b.toString().toLowerCase(Locale.ROOT);
    }

    private Summary summarize(List<RuleView> rules, Loaded all) {
        Map<String, Facet> cats = new LinkedHashMap<>(), secs = new LinkedHashMap<>(), stars = new LinkedHashMap<>(),
                palaces = new LinkedHashMap<>(), cc = new LinkedHashMap<>(), sources = new LinkedHashMap<>(), batches = new LinkedHashMap<>();
        int classic = 0, modern = 0, hidden = 0, controlled = 0;
        for (RuleView r : rules) {
            if (r.modern()) modern++; else classic++;
            if (r.hidden()) hidden++;
            if (!r.contentCategories().isEmpty()) controlled++;
            if (r.category() != null) bump(cats, r.category(), r.categoryName());
            if (r.section() != null) bump(secs, r.section(), SECTION_NAMES.getOrDefault(r.section(), r.section()));
            r.stars().forEach(s -> bump(stars, s, s));
            r.palaces().forEach(s -> bump(palaces, s, s));
            r.contentCategories().forEach(c -> bump(cc, c.key(), c.name()));
            String sv = r.modern() ? (r.sourceCode() != null ? r.sourceCode() : MODERN_UNKNOWN) : r.sourceLabel();
            bump(sources, sv, r.modern() ? sv + "（现代著作）" : sv);
            if (r.sourceBatch() != null) bump(batches, r.sourceBatch(), r.sourceBatch());
        }
        return new Summary(rules.size(), classic, modern, hidden, controlled, all.files, all.skipped,
                vals(cats), vals(secs), vals(stars), vals(palaces), vals(cc), vals(sources), vals(batches), List.copyOf(all.warnings));
    }

    private static void bump(Map<String, Facet> m, String value, String name) {
        Facet f = m.get(value);
        m.put(value, new Facet(value, name == null ? value : name, f == null ? 1 : f.count() + 1));
    }

    private static List<Facet> vals(Map<String, Facet> m) {
        List<Facet> l = new ArrayList<>(m.values());
        l.sort(Comparator.comparingInt(Facet::count).reversed().thenComparing(Facet::value));
        return l;
    }

    // ---------------- 工具 ----------------

    private static String keyword(String k) {
        if (k == null || k.isBlank()) return null;
        String t = k.trim();
        if (t.length() > 64) throw ApiException.invalid("keyword", "搜索关键词不能超过64个字符");
        return t.toLowerCase(Locale.ROOT);
    }

    private static Boolean bool(String s) {
        if (s == null || s.isBlank()) return null;
        String t = s.trim().toLowerCase(Locale.ROOT);
        if (t.equals("true") || t.equals("1")) return true;
        if (t.equals("false") || t.equals("0")) return false;
        throw ApiException.invalid("hidden", "hidden 须为 true 或 false");
    }

    private static boolean set(String s) { return s != null && !s.isBlank(); }
    private static boolean eq(String a, String b) { return a != null && b != null && a.trim().equalsIgnoreCase(b.trim()); }

    private static String first(String... xs) {
        for (String x : xs) if (x != null && !x.isBlank()) return x;
        return null;
    }

    private static String text(JsonNode n, String k) {
        if (n == null) return null;
        JsonNode v = n.get(k);
        if (v == null || v.isNull() || v.isContainerNode()) return null;
        String s = v.asText().trim();
        return s.isEmpty() ? null : s;
    }

    private static String noteText(JsonNode n) {
        if (n == null || n.isNull() || n.isMissingNode()) return null;
        if (n.isTextual()) return n.asText().isBlank() ? null : n.asText();
        return n.toString();
    }

    private static List<String> strings(JsonNode arr) {
        LinkedHashSet<String> o = new LinkedHashSet<>();
        if (arr != null && arr.isArray()) arr.forEach(x -> { if (x.isValueNode() && !x.asText().isBlank()) o.add(x.asText()); });
        return List.copyOf(o);
    }
}

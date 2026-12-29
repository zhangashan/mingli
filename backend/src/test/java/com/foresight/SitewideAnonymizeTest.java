package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.domain.Topic;
import com.foresight.dto.Citation;
import com.foresight.engine.meihua.MeihuaEngine;
import com.foresight.engine.qiongtong.TiaoHouEngine;
import com.foresight.engine.rule.Rule;
import com.foresight.engine.rule.RuleRepository;
import com.foresight.engine.sanming.SanmingEngine;
import com.foresight.engine.xiaoliuren.XlrRules;
import com.foresight.output.OutputRewriter;
import com.foresight.output.SourceAnonymizer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/** 全站输出扫描：接口响应与全部已加载规则文案中不得出现现代书名、人名。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SitewideAnonymizeTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired RuleRepository rules;
    @Autowired TiaoHouEngine tiaoHou;
    @Autowired SanmingEngine sanming;
    @Autowired MeihuaEngine meihua;
    @Autowired XlrRules xlr;

    static final String BOOK = "不知名著作", WHO = "某知名大师";
    static final String ZP = "子平真诠（某知名大师评注）", QT = "穷通宝鉴（某知名大师评注）", SM = "《三命通会》（万民英）";
    static final Set<String> ID_FIELDS = Set.of("ruleId", "relatedTo", "ruleIds", "id");
    static final Map<Character, List<String>> FIRST = new HashMap<>();
    static final List<String> QUOTED = new ArrayList<>(), FIXED = List.of("徐乐吾", "乐吾", "子平真诠评注", "滴天髓征义", "穷通宝鉴评注",
            "汇刊本", "卦名信息含义", "八卦深入了解", "先天八卦与后天八卦", "小六壬马前课", "sanming_wan_utf8", "sanming_pdf_clean", "朱辰彬", "李洪成");
    static final Pattern BANNED;
    static final Pattern TXT = Pattern.compile("(?i)\\.txt(?![a-z])");
    static final Set<String> MH_SOURCES = Set.of("《梅花易数》（邵雍）", "《周易》", BOOK);
    static {
        try {
            JsonNode c = new ObjectMapper().readTree(Path.of("src/main/resources/rules/anonymize.json").toFile());
            Set<String> w = new LinkedHashSet<>(FIXED);
            for (JsonNode t : c.get("titles")) { t.get("keywords").forEach(k -> w.add(k.asText())); t.get("quotedOnly").forEach(k -> QUOTED.add(k.asText())); }
            for (JsonNode t : c.get("annotatedTitles")) { w.add(t.get("title").asText()); t.get("keywords").forEach(k -> w.add(k.asText())); }
            for (JsonNode p : c.get("persons")) { w.add(p.get("name").asText()); p.get("aliases").forEach(k -> w.add(k.asText())); }
            for (String s : w) FIRST.computeIfAbsent(s.charAt(0), k -> new ArrayList<>()).add(s);
            List<String> b = new ArrayList<>();
            c.get("bannedPatterns").forEach(k -> b.add("(?:" + k.asText() + ")"));
            BANNED = Pattern.compile(String.join("|", b));
        } catch (Exception e) { throw new ExceptionInInitializerError(e); }
    }

    /** 独立于替换实现的扫描器。 */
    static final class Scan {
        final boolean liuyao;
        final List<String> hits = new ArrayList<>();
        final Set<String> seen = new HashSet<>(), fields = new HashSet<>(), books = new HashSet<>(), sources = new HashSet<>();
        int calls;
        Scan(boolean liuyao) { this.liuyao = liuyao; }
        JsonNode scan(JsonNode n) { walk(n, ""); return n; }
        void walk(JsonNode n, String key) {
            if (n.isArray()) n.forEach(x -> walk(x, key));
            else if (n.isObject()) n.properties().forEach(e -> {
                if (!(liuyao && key.equals("degradedReasons"))) check("(key)", e.getKey());
                walk(e.getValue(), e.getKey());
            });
            else if (n.isTextual()) {
                fields.add(key);
                if (key.equals("book")) books.add(n.asText());
                if (key.equals("source")) sources.add(n.asText());
                check(key, n.asText());
            }
        }
        void check(String key, String v) {
            if (!seen.add((ID_FIELDS.contains(key) ? "i" : "t") + v)) return;
            for (int i = 0; i < v.length(); i++) {
                List<String> c = FIRST.get(v.charAt(i));
                if (c != null) for (String w : c) if (v.startsWith(w, i)) hit(key, w, v);
            }
            if (v.indexOf('《') >= 0) for (String q : QUOTED) if (v.contains("《" + q + "》")) hit(key, q, v);
            if (TXT.matcher(v).find()) hit(key, ".txt 文件名", v);
            if (v.contains("古卜体系")) hit(key, "古卜体系", v);
            if (liuyao) { if (!ID_FIELDS.contains(key) && (v.contains("LY-") || v.contains("LY_"))) hit(key, "规则编号", v); }
            else { Matcher m = BANNED.matcher(v); if (m.find()) hit(key, m.group(), v); }
        }
        void hit(String k, String w, String v) { if (hits.size() < 20) hits.add(k + " [" + w + "] " + v); }
        void done(String... need) {
            assertEquals(List.of(), hits);
            for (String f : need) assertTrue(fields.contains(f), "未覆盖字段 " + f);
        }
        boolean saw(String s) { return seen.stream().anyMatch(x -> x.contains(s)); }
    }

    Scan scan = new Scan(false);
    String jwt;

    JsonNode call(HttpMethod m, String path, Object body) throws Exception {
        var b = request(m, "/api/v1" + path);
        if (jwt != null) b.header("Authorization", "Bearer " + jwt);
        if (body != null) b.contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body));
        var r = mvc.perform(b).andReturn().getResponse();
        String txt = r.getContentAsString(StandardCharsets.UTF_8);
        assertEquals(200, r.getStatus(), path + " " + body + " -> " + txt);
        scan.calls++;
        return scan.scan(om.readTree(txt)).get("data");
    }
    JsonNode get(String p) throws Exception { return call(HttpMethod.GET, p, null); }
    JsonNode post(String p, Object body) throws Exception { return call(HttpMethod.POST, p, body); }

    static Map<String, Object> m(Object... kv) {
        Map<String, Object> o = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) o.put((String) kv[i], kv[i + 1]);
        return o;
    }
    static Map<String, Object> birth(int i) {
        return m("calendarType", "SOLAR", "gender", i % 2 == 0 ? "MALE" : "FEMALE",
                "solarDate", String.format("%d-%02d-%02d", 1970 + i * 7, 1 + (i * 5 + 11) % 12, 10 + i * 3), "birthTime", String.format("%02d:30", (20 + i * 5) % 24));
    }

    @Test
    void baziTiaoHouSanming() throws Exception {
        String id = UUID.randomUUID().toString().replace("-", "");
        jwt = post("/auth/register", m("username", "an_" + id.substring(0, 10), "password", "secret123",
                "phone", "137" + String.format("%08d", Math.abs(id.hashCode()) % 100000000), "deviceId", "dev-" + id)).get("accessToken").asText();
        JsonNode topics = get("/meta/topics");
        assertEquals(Topic.values().length, topics.size());
        List<String> all = new ArrayList<>();
        topics.forEach(t -> all.add(t.get("topic").asText()));
        assertTrue(all.containsAll(List.of("DECADE", "MIGRATION", "TIAO_HOU", "CHILDREN")));
        for (String p : List.of("rules/version", "tiao-hou/matrix", "tiao-hou/version", "sanming/version", "birthplaces")) get("/meta/" + p);
        post("/charts/calculate", m("birth", birth(0)));
        post("/bazi/chart", m("birth", birth(1)));

        for (String t : all) {
            JsonNode d = post("/readings", m("birth", birth(0), "topic", t, "targetYear", 2026, "includeSanming", true));
            assertEquals(t, d.at("/report/topic").asText());
            long rid = d.get("recordId").asLong();
            assertEquals(d.get("report"), get("/readings/" + rid).get("report"));
            if (Set.of("OVERALL", "CHILDREN", "TIAO_HOU").contains(t)) {
                String tok = post("/readings/" + rid + "/share", m("showBirthDate", true)).get("shareToken").asText();
                assertEquals(d.get("report"), get("/share/" + tok).get("report"));
            }
        }
        assertEquals(all.size(), get("/readings?size=20").get("total").asInt());
        for (int i = 1; i <= 4; i++) {
            JsonNode b = post("/readings/batch", m("birth", birth(i), "topics", all, "targetYear", 2027, "save", false, "includeSanming", true,
                    "decadeIndex", i, "options", m("childrenSchool", "DITIAN_SHISHANG")));
            assertEquals(all.size(), b.get("results").size());
            post("/readings/sanming", m("birth", birth(i)));
        }
        scan.done("text", "plainText", "summaryText", "quote", "book", "chapter", "classical", "plain", "notices", "source", "volume");
        assertTrue(scan.books.containsAll(Set.of(ZP, QT, "《三命通会》", "原注滴天髓")), scan.books.toString());
        assertEquals(Set.of(SM), scan.sources);
    }

    @Test
    void meihua() throws Exception {
        get("/meta/meihua/version");
        get("/meta/meihua/trigrams");
        JsonNode topics = get("/meta/meihua/topics");
        String dt = "2024-03-15T16:00";
        int i = 0;
        for (JsonNode t : topics) {
            post("/meihua/divine", m("method", "MANUAL", "topic", t.get("code").asText(), "datetime", dt, "upperTrigram", 1 + i % 8,
                    "lowerTrigram", 1 + (i / 3) % 8, "movingLine", 1 + i % 6, "waiyingState", "WALKING", "waiyingDirection", "S", "waiyingColor", "RED"));
            i++;
        }
        post("/meihua/divine", m("method", "TIME", "topic", "GENERAL", "datetime", dt));
        post("/meihua/divine", m("method", "NUMBER", "num1", 3, "num2", 5, "datetime", dt));
        post("/meihua/divine", m("method", "TEXT", "text", "今日动静如何", "datetime", dt));
        post("/meihua/divine", m("method", "DIRECTION", "objectTrigram", 1, "direction", "SE", "datetime", dt));
        scan.done("text", "plainText", "quote", "basis", "disclaimer");
        assertTrue(scan.books.containsAll(Set.of("《" + BOOK + "》", "《梅花易数》")), scan.books.toString());
        assertTrue(MH_SOURCES.containsAll(scan.sources), scan.sources.toString());
        assertTrue(scan.sources.containsAll(Set.of(BOOK, "《梅花易数》（邵雍）")));
    }

    @Test
    void xiaoLiuRen() throws Exception {
        JsonNode meta = get("/xiaoliuren/meta");
        assertEquals(BOOK, meta.get("book").asText());
        get("/xiaoliuren/strokes?text=吉");
        Map<String, Object> mo = m("calendarType", "SOLAR", "solarDate", "2010-07-20", "time", "20:00"),
                bi = m("calendarType", "SOLAR", "solarDate", "1990-12-20", "time", "08:00");
        String u = "/xiaoliuren/divine";
        for (JsonNode t : meta.get("topics"))
            post(u, m("mode", "TIME", "topic", t.get("id").asText(), "gender", "FEMALE", "moment", mo, "birth", bi, "age", 20,
                    "pregnancyMonth", 5, "name", "张三", "code", "15114117548"));
        post(u, m("mode", "CHAR", "character", "吉", "moment", mo));
        post(u, m("mode", "DRAW", "drawBranch", 2, "moment", mo));
        post(u, m("mode", "NUMBER", "number", "123", "moment", mo));
        post(u, m("mode", "QUICK", "gender", "MALE", "birth", bi, "moment", mo));
        for (String s : List.of("NATAL", "DECADE", "YEAR", "MONTH", "CHILD"))
            post(u, m("mode", "FATE", "gender", "MALE", "fateScope", s, "age", s.equals("CHILD") ? 5 : 22, "yearBranch", 4, "flowMonth", 4, "birth", bi));
        scan.done("text", "plainText", "quote", "source", "book", "description");
        assertEquals(Set.of(BOOK), scan.books);
        assertTrue(scan.sources.stream().allMatch(s -> s.startsWith("《" + BOOK + "·")), scan.sources.iterator().next());

        // 用户输入原样回显
        var req = request(HttpMethod.POST, "/api/v1" + u).contentType(MediaType.APPLICATION_JSON)
                .content(om.writeValueAsString(m("mode", "TIME", "topic", "NAME", "name", "李鹏", "question", "徐乐吾")));
        JsonNode e = om.readTree(mvc.perform(req).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8)).get("data");
        assertEquals("徐乐吾", e.get("question").asText());
        assertTrue(e.at("/summary/title").asText().startsWith("姓名「李鹏」"));
    }

    @Test
    void liuyao() throws Exception {
        scan = new Scan(true);
        get("/meta/liuyao/version");
        get("/meta/liuyao/reference");
        JsonNode topics = get("/meta/liuyao/topics");
        int i = 0;
        for (String s : List.of("STANDARD", "ZHU_CHENBIN")) for (JsonNode t : topics) {
            JsonNode d = post("/liuyao/divine", m("method", "MANUAL", "school", s, "topic", t.get("code").asText(), "datetime", "2024-03-15T16:00",
                    "hexagramKey", String.format("H%02d", 1 + i * 2), "movingLines", List.of(1 + i % 6)));
            if (s.equals("ZHU_CHENBIN")) assertEquals(WHO + "体系", d.get("schoolName").asText());
            i++;
        }
        for (var q : List.of(m("method", "COIN", "coins", List.of(6, 7, 8, 9, 7, 8)), m("method", "AUTO"), m("method", "TIME"),
                m("method", "NUMBER", "num1", 3, "num2", 5, "num3", 2))) {
            q.put("school", "ZHU_CHENBIN");
            post("/liuyao/divine", q);
        }
        scan.done("schoolName", "basis", "note", "condition", "sourceQuote", "ruleId", "ruleIds", "relatedTo");
        assertTrue(scan.seen.stream().anyMatch(x -> x.startsWith("iLY-")), "标识字段应保留");
    }

    /** 抽样接口之外，把各模块全部规则文案送过同一输出层。 */
    /** 梅花的每个古籍来源文件都须在 sourceAliases 中登记。 */
    @Test
    void meihuaSourcesAllMapped() throws Exception {
        JsonNode c = om.readTree(Path.of("src/main/resources/rules/anonymize.json").toFile());
        Set<String> modern = new HashSet<>();
        c.get("titles").forEach(t -> t.get("keywords").forEach(k -> modern.add(k.asText())));
        try (var fs = java.nio.file.Files.walk(Path.of("src/main/resources/rules/meihua/sources"))) {
            for (Path f : fs.filter(java.nio.file.Files::isRegularFile).toList()) {
                String n = f.getFileName().toString();
                assertTrue(modern.contains(n) || c.get("sourceAliases").has(n), "未映射来源文件 " + n);
            }
        }
        Scan s = new Scan(false), l = new Scan(true);
        s.check("source", "某书.txt");
        l.check("sourceFile", "某书.TXT");
        assertEquals(1, s.hits.size());
        assertEquals(1, l.hits.size());
    }

    @Test
    void fullCorpus() throws Exception {
        for (Rule r : rules.get().rules()) corpus(Arrays.asList(r.then(), r.citations()));
        corpus(rules.get().templates());
        assertTrue(rules.get().rules().stream().anyMatch(r -> r.citations().stream().anyMatch(c -> c.book().equals("子平真诠评注"))), "内部数据不变");
        assertTrue(scan.saw("《滴天髓》（某知名大师评注）"));
        corpus(tiaoHou.ruleSet().cells());
        assertTrue(scan.saw("他本作「不贪丁合」"));
        for (Rule r : sanming.ruleSet().rules()) corpus(Arrays.asList(r.then(), r.citations()));
        assertTrue(scan.sources.contains(SM));
        Scan mh = new Scan(false);
        Scan whole = scan;
        scan = mh;
        corpus(field(meihua, "set"), Set.of("examples", "when", "byTopic", "byCode", "byBinary"));
        scan = whole;
        mh.done("source", "text", "plainText", "note");
        assertTrue(mh.books.contains("《" + BOOK + "》"));
        assertTrue(MH_SOURCES.containsAll(mh.sources), mh.sources.toString());
        assertTrue(mh.sources.containsAll(Set.of(BOOK, "《梅花易数》（邵雍）")));
        corpus(xlr.root());
        scan.done("text", "plainText", "quote", "note", "source");
    }

    static Object field(Object o, String n) throws Exception {
        Field f = o.getClass().getDeclaredField(n);
        f.setAccessible(true);
        return f.get(o);
    }
    void corpus(Object o) throws Exception { corpus(o, Set.of("when")); }
    Object out(Object o) { return OutputRewriter.INSTANCE.rewrite(o); }
    void corpus(Object o, Set<String> skip) throws Exception {
        if (o == null || o instanceof Enum<?> || o instanceof Number || o instanceof Boolean) return;
        Class<?> c = o.getClass();
        if (o instanceof String || o instanceof JsonNode || c.getName().startsWith("com.foresight.dto.")) { scan.scan(om.valueToTree(out(o))); return; }
        if (o instanceof Map<?, ?> mm) o = mm.values();
        if (o instanceof Collection<?> co) { for (Object x : co) corpus(x, skip); return; }
        if (!c.getName().startsWith("com.foresight.engine.") || c.getSimpleName().contains("Condition")) return;
        if (c.isRecord()) {
            for (RecordComponent rc : c.getRecordComponents()) {
                if (skip.contains(rc.getName())) continue;
                rc.getAccessor().setAccessible(true);
                corpus(rc.getAccessor().invoke(o), skip);
            }
        } else for (Field f : c.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) || skip.contains(f.getName())) continue;
            f.setAccessible(true);
            corpus(f.get(o), skip);
        }
    }
}

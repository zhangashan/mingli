package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.foresight.output.ContentCatalog;
import com.foresight.output.ContentFilter;
import com.foresight.output.SourceAnonymizer;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ContentControlApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired JdbcTemplate db;
    @Autowired com.foresight.quota.ReadingGate gate;
    @Autowired com.foresight.security.SecurityRateLimiter limiter;
    @Autowired com.foresight.report.PdfRenderer pdf;
    @Autowired com.foresight.report.DeepReportAssembler assembler;
    @Autowired com.foresight.service.ChartService charts;

    static final AtomicInteger SEQ = new AtomicInteger(100);
    static final ContentCatalog CAT = ContentCatalog.INSTANCE;

    record Who(long id, String jwt, String device, String ip) {}
    record Res(int status, JsonNode body, String pass) {
        JsonNode data() { return body.get("data"); }
        int code() { return body.get("code").asInt(); }
    }

    @BeforeEach void before() { limiter.resetAll(); }
    @AfterEach void after() {
        db.update("update content_switches set hidden = false");
        db.update("delete from user_content_grants");
        viewer = null;
        gate.setEnabled(false);
        limiter.resetAll();
    }

    static Who anon() { int n = SEQ.incrementAndGet(); return new Who(0, null, "cc-" + UUID.randomUUID(), "10.141." + (n / 250 % 250) + "." + (n % 250)); }

    Res call(HttpMethod m, String path, Who w, Object body, String pass) throws Exception {
        var b = request(m, "/api/v1" + path).header("X-Real-IP", w.ip()).header("X-Device-Id", w.device());
        if (w.jwt() != null) b.header("Authorization", "Bearer " + w.jwt());
        if (pass != null) b.header("X-Reading-Pass", pass);
        if (body != null) b.contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body));
        MockHttpServletResponse r = mvc.perform(b).andReturn().getResponse();
        String s = r.getContentAsString(StandardCharsets.UTF_8);
        return new Res(r.getStatus(), s.isBlank() ? om.createObjectNode() : om.readTree(s), r.getHeader("X-Reading-Pass"));
    }
    JsonNode ok(HttpMethod m, String p, Who w, Object b) throws Exception {
        Res r = call(m, p, w, b, null);
        assertEquals(200, r.status(), r.body().toString());
        return r.data();
    }
    /** 旧用例验证的是「全局开关显示时可见」；新规则下还需要该用户被开放全部类别，因此默认以全开放用户身份请求。 */
    Who viewer;

    Who viewer() throws Exception {
        if (viewer == null) { viewer = reg(); grantAll(viewer); }
        return viewer;
    }
    void grantAll(Who w) {
        for (var c : CAT.categories()) db.update("insert into user_content_grants (user_id, category, granted_by, created_at) select ?, ?, 'test', now() where not exists (select 1 from user_content_grants where user_id = ? and category = ?)",
                w.id(), c.key(), w.id(), c.key());
    }
    void grant(Who w, String... cats) {
        for (String c : cats) db.update("insert into user_content_grants (user_id, category, granted_by, created_at) values (?, ?, 'test', now())", w.id(), c);
    }
    JsonNode post(String p, Object b) throws Exception { return ok(HttpMethod.POST, p, viewer(), b); }
    JsonNode get(String p) throws Exception { return ok(HttpMethod.GET, p, viewer(), null); }

    Who reg() throws Exception {
        Who g = anon();
        JsonNode d = ok(HttpMethod.POST, "/auth/register", g, Map.of("username", "c" + UUID.randomUUID().toString().replace("-", "").substring(0, 12),
                "password", "secret123", "phone", "163" + String.format("%08d", SEQ.incrementAndGet()), "deviceId", g.device()));
        return new Who(d.at("/user/id").asLong(), d.get("accessToken").asText(), g.device(), g.ip());
    }
    Who admin() throws Exception {
        Who g = anon();
        JsonNode d = ok(HttpMethod.POST, "/auth/login", g, Map.of("username", "admin", "password", "ForesightAdmin2026!"));
        return new Who(d.at("/user/id").asLong(), d.get("accessToken").asText(), g.device(), g.ip());
    }
    void hide(String... cats) { for (String c : cats) assertEquals(1, db.update("update content_switches set hidden = true where category = ?", c)); }
    void hideAll() { db.update("update content_switches set hidden = true"); }

    static Map<String, Object> birth(String d, String t, String g) { return Map.of("calendarType", "SOLAR", "gender", g, "solarDate", d, "birthTime", t); }
    static Map<String, Object> reading(String d, String t, String g, String topic) {
        return new HashMap<>(Map.of("birth", birth(d, t, g), "topic", topic));
    }
    static Set<String> ids(JsonNode n) {
        Set<String> s = new HashSet<>();
        n.findValues("ruleId").forEach(x -> s.add(x.asText()));
        n.findValues("ruleIds").forEach(a -> a.forEach(x -> s.add(x.asText())));
        return s;
    }
    static void assertNoneHidden(JsonNode n, Set<String> cats) {
        for (String id : ids(n)) {
            var e = CAT.entry(id);
            if (e != null) assertTrue(Collections.disjoint(e.categories(), cats), id + " 仍被输出");
        }
    }
    static Set<String> all() { Set<String> s = new HashSet<>(); CAT.categories().forEach(c -> s.add(c.key())); return s; }

    @Test
    void adminSwitchesDefaultOffAndAreAudited() throws Exception {
        Who a = admin(), u = reg();
        assertEquals(403, call(HttpMethod.GET, "/admin/content-switches", u, null, null).status());
        assertEquals(403, call(HttpMethod.PUT, "/admin/content-switches/SHENSHA", u, Map.of("hidden", true), null).status());
        JsonNode list = ok(HttpMethod.GET, "/admin/content-switches", a, null);
        assertEquals(11, list.size());
        for (JsonNode s : list) {
            assertFalse(s.get("hidden").asBoolean());
            assertTrue(s.get("count").asInt() > 0, s.toString());
            assertFalse(s.get("modules").isEmpty());
        }
        assertEquals(404, call(HttpMethod.PUT, "/admin/content-switches/NOPE", a, Map.of("hidden", true), null).status());
        assertEquals(400, call(HttpMethod.PUT, "/admin/content-switches/SHENSHA", a, Map.of(), null).status());
        int audits = audits();
        ok(HttpMethod.PUT, "/admin/content-switches/SHENSHA", a, Map.of("hidden", false));
        assertEquals(audits, audits());
        JsonNode on = ok(HttpMethod.PUT, "/admin/content-switches/SHENSHA", a, Map.of("hidden", true));
        assertTrue(on.get("hidden").asBoolean());
        assertEquals("admin", on.get("updatedBy").asText());
        assertEquals(audits + 1, audits());
        assertEquals("hidden=false->true", lastAudit());
        assertEquals(on, ok(HttpMethod.PUT, "/admin/content-switches/SHENSHA", a, Map.of("hidden", true)));
        assertEquals(audits + 1, audits());
        assertFalse(ids(post("/readings", reading("2001-08-11", "07:30", "MALE", "OVERALL"))).contains("SUP-BZ-001"));
        ok(HttpMethod.PUT, "/admin/content-switches/SHENSHA", a, Map.of("hidden", false));
        assertEquals(audits + 2, audits());
        assertEquals("hidden=true->false", lastAudit());
        assertTrue(ids(post("/readings", reading("2001-08-11", "07:30", "MALE", "OVERALL"))).contains("SUP-BZ-001"));
    }

    int audits() { return db.queryForObject("select count(*) from admin_audit_logs where action='UPDATE_CONTENT' and target_id='SHENSHA'", Integer.class); }
    String lastAudit() { return db.queryForObject("select detail from admin_audit_logs where action='UPDATE_CONTENT' and target_id='SHENSHA' order by id desc limit 1", String.class); }

    @Test
    void publicConfigExposesHiddenContentCategoriesWithoutLogin() throws Exception {
        JsonNode none = get("/site/public-config").get("hiddenContentCategories");
        assertTrue(none.isArray(), String.valueOf(none));
        assertEquals(0, none.size());
        hide("HEALTH", "SHENSHA");
        List<String> hidden = new ArrayList<>();
        get("/site/public-config").get("hiddenContentCategories").forEach(x -> hidden.add(x.asText()));
        List<String> expect = CAT.categories().stream().map(ContentCatalog.Category::key)
                .filter(k -> k.equals("HEALTH") || k.equals("SHENSHA")).toList();
        assertEquals(expect, hidden);
        db.update("update content_switches set hidden = false");
        assertEquals(0, get("/site/public-config").get("hiddenContentCategories").size());
    }

    @Test
    void inlineTermIsStrippedFromCitation() throws Exception {
        assertTrue(get("/meta/meihua/trigrams").toString().contains("寡妇之人"));
        hide("OTHER");
        String t = get("/meta/meihua/trigrams").toString();
        assertFalse(t.contains("寡妇之人"));
        assertTrue(t.contains("秀士、山林仙道之人"));
    }

    @Test
    void summaryDropsOnlyHiddenRule() throws Exception {
        var req = reading("2001-12-24", "00:30", "FEMALE", "MARRIAGE");
        assertEquals("婚姻共命中1条文档规则：辛金冬月见丙。", post("/readings", req).at("/report/summary/text").asText());
        hide("FEMALE_NEGATIVE");
        assertEquals("本专项暂无匹配的文档规则", post("/readings", req).at("/report/summary/text").asText());
    }

    @Test
    void everyCategoryIsEnforcedByTheFilter() {
        for (String c : all()) {
            ContentFilter f = new ContentFilter(Set.of(c), om);
            ObjectNode root = om.createObjectNode();
            var arr = root.putArray("list");
            int expect = 0;
            for (var e : CAT.entries()) {
                arr.addObject().put("ruleId", e.id());
                if (!e.categories().contains(c)) expect++;
            }
            assertTrue(expect < arr.size(), c);
            assertTrue(f.tree(root));
            assertEquals(expect, arr.size(), c);
        }
    }

    @ParameterizedTest
    @CsvSource({
            "SHENSHA,SUP-BZ-001,2001-08-11,07:30,MALE,OVERALL",
            "CHILD_SHA,SUP-BZ-043,2001-02-21,05:30,MALE,OVERALL",
            "DEATH_DATE,SUP-BZ-013,1981-06-05,03:30,FEMALE,DECADE",
            "FEMALE_NEGATIVE,SUP-BZ-052,1982-04-10,18:30,FEMALE,MARRIAGE",
            "FETAL_SEX,SUP-BZ-039,1961-08-07,20:30,MALE,CHILDREN",
            "MODERN_ANNOTATION,SUP-BZ-075,2001-03-22,05:30,MALE,CAREER",
            "DISASTER,SUP-BZ-004,1998-11-07,12:30,MALE,OVERALL",
            "OTHER,SUP-BZ-069,1971-10-26,21:30,FEMALE,OVERALL",
            "DEATH_DATE,DTS-HZ-YAO-008,1988-04-28,06:30,MALE,HEALTH",
            "KIN_HARM,SUP-BZ-026,1985-06-27,11:30,MALE,PARENTS"})
    void baziCategory(String cat, String id, String d, String t, String g, String topic) throws Exception {
        assertTrue(CAT.entry(id).categories().contains(cat));
        var req = reading(d, t, g, topic);
        assertTrue(ids(post("/readings", req)).contains(id));
        hide(cat);
        JsonNode out = post("/readings", req);
        assertFalse(ids(out).contains(id));
        assertNoneHidden(out, Set.of(cat));
        JsonNode batch = post("/readings/batch", Map.of("birth", birth(d, t, g), "topics", List.of(topic)));
        assertFalse(ids(batch).contains(id));
    }

    @Test
    void liuyaoCategories() throws Exception {
        var health = Map.of("topic", "health", "gender", "M", "method", "COIN", "datetime", "2024-12-22T10:00", "coins", List.of(8, 9, 7, 6, 6, 9));
        var wealth = Map.of("topic", "wealth", "gender", "M", "method", "COIN", "datetime", "2024-09-14T10:00", "coins", List.of(8, 8, 9, 7, 8, 9));
        assertTrue(ids(post("/liuyao/divine", health)).contains("SUP-LY-025"));
        JsonNode w = post("/liuyao/divine", wealth);
        assertTrue(ids(w).contains("SUP-LY-067"));
        assertFalse(w.toString().contains("兄弟爻动，代表卖压大"));
        assertFalse(w.toString().contains("周易六爻预测与股票"));
        assertTrue(get("/meta/liuyao/reference").toString().contains("\"股市\""));
        hide("HEALTH", "GAMBLING_FINANCE", "SHENSHA");
        assertNoneHidden(post("/liuyao/divine", health), Set.of("HEALTH"));
        assertNoneHidden(post("/liuyao/divine", wealth), Set.of("GAMBLING_FINANCE"));
        String ref = get("/meta/liuyao/reference").toString();
        assertFalse(ref.contains("\"股市\"") || ref.contains("\"证券\""));
        assertFalse(get("/meta/liuyao/topics").toString().contains("\"驿马\""));
    }

    @Test
    void otherModules() throws Exception {
        Map<String, Object> reqs = new LinkedHashMap<>();
        reqs.put("/readings", reading("1974-02-02", "22:30", "FEMALE", "TIAO_HOU"));
        reqs.put("/readings/sanming", Map.of("birth", birth("1985-06-27", "11:30", "MALE")));
        reqs.put("/readings/hepan", Map.of("partyA", Map.of("birth", birth("2001-08-11", "07:30", "MALE")),
                "partyB", Map.of("birth", birth("1989-10-18", "09:30", "FEMALE"))));
        reqs.put("/meihua/divine", Map.of("method", "MANUAL", "topic", "SHENG_CHAN", "lowerTrigram", 1, "movingLine", 3, "datetime", "2024-10-25T10:00", "upperTrigram", 3));
        reqs.put("/meihua/cezi", Map.of("text", "星", "topic", "HEALTH", "datetime", "2024-03-15T10:00"));
        var sm = reading("2001-08-11", "07:30", "MALE", "OVERALL");
        sm.put("includeSanming", true);
        assertTrue(ids(post("/readings", sm)).contains("SUP-SM-032"));
        for (var e : reqs.entrySet()) assertTrue(ids(post(e.getKey(), e.getValue())).stream().anyMatch(i -> CAT.entry(i) != null), e.getKey());
        var xlr = Map.of("mode", "TIME", "topic", "GENERAL", "gender", "MALE", "moment", Map.of("calendarType", "SOLAR", "solarDate", "2010-07-10", "time", "02:00"));
        assertTrue(post("/xiaoliuren/divine", xlr).toString().contains("白虎临子孙·补充旧说"));
        assertTrue(get("/meta/meihua/trigrams").toString().contains("歌妓"));
        hideAll();
        for (var e : reqs.entrySet()) {
            JsonNode out = post(e.getKey(), e.getValue());
            assertNoneHidden(out, all());
            assertFalse(out.toString().contains(ContentCatalog.SECTION_TITLE), e.getKey());
        }
        assertNoneHidden(post("/readings", sm), all());
        assertFalse(post("/xiaoliuren/divine", xlr).toString().contains("补充旧说"));
        assertFalse(get("/meta/meihua/trigrams").toString().contains("歌妓"));
    }

    @Test
    void ceziSupplementFollowsCategory() throws Exception {
        var cz = Map.of("text", "云", "topic", "MARRIAGE", "datetime", "2024-03-15T10:00");
        assertTrue(ids(post("/meihua/cezi", cz)).containsAll(List.of("SUP-CZ-104", "SUP-CZ-107")));
        hide("KIN_HARM");
        var out = ids(post("/meihua/cezi", cz));
        assertFalse(out.contains("SUP-CZ-104"));
        assertTrue(out.contains("SUP-CZ-107"));
    }

    @Test
    void hiddenTopicsAreRejected() throws Exception {
        var xlr = Map.of("mode", "TIME", "topic", "FIRSTBORN", "gender", "MALE", "moment", Map.of("calendarType", "SOLAR", "solarDate", "2010-07-10", "time", "02:00"));
        var cz = Map.of("text", "云", "topic", "VISIT", "datetime", "2024-03-15T10:00");
        ok(HttpMethod.POST, "/xiaoliuren/divine", viewer(), xlr);
        ok(HttpMethod.POST, "/meihua/cezi", viewer(), cz);
        hide("FETAL_SEX", "SHENSHA");
        for (Res r : List.of(call(HttpMethod.POST, "/xiaoliuren/divine", viewer(), xlr, null), call(HttpMethod.POST, "/meihua/cezi", viewer(), cz, null))) {
            assertEquals(403, r.status());
            assertEquals(40306, r.code());
        }
        String meta = get("/xiaoliuren/meta").toString();
        assertFalse(meta.contains("FIRSTBORN") || meta.contains("PREGNANCY") || meta.contains("怀胎男女"));
        assertFalse(get("/meihua/cezi/meta").toString().contains("VISIT"));
    }

    @Test
    void modernAnnotationsAreNeverVerbatim() throws Exception {
        String out = post("/readings", reading("2001-03-22", "05:30", "MALE", "CAREER")).toString();
        assertTrue(out.contains(SourceAnonymizer.INSTANCE.titleMask()));
        for (JsonNode r : CAT.file("bazi")) {
            if (!r.path("modern").asBoolean()) continue;
            var c = ContentCatalog.citations(r).get(0);
            assertNull(c.quote());
            assertEquals(SourceAnonymizer.INSTANCE.titleMask(), c.book());
            String q = r.at("/citations/0/quote").asText();
            assertFalse(r.path("text").asText().contains(q) || r.path("plainText").asText().contains(q), r.path("id").asText());
        }
        for (JsonNode r : CAT.file("liuyao"))
            if (r.path("modern").asBoolean()) assertFalse(r.path("text").asText().contains(r.path("quote").asText()));
    }

    @Test
    void deepReportAndPdf() throws Exception {
        var req = Map.of("birth", birth("2001-08-11", "07:30", "MALE"), "targetYear", 2027, "includeSanming", true);
        assertTrue(ids(post("/readings/deep-report/preview", req)).contains("SUP-BZ-001"));
        hideAll();
        assertNoneHidden(post("/readings/deep-report/preview", req), all());
        var r = om.convertValue(req, com.foresight.dto.DeepReport.Request.class);
        var chart = charts.compute(r.birth(), om.convertValue(Map.of(), com.foresight.dto.ChartOptions.class)).chart();
        var plan = new com.foresight.report.DeepReportAssembler.Plan(chart, null, true, 2027, 3, true, true);
        assertFalse(pdfText(plan).contains(ContentCatalog.SECTION_TITLE));
        db.update("update content_switches set hidden = false");
        assertTrue(pdfText(plan).contains(ContentCatalog.SECTION_TITLE));
    }

    String pdfText(com.foresight.report.DeepReportAssembler.Plan plan) throws Exception {
        try (PDDocument doc = Loader.loadPDF(pdf.render(assembler.assemble(plan, new com.foresight.security.Caller(viewer().id(), null)), java.time.LocalDate.of(2026, 12, 29)))) {
            return new PDFTextStripper().getText(doc).replaceAll("\\s+", "");
        }
    }

    @Test
    void dedupeKeyFollowsSwitchState() throws Exception {
        gate.setEnabled(true);
        Who u = reg();
        grantAll(u);
        var req = reading("2001-08-11", "07:30", "MALE", "OVERALL");
        Res first = call(HttpMethod.POST, "/readings", u, req, null);
        assertTrue(ids(first.data()).contains("SUP-BZ-001"));
        long id = first.data().get("recordId").asLong();
        assertEquals(id, call(HttpMethod.POST, "/readings", u, req, first.pass()).data().get("recordId").asLong());
        hide("SHENSHA");
        Res again = call(HttpMethod.POST, "/readings", u, req, first.pass());
        assertEquals(200, again.status(), again.body().toString());
        assertFalse(ids(again.data()).contains("SUP-BZ-001"));
        assertNotEquals(id, again.data().get("recordId").asLong());
        String stored = db.queryForObject("select result_json from reading_history where user_id=? order by id desc limit 1", String.class, u.id());
        assertFalse(stored.contains("SUP-BZ-001"));
    }

    @Test
    void adminCanViewCategoryItemsMatchingSummary() throws Exception {
        Who a = admin(), u = reg();
        JsonNode list = ok(HttpMethod.GET, "/admin/content-switches", a, null);
        hide("SHENSHA", "HEALTH");
        list = ok(HttpMethod.GET, "/admin/content-switches", a, null);
        int total = 0, multi = 0;
        for (JsonNode s : list) {
            String key = s.get("key").asText();
            assertEquals(403, call(HttpMethod.GET, "/admin/content-switches/" + key + "/items", u, null, null).status());
            JsonNode d = ok(HttpMethod.GET, "/admin/content-switches/" + key.toLowerCase(Locale.ROOT) + "/items", a, null);
            assertEquals(key, d.get("key").asText());
            assertEquals(s.get("name").asText(), d.get("name").asText());
            assertEquals(s.get("hidden").asBoolean(), d.get("hidden").asBoolean());
            assertEquals(s.get("count").asInt(), d.get("count").asInt());
            assertEquals(s.get("modules"), d.get("modules"));
            JsonNode items = d.get("items");
            assertEquals(s.get("count").asInt(), items.size(), key);
            total += items.size();
            Map<String, Integer> byModule = new LinkedHashMap<>();
            Set<String> seen = new HashSet<>();
            for (JsonNode it : items) {
                String id = it.get("id").asText();
                assertTrue(seen.add(id), id + " 重复");
                var e = CAT.entry(id);
                assertNotNull(e, id);
                assertEquals(e.module(), it.get("module").asText(), id);
                assertTrue(e.categories().contains(key), id);
                byModule.merge(e.module(), 1, Integer::sum);
                assertFalse(it.get("title").asText("").isBlank(), id + " 缺少标题");
                assertFalse(it.get("kind").asText("").isBlank(), id);
                Set<String> cats = new LinkedHashSet<>();
                for (JsonNode c : it.get("categories")) {
                    cats.add(c.get("key").asText());
                    boolean h = c.get("key").asText().equals("SHENSHA") || c.get("key").asText().equals("HEALTH");
                    assertEquals(h, c.get("hidden").asBoolean(), id + " " + c);
                }
                assertEquals(e.categories(), cats, id);
                if (cats.size() > 1) multi++;
                if (!it.get("kind").asText().equals("TERM"))
                    assertTrue(!it.path("text").asText("").isBlank() || !it.get("citations").isEmpty(), id + " 缺少原文与引文：" + it);
            }
            Map<String, Integer> expect = new LinkedHashMap<>();
            for (JsonNode m : s.get("modules")) expect.put(m.get("module").asText(), m.get("count").asInt());
            assertEquals(expect, byModule, key);
        }
        assertTrue(multi > 0);
        assertEquals(CAT.entries().size() > 0, total > 0);
        Res nope = call(HttpMethod.GET, "/admin/content-switches/NOPE/items", a, null, null);
        assertEquals(404, nope.status());
        assertEquals(40401, nope.code());
        Res anon = call(HttpMethod.GET, "/admin/content-switches/SHENSHA/items", anon(), null, null);
        assertTrue(anon.status() == 401 || anon.status() == 403, anon.body().toString());
        Res denied = call(HttpMethod.GET, "/admin/content-switches/SHENSHA/items", u, null, null);
        assertEquals(403, denied.status());
        assertEquals(40300, denied.code());
    }

    @Test
    void categoryItemsCarryReadableContent() throws Exception {
        Who a = admin();
        JsonNode d = ok(HttpMethod.GET, "/admin/content-switches/SHENSHA/items", a, null);
        Map<String, JsonNode> byId = new HashMap<>();
        d.get("items").forEach(it -> byId.put(it.get("id").asText(), it));
        JsonNode bz = byId.get("SUP-BZ-001");
        assertEquals("命带阳刃", bz.get("title").asText());
        assertTrue(bz.get("text").asText().contains("阳刃"));
        assertTrue(bz.get("source").asText().contains("渊海子平"), bz.toString());
        assertEquals("SUPPLEMENT", bz.get("kind").asText());
        JsonNode term = byId.get("term:驿马");
        assertNotNull(term);
        assertEquals("TERM", term.get("kind").asText());
        assertTrue(term.get("title").asText().contains("驿马"), term.toString());
        JsonNode rule = byId.get("MH-REN-C-188");
        assertNotNull(rule);
        assertEquals("RULE", rule.get("kind").asText());
        assertFalse(rule.get("citations").isEmpty());
        JsonNode fetal = ok(HttpMethod.GET, "/admin/content-switches/FETAL_SEX/items", a, null);
        Map<String, JsonNode> f = new HashMap<>();
        fetal.get("items").forEach(it -> f.put(it.get("id").asText(), it));
        assertTrue(f.get("xlr:FIRSTBORN").get("title").asText().contains("头胎男女"));
        assertTrue(f.get("xlr:FIRSTBORN").get("text").asText().contains("头胎"));
        JsonNode death = ok(HttpMethod.GET, "/admin/content-switches/DEATH_DATE/items", a, null);
        Map<String, JsonNode> dd = new HashMap<>();
        death.get("items").forEach(it -> dd.put(it.get("id").asText(), it));
        assertEquals("腾蛇临赤口为横死鬼", dd.get("xlr:/topics/HYSTERIA/onPalace/赤口").get("text").asText());
        JsonNode modern = ok(HttpMethod.GET, "/admin/content-switches/MODERN_ANNOTATION/items", a, null);
        for (JsonNode it : modern.get("items")) {
            assertFalse(it.toString().contains(".txt"), it.toString());
        }
        // 所有条目都能解析出标题，且没有条目退回为只有编码
        for (var e : CAT.entries()) {
            var info = com.foresight.output.ContentDetails.INSTANCE.info(e.id());
            assertNotNull(info, e.id());
            assertNotEquals(e.id(), info.title(), e.id() + " 未解析到内容");
        }
    }
}

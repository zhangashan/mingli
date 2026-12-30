package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.output.ContentCatalog;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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

/** 按用户开放内容类别：默认不开放、授权后可见、全局隐藏优先、匿名全部隐藏、历史读取再过滤、管理员鉴权。 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ContentUserGrantApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired JdbcTemplate db;
    @Autowired com.foresight.security.SecurityRateLimiter limiter;

    static final AtomicInteger SEQ = new AtomicInteger(300);
    static final ContentCatalog CAT = ContentCatalog.INSTANCE;
    static final String SHENSHA_RULE = "SUP-BZ-001";

    record Who(long id, String jwt, String device, String ip) {}
    record Res(int status, JsonNode body) { JsonNode data() { return body.get("data"); } }

    @BeforeEach void before() { limiter.resetAll(); reset(); }
    @AfterEach void after() { reset(); limiter.resetAll(); }

    void reset() {
        db.update("update content_switches set hidden = false");
        db.update("delete from user_content_grants");
    }

    static Who anon() { int n = SEQ.incrementAndGet(); return new Who(0, null, "cg-" + UUID.randomUUID(), "10.142." + (n / 250 % 250) + "." + (n % 250)); }

    Res call(HttpMethod m, String path, Who w, Object body) throws Exception {
        var b = request(m, "/api/v1" + path).header("X-Real-IP", w.ip()).header("X-Device-Id", w.device());
        if (w.jwt() != null) b.header("Authorization", "Bearer " + w.jwt());
        if (body != null) b.contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body));
        MockHttpServletResponse r = mvc.perform(b).andReturn().getResponse();
        String s = r.getContentAsString(StandardCharsets.UTF_8);
        return new Res(r.getStatus(), s.isBlank() ? om.createObjectNode() : om.readTree(s));
    }

    JsonNode ok(HttpMethod m, String p, Who w, Object b) throws Exception {
        Res r = call(m, p, w, b);
        assertEquals(200, r.status(), r.body().toString());
        return r.data();
    }

    Who reg() throws Exception {
        Who g = anon();
        JsonNode d = ok(HttpMethod.POST, "/auth/register", g, Map.of("username", "g" + UUID.randomUUID().toString().replace("-", "").substring(0, 12),
                "password", "secret123", "phone", "167" + String.format("%08d", SEQ.incrementAndGet()), "deviceId", g.device()));
        return new Who(d.at("/user/id").asLong(), d.get("accessToken").asText(), g.device(), g.ip());
    }

    Who admin() throws Exception {
        Who g = anon();
        JsonNode d = ok(HttpMethod.POST, "/auth/login", g, Map.of("username", "admin", "password", "ForesightAdmin2026!"));
        return new Who(d.at("/user/id").asLong(), d.get("accessToken").asText(), g.device(), g.ip());
    }

    void grant(Who admin, Who u, String... cats) throws Exception {
        ok(HttpMethod.PUT, "/admin/users/" + u.id() + "/content-grants", admin, Map.of("categories", List.of(cats)));
    }

    static Map<String, Object> shenshaReading() {
        return new HashMap<>(Map.of("birth", Map.of("calendarType", "SOLAR", "gender", "MALE", "solarDate", "2001-08-11", "birthTime", "07:30"), "topic", "OVERALL"));
    }

    static Set<String> ids(JsonNode n) {
        Set<String> s = new HashSet<>();
        n.findValues("ruleId").forEach(x -> s.add(x.asText()));
        n.findValues("ruleIds").forEach(a -> a.forEach(x -> s.add(x.asText())));
        return s;
    }

    static List<String> strings(JsonNode a) { List<String> l = new ArrayList<>(); a.forEach(x -> l.add(x.asText())); return l; }

    static List<String> allKeys() { return CAT.categories().stream().map(ContentCatalog.Category::key).toList(); }

    boolean sees(Who w) throws Exception {
        return ids(ok(HttpMethod.POST, "/readings", w, shenshaReading())).contains(SHENSHA_RULE);
    }

    @Test
    void defaultIsClosedAndGrantOpensOnlyThatUser() throws Exception {
        Who a = admin(), u = reg(), v = reg();
        assertTrue(CAT.entry(SHENSHA_RULE).categories().contains("SHENSHA"));
        // 默认不开放
        assertFalse(sees(u), "新用户默认不应看到受控类别");
        assertFalse(sees(anon()), "匿名访问者不应看到受控类别");
        assertEquals(allKeys(), strings(ok(HttpMethod.GET, "/site/public-config", anon(), null).get("hiddenContentCategories")));
        assertEquals(allKeys(), strings(ok(HttpMethod.GET, "/site/public-config", u, null).get("hiddenContentCategories")));

        JsonNode g = ok(HttpMethod.GET, "/admin/users/" + u.id() + "/content-grants", a, null);
        assertEquals(0, g.get("categories").size());
        assertEquals(allKeys().size(), g.get("allCategories").size());
        for (JsonNode c : g.get("allCategories")) {
            assertFalse(c.get("name").asText().isBlank());
            assertTrue(c.get("modules").isArray());
            assertFalse(c.get("hidden").asBoolean());
        }

        // 只开放 SHENSHA
        grant(a, u, "shensha");
        assertTrue(sees(u), "开放 SHENSHA 后应看到");
        assertFalse(sees(v), "其他用户不受影响");
        assertFalse(sees(anon()));
        List<String> hidden = strings(ok(HttpMethod.GET, "/site/public-config", u, null).get("hiddenContentCategories"));
        assertFalse(hidden.contains("SHENSHA"));
        assertEquals(allKeys().size() - 1, hidden.size());
        JsonNode vis = ok(HttpMethod.GET, "/user/content-visibility", u, null);
        assertTrue(vis.get("loggedIn").asBoolean());
        assertEquals(List.of("SHENSHA"), strings(vis.get("visibleContentCategories")));
        assertEquals(List.of("SHENSHA"), strings(vis.get("grantedCategories")));
        JsonNode anonVis = ok(HttpMethod.GET, "/user/content-visibility", anon(), null);
        assertFalse(anonVis.get("loggedIn").asBoolean());
        assertEquals(allKeys(), strings(anonVis.get("hiddenContentCategories")));

        // 全局隐藏优先：即使已开放也隐藏
        db.update("update content_switches set hidden = true where category = 'SHENSHA'");
        assertFalse(sees(u), "全局隐藏时即使开放也不可见");
        assertTrue(strings(ok(HttpMethod.GET, "/site/public-config", u, null).get("hiddenContentCategories")).contains("SHENSHA"));
        assertTrue(ok(HttpMethod.GET, "/admin/users/" + u.id() + "/content-grants", a, null).get("allCategories").toString().contains("\"key\":\"SHENSHA\""));
        db.update("update content_switches set hidden = false where category = 'SHENSHA'");
        assertTrue(sees(u));

        // 整体覆盖为空即收回
        grant(a, u, new String[0]);
        assertFalse(sees(u));
        assertEquals(0, db.queryForObject("select count(*) from user_content_grants where user_id = ?", Integer.class, u.id()));
    }

    @Test
    void adminEndpointsRequireAdminAndValidate() throws Exception {
        Who a = admin(), u = reg();
        String p = "/admin/users/" + u.id() + "/content-grants";
        assertEquals(401, call(HttpMethod.GET, p, anon(), null).status());
        assertEquals(403, call(HttpMethod.GET, p, u, null).status());
        assertEquals(403, call(HttpMethod.PUT, p, u, Map.of("categories", List.of("SHENSHA"))).status());
        assertEquals(401, call(HttpMethod.GET, "/admin/content-grants?category=SHENSHA", anon(), null).status());
        assertEquals(403, call(HttpMethod.GET, "/admin/content-grants?category=SHENSHA", u, null).status());
        assertEquals(404, call(HttpMethod.GET, "/admin/users/99999999/content-grants", a, null).status());
        assertEquals(404, call(HttpMethod.PUT, "/admin/users/99999999/content-grants", a, Map.of("categories", List.of())).status());
        assertEquals(400, call(HttpMethod.PUT, p, a, Map.of()).status());
        assertEquals(400, call(HttpMethod.PUT, p, a, Map.of("categories", List.of("NOPE"))).status());
        assertEquals(400, call(HttpMethod.GET, "/admin/content-grants?category=NOPE", a, null).status());
        assertEquals(400, call(HttpMethod.GET, "/admin/content-grants", a, null).status());

        int audits = db.queryForObject("select count(*) from admin_audit_logs where action = 'UPDATE_CONTENT_GRANTS' and target_id = ?", Integer.class, String.valueOf(u.id()));
        JsonNode r = ok(HttpMethod.PUT, p, a, Map.of("categories", List.of("HEALTH", "SHENSHA", "HEALTH")));
        assertEquals(List.of("SHENSHA", "HEALTH"), strings(r.get("categories")));
        assertEquals("admin", db.queryForObject("select granted_by from user_content_grants where user_id = ? and category = 'HEALTH'", String.class, u.id()));
        assertEquals(audits + 1, db.queryForObject("select count(*) from admin_audit_logs where action = 'UPDATE_CONTENT_GRANTS' and target_id = ?", Integer.class, String.valueOf(u.id())));
        ok(HttpMethod.PUT, p, a, Map.of("categories", List.of("SHENSHA", "HEALTH")));
        assertEquals(audits + 1, db.queryForObject("select count(*) from admin_audit_logs where action = 'UPDATE_CONTENT_GRANTS' and target_id = ?", Integer.class, String.valueOf(u.id())));
        assertEquals("categories=[]->[SHENSHA,HEALTH]", db.queryForObject("select detail from admin_audit_logs where action = 'UPDATE_CONTENT_GRANTS' and target_id = ? order by id desc limit 1", String.class, String.valueOf(u.id())));

        JsonNode listed = ok(HttpMethod.GET, "/admin/content-grants?category=health", a, null);
        boolean found = false;
        for (JsonNode x : listed.get("list")) if (x.get("userId").asLong() == u.id()) found = true;
        assertTrue(found, listed.toString());
    }

    @Test
    void savedRecordsAreRefilteredForCurrentUser() throws Exception {
        Who a = admin(), u = reg();
        grant(a, u, allKeys().toArray(String[]::new));
        JsonNode created = ok(HttpMethod.POST, "/readings", u, shenshaReading());
        assertTrue(ids(created).contains(SHENSHA_RULE));
        long recordId = created.get("recordId").asLong();
        assertTrue(recordId > 0);
        String tok = ok(HttpMethod.POST, "/readings/" + recordId + "/share", u, Map.of("showBirthDate", false)).get("shareToken").asText();

        Long historyId = db.queryForObject("select id from reading_history where user_id = ? and record_id = ? order by id desc limit 1", Long.class, u.id(), recordId);
        assertNotNull(historyId);
        assertTrue(ids(ok(HttpMethod.GET, "/readings/" + recordId, u, null)).contains(SHENSHA_RULE));
        assertTrue(ids(ok(HttpMethod.GET, "/history/" + historyId, u, null)).contains(SHENSHA_RULE));
        // 分享页按匿名处理
        assertFalse(ids(ok(HttpMethod.GET, "/share/" + tok, anon(), null)).contains(SHENSHA_RULE));
        assertFalse(ids(ok(HttpMethod.GET, "/share/" + tok, u, null)).contains(SHENSHA_RULE), "分享页即使本人查看也按匿名");

        // 收回开放后，以前保存的记录与历史在读取时按当前用户再过滤
        grant(a, u, new String[0]);
        JsonNode detail = ok(HttpMethod.GET, "/readings/" + recordId, u, null);
        assertFalse(ids(detail).contains(SHENSHA_RULE));
        JsonNode hist = ok(HttpMethod.GET, "/history/" + historyId, u, null);
        assertFalse(ids(hist).contains(SHENSHA_RULE), hist.toString());
        JsonNode list = ok(HttpMethod.GET, "/readings", u, null);
        String stored = db.queryForObject("select summary_text from fortune_records where id = ?", String.class, recordId);
        for (JsonNode item : list.get("list")) if (item.get("id").asLong() == recordId && stored != null && stored.contains("阳刃"))
            assertFalse(item.get("summary").asText("").contains("阳刃"), item.toString());
        // 库中内容不被改写
        assertTrue(db.queryForObject("select report_json from fortune_records where id = ?", String.class, recordId).contains(SHENSHA_RULE));

        // 再次开放后又能看到
        grant(a, u, "SHENSHA");
        assertTrue(ids(ok(HttpMethod.GET, "/readings/" + recordId, u, null)).contains(SHENSHA_RULE));
        assertTrue(ids(ok(HttpMethod.GET, "/history/" + historyId, u, null)).contains(SHENSHA_RULE));
    }
}

package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.quota.QuotaService;
import com.foresight.retention.CheckinService;
import com.foresight.security.SecurityRateLimiter;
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
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@org.junit.jupiter.api.extension.ExtendWith(org.springframework.boot.test.system.OutputCaptureExtension.class)
class ReleaseSecurityFixesTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired JdbcTemplate db;
    @Autowired CheckinService checkins;
    @Autowired SecurityRateLimiter limiter;

    static final Map<String, Object> SOLAR = Map.of("calendarType", "SOLAR", "gender", "MALE", "solarDate", "1998-12-23", "birthTime", "20:30");
    static final Map<String, Object> XLR = Map.of("mode", "TIME", "topic", "WEALTH", "gender", "MALE",
            "moment", Map.of("calendarType", "SOLAR", "solarDate", "2010-07-20", "time", "20:00"));
    static final Map<String, Object> MH = Map.of("method", "MANUAL", "topic", "QIU_CAI", "datetime", "2024-03-15T16:00",
            "upperTrigram", 2, "lowerTrigram", 3, "movingLine", 1);
    static final Map<String, Object> LY = Map.of("method", "MANUAL", "topic", "WEALTH", "datetime", "2024-03-15T16:00",
            "hexagramKey", "1-5", "movingLines", List.of(3));
    static final AtomicInteger SEQ = new AtomicInteger(9000);

    record Who(long id, String jwt, String guest, String device, String ip) {}
    record Res(int status, JsonNode body, String pass) {
        JsonNode data() { return body.get("data"); }
        int code() { return body.get("code").asInt(); }
    }

    static String ip() { int n = SEQ.incrementAndGet(); return "10.91." + (n / 250 % 250) + "." + (n % 250); }

    @Autowired com.foresight.quota.ReadingGate gate;
    @BeforeEach void setup() { limiter.resetAll(); gate.setEnabled(true); }
    @AfterEach void gateOff() { gate.setEnabled(false); }
    @AfterEach void reset() { limiter.resetAll(); db.update("update site_configs set config_value='100' where config_key='quota_invite_total_cap'"); }

    Res call(HttpMethod m, String path, Who w, Object body) throws Exception {
        var b = request(m, "/api/v1" + path);
        b.header("X-Real-IP", w == null ? ip() : w.ip());
        if (w != null && w.jwt() != null) b.header("Authorization", "Bearer " + w.jwt());
        if (w != null && w.guest() != null) b.header("X-Guest-Token", w.guest());
        if (w != null && w.device() != null) b.header("X-Device-Id", w.device());
        if (body != null) b.contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body));
        MockHttpServletResponse r = mvc.perform(b).andReturn().getResponse();
        String s = r.getContentAsString(StandardCharsets.UTF_8);
        return new Res(r.getStatus(), s.isBlank() ? om.createObjectNode() : om.readTree(s), r.getHeader("X-Reading-Pass"));
    }
    Res ok(HttpMethod m, String p, Who w, Object b) throws Exception {
        Res r = call(m, p, w, b);
        assertEquals(200, r.status(), r.body().toString());
        assertEquals(0, r.code(), r.body().toString());
        return r;
    }
    JsonNode get(String p, Who w) throws Exception { return ok(HttpMethod.GET, p, w, null).data(); }

    Who guest() throws Exception {
        Who g = new Who(0, null, null, "rd-" + UUID.randomUUID(), ip());
        String tok = ok(HttpMethod.POST, "/guest/session", g, null).data().get("guestToken").asText();
        return new Who(0, null, tok, g.device(), g.ip());
    }
    Who reg() throws Exception {
        Who g = guest();
        Map<String, Object> m = new HashMap<>();
        m.put("username", "r" + UUID.randomUUID().toString().replace("-", "").substring(0, 12));
        m.put("password", "secret123");
        m.put("phone", "165" + String.format("%08d", SEQ.incrementAndGet()));
        m.put("deviceId", g.device());
        JsonNode d = ok(HttpMethod.POST, "/auth/register", g, m).data();
        return new Who(d.at("/user/id").asLong(), d.get("accessToken").asText(), null, g.device(), g.ip());
    }
    Who admin() throws Exception {
        Who g = new Who(0, null, null, "rd-" + UUID.randomUUID(), ip());
        JsonNode d = ok(HttpMethod.POST, "/auth/login", g, Map.of("username", "admin", "password", "ForesightAdmin2026!")).data();
        return new Who(d.at("/user/id").asLong(), d.get("accessToken").asText(), null, g.device(), g.ip());
    }
    int left(Who w) throws Exception { return get("/quota", w).get("remaining").asInt(); }

    @Autowired com.foresight.retention.HistoryService history;
    @Autowired com.foresight.security.BodySizeLimitFilter bodyLimit;

    Res withPass(String path, Who w, String pass, Object body) throws Exception {
        var b = request(HttpMethod.POST, "/api/v1" + path).header("X-Real-IP", w.ip()).header("X-Device-Id", w.device())
                .header("X-Reading-Pass", pass).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body));
        if (w.jwt() != null) b.header("Authorization", "Bearer " + w.jwt());
        if (w.guest() != null) b.header("X-Guest-Token", w.guest());
        MockHttpServletResponse r = mvc.perform(b).andReturn().getResponse();
        return new Res(r.getStatus(), om.readTree(r.getContentAsString(StandardCharsets.UTF_8)), r.getHeader("X-Reading-Pass"));
    }
    static Map<String, Object> birth(Object... kv) {
        Map<String, Object> m = new HashMap<>(SOLAR);
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }
    int rows(Who u) { return db.queryForObject("select count(*) from reading_history where user_id=?", Integer.class, u.id()); }
    String lastInput(Who u) { return db.queryForObject("select input_json from reading_history where user_id=? order by id desc limit 1", String.class, u.id()); }
    static final List<String> ALL = Arrays.stream(com.foresight.domain.Topic.values()).map(Enum::name).toList();

    // R-01
    @Test
    void oversizedJunkFieldsAreRejected() throws Exception {
        Who g = guest();
        String pass = ok(HttpMethod.POST, "/readings", g, Map.of("birth", SOLAR, "topic", "OVERALL")).pass();
        String junk = "x".repeat(100_000);
        Res r = withPass("/readings/batch", g, pass, Map.of("birth", birth("pillars", Map.of("year", junk)), "topics", ALL, "targetYear", 2027, "save", false));
        assertEquals(413, r.status());
        assertEquals(41301, r.code());
        r = withPass("/readings/sanming", g, pass, Map.of("birth", birth("hourUnknown", true, "birthTime", junk)));
        assertEquals(413, r.status());
        assertEquals(413, call(HttpMethod.POST, "/meihua/divine", g, Map.of("junk", junk)).status());
        assertEquals(1, get("/history", g).get("total").asInt());
    }

    @Test
    void chunkedBodyIsLimitedToo() throws Exception {
        var req = new org.springframework.mock.web.MockHttpServletRequest("POST", "/api/v1/readings") {
            @Override public long getContentLengthLong() { return -1; }
        };
        req.setContent(new byte[100_000]);
        var res = new MockHttpServletResponse();
        bodyLimit.doFilter(req, res, (a, b) -> fail("must not pass"));
        assertEquals(413, res.getStatus());
        var small = new org.springframework.mock.web.MockHttpServletRequest("POST", "/api/v1/readings") {
            @Override public long getContentLengthLong() { return -1; }
        };
        small.setContent("{}".getBytes());
        bodyLimit.doFilter(small, new MockHttpServletResponse(), (a, b) -> assertEquals(2, a.getInputStream().readAllBytes().length));
    }

    @Test
    void longStringsWithinBodyLimitAreRejected() throws Exception {
        Who u = reg();
        String s = "x".repeat(1000);
        assertEquals(400, call(HttpMethod.POST, "/readings", u, Map.of("birth", birth("pillars", Map.of("year", s)), "topic", "OVERALL")).status());
        assertEquals(400, call(HttpMethod.POST, "/readings/sanming", u, Map.of("birth", birth("hourUnknown", true, "birthTime", s))).status());
        assertEquals(400, call(HttpMethod.POST, "/charts/calculate", u, Map.of("birth", birth("solarDate", s))).status());
        assertEquals(400, call(HttpMethod.POST, "/readings", u, Map.of("birth", SOLAR, "topic", "OVERALL", "options", Map.of("birthplace", Map.of("name", s)))).status());
        assertEquals(400, call(HttpMethod.POST, "/readings/hepan", u, Map.of("partyA", Map.of("birth", SOLAR, "options", Map.of("birthplace", Map.of("code", s))), "partyB", Map.of("birth", SOLAR))).status());
        assertEquals(400, call(HttpMethod.POST, "/xiaoliuren/divine", u, Map.of("mode", "TIME", "topic", "WEALTH", "moment", Map.of("calendarType", "SOLAR", "solarDate", s))).status());
        assertEquals(0, rows(u));
    }

    @Test
    void historyStoresOnlyNormalizedInput() throws Exception {
        Who u = reg();
        var noisy = birth("pillars", Map.of("year", "JUNK"), "lunarYear", 1999);
        ok(HttpMethod.POST, "/readings", u, Map.of("birth", noisy, "topic", "OVERALL", "targetYear", 2030, "decadeIndex", 3));
        String in = lastInput(u);
        assertFalse(in.contains("JUNK") || in.contains("2030") || in.contains("decadeIndex") || in.contains("1999"), in);
        assertTrue(in.contains("1998-12-23"), in);
        ok(HttpMethod.POST, "/readings/sanming", u, Map.of("birth", birth("hourUnknown", true, "birthTime", "JUNK")));
        assertFalse(lastInput(u).contains("JUNK"), lastInput(u));
        ok(HttpMethod.POST, "/readings/batch", u, Map.of("birth", noisy, "topics", List.of("WEALTH", "CAREER")));
        assertFalse(lastInput(u).contains("JUNK") || lastInput(u).contains("topics"), lastInput(u));
        ok(HttpMethod.POST, "/readings/hepan", u, Map.of("partyA", Map.of("birth", noisy), "partyB", Map.of("birth", birth("gender", "FEMALE"))));
        assertFalse(lastInput(u).contains("JUNK"), lastInput(u));
    }

    @Test
    void historyByteCaps() throws Exception {
        Who u = reg();
        var c = new com.foresight.security.Caller(u.id(), null);
        history.recordHepan(c, "a", "b", "s", Map.of("x", "y".repeat(5000)), Map.of());
        history.recordHepan(c, "a", "b", "s", Map.of(), Map.of("x", "y".repeat(1_100_000)));
        assertEquals(0, rows(u));
        db.update("insert into reading_history (user_id, module, title, result_json, created_at, snapshot_bytes) values (?,?,?,?,now(),?)",
                u.id(), "MEIHUA", "old", "{}", com.foresight.retention.HistoryService.MAX_USER_BYTES);
        ok(HttpMethod.POST, "/meihua/divine", u, MH);
        assertEquals(1, rows(u));
        assertEquals(0, db.queryForObject("select count(*) from reading_history where user_id=? and title='old'", Integer.class, u.id()));
    }

    @Test
    void repeatedFreeViewsDoNotAddHistory() throws Exception {
        Who u = reg();
        Res first = ok(HttpMethod.POST, "/readings", u, Map.of("birth", SOLAR, "topic", "OVERALL"));
        db.update("update reading_history set created_at = '2020-01-01 00:00:00' where user_id=?", u.id());
        assertEquals(200, withPass("/readings", u, first.pass(), Map.of("birth", SOLAR, "topic", "OVERALL", "save", false)).status());
        assertEquals(1, rows(u));
        assertEquals(first.data().get("recordId").asLong(), db.queryForObject("select record_id from reading_history where user_id=?", Long.class, u.id()));
        assertFalse(get("/history", u).get("list").get(0).get("createdAt").asText().startsWith("2020"));
        var batch = Map.of("birth", SOLAR, "topics", ALL, "targetYear", 2027, "save", false);
        assertEquals(200, withPass("/readings/batch", u, first.pass(), batch).status());
        assertEquals(200, withPass("/readings/batch", u, first.pass(), batch).status());
        assertEquals(ALL.size(), rows(u), "every topic snapshot fits under the cap and is stored once");
        for (int i = 0; i < 3; i++) assertEquals(200, withPass("/readings/sanming", u, first.pass(), Map.of("birth", SOLAR)).status());
        for (int i = 0; i < 3; i++) ok(HttpMethod.POST, "/readings/sanming", u, Map.of("chartId", first.data().get("recordId").asLong()));
        assertEquals(ALL.size() + 2, rows(u));
        ok(HttpMethod.POST, "/readings", u, Map.of("birth", SOLAR, "topic", "OVERALL"));
        assertEquals(ALL.size() + 3, rows(u), "a paid reading still adds a row");
    }

    // R-04
    @Test
    void dedupeDistinguishesDecadeSanmingAndSchool() throws Exception {
        Who u = reg();
        Res first = ok(HttpMethod.POST, "/readings", u, Map.of("birth", SOLAR, "topic", "DECADE", "decadeIndex", 2));
        long id = first.data().get("recordId").asLong();
        String p = first.pass();
        assertEquals(id, withPass("/readings", u, p, Map.of("birth", SOLAR, "topic", "DECADE", "decadeIndex", 2)).data().get("recordId").asLong());
        long other = withPass("/readings", u, p, Map.of("birth", SOLAR, "topic", "DECADE", "decadeIndex", 5)).data().get("recordId").asLong();
        assertNotEquals(id, other);
        assertEquals(5, get("/readings/" + other, u).at("/report/decadeInfo/index").asInt());
        long sm = withPass("/readings", u, p, Map.of("birth", SOLAR, "topic", "DECADE", "decadeIndex", 2, "includeSanming", true)).data().get("recordId").asLong();
        assertNotEquals(id, sm);
        assertEquals(sm, withPass("/readings", u, p, Map.of("birth", SOLAR, "topic", "DECADE", "decadeIndex", 2, "includeSanming", true)).data().get("recordId").asLong());
        long s1 = withPass("/readings", u, p, Map.of("birth", SOLAR, "topic", "CHILDREN", "options", Map.of("childrenSchool", "ZHENQUAN_GUANSHA"))).data().get("recordId").asLong();
        long s2 = withPass("/readings", u, p, Map.of("birth", SOLAR, "topic", "CHILDREN", "options", Map.of("childrenSchool", "DITIAN_SHISHANG"))).data().get("recordId").asLong();
        assertNotEquals(s1, s2);
        assertEquals(5, rows(u));
    }

    // R-05
    @Test
    void phoneNumbersAreMaskedInRealLogOutput(org.springframework.boot.test.system.CapturedOutput out) throws Exception {
        call(HttpMethod.POST, "/auth/login", null, Map.of("username", "13912345678", "password", "wrong-pass-1"));
        var log = org.slf4j.LoggerFactory.getLogger("masktest");
        log.warn("mask-probe 13898765432", new IllegalStateException("dup 13711112222"));
        String all = out.getAll();
        assertTrue(all.contains("mask-probe"), all);
        assertTrue(all.contains("LOGIN_FAILED"), all);
        for (String n : List.of("13912345678", "13898765432", "13711112222")) assertFalse(all.contains(n), n);
    }

    // R-06
    @Test
    void outOfRangeDatesReturn400() throws Exception {
        Who u = reg(), a = admin();
        assertEquals(400, call(HttpMethod.GET, "/checkin?month=+10000-01", u, null).status());
        assertEquals(400, call(HttpMethod.GET, "/checkin?month=1800-01", u, null).status());
        assertEquals(400, call(HttpMethod.GET, "/admin/feedback?from=+10000-01-01T00:00", a, null).status());
        assertEquals(400, call(HttpMethod.GET, "/admin/feedback?to=0001-01-01", a, null).status());
        ok(HttpMethod.GET, "/checkin?month=2026-12", u, null);
        ok(HttpMethod.GET, "/admin/feedback?from=2026-01-01", a, null);
    }

    // R-08
    @Test
    void concurrentFavoritesAreUnique() throws Exception {
        Who u = reg(), g = guest();
        var fav = Map.of("kind", "CLASSIC", "content", "道可道");
        ExecutorService ex = Executors.newFixedThreadPool(8);
        try {
            for (Who w : List.of(u, g)) {
                List<Future<Res>> fs = new ArrayList<>();
                for (int i = 0; i < 16; i++) fs.add(ex.submit(() -> call(HttpMethod.POST, "/favorites", w, fav)));
                Set<Long> ids = new HashSet<>();
                for (var f : fs) { Res r = f.get(); assertEquals(200, r.status(), r.body().toString()); ids.add(r.data().get("id").asLong()); }
                assertEquals(1, ids.size());
                assertEquals(1, get("/favorites", w).get("total").asInt());
            }
        } finally { ex.shutdown(); }
        String hash = db.queryForObject("select content_hash from user_favorites where user_id=?", String.class, u.id());
        assertThrows(org.springframework.dao.DuplicateKeyException.class, () -> db.update(
                "insert into user_favorites (user_id, kind, content, content_hash, created_at) values (?,?,?,?,now())", u.id(), "CLASSIC", "道可道", hash));
        ok(HttpMethod.POST, "/guest/claim", new Who(u.id(), u.jwt(), g.guest(), g.device(), g.ip()), null);
        assertEquals(1, get("/favorites", u).get("total").asInt());
    }

    // R-03
    @Test
    void inviteRewardsHaveLifetimeCap() throws Exception {
        Who a = admin(), inviter = reg();
        assertEquals(100, get("/admin/quota-config", a).get("inviteTotalCap").asInt());
        assertEquals(400, call(HttpMethod.PUT, "/admin/quota-config", a, Map.of("inviteTotalCap", -1)).status());
        ok(HttpMethod.PUT, "/admin/quota-config", a, Map.of("inviteTotalCap", 1));
        String code = get("/quota/invites", inviter).get("inviteCode").asText();
        Who i1 = invited(code), i2 = invited(code);
        ok(HttpMethod.POST, "/meihua/divine", i1, MH);
        ok(HttpMethod.POST, "/meihua/divine", i2, MH);
        Who i3 = invited(code);
        assertEquals(List.of("REWARDED", "TOTAL_LIMIT", "TOTAL_LIMIT"), List.of(i1, i2, i3).stream()
                .map(w -> db.queryForObject("select status from invitations where invitee_id=?", String.class, w.id())).toList());
    }
    Who invited(String code) throws Exception {
        Who g = new Who(0, null, null, "rd-" + UUID.randomUUID(), ip());
        JsonNode d = ok(HttpMethod.POST, "/auth/register", g, Map.of("username", "i" + UUID.randomUUID().toString().replace("-", "").substring(0, 12),
                "password", "secret123", "phone", "165" + String.format("%08d", SEQ.incrementAndGet()), "deviceId", g.device(), "inviteCode", code)).data();
        return new Who(d.at("/user/id").asLong(), d.get("accessToken").asText(), null, g.device(), g.ip());
    }
}

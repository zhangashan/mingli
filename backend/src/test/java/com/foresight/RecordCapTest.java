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
class RecordCapTest {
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

    static String ip() { int n = SEQ.incrementAndGet(); return "10.93." + (n / 250 % 250) + "." + (n % 250); }

    @Autowired com.foresight.quota.ReadingGate gate;
    @BeforeEach void setup() { limiter.resetAll(); gate.setEnabled(true); }
    @AfterEach void gateOff() { gate.setEnabled(false); }
    @AfterEach void reset() { limiter.resetAll(); caps.configure(null); }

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
        m.put("phone", "162" + String.format("%08d", SEQ.incrementAndGet()));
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

    @Autowired com.foresight.service.RecordQuota caps;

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

    void cap(int rows, long bytes) { caps.configure(new com.foresight.service.RecordQuota.Limits(rows, bytes, rows, bytes)); }
    String where(Who w) {
        return w.jwt() != null ? "user_id=" + w.id()
                : "guest_session_id=" + db.queryForObject("select id from guest_sessions where guest_token=?", Long.class, w.guest());
    }
    int recs(Who w) { return db.queryForObject("select count(*) from fortune_records where " + where(w), Integer.class); }
    long used(Who w) { return db.queryForObject("select coalesce(sum(stored_bytes),0) from fortune_records where " + where(w), Long.class); }
    static Map<String, Object> year(int y) { return Map.of("birth", SOLAR, "topic", "YEAR", "targetYear", y); }
    static Map<String, Object> place(boolean solar, String name, double lon) {
        return Map.of("trueSolarTime", solar, "birthplace", Map.of("name", name, "longitude", lon));
    }
    List<Res> parallel(int n, java.util.function.IntFunction<Callable<Res>> job) throws Exception {
        ExecutorService ex = Executors.newFixedThreadPool(n);
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<Res>> fs = new ArrayList<>();
            for (int i = 0; i < n; i++) { var j = job.apply(i); fs.add(ex.submit(() -> { go.await(); return j.call(); })); }
            go.countDown();
            List<Res> out = new ArrayList<>();
            for (var f : fs) { Res r = f.get(60, TimeUnit.SECONDS); assertEquals(200, r.status(), r.body().toString()); out.add(r); }
            return out;
        } finally { ex.shutdownNow(); }
    }

    @Test
    void varyingUnusedBirthplaceWritesNoExtraRows() throws Exception {
        Who g = guest();
        var base = new HashMap<String, Object>(Map.of("birth", SOLAR, "topics", ALL, "targetYear", 2027, "includeSanming", true));
        Res first = ok(HttpMethod.POST, "/readings/batch", g, base);
        int before = left(g);
        for (int i = 0; i < 20; i++) {
            var m = new HashMap<>(base);
            m.put("options", place(false, "n" + i, 100 + i));
            assertEquals(200, withPass("/readings/batch", g, first.pass(), m).status());
        }
        assertEquals(before, left(g));
        assertEquals(ALL.size(), recs(g));
        assertEquals(ALL.size(), get("/history", g).get("total").asInt());
    }

    @Test
    void twentyVariationsOfNewTopicWriteOneRow() throws Exception {
        Who g = guest();
        String pass = ok(HttpMethod.POST, "/readings", g, Map.of("birth", SOLAR, "topic", "OVERALL", "save", false)).pass();
        for (int i = 0; i < 20; i++)
            assertEquals(200, withPass("/readings", g, pass, Map.of("birth", SOLAR, "topic", "WEALTH", "options", place(false, "n" + i, 100))).status());
        assertEquals(1, recs(g));
        String stored = db.queryForObject("select input_json from fortune_records where " + where(g), String.class);
        assertFalse(stored.contains("\"n0\""), stored);
    }

    @Test
    void dedupeUsesFingerprintWhenSolarNameVaries() throws Exception {
        Who u = reg();
        Res first = ok(HttpMethod.POST, "/readings", u, Map.of("birth", SOLAR, "topic", "OVERALL", "options", place(true, "甲地", 110)));
        long id = first.data().get("recordId").asLong();
        for (int i = 0; i < 5; i++) {
            Res r = withPass("/readings", u, first.pass(), Map.of("birth", SOLAR, "topic", "OVERALL", "options", place(true, "乙地" + i, 110)));
            assertEquals(id, r.data().get("recordId").asLong());
            assertEquals("甲地", r.data().at("/chart/calendar/birthplace/name").asText());
        }
        db.update("update fortune_records set dedupe_key = null where id = ?", id);
        Res legacy = withPass("/readings", u, first.pass(), Map.of("birth", SOLAR, "topic", "OVERALL", "options", place(true, "丙地", 110)));
        assertEquals(id, legacy.data().get("recordId").asLong());
        assertEquals(1, recs(u));
        assertEquals(1, rows(u));
    }

    @Test
    void freeWritesStopAtRowCap() throws Exception {
        for (Who w : List.of(reg(), guest())) {
            cap(5, 10_000_000);
            String pass = ok(HttpMethod.POST, "/readings", w, year(2000)).pass();
            for (int i = 1; i < 8; i++) {
                Res r = withPass("/readings", w, pass, year(2000 + i));
                assertEquals(200, r.status());
                assertFalse(r.data().get("report").isNull());
                assertEquals(i < 5, r.data().get("saved").asBoolean());
                assertEquals(i >= 5, r.data().path("recordId").asLong(0) == 0);
            }
            assertTrue(withPass("/readings", w, pass, year(2000)).data().get("saved").asBoolean(), "existing rows stay reusable at the cap");
            assertEquals(5, recs(w));
        }
    }

    @Test
    void freeWritesStopAtByteCap() throws Exception {
        Who g = guest();
        String pass = ok(HttpMethod.POST, "/readings", g, year(2000)).pass();
        long limit = used(g) * 3 + 100;
        cap(1000, limit);
        for (int i = 1; i < 8; i++) withPass("/readings", g, pass, year(2000 + i));
        assertTrue(used(g) <= limit && recs(g) >= 2 && recs(g) <= 4, used(g) + "/" + recs(g));
    }

    @Test
    void paidWritesEvictOldestUnprotected() throws Exception {
        Who u = reg();
        cap(3, 10_000_000);
        long a = ok(HttpMethod.POST, "/readings", u, year(2000)).data().get("recordId").asLong();
        long b = ok(HttpMethod.POST, "/readings", u, year(2001)).data().get("recordId").asLong();
        long c = ok(HttpMethod.POST, "/readings", u, year(2002)).data().get("recordId").asLong();
        ok(HttpMethod.PUT, "/readings/" + a + "/favorite", u, Map.of("favorite", true));
        long d = ok(HttpMethod.POST, "/readings", u, year(2003)).data().get("recordId").asLong();
        assertEquals(List.of(a, c, d), db.queryForList("select id from fortune_records where " + where(u) + " order by id", Long.class));
        assertEquals(0, db.queryForObject("select count(*) from reading_history where record_id=?", Integer.class, b));
        ok(HttpMethod.PUT, "/readings/" + c + "/favorite", u, Map.of("favorite", true));
        ok(HttpMethod.POST, "/readings/" + d + "/share", u, Map.of());
        Res full = ok(HttpMethod.POST, "/readings", u, year(2004));
        assertFalse(full.data().get("saved").asBoolean());
        assertEquals(3, recs(u));
    }

    @Test
    void capsHoldUnderConcurrency() throws Exception {
        Who u = reg();
        String pass = ok(HttpMethod.POST, "/readings", u, year(2000)).pass();
        Set<Long> ids = new HashSet<>();
        for (Res r : parallel(8, i -> () -> withPass("/readings", u, pass, year(2001)))) ids.add(r.data().get("recordId").asLong());
        assertEquals(1, ids.size());
        cap(6, 10_000_000);
        parallel(12, i -> () -> withPass("/readings", u, pass, year(2010 + i)));
        assertEquals(6, recs(u));
        parallel(8, i -> () -> call(HttpMethod.POST, "/readings", u, year(2040 + i)));
        assertEquals(6, recs(u));
        long limit = used(u) + used(u) / 3;
        cap(1000, limit);
        parallel(12, i -> () -> withPass("/readings", u, pass, year(2060 + i)));
        assertTrue(used(u) <= limit);
        Who g = guest();
        cap(4, 10_000_000);
        String gp = ok(HttpMethod.POST, "/readings", g, year(2000)).pass();
        parallel(10, i -> () -> withPass("/readings", g, gp, year(2010 + i)));
        assertEquals(4, recs(g));
    }

    @Test
    void claimingGuestRecordsRespectsUserCap() throws Exception {
        Who u = reg(), g = guest();
        cap(3, 10_000_000);
        ok(HttpMethod.POST, "/readings", u, year(2000));
        ok(HttpMethod.POST, "/readings", u, year(2001));
        ok(HttpMethod.POST, "/readings", g, year(2002));
        long newest = ok(HttpMethod.POST, "/readings", g, year(2003)).data().get("recordId").asLong();
        ok(HttpMethod.POST, "/guest/claim", new Who(u.id(), u.jwt(), g.guest(), g.device(), g.ip()), null);
        assertEquals(3, recs(u));
        get("/readings/" + newest, u);
    }

    @Test
    void semicolonsInPathAreRejected() throws Exception {
        Who u = reg();
        for (String p : List.of("/api/v1;/admin/users", "/api/v1%3B/admin/users", "/api/v1%3b/admin/users", "/api/v1%253B/admin/users", "/api/v1/quota;x=1"))
            for (String m : List.of("GET", "POST"))
                assertEquals(400, mvc.perform(request(HttpMethod.valueOf(m), java.net.URI.create(p))).andReturn().getResponse().getStatus(), m + " " + p);
        assertEquals(200, mvc.perform(request(HttpMethod.GET, java.net.URI.create("/api/v1/quota?a=1;2")).header("Authorization", "Bearer " + u.jwt()))
                .andReturn().getResponse().getStatus());
    }
}

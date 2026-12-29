package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.config.PhoneMaskingConverter;
import com.foresight.domain.Times;
import com.foresight.quota.*;
import com.foresight.security.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.env.Environment;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** 安全复测 f33d717 各项修复的回归测试。 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class SecurityRetestFixesTest {
    @LocalServerPort int port;
    @Autowired ObjectMapper om;
    @Autowired JdbcTemplate db;
    @Autowired SecurityRateLimiter limiter;
    @Autowired InviteService invites;
    @Autowired QuotaConfigService config;
    @Autowired ReadingGate gate;
    @Autowired Environment env;

    static final AtomicInteger IP = new AtomicInteger(20);
    static final Map<String, Object> SOLAR = Map.of("calendarType", "SOLAR", "gender", "MALE", "solarDate", "1998-12-23", "birthTime", "20:30");
    static final Map<String, Object> XLR = Map.of("mode", "TIME", "topic", "WEALTH", "gender", "MALE",
            "moment", Map.of("calendarType", "SOLAR", "solarDate", "2010-07-20", "time", "20:00"));

    record Resp(int status, JsonNode body, Map<String, String> headers) {
        int code() { return body.path("code").asInt(); }
        JsonNode data() { return body.path("data"); }
    }
    record Who(long id, String jwt, String name) {}

    @BeforeEach @AfterEach
    void reset() {
        gate.setEnabled(true);
        limiter.setClock(Clock.system(Times.BEIJING));
        limiter.resetAll();
    }

    static String ip() { return "10.96." + (IP.incrementAndGet() / 250) + "." + (IP.incrementAndGet() % 250 + 1); }
    static String dev() { return "rtdev-" + UUID.randomUUID().toString().replace("-", ""); }
    static String uname() { return "rt_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10); }

    Resp raw(String method, String path, String bearer, String guest, String ip, Object body, Map<String, String> extra) throws Exception {
        byte[] payload = body == null ? new byte[0] : (body instanceof String s ? s.getBytes(StandardCharsets.UTF_8) : om.writeValueAsBytes(body));
        StringBuilder sb = new StringBuilder(method + " " + path + " HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\nContent-Type: application/json\r\n");
        if (bearer != null) sb.append("Authorization: Bearer ").append(bearer).append("\r\n");
        if (guest != null) sb.append("X-Guest-Token: ").append(guest).append("\r\n");
        if (ip != null) sb.append("X-Forwarded-For: ").append(ip).append("\r\n");
        if (extra != null) extra.forEach((k, v) -> sb.append(k).append(": ").append(v).append("\r\n"));
        sb.append("Content-Length: ").append(payload.length).append("\r\n\r\n");
        try (Socket s = new Socket("127.0.0.1", port)) {
            OutputStream out = s.getOutputStream();
            out.write(sb.toString().getBytes(StandardCharsets.US_ASCII));
            out.write(payload);
            out.flush();
            byte[] all = s.getInputStream().readAllBytes();
            String text = new String(all, StandardCharsets.UTF_8);
            int split = text.indexOf("\r\n\r\n");
            String head = text.substring(0, split);
            String rest = text.substring(split + 4);
            Map<String, String> hs = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
            String[] lines = head.split("\r\n");
            for (int i = 1; i < lines.length; i++) {
                int c = lines[i].indexOf(':');
                if (c > 0) hs.put(lines[i].substring(0, c).trim(), lines[i].substring(c + 1).trim());
            }
            if ("chunked".equalsIgnoreCase(hs.get("Transfer-Encoding"))) rest = dechunk(all, split + 4);
            int status = Integer.parseInt(lines[0].split(" ")[1]);
            JsonNode b;
            try { b = rest.isBlank() ? om.createObjectNode() : om.readTree(rest); } catch (Exception e) { b = om.createObjectNode(); }
            return new Resp(status, b, hs);
        }
    }

    static String dechunk(byte[] all, int start) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        int i = start;
        while (i < all.length) {
            int e = i;
            while (e + 1 < all.length && !(all[e] == '\r' && all[e + 1] == '\n')) e++;
            int len = Integer.parseInt(new String(all, i, e - i, StandardCharsets.US_ASCII).trim().split(";")[0], 16);
            if (len == 0) break;
            o.write(all, e + 2, len);
            i = e + 2 + len + 2;
        }
        return o.toString(StandardCharsets.UTF_8);
    }

    Resp req(String method, String path, String bearer, Object body) throws Exception {
        return raw(method, "/api/v1" + path, bearer, null, ip(), body, null);
    }

    String guest(String ip) throws Exception {
        Resp r = raw("POST", "/api/v1/guest/session", null, null, ip, null, null);
        assertEquals(200, r.status(), r.body().toString());
        return r.body().at("/data/guestToken").asText();
    }

    Who register(String name, String invite, String ip) throws Exception {
        String g = guest(ip);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("username", name); m.put("password", "ValidPass1"); m.put("phone", "165" + String.format("%08d", IP.incrementAndGet() + 2000));
        m.put("deviceId", dev());
        if (invite != null) m.put("inviteCode", invite);
        Resp r = raw("POST", "/api/v1/auth/register", null, g, ip, m, null);
        assertEquals(200, r.status(), r.body().toString());
        return new Who(r.body().at("/data/user/id").asLong(), r.body().at("/data/accessToken").asText(), name);
    }

    String adminToken() throws Exception {
        Resp a = req("POST", "/auth/login", null, Map.of("username", env.getProperty("app.admin.init-username", "admin"),
                "password", env.getProperty("app.admin.init-password")));
        assertEquals(200, a.status(), "admin login " + a.body());
        return a.body().at("/data/accessToken").asText();
    }

    int balance(Who w) throws Exception { return req("GET", "/quota", w.jwt(), null).data().path("remaining").asInt(); }
    String inviteCode(Who w) throws Exception { return req("GET", "/quota/invites", w.jwt(), null).data().path("inviteCode").asText(); }
    String inviteStatus(Who invitee) { return db.queryForObject("select status from invitations where invitee_id = ?", String.class, invitee.id()); }
    Resp read(Who w) throws Exception { return req("POST", "/readings", w.jwt(), Map.of("birth", SOLAR, "topic", "OVERALL")); }
    int records(Who w) { return db.queryForObject("select count(*) from fortune_records where user_id = ?", Integer.class, w.id()); }

    // ---------------- N-01 ----------------
    @Test
    void n01_concurrentSettlementRespectsDailyCap() throws Exception {
        for (int round = 0; round < 2; round++) {
            Who inviter = register(uname(), null, ip());
            String code = inviteCode(inviter);
            List<Who> invitees = new ArrayList<>();
            for (int i = 0; i < 12; i++) invitees.add(register(uname(), code, ip()));
            ExecutorService pool = Executors.newFixedThreadPool(12);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<?>> fs = new ArrayList<>();
            for (Who e : invitees) fs.add(pool.submit(() -> {
                start.await();
                req("POST", "/xiaoliuren/divine", e.jwt(), XLR);
                return null;
            }));
            start.countDown();
            for (Future<?> f : fs) f.get(60, TimeUnit.SECONDS);
            pool.shutdown();
            int rewarded = db.queryForObject("select count(*) from invitations where inviter_id = ? and status = 'REWARDED'", Integer.class, inviter.id());
            assertTrue(rewarded <= 5, "round " + round + " rewarded=" + rewarded);
            assertEquals(99 + 10 * rewarded, balance(inviter));
        }
    }

    // ---------------- M-01 累计待发上限 ----------------
    @Test
    void m01_pendingRewardsHaveCumulativeCap() throws Exception {
        String admin = adminToken();
        assertEquals(30, config.invitePendingCap());
        assertEquals(200, req("PUT", "/admin/quota-config", admin, Map.of("invitePendingCap", 2)).status());
        try {
            assertEquals(2, req("GET", "/admin/quota-config", admin, null).data().path("invitePendingCap").asInt());
            assertEquals(400, req("PUT", "/admin/quota-config", admin, Map.of("invitePendingCap", -1)).status());
            Who inviter = register(uname(), null, ip());
            String code = inviteCode(inviter);
            List<String> st = new ArrayList<>();
            for (int i = 0; i < 3; i++) st.add(inviteStatus(register(uname(), code, ip())));
            assertEquals(List.of("PENDING", "PENDING", "PENDING_LIMIT"), st);
        } finally {
            req("PUT", "/admin/quota-config", admin, Map.of("invitePendingCap", 30));
        }
    }

    // ---------------- M-03 续看去重 ----------------
    @Test
    void m03_freePassReviewDoesNotDuplicateRecords() throws Exception {
        Who u = register(uname(), null, ip());
        Resp first = read(u);
        assertEquals(200, first.status(), first.body().toString());
        String pass = first.headers().get("X-Reading-Pass");
        assertNotNull(pass);
        int before = records(u);
        assertEquals(1, before);
        for (int i = 0; i < 5; i++) {
            Resp r = raw("POST", "/api/v1/readings", u.jwt(), null, ip(), Map.of("birth", SOLAR, "topic", "OVERALL"), Map.of("X-Reading-Pass", pass));
            assertEquals(200, r.status(), r.body().toString());
            assertEquals(first.data().path("recordId").asLong(), r.data().path("recordId").asLong());
        }
        assertEquals(before, records(u), "带有效续看凭证重复查看同一命盘不应新增记录");
        // 不同专题仍正常保存
        Resp other = raw("POST", "/api/v1/readings", u.jwt(), null, ip(), Map.of("birth", SOLAR, "topic", "CAREER"), Map.of("X-Reading-Pass", pass));
        assertEquals(200, other.status(), other.body().toString());
        assertEquals(before + 1, records(u));
    }

    // ---------------- L-06 ----------------
    @Test
    void l06_logsMaskPhoneNumbers() throws Exception {
        assertEquals("phone 165****1234 end", PhoneMaskingConverter.mask("phone 16512341234 end"));
        assertEquals("Duplicate entry '165****1234' for key 'uk_users_phone'",
                PhoneMaskingConverter.mask("Duplicate entry '16512341234' for key 'uk_users_phone'"));
        assertEquals("123456789012345", PhoneMaskingConverter.mask("123456789012345"));
        String xml = new String(new ClassPathResource("logback-spring.xml").getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(xml.contains("%maskPhone") && xml.contains("%maskEx"));
        assertEquals("off", env.getProperty("logging.level.org.hibernate.engine.jdbc.spi.SqlExceptionHelper"));
    }

    // ---------------- L-07 / N-08 ----------------
    @Test
    void l07_n08_outOfRangeDatesReturn400Everywhere() throws Exception {
        Who u = register(uname(), null, ip());
        String admin = adminToken();
        for (String q : List.of("from=%2B999999999-01-01T00:00", "from=%2B10000-01-01T00:00", "to=-999999999-01-01", "from=2200-01-01", "to=1800-01-01")) {
            Resp r = raw("GET", "/api/v1/readings?" + q, u.jwt(), null, ip(), null, null);
            assertEquals(400, r.status(), q + " -> " + r.body());
        }
        for (String q : List.of("from=%2B10000-01-01&to=%2B10000-01-02", "from=-999999999-01-01", "to=2300-12-31")) {
            Resp r = raw("GET", "/api/v1/admin/reports/overview?" + q, admin, null, ip(), null, null);
            assertEquals(400, r.status(), q + " -> " + r.body());
        }
        for (String v : List.of("+999999999-01-01T00:00", "+10000-01-01T00:00", "2300-01-01")) {
            Resp r = req("POST", "/admin/gift-codes", admin, Map.of("grantQuota", 5, "validTo", v));
            assertEquals(400, r.status(), v + " -> " + r.body());
        }
        Resp a = req("POST", "/admin/announcements", admin, Map.of("title", "t", "content", "c", "endAt", "+999999999-01-01T00:00"));
        assertEquals(400, a.status(), a.body().toString());
    }

    // ---------------- N-02 ----------------
    @Test
    void n02_cancelSharesPasswordChangeLockout() throws Exception {
        Who u = register(uname(), null, ip());
        for (int i = 0; i < 5; i++) {
            Resp r = req("POST", "/users/me/cancel", u.jwt(), Map.of("password", "WrongPass" + i));
            assertEquals(401, r.status(), r.body().toString());
        }
        Resp locked = req("POST", "/users/me/cancel", u.jwt(), Map.of("password", "ValidPass1"));
        assertEquals(429, locked.status(), locked.body().toString());
        Resp change = req("PUT", "/users/me/password", u.jwt(), Map.of("oldPassword", "ValidPass1", "newPassword", "OtherPass2"));
        assertEquals(429, change.status(), "改密锁定应与注销共用");

        Who v = register(uname(), null, ip());
        for (int i = 0; i < 5; i++) req("PUT", "/users/me/password", v.jwt(), Map.of("oldPassword", "WrongPass" + i, "newPassword", "OtherPass2"));
        assertEquals(429, req("POST", "/users/me/cancel", v.jwt(), Map.of("password", "ValidPass1")).status());

        String admin = adminToken();
        Resp ar = req("POST", "/users/me/cancel", admin, Map.of("password", "wrong"));
        assertEquals(400, ar.status(), "管理员应在校验密码前被拒绝: " + ar.body());
    }

    // ---------------- N-03 ----------------
    @Test
    void n03_cancelledUserShareAndInviteCodeInvalid() throws Exception {
        Who u = register(uname(), null, ip());
        String code = inviteCode(u);
        Resp rd = read(u);
        long rid = rd.data().path("recordId").asLong();
        Resp sh = req("POST", "/readings/" + rid + "/share", u.jwt(), Map.of());
        assertEquals(200, sh.status(), sh.body().toString());
        String token = sh.data().path("shareToken").asText();
        assertEquals(200, req("GET", "/share/" + token, null, null).status());
        assertTrue(req("GET", "/invites/check?code=" + code, null, null).data().path("valid").asBoolean());
        Who pending = register(uname(), code, ip());

        assertEquals(200, req("POST", "/users/me/cancel", u.jwt(), Map.of("password", "ValidPass1")).status());
        assertEquals(404, req("GET", "/share/" + token, null, null).status());
        assertFalse(req("GET", "/invites/check?code=" + code, null, null).data().path("valid").asBoolean());
        assertEquals(200, read(pending).status());
        assertNotEquals("REWARDED", inviteStatus(pending));
    }

    // ---------------- N-05 / N-06 ----------------
    @Test
    void n05_n06_giftCodeHardening() throws Exception {
        String admin = adminToken();
        String code = "OWN" + UUID.randomUUID().toString().replace("-", "").substring(0, 9).toUpperCase(Locale.ROOT);
        Resp c = req("POST", "/admin/gift-codes", admin, Map.of("code", code, "grantQuota", 7, "type", "UNIVERSAL"));
        assertEquals(200, c.status(), c.body().toString());
        Resp self = req("POST", "/gift-codes/redeem", admin, Map.of("code", code));
        assertNotEquals(200, self.status(), "管理员不能兑换自己创建的礼品码");
        Who u = register(uname(), null, ip());
        assertEquals(200, req("POST", "/gift-codes/redeem", u.jwt(), Map.of("code", code)).status());

        assertEquals(400, raw("POST", "/api/v1/admin/gift-codes", admin, null, ip(), "{\"grantQuota\":1.9}", null).status());
        assertEquals(400, raw("POST", "/api/v1/admin/gift-codes", admin, null, ip(), "{\"grantQuota\":\"7\"}", null).status());
        assertEquals(400, raw("POST", "/api/v1/admin/gift-codes", admin, null, ip(), "{\"grantQuota\":5,\"maxRedemptions\":2.5}", null).status());
        assertEquals(400, req("POST", "/admin/gift-codes", admin, Map.of("code", "AB12", "grantQuota", 5, "type", "UNIVERSAL")).status());
        assertEquals(400, req("POST", "/admin/gift-codes", admin, Map.of("code", "ABC1234", "grantQuota", 5, "type", "UNIVERSAL")).status());
        assertEquals(200, req("POST", "/admin/gift-codes", admin, Map.of("code", "ABCD1234", "grantQuota", 5, "type", "UNIVERSAL")).status());
    }

    // ---------------- N-07 ----------------
    @Test
    void n07_uploadDirBoundUnderApp() throws Exception {
        StandardEnvironment e = new StandardEnvironment();
        new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yml")).forEach(p -> e.getPropertySources().addLast(p));
        assertNotNull(e.getProperty("app.upload.dir"));
        assertNull(e.getProperty("bazi.upload.dir"));
        assertEquals("./uploads", e.getProperty("app.upload.dir"));
    }

    // ---------------- ask-yjm5mk 3: 邀请列表 ----------------
    @Test
    void invitesListIncludesPendingAndDailyCapWithStatus() throws Exception {
        String admin = adminToken();
        req("PUT", "/admin/quota-config", admin, Map.of("inviteDailyCap", 1));
        try {
            Who inviter = register(uname(), null, ip());
            String code = inviteCode(inviter);
            Who a = register(uname(), code, ip());
            Who b = register(uname(), code, ip());
            Who c = register(uname(), code, ip());
            read(a);
            read(b);
            assertEquals("REWARDED", inviteStatus(a));
            assertEquals("DAILY_CAP", inviteStatus(b));
            assertEquals("PENDING", inviteStatus(c));
            JsonNode d = req("GET", "/quota/invites", inviter.jwt(), null).data();
            Map<String, String> byStatus = new HashMap<>();
            for (JsonNode n : d.path("invitees")) {
                assertFalse(n.has("inviteeId") || n.has("userId") || n.has("id"), n.toString());
                assertTrue(n.path("name").asText().contains("*"), n.toString());
                byStatus.put(n.path("status").asText(), n.path("name").asText());
            }
            assertEquals(Set.of("REWARDED", "DAILY_CAP", "PENDING"), byStatus.keySet(), d.toString());
            assertEquals(1, d.path("invitedCount").asInt());
        } finally {
            req("PUT", "/admin/quota-config", admin, Map.of("inviteDailyCap", 5));
        }
    }

    // ---------------- ask-g6ofh7 ----------------
    @Test
    void selfAdjustReturnsDedicatedCodeAndRequestIdBoundaries() throws Exception {
        String admin = adminToken();
        long adminId = db.queryForObject("select id from users where username='admin'", Long.class);
        Resp self = req("POST", "/admin/users/" + adminId + "/quota/adjust", admin, Map.of("delta", 5, "reason", "self"));
        assertEquals(403, self.status(), self.body().toString());
        assertEquals(40309, self.code());

        Who u = register(uname(), null, ip());
        String path = "/admin/users/" + u.id() + "/quota/adjust";
        for (String bad : List.of("a".repeat(7), "a".repeat(65), "abcd.1234", "abcd 1234", "abcd/1234", "请求编号12345678", "")) {
            Resp r = req("POST", path, admin, Map.of("delta", 1, "reason", "rid", "requestId", bad));
            assertEquals(400, r.status(), "requestId=[" + bad + "] " + r.body());
            assertEquals(40001, r.code());
        }
        int before = balance(u);
        for (String good : List.of("a".repeat(8), "b".repeat(64), "req_0001", "req-0002", "  trim_001  ", "AZaz09_-")) {
            Resp r = req("POST", path, admin, Map.of("delta", 1, "reason", "rid", "requestId", good));
            assertEquals(200, r.status(), "requestId=[" + good + "] " + r.body());
        }
        assertEquals(before + 6, balance(u));
        assertEquals(200, req("POST", path, admin, Map.of("delta", 1, "reason", "rid", "requestId", "trim_001")).status());
        assertEquals(before + 6, balance(u), "去掉首尾空白后相同的 requestId 视为重复提交");
    }
}

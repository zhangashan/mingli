package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.domain.Times;
import com.foresight.quota.*;
import com.foresight.security.*;
import com.foresight.service.AuthService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** 安全测试 ea90d2c 各项修复的回归测试。请求通过原始 Socket 发送，保证百分号编码、双斜杠等路径原样到达服务端。 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "app.security.rate-limit.auth-per-minute=15",
        "app.security.rate-limit.guest-per-minute=15",
        "app.security.rate-limit.api-per-minute=10",
        "app.security.rate-limit.login-max-failures=5",
        "app.security.rate-limit.login-lockout-minutes=15",
        "app.profiles.max-per-owner=3"
})
class SecurityFixesTest {
    @LocalServerPort int port;
    @Autowired ObjectMapper om;
    @Autowired JdbcTemplate db;
    @Autowired SecurityRateLimiter limiter;
    @Autowired InviteService invites;
    @Autowired QuotaConfigService config;
    @Autowired ReadingGate gate;

    static final AtomicInteger IP = new AtomicInteger(20);
    static final Map<String, Object> SOLAR = Map.of("calendarType", "SOLAR", "gender", "MALE", "solarDate", "1998-12-23", "birthTime", "20:30");

    record Resp(int status, JsonNode body, Map<String, String> headers) {
        int code() { return body.path("code").asInt(); }
    }
    record Who(long id, String jwt, String name) {}

    @BeforeEach @AfterEach
    void reset() {
        gate.setEnabled(true);
        limiter.setClock(Clock.system(Times.BEIJING));
        limiter.resetAll();
    }

    static String ip() { return "10.98.7." + IP.incrementAndGet(); }
    static String dev() { return "fixdev-" + UUID.randomUUID().toString().replace("-", ""); }
    static String uname() { return "fx_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10); }

    Resp raw(String method, String path, String bearer, String guest, String ip, Object body, Map<String, String> extra) throws Exception {
        byte[] payload = body == null ? new byte[0] : om.writeValueAsBytes(body);
        StringBuilder sb = new StringBuilder(method + " " + path + " HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\nContent-Type: application/json\r\n");
        if (bearer != null) sb.append("Authorization: Bearer ").append(bearer).append("\r\n");
        if (guest != null) sb.append("X-Guest-Token: ") .append(guest).append("\r\n");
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
            JsonNode b = rest.isBlank() ? om.createObjectNode() : om.readTree(rest);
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

    Resp req(String method, String path, String bearer, String ip, Object body) throws Exception {
        return raw(method, "/api/v1" + path, bearer, null, ip, body, null);
    }

    String guest(String ip) throws Exception {
        Resp r = raw("POST", "/api/v1/guest/session", null, null, ip, null, null);
        assertEquals(200, r.status(), r.body().toString());
        return r.body().at("/data/guestToken").asText();
    }

    Who register(String name, String invite, String ip) throws Exception {
        String g = guest(ip);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("username", name); m.put("password", "ValidPass1"); m.put("phone", "167" + String.format("%08d", IP.incrementAndGet() + 1000));
        m.put("deviceId", dev());
        if (invite != null) m.put("inviteCode", invite);
        Resp r = raw("POST", "/api/v1/auth/register", null, g, ip, m, null);
        assertEquals(200, r.status(), r.body().toString());
        return new Who(r.body().at("/data/user/id").asLong(), r.body().at("/data/accessToken").asText(), name);
    }

    Resp login(String name, String pw, String ip) throws Exception {
        return req("POST", "/auth/login", null, ip, Map.of("username", name, "password", pw));
    }

    int balance(Who w) throws Exception { return req("GET", "/quota", w.jwt(), ip(), null).body().at("/data/remaining").asInt(); }

    String inviteCode(Who w) throws Exception { return req("GET", "/quota/invites", w.jwt(), ip(), null).body().at("/data/inviteCode").asText(); }

    String inviteStatus(Who invitee) {
        return db.queryForObject("select status from invitations where invitee_id = ?", String.class, invitee.id());
    }

    // ---------------- H-01 ----------------
    @Test
    void h01_equivalentUsernamesShareLockoutAndUserIdCounter() throws Exception {
        String name = uname();
        register(name, null, ip());
        String attack = ip();
        for (int i = 0; i < 5; i++) assertEquals(401, login(name, "WrongPass9", attack).status());
        assertEquals(429, login(name, "ValidPass1", attack).status());
        // 大小写、全角、零宽字符、前后空白等写法都落到同一锁定键
        String upper = name.toUpperCase(Locale.ROOT);
        StringBuilder full = new StringBuilder();
        name.chars().forEach(c -> full.append((char) (c + 0xFEE0)));
        for (String variant : List.of(upper, full.toString(), name.substring(0, 2) + "\u200B" + name.substring(2),
                name.substring(0, 3) + "\u200D" + name.substring(3), " " + name + " ")) {
            Resp r = login(variant, "ValidPass1", attack);
            assertEquals(429, r.status(), "variant should be locked: " + r.body());
        }
        assertEquals("abc_1", SecurityRateLimiter.normalizeUsername(" ＡＢＣ\u200B_1 "));
    }

    // ---------------- H-02 ----------------
    @Test
    void h02_encodedAndVariantPathsAreStillRateLimited() throws Exception {
        for (String p : List.of("/api/v1/%71uota", "/api/v1//quota", "/api/v1/Quota", "/api/v1/quota/", 
                "/api/v1/%2571uota", "/api/v1/profiles", "/api/v1/%70rofiles/", "/api/v1/PROFILES")) {
            limiter.resetAll();
            String ip = ip();
            int limited = 0;
            for (int i = 0; i < 12; i++) if (raw("GET", p, null, null, ip, null, null).status() == 429) limited++;
            assertTrue(limited >= 2, p + " should be rate limited, got " + limited);
        }
        assertEquals(400, raw("GET", "/api/v1/quota;x=1", null, null, ip(), null, null).status());
        for (String p : List.of("/api/v1/%61uth/login", "/api/v1/auth//login", "/api/v1/AUTH/login/")) {
            limiter.resetAll();
            String ip = ip();
            int limited = 0;
            for (int i = 0; i < 17; i++) if (raw("POST", p, null, null, ip, Map.of("username", "nobody_x", "password", "x"), null).status() == 429) limited++;
            assertTrue(limited >= 1, p + " should hit AUTH limit");
        }
    }

    @Test
    void h02_pathNormalization() {
        assertEquals("/api/v1/quota", RequestPaths.normalize("/api/v1/%71uota"));
        assertEquals("/api/v1/quota", RequestPaths.normalize("/api/v1//quota/"));
        assertEquals("/api/v1/auth/login", RequestPaths.normalize("/api/v1/AUTH/login;a=b"));
        assertEquals(SecurityRateLimiter.Group.API, RateLimitInterceptor.resolveGroup("/api/v1/%70rofiles"));
    }

    @Test
    void h02_maintenanceModeNotBypassedByPathVariants() throws Exception {
        Who u = register(uname(), null, ip());
        db.update("update site_configs set config_value='true' where config_key='maintenance_mode'");
        try {
            for (String p : List.of("/api/v1/quota", "/api/v1/%71uota", "/api/v1//quota", "/api/v1/Quota", "/api/v1/quota/", "/api/v1/profiles")) {
                Resp r = raw("GET", p, u.jwt(), null, ip(), null, null);
                assertEquals(503, r.status(), p + " -> " + r.body());
            }
            assertEquals(200, raw("GET", "/api/v1/site/public-config", null, null, ip(), null, null).status());
        } finally {
            db.update("update site_configs set config_value='false' where config_key='maintenance_mode'");
        }
    }

    @Test
    void h02_adminAuthNotBypassedByPathVariants() throws Exception {
        Who u = register(uname(), null, ip());
        for (String p : List.of("/api/v1/admin/users", "/api/v1/%61dmin/users", "/api/v1//admin/users", "/api/v1/ADMIN/users",
                "/api/v1/admin/quotas", "/api/v1/%61dmin/quotas", "/api/v1/admin/gift-codes")) {
            Resp r = raw("GET", p, u.jwt(), null, ip(), null, null);
            assertTrue(r.status() == 403 || r.status() == 404 || r.status() == 400, p + " -> " + r.status() + " " + r.body());
            assertFalse(r.body().path("data").has("items"), p + " leaked admin data");
        }
    }

    // ---------------- M-01 ----------------
    @Test
    void m01_rewardPendingUntilFirstReadingAndIdempotentUnderConcurrency() throws Exception {
        Who inviter = register(uname(), null, ip());
        String code = inviteCode(inviter);
        Who invitee = register(uname(), code, ip());
        assertEquals("PENDING", inviteStatus(invitee));
        assertEquals(99, balance(inviter));
        JsonNode admin = adminInvites(inviter);
        assertTrue(admin.toString().contains("待发放"), admin.toString());

        ExecutorService pool = Executors.newFixedThreadPool(6);
        List<Future<Resp>> fs = new ArrayList<>();
        for (int i = 0; i < 6; i++) fs.add(pool.submit(() -> req("POST", "/readings", invitee.jwt(), ip(), Map.of("birth", SOLAR, "topic", "OVERALL", "save", false))));
        for (Future<Resp> f : fs) f.get(30, TimeUnit.SECONDS);
        pool.shutdown();
        assertEquals("REWARDED", inviteStatus(invitee));
        assertEquals(109, balance(inviter), "并发测算只能发放一次");
        req("POST", "/xiaoliuren/divine", invitee.jwt(), ip(), Map.of("mode", "TIME", "topic", "WEALTH", "gender", "MALE",
                "moment", Map.of("calendarType", "SOLAR", "solarDate", "2010-07-20", "time", "20:00")));
        invites.settleForInvitee(invitee.id());
        assertEquals(109, balance(inviter));
        assertEquals(1, db.queryForObject("select count(*) from quota_ledger where user_id=? and reason='INVITE_REWARD'", Integer.class, inviter.id()));
        assertTrue(adminInvites(inviter).toString().contains("已发放"));
    }

    @Autowired org.springframework.core.env.Environment env;

    String adminToken() throws Exception {
        String g = guest(ip());
        Resp a = raw("POST", "/api/v1/auth/login", null, g, ip(), Map.of("username", env.getProperty("app.admin.init-username", "admin"),
                "password", env.getProperty("app.admin.init-password")), null);
        assertEquals(200, a.status(), "admin login");
        return a.body().at("/data/accessToken").asText();
    }

    JsonNode adminInvites(Who inviter) throws Exception {
        return req("GET", "/admin/users/" + inviter.id() + "/invites", adminToken(), ip(), null).body();
    }

    @Test
    void m01_dailyCapDefersRewardToNextDay() throws Exception {
        String admin = adminToken();
        req("PUT", "/admin/quota-config", admin, ip(), Map.of("inviteDailyCap", 1));
        try {
            assertEquals(1, config.inviteDailyCap());
            Who inviter = register(uname(), null, ip());
            String code = inviteCode(inviter);
            Who a = register(uname(), code, ip());
            Who b = register(uname(), code, ip());
            req("POST", "/readings", a.jwt(), ip(), Map.of("birth", SOLAR, "topic", "OVERALL", "save", false));
            assertEquals("REWARDED", inviteStatus(a));
            req("POST", "/readings", b.jwt(), ip(), Map.of("birth", SOLAR, "topic", "OVERALL", "save", false));
            assertEquals("DAILY_CAP", inviteStatus(b));
            assertEquals(109, balance(inviter));
            assertTrue(adminInvites(inviter).toString().contains("当日奖励次数已达上限"));
            db.update("update invitations set settled_at = ? where invitee_id = ?", Times.now().minusDays(1), a.id());
            invites.settleForInvitee(b.id());
            assertEquals("REWARDED", inviteStatus(b));
            assertEquals(119, balance(inviter));
        } finally {
            req("PUT", "/admin/quota-config", admin, ip(), Map.of("inviteDailyCap", 5));
        }
        assertEquals(5, config.inviteDailyCap());
    }

    @Test
    void m01_sameIpSameCodeMoreThanThreeRegistrationsGetNoReward() throws Exception {
        Who inviter = register(uname(), null, ip());
        String code = inviteCode(inviter);
        String shared = ip();
        List<Who> list = new ArrayList<>();
        for (int i = 0; i < 4; i++) list.add(register(uname(), code, i % 2 == 0 ? shared : "::ffff:" + shared));
        for (Who w : list) req("POST", "/readings", w.jwt(), ip(), Map.of("birth", SOLAR, "topic", "OVERALL", "save", false));
        for (int i = 0; i < 3; i++) assertEquals("REWARDED", inviteStatus(list.get(i)));
        assertEquals("IP_LIMIT", inviteStatus(list.get(3)));
        assertEquals(129, balance(inviter));
        assertTrue(adminInvites(inviter).toString().contains("同一网络当天"));

        // IPv6 同一 /64 网段视为同一网络
        Who inv2 = register(uname(), null, ip());
        String code2 = inviteCode(inv2);
        List<Who> v6 = new ArrayList<>();
        for (int i = 1; i <= 4; i++) v6.add(register(uname(), code2, "2001:db8:77:1::" + i));
        for (Who w : v6) req("POST", "/readings", w.jwt(), ip(), Map.of("birth", SOLAR, "topic", "OVERALL", "save", false));
        assertEquals("IP_LIMIT", inviteStatus(v6.get(3)));
        assertEquals(129, balance(inv2));
    }

    // ---------------- M-02 ----------------
    @Test
    void m02_templatePlaceholderJwtSecretRejected() throws Exception {
        String placeholder;
        try (BufferedReader br = new BufferedReader(new FileReader("../backend/.env.prod.example"))) { placeholder = null; }
        catch (IOException e) { placeholder = null; }
        java.nio.file.Path f = java.nio.file.Files.exists(java.nio.file.Path.of(".env.prod.example"))
                ? java.nio.file.Path.of(".env.prod.example") : java.nio.file.Path.of("backend/.env.prod.example");
        String value = null;
        for (String l : java.nio.file.Files.readAllLines(f)) if (l.startsWith("JWT_SECRET=")) value = l.substring("JWT_SECRET=".length()).trim();
        assertNotNull(value);
        final String v = value;
        assertTrue(v.getBytes(StandardCharsets.UTF_8).length >= 32);
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> JwtService.validateSecret(v));
        assertFalse(ex.getMessage().contains(v), "错误信息不应包含密钥内容");
        assertThrows(IllegalStateException.class, () -> JwtService.validateSecret("<another placeholder value longer than 32 bytes>"));
        assertDoesNotThrow(() -> JwtService.validateSecret("Zx9#kL2mQ8vR4tY7uI1oP3aS6dF0gH5jK8lN2bV4cX6z"));
    }

    // ---------------- M-03 ----------------
    @Test
    void m03_profilesCappedPerUserAndRateLimited() throws Exception {
        Who u = register(uname(), null, ip());
        Map<String, Object> p = Map.of("name", "档案", "relation", "SELF", "birth", SOLAR);
        for (int i = 0; i < 3; i++) assertEquals(200, req("POST", "/profiles", u.jwt(), ip(), p).status());
        Resp r = req("POST", "/profiles", u.jwt(), ip(), p);
        assertEquals(409, r.status(), r.body().toString());
        assertEquals(40904, r.code());
        limiter.resetAll();
        String ip = ip();
        int limited = 0;
        for (int i = 0; i < 12; i++) if (req("GET", "/profiles", u.jwt(), ip, null).status() == 429) limited++;
        assertTrue(limited >= 2);
    }

    @Test
    void m03_passCarryingRecordWritesAreRateLimited() throws Exception {
        Who u = register(uname(), null, ip());
        Resp first = req("POST", "/readings", u.jwt(), ip(), Map.of("birth", SOLAR, "topic", "OVERALL"));
        assertEquals(200, first.status(), first.body().toString());
        String pass = first.headers().get("X-Reading-Pass");
        assertNotNull(pass);
        limiter.resetAll();
        String ip = ip();
        int ok = 0, limited = 0;
        for (int i = 0; i < 14; i++) {
            Resp r = raw("POST", "/api/v1/readings", u.jwt(), null, ip, Map.of("birth", SOLAR, "topic", "CAREER"), Map.of("X-Reading-Pass", pass, "Origin", "http://localhost"));
            if (r.status() == 429) limited++; else if (r.status() == 200) ok++;
        }
        assertTrue(limited >= 3, "limited=" + limited + " ok=" + ok);
    }

    // ---------------- L-04 ----------------
    @Test
    void l04_passwordChangeFailuresAreLimited() throws Exception {
        Who u = register(uname(), null, ip());
        for (int i = 0; i < 5; i++) assertEquals(400, req("PUT", "/users/me/password", u.jwt(), ip(), Map.of("oldPassword", "WrongPass9", "newPassword", "NewPass123")).status());
        Resp r = req("PUT", "/users/me/password", u.jwt(), ip(), Map.of("oldPassword", "ValidPass1", "newPassword", "NewPass123"));
        assertEquals(429, r.status(), r.body().toString());
    }

    // ---------------- L-06 ----------------
    @Test
    void l06_duplicateKeyMappedByIndexNameAndAuditFieldsQuoted() {
        String insert = "could not execute statement [Duplicate entry 'x' for key 'users.%s'] [insert into users (username,phone,register_device_id) values (?,?,?)]; constraint [users.%s]";
        assertEquals(40902, AuthService.duplicateOf(new DataIntegrityViolationException(String.format(insert, "uk_users_phone", "uk_users_phone"))).error().code);
        assertEquals(40903, AuthService.duplicateOf(new DataIntegrityViolationException(String.format(insert, "uk_users_register_device_id", "uk_users_register_device_id"))).error().code);
        assertEquals(40901, AuthService.duplicateOf(new DataIntegrityViolationException(String.format(insert, "uk_users_username", "uk_users_username"))).error().code);
        String q = SecurityAuditLogger.safe("x action=OK userId=1");
        assertEquals((char)34, q.charAt(0));
        assertEquals((char)34, q.charAt(q.length() - 1));

    // ---------------- L-07 ----------------
    }
    @Test
    void l07_outOfRangePageAndTimeReturn400() throws Exception {
        Who u = register(uname(), null, ip());
        assertEquals(400, req("GET", "/readings?page=2147483647&size=100", u.jwt(), ip(), null).status());
        assertEquals(400, req("GET", "/profiles?page=2147483647", u.jwt(), ip(), null).status());
        Resp r = raw("GET", "/api/v1/readings?from=%2B999999999-12-31T23:59:59-18:00", u.jwt(), null, ip(), null, null);
        assertEquals(400, r.status(), r.body().toString());
        assertNotEquals(500, raw("GET", "/api/v1/readings?from=%2B999999999-01-01T00:00", u.jwt(), null, ip(), null, null).status());
        String admin = adminToken();
        assertEquals(400, req("GET", "/admin/users?page=2147483647", admin, ip(), null).status());
    }

    // ---------------- L-08 ----------------
    @Test
    void l08_adminAdjustRejectsSelfFractionAndDuplicates() throws Exception {
        String admin = adminToken();
        long adminId = db.queryForObject("select id from users where username='admin'", Long.class);
        Who u = register(uname(), null, ip());
        Resp selfAdj = req("POST", "/admin/users/" + adminId + "/quota/adjust", admin, ip(), Map.of("delta", 5, "reason", "self"));
        assertEquals(403, selfAdj.status());
        assertEquals(40309, selfAdj.code());
        Resp frac = raw("POST", "/api/v1/admin/users/" + u.id() + "/quota/adjust", admin, null, ip(), null, null);
        assertNotEquals(200, frac.status());
        byte[] body = "{\"delta\":1.9,\"reason\":\"frac\"}".getBytes(StandardCharsets.UTF_8);
        Resp f = rawBytes("POST", "/api/v1/admin/users/" + u.id() + "/quota/adjust", admin, body);
        assertEquals(400, f.status(), f.body().toString());
        int before = balance(u);
        assertEquals(200, req("POST", "/admin/users/" + u.id() + "/quota/adjust", admin, ip(), Map.of("delta", 3, "reason", "dup", "requestId", "req-00000001")).status());
        assertEquals(200, req("POST", "/admin/users/" + u.id() + "/quota/adjust", admin, ip(), Map.of("delta", 3, "reason", "dup", "requestId", "req-00000001")).status());
        assertEquals(before + 3, balance(u));
        Who v = register(uname(), null, ip());
        int b2 = balance(v);
        req("POST", "/admin/users/" + v.id() + "/quota/adjust", admin, ip(), Map.of("delta", 4, "reason", "dbl"));
        req("POST", "/admin/users/" + v.id() + "/quota/adjust", admin, ip(), Map.of("delta", 4, "reason", "dbl"));
        assertEquals(b2 + 4, balance(v));
    }

    Resp rawBytes(String method, String path, String bearer, byte[] payload) throws Exception {
        String sb = method + " " + path + " HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\nContent-Type: application/json\r\nAuthorization: Bearer " + bearer
                + "\r\nX-Forwarded-For: " + ip() + "\r\nContent-Length: " + payload.length + "\r\n\r\n";
        try (Socket s = new Socket("127.0.0.1", port)) {
            s.getOutputStream().write(sb.getBytes(StandardCharsets.US_ASCII));
            s.getOutputStream().write(payload);
            s.getOutputStream().flush();
            String text = new String(s.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            int split = text.indexOf("\r\n\r\n");
            int status = Integer.parseInt(text.substring(0, split).split("\r\n")[0].split(" ")[1]);
            String rest = text.substring(split + 4);
            int j = rest.indexOf('{');
            return new Resp(status, j < 0 ? om.createObjectNode() : om.readTree(rest.substring(j)), Map.of());
        }
    }

    // ---------------- L-09 ----------------
    @Test
    void l09_userLedgerHidesInviteeId() throws Exception {
        Who inviter = register(uname(), null, ip());
        Who invitee = register(uname(), inviteCode(inviter), ip());
        req("POST", "/readings", invitee.jwt(), ip(), Map.of("birth", SOLAR, "topic", "OVERALL", "save", false));
        JsonNode ledger = req("GET", "/quota/ledger", inviter.jwt(), ip(), null).body().at("/data/list");
        boolean seen = false;
        for (JsonNode e : ledger) if ("INVITE_REWARD".equals(e.get("reason").asText())) {
            seen = true;
            assertTrue(e.get("ref").isNull(), e.toString());
        }
        assertTrue(seen);
        assertFalse(ledger.toString().contains("invite:" + invitee.id()));
    }
}

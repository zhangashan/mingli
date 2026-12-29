package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.config.AdminInitializer;
import com.foresight.config.ForesightProperties;
import com.foresight.domain.ChildrenSchool;
import com.foresight.domain.Times;
import com.foresight.entity.AdminAuditLog;
import com.foresight.entity.GuestSession;
import com.foresight.entity.User;
import com.foresight.exception.ApiException;
import com.foresight.repository.*;
import com.foresight.security.*;
import com.foresight.service.GuestService;
import com.foresight.service.SiteConfigService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.MethodParameter;
import org.springframework.http.*;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.web.context.request.ServletWebRequest;

import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "app.security.rate-limit.auth-per-minute=15",
        "app.security.rate-limit.guest-per-minute=15",
        "app.security.rate-limit.api-per-minute=10",
        "app.security.rate-limit.login-max-failures=5",
        "app.security.rate-limit.login-lockout-minutes=15",
        "app.security.rate-limit.guest-sessions-per-ip-per-day=2",
        "app.security.rate-limit.register-per-ip-per-day=3"
})
class SecurityHardeningTest {
    private static final AtomicLong PHONE_SEQ = new AtomicLong(13600000000L);
    private static final AtomicInteger IP_SEQ = new AtomicInteger(10);
    private static final Map<String, Object> SOLAR = Map.of(
            "calendarType", "SOLAR", "gender", "MALE", "solarDate", "1990-05-15", "birthTime", "14:30");

    @Autowired TestRestTemplate http;
    @Autowired ObjectMapper om;
    @Autowired UserRepository users;
    @Autowired GuestSessionRepository guestSessions;
    @Autowired BaziProfileRepository profiles;
    @Autowired FortuneRecordRepository records;
    @Autowired AdminAuditLogRepository auditLogs;
    @Autowired GuestService guestService;
    @Autowired SiteConfigService siteConfig;
    @Autowired SecurityRateLimiter rateLimiter;
    @Autowired JwtService jwtService;
    @Autowired PasswordEncoder passwordEncoder;

    @BeforeEach
    void resetState() {
        rateLimiter.setClock(Clock.system(Times.BEIJING));
        rateLimiter.resetAll();
        siteConfig.update(new SiteConfigService.SiteConfigUpdate(null, null, false, null, true));
    }

    @AfterEach
    void cleanup() {
        rateLimiter.setClock(Clock.system(Times.BEIJING));
        rateLimiter.resetAll();
        siteConfig.update(new SiteConfigService.SiteConfigUpdate(null, null, false, null, true));
    }

    private static String nextIp() { return "10.99.1." + IP_SEQ.incrementAndGet(); }
    private static String phone() { return Long.toString(PHONE_SEQ.incrementAndGet()); }
    private static String device() { return "secdev-" + UUID.randomUUID().toString().replace("-", ""); }
    private static String uname() { return "sec_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10); }

    private static Map<String, Object> regBody(String username, String password) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("username", username);
        m.put("password", password);
        m.put("phone", phone());
        m.put("deviceId", device());
        return m;
    }

    private JsonNode call(HttpMethod method, String path, String bearer, String guestToken, String ip,
                          Object body, int expectedHttp, int expectedCode) throws Exception {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        if (bearer != null) h.setBearerAuth(bearer);
        if (guestToken != null) h.set(CallerResolver.GUEST_HEADER, guestToken);
        if (ip != null) h.set("X-Forwarded-For", ip);
        ResponseEntity<String> r = http.exchange("/api/v1" + path, method, new HttpEntity<>(body, h), String.class);
        assertEquals(expectedHttp, r.getStatusCode().value(), path + " -> " + r.getBody());
        JsonNode root = om.readTree(r.getBody());
        assertEquals(expectedCode, root.get("code").asInt(), path + " -> " + r.getBody());
        return root;
    }

    private String loginAdmin(String ip) throws Exception {
        return call(HttpMethod.POST, "/auth/login", null, null, ip,
                Map.of("username", "admin", "password", "ForesightAdmin2026!"), 200, 0)
                .at("/data/accessToken").asText();
    }

    // ---------- H-01: JWT secret & AdminInitializer guards ----------

    @Test
    void h01_jwtRejectsBlankShortAndDefaultSecrets() {
        ForesightProperties.Guest g = new ForesightProperties.Guest(Duration.ofDays(30));
        ForesightProperties.Cors c = new ForesightProperties.Cors(List.of("https://zhiweizj.site"));
        ForesightProperties.Rules r = new ForesightProperties.Rules("classpath:rules/", true, true,
                new ForesightProperties.Level(3, 1, -1), 2);

        for (String bad : List.of("", "   ", "short-secret-under-32-bytes",
                "foresight-dev-only-secret-change-me-0123456789abcdef",
                "my-app-change-me-0123456789abcdef0123456789")) {
            ForesightProperties p = new ForesightProperties(new ForesightProperties.Jwt(bad, Duration.ofDays(7)), g, c, r);
            assertThrows(IllegalStateException.class, () -> new JwtService(p, 4), "Should reject secret: " + bad);
        }

        ForesightProperties good = new ForesightProperties(
                new ForesightProperties.Jwt("prod-random-64-byte-key-9f8e7d6c5b4a32109f8e7d6c5b4a3210abcdef12", Duration.ofDays(7)),
                g, c, r);
        assertDoesNotThrow(() -> new JwtService(good, 4));
    }

    @Test
    void h01_adminInitializerSkipsBlankAndRejectsWeakPassword() {
        UserRepository mockRepo = mock(UserRepository.class);
        when(mockRepo.existsByRole("ADMIN")).thenReturn(false);

        new AdminInitializer(mockRepo, passwordEncoder, "admin", "").run(new DefaultApplicationArguments());
        new AdminInitializer(mockRepo, passwordEncoder, "admin", "12345678").run(new DefaultApplicationArguments());
        new AdminInitializer(mockRepo, passwordEncoder, "admin", "onlyletters").run(new DefaultApplicationArguments());
        verify(mockRepo, never()).save(any());

        new AdminInitializer(mockRepo, passwordEncoder, "admin", "StrongAdmin2026").run(new DefaultApplicationArguments());
        verify(mockRepo, times(1)).save(any(User.class));
    }

    // ---------- H-02: Endpoint rate limit, 5-failure login lockout, guest daily cap, expired guest cleanup ----------

    @Test
    void h02_endpointRateLimitReturns429() throws Exception {
        String ip = nextIp();
        Map<String, Object> calcBody = Map.of("birth", SOLAR);
        for (int i = 0; i < 10; i++) {
            call(HttpMethod.POST, "/charts/calculate", null, null, ip, calcBody, 200, 0);
        }
        call(HttpMethod.POST, "/charts/calculate", null, null, ip, calcBody, 429, 42901);
    }

    @Test
    void h02_loginFiveConsecutiveFailuresLocks15Minutes() throws Exception {
        String regIp = nextIp();
        String name = uname();
        call(HttpMethod.POST, "/auth/register", null, null, regIp, regBody(name, "ValidPass1"), 200, 0);

        Instant start = Instant.parse("2026-12-28T10:00:00Z");
        rateLimiter.setClock(Clock.fixed(start, Times.BEIJING));

        String attackIp = nextIp();
        for (int i = 0; i < 5; i++) {
            call(HttpMethod.POST, "/auth/login", null, null, attackIp,
                    Map.of("username", name, "password", "WrongPass9"), 401, 40102);
        }
        // 6th attempt even with right password is locked (429 / 42901)
        call(HttpMethod.POST, "/auth/login", null, null, attackIp,
                Map.of("username", name, "password", "ValidPass1"), 429, 42901);

        // Another IP is not locked
        call(HttpMethod.POST, "/auth/login", null, null, nextIp(),
                Map.of("username", name, "password", "ValidPass1"), 200, 0);

        // After 15 minutes + 1 second, attackIp unlocks
        rateLimiter.setClock(Clock.fixed(start.plusSeconds(15 * 60 + 1), Times.BEIJING));
        call(HttpMethod.POST, "/auth/login", null, null, attackIp,
                Map.of("username", name, "password", "ValidPass1"), 200, 0);
    }

    @Test
    void h02_guestSessionDailyIpCapAndScheduledCleanup() throws Exception {
        String ip = nextIp();
        String g1 = call(HttpMethod.POST, "/guest/session", null, null, ip, null, 200, 0).at("/data/guestToken").asText();
        String g2 = call(HttpMethod.POST, "/guest/session", null, null, ip, null, 200, 0).at("/data/guestToken").asText();
        // 3rd creation on same IP same day -> 429
        call(HttpMethod.POST, "/guest/session", null, null, ip, null, 429, 42901);

        // Create profile & reading for g1 (will expire unclaimed) and g2 (stays active)
        String apiIp = nextIp();
        long p1 = call(HttpMethod.POST, "/profiles", null, g1, apiIp,
                Map.of("name", "游客档案", "relation", "SELF", "birth", SOLAR), 200, 0).at("/data/id").asLong();
        long r1 = call(HttpMethod.POST, "/readings", null, g1, apiIp,
                Map.of("birth", SOLAR, "topic", "OVERALL"), 200, 0).at("/data/recordId").asLong();
        long p2 = call(HttpMethod.POST, "/profiles", null, g2, apiIp,
                Map.of("name", "活跃游客", "relation", "SELF", "birth", SOLAR), 200, 0).at("/data/id").asLong();

        // Force g1 expired
        GuestSession gs1 = guestSessions.findByGuestToken(g1).orElseThrow();
        gs1.setExpiresAt(Times.now().minusMinutes(5));
        guestSessions.save(gs1);

        GuestService.CleanupResult res = guestService.cleanupExpiredUnclaimedSessions();
        assertTrue(res.deletedSessions() >= 1);
        assertTrue(res.deletedProfiles() >= 1);
        assertTrue(res.deletedRecords() >= 1);
        assertTrue(guestSessions.findByGuestToken(g1).isEmpty());
        assertTrue(profiles.findById(p1).isEmpty());
        assertTrue(records.findById(r1).isEmpty());
        // Active guest session & profile remain untouched
        assertTrue(guestSessions.findByGuestToken(g2).isPresent());
        assertTrue(profiles.findById(p2).isPresent());
    }

    // ---------- H-03: Per-IP daily registration limit & CAPTCHA hook ----------

    @Test
    void h03_dailyRegistrationCapAndCaptchaHook() throws Exception {
        String ip = nextIp();
        for (int i = 0; i < 3; i++) {
            Map<String, Object> body = regBody(uname(), "ValidPass1");
            body.put("captchaToken", "optional-token-" + i);
            call(HttpMethod.POST, "/auth/register", null, null, ip, body, 200, 0);
        }
        // 4th registration from same IP on same day -> 429
        call(HttpMethod.POST, "/auth/register", null, null, ip, regBody(uname(), "ValidPass1"), 429, 42901);

        // Verify CaptchaVerifier fail-closed when enabled=true
        DefaultCaptchaVerifier disabled = new DefaultCaptchaVerifier(false, "none");
        assertDoesNotThrow(() -> disabled.verify(null, ip));

        DefaultCaptchaVerifier enabled = new DefaultCaptchaVerifier(true, "turnstile");
        ApiException missing = assertThrows(ApiException.class, () -> enabled.verify("", ip));
        assertEquals(400, missing.error().http);
        ApiException unconfigured = assertThrows(ApiException.class, () -> enabled.verify("some-token", ip));
        assertEquals(400, unconfigured.error().http);
    }

    // ---------- H-04: JWT revocation via token_version & shorter admin TTL ----------

    @Test
    void h04_tokenVersionRevocationAndAdminShortTtl() throws Exception {
        String ip = nextIp();
        String name = uname();
        JsonNode reg = call(HttpMethod.POST, "/auth/register", null, null, ip, regBody(name, "InitPass1"), 200, 0);
        String tok1 = reg.at("/data/accessToken").asText();
        long uid = reg.at("/data/user/id").asLong();

        // Logout revokes tok1
        call(HttpMethod.POST, "/auth/logout", tok1, null, ip, null, 200, 0);
        call(HttpMethod.GET, "/users/me", tok1, null, ip, null, 401, 40101);

        // Re-login issues tok2 (ver=1)
        String tok2 = call(HttpMethod.POST, "/auth/login", null, null, ip,
                Map.of("username", name, "password", "InitPass1"), 200, 0).at("/data/accessToken").asText();
        call(HttpMethod.GET, "/users/me", tok2, null, ip, null, 200, 0);

        // Change password revokes tok2
        call(HttpMethod.PUT, "/users/me/password", tok2, null, ip,
                Map.of("oldPassword", "InitPass1", "newPassword", "NextPass2"), 200, 0);
        call(HttpMethod.GET, "/users/me", tok2, null, ip, null, 401, 40101);

        // Re-login issues tok3, then admin reset-password revokes tok3
        String tok3 = call(HttpMethod.POST, "/auth/login", null, null, ip,
                Map.of("username", name, "password", "NextPass2"), 200, 0).at("/data/accessToken").asText();
        String adm = loginAdmin(nextIp());
        call(HttpMethod.POST, "/admin/users/" + uid + "/reset-password", adm, null, nextIp(),
                Map.of("newPassword", "AdminSet3"), 200, 0);
        call(HttpMethod.GET, "/users/me", tok3, null, ip, null, 401, 40101);

        // Verify admin TTL (~4h) vs regular user TTL (~7d)
        User adminUser = users.findByUsername("admin").orElseThrow();
        User regularUser = users.findById(uid).orElseThrow();
        JwtService.Issued adminIssued = jwtService.issue(adminUser);
        JwtService.Issued userIssued = jwtService.issue(regularUser);
        long adminHours = Duration.between(Times.now(), adminIssued.expiresAt()).toHours();
        long userHours = Duration.between(Times.now(), userIssued.expiresAt()).toHours();
        assertTrue(adminHours >= 3 && adminHours <= 4, "Admin TTL should be ~4h, was " + adminHours);
        assertTrue(userHours >= 24 * 6, "User TTL should be ~7d, was " + userHours);
    }

    // ---------- H-05 & M-02 & L-02: Cross-admin block, password policy, audit logs, phone mask, 40303 ----------

    @Test
    void h05_m02_l02_crossAdminBlockPasswordPolicyAuditLogsAndPhoneMask() throws Exception {
        String ip = nextIp();
        // Weak passwords rejected on register
        for (String weak : List.of("1234567", "12345678", "abcdefgh")) {
            call(HttpMethod.POST, "/auth/register", null, null, ip, regBody(uname(), weak), 400, 40001);
        }

        // Create a second admin in DB to test cross-admin protection
        User secondAdmin = new User();
        secondAdmin.setUsername("adm_" + UUID.randomUUID().toString().replace("-", "").substring(0, 8));
        secondAdmin.setPasswordHash(passwordEncoder.encode("SecondAdmin1"));
        secondAdmin.setNickname("第二管理员");
        secondAdmin.setPrefChildrenSchool(ChildrenSchool.ZHENQUAN_GUANSHA);
        secondAdmin.setRole("ADMIN");
        secondAdmin.setStatus("ACTIVE");
        secondAdmin.setTokenVersion(0);
        secondAdmin.setCreatedAt(Times.now());
        secondAdmin.setUpdatedAt(Times.now());
        secondAdmin = users.save(secondAdmin);

        String admIp = nextIp();
        String adm = loginAdmin(admIp);
        // Cross-admin reset-password & disable both rejected with 403 / 40301
        call(HttpMethod.POST, "/admin/users/" + secondAdmin.getId() + "/reset-password", adm, null, admIp,
                Map.of("newPassword", "NewAdmin99"), 403, 40301);
        try {
            call(HttpMethod.POST, "/admin/users/" + secondAdmin.getId() + "/status", adm, null, admIp,
                    Map.of("status", "DISABLED"), 403, 40301);
            call(HttpMethod.POST, "/admin/users/" + secondAdmin.getId() + "/unbind-device", adm, null, admIp,
                    null, 403, 40301);
        } finally {
            users.deleteById(secondAdmin.getId());
        }

        // Register regular user with known phone, create share, run all 5 admin write actions & verify audit logs
        String p = phone();
        String uName = uname();
        Map<String, Object> rb = new LinkedHashMap<>();
        rb.put("username", uName);
        rb.put("password", "ValidPass1");
        rb.put("phone", p);
        rb.put("deviceId", device());
        JsonNode reg = call(HttpMethod.POST, "/auth/register", null, null, nextIp(), rb, 200, 0);
        long uid = reg.at("/data/user/id").asLong();
        String uTok = reg.at("/data/accessToken").asText();

        // M-02: Admin user list masks phone
        JsonNode list = call(HttpMethod.GET, "/admin/users?keyword=" + uName, adm, null, admIp, null, 200, 0);
        assertEquals(p.substring(0, 3) + "****" + p.substring(p.length() - 4),
                list.at("/data/items/0/phone").asText());

        // Create reading + share
        long rid = call(HttpMethod.POST, "/readings", uTok, null, nextIp(),
                Map.of("birth", SOLAR, "topic", "OVERALL"), 200, 0).at("/data/recordId").asLong();
        String shareToken = call(HttpMethod.POST, "/readings/" + rid + "/share", uTok, null, nextIp(),
                Map.of(), 200, 0).at("/data/shareToken").asText();

        // Execute 5 audited admin write actions
        call(HttpMethod.POST, "/admin/users/" + uid + "/reset-password", adm, null, admIp,
                Map.of("newPassword", "ResetPass9"), 200, 0);
        call(HttpMethod.POST, "/admin/users/" + uid + "/unbind-device", adm, null, admIp, null, 200, 0);
        call(HttpMethod.POST, "/admin/users/" + uid + "/status", adm, null, admIp,
                Map.of("status", "DISABLED"), 200, 0);
        // L-02: disabled user login returns 403 / 40303
        call(HttpMethod.POST, "/auth/login", null, null, nextIp(),
                Map.of("username", uName, "password", "ResetPass9"), 403, 40303);
        call(HttpMethod.DELETE, "/admin/shares/" + shareToken, adm, null, admIp, null, 200, 0);
        call(HttpMethod.PUT, "/admin/site-config", adm, null, admIp,
                Map.of("announcementText", "安全审计测试公告"), 200, 0);

        long adminId = users.findByUsername("admin").orElseThrow().getId();
        List<AdminAuditLog> logs = auditLogs.findByAdminIdOrderByIdDesc(adminId);
        Set<String> actions = new HashSet<>();
        for (AdminAuditLog l : logs) {
            if (admIp.equals(l.getClientIp())) actions.add(l.getAction());
        }
        assertTrue(actions.containsAll(List.of("RESET_PASSWORD", "UNBIND_DEVICE", "SET_USER_STATUS", "REVOKE_SHARE", "UPDATE_SITE_CONFIG")),
                "Missing audit actions, got: " + actions);
    }

    // ---------- M-05: @Valid, batch topic dedup, keyword/from/to length bounds ----------

    @Test
    void m05_validationDedupAndLengthBounds() throws Exception {
        String ip = nextIp();
        String uTok = call(HttpMethod.POST, "/auth/register", null, null, ip,
                regBody(uname(), "ValidPass1"), 200, 0).at("/data/accessToken").asText();

        // @Valid on ReadingController.create & batch
        call(HttpMethod.POST, "/readings", uTok, null, ip, Map.of("birth", SOLAR, "topic", "  "), 400, 40001);
        call(HttpMethod.POST, "/readings/batch", uTok, null, ip, Map.of("birth", SOLAR, "topics", List.of()), 400, 40001);

        // @Valid on XiaoLiuRenController.divine (question > 200 chars)
        call(HttpMethod.POST, "/xiaoliuren/divine", uTok, null, ip,
                Map.of("mode", "TIME", "question", "问".repeat(201)), 400, 40001);

        // Batch topic dedup preserving order
        JsonNode batch = call(HttpMethod.POST, "/readings/batch", uTok, null, ip,
                Map.of("birth", SOLAR, "topics", List.of("OVERALL", "WEALTH", "OVERALL", "WEALTH"), "save", false), 200, 0);
        assertEquals(2, batch.at("/data/results").size());
        assertEquals("OVERALL", batch.at("/data/results/0/report/topic").asText());
        assertEquals("WEALTH", batch.at("/data/results/1/report/topic").asText());

        // keyword > 64 & from/to > 40 rejected
        String longKw = "a".repeat(65);
        String longDate = "2026-01-01T00:00:00+08:00-" + "0".repeat(20);
        call(HttpMethod.GET, "/readings?keyword=" + longKw, uTok, null, ip, null, 400, 40001);
        call(HttpMethod.GET, "/readings?from=" + longDate, uTok, null, ip, null, 400, 40001);
        call(HttpMethod.GET, "/readings?to=" + longDate, uTok, null, ip, null, 400, 40001);
        call(HttpMethod.GET, "/profiles?keyword=" + longKw, uTok, null, ip, null, 400, 40001);

        String adm = loginAdmin(nextIp());
        call(HttpMethod.GET, "/admin/users?keyword=" + longKw, adm, null, nextIp(), null, 400, 40001);
    }

    // ---------- M-06: Maintenance mode backend enforcement ----------

    @Test
    void m06_maintenanceModeReturns503AndAllowsWhitelist() throws Exception {
        String adm = loginAdmin(nextIp());
        call(HttpMethod.PUT, "/admin/site-config", adm, null, nextIp(),
                Map.of("maintenanceMode", true, "maintenanceMessage", "系统升级维护中"), 200, 0);

        String ip = nextIp();
        // Blocked endpoints -> 503 / 50301
        JsonNode blocked = call(HttpMethod.POST, "/charts/calculate", null, null, ip, Map.of("birth", SOLAR), 503, 50301);
        assertEquals("系统升级维护中", blocked.get("message").asText());
        call(HttpMethod.GET, "/xiaoliuren/meta", null, null, ip, null, 503, 50301);
        call(HttpMethod.POST, "/auth/register", null, null, ip, regBody(uname(), "ValidPass1"), 503, 50301);

        // Allowlisted endpoints still work
        JsonNode pub = call(HttpMethod.GET, "/site/public-config", null, null, ip, null, 200, 0);
        assertTrue(pub.at("/data/maintenanceMode").asBoolean());
        call(HttpMethod.POST, "/auth/login", null, null, nextIp(),
                Map.of("username", "admin", "password", "ForesightAdmin2026!"), 200, 0);
        call(HttpMethod.GET, "/admin/site-config", adm, null, nextIp(), null, 200, 0);

        // Turn off maintenance mode -> normal access restored
        call(HttpMethod.PUT, "/admin/site-config", adm, null, nextIp(), Map.of("maintenanceMode", false), 200, 0);
        call(HttpMethod.POST, "/charts/calculate", null, null, nextIp(), Map.of("birth", SOLAR), 200, 0);
    }

    // ---------- L-05: Request-scoped User cache avoids duplicate DB query ----------

    @Test
    void l05_requestAttributeCachesUserAcrossInterceptorAndResolver() throws Exception {
        User u = new User();
        u.setId(42L);
        u.setUsername("cached_user");
        u.setRole("USER");
        u.setStatus("ACTIVE");
        u.setTokenVersion(2);
        String token = jwtService.issue(u).token();

        UserRepository mockUsers = mock(UserRepository.class);
        when(mockUsers.findById(42L)).thenReturn(Optional.of(u));

        DisabledAccountInterceptor interceptor = new DisabledAccountInterceptor(jwtService, mockUsers, om, mock(com.foresight.admin.ActivityTracker.class));
        CallerResolver resolver = new CallerResolver(jwtService, mockUsers, guestService);

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/users/me");
        req.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse res = new MockHttpServletResponse();

        assertTrue(interceptor.preHandle(req, res, new Object()));
        assertSame(u, req.getAttribute(DisabledAccountInterceptor.ATTR_AUTH_USER));

        MethodParameter param = mock(MethodParameter.class);
        Caller caller = resolver.resolveArgument(param, null, new ServletWebRequest(req, res), null);
        assertEquals(42L, caller.userId());

        // Single DB lookup across both interceptor and argument resolver
        verify(mockUsers, times(1)).findById(42L);
    }

    // ---------- H-02 re-audit: trusted proxy IP extraction & spoof resistance ----------

    @Test
    void h02_untrustedRemoteAddrCannotSpoofForwardedHeaders() throws Exception {
        ClientIpResolver resolver = new ClientIpResolver("127.0.0.1,::1,0:0:0:0:0:0:0:1");
        RateLimitInterceptor interceptor = new RateLimitInterceptor(rateLimiter, om);

        // 不可信来源伪造不同的 X-Forwarded-For / X-Real-IP，解析结果必须始终是 remoteAddr
        for (int i = 0; i < 12; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/charts/calculate");
            req.setRemoteAddr("203.0.113.10");
            req.addHeader("X-Forwarded-For", "198.51.100." + i + ", 192.0.2." + i);
            req.addHeader("X-Real-IP", "192.0.2." + (100 + i));
            assertEquals("203.0.113.10", resolver.resolveClientIp(req));

            MockHttpServletResponse res = new MockHttpServletResponse();
            boolean allowed = interceptor.preHandle(req, res, new Object());
            if (i < 10) {
                assertTrue(allowed, "request " + i + " should pass API limit of 10/min");
            } else {
                assertFalse(allowed, "forged forwarded headers must not bypass rate limit");
                assertEquals(429, res.getStatus());
                assertEquals(42901, om.readTree(res.getContentAsString()).get("code").asInt());
            }
        }

        // 登录锁定同样按不可信 remoteAddr 计数，伪造头不能换一个“新 IP”
        String username = "spoof_user";
        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/auth/login");
            req.setRemoteAddr("203.0.113.10");
            req.addHeader("X-Forwarded-For", "198.51.100." + (20 + i));
            req.addHeader("X-Real-IP", "192.0.2." + (20 + i));
            rateLimiter.recordLoginFailure(resolver.resolveClientIp(req), username);
        }
        MockHttpServletRequest locked = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        locked.setRemoteAddr("203.0.113.10");
        locked.addHeader("X-Forwarded-For", "203.0.113.200");
        locked.addHeader("X-Real-IP", "203.0.113.201");
        ApiException ex = assertThrows(ApiException.class,
                () -> rateLimiter.checkLoginLockout(resolver.resolveClientIp(locked), username));
        assertEquals(429, ex.error().http);
        assertEquals(42901, ex.error().code);
    }

    @Test
    void h02_trustedProxyExtractsRealIpAndRightToLeftForwardedFor() {
        ClientIpResolver resolver = new ClientIpResolver("127.0.0.1,::1,0:0:0:0:0:0:0:1");

        MockHttpServletRequest real = new MockHttpServletRequest("GET", "/api/v1/charts/calculate");
        real.setRemoteAddr("127.0.0.1");
        real.addHeader("X-Real-IP", "198.51.100.7");
        real.addHeader("X-Forwarded-For", "198.51.100.8, 203.0.113.9");
        assertEquals("198.51.100.7", resolver.resolveClientIp(real));

        MockHttpServletRequest xff = new MockHttpServletRequest("GET", "/api/v1/charts/calculate");
        xff.setRemoteAddr("127.0.0.1");
        xff.addHeader("X-Forwarded-For", "198.51.100.8, 203.0.113.9, 127.0.0.1");
        assertEquals("203.0.113.9", resolver.resolveClientIp(xff));

        MockHttpServletRequest allTrusted = new MockHttpServletRequest("GET", "/api/v1/charts/calculate");
        allTrusted.setRemoteAddr("::1");
        allTrusted.addHeader("X-Forwarded-For", "127.0.0.1, ::1");
        assertEquals("::1", resolver.resolveClientIp(allTrusted));

        MockHttpServletRequest untrusted = new MockHttpServletRequest("GET", "/api/v1/charts/calculate");
        untrusted.setRemoteAddr("203.0.113.10");
        untrusted.addHeader("X-Real-IP", "198.51.100.7");
        untrusted.addHeader("X-Forwarded-For", "198.51.100.8");
        assertEquals("203.0.113.10", resolver.resolveClientIp(untrusted));
    }

    // ---------- M-06 re-audit: admin GET /users/me during maintenance ----------

    @Test
    void m06_adminCanReadUsersMeDuringMaintenance() throws Exception {
        String adm = loginAdmin(nextIp());
        String userIp = nextIp();
        String userTok = call(HttpMethod.POST, "/auth/register", null, null, userIp,
                regBody(uname(), "ValidPass1"), 200, 0).at("/data/accessToken").asText();

        call(HttpMethod.PUT, "/admin/site-config", adm, null, nextIp(),
                Map.of("maintenanceMode", true, "maintenanceMessage", "系统升级维护中"), 200, 0);
        try {
            call(HttpMethod.GET, "/users/me", adm, null, nextIp(), null, 200, 0);
            call(HttpMethod.GET, "/users/me", userTok, null, userIp, null, 503, 50301);
            call(HttpMethod.GET, "/users/me", null, null, nextIp(), null, 503, 50301);
        } finally {
            call(HttpMethod.PUT, "/admin/site-config", adm, null, nextIp(), Map.of("maintenanceMode", false), 200, 0);
        }
    }
}

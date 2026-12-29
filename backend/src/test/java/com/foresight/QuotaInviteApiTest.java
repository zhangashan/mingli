package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.entity.User;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.quota.*;
import com.foresight.repository.UserRepository;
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
import org.springframework.transaction.support.TransactionTemplate;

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
class QuotaInviteApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired JdbcTemplate db;
    @Autowired UserRepository users;
    @Autowired ReadingGate gate;
    @Autowired QuotaService quota;
    @Autowired QuotaConfigService config;
    @Autowired InviteService invites;
    @Autowired SecurityRateLimiter limiter;
    @Autowired TransactionTemplate tx;

    static final Map<String, Object> SOLAR = Map.of("calendarType", "SOLAR", "gender", "MALE", "solarDate", "1998-12-23", "birthTime", "20:30");
    static final Map<String, Object> OTHER = Map.of("calendarType", "SOLAR", "gender", "FEMALE", "solarDate", "1990-05-01", "birthTime", "08:00");
    static final Map<String, Object> XLR = Map.of("mode", "TIME", "topic", "WEALTH", "gender", "MALE",
            "moment", Map.of("calendarType", "SOLAR", "solarDate", "2010-07-20", "time", "20:00"));
    static final Map<String, Object> MH = Map.of("method", "MANUAL", "topic", "QIU_CAI", "datetime", "2024-03-15T16:00",
            "upperTrigram", 2, "lowerTrigram", 3, "movingLine", 1);
    static final Map<String, Object> LY = Map.of("method", "MANUAL", "topic", "WEALTH", "datetime", "2024-03-15T16:00",
            "hexagramKey", "1-5", "movingLines", List.of(3));
    static final AtomicInteger SEQ = new AtomicInteger(1000);

    record Who(long id, String jwt, String device, String ip, String phone, String name) {
        Who withIp(String v) { return new Who(id, jwt, device, v, phone, name); }
        Who withDevice(String v) { return new Who(id, jwt, v, ip, phone, name); }
    }
    record Res(int status, JsonNode body, String left, String pass) {
        JsonNode data() { return body.get("data"); }
        int code() { return body.get("code").asInt(); }
    }

    static String ip() { int n = SEQ.incrementAndGet(); return "10." + (n / 250 % 250) + "." + (n % 250) + ".7"; }
    static String dev() { return "qd-" + UUID.randomUUID(); }
    static Who guest() { return new Who(0, null, dev(), ip(), null, null); }

    @BeforeEach void on() { gate.setEnabled(true); limiter.resetAll(); }
    @AfterEach void off() {
        gate.setEnabled(false);
        quota.setClock(null);
        limiter.resetAll();
        db.update("update site_configs set config_value='99' where config_key='quota_initial'");
        db.update("update site_configs set config_value='3' where config_key='quota_guest_daily'");
        db.update("update site_configs set config_value='30' where config_key='quota_guest_ip_daily'");
        db.update("update site_configs set config_value='10' where config_key='quota_invite_reward'");
    }

    Res call(HttpMethod m, String path, Who w, Object body, String pass) throws Exception {
        var b = request(m, "/api/v1" + path);
        b.header("X-Real-IP", w.ip());
        if (w.jwt() != null) b.header("Authorization", "Bearer " + w.jwt());
        if (w.device() != null) b.header("X-Device-Id", w.device());
        if (pass != null) b.header("X-Reading-Pass", pass);
        if (body != null) b.contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body));
        MockHttpServletResponse r = mvc.perform(b).andReturn().getResponse();
        return new Res(r.getStatus(), om.readTree(r.getContentAsString(StandardCharsets.UTF_8)),
                r.getHeader("X-Quota-Remaining"), r.getHeader("X-Reading-Pass"));
    }
    Res expect(Res r, int status, int code) {
        assertEquals(status, r.status(), r.body().toString());
        assertEquals(code, r.code(), r.body().toString());
        return r;
    }
    JsonNode get(String p, Who w) throws Exception { return expect(call(HttpMethod.GET, p, w, null, null), 200, 0).data(); }
    Res post(String p, Who w, Object b) throws Exception { return expect(call(HttpMethod.POST, p, w, b, null), 200, 0); }
    int left(Who w) throws Exception { return get("/quota", w).get("remaining").asInt(); }

    Map<String, Object> regBody(Who g, String invite) {
        Map<String, Object> m = new HashMap<>();
        m.put("username", "q" + UUID.randomUUID().toString().replace("-", "").substring(0, 12));
        m.put("password", "secret123");
        m.put("phone", "166" + String.format("%08d", SEQ.incrementAndGet()));
        m.put("deviceId", g.device());
        if (invite != null) m.put("inviteCode", invite);
        return m;
    }
    Who toWho(Who g, Map<String, Object> m, JsonNode d) {
        return new Who(d.at("/user/id").asLong(), d.get("accessToken").asText(), g.device(), g.ip(), (String) m.get("phone"), (String) m.get("username"));
    }
    /** 被邀请人完成首次测算，触发待发放邀请奖励结算。 */
    void firstReading(Who w) throws Exception {
        post("/readings", w, Map.of("birth", SOLAR, "topic", "OVERALL", "save", false));
    }

    Who reg(String invite) throws Exception { return reg(guest(), invite); }
    Who reg(Who g, String invite) throws Exception {
        var m = regBody(g, invite);
        return toWho(g, m, post("/auth/register", g, m).data());
    }
    Who admin() throws Exception {
        Who g = guest();
        JsonNode d = post("/auth/login", g, Map.of("username", "admin", "password", "ForesightAdmin2026!")).data();
        return new Who(d.at("/user/id").asLong(), d.get("accessToken").asText(), g.device(), g.ip(), null, "admin");
    }
    String code(Who w) throws Exception { return get("/quota/invites", w).get("inviteCode").asText(); }
    static Map<String, Object> reading(Object birth, String topic) { return Map.of("birth", birth, "topic", topic); }
    void adjust(Who a, Who u, int delta) throws Exception {
        post("/admin/users/" + u.id() + "/quota/adjust", a, Map.of("delta", delta, "reason", "测试调整"));
    }

    @Test
    void everySystemChargesOnceAndFailuresDoNot() throws Exception {
        Who u = reg(null);
        assertEquals(99, left(u));
        assertEquals("98", post("/readings", u, reading(SOLAR, "OVERALL")).left());
        post("/readings/batch", u, Map.of("birth", SOLAR, "topics", List.of("OVERALL", "MARRIAGE")));
        post("/readings/sanming", u, Map.of("birth", SOLAR));
        post("/xiaoliuren/divine", u, XLR);
        post("/meihua/divine", u, MH);
        post("/liuyao/divine", u, LY);
        assertEquals(93, left(u));

        expect(call(HttpMethod.POST, "/xiaoliuren/divine", u, Map.of("mode", "TIME", "topic", "X"), null), 400, 40001);
        expect(call(HttpMethod.POST, "/readings", u, reading(SOLAR, "YEAR"), null), 400, 40001);
        assertEquals(400, call(HttpMethod.POST, "/liuyao/divine", u, Map.of("method", "NOPE"), null).status());
        post("/charts/calculate", u, Map.of("birth", SOLAR));
        assertEquals(93, left(u));

        JsonNode ledger = get("/quota/ledger", u);
        assertEquals(7, ledger.get("total").asInt());
        assertEquals("liuyao", ledger.at("/list/0/ref").asText());
        assertEquals(93, db.queryForObject("select sum(delta) from quota_ledger where user_id=?", Integer.class, u.id()));
    }

    @Test
    void followUpsInsideSameChartAreFree() throws Exception {
        Who a = admin(), u = reg(null);
        adjust(a, u, -98);
        Res first = post("/readings", u, reading(SOLAR, "OVERALL"));
        assertEquals("0", first.left());
        long id = first.data().get("recordId").asLong();
        // 余额为 0 也能在同一结果内继续查看
        expect(call(HttpMethod.POST, "/readings", u, reading(SOLAR, "MARRIAGE"), first.pass()), 200, 0);
        expect(call(HttpMethod.POST, "/readings", u, Map.of("birth", SOLAR, "topic", "DECADE", "decadeIndex", 2), first.pass()), 200, 0);
        expect(call(HttpMethod.POST, "/readings", u, Map.of("birth", OTHER, "topic", "OVERALL"), first.pass()), 403, 40304);
        expect(call(HttpMethod.POST, "/readings", u, reading(SOLAR, "OVERALL"), null), 403, 40304);
        String forged = first.pass().substring(0, first.pass().indexOf('.') + 1) + "AAAA";
        expect(call(HttpMethod.POST, "/readings", u, reading(SOLAR, "OVERALL"), forged), 403, 40304);
        post("/readings/sanming", u, Map.of("chartId", id));
        Res opened = expect(call(HttpMethod.GET, "/readings/" + id, u, null, null), 200, 0);
        expect(call(HttpMethod.POST, "/readings", u, reading(SOLAR, "CAREER"), opened.pass()), 200, 0);
        assertEquals(0, left(u));

        Who thief = reg(null);
        assertEquals("98", expect(call(HttpMethod.POST, "/readings", thief, reading(SOLAR, "OVERALL"), first.pass()), 200, 0).left());
        expect(call(HttpMethod.POST, "/readings/sanming", thief, Map.of("chartId", id), null), 403, 40301);
    }

    int race(int threads, Runnable task, ErrorCode exhausted) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(16);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Boolean>> fs = new ArrayList<>();
        for (int i = 0; i < threads; i++) fs.add(pool.submit(() -> {
            go.await();
            try { task.run(); return true; }
            catch (ApiException e) { assertEquals(exhausted, e.error()); return false; }
        }));
        go.countDown();
        int ok = 0;
        for (var f : fs) if (f.get(60, TimeUnit.SECONDS)) ok++;
        pool.shutdown();
        return ok;
    }

    @Test
    void concurrentDeductionsNeverOverspend() throws Exception {
        Who a = admin(), u = reg(null);
        adjust(a, u, -89);
        assertEquals(10, race(60, () -> quota.deduct(u.id(), "race"), ErrorCode.QUOTA_EXHAUSTED));
        assertEquals(0, quota.balance(u.id()));
        assertEquals(10, db.queryForObject("select count(distinct balance_after) from quota_ledger where user_id=? and ref='race'", Integer.class, u.id()));

        var s = QuotaService.subjects(ip(), dev());
        var lim = new QuotaService.GuestLimits(3, 30);
        quota.ensureGuestRows(s);
        assertEquals(3, race(30, () -> quota.deductGuest(s, lim), ErrorCode.GUEST_QUOTA_EXHAUSTED));
        assertEquals(0, quota.guestRemaining(s, lim));
    }

    @Test
    void rejectedGuestChargeRollsBackOtherCounter() {
        String shared = dev();
        assertEquals(2, charge(ip(), shared));
        assertEquals(1, charge(ip(), shared));
        assertEquals(0, charge(ip(), shared));
        String fresh = ip();
        assertThrows(ApiException.class, () -> charge(fresh, shared));
        // 被设备上限拒绝时，同一事务里的 IP 计数一并回滚；未带设备时只按 IP 上限（默认 30）
        assertEquals(30, quota.guestRemaining(QuotaService.subjects(fresh, null), new QuotaService.GuestLimits(3, 30)));
    }
    int charge(String ip, String d) {
        var s = QuotaService.subjects(ip, d);
        quota.ensureGuestRows(s);
        return quota.deductGuest(s, new QuotaService.GuestLimits(3, 30));
    }

    @Test
    void guestDailyLimitByDeviceAndIpResetsAtShanghaiMidnight() throws Exception {
        // UTC 2026-12-29 15:59 = 北京 23:59
        quota.setClock(Clock.fixed(Instant.parse("2026-12-29T15:59:00Z"), ZoneOffset.UTC));
        Who g = guest();
        JsonNode st = get("/quota", g);
        assertEquals("GUEST", st.get("kind").asText());
        assertEquals(3, st.get("remaining").asInt());
        assertTrue(st.get("resetAt").asText().startsWith("2026-12-30T00:00:00"));
        post("/xiaoliuren/divine", g, XLR);
        post("/meihua/divine", g, MH);
        post("/readings", g, reading(SOLAR, "OVERALL"));
        expect(call(HttpMethod.POST, "/liuyao/divine", g, LY, null), 403, 40305);
        expect(call(HttpMethod.POST, "/xiaoliuren/divine", g.withIp(ip()), XLR, null), 403, 40305);
        // 同一出口 IP 下换设备仍可测算（IP 上限默认 30），未带设备标识时只按 IP 上限
        Who other = g.withDevice(dev());
        assertEquals(3, left(other));
        assertEquals("2", post("/xiaoliuren/divine", other, XLR).left());
        Who noDev = g.withDevice(null);
        assertEquals(30 - 4, get("/quota", noDev).get("remaining").asInt());
        assertEquals(30, get("/quota", noDev).get("guestDailyLimit").asInt());
        quota.setClock(Clock.fixed(Instant.parse("2026-12-29T16:00:00Z"), ZoneOffset.UTC));
        assertEquals(3, left(g));
        post("/xiaoliuren/divine", g, XLR);
    }

    @Test
    void inviteRewardsOnlyInviter() throws Exception {
        Who inviter = reg(null);
        String c = code(inviter);
        assertEquals(c, code(inviter));
        assertTrue(get("/invites/check?code=" + c.toLowerCase(), guest()).get("valid").asBoolean());
        Who g = guest();
        var m = regBody(g, " " + c.toLowerCase() + " ");
        JsonNode d = post("/auth/register", g, m).data();
        assertTrue(d.get("inviteApplied").asBoolean());
        Who invitee = toWho(g, m, d);
        assertEquals(99, left(inviter), "注册时只记为待发放");
        firstReading(invitee);
        assertEquals(109, left(inviter));
        assertEquals(98, left(invitee), "首次测算扣 1 次");
        JsonNode mine = get("/quota/invites", inviter);
        assertEquals(1, mine.get("invitedCount").asInt());
        assertEquals(10, mine.get("rewardsEarned").asInt());
        assertEquals("https://zhiweizj.site/register?invite=" + c, mine.get("inviteUrl").asText());
        assertFalse(mine.toString().contains(invitee.name()));
    }

    @Test
    void invalidCodeIsRejectedBeforeAccountCreation() throws Exception {
        Who g = guest();
        var m = regBody(g, "ABCDEFGHJK");
        while (invites.find((String) m.get("inviteCode")) != null) m.put("inviteCode", InviteCodes.generate());
        assertFalse(get("/invites/check?code=bad", g).get("valid").asBoolean());
        expect(call(HttpMethod.POST, "/auth/register", g, m, null), 400, 40006);
        assertFalse(users.existsByUsername((String) m.get("username")));
        m.put("inviteCode", "");
        assertTrue(post("/auth/register", g, m).data().get("inviteApplied").isNull());
    }

    String attempt(long inviterId, User u) {
        return tx.execute(s -> invites.onRegistered(u, new InviteService.Inviter(inviterId, quota.inviteCode(inviterId)), "1.1.1.1"));
    }

    @Test
    void selfSameDeviceAndDuplicatesGetNoReward() throws Exception {
        Who a = admin(), inviter = reg(null);
        String c = code(inviter);

        // 接口层：同设备、同手机号本就无法注册
        Who same = new Who(0, null, inviter.device(), ip(), null, null);
        expect(call(HttpMethod.POST, "/auth/register", same, regBody(same, c), null), 409, 40903);
        Who g = guest();
        var m = regBody(g, c); m.put("phone", inviter.phone());
        expect(call(HttpMethod.POST, "/auth/register", g, m, null), 409, 40902);

        // 服务层兜底
        assertEquals("SELF_INVITE", attempt(inviter.id(), users.findById(inviter.id()).orElseThrow()));
        User p = users.findById(reg(null).id()).orElseThrow();
        p.setPhone(inviter.phone());
        assertEquals("SELF_INVITE", attempt(inviter.id(), p));

        // 邀请人在另一台设备登录过
        String second = dev();
        left(inviter.withDevice(second));
        Who g2 = new Who(0, null, second, ip(), null, null);
        assertFalse(post("/auth/register", g2, regBody(g2, c)).data().get("inviteApplied").asBoolean());
        assertEquals(99, left(inviter));

        // 被邀请设备解绑后再次注册
        Who first = reg(c);
        firstReading(first);
        assertEquals(109, left(inviter));
        post("/admin/users/" + first.id() + "/unbind-device", a, null);
        Who again = new Who(0, null, first.device(), ip(), null, null);
        assertFalse(post("/auth/register", again, regBody(again, c)).data().get("inviteApplied").asBoolean());

        // 手机号释放后再次使用
        db.update("update users set phone=null where id=?", first.id());
        Who g3 = guest();
        var m3 = regBody(g3, c); m3.put("phone", first.phone());
        assertFalse(post("/auth/register", g3, m3).data().get("inviteApplied").asBoolean());
        assertEquals(109, left(inviter));

        Set<String> st = new HashSet<>();
        get("/admin/users/" + inviter.id() + "/invites", a).get("items").forEach(n -> st.add(n.get("status").asText()));
        assertEquals(Set.of("SELF_INVITE", "SAME_DEVICE", "REWARDED", "DUPLICATE_DEVICE", "DUPLICATE_PHONE"), st);
    }

    @Test
    void inviteLookupIsRateLimited() throws Exception {
        Who g = guest();
        for (int i = 0; i < 20; i++) get("/invites/check?code=ABCDEFGHJK", g);
        expect(call(HttpMethod.GET, "/invites/check?code=ABCDEFGHJK", g, null, null), 429, 42901);
        expect(call(HttpMethod.POST, "/auth/register", g, regBody(g, "ABCDEFGHJK"), null), 429, 42901);
    }

    @Test
    void adminEndpointsRequireAdmin() throws Exception {
        Who u = reg(null);
        Object[][] eps = {
            {HttpMethod.GET, "/admin/quota-config"}, {HttpMethod.PUT, "/admin/quota-config"},
            {HttpMethod.GET, "/admin/quotas"}, {HttpMethod.GET, "/admin/users/" + u.id() + "/quota"},
            {HttpMethod.POST, "/admin/users/" + u.id() + "/quota/adjust"},
            {HttpMethod.GET, "/admin/users/" + u.id() + "/invites"}, {HttpMethod.GET, "/admin/invites"}};
        for (Object[] e : eps) {
            Map<String, Object> body = Map.of("delta", 500, "reason", "x", "initialQuota", 500);
            expect(call((HttpMethod) e[0], (String) e[1], u, body, null), 403, 40300);
            expect(call((HttpMethod) e[0], (String) e[1], guest(), body, null), 401, 40101);
        }
        assertEquals(99, left(u));
    }

    @Test
    void usersOnlySeeTheirOwnData() throws Exception {
        Who a = reg(null), b = reg(code(a)), other = reg(null);
        String q = "?userId=" + a.id() + "&id=" + a.id();
        assertEquals(99, get("/quota" + q, other).get("remaining").asInt());
        assertEquals(1, get("/quota/ledger" + q, other).get("total").asInt());
        JsonNode inv = get("/quota/invites" + q, other);
        assertNotEquals(code(a), inv.get("inviteCode").asText());
        assertEquals(0, inv.get("invitedCount").asInt());
        assertEquals(0, get("/quota/invites", b).get("invitees").size());
        expect(call(HttpMethod.GET, "/quota/ledger", guest(), null, null), 401, 40101);
        expect(call(HttpMethod.GET, "/quota/invites", guest(), null, null), 401, 40101);
    }

    @Test
    void guestIpLimitIsSeparateAndAdminEditable() throws Exception {
        Who a = admin();
        String shared = ip();
        // 同一 IP、不同设备：每个设备 3 次，IP 合计到 30 次为止
        for (int dev = 0; dev < 10; dev++) {
            Who g = guest().withIp(shared);
            for (int i = 0; i < 3; i++) post("/xiaoliuren/divine", g, XLR);
            expect(call(HttpMethod.POST, "/xiaoliuren/divine", g, XLR, null), 403, 40305);
        }
        expect(call(HttpMethod.POST, "/xiaoliuren/divine", guest().withIp(shared), XLR, null), 403, 40305);
        expect(call(HttpMethod.POST, "/liuyao/divine", guest().withIp(shared).withDevice(null), LY, null), 403, 40305);

        // 后台调低 IP 上限立即生效；调高后恢复
        expect(call(HttpMethod.PUT, "/admin/quota-config", a, Map.of("guestIpDailyQuota", 2), null), 200, 0);
        assertEquals(2, get("/admin/quota-config", a).get("guestIpDailyQuota").asInt());
        assertEquals(3, get("/admin/quota-config", a).get("guestDailyQuota").asInt());
        expect(call(HttpMethod.POST, "/xiaoliuren/divine", guest().withIp(shared), XLR, null), 403, 40305);
        expect(call(HttpMethod.PUT, "/admin/quota-config", a, Map.of("guestIpDailyQuota", 100001), null), 400, 40001);
        expect(call(HttpMethod.PUT, "/admin/quota-config", a, Map.of("guestIpDailyQuota", -1), null), 400, 40001);
        expect(call(HttpMethod.PUT, "/admin/quota-config", a, Map.of("guestIpDailyQuota", 30), null), 200, 0);
        assertEquals("2", post("/xiaoliuren/divine", guest(), XLR).left());
    }

    @Test
    void adminConfigAdjustAndSearch() throws Exception {
        Who a = admin(), old = reg(null);
        JsonNode d = get("/admin/quota-config", a);
        assertEquals(99, d.get("initialQuota").asInt());
        assertEquals(3, d.get("guestDailyQuota").asInt());
        assertEquals(30, d.get("guestIpDailyQuota").asInt());
        assertEquals(10, d.get("inviteReward").asInt());
        expect(call(HttpMethod.PUT, "/admin/quota-config", a, Map.of("initialQuota", -1), null), 400, 40001);
        expect(call(HttpMethod.PUT, "/admin/quota-config", a, Map.of("initialQuota", 20, "guestDailyQuota", 0, "inviteReward", 5), null), 200, 0);
        assertEquals(99, left(old));
        Who inviter = reg(null);
        assertEquals(20, left(inviter));
        expect(call(HttpMethod.POST, "/xiaoliuren/divine", guest(), XLR, null), 403, 40305);
        Who invitee = reg(code(inviter));
        firstReading(invitee);
        assertEquals(25, left(inviter));

        String adj = "/admin/users/" + inviter.id() + "/quota/adjust";
        expect(call(HttpMethod.POST, adj, a, Map.of("delta", 5, "reason", " "), null), 400, 40001);
        expect(call(HttpMethod.POST, adj, a, Map.of("delta", 0, "reason", "x"), null), 400, 40001);
        expect(call(HttpMethod.POST, adj, a, Map.of("delta", -26, "reason", "x"), null), 400, 40001);
        expect(call(HttpMethod.POST, "/admin/users/99999999/quota/adjust", a, Map.of("delta", 1, "reason", "x"), null), 404, 40401);
        adjust(a, inviter, 7);
        assertEquals(32, left(inviter));
        assertTrue(get("/quota/ledger", inviter).at("/list/0/note").isNull());

        JsonNode det = get("/admin/users/" + inviter.id() + "/quota", a);
        assertEquals(32, det.at("/user/remaining").asInt());
        assertEquals("测试调整", det.at("/ledger/0/note").asText());
        assertEquals(a.id(), det.at("/ledger/0/operatorId").asLong());
        assertEquals(1, db.queryForObject("select count(*) from admin_audit_logs where action='ADJUST_QUOTA' and target_id=?", Integer.class, String.valueOf(inviter.id())));

        JsonNode list = get("/admin/quotas?keyword=" + invitee.name(), a);
        assertEquals(1, list.get("total").asInt());
        assertEquals(inviter.id(), list.at("/items/0/invitedBy/userId").asLong());
        assertEquals(inviter.id(), get("/admin/users/" + invitee.id() + "/quota", a).at("/inviter/inviter/userId").asLong());
        JsonNode of = get("/admin/users/" + inviter.id() + "/invites?keyword=" + invitee.name(), a);
        assertEquals(1, of.get("total").asInt());
        assertFalse(of.at("/items/0/registeredAt").asText().isEmpty());
        assertEquals(1, get("/admin/invites?keyword=" + inviter.name(), a).get("total").asInt());
        assertEquals(0, get("/admin/quotas?keyword=%25%25zz", a).get("total").asInt());
    }
}

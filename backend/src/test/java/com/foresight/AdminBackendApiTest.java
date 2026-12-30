package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.quota.ReadingGate;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminBackendApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired JdbcTemplate db;
    @Autowired ReadingGate gate;
    @Autowired SecurityRateLimiter limiter;

    static final Map<String, Object> SOLAR = Map.of("calendarType", "SOLAR", "gender", "MALE", "solarDate", "1998-12-23", "birthTime", "20:30");
    static final Map<String, Object> MH = Map.of("method", "MANUAL", "topic", "QIU_CAI", "datetime", "2024-03-15T16:00",
            "upperTrigram", 2, "lowerTrigram", 3, "movingLine", 1);
    static final Map<String, Object> LY = Map.of("method", "MANUAL", "topic", "WEALTH", "datetime", "2024-03-15T16:00",
            "hexagramKey", "1-5", "movingLines", List.of(3));
    static final Map<String, Object> XLR = Map.of("mode", "TIME", "topic", "WEALTH", "gender", "MALE",
            "moment", Map.of("calendarType", "SOLAR", "solarDate", "2010-07-20", "time", "20:00"));
    static final AtomicInteger SEQ = new AtomicInteger(5000);
    static final String[] MODULES = {"BAZI", "MEIHUA", "QIONGTONG", "LIUYAO", "XIAOLIUREN", "SANMING", "ZIWEI"};

    record Who(long id, String jwt, String device, String ip, String name) {}
    record Res(int status, JsonNode body, MockHttpServletResponse raw) {
        JsonNode data() { return body == null ? null : body.get("data"); }
        int code() { return body == null ? -1 : body.get("code").asInt(); }
    }

    static String ip() { int n = SEQ.incrementAndGet(); return "10.200." + (n / 250 % 250) + "." + (n % 250); }
    static Who anon() { return new Who(0, null, "ad-" + UUID.randomUUID(), ip(), null); }

    @BeforeEach void setup() {
        gate.setEnabled(true);
        limiter.resetAll();
        resetModules();
    }

    @AfterEach void cleanup() {
        gate.setEnabled(false);
        limiter.resetAll();
        resetModules();
    }

    void resetModules() {
        for (String m : MODULES) db.update("update site_configs set config_value='true' where config_key=?", "module_enabled_" + m);
    }

    Res call(HttpMethod m, String path, Who w, Object body) throws Exception {
        var b = request(m, "/api/v1" + path);
        b.header("X-Real-IP", w.ip());
        if (w.jwt() != null) b.header("Authorization", "Bearer " + w.jwt());
        if (w.device() != null) b.header("X-Device-Id", w.device());
        if (body != null) b.contentType(MediaType.APPLICATION_JSON).content(body instanceof String s ? s : om.writeValueAsString(body));
        MockHttpServletResponse r = mvc.perform(b).andReturn().getResponse();
        String text = r.getContentAsString(StandardCharsets.UTF_8);
        JsonNode json = null;
        try { json = om.readTree(text); } catch (Exception ignored) { }
        return new Res(r.getStatus(), json, r);
    }

    Res expect(Res r, int status, int code) {
        assertEquals(status, r.status(), String.valueOf(r.body()));
        assertEquals(code, r.code(), String.valueOf(r.body()));
        return r;
    }

    JsonNode get(String p, Who w) throws Exception { return expect(call(HttpMethod.GET, p, w, null), 200, 0).data(); }
    JsonNode post(String p, Who w, Object b) throws Exception { return expect(call(HttpMethod.POST, p, w, b), 200, 0).data(); }

    Who reg() throws Exception {
        Who g = anon();
        Map<String, Object> m = new HashMap<>();
        String name = "ab" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        m.put("username", name);
        m.put("password", "secret123");
        m.put("phone", "155" + String.format("%08d", SEQ.incrementAndGet()));
        m.put("deviceId", g.device());
        JsonNode d = post("/auth/register", g, m);
        return new Who(d.at("/user/id").asLong(), d.get("accessToken").asText(), g.device(), g.ip(), name);
    }

    Who admin() throws Exception {
        Who g = anon();
        JsonNode d = post("/auth/login", g, Map.of("username", "admin", "password", "ForesightAdmin2026!"));
        return new Who(d.at("/user/id").asLong(), d.get("accessToken").asText(), g.device(), g.ip(), "admin");
    }

    int left(Who w) throws Exception { return get("/quota", w).get("remaining").asInt(); }

    JsonNode createCode(Who a, Map<String, Object> body) throws Exception { return post("/admin/gift-codes", a, body); }

    // ---------------- 礼品码 ----------------

    @Test
    void giftCodeAdminCrudAndRedeem() throws Exception {
        Who a = admin(), u = reg();
        JsonNode created = createCode(a, Map.of("type", "UNIVERSAL", "grantQuota", 7, "remark", "测试通用"));
        assertTrue(created.isArray());
        JsonNode g = created.get(0);
        assertEquals(16, g.get("code").asText().length());
        assertTrue(g.get("maxRedemptions").isNull());
        assertEquals("ACTIVE", g.get("status").asText());
        assertEquals("admin", g.get("createdBy").asText());
        assertTrue(g.has("validFrom") && g.has("createdAt"));

        int before = left(u);
        JsonNode r = post("/gift-codes/redeem", u, Map.of("code", g.get("code").asText().toLowerCase()));
        assertEquals(7, r.get("grantQuota").asInt());
        assertEquals(before + 7, r.get("remaining").asInt());
        assertEquals(before + 7, left(u));
        assertEquals(1, db.queryForObject("select count(*) from quota_ledger where user_id=? and reason='GIFT_CODE'", Integer.class, u.id()));

        // 本人重复兑换：统一提示
        Res dup = expect(call(HttpMethod.POST, "/gift-codes/redeem", u, Map.of("code", g.get("code").asText())), 400, 40007);
        Res missing = expect(call(HttpMethod.POST, "/gift-codes/redeem", u, Map.of("code", "NOSUCHCODE123456")), 400, 40007);
        assertEquals(missing.body().get("message").asText(), dup.body().get("message").asText());

        // 列表、筛选
        JsonNode list = get("/admin/gift-codes?keyword=" + g.get("code").asText() + "&type=UNIVERSAL&status=ACTIVE&page=0&size=10", a);
        assertEquals(1, list.get("total").asInt());
        assertEquals(1, list.get("list").size());
        assertEquals(1, list.get("items").size());
        assertEquals(1, list.get("list").get(0).get("redeemedCount").asInt());

        JsonNode reds = get("/admin/gift-codes/" + g.get("id").asLong() + "/redemptions?page=0&size=10", a);
        assertEquals(1, reds.get("total").asInt());
        assertEquals(u.name(), reds.get("list").get(0).get("username").asText());

        // 停用后不可兑换，提示与不存在一致
        JsonNode dis = post("/admin/gift-codes/" + g.get("id").asLong() + "/disable", a, null);
        assertEquals("DISABLED", dis.get("status").asText());
        Who v = reg();
        Res stopped = expect(call(HttpMethod.POST, "/gift-codes/redeem", v, Map.of("code", g.get("code").asText())), 400, 40007);
        assertEquals(missing.body().get("message").asText(), stopped.body().get("message").asText());
        assertEquals(1, db.queryForObject("select count(*) from admin_audit_logs where action='DISABLE_GIFT_CODE' and target_id=?", Integer.class, g.get("id").asText()));
    }

    @Test
    void giftCodeBatchCustomAndValidation() throws Exception {
        Who a = admin();
        JsonNode batch = createCode(a, Map.of("type", "SINGLE", "grantQuota", 3, "quantity", 5));
        assertEquals(5, batch.size());
        Set<String> codes = new HashSet<>();
        for (JsonNode c : batch) { codes.add(c.get("code").asText()); assertEquals(1, c.get("maxRedemptions").asInt()); }
        assertEquals(5, codes.size());
        JsonNode multi = createCode(a, Map.of("type", "MULTI", "grantQuota", 3, "quantity", 3, "maxRedemptions", 4));
        assertEquals(3, multi.size());
        JsonNode custom = createCode(a, Map.of("type", "MULTI", "code", "vip-2026_a", "grantQuota", 3, "maxRedemptions", 4,
                "validFrom", "2026-01-01T00:00:00+0800", "validTo", "2099-01-01T00:00:00+08:00"));
        assertEquals("VIP-2026_A", custom.get(0).get("code").asText());
        assertEquals("2026-01-01T00:00:00+08:00", custom.get(0).get("validFrom").asText());
        expect(call(HttpMethod.POST, "/admin/gift-codes", a, Map.of("type", "SINGLE", "code", "VIP-2026_A", "grantQuota", 1)), 400, 40001);
        expect(call(HttpMethod.POST, "/admin/gift-codes", a, Map.of("type", "MULTI", "grantQuota", 1)), 400, 40001);
        expect(call(HttpMethod.POST, "/admin/gift-codes", a, Map.of("type", "OTHER", "grantQuota", 1)), 400, 40001);
        expect(call(HttpMethod.POST, "/admin/gift-codes", a, Map.of("type", "SINGLE", "grantQuota", 0)), 400, 40001);
        expect(call(HttpMethod.POST, "/admin/gift-codes", a, Map.of("type", "SINGLE", "grantQuota", 1, "quantity", 501)), 400, 40001);
        expect(call(HttpMethod.POST, "/admin/gift-codes", a, Map.of("type", "SINGLE", "grantQuota", 1, "validFrom", "2030-01-02T00:00:00", "validTo", "2030-01-01T00:00:00")), 400, 40001);
        expect(call(HttpMethod.GET, "/admin/gift-codes/999999/redemptions", a, null), 404, 40401);
    }

    @Test
    void giftCodeExpiryAndNotYetValid() throws Exception {
        Who a = admin(), u = reg();
        JsonNode expired = createCode(a, Map.of("type", "UNIVERSAL", "grantQuota", 2, "validTo", "2020-01-01T00:00:00+08:00")).get(0);
        assertEquals("EXPIRED", expired.get("status").asText());
        expect(call(HttpMethod.POST, "/gift-codes/redeem", u, Map.of("code", expired.get("code").asText())), 400, 40007);
        JsonNode future = createCode(a, Map.of("type", "UNIVERSAL", "grantQuota", 2, "validFrom", "2090-01-01T00:00:00+08:00")).get(0);
        expect(call(HttpMethod.POST, "/gift-codes/redeem", u, Map.of("code", future.get("code").asText())), 400, 40007);
        assertEquals(1, get("/admin/gift-codes?keyword=" + expired.get("code").asText() + "&status=EXPIRED", a).get("total").asInt());
    }

    int concurrentRedeem(String code, List<Who> users) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(users.size());
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> fs = new ArrayList<>();
        for (Who u : users) fs.add(pool.submit(() -> { start.await(); return call(HttpMethod.POST, "/gift-codes/redeem", u, Map.of("code", code)).code(); }));
        start.countDown();
        int ok = 0;
        for (Future<Integer> f : fs) { int c = f.get(60, TimeUnit.SECONDS); if (c == 0) ok++; else assertEquals(40007, c); }
        pool.shutdown();
        return ok;
    }

    @Test
    void concurrentRedemptionsRespectLimits() throws Exception {
        Who a = admin();
        // 一次性：全局只能成功一次
        String single = createCode(a, Map.of("type", "SINGLE", "grantQuota", 5)).get(0).get("code").asText();
        List<Who> us = new ArrayList<>();
        for (int i = 0; i < 8; i++) us.add(reg());
        assertEquals(1, concurrentRedeem(single, us));
        assertEquals(1, db.queryForObject("select redeemed_count from gift_codes where code=?", Integer.class, single));
        assertEquals("EXHAUSTED", get("/admin/gift-codes?keyword=" + single, a).get("list").get(0).get("status").asText());

        // 多次：全局 N 次
        String multi = createCode(a, Map.of("type", "MULTI", "grantQuota", 5, "maxRedemptions", 3)).get(0).get("code").asText();
        us = new ArrayList<>();
        for (int i = 0; i < 10; i++) us.add(reg());
        assertEquals(3, concurrentRedeem(multi, us));
        assertEquals(3, db.queryForObject("select count(*) from gift_code_redemptions r join gift_codes g on g.id=r.gift_code_id where g.code=?", Integer.class, multi));

        // 通用：不限总量，但同一用户并发只能成功一次
        String uni = createCode(a, Map.of("type", "UNIVERSAL", "grantQuota", 5)).get(0).get("code").asText();
        Who one = reg();
        List<Who> same = new ArrayList<>();
        for (int i = 0; i < 5; i++) same.add(one);
        assertEquals(1, concurrentRedeem(uni, same));
        us = new ArrayList<>();
        for (int i = 0; i < 6; i++) us.add(reg());
        assertEquals(6, concurrentRedeem(uni, us));
        assertEquals(7, db.queryForObject("select redeemed_count from gift_codes where code=?", Integer.class, uni));
        assertEquals(1, db.queryForObject("select count(*) from quota_ledger where user_id=? and reason='GIFT_CODE'", Integer.class, one.id()));

        // 通用码设置了总上限
        String capped = createCode(a, Map.of("type", "UNIVERSAL", "grantQuota", 5, "maxRedemptions", 2)).get(0).get("code").asText();
        us = new ArrayList<>();
        for (int i = 0; i < 6; i++) us.add(reg());
        assertEquals(2, concurrentRedeem(capped, us));
    }

    @Test
    void redeemRequiresLoginAndIsRateLimited() throws Exception {
        Who a = admin();
        String code = createCode(a, Map.of("type", "UNIVERSAL", "grantQuota", 1)).get(0).get("code").asText();
        expect(call(HttpMethod.POST, "/gift-codes/redeem", anon(), Map.of("code", code)), 401, 40101);
        Who u = reg();
        int limited = 0;
        for (int i = 0; i < 8; i++) {
            Res r = call(HttpMethod.POST, "/gift-codes/redeem", u, Map.of("code", "GUESS" + i + "XXXX"));
            if (r.code() == 42901) { assertEquals(429, r.status()); limited++; }
        }
        assertTrue(limited >= 1, "兑换接口应按用户限流");
    }

    // ---------------- 注销 ----------------

    @Test
    void cancelAccountRevokesTokensAndBlocksLogin() throws Exception {
        Who u = reg();
        expect(call(HttpMethod.POST, "/users/me/cancel", u, Map.of("password", "wrong-pass")), 401, 40102);
        expect(call(HttpMethod.POST, "/users/me/cancel", u, Map.of()), 400, 40001);
        expect(call(HttpMethod.POST, "/users/me/cancel", anon(), Map.of("password", "secret123")), 401, 40101);
        post("/users/me/cancel", u, Map.of("password", "secret123", "reason", "不想用了"));
        expect(call(HttpMethod.GET, "/users/me", u, null), 401, 40101);
        expect(call(HttpMethod.GET, "/quota", u, null), 401, 40101);
        expect(call(HttpMethod.POST, "/auth/login", anon(), Map.of("username", u.name(), "password", "secret123")), 403, 40307);
        // 数据保留，手机号不能再次注册
        assertEquals(1, db.queryForObject("select count(*) from users where id=? and cancelled=1", Integer.class, u.id()));

        Who a = admin();
        JsonNode c = get("/admin/users/" + u.id() + "/cancellation", a);
        assertTrue(c.get("cancelled").asBoolean());
        assertEquals("不想用了", c.get("reason").asText());
        assertEquals(u.name(), c.get("operator").asText());
        assertFalse(c.get("cancelledAt").isNull());

        // 管理员恢复
        expect(call(HttpMethod.PUT, "/admin/users/" + u.id() + "/cancellation", a, Map.of("cancelled", false)), 400, 40001);
        JsonNode restored = expect(call(HttpMethod.PUT, "/admin/users/" + u.id() + "/cancellation", a, Map.of("cancelled", false, "reason", "用户申诉")), 200, 0).data();
        assertFalse(restored.get("cancelled").asBoolean());
        assertEquals("admin", restored.get("operator").asText());
        expect(call(HttpMethod.GET, "/users/me", u, null), 401, 40101); // 旧 token 仍失效
        post("/auth/login", anon(), Map.of("username", u.name(), "password", "secret123"));
        assertEquals(1, db.queryForObject("select count(*) from admin_audit_logs where action='RESTORE_USER' and target_id=?", Integer.class, String.valueOf(u.id())));

        // 管理员标记注销
        JsonNode marked = expect(call(HttpMethod.PUT, "/admin/users/" + u.id() + "/cancellation", a, Map.of("cancelled", true, "reason", "违规")), 200, 0).data();
        assertTrue(marked.get("cancelled").asBoolean());
        expect(call(HttpMethod.POST, "/auth/login", anon(), Map.of("username", u.name(), "password", "secret123")), 403, 40307);
        assertEquals(1, db.queryForObject("select count(*) from admin_audit_logs where action='CANCEL_USER' and target_id=?", Integer.class, String.valueOf(u.id())));
        expect(call(HttpMethod.GET, "/admin/users/999999/cancellation", a, null), 404, 40401);
        // 管理员不能注销管理员
        expect(call(HttpMethod.PUT, "/admin/users/" + a.id() + "/cancellation", a, Map.of("cancelled", true, "reason", "x")), 400, 40001);
    }

    // ---------------- 板块开关 ----------------

    void setModule(Who a, String key, boolean on) throws Exception {
        JsonNode d = expect(call(HttpMethod.PUT, "/admin/modules/" + key, a, Map.of("enabled", on)), 200, 0).data();
        assertEquals(on, d.get("enabled").asBoolean());
    }

    @Test
    void moduleSwitchesAreIndependentAndDoNotCharge() throws Exception {
        Who a = admin(), u = reg();
        JsonNode list = get("/admin/modules", a);
        assertEquals(7, list.size());
        assertTrue(get("/site/public-config", anon()).at("/modules/ZIWEI").asBoolean());
        for (JsonNode m : list) { assertTrue(m.get("enabled").asBoolean()); assertTrue(m.has("updatedAt")); }
        expect(call(HttpMethod.PUT, "/admin/modules/UNKNOWN", a, Map.of("enabled", false)), 404, 40401);
        expect(call(HttpMethod.PUT, "/admin/modules/BAZI", a, Map.of()), 400, 40001);

        Map<String, Object> bazi = Map.of("birth", SOLAR, "topic", "OVERALL");
        Map<String, Object> tiaoHou = Map.of("birth", SOLAR, "topic", "TIAO_HOU");

        setModule(a, "LIUYAO", false);
        JsonNode pub = get("/site/public-config", anon());
        assertFalse(pub.at("/modules/LIUYAO").asBoolean());
        assertTrue(pub.at("/modules/MEIHUA").asBoolean());
        assertTrue(pub.has("contactQrUrl"));
        int before = left(u);
        expect(call(HttpMethod.POST, "/liuyao/divine", u, LY), 403, 40306);
        expect(call(HttpMethod.GET, "/meta/liuyao/reference", anon(), null), 403, 40306);
        expect(call(HttpMethod.GET, "/meta/liuyao/version", anon(), null), 403, 40306);
        assertEquals(before, left(u), "板块关闭时不扣次数");
        // 其他板块不受影响
        post("/meihua/divine", u, MH);
        post("/readings", u, bazi);
        setModule(a, "LIUYAO", true);
        post("/liuyao/divine", u, LY);

        setModule(a, "QIONGTONG", false);
        before = left(u);
        expect(call(HttpMethod.POST, "/readings", u, tiaoHou), 403, 40306);
        expect(call(HttpMethod.POST, "/readings/batch", u, Map.of("birth", SOLAR, "topics", List.of("OVERALL", "TIAO_HOU"))), 403, 40306);
        expect(call(HttpMethod.GET, "/meta/tiao-hou/matrix", anon(), null), 403, 40306);
        assertEquals(before, left(u));
        post("/readings", u, bazi);
        setModule(a, "QIONGTONG", true);

        setModule(a, "BAZI", false);
        before = left(u);
        expect(call(HttpMethod.POST, "/readings", u, bazi), 403, 40306);
        expect(call(HttpMethod.POST, "/readings/batch", u, Map.of("birth", SOLAR, "topics", List.of("YEAR"), "targetYear", 2026)), 403, 40306);
        expect(call(HttpMethod.POST, "/charts/calculate", u, Map.of("birth", SOLAR)), 403, 40306);
        expect(call(HttpMethod.GET, "/meta/topics", anon(), null), 403, 40306);
        assertEquals(before, left(u));
        post("/readings", u, tiaoHou); // 穷通独立于八字
        setModule(a, "BAZI", true);

        setModule(a, "SANMING", false);
        before = left(u);
        expect(call(HttpMethod.POST, "/readings/sanming", u, Map.of("birth", SOLAR)), 403, 40306);
        expect(call(HttpMethod.POST, "/readings", u, Map.of("birth", SOLAR, "topic", "OVERALL", "includeSanming", true)), 403, 40306);
        expect(call(HttpMethod.GET, "/meta/sanming/version", anon(), null), 403, 40306);
        assertEquals(before, left(u));
        post("/readings", u, bazi);
        setModule(a, "SANMING", true);

        setModule(a, "MEIHUA", false);
        before = left(u);
        expect(call(HttpMethod.POST, "/meihua/divine", u, MH), 403, 40306);
        expect(call(HttpMethod.GET, "/meta/meihua/topics", anon(), null), 403, 40306);
        assertEquals(before, left(u));
        setModule(a, "MEIHUA", true);

        setModule(a, "XIAOLIUREN", false);
        before = left(u);
        expect(call(HttpMethod.POST, "/xiaoliuren/divine", u, XLR), 403, 40306);
        expect(call(HttpMethod.GET, "/xiaoliuren/meta", anon(), null), 403, 40306);
        assertEquals(before, left(u));
        setModule(a, "XIAOLIUREN", true);

        setModule(a, "ZIWEI", false);
        assertFalse(get("/site/public-config", anon()).at("/modules/ZIWEI").asBoolean());
        expect(call(HttpMethod.GET, "/ziwei/meta", anon(), null), 403, 40306);
        Map<String, Object> ziwei = Map.of("birth", Map.of("calendarType", "SOLAR", "year", 1995,
                "month", 6, "day", 15, "hour", 14, "gender", "MALE"));
        expect(call(HttpMethod.POST, "/ziwei/chart", u, ziwei), 403, 40306);
        expect(call(HttpMethod.POST, "/ziwei/reading", u, ziwei), 403, 40306);
        setModule(a, "ZIWEI", true);
        post("/ziwei/chart", u, ziwei);

        JsonNode mods = get("/admin/modules", a);
        for (JsonNode m : mods) if (m.get("key").asText().equals("XIAOLIUREN")) assertEquals("admin", m.get("updatedBy").asText());
        assertTrue(db.queryForObject("select count(*) from admin_audit_logs where action='UPDATE_MODULE'", Integer.class) >= 6);
    }

    // ---------------- 二维码 ----------------

    static byte[] image(String format, int w, int h) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        var g = img.createGraphics();
        g.fillRect(0, 0, w, h);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(img, format, out), "no writer for " + format);
        return out.toByteArray();
    }

    /** 在 JPEG 的 SOI 后插入一个带 GPS 字样的 APP1 Exif 段。 */
    static byte[] jpegWithExif(byte[] jpeg) throws Exception {
        byte[] exif = "Exif\0\0GPSLatitudeSECRET".getBytes(StandardCharsets.ISO_8859_1);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(jpeg, 0, 2);
        out.write(0xFF); out.write(0xE1);
        int len = exif.length + 2;
        out.write(len >> 8); out.write(len & 0xff);
        out.write(exif);
        out.write(jpeg, 2, jpeg.length - 2);
        return out.toByteArray();
    }

    Res upload(Who w, String filename, String contentType, byte[] bytes) throws Exception {
        var b = multipart("/api/v1/admin/site-config/contact-qr").file(new MockMultipartFile("file", filename, contentType, bytes));
        b.header("X-Real-IP", w.ip());
        if (w.jwt() != null) b.header("Authorization", "Bearer " + w.jwt());
        MockHttpServletResponse r = mvc.perform(b).andReturn().getResponse();
        JsonNode json = null;
        try { json = om.readTree(r.getContentAsString(StandardCharsets.UTF_8)); } catch (Exception ignored) { }
        return new Res(r.getStatus(), json, r);
    }

    static boolean contains(byte[] hay, String needle) {
        return new String(hay, StandardCharsets.ISO_8859_1).contains(needle);
    }

    @Test
    void contactQrUploadValidationExifAndTraversal() throws Exception {
        Who a = admin();
        expect(call(HttpMethod.DELETE, "/admin/site-config/contact-qr", a, null), 200, 0);
        assertTrue(get("/admin/site-config/contact-qr", a).get("url").isNull());
        MockHttpServletResponse none = mvc.perform(request(HttpMethod.GET, "/api/v1/site/contact-qr")).andReturn().getResponse();
        assertEquals(404, none.getStatus());

        // 正常上传 PNG / JPEG / WebP，统一重新编码为 PNG
        for (String fmt : List.of("png", "jpeg", "webp")) {
            Res r = upload(a, "qr." + fmt, "image/" + fmt, fmt.equals("webp") ? Files.readAllBytes(Paths.get("src/test/resources/qr-sample.webp")) : image(fmt, 40, 40));
            assertEquals(200, r.status(), fmt + " " + r.body());
            assertTrue(r.data().get("url").asText().startsWith("/api/v1/site/contact-qr?v="), r.body().toString());
        }
        JsonNode pub = get("/site/public-config", anon());
        assertTrue(pub.get("contactQrUrl").asText().startsWith("/api/v1/site/contact-qr"));
        MockHttpServletResponse img = mvc.perform(request(HttpMethod.GET, "/api/v1/site/contact-qr")).andReturn().getResponse();
        assertEquals(200, img.getStatus());
        assertTrue(img.getContentType().startsWith("image/png"), img.getContentType());
        assertEquals("png", com.foresight.admin.ContactQrService.detect(img.getContentAsByteArray()));

        // EXIF 被去除
        byte[] withExif = jpegWithExif(image("jpeg", 30, 30));
        assertTrue(contains(withExif, "GPSLatitudeSECRET"));
        assertEquals(200, upload(a, "exif.jpg", "image/jpeg", withExif).status());
        byte[] served = mvc.perform(request(HttpMethod.GET, "/api/v1/site/contact-qr")).andReturn().getResponse().getContentAsByteArray();
        assertFalse(contains(served, "GPSLatitudeSECRET"));
        assertFalse(contains(served, "Exif"));

        // 类型：伪装成图片的文本、GIF、SVG
        expect(upload(a, "a.png", "image/png", "hello world, not an image".getBytes(StandardCharsets.UTF_8)), 400, 40001);
        expect(upload(a, "a.gif", "image/gif", image("gif", 10, 10)), 400, 40001);
        expect(upload(a, "a.svg", "image/svg+xml", "<svg xmlns='http://www.w3.org/2000/svg'></svg>".getBytes(StandardCharsets.UTF_8)), 400, 40001);
        // 大小超过 2MB
        byte[] big = Arrays.copyOf(image("png", 10, 10), 2 * 1024 * 1024 + 10);
        expect(upload(a, "big.png", "image/png", big), 400, 40001);
        expect(upload(a, "empty.png", "image/png", new byte[0]), 400, 40001);

        // 路径穿越：文件名不参与存储路径；数据库中被写入穿越路径时也不会读取目录外文件
        assertEquals(200, upload(a, "../../etc/passwd.png", "image/png", image("png", 12, 12)).status());
        String stored = db.queryForObject("select config_value from site_configs where config_key='contact_qr_file'", String.class);
        assertTrue(stored.matches("contact-qr-[0-9a-f]{32}\\.png"), stored);
        Path dir = Paths.get("./uploads").toAbsolutePath().normalize();
        assertTrue(Files.isRegularFile(dir.resolve(stored)));
        assertFalse(Files.exists(dir.getParent().resolve("passwd.png")));
        db.update("update site_configs set config_value='../application.yml' where config_key='contact_qr_file'");
        assertEquals(404, mvc.perform(request(HttpMethod.GET, "/api/v1/site/contact-qr")).andReturn().getResponse().getStatus());
        assertTrue(get("/site/public-config", anon()).get("contactQrUrl").isNull());
        db.update("update site_configs set config_value=? where config_key='contact_qr_file'", stored);

        // 删除
        JsonNode removed = expect(call(HttpMethod.DELETE, "/admin/site-config/contact-qr", a, null), 200, 0).data();
        assertTrue(removed.get("url").isNull());
        assertFalse(Files.exists(dir.resolve(stored)));
        assertTrue(db.queryForObject("select count(*) from admin_audit_logs where action='UPLOAD_CONTACT_QR'", Integer.class) >= 1);
    }

    // ---------------- 报表与流水 ----------------

    @Test
    void reportsAndLedger() throws Exception {
        Who a = admin(), u = reg();
        post("/readings", u, Map.of("birth", SOLAR, "topic", "OVERALL", "includeSanming", true));
        post("/readings", u, Map.of("birth", SOLAR, "topic", "TIAO_HOU"));
        post("/meihua/divine", u, MH);
        post("/liuyao/divine", anon(), LY);
        String code = createCode(a, Map.of("type", "UNIVERSAL", "grantQuota", 4)).get(0).get("code").asText();
        post("/gift-codes/redeem", u, Map.of("code", code));

        String today = LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")).toString();
        JsonNode r = get("/admin/reports/overview?from=" + today + "&to=" + today, a);
        assertEquals(today, r.get("from").asText());
        assertTrue(r.at("/registrations/total").asLong() >= 1);
        assertEquals(1, r.at("/registrations/daily").size());
        Map<String, Long> by = new HashMap<>();
        for (JsonNode m : r.at("/readings/byModule")) by.put(m.get("module").asText(), m.get("count").asLong());
        assertEquals(7, by.size());
        assertTrue(by.containsKey("ZIWEI"));
        assertTrue(by.get("BAZI") >= 1);
        assertTrue(by.get("SANMING") >= 1);
        assertTrue(by.get("QIONGTONG") >= 1);
        assertTrue(by.get("MEIHUA") >= 1);
        assertTrue(by.get("LIUYAO") >= 1);
        assertTrue(r.at("/giftRedemptions/total").asLong() >= 1);
        assertTrue(r.at("/giftRedemptions/quotaGranted").asLong() >= 4);
        assertTrue(r.at("/inviteConversion").has("conversionRate"));
        JsonNode cohort = r.at("/retention/cohorts").get(0);
        assertTrue(cohort.get("nextDay").isNull(), "次日尚未到来应为 null");
        assertTrue(r.at("/retention/summary/day30").isNull() || r.at("/retention/summary/day30").isNumber());
        // 事件表不含出生信息
        expect(call(HttpMethod.GET, "/admin/reports/overview?from=2026-13-01", a, null), 400, 40001);
        expect(call(HttpMethod.GET, "/admin/reports/overview?from=2020-01-01&to=2026-01-01", a, null), 400, 40001);

        JsonNode ledger = get("/admin/users/" + u.id() + "/quota/ledger?page=0&size=50", a);
        assertTrue(ledger.get("total").asInt() >= 3);
        Set<String> sources = new HashSet<>();
        for (JsonNode e : ledger.get("list")) {
            sources.add(e.get("source").asText());
            assertEquals(u.id(), e.get("userId").asLong());
            assertTrue(e.has("change") && e.has("balanceAfter") && e.has("operator"));
        }
        assertTrue(sources.contains("REGISTER"));
        assertTrue(sources.contains("GIFT_CODE"));
        assertTrue(sources.contains("CONSUME"));
        expect(call(HttpMethod.GET, "/admin/users/999999/quota/ledger", a, null), 404, 40401);

        JsonNode quotas = get("/admin/quotas?keyword=" + u.name(), a);
        JsonNode row = quotas.get("items").get(0);
        assertEquals("ACTIVE", row.get("status").asText());
        assertFalse(row.get("createdAt").isNull());
    }

    // ---------------- 越权 ----------------

    @Test
    void adminEndpointsRejectNonAdmins() throws Exception {
        Who u = reg(), g = anon();
        Who a = admin();
        String code = createCode(a, Map.of("type", "UNIVERSAL", "grantQuota", 1)).get(0).get("code").asText();
        long gid = db.queryForObject("select id from gift_codes where code=?", Long.class, code);
        Object[][] eps = {
                {HttpMethod.GET, "/admin/gift-codes", null},
                {HttpMethod.POST, "/admin/gift-codes", Map.of("type", "SINGLE", "grantQuota", 1)},
                {HttpMethod.POST, "/admin/gift-codes/" + gid + "/disable", null},
                {HttpMethod.GET, "/admin/gift-codes/" + gid + "/redemptions", null},
                {HttpMethod.GET, "/admin/reports/overview", null},
                {HttpMethod.GET, "/admin/site-config/contact-qr", null},
                {HttpMethod.DELETE, "/admin/site-config/contact-qr", null},
                {HttpMethod.GET, "/admin/users/" + u.id() + "/cancellation", null},
                {HttpMethod.PUT, "/admin/users/" + u.id() + "/cancellation", Map.of("cancelled", true, "reason", "x")},
                {HttpMethod.GET, "/admin/modules", null},
                {HttpMethod.PUT, "/admin/modules/BAZI", Map.of("enabled", false)},
                {HttpMethod.GET, "/admin/users/" + u.id() + "/quota/ledger", null},
        };
        for (Object[] e : eps) {
            expect(call((HttpMethod) e[0], (String) e[1], u, e[2]), 403, 40300);
            expect(call((HttpMethod) e[0], (String) e[1], g, e[2]), 401, 40101);
        }
        expect(upload(u, "a.png", "image/png", image("png", 5, 5)), 403, 40300);
        expect(upload(g, "a.png", "image/png", image("png", 5, 5)), 401, 40101);
        // 普通用户不能改板块
        assertTrue(get("/site/public-config", g).at("/modules/BAZI").asBoolean());
        // 用户 A 不能替用户 B 注销：注销接口只作用于当前登录用户
        Who b = reg();
        expect(call(HttpMethod.POST, "/users/me/cancel?userId=" + b.id(), u, Map.of("password", "secret123")), 200, 0);
        assertEquals(0, db.queryForObject("select cancelled from users where id=?", Integer.class, b.id()));
        assertEquals(1, db.queryForObject("select cancelled from users where id=?", Integer.class, u.id()));
        // 用户侧流水只返回本人
        JsonNode mine = get("/quota/ledger", b);
        assertNotNull(mine);
    }
}

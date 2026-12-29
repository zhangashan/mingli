package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.security.SecurityRateLimiter;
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

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FeedbackApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired JdbcTemplate db;
    @Autowired SecurityRateLimiter limiter;

    static final AtomicInteger SEQ = new AtomicInteger(8000);

    record Who(long id, String jwt, String guest, String device, String ip) {
        Who withDevice(String d) { return new Who(id, jwt, guest, d, ip); }
        Who withIp(String i) { return new Who(id, jwt, guest, device, i); }
    }
    record Res(int status, JsonNode body) {
        JsonNode data() { return body.get("data"); }
        int code() { return body.get("code").asInt(); }
    }

    static String ip() { int n = SEQ.incrementAndGet(); return "10.88." + (n / 250 % 250) + "." + (n % 250); }
    static String dev() { return "fb-" + UUID.randomUUID(); }

    @BeforeEach void setup() { limiter.resetAll(); }

    Res call(HttpMethod m, String path, Who w, Object body) throws Exception {
        var b = request(m, "/api/v1" + path);
        b.header("X-Real-IP", w == null ? ip() : w.ip());
        if (w != null && w.jwt() != null) b.header("Authorization", "Bearer " + w.jwt());
        if (w != null && w.guest() != null) b.header("X-Guest-Token", w.guest());
        if (w != null && w.device() != null) b.header("X-Device-Id", w.device());
        if (body != null) b.contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body));
        MockHttpServletResponse r = mvc.perform(b).andReturn().getResponse();
        String s = r.getContentAsString(StandardCharsets.UTF_8);
        return new Res(r.getStatus(), s.isBlank() ? om.createObjectNode() : om.readTree(s));
    }

    Who guest() throws Exception {
        Who g = new Who(0, null, null, dev(), ip());
        var r = call(HttpMethod.POST, "/guest/session", g, null);
        return new Who(0, null, r.data().get("guestToken").asText(), g.device(), g.ip());
    }

    Who reg() throws Exception {
        Who g = guest();
        Map<String, Object> m = new HashMap<>();
        m.put("username", "f" + UUID.randomUUID().toString().replace("-", "").substring(0, 12));
        m.put("password", "secret123");
        m.put("phone", "165" + String.format("%08d", SEQ.incrementAndGet()));
        m.put("deviceId", g.device());
        JsonNode d = call(HttpMethod.POST, "/auth/register", g, m).data();
        return new Who(d.at("/user/id").asLong(), d.get("accessToken").asText(), null, g.device(), g.ip());
    }

    Who admin() throws Exception {
        Who g = new Who(0, null, null, dev(), ip());
        JsonNode d = call(HttpMethod.POST, "/auth/login", g, Map.of("username", "admin", "password", "ForesightAdmin2026!")).data();
        return new Who(d.at("/user/id").asLong(), d.get("accessToken").asText(), null, g.device(), g.ip());
    }

    static Map<String, Object> fb(String content) {
        Map<String, Object> m = new HashMap<>();
        m.put("type", "SUGGESTION");
        m.put("content", content);
        return m;
    }

    @Test
    void submitValidation() throws Exception {
        Who g = guest();
        Res ok = call(HttpMethod.POST, "/feedback", g, fb("希望增加节气提醒"));
        assertEquals(200, ok.status(), ok.body().toString());
        assertEquals("NEW", ok.data().get("status").asText());

        assertEquals(400, call(HttpMethod.POST, "/feedback", g, fb("   ")).status());
        assertEquals(400, call(HttpMethod.POST, "/feedback", g, fb("字".repeat(1001))).status());
        assertEquals(200, call(HttpMethod.POST, "/feedback", guest(), fb("😀".repeat(1000))).status(), "按码点计数，emoji 算一个字");
        assertEquals(400, call(HttpMethod.POST, "/feedback", guest(), fb("😀".repeat(1001))).status());
        assertEquals(400, call(HttpMethod.POST, "/feedback", g, Map.of("type", "OTHER_X", "content", "x")).status());
        assertEquals(400, call(HttpMethod.POST, "/feedback", g, Map.of("content", "缺少类型")).status());

        for (String bad : List.of("含\u0000控制符", "零宽\u200B字符", "方向\u202E控制", "隔离\u2066符", "BOM\uFEFF", "软连字\u00AD")) {
            Res r = call(HttpMethod.POST, "/feedback", guest(), fb(bad));
            assertEquals(400, r.status(), bad + " -> " + r.body());
        }
        assertEquals(200, call(HttpMethod.POST, "/feedback", guest(), fb("允许换行\n和第二行\t制表")).status());

        Map<String, Object> c = fb("联系方式过长");
        c.put("contact", "a".repeat(101));
        assertEquals(400, call(HttpMethod.POST, "/feedback", guest(), c).status());
        c.put("contact", "wx\u200Bid");
        assertEquals(400, call(HttpMethod.POST, "/feedback", guest(), c).status());
        c.put("contact", "wx_12345");
        assertEquals(200, call(HttpMethod.POST, "/feedback", guest(), c).status());

        Map<String, Object> xss = fb("<script>alert(1)</script>");
        assertEquals(200, call(HttpMethod.POST, "/feedback", guest(), xss).status(), "HTML 作为纯文本保存");
    }

    @Test
    void dailyLimitPerUserDeviceAndIp() throws Exception {
        Who u = reg();
        for (int i = 0; i < 5; i++) {
            Who w = u.withDevice(dev()).withIp(ip());
            assertEquals(200, call(HttpMethod.POST, "/feedback", w, fb("用户第" + i + "条")).status());
        }
        Res sixth = call(HttpMethod.POST, "/feedback", u.withDevice(dev()).withIp(ip()), fb("第六条"));
        assertEquals(429, sixth.status());
        assertEquals(42902, sixth.code());

        String d = dev();
        for (int i = 0; i < 5; i++) assertEquals(200, call(HttpMethod.POST, "/feedback", guest().withDevice(d), fb("设备" + i)).status());
        assertEquals(429, call(HttpMethod.POST, "/feedback", guest().withDevice(d), fb("设备第6条")).status());

        String sameIp = ip();
        for (int i = 0; i < 5; i++) assertEquals(200, call(HttpMethod.POST, "/feedback", guest().withIp(sameIp), fb("IP" + i)).status());
        assertEquals(429, call(HttpMethod.POST, "/feedback", guest().withIp(sameIp), fb("IP第6条")).status());
    }

    @Test
    void globalDailyLimit() throws Exception {
        int before = db.queryForObject("select count(*) from feedback where created_at >= ?", Integer.class,
                java.time.LocalDate.now(com.foresight.quota.QuotaService.ZONE).atStartOfDay());
        for (int i = before; i < 2000; i++) {
            db.update("insert into feedback (type, content, status, created_at) values ('OTHER', 'seed', 'NEW', now())");
        }
        Res r = call(HttpMethod.POST, "/feedback", guest(), fb("全站上限"));
        assertEquals(429, r.status());
        assertEquals(42902, r.code());
        db.update("delete from feedback where content = 'seed'");
    }

    @Test
    void mineOnlyShowsOwnFeedbackWithoutAdminNote() throws Exception {
        Who a = reg(), b = reg();
        long id = call(HttpMethod.POST, "/feedback", a, fb("A 的留言")).data().get("id").asLong();
        call(HttpMethod.POST, "/feedback", b, fb("B 的留言"));
        Who adm = admin();
        assertEquals(200, call(HttpMethod.PUT, "/admin/feedback/" + id, adm, Map.of("status", "HANDLED", "adminNote", "内部备注不可见")).status());

        JsonNode mine = call(HttpMethod.GET, "/feedback/mine", a, null).data();
        assertEquals(1, mine.size());
        assertEquals("A 的留言", mine.get(0).get("content").asText());
        assertEquals("HANDLED", mine.get(0).get("status").asText());
        assertFalse(mine.get(0).has("adminNote"), "我的留言不返回 admin_note");
        assertFalse(mine.toString().contains("内部备注"));

        JsonNode other = call(HttpMethod.GET, "/feedback/mine", b, null).data();
        assertEquals(1, other.size());
        assertEquals("B 的留言", other.get(0).get("content").asText());

        assertEquals(401, call(HttpMethod.GET, "/feedback/mine", guest(), null).status());
    }

    @Test
    void adminEndpointsRequireAdminAndUpdateIsAudited() throws Exception {
        Who u = reg(), g = guest(), adm = admin();
        long id = call(HttpMethod.POST, "/feedback", g, fb("guest-feedback-kw-unique")).data().get("id").asLong();

        for (Who w : List.of(u, g)) {
            int denied = w == u ? 403 : 401;
            assertEquals(denied, call(HttpMethod.GET, "/admin/feedback", w, null).status());
            assertEquals(denied, call(HttpMethod.GET, "/admin/feedback/" + id, w, null).status());
            assertEquals(denied, call(HttpMethod.PUT, "/admin/feedback/" + id, w, Map.of("status", "HANDLED")).status());
        }
        Who anon = new Who(0, null, null, dev(), ip());
        assertEquals(401, call(HttpMethod.GET, "/admin/feedback", anon, null).status());

        Res lr = call(HttpMethod.GET, "/admin/feedback?keyword=" + "guest-feedback-kw-unique", adm, null);
        JsonNode list = lr.data();
        assertEquals(1, list.get("total").asInt(), lr.status() + " " + lr.body());
        assertEquals(0, list.get("page").asInt());
        String submitter = list.get("list").get(0).get("submitter").asText();
        assertTrue(submitter.startsWith("游客"), submitter);
        assertTrue(submitter.contains("***"), "设备号应脱敏：" + submitter);
        assertFalse(submitter.contains(g.device()), "不应显示完整设备号");

        assertEquals(1, call(HttpMethod.GET, "/admin/feedback?status=NEW&type=SUGGESTION&size=100", adm, null).data().get("list").size() > 0 ? 1 : 0);
        assertEquals(400, call(HttpMethod.GET, "/admin/feedback?status=BAD", adm, null).status());

        JsonNode up = call(HttpMethod.PUT, "/admin/feedback/" + id, adm, Map.of("status", "HANDLED", "adminNote", "已修复")).data();
        assertEquals("HANDLED", up.get("status").asText());
        assertEquals("已修复", up.get("adminNote").asText());
        assertEquals(adm.id(), up.get("handledBy").asLong());
        assertFalse(up.get("handledAt").isNull());
        assertEquals(1, db.queryForObject("select count(*) from admin_audit_logs where action = 'UPDATE_FEEDBACK' and target_id = ?", Integer.class, String.valueOf(id)));

        JsonNode detail = call(HttpMethod.GET, "/admin/feedback/" + id, adm, null).data();
        assertEquals("已修复", detail.get("adminNote").asText());
        assertEquals(404, call(HttpMethod.GET, "/admin/feedback/99999999", adm, null).status());
        assertEquals(400, call(HttpMethod.PUT, "/admin/feedback/" + id, adm, Map.of("status", "DONE")).status());

        JsonNode reopened = call(HttpMethod.PUT, "/admin/feedback/" + id, adm, Map.of("status", "NEW")).data();
        assertEquals("NEW", reopened.get("status").asText());
        assertTrue(reopened.get("handledBy").isNull());
    }
}

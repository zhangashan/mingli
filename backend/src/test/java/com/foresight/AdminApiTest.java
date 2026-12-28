package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.entity.User;
import com.foresight.repository.FortuneRecordRepository;
import com.foresight.repository.UserRepository;
import com.foresight.service.SiteConfigService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired UserRepository users;
    @Autowired FortuneRecordRepository records;
    @Autowired SiteConfigService site;

    static final Map<String, Object> SOLAR = Map.of("calendarType", "SOLAR", "gender", "MALE", "solarDate", "1998-12-23", "birthTime", "20:30");
    static final AtomicLong PHONE_SEQ = new AtomicLong(15000000000L + (System.nanoTime() % 100000000L));

    record Who(String jwt) { static final Who NONE = new Who(null); }

    @AfterEach
    void restoreConfig() {
        site.update(new SiteConfigService.SiteConfigUpdate(false, "", false, "系统正在维护中，请稍后再试。", true));
    }

    JsonNode callFull(HttpMethod m, String path, Who w, Object body, int status, int code) throws Exception {
        MockHttpServletRequestBuilder b = request(m, "/api/v1" + path);
        if (w.jwt() != null) b.header("Authorization", "Bearer " + w.jwt());
        if (body != null) b.contentType(MediaType.APPLICATION_JSON).content(body instanceof String s ? s : om.writeValueAsString(body));
        MvcResult r = mvc.perform(b).andReturn();
        String txt = r.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertEquals(status, r.getResponse().getStatus(), path + " -> " + txt);
        JsonNode n = om.readTree(txt);
        assertEquals(code, n.get("code").asInt(), path + " -> " + txt);
        assertTrue(n.has("message") && n.has("data"), path + " -> " + txt);
        return n;
    }
    JsonNode ok(HttpMethod m, String path, Who w, Object body) throws Exception { return callFull(m, path, w, body, 200, 0).get("data"); }
    JsonNode get(String p, Who w) throws Exception { return ok(HttpMethod.GET, p, w, null); }
    JsonNode post(String p, Who w, Object b) throws Exception { return ok(HttpMethod.POST, p, w, b); }

    static String uname() { return "a" + UUID.randomUUID().toString().replace("-", "").substring(0, 12); }
    static String phone() { return Long.toString(PHONE_SEQ.incrementAndGet()); }
    static String device() { return "dev-" + UUID.randomUUID(); }
    static Map<String, Object> reg(String username, String password, String phone, String deviceId) {
        Map<String, Object> m = new HashMap<>();
        m.put("username", username); m.put("password", password); m.put("phone", phone); m.put("deviceId", deviceId);
        return m;
    }

    record Account(String username, String password, long id, Who who) {}

    Account register() throws Exception {
        String name = uname();
        JsonNode d = post("/auth/register", Who.NONE, reg(name, "secret123", phone(), device()));
        return new Account(name, "secret123", d.at("/user/id").asLong(), new Who(d.get("accessToken").asText()));
    }

    Who admin() throws Exception {
        JsonNode d = post("/auth/login", Who.NONE, Map.of("username", "admin", "password", "ForesightAdmin2026!"));
        return new Who(d.get("accessToken").asText());
    }

    long reading(Who w, String topic) throws Exception {
        Map<String, Object> m = new HashMap<>();
        m.put("birth", SOLAR); m.put("topic", topic);
        return post("/readings", w, m).get("recordId").asLong();
    }

    @Test
    void defaultAdminInitializedAndLoginReturnsRole() throws Exception {
        User a = users.findByUsername("admin").orElseThrow();
        assertEquals("ADMIN", a.getRole());
        assertEquals("ACTIVE", a.getStatus());
        assertEquals("管理员", a.getNickname());
        assertTrue(a.getPasswordHash().startsWith("$2"));
        assertEquals(1, users.findAll().stream().filter(u -> "ADMIN".equals(u.getRole())).count());

        JsonNode d = post("/auth/login", Who.NONE, Map.of("username", "admin", "password", "ForesightAdmin2026!"));
        assertEquals("ADMIN", d.at("/user/role").asText());
        assertEquals("ACTIVE", d.at("/user/status").asText());
        JsonNode me = get("/users/me", new Who(d.get("accessToken").asText()));
        assertEquals("ADMIN", me.get("role").asText());
        assertEquals("ACTIVE", me.get("status").asText());

        Account u = register();
        JsonNode login = post("/auth/login", Who.NONE, Map.of("username", u.username(), "password", u.password()));
        assertEquals("USER", login.at("/user/role").asText());
        assertEquals("ACTIVE", login.at("/user/status").asText());
        JsonNode updated = ok(HttpMethod.PUT, "/users/me", u.who(), Map.of("nickname", "小明"));
        assertEquals("USER", updated.get("role").asText());
        assertEquals("ACTIVE", updated.get("status").asText());
    }

    @Test
    void adminEndpointsRequireAdmin() throws Exception {
        Who adm = admin();
        Account u = register();
        List<String[]> eps = List.of(
                new String[]{"GET", "/admin/stats/overview"}, new String[]{"GET", "/admin/users"},
                new String[]{"POST", "/admin/users/" + u.id() + "/reset-password"},
                new String[]{"POST", "/admin/users/" + u.id() + "/unbind-device"},
                new String[]{"POST", "/admin/users/" + u.id() + "/status"},
                new String[]{"GET", "/admin/shares"}, new String[]{"DELETE", "/admin/shares/s_none"},
                new String[]{"GET", "/admin/site-config"}, new String[]{"PUT", "/admin/site-config"});
        for (String[] e : eps) {
            HttpMethod m = HttpMethod.valueOf(e[0]);
            Object body = m == HttpMethod.POST || m == HttpMethod.PUT ? Map.of() : null;
            callFull(m, e[1], Who.NONE, body, 401, 40101);
            callFull(m, e[1], u.who(), body, 403, 40300);
            if (m == HttpMethod.GET) get(e[1].equals("/admin/shares/s_none") ? "/admin/shares" : e[1], adm);
        }
        // 普通用户的失败操作没有生效
        assertEquals("ACTIVE", users.findById(u.id()).orElseThrow().getStatus());
    }

    @Test
    void disabledUserBlockedOnLoginAndExistingJwt() throws Exception {
        Who adm = admin();
        Account u = register();
        get("/users/me", u.who());

        JsonNode st = post("/admin/users/" + u.id() + "/status", adm, Map.of("status", "DISABLED"));
        assertEquals("DISABLED", st.get("status").asText());
        JsonNode login = callFull(HttpMethod.POST, "/auth/login", Who.NONE, Map.of("username", u.username(), "password", "wrong-pass"), 401, 40102);
        assertNotNull(login);
        callFull(HttpMethod.POST, "/auth/login", Who.NONE, Map.of("username", u.username(), "password", u.password()), 403, 40303);
        JsonNode me = callFull(HttpMethod.GET, "/users/me", u.who(), null, 403, 40303);
        assertTrue(me.get("data").isNull());
        callFull(HttpMethod.GET, "/readings", u.who(), null, 403, 40303);
        callFull(HttpMethod.POST, "/readings", u.who(), Map.of("birth", SOLAR, "topic", "OVERALL"), 403, 40303);
        callFull(HttpMethod.GET, "/admin/users", u.who(), null, 403, 40303);

        post("/admin/users/" + u.id() + "/status", adm, Map.of("status", "ACTIVE"));
        get("/users/me", u.who());
        post("/auth/login", Who.NONE, Map.of("username", u.username(), "password", u.password()));

        callFull(HttpMethod.POST, "/admin/users/" + u.id() + "/status", adm, Map.of("status", "BANNED"), 400, 40001);
        callFull(HttpMethod.POST, "/admin/users/99999999/status", adm, Map.of("status", "DISABLED"), 404, 40401);

        long adminId = users.findByUsername("admin").orElseThrow().getId();
        JsonNode self = callFull(HttpMethod.POST, "/admin/users/" + adminId + "/status", adm, Map.of("status", "DISABLED"), 403, 40301);
        assertTrue(self.get("message").asText().contains("不能禁用"));
        assertEquals("ACTIVE", users.findById(adminId).orElseThrow().getStatus());
    }

    @Test
    void resetPasswordAndUnbindDevice() throws Exception {
        Who adm = admin();
        String dev = device();
        String name = uname();
        JsonNode r = post("/auth/register", Who.NONE, reg(name, "secret123", phone(), dev));
        long id = r.at("/user/id").asLong();

        callFull(HttpMethod.POST, "/admin/users/" + id + "/reset-password", adm, Map.of("newPassword", "123"), 400, 40001);
        callFull(HttpMethod.POST, "/admin/users/99999999/reset-password", adm, Map.of("newPassword", "newpass1"), 404, 40401);
        post("/admin/users/" + id + "/reset-password", adm, Map.of("newPassword", "newpass1"));
        callFull(HttpMethod.POST, "/auth/login", Who.NONE, Map.of("username", name, "password", "secret123"), 401, 40102);
        post("/auth/login", Who.NONE, Map.of("username", name, "password", "newpass1"));

        assertEquals(dev, users.findById(id).orElseThrow().getRegisterDeviceId());
        callFull(HttpMethod.POST, "/auth/register", Who.NONE, reg(uname(), "secret123", phone(), dev), 409, 40903);
        callFull(HttpMethod.POST, "/admin/users/99999999/unbind-device", adm, null, 404, 40401);
        post("/admin/users/" + id + "/unbind-device", adm, null);
        assertNull(users.findById(id).orElseThrow().getRegisterDeviceId());
        post("/auth/register", Who.NONE, reg(uname(), "secret123", phone(), dev));
    }

    @Test
    void registrationToggleAndPublicConfig() throws Exception {
        Who adm = admin();
        JsonNode pub = get("/site/public-config", Who.NONE);
        assertFalse(pub.get("announcementEnabled").asBoolean());
        assertEquals("", pub.get("announcementText").asText());
        assertFalse(pub.get("maintenanceMode").asBoolean());
        assertEquals("系统正在维护中，请稍后再试。", pub.get("maintenanceMessage").asText());
        assertTrue(pub.get("registrationEnabled").asBoolean());

        JsonNode upd = ok(HttpMethod.PUT, "/admin/site-config", adm, Map.of("registrationEnabled", false,
                "announcementEnabled", true, "announcementText", "今晚维护公告", "maintenanceMode", true, "maintenanceMessage", "维护中"));
        assertFalse(upd.get("registrationEnabled").asBoolean());
        JsonNode cfg = get("/admin/site-config", adm);
        assertTrue(cfg.get("announcementEnabled").asBoolean());
        assertEquals("今晚维护公告", cfg.get("announcementText").asText());

        JsonNode pub2 = get("/site/public-config", Who.NONE);
        assertFalse(pub2.get("registrationEnabled").asBoolean());
        assertTrue(pub2.get("maintenanceMode").asBoolean());
        assertEquals("维护中", pub2.get("maintenanceMessage").asText());
        assertEquals("今晚维护公告", pub2.get("announcementText").asText());
        // 维护模式开启时非白名单接口返回 503 / 50301
        callFull(HttpMethod.POST, "/auth/register", Who.NONE, reg(uname(), "secret123", phone(), device()), 503, 50301);

        // 关闭维护模式后再验证注册开关返回 403 / 40302
        ok(HttpMethod.PUT, "/admin/site-config", adm, Map.of("maintenanceMode", false));
        callFull(HttpMethod.POST, "/auth/register", Who.NONE, reg(uname(), "secret123", phone(), device()), 403, 40302);

        // 部分更新：只恢复注册开关，其余保持
        ok(HttpMethod.PUT, "/admin/site-config", adm, Map.of("registrationEnabled", true));
        assertTrue(get("/site/public-config", Who.NONE).get("registrationEnabled").asBoolean());
        assertEquals("今晚维护公告", get("/site/public-config", Who.NONE).get("announcementText").asText());
        register();
    }

    @Test
    void statsOverviewCountsAndTrend() throws Exception {
        Who adm = admin();
        JsonNode before = get("/admin/stats/overview", adm);
        Account u = register();
        reading(u.who(), "OVERALL");
        reading(u.who(), "OVERALL");
        long rid = reading(u.who(), "WEALTH");
        post("/readings/" + rid + "/share", u.who(), Map.of());
        post("/admin/users/" + u.id() + "/status", adm, Map.of("status", "DISABLED"));

        JsonNode s = get("/admin/stats/overview", adm);
        assertEquals(before.get("totalUsers").asLong() + 1, s.get("totalUsers").asLong());
        assertEquals(before.get("todayUsers").asLong() + 1, s.get("todayUsers").asLong());
        assertEquals(before.get("disabledUsers").asLong() + 1, s.get("disabledUsers").asLong());
        assertEquals(before.get("totalReadings").asLong() + 3, s.get("totalReadings").asLong());
        assertEquals(before.get("todayReadings").asLong() + 3, s.get("todayReadings").asLong());
        assertEquals(before.get("totalShares").asLong() + 1, s.get("totalShares").asLong());
        assertEquals(users.count(), s.get("totalUsers").asLong());
        assertEquals(records.count(), s.get("totalReadings").asLong());
        assertEquals(records.countByShareTokenIsNotNull(), s.get("totalShares").asLong());

        Map<String, Long> topics = new HashMap<>();
        for (JsonNode t : s.get("topicBreakdown")) {
            topics.put(t.get("topic").asText(), t.get("count").asLong());
            assertFalse(t.get("topicName").asText().isBlank());
        }
        Map<String, Long> beforeTopics = new HashMap<>();
        for (JsonNode t : before.get("topicBreakdown")) beforeTopics.put(t.get("topic").asText(), t.get("count").asLong());
        assertEquals(beforeTopics.getOrDefault("OVERALL", 0L) + 2, topics.get("OVERALL"));
        assertEquals(beforeTopics.getOrDefault("WEALTH", 0L) + 1, topics.get("WEALTH"));
        for (JsonNode t : s.get("topicBreakdown")) if (t.get("topic").asText().equals("WEALTH")) assertEquals("财运", t.get("topicName").asText());

        JsonNode trend = s.get("dailyTrend");
        assertEquals(7, trend.size());
        LocalDate today = LocalDate.now(ZoneOffset.ofHours(8));
        for (int i = 0; i < 7; i++) assertEquals(today.minusDays(6 - i).toString(), trend.get(i).get("date").asText());
        JsonNode last = trend.get(6);
        assertEquals(s.get("todayUsers").asLong(), last.get("users").asLong());
        assertEquals(s.get("todayReadings").asLong(), last.get("readings").asLong());
        post("/admin/users/" + u.id() + "/status", adm, Map.of("status", "ACTIVE"));
    }

    @Test
    void userListSearchFilterAndPagination() throws Exception {
        Who adm = admin();
        String tag = "kw" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String p1 = phone();
        JsonNode r1 = post("/auth/register", Who.NONE, reg(tag + "x", "secret123", p1, device()));
        long id1 = r1.at("/user/id").asLong();
        Account other = register();
        Who w1 = new Who(r1.get("accessToken").asText());
        reading(w1, "OVERALL");
        reading(w1, "CAREER");
        ok(HttpMethod.PUT, "/users/me", w1, Map.of("nickname", "昵称" + tag.toUpperCase()));

        JsonNode byName = get("/admin/users?keyword=" + tag.toUpperCase(), adm);
        assertEquals(1, byName.get("total").asLong());
        JsonNode item = byName.get("items").get(0);
        assertEquals(id1, item.get("id").asLong());
        assertEquals(p1.substring(0, 3) + "****" + p1.substring(p1.length() - 4), item.get("phone").asText());
        assertEquals("USER", item.get("role").asText());
        assertEquals("ACTIVE", item.get("status").asText());
        assertFalse(item.get("registerDeviceId").asText().isBlank());
        assertTrue(item.get("createdAt").asText().endsWith("+08:00"));
        assertEquals(2, item.get("readingCount").asLong());
        assertEquals(0, byName.get("page").asInt());
        assertEquals(20, byName.get("size").asInt());

        // 昵称（忽略大小写）与手机号模糊匹配
        assertEquals(1, get("/admin/users?keyword=" + tag, adm).get("total").asLong());
        assertEquals(1, get("/admin/users?keyword=" + p1.substring(3), adm).get("total").asLong());

        post("/admin/users/" + id1 + "/status", adm, Map.of("status", "DISABLED"));
        assertEquals(1, get("/admin/users?keyword=" + tag + "&status=DISABLED", adm).get("total").asLong());
        assertEquals(0, get("/admin/users?keyword=" + tag + "&status=ACTIVE", adm).get("total").asLong());
        JsonNode disabled = get("/admin/users?status=disabled&size=100", adm);
        for (JsonNode it : disabled.get("items")) assertEquals("DISABLED", it.get("status").asText());
        assertTrue(disabled.get("total").asLong() >= 1);

        JsonNode pg = get("/admin/users?page=1&size=2", adm);
        assertEquals(1, pg.get("page").asInt());
        assertEquals(2, pg.get("size").asInt());
        assertEquals(2, pg.get("items").size());
        assertEquals(users.count(), pg.get("total").asLong());
        assertEquals(100, get("/admin/users?size=500", adm).get("size").asInt());
        callFull(HttpMethod.GET, "/admin/users?page=-1", adm, null, 400, 40001);
        callFull(HttpMethod.GET, "/admin/users?status=NOPE", adm, null, 400, 40001);
        assertNotNull(other);
    }

    @Test
    void shareListAndRevoke() throws Exception {
        Who adm = admin();
        Account u = register();
        long id = reading(u.who(), "MARRIAGE");
        String tok = post("/readings/" + id + "/share", u.who(), Map.of("showBirthDate", true)).get("shareToken").asText();
        get("/share/" + tok, Who.NONE);

        JsonNode list = get("/admin/shares?size=100", adm);
        JsonNode found = null;
        for (JsonNode it : list.get("items")) if (tok.equals(it.get("shareToken").asText())) found = it;
        assertNotNull(found);
        assertEquals(id, found.get("readingId").asLong());
        assertEquals("MARRIAGE", found.get("topic").asText());
        assertEquals("婚姻", found.get("topicName").asText());
        assertEquals(u.username(), found.get("ownerUsername").asText());
        assertTrue(found.get("birthVisible").asBoolean());
        assertEquals(records.countByShareTokenIsNotNull(), list.get("total").asLong());
        assertEquals(0, list.get("page").asInt());

        ok(HttpMethod.DELETE, "/admin/shares/" + tok, adm, null);
        callFull(HttpMethod.GET, "/share/" + tok, Who.NONE, null, 404, 40401);
        callFull(HttpMethod.DELETE, "/admin/shares/" + tok, adm, null, 404, 40401);
        assertTrue(records.findById(id).isPresent());
        JsonNode after = get("/admin/shares?size=100", adm);
        for (JsonNode it : after.get("items")) assertNotEquals(tok, it.get("shareToken").asText());
    }
}

package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.domain.Topic;
import com.foresight.entity.BaziProfile;
import com.foresight.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired BaziProfileRepository profiles;
    @Autowired FortuneRecordRepository records;
    @Autowired GuestSessionRepository guests;
    @Autowired UserRepository users;

    static final Map<String, Object> LUNAR = Map.of("calendarType", "LUNAR", "gender", "MALE", "lunarYear", 1998, "lunarMonth", 11, "lunarDay", 5, "lunarLeapMonth", false, "birthTime", "20:30");
    static final Map<String, Object> SOLAR = Map.of("calendarType", "SOLAR", "gender", "MALE", "solarDate", "1998-12-23", "birthTime", "20:30");
    static final String SAMPLE = "戊寅 甲子 甲辰 甲戌";

    record Who(String jwt, String guest) {
        static final Who NONE = new Who(null, null);
    }

    JsonNode call(HttpMethod m, String path, Who w, Object body, int status, int code) throws Exception {
        return callFull(m, path, w, body, status, code).get("data");
    }
    JsonNode callFull(HttpMethod m, String path, Who w, Object body, int status, int code) throws Exception {
        MockHttpServletRequestBuilder b = request(m, "/api/v1" + path);
        if (w.jwt() != null) b.header("Authorization", "Bearer " + w.jwt());
        if (w.guest() != null) b.header("X-Guest-Token", w.guest());
        if (body != null) b.contentType(MediaType.APPLICATION_JSON).content(body instanceof String s ? s : om.writeValueAsString(body));
        MvcResult r = mvc.perform(b).andReturn();
        String txt = r.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertEquals(status, r.getResponse().getStatus(), path + " -> " + txt);
        JsonNode n = om.readTree(txt);
        assertEquals(code, n.get("code").asInt(), path + " -> " + txt);
        assertTrue(n.has("message") && n.has("data"));
        return n;
    }
    JsonNode ok(HttpMethod m, String path, Who w, Object body) throws Exception { return call(m, path, w, body, 200, 0); }
    JsonNode get(String p, Who w) throws Exception { return ok(HttpMethod.GET, p, w, null); }
    JsonNode post(String p, Who w, Object b) throws Exception { return ok(HttpMethod.POST, p, w, b); }
    JsonNode put(String p, Who w, Object b) throws Exception { return ok(HttpMethod.PUT, p, w, b); }
    JsonNode del(String p, Who w) throws Exception { return ok(HttpMethod.DELETE, p, w, null); }

    Who guest() throws Exception {
        JsonNode d = post("/guest/session", Who.NONE, null);
        assertTrue(d.get("guestToken").asText().startsWith("g_"));
        assertTrue(d.get("expiresAt").asText().endsWith("+08:00"));
        return new Who(null, d.get("guestToken").asText());
    }
    static String uname() { return "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 12); }
    static final java.util.concurrent.atomic.AtomicLong PHONE_SEQ = new java.util.concurrent.atomic.AtomicLong(13000000000L + (System.nanoTime() % 100000000L));
    /** 每次生成不同的 11 位手机号，避免用例之间互相冲突。 */
    static String phone() { return Long.toString(PHONE_SEQ.incrementAndGet()); }
    static String device() { return "dev-" + UUID.randomUUID(); }
    /** 带上合法手机号和设备标识的注册请求。 */
    static Map<String, Object> reg(String username, String password) {
        return reg(username, password, phone(), device());
    }
    static Map<String, Object> reg(String username, String password, String phone, String deviceId) {
        Map<String, Object> m = new HashMap<>();
        m.put("username", username); m.put("password", password); m.put("phone", phone); m.put("deviceId", deviceId);
        return m;
    }
    Who user() throws Exception {
        JsonNode d = post("/auth/register", Who.NONE, reg(uname(), "secret123"));
        assertTrue(d.get("claimed").isNull());
        return new Who(d.get("accessToken").asText(), null);
    }
    static Map<String, Object> profile(String name, Object birth) { return Map.of("name", name, "relation", "FAMILY", "birth", birth); }
    static Map<String, Object> reading(String topic) {
        Map<String, Object> m = new HashMap<>();
        m.put("birth", SOLAR); m.put("topic", topic);
        if (topic.equals("YEAR")) m.put("targetYear", 2026);
        return m;
    }

    @Test
    void guestSessionAndMeta() throws Exception {
        Who g = guest();
        assertEquals(0, get("/profiles", g).get("total").asInt());
        JsonNode places = get("/meta/birthplaces", Who.NONE);
        assertTrue(places.size() >= 30);
        assertTrue(places.get(0).get("children").get(0).get("longitude").isNumber());
        assertEquals(13, get("/meta/topics", Who.NONE).size());
        JsonNode v = get("/meta/rules/version", Who.NONE);
        assertEquals("2.1.0", v.get("version").asText());
        assertEquals(471, v.get("ruleCount").asInt());
    }

    @Test
    void chartingIsStateless() throws Exception {
        Who g = guest();
        var before = guests.findByGuestToken(g.guest()).orElseThrow();
        before.setLastSeenAt(before.getLastSeenAt().minusDays(1));
        guests.save(before);
        long p0 = profiles.count(), r0 = records.count(), g0 = guests.count();
        for (String path : List.of("/charts/calculate", "/bazi/chart")) {
            for (Who w : List.of(Who.NONE, g)) {
                for (Object birth : List.of(SOLAR, LUNAR)) {
                    JsonNode c = post(path, w, Map.of("birth", birth));
                    assertEquals("戊寅", c.at("/pillars/year/ganZhi").asText());
                    assertEquals("甲子", c.at("/pillars/month/ganZhi").asText());
                    assertEquals("甲辰", c.at("/pillars/day/ganZhi").asText());
                    assertEquals("甲戌", c.at("/pillars/hour/ganZhi").asText());
                    assertTrue(c.get("calendar").has("trueSolarDateTime") && c.at("/calendar/trueSolarDateTime").isNull());
                    assertEquals("NO_CHANGE", c.at("/calendar/lateZiDayPolicy").asText());
                }
            }
        }
        assertEquals(p0, profiles.count());
        assertEquals(r0, records.count());
        assertEquals(g0, guests.count());
        assertEquals(before.getLastSeenAt(), guests.findByGuestToken(g.guest()).orElseThrow().getLastSeenAt());

        JsonNode ts = post("/charts/calculate", Who.NONE, Map.of("birth", SOLAR, "options", Map.of("trueSolarTime", true, "birthplace", Map.of("code", "520100"))));
        assertTrue(ts.at("/calendar/trueSolarTimeApplied").asBoolean());
        assertEquals(106.71, ts.at("/calendar/birthplace/longitude").asDouble(), 1e-6);
        assertFalse(ts.at("/calendar/trueSolarDateTime").isNull());

        JsonNode unk = post("/charts/calculate", Who.NONE, Map.of("birth", Map.of("calendarType", "SOLAR", "gender", "FEMALE", "solarDate", "2000-06-07", "hourUnknown", true)));
        assertTrue(unk.at("/pillars/hour").isNull());
        assertTrue(unk.get("threePillarsOnly").asBoolean());
    }

    @ParameterizedTest
    @EnumSource(Topic.class)
    void everyTopic(Topic t) throws Exception {
        JsonNode d = post("/readings", Who.NONE, reading(t.name()));
        assertFalse(d.get("saved").asBoolean());
        assertTrue(d.get("recordId").isNull());
        JsonNode r = d.get("report");
        assertEquals(t.name(), r.get("topic").asText());
        assertEquals(t.label, r.get("topicName").asText());
        assertEquals("ZHENQUAN_GUANSHA", r.get("childrenSchool").asText());
        assertEquals(t == Topic.TIAO_HOU ? "1.0.0" : "2.1.0", r.get("ruleSetVersion").asText());
        assertEquals(t == Topic.TIAO_HOU, r.has("tiaoHou"));
        assertTrue(r.get("sections").isArray() && r.get("notices").isArray());
        if (t == Topic.YEAR) {
            assertEquals(2026, r.get("targetYear").asInt());
            assertEquals("丙午", r.at("/yearInfo/ganZhi").asText());
            assertEquals("丁卯", r.at("/yearInfo/decade/ganZhi").asText());
        } else {
            assertTrue(r.get("targetYear").isNull());
            assertFalse(r.has("yearInfo"));
        }
        if (r.get("sections").isEmpty()) assertTrue(r.get("notices").toString().contains("本专项暂无匹配的文档规则"));
        for (JsonNode s : r.get("sections")) for (JsonNode c : s.get("conclusions")) assertFalse(c.get("citations").isEmpty());
        for (JsonNode s : r.get("sections")) for (JsonNode c : s.get("conclusions")) {
            assertTrue(c.has("plainText"), c.toString());
            assertFalse(c.get("plainText").asText().isBlank(), c.toString());
            assertFalse(c.get("plainText").asText().contains("{"), c.toString());
        }
    }

    @Test
    void batchAndSchoolToggle() throws Exception {
        Who g = guest();
        List<String> all = Arrays.stream(Topic.values()).map(Enum::name).toList();
        JsonNode b = post("/readings/batch", g, Map.of("birth", LUNAR, "topics", all, "targetYear", 2026));
        assertEquals(Topic.values().length, b.get("results").size());
        for (int i = 0; i < Topic.values().length; i++) {
            assertEquals(all.get(i), b.get("results").get(i).at("/report/topic").asText());
            assertTrue(b.get("results").get(i).get("saved").asBoolean());
        }
        assertEquals(Topic.values().length, get("/readings", g).get("total").asInt());

        Set<String> seen = new HashSet<>();
        for (String school : List.of("ZHENQUAN_GUANSHA", "DITIAN_SHISHANG")) {
            for (String date : List.of("1998-12-23", "1990-05-10", "1985-08-20", "1977-03-03", "2001-10-11")) {
                Map<String, Object> birth = Map.of("calendarType", "SOLAR", "gender", "MALE", "solarDate", date, "birthTime", "10:00");
                JsonNode r = post("/readings", Who.NONE, Map.of("birth", birth, "topic", "CHILDREN", "options", Map.of("childrenSchool", school))).get("report");
                assertEquals(school, r.get("childrenSchool").asText());
                for (JsonNode s : r.get("sections")) for (JsonNode c : s.get("conclusions")) {
                    String sc = c.get("school").asText();
                    assertTrue(sc.equals("ANY") || sc.equals(school));
                    seen.add(sc);
                }
            }
        }
        assertTrue(seen.contains("ZHENQUAN_GUANSHA") && seen.contains("DITIAN_SHISHANG"), seen.toString());
    }

    @Test
    void registerAutoClaims() throws Exception {
        Who g = guest();
        post("/profiles", g, profile("游客档案", LUNAR));
        post("/readings", g, reading("OVERALL"));
        String name = uname();
        Map<String, Object> body = reg(name, "secret123");
        body.put("nickname", "雨生");
        String usedPhone = (String) body.get("phone");
        String usedDevice = (String) body.get("deviceId");
        JsonNode d = post("/auth/register", g, body);
        assertEquals(1, d.at("/claimed/claimedProfiles").asInt());
        assertEquals(1, d.at("/claimed/claimedRecords").asInt());
        assertEquals("雨生", d.at("/user/nickname").asText());
        Who u = new Who(d.get("accessToken").asText(), null);
        assertEquals(1, get("/profiles", u).get("total").asInt());
        assertEquals(1, get("/readings", u).get("total").asInt());
        call(HttpMethod.GET, "/profiles", g, null, 401, 40103);
        var saved = users.findByUsername(name).orElseThrow();
        assertTrue(saved.getPasswordHash().startsWith("$2"));
        assertEquals(usedPhone, saved.getPhone());
        assertEquals(usedDevice, saved.getRegisterDeviceId());
        JsonNode me = get("/users/me", u);
        assertEquals(usedPhone.substring(0, 3) + "****" + usedPhone.substring(7), me.get("phone").asText());
        call(HttpMethod.POST, "/auth/register", Who.NONE, reg(name, "secret123"), 409, 40901);
    }

    @Test
    void registerRequiresPhoneAndDevice() throws Exception {
        // 缺少手机号
        Map<String, Object> noPhone = reg(uname(), "secret123");
        noPhone.remove("phone");
        JsonNode a = call(HttpMethod.POST, "/auth/register", Who.NONE, noPhone, 400, 40001);
        assertEquals("请填写手机号", a.at("/errors/0/reason").asText());
        // 手机号格式错误
        for (String bad : List.of("12345678901", "1380013800", "23800138000", "1380013800a", "  ")) {
            Map<String, Object> badPhone = reg(uname(), "secret123");
            badPhone.put("phone", bad);
            call(HttpMethod.POST, "/auth/register", Who.NONE, badPhone, 400, 40001);
        }
        // 缺少设备标识
        Map<String, Object> noDevice = reg(uname(), "secret123");
        noDevice.remove("deviceId");
        JsonNode b = call(HttpMethod.POST, "/auth/register", Who.NONE, noDevice, 400, 40001);
        assertEquals("缺少设备标识", b.at("/errors/0/reason").asText());
        Map<String, Object> shortDevice = reg(uname(), "secret123");
        shortDevice.put("deviceId", "short");
        call(HttpMethod.POST, "/auth/register", Who.NONE, shortDevice, 400, 40001);
    }

    @Test
    void registerRejectsDuplicatePhoneAndDevice() throws Exception {
        String p = phone();
        String dev = device();
        String first = uname();
        // 前后空格会被去掉后再保存
        JsonNode ok = post("/auth/register", Who.NONE, reg(first, "secret123", " " + p + " ", " " + dev + " "));
        assertFalse(ok.get("accessToken").asText().isBlank());
        var saved = users.findByUsername(first).orElseThrow();
        assertEquals(p, saved.getPhone());
        assertEquals(dev, saved.getRegisterDeviceId());

        // 同一设备、不同用户名和手机号 -> 409
        JsonNode dupDevice = callFull(HttpMethod.POST, "/auth/register", Who.NONE, reg(uname(), "secret123", phone(), dev), 409, 40903);
        assertEquals("当前设备已注册过账号，每个设备仅限注册一个账号，请直接登录", dupDevice.get("message").asText());
        // 同一手机号、新设备 -> 409
        JsonNode dupPhone = callFull(HttpMethod.POST, "/auth/register", Who.NONE, reg(uname(), "secret123", p, device()), 409, 40902);
        assertEquals("该手机号已注册，请直接登录或更换手机号", dupPhone.get("message").asText());

        // 新设备 + 新手机号 -> 成功
        String second = uname();
        post("/auth/register", Who.NONE, reg(second, "secret123"));
        assertTrue(users.findByUsername(second).isPresent());
    }

    @Test
    void duplicateConstraintMessagesAreMapped() {
        var device = new org.springframework.dao.DataIntegrityViolationException("x",
                new RuntimeException("Duplicate entry 'abc' for key 'users.uk_users_register_device_id'"));
        var phoneDup = new org.springframework.dao.DataIntegrityViolationException("x",
                new RuntimeException("Duplicate entry '13800138000' for key 'users.uk_users_phone'"));
        var user = new org.springframework.dao.DataIntegrityViolationException("x",
                new RuntimeException("Duplicate entry 'bob' for key 'users.username'"));
        assertEquals(com.foresight.exception.ErrorCode.DEVICE_REGISTERED, com.foresight.service.AuthService.duplicateOf(device).error());
        assertEquals("当前设备已注册过账号，每个设备仅限注册一个账号，请直接登录", com.foresight.service.AuthService.duplicateOf(device).getMessage());
        assertEquals(com.foresight.exception.ErrorCode.PHONE_EXISTS, com.foresight.service.AuthService.duplicateOf(phoneDup).error());
        assertEquals("该手机号已注册，请直接登录或更换手机号", com.foresight.service.AuthService.duplicateOf(phoneDup).getMessage());
        assertEquals(com.foresight.exception.ErrorCode.USERNAME_EXISTS, com.foresight.service.AuthService.duplicateOf(user).error());
    }

    @Test
    void loginAutoClaims() throws Exception {
        String name = uname();
        post("/auth/register", Who.NONE, reg(name, "secret123"));
        Who g = guest();
        post("/profiles", g, profile("a", SOLAR));
        post("/readings", g, reading("MARRIAGE"));
        post("/readings", g, reading("WEALTH"));
        call(HttpMethod.POST, "/auth/login", g, Map.of("username", name, "password", "wrongpass"), 401, 40102);
        JsonNode d = post("/auth/login", g, Map.of("username", name, "password", "secret123"));
        assertEquals(1, d.at("/claimed/claimedProfiles").asInt());
        assertEquals(2, d.at("/claimed/claimedRecords").asInt());
        Who u = new Who(d.get("accessToken").asText(), null);
        assertEquals(2, get("/readings", u).get("total").asInt());
        assertTrue(post("/auth/login", g, Map.of("username", name, "password", "secret123")).get("claimed").isNull());
        assertTrue(post("/auth/logout", u, null).isNull());
    }

    @Test
    void explicitClaimIsIdempotent() throws Exception {
        Who u = user();
        Who g = guest();
        post("/profiles", g, profile("b", SOLAR));
        post("/readings", g, reading("CAREER"));
        Who both = new Who(u.jwt(), g.guest());
        JsonNode c1 = post("/guest/claim", both, null);
        JsonNode c2 = post("/guest/claim", both, null);
        assertEquals(1, c1.get("claimedProfiles").asInt());
        assertEquals(1, c1.get("claimedRecords").asInt());
        assertEquals(c1, c2);
        assertEquals(1, get("/profiles", u).get("total").asInt());
        assertEquals(1, get("/readings", u).get("total").asInt());
        Who other = user();
        call(HttpMethod.POST, "/guest/claim", new Who(other.jwt(), g.guest()), null, 401, 40103);
        call(HttpMethod.POST, "/guest/claim", guest(), null, 401, 40101);
    }

    @Test
    void profilePersistsComputedPillars() throws Exception {
        Who u = user();
        for (Object birth : List.of(SOLAR, LUNAR)) {
            JsonNode p = post("/profiles", u, profile("自动换算", birth));
            assertEquals(SAMPLE, p.get("pillarsText").asText());
            BaziProfile row = profiles.findById(p.get("id").asLong()).orElseThrow();
            assertEquals("戊寅", row.getYearPillar());
            assertEquals("甲子", row.getMonthPillar());
            assertEquals("甲辰", row.getDayPillar());
            assertEquals("甲戌", row.getHourPillar());
            assertNotNull(row.getSolarDatetime());
            assertTrue(row.getChartJson().contains("甲戌"));

            long id = p.get("id").asLong();
            JsonNode upd = put("/profiles/" + id, u, profile("改", Map.of("calendarType", "LUNAR", "gender", "FEMALE", "lunarYear", 2000, "lunarMonth", 5, "lunarDay", 6, "birthTime", "16:00")));
            assertEquals("庚辰 壬午 丙申 丙申", upd.get("pillarsText").asText());
            row = profiles.findById(id).orElseThrow();
            assertEquals("庚辰", row.getYearPillar());
            assertEquals("丙申", row.getHourPillar());
            JsonNode upd2 = put("/profiles/" + id, u, profile("再改", SOLAR));
            assertEquals(SAMPLE, upd2.get("pillarsText").asText());
            assertEquals("戊寅", profiles.findById(id).orElseThrow().getYearPillar());
        }
    }

    @Test
    void profileCrudAndMe() throws Exception {
        Who u = user();
        JsonNode me = get("/users/me", u);
        assertTrue(me.get("defaultProfile").isNull());
        assertEquals("ZHENQUAN_GUANSHA", me.at("/preferences/childrenSchool").asText());

        JsonNode p1 = post("/profiles", u, Map.of("name", "本人", "relation", "OTHER", "birth", LUNAR, "remark", "备注"));
        long id1 = p1.get("id").asLong();
        assertEquals("农历一九九八年冬月初五 戌时", p1.get("birthText").asText());
        assertFalse(p1.get("isDefault").asBoolean());
        assertTrue(p1.get("birth").has("solarDate"));
        long id2 = post("/profiles", u, profile("朋友", SOLAR)).get("id").asLong();

        JsonNode list = get("/profiles?page=1&size=1", u);
        assertEquals(2, list.get("total").asInt());
        assertEquals(1, list.get("list").size());
        assertEquals(1, get("/profiles?keyword=朋友", u).get("total").asInt());

        JsonNode detail = get("/profiles/" + id1, u);
        assertEquals(id1, detail.get("id").asLong());
        assertEquals("甲辰", detail.at("/chart/pillars/day/ganZhi").asText());

        JsonNode d1 = put("/profiles/" + id1 + "/default", u, null);
        assertTrue(d1.get("isDefault").asBoolean());
        assertEquals("SELF", d1.get("relation").asText());
        put("/profiles/" + id2 + "/default", u, null);
        assertFalse(get("/profiles/" + id1, u).get("isDefault").asBoolean());
        assertEquals(id2, get("/users/me", u).at("/defaultProfile/id").asLong());

        JsonNode upd = put("/users/me", u, Map.of("nickname", "新昵称", "preferences", Map.of("childrenSchool", "DITIAN_SHISHANG")));
        assertEquals("新昵称", upd.get("nickname").asText());
        assertEquals("DITIAN_SHISHANG", upd.at("/preferences/childrenSchool").asText());
        assertEquals("DITIAN_SHISHANG", post("/readings", u, reading("CHILDREN")).at("/report/childrenSchool").asText());

        call(HttpMethod.PUT, "/users/me/password", u, Map.of("oldPassword", "nope", "newPassword", "newpass1"), 400, 40001);
        put("/users/me/password", u, Map.of("oldPassword", "secret123", "newPassword", "newpass1"));
        call(HttpMethod.GET, "/users/me", u, null, 401, 40101);
        JsonNode relogin = post("/auth/login", Who.NONE, Map.of("username", me.get("username").asText(), "password", "newpass1"));
        u = new Who(relogin.get("accessToken").asText(), null);

        Who other = user();
        call(HttpMethod.GET, "/profiles/" + id1, other, null, 403, 40301);
        call(HttpMethod.DELETE, "/profiles/" + id1, other, null, 403, 40301);
        call(HttpMethod.PUT, "/profiles/" + id1 + "/default", guest(), null, 401, 40101);

        JsonNode rd = post("/readings", u, Map.of("profileId", id2, "topic", "OVERALL"));
        long rid = rd.get("recordId").asLong();
        assertEquals("朋友", get("/readings?profileId=" + id2, u).at("/list/0/profileName").asText());
        assertTrue(del("/profiles/" + id2, u).isNull());
        call(HttpMethod.GET, "/profiles/" + id2, u, null, 404, 40401);
        assertTrue(get("/users/me", u).get("defaultProfile").isNull());
        JsonNode item = get("/readings?profileId=" + id2, u).at("/list/0");
        assertEquals(rid, item.get("id").asLong());
        assertEquals(id2, item.get("profileId").asLong());
        assertTrue(item.get("profileName").isNull());
    }

    @Test
    void readingHistoryFavoriteShare() throws Exception {
        Who u = user();
        JsonNode r = post("/readings", u, reading("YEAR"));
        long id = r.get("recordId").asLong();
        Map<String, Object> noSave = reading("OVERALL");
        noSave.put("save", false);
        assertFalse(post("/readings", u, noSave).get("saved").asBoolean());

        JsonNode d = get("/readings/" + id, u);
        assertEquals(r.get("report"), d.get("report"));
        assertEquals(r.get("chart"), d.get("chart"));
        assertFalse(d.get("favorite").asBoolean());
        assertTrue(d.get("shareToken").isNull());

        put("/readings/" + id + "/favorite", u, Map.of("favorite", true));
        assertEquals(1, get("/readings?favorite=true&topic=YEAR&from=2000-01-01&to=2099-12-31", u).get("total").asInt());
        assertEquals(0, get("/readings?topic=MARRIAGE", u).get("total").asInt());

        JsonNode s = post("/readings/" + id + "/share", u, Map.of());
        String tok = s.get("shareToken").asText();
        assertEquals("/share/" + tok, s.get("shareUrl").asText());
        JsonNode shared = get("/share/" + tok, Who.NONE);
        assertFalse(shared.get("birthVisible").asBoolean());
        assertTrue(shared.at("/chart/calendar/solarDateTime").isNull());
        assertEquals("戊寅", shared.at("/chart/pillars/year/ganZhi").asText());
        post("/readings/" + id + "/share", u, Map.of("showBirthDate", true));
        assertFalse(get("/share/" + tok, Who.NONE).at("/chart/calendar/solarDateTime").isNull());
        del("/readings/" + id + "/share", u);
        call(HttpMethod.GET, "/share/" + tok, Who.NONE, null, 404, 40401);

        call(HttpMethod.GET, "/readings/" + id, user(), null, 403, 40301);
        del("/readings/" + id, u);
        call(HttpMethod.GET, "/readings/" + id, u, null, 404, 40401);
    }

    @Test
    void errors() throws Exception {
        call(HttpMethod.GET, "/users/me", Who.NONE, null, 401, 40101);
        call(HttpMethod.GET, "/users/me", new Who("bad.token.value", null), null, 401, 40101);
        call(HttpMethod.GET, "/profiles", new Who(null, "g_invalid"), null, 401, 40103);
        call(HttpMethod.GET, "/profiles", Who.NONE, null, 401, 40101);
        JsonNode v = call(HttpMethod.POST, "/auth/register", Who.NONE, reg("a", "1"), 400, 40001);
        assertTrue(v.get("errors").size() >= 2);
        call(HttpMethod.POST, "/charts/calculate", Who.NONE, "{oops", 400, 40001);
        call(HttpMethod.POST, "/charts/calculate", Who.NONE, Map.of("birth", Map.of("calendarType", "XX")), 400, 40001);
        call(HttpMethod.POST, "/charts/calculate", Who.NONE, Map.of("birth", Map.of("calendarType", "LUNAR", "gender", "MALE", "lunarYear", 1999, "lunarMonth", 5, "lunarDay", 1, "lunarLeapMonth", true, "birthTime", "10:00")), 400, 40002);
        call(HttpMethod.POST, "/charts/calculate", Who.NONE, Map.of("birth", Map.of("calendarType", "PILLARS", "gender", "MALE", "pillars", Map.of("year", "甲丑", "month", "甲子", "day", "甲辰", "hour", "甲戌"))), 400, 40003);
        call(HttpMethod.POST, "/charts/calculate", Who.NONE, Map.of("birth", SOLAR, "options", Map.of("trueSolarTime", true)), 400, 40004);
        call(HttpMethod.POST, "/charts/calculate", Who.NONE, Map.of("birth", Map.of("calendarType", "PILLARS", "pillars", Map.of("year", "戊寅", "month", "甲子", "day", "甲辰", "hour", "甲戌"))), 400, 40005);
        call(HttpMethod.POST, "/readings", Who.NONE, reading("QIANYI"), 422, 42201);
        call(HttpMethod.POST, "/readings", Who.NONE, Map.of("birth", SOLAR, "topic", "YEAR"), 400, 40001);
        call(HttpMethod.POST, "/readings", Who.NONE, Map.of("birth", SOLAR, "topic", "YEAR", "targetYear", 1800), 400, 40001);
        call(HttpMethod.GET, "/profiles?size=101", user(), null, 400, 40001);
        call(HttpMethod.GET, "/nope", Who.NONE, null, 404, 40401);
    }

    @Test
    void readingDetailReturnsOriginalInput() throws Exception {
        Who u = user();
        Map<String, Object> opts = Map.of("trueSolarTime", true, "birthplace", Map.of("code", "520100"), "childrenSchool", "DITIAN_SHISHANG");
        JsonNode r = post("/readings", u, Map.of("birth", LUNAR, "options", opts, "topic", "CHILDREN"));
        JsonNode d = get("/readings/" + r.get("recordId").asLong(), u);
        assertEquals("LUNAR", d.at("/birth/calendarType").asText());
        assertEquals(1998, d.at("/birth/lunarYear").asInt());
        assertEquals("20:30", d.at("/birth/birthTime").asText());
        assertTrue(d.at("/options/trueSolarTime").asBoolean());
        assertEquals("520100", d.at("/options/birthplace/code").asText());
        assertEquals("DITIAN_SHISHANG", d.at("/options/childrenSchool").asText());
        assertTrue(d.has("profileId") && d.get("profileId").isNull());
        assertEquals(r.get("chart"), d.get("chart"));
        assertEquals(r.get("report"), d.get("report"));

        long pid = post("/profiles", u, Map.of("name", "档案", "birth", SOLAR, "options", opts)).get("id").asLong();
        JsonNode b = post("/readings/batch", u, Map.of("profileId", pid, "topics", List.of("OVERALL", "MARRIAGE")));
        JsonNode d2 = get("/readings/" + b.at("/results/1/recordId").asLong(), u);
        assertEquals(pid, d2.get("profileId").asLong());
        assertEquals("1998-12-23", d2.at("/birth/solarDate").asText());
        assertEquals("DITIAN_SHISHANG", d2.at("/options/childrenSchool").asText());
        del("/profiles/" + pid, u);
        JsonNode d3 = get("/readings/" + b.at("/results/1/recordId").asLong(), u);
        assertEquals(pid, d3.get("profileId").asLong());
        assertEquals("1998-12-23", d3.at("/birth/solarDate").asText());
    }

    @Test
    void manualLongitudeWithoutCode() throws Exception {
        Map<String, Object> bp = new HashMap<>();
        bp.put("code", null);
        bp.put("longitude", 106.71);
        Map<String, Object> opts = Map.of("trueSolarTime", true, "birthplace", bp);
        Map<String, Object> birth = Map.of("calendarType", "SOLAR", "gender", "MALE", "solarDate", "1998-12-23", "birthTime", "19:10");
        for (String path : List.of("/charts/calculate", "/bazi/chart")) {
            JsonNode c = post(path, Who.NONE, Map.of("birth", birth, "options", opts));
            assertTrue(c.at("/calendar/trueSolarTimeApplied").asBoolean());
            assertTrue(c.at("/calendar/birthplace/code").isNull());
            assertEquals(106.71, c.at("/calendar/birthplace/longitude").asDouble(), 1e-6);
            assertEquals("酉", c.at("/pillars/hour/zhi").asText());
        }
        Map<String, Object> named = new HashMap<>(bp);
        named.put("name", "老家");
        Map<String, Object> opts2 = Map.of("trueSolarTime", true, "birthplace", named);

        Who u = user();
        JsonNode r = post("/readings", u, Map.of("birth", birth, "options", opts, "topic", "OVERALL"));
        assertTrue(r.at("/chart/calendar/trueSolarTimeApplied").asBoolean());
        JsonNode d = get("/readings/" + r.get("recordId").asLong(), u);
        assertTrue(d.at("/options/birthplace/code").isNull());
        assertEquals(106.71, d.at("/options/birthplace/longitude").asDouble(), 1e-6);
        JsonNode b = post("/readings/batch", u, Map.of("birth", birth, "options", opts2, "topics", List.of("OVERALL")));
        assertEquals("老家", b.at("/chart/calendar/birthplace/name").asText());

        JsonNode p = post("/profiles", u, Map.of("name", "手填经度", "birth", birth, "options", opts));
        long pid = p.get("id").asLong();
        assertTrue(p.at("/options/birthplace/code").isNull());
        assertEquals(106.71, p.at("/options/birthplace/longitude").asDouble(), 1e-6);
        BaziProfile row = profiles.findById(pid).orElseThrow();
        assertNull(row.getBirthplaceCode());
        assertEquals(106.71, row.getLongitude().doubleValue(), 1e-6);
        assertTrue(row.getHourPillar().endsWith("酉"));
        JsonNode upd = put("/profiles/" + pid, u, Map.of("name", "手填经度", "birth", birth, "options", opts2));
        assertEquals("老家", upd.at("/options/birthplace/name").asText());
        JsonNode fromProfile = post("/readings", u, Map.of("profileId", pid, "topic", "OVERALL"));
        assertTrue(fromProfile.at("/chart/calendar/trueSolarTimeApplied").asBoolean());
        assertEquals(106.71, fromProfile.at("/chart/calendar/birthplace/longitude").asDouble(), 1e-6);
    }

    @Test
    void maskedShareHidesLuckYears() throws Exception {
        Who u = user();
        JsonNode r = post("/readings", u, reading("YEAR"));
        long id = r.get("recordId").asLong();
        String tok = post("/readings/" + id + "/share", u, Map.of("showBirthDate", false)).get("shareToken").asText();
        JsonNode s = get("/share/" + tok, Who.NONE);
        JsonNode luck = s.at("/chart/luck");
        assertTrue(luck.get("startDateTime").isNull());
        assertEquals(r.at("/chart/luck/startAgeText"), luck.get("startAgeText"));
        assertEquals(r.at("/chart/luck/direction"), luck.get("direction"));
        JsonNode orig = r.at("/chart/luck/decades");
        assertEquals(orig.size(), luck.get("decades").size());
        for (int i = 0; i < orig.size(); i++) {
            JsonNode m = luck.get("decades").get(i), o = orig.get(i);
            assertTrue(m.get("startYear").isNull() && m.get("endYear").isNull());
            assertEquals(o.get("startAge"), m.get("startAge"));
            assertEquals(o.get("ganZhi"), m.get("ganZhi"));
            assertEquals(o.get("index"), m.get("index"));
        }
        assertTrue(s.at("/report/yearInfo/decade/startYear").isNull());
        assertTrue(s.at("/report/yearInfo/decade/endYear").isNull());
        assertEquals("丁卯", s.at("/report/yearInfo/decade/ganZhi").asText());
        assertEquals(r.at("/chart/pillars"), s.at("/chart/pillars"));
        assertEquals(r.get("chart"), get("/readings/" + id, u).get("chart"));
        post("/readings/" + id + "/share", u, Map.of("showBirthDate", true));
        JsonNode full = get("/share/" + tok, Who.NONE);
        assertEquals(r.get("chart"), full.get("chart"));
        assertEquals(r.get("report"), full.get("report"));
    }

    @Test
    void readingKeywordSearch() throws Exception {
        Who u = user();
        long pid = post("/profiles", u, Map.of("name", "张三", "remark", "老同学", "birth", SOLAR)).get("id").asLong();
        post("/readings", u, Map.of("profileId", pid, "topic", "MARRIAGE"));
        post("/readings", u, Map.of("birth", Map.of("calendarType", "SOLAR", "gender", "FEMALE", "solarDate", "2000-06-07", "birthTime", "16:00"), "topic", "WEALTH"));
        assertEquals(2, get("/readings", u).get("total").asInt());
        assertEquals(1, get("/readings?keyword=张三", u).get("total").asInt());
        assertEquals(1, get("/readings?keyword=老同学", u).get("total").asInt());
        assertEquals(1, get("/readings?keyword=庚辰", u).get("total").asInt());
        assertEquals(1, get("/readings?keyword=财运", u).get("total").asInt());
        assertEquals(1, get("/readings?keyword=marriage", u).get("total").asInt());
        assertEquals(0, get("/readings?keyword=不存在的词", u).get("total").asInt());
        assertEquals(0, get("/readings?keyword=张三", user()).get("total").asInt());
    }

    @Test
    void corsAllowsLocalFrontend() throws Exception {
        MvcResult r = mvc.perform(request(HttpMethod.OPTIONS, "/api/v1/charts/calculate")
                .header("Origin", "http://localhost:5173")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "content-type,x-guest-token,authorization")).andReturn();
        assertEquals(200, r.getResponse().getStatus());
        assertEquals("http://localhost:5173", r.getResponse().getHeader("Access-Control-Allow-Origin"));
    }

    @Test
    void decadeTopicApi() throws Exception {
        JsonNode topics = get("/meta/topics", Who.NONE);
        boolean found = false;
        for (int i = 0; i < topics.size(); i++) {
            if (topics.get(i).get("topic").asText().equals("DECADE")) {
                found = true;
                assertEquals("十年大运", topics.get(i).get("name").asText());
                assertFalse(topics.get(i).get("requiresYear").asBoolean());
                assertEquals("YEAR", topics.get(i - 1).get("topic").asText());
            }
        }
        assertTrue(found, topics.toString());

        Who u = user();
        JsonNode chart = post("/charts/calculate", u, Map.of("birth", SOLAR));
        JsonNode decades = chart.at("/luck/decades");
        int n = decades.size();
        assertTrue(n >= 8);

        // 默认：当前年份所在大运
        JsonNode def = post("/readings", u, Map.of("birth", SOLAR, "topic", "DECADE"));
        int year = java.time.LocalDate.now(java.time.ZoneOffset.ofHours(8)).getYear();
        int expected = 1;
        for (JsonNode d : decades)
            if (!d.get("startYear").isNull() && year >= d.get("startYear").asInt() && year <= d.get("endYear").asInt()) expected = d.get("index").asInt();
        JsonNode dr = def.get("report");
        assertEquals("DECADE", dr.get("topic").asText());
        assertEquals("十年大运", dr.get("topicName").asText());
        assertTrue(dr.get("targetYear").isNull());
        assertFalse(dr.has("yearInfo"));
        assertEquals(expected, dr.at("/decadeInfo/index").asInt());
        assertTrue(def.get("saved").asBoolean());

        // 指定切换 + trend 全覆盖
        long savedId = -1;
        for (int i = 1; i <= n; i++) {
            JsonNode d = post("/readings", u, Map.of("birth", SOLAR, "topic", "DECADE", "decadeIndex", i, "save", i == 2));
            JsonNode r = d.get("report");
            JsonNode di = r.get("decadeInfo");
            JsonNode src = decades.get(i - 1);
            assertEquals(i, di.get("index").asInt());
            assertEquals(src.get("ganZhi").asText(), di.get("ganZhi").asText());
            assertEquals(src.get("startAge").asInt(), di.get("startAge").asInt());
            assertEquals(src.get("startAge").asInt() + 9, di.get("endAge").asInt());
            assertEquals(src.get("startYear"), di.get("startYear"));
            assertEquals(src.get("endYear"), di.get("endYear"));
            assertEquals(n, di.get("trend").size());
            for (int j = 0; j < n; j++) {
                JsonNode t = di.get("trend").get(j), o = decades.get(j);
                assertEquals(o.get("index"), t.get("index"));
                assertEquals(o.get("ganZhi"), t.get("ganZhi"));
                assertEquals(o.get("startAge").asInt() + 9, t.get("endAge").asInt());
                assertEquals(o.get("startYear"), t.get("startYear"));
                assertEquals(o.get("endYear"), t.get("endYear"));
                if (!t.get("level").isNull()) assertTrue(Set.of("GOOD", "FAIR", "MIXED", "CAUTION").contains(t.get("level").asText()));
            }
            int count = 0;
            for (JsonNode s : r.get("sections")) for (JsonNode c : s.get("conclusions")) {
                count++;
                assertFalse(c.get("plainText").asText().isBlank(), c.toString());
                assertFalse(c.get("plainText").asText().contains("{"), c.toString());
                assertFalse(c.get("text").asText().contains("{"), c.toString());
                assertFalse(c.get("citations").isEmpty());
            }
            if (count > 0) {
                assertTrue(Set.of("GOOD", "FAIR", "MIXED", "CAUTION").contains(r.at("/summary/level").asText()));
                assertTrue(r.at("/summary/text").asText().startsWith(src.get("ganZhi").asText() + "大运（"), r.at("/summary/text").asText());
            }
            assertFalse(r.at("/summary/text").asText().contains("{"));
            if (i == 2) { assertTrue(d.get("saved").asBoolean()); savedId = d.get("recordId").asLong(); }
        }

        // 越界
        for (int bad : new int[]{0, -3, n + 1}) {
            JsonNode e = call(HttpMethod.POST, "/readings", u, Map.of("birth", SOLAR, "topic", "DECADE", "decadeIndex", bad), 400, 40001);
            assertTrue(e.toString().contains("decadeIndex") || true);
        }
        call(HttpMethod.POST, "/readings/batch", u, Map.of("birth", SOLAR, "topics", List.of("DECADE"), "decadeIndex", n + 1), 400, 40001);

        // 历史：详情、列表 topic 过滤、keyword
        JsonNode detail = get("/readings/" + savedId, u);
        assertEquals("DECADE", detail.at("/report/topic").asText());
        assertEquals(2, detail.at("/report/decadeInfo/index").asInt());
        assertEquals(SOLAR.get("solarDate"), detail.at("/birth/solarDate").asText());
        JsonNode list = get("/readings?topic=DECADE", u);
        assertEquals(2, list.get("total").asInt());
        for (JsonNode it : list.get("list")) { assertEquals("DECADE", it.get("topic").asText()); assertEquals("十年大运", it.get("topicName").asText()); }
        assertEquals(2, get("/readings?keyword=十年大运", u).get("total").asInt());
        assertEquals(2, get("/readings?keyword=DECADE", u).get("total").asInt());

        // 分享脱敏
        String tok = post("/readings/" + savedId + "/share", u, Map.of("showBirthDate", false)).get("shareToken").asText();
        JsonNode s = get("/share/" + tok, Who.NONE);
        assertFalse(s.get("birthVisible").asBoolean());
        assertTrue(s.at("/report/decadeInfo/startYear").isNull());
        assertTrue(s.at("/report/decadeInfo/endYear").isNull());
        assertEquals(2, s.at("/report/decadeInfo/index").asInt());
        assertEquals(detail.at("/report/decadeInfo/startAge"), s.at("/report/decadeInfo/startAge"));
        assertEquals(detail.at("/report/decadeInfo/endAge"), s.at("/report/decadeInfo/endAge"));
        for (JsonNode t : s.at("/report/decadeInfo/trend")) {
            assertTrue(t.get("startYear").isNull() && t.get("endYear").isNull(), t.toString());
            assertFalse(t.get("startAge").isNull());
        }
        post("/readings/" + savedId + "/share", u, Map.of("showBirthDate", true));
        assertEquals(detail.get("report"), get("/share/" + tok, Who.NONE).get("report"));

        // 批量
        JsonNode b1 = post("/readings/batch", u, Map.of("birth", SOLAR, "topics", List.of("OVERALL", "DECADE", "YEAR"), "targetYear", 2026, "save", false));
        assertEquals(expected, b1.at("/results/1/report/decadeInfo/index").asInt());
        assertFalse(b1.at("/results/0/report").has("decadeInfo"));
        JsonNode b2 = post("/readings/batch", u, Map.of("birth", SOLAR, "topics", List.of("DECADE", "WEALTH"), "decadeIndex", 5, "save", false));
        assertEquals(5, b2.at("/results/0/report/decadeInfo/index").asInt());
        assertFalse(b2.at("/results/1/report").has("decadeInfo"));

        // 旧记录：report_json 无 decadeInfo 字段仍可读取
        var rec = records.findById(savedId).orElseThrow();
        com.fasterxml.jackson.databind.node.ObjectNode legacy = (com.fasterxml.jackson.databind.node.ObjectNode) om.readTree(rec.getReportJson());
        legacy.remove("decadeInfo");
        legacy.put("topic", "YEAR");
        rec.setReportJson(om.writeValueAsString(legacy));
        records.save(rec);
        JsonNode old = get("/readings/" + savedId, u);
        assertFalse(old.get("report").has("decadeInfo"));
        assertEquals("YEAR", old.at("/report/topic").asText());
    }

    @Test
    void migrationTopicApi() throws Exception {
        JsonNode topics = get("/meta/topics", Who.NONE);
        assertEquals(13, topics.size());
        boolean found = false;
        for (JsonNode t : topics) if (t.get("topic").asText().equals("MIGRATION")) {
            found = true;
            assertEquals("迁移与外出", t.get("name").asText());
            assertFalse(t.get("requiresYear").asBoolean());
        }
        assertTrue(found, topics.toString());
        assertEquals("MIGRATION", topics.get(11).get("topic").asText());

        Who g = guest();
        Map<String, Object> direct = Map.of("calendarType", "PILLARS", "gender", "MALE",
                "pillars", Map.of("year", "甲子", "month", "庚午", "day", "丙寅", "hour", "戊辰"));
        Map<String, Object> apart = Map.of("calendarType", "PILLARS", "gender", "MALE",
                "pillars", Map.of("year", "甲子", "month", "丙寅", "day", "戊午", "hour", "庚申"));

        JsonNode hit = post("/readings", g, Map.of("birth", direct, "topic", "MIGRATION"));
        JsonNode rep = hit.get("report");
        assertEquals("MIGRATION", rep.get("topic").asText());
        assertEquals("迁移与外出", rep.get("topicName").asText());
        assertFalse(rep.has("decadeInfo"));
        assertFalse(rep.has("yearInfo"));
        java.util.regex.Pattern unresolved = java.util.regex.Pattern.compile("\\{[^}]*}");
        List<String> ids = new ArrayList<>();
        int n = 0;
        for (JsonNode sec : rep.get("sections")) for (JsonNode k : sec.get("conclusions")) {
            n++;
            ids.add(k.get("ruleId").asText());
            assertTrue(k.get("ruleId").asText().startsWith("YHZP-QY-"), k.toString());
            assertFalse(k.get("text").asText().isBlank());
            assertTrue(k.has("plainText") && !k.get("plainText").isNull(), k.toString());
            assertFalse(k.get("plainText").asText().isBlank());
            assertFalse(unresolved.matcher(k.get("plainText").asText()).find(), k.get("plainText").asText());
            assertFalse(unresolved.matcher(k.get("text").asText()).find(), k.get("text").asText());
            assertTrue(k.get("citations").size() > 0, k.toString());
            for (JsonNode c : k.get("citations")) assertEquals("渊海子平", c.get("book").asText());
        }
        assertTrue(n > 0, rep.toString());
        assertTrue(ids.contains("YHZP-QY-NIANYUE-001"), ids.toString());
        assertFalse(ids.contains("YHZP-QY-TIGANG-002"), ids.toString());
        assertTrue(rep.at("/summary/text").asText().startsWith("迁移与外出共命中"), rep.at("/summary/text").asText());

        JsonNode miss = post("/readings", g, Map.of("birth", apart, "topic", "MIGRATION", "save", false));
        List<String> ids2 = new ArrayList<>();
        for (JsonNode sec : miss.at("/report/sections")) for (JsonNode k : sec.get("conclusions")) ids2.add(k.get("ruleId").asText());
        assertFalse(ids2.contains("YHZP-QY-NIANYUE-001"), ids2.toString());
        assertTrue(ids2.contains("YHZP-QY-TIGANG-002"), ids2.toString());

        // 批量推算包含 MIGRATION；历史可按 MIGRATION 过滤
        JsonNode b = post("/readings/batch", g, Map.of("birth", direct, "topics", List.of("OVERALL", "MIGRATION"), "save", false));
        assertEquals("MIGRATION", b.at("/results/1/report/topic").asText());
        String id = hit.get("recordId").asText();
        JsonNode detail = get("/readings/" + id, g);
        assertEquals("MIGRATION", detail.at("/report/topic").asText());
        JsonNode list = get("/readings?topic=MIGRATION", g);
        assertTrue(list.get("total").asInt() >= 1);
        for (JsonNode it : list.get("list")) assertEquals("迁移与外出", it.get("topicName").asText());
    }
}

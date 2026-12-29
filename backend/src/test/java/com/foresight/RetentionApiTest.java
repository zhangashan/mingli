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
class RetentionApiTest {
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
    static final AtomicInteger SEQ = new AtomicInteger(5000);

    record Who(long id, String jwt, String guest, String device, String ip) {}
    record Res(int status, JsonNode body, String pass) {
        JsonNode data() { return body.get("data"); }
        int code() { return body.get("code").asInt(); }
    }

    static String ip() { int n = SEQ.incrementAndGet(); return "10.77." + (n / 250 % 250) + "." + (n % 250); }

    @Autowired com.foresight.quota.ReadingGate gate;
    @BeforeEach void setup() { limiter.resetAll(); gate.setEnabled(true); }
    @AfterEach void gateOff() { gate.setEnabled(false); }
    @AfterEach void reset() {
        checkins.setClock(null);
        limiter.resetAll();
        db.update("update site_configs set config_value='1' where config_key='checkin_reward'");
        db.update("update site_configs set config_value='true' where config_key='checkin_enabled'");
    }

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
        m.put("phone", "167" + String.format("%08d", SEQ.incrementAndGet()));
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

    // ---------- 测算历史 ----------

    @Test
    void historyRecordsAllSixModulesAndReopenDoesNotCharge() throws Exception {
        Who u = reg();
        int before = left(u);
        ok(HttpMethod.POST, "/readings", u, Map.of("birth", SOLAR, "topic", "OVERALL"));
        ok(HttpMethod.POST, "/readings", u, Map.of("birth", SOLAR, "topic", "TIAO_HOU"));
        ok(HttpMethod.POST, "/readings/sanming", u, Map.of("birth", SOLAR));
        ok(HttpMethod.POST, "/meihua/divine", u, MH);
        ok(HttpMethod.POST, "/liuyao/divine", u, LY);
        ok(HttpMethod.POST, "/xiaoliuren/divine", u, XLR);
        int after = left(u);
        assertEquals(before - 6, after);

        JsonNode list = get("/history?size=50", u);
        assertEquals(6, list.get("total").asInt(), list.toString());
        Set<String> mods = new HashSet<>();
        for (JsonNode it : list.get("list")) {
            mods.add(it.get("module").asText());
            assertFalse(it.get("title").asText().isBlank());
            assertFalse(it.get("inputSummary").asText().isBlank(), it.toString());
        }
        assertEquals(Set.of("BAZI", "QIONGTONG", "SANMING", "MEIHUA", "LIUYAO", "XIAOLIUREN"), mods);
        assertEquals(1, get("/history?module=LIUYAO", u).get("total").asInt());

        for (JsonNode it : list.get("list")) {
            Res r = ok(HttpMethod.GET, "/history/" + it.get("id").asLong(), u, null);
            assertTrue(r.data().has("result") && !r.data().get("result").isNull());
            assertTrue(r.data().has("input"));
            if (Set.of("BAZI", "QIONGTONG").contains(it.get("module").asText())) {
                assertNotNull(r.pass(), "八字类历史重新打开应返回续看凭证");
                assertTrue(r.data().get("recordAvailable").asBoolean());
            }
        }
        assertEquals(after, left(u), "重新打开历史不应扣次数");

        // 续看凭证可用于同一命盘的后续专题而不扣次
        JsonNode bazi = null;
        for (JsonNode it : list.get("list")) if (it.get("module").asText().equals("BAZI")) bazi = it;
        String pass = ok(HttpMethod.GET, "/history/" + bazi.get("id").asLong(), u, null).pass();
        var b = request(HttpMethod.POST, "/api/v1/readings").header("Authorization", "Bearer " + u.jwt())
                .header("X-Reading-Pass", pass).contentType(MediaType.APPLICATION_JSON)
                .content(om.writeValueAsString(Map.of("birth", SOLAR, "topic", "WEALTH")));
        assertEquals(200, mvc.perform(b).andReturn().getResponse().getStatus());
        assertEquals(after, left(u));
    }

    @Test
    void historyDeleteAndLimit500() throws Exception {
        Who u = reg();
        ok(HttpMethod.POST, "/meihua/divine", u, MH);
        long id = get("/history", u).get("list").get(0).get("id").asLong();
        ok(HttpMethod.PUT, "/notes/target/HISTORY/" + id, u, Map.of("content", "随历史删除"));
        ok(HttpMethod.DELETE, "/history/" + id, u, null);
        assertEquals(0, get("/history", u).get("total").asInt());
        assertEquals(0, db.queryForObject("select count(*) from user_notes where target_type='HISTORY' and target_id=?", Integer.class, id));
        Res missing = call(HttpMethod.GET, "/history/" + id, u, null);
        assertEquals(404, missing.status());

        for (int i = 0; i < 503; i++) {
            db.update("insert into reading_history (user_id, module, title, result_json, created_at) values (?,?,?,?,now())", u.id(), "MEIHUA", "t" + i, "{}");
        }
        ok(HttpMethod.POST, "/liuyao/divine", u, LY);
        assertEquals(500, db.queryForObject("select count(*) from reading_history where user_id=?", Integer.class, u.id()));
        assertEquals(0, db.queryForObject("select count(*) from reading_history where user_id=? and title='t0'", Integer.class, u.id()));
    }

    @Test
    void anonymousReadingsAreNotRecordedAndGuestsAre() throws Exception {
        Who anon = new Who(0, null, null, "rd-" + UUID.randomUUID(), ip());
        ok(HttpMethod.POST, "/meihua/divine", anon, MH);
        Who g = guest();
        ok(HttpMethod.POST, "/liuyao/divine", g, LY);
        assertEquals(1, get("/history", g).get("total").asInt());
        assertEquals(401, call(HttpMethod.GET, "/history", anon, null).status());
    }

    @Test
    void historyIsPrivate() throws Exception {
        Who a = reg(), b = reg();
        ok(HttpMethod.POST, "/meihua/divine", a, MH);
        long id = get("/history", a).get("list").get(0).get("id").asLong();
        assertEquals(0, get("/history", b).get("total").asInt());
        assertEquals(403, call(HttpMethod.GET, "/history/" + id, b, null).status());
        assertEquals(403, call(HttpMethod.DELETE, "/history/" + id, b, null).status());
        assertEquals(1, get("/history", a).get("total").asInt());
        Who g = guest();
        assertEquals(403, call(HttpMethod.GET, "/history/" + id, g, null).status());
    }

    // ---------- 收藏 ----------

    @Test
    void favoritesCrudAndPrivacy() throws Exception {
        Who a = reg(), b = reg();
        JsonNode f = ok(HttpMethod.POST, "/favorites", a, Map.of("kind", "CONCLUSION", "module", "BAZI", "title", "财运", "content", "财星得地，宜守成。")).data();
        long id = f.get("id").asLong();
        JsonNode again = ok(HttpMethod.POST, "/favorites", a, Map.of("kind", "CONCLUSION", "content", "财星得地，宜守成。")).data();
        assertEquals(id, again.get("id").asLong(), "相同内容重复收藏应返回原收藏");
        ok(HttpMethod.POST, "/favorites", a, Map.of("kind", "CLASSIC", "content", "天行健，君子以自强不息。", "sourceLabel", "周易"));
        JsonNode list = get("/favorites", a);
        assertEquals(2, list.get("total").asInt());
        assertEquals(1, get("/favorites?kind=CLASSIC", a).get("total").asInt());
        assertEquals("周易", get("/favorites/" + idOfClassic(a), a).get("sourceLabel").asText());

        assertEquals(400, call(HttpMethod.POST, "/favorites", a, Map.of("kind", "OTHER", "content", "x")).status());
        assertEquals(400, call(HttpMethod.POST, "/favorites", a, Map.of("kind", "CLASSIC", "content", " ")).status());

        assertEquals(0, get("/favorites", b).get("total").asInt());
        assertEquals(403, call(HttpMethod.GET, "/favorites/" + id, b, null).status());
        assertEquals(403, call(HttpMethod.DELETE, "/favorites/" + id, b, null).status());
        ok(HttpMethod.DELETE, "/favorites/" + id, a, null);
        assertEquals(1, get("/favorites", a).get("total").asInt());
    }

    long idOfClassic(Who a) throws Exception {
        for (JsonNode f : get("/favorites", a).get("list")) if (f.get("kind").asText().equals("CLASSIC")) return f.get("id").asLong();
        throw new AssertionError();
    }

    // ---------- 笔记 ----------

    @Test
    void notesOnHistoryAndProfile() throws Exception {
        Who a = reg(), b = reg();
        ok(HttpMethod.POST, "/meihua/divine", a, MH);
        long hid = get("/history", a).get("list").get(0).get("id").asLong();
        long pid = ok(HttpMethod.POST, "/profiles", a, Map.of("name", "本人", "relation", "SELF", "birth", SOLAR)).data().get("id").asLong();

        String xss = "<script>alert(1)</script><img src=x onerror=alert(2)>";
        JsonNode n = ok(HttpMethod.PUT, "/notes/target/HISTORY/" + hid, a, Map.of("content", xss)).data();
        assertEquals(xss, n.get("content").asText(), "笔记按纯文本原样保存，由前端文本插值转义");
        ok(HttpMethod.PUT, "/notes/target/PROFILE/" + pid, a, Map.of("content", "档案笔记"));
        assertEquals(2, get("/notes", a).get("total").asInt());
        assertEquals(1, get("/notes?targetType=PROFILE", a).get("total").asInt());
        assertTrue(get("/history", a).get("list").get(0).get("hasNote").asBoolean());

        ok(HttpMethod.PUT, "/notes/target/HISTORY/" + hid, a, Map.of("content", "改过的笔记"));
        assertEquals("改过的笔记", get("/notes/target/HISTORY/" + hid, a).get("content").asText());
        assertEquals(2, get("/notes", a).get("total").asInt(), "同一对象只保留一条笔记");

        String long2000 = "字".repeat(2000);
        ok(HttpMethod.PUT, "/notes/target/PROFILE/" + pid, a, Map.of("content", long2000));
        assertEquals(400, call(HttpMethod.PUT, "/notes/target/PROFILE/" + pid, a, Map.of("content", "字".repeat(2001))).status());

        long nid = n.get("id").asLong();
        assertEquals(403, call(HttpMethod.GET, "/notes/" + nid, b, null).status());
        assertEquals(403, call(HttpMethod.PUT, "/notes/" + nid, b, Map.of("content", "篡改")).status());
        assertEquals(403, call(HttpMethod.DELETE, "/notes/" + nid, b, null).status());
        assertEquals(403, call(HttpMethod.GET, "/notes/target/HISTORY/" + hid, b, null).status());
        assertEquals(403, call(HttpMethod.PUT, "/notes/target/HISTORY/" + hid, b, Map.of("content", "越权")).status());
        assertEquals(403, call(HttpMethod.PUT, "/notes/target/PROFILE/" + pid, b, Map.of("content", "越权")).status());
        assertEquals(0, get("/notes", b).get("total").asInt());

        ok(HttpMethod.PUT, "/notes/" + nid, a, Map.of("content", "按编号修改"));
        ok(HttpMethod.DELETE, "/notes/" + nid, a, null);
        assertEquals(404, call(HttpMethod.GET, "/notes/" + nid, a, null).status());

        ok(HttpMethod.DELETE, "/profiles/" + pid, a, null);
        assertEquals(0, get("/notes?targetType=PROFILE", a).get("total").asInt(), "删除档案时一并删除其笔记");
    }

    // ---------- 签到 ----------

    void at(LocalDate d) { checkins.setClock(Clock.fixed(d.atTime(10, 0).atZone(QuotaService.ZONE).toInstant(), QuotaService.ZONE)); }

    @Test
    void checkinRewardsOncePerDayAndTracksStreak() throws Exception {
        Who u = reg();
        int before = left(u);
        LocalDate d0 = LocalDate.of(2026, 12, 1);
        at(d0);
        JsonNode s = get("/checkin", u);
        assertTrue(s.get("enabled").asBoolean());
        assertEquals(1, s.get("reward").asInt());
        assertFalse(s.get("checkedInToday").asBoolean());
        assertEquals(0, s.get("streak").asInt());

        JsonNode r = ok(HttpMethod.POST, "/checkin", u, null).data();
        assertEquals(1, r.get("reward").asInt());
        assertEquals(1, r.get("streak").asInt());
        assertEquals(before + 1, left(u));
        Res dup = call(HttpMethod.POST, "/checkin", u, null);
        assertEquals(409, dup.status());
        assertEquals(40907, dup.code());
        assertEquals(before + 1, left(u));
        assertEquals(1, db.queryForObject("select count(*) from quota_ledger where user_id=? and reason='CHECKIN'", Integer.class, u.id()));

        at(d0.plusDays(1));
        assertEquals(1, get("/checkin", u).get("streak").asInt(), "昨天签过，今天未签时连续天数仍显示");
        assertEquals(2, ok(HttpMethod.POST, "/checkin", u, null).data().get("streak").asInt());
        at(d0.plusDays(3));
        assertEquals(0, get("/checkin", u).get("streak").asInt(), "中断后连续天数归零");
        assertEquals(1, ok(HttpMethod.POST, "/checkin", u, null).data().get("streak").asInt());
        JsonNode dec = get("/checkin?month=2026-12", u);
        assertEquals(3, dec.get("monthCheckins").asInt());
        assertEquals(before + 3, left(u));
    }

    @Test
    void checkinConcurrentOnlyOnce() throws Exception {
        Who u = reg();
        int before = left(u);
        at(LocalDate.of(2026, 12, 10));
        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> fs = new ArrayList<>();
        for (int i = 0; i < threads; i++) fs.add(pool.submit(() -> { start.await(); return call(HttpMethod.POST, "/checkin", u, null).status(); }));
        start.countDown();
        int okCount = 0, conflict = 0;
        for (Future<Integer> f : fs) { int st = f.get(30, TimeUnit.SECONDS); if (st == 200) okCount++; else if (st == 409) conflict++; }
        pool.shutdown();
        assertEquals(1, okCount);
        assertEquals(threads - 1, conflict);
        assertEquals(1, db.queryForObject("select count(*) from user_checkins where user_id=?", Integer.class, u.id()));
        assertEquals(before + 1, left(u));
        assertEquals(1, db.queryForObject("select count(*) from quota_ledger where user_id=? and reason='CHECKIN'", Integer.class, u.id()));
    }

    @Test
    void checkinConfigAndGuestsRejected() throws Exception {
        Who adm = admin(), u = reg(), g = guest();
        assertEquals(401, call(HttpMethod.POST, "/checkin", g, null).status());
        assertEquals(401, call(HttpMethod.GET, "/checkin", g, null).status());
        assertEquals(403, call(HttpMethod.GET, "/admin/checkin-config", u, null).status());
        JsonNode cfg = get("/admin/checkin-config", adm);
        assertEquals(1, cfg.get("checkinReward").asInt());
        assertTrue(cfg.get("checkinEnabled").asBoolean());

        ok(HttpMethod.PUT, "/admin/checkin-config", adm, Map.of("checkinReward", 3));
        at(LocalDate.of(2026, 12, 20));
        int before = left(u);
        assertEquals(3, ok(HttpMethod.POST, "/checkin", u, null).data().get("reward").asInt());
        assertEquals(before + 3, left(u));
        assertEquals(400, call(HttpMethod.PUT, "/admin/checkin-config", adm, Map.of("checkinReward", -1)).status());

        ok(HttpMethod.PUT, "/admin/checkin-config", adm, Map.of("checkinEnabled", false));
        Who v = reg();
        Res off = call(HttpMethod.POST, "/checkin", v, null);
        assertEquals(403, off.status());
        assertEquals(40308, off.code());
        assertFalse(get("/checkin", v).get("enabled").asBoolean());
    }

    // ---------- 干支历 ----------

    @Test
    void almanacNoteIsUserFacingAndTimeParamStillWorks() throws Exception {
        String note = get("/almanac?date=2027-01-05", null).get("note").asText();
        assertFalse(note.contains("time"), note);
        assertFalse(note.contains("参数"), note);
        assertTrue(note.contains("查询今天时按当前北京时间判断"), note);
        assertTrue(note.contains("当天中午 12 点"), note);
        assertTrue(note.contains("日柱以当日 0 点为界"), note);
        // 后端 time 参数保留：2027-01-05 小寒交节前仍属上一个月柱，交节后进入下一个月柱
        JsonNode day = get("/almanac?date=2027-01-05", null);
        String termTime = day.at("/yearTerms").findValuesAsText("time").stream()
                .filter(t -> t.startsWith("2027-01-05")).findFirst().orElseThrow();
        java.time.LocalTime tt = java.time.LocalTime.parse(termTime.substring(11, 16));
        String before = get("/almanac?date=2027-01-05&time=" + tt.minusMinutes(1), null).at("/month/ganZhi").asText();
        String after = get("/almanac?date=2027-01-05&time=" + tt.plusMinutes(1), null).at("/month/ganZhi").asText();
        assertNotEquals(before, after, "交节前后月柱应不同：" + termTime);
        assertEquals("小寒", get("/almanac?date=2027-01-05&time=" + tt.plusMinutes(1), null).at("/currentTerm/name").asText());
    }

    @Test
    void almanacByDate() throws Exception {
        JsonNode d = get("/almanac?date=2026-12-29", null);
        assertEquals("2026-12-29", d.get("date").asText());
        assertEquals("丙午", d.at("/year/ganZhi").asText());
        assertEquals("庚子", d.at("/month/ganZhi").asText());
        assertEquals("丁丑", d.at("/day/ganZhi").asText());
        assertEquals("冬至", d.at("/currentTerm/name").asText());
        assertEquals("小寒", d.at("/nextTerm/name").asText());
        assertEquals(24, d.get("yearTerms").size());
        assertEquals(31, d.get("monthDays").size());
        assertFalse(d.get("lunarText").asText().isBlank());
        String all = d.toString();
        for (String banned : List.of("神煞", "宜", "忌", "吉凶", "冲煞", "彭祖")) {
            if (banned.equals("宜") || banned.equals("忌")) continue;
            assertFalse(d.has(banned), banned);
        }
        assertFalse(d.has("yi") || d.has("ji") || d.has("shenSha"));
        assertTrue(all.contains("nextTerm"));

        // 立春前仍属上一年干支
        assertEquals("乙巳", get("/almanac?date=2026-02-01", null).at("/year/ganZhi").asText());
        assertEquals("丙午", get("/almanac?date=2026-02-10", null).at("/year/ganZhi").asText());
        assertEquals(200, call(HttpMethod.GET, "/almanac", null, null).status());
        assertEquals(400, call(HttpMethod.GET, "/almanac?date=2026-13-01", null, null).status());
        assertEquals(400, call(HttpMethod.GET, "/almanac?date=1800-01-01", null, null).status());
    }

    @Autowired com.foresight.retention.HistoryService historyService;

    @Test
    void hepanModuleIsReservedWithTwoPartySummaries() throws Exception {
        Who u = reg(), other = reg();
        historyService.recordHepan(new com.foresight.security.Caller(u.id(), null), "男 公历 1998-12-23 戊寅 甲子 甲辰 甲戌",
                "女 农历 1990年五月初六", "合盘对照", Map.of("partyA", 1), Map.of("partyB", 2));
        JsonNode list = get("/history?module=HEPAN", u);
        assertEquals(1, list.get("total").asInt(), list.toString());
        JsonNode it = list.get("list").get(0);
        assertEquals("合盘", it.get("moduleName").asText());
        assertEquals("男 公历 1998-12-23 戊寅 甲子 甲辰 甲戌", it.get("partyASummary").asText());
        assertEquals("女 农历 1990年五月初六", it.get("partyBSummary").asText());
        JsonNode d = get("/history/" + it.get("id").asLong(), u);
        assertEquals("女 农历 1990年五月初六", d.get("partyBSummary").asText());
        assertTrue(d.get("readingPass") == null || d.get("readingPass").isNull(), "快照中没有两张盘时不补发凭证");
        assertEquals(403, call(HttpMethod.GET, "/history/" + it.get("id").asLong(), other, null).status());
        ok(HttpMethod.POST, "/meihua/divine", u, MH);
        for (JsonNode x : get("/history?module=MEIHUA", u).get("list")) assertTrue(x.get("partyASummary").isNull());
    }

    @Autowired com.foresight.retention.GuestRetentionCleanup guestCleanup;

    long guestIdOf(Who g) {
        return db.queryForObject("select id from guest_sessions where guest_token = ?", Long.class, g.guest());
    }

    void guestData(long gid, String tag) {
        db.update("insert into reading_history (guest_session_id, module, title, result_json, created_at) values (?,?,?,?,now())", gid, "MEIHUA", tag, "{}");
        db.update("insert into user_favorites (guest_session_id, kind, content, content_hash, created_at) values (?,?,?,?,now())", gid, "CLASSIC", tag, "h" + tag);
        db.update("insert into user_notes (guest_session_id, target_type, target_id, content, created_at, updated_at) values (?,?,?,?,now(),now())", gid, "HISTORY", 1, tag);
    }

    int guestRows(String table, long gid) {
        return db.queryForObject("select count(*) from " + table + " where guest_session_id = ?", Integer.class, gid);
    }

    @Test
    void inactiveGuestRetentionDataIsCleanedButUsersAreNot() throws Exception {
        Who inactive = guest(), active = guest(), u = reg();
        long gi = guestIdOf(inactive), ga = guestIdOf(active);
        guestData(gi, "inactive");
        guestData(ga, "active");
        db.update("insert into reading_history (user_id, module, title, result_json, created_at) values (?,?,?,?,now())", u.id(), "MEIHUA", "user", "{}");
        db.update("insert into user_favorites (user_id, kind, content, content_hash, created_at) values (?,?,?,?,now())", u.id(), "CLASSIC", "user", "huser");
        db.update("insert into user_notes (user_id, target_type, target_id, content, created_at, updated_at) values (?,?,?,?,now(),now())", u.id(), "HISTORY", 1, "user");
        LocalDateTime now = LocalDateTime.now(QuotaService.ZONE);
        db.update("update guest_sessions set last_seen_at = ? where id = ?", now.minusDays(31), gi);
        db.update("update guest_sessions set last_seen_at = ? where id = ?", now.minusDays(29), ga);

        guestCleanup.cleanup(now);

        for (String t : List.of("reading_history", "user_favorites", "user_notes")) {
            assertEquals(0, guestRows(t, gi), "30 天未活动游客的 " + t + " 应删除");
            assertEquals(1, guestRows(t, ga), "29 天内活跃游客的 " + t + " 应保留");
        }
        assertEquals(1, db.queryForObject("select count(*) from reading_history where user_id = ? and title = 'user'", Integer.class, u.id()));
        assertEquals(1, db.queryForObject("select count(*) from user_favorites where user_id = ?", Integer.class, u.id()));
        assertEquals(1, db.queryForObject("select count(*) from user_notes where user_id = ?", Integer.class, u.id()));
        assertEquals(1, get("/history", active).get("total").asInt());
    }

    @Test
    void guestDataMovesToUserOnLogin() throws Exception {
        Who g = guest();
        ok(HttpMethod.POST, "/meihua/divine", g, MH);
        ok(HttpMethod.POST, "/favorites", g, Map.of("kind", "CLASSIC", "content", "上善若水"));
        Map<String, Object> m = new HashMap<>();
        m.put("username", "r" + UUID.randomUUID().toString().replace("-", "").substring(0, 12));
        m.put("password", "secret123");
        m.put("phone", "167" + String.format("%08d", SEQ.incrementAndGet()));
        m.put("deviceId", g.device());
        var b = request(HttpMethod.POST, "/api/v1/auth/register").header("X-Guest-Token", g.guest()).header("X-Real-IP", g.ip())
                .contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(m));
        JsonNode d = om.readTree(mvc.perform(b).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8)).get("data");
        Who u = new Who(d.at("/user/id").asLong(), d.get("accessToken").asText(), null, g.device(), g.ip());
        assertEquals(1, get("/history", u).get("total").asInt());
        assertEquals(1, get("/favorites", u).get("total").asInt());
    }

    @Test
    void checkinRewardMustBeIntegerInRange() throws Exception {
        Who adm = admin();
        for (Object bad : new Object[]{1.5, "1.5", -1, 1001, "abc", true}) {
            Res r = call(HttpMethod.PUT, "/admin/checkin-config", adm, Map.of("checkinReward", bad));
            assertEquals(400, r.status(), bad + " -> " + r.body());
            assertEquals(40001, r.code(), bad + " -> " + r.body());
        }
        assertEquals(0, call(HttpMethod.PUT, "/admin/checkin-config", adm, Map.of("checkinReward", 0)).data().get("checkinReward").asInt());
        Res hi = call(HttpMethod.PUT, "/admin/checkin-config", adm, Map.of("checkinReward", 1000));
        assertEquals(200, hi.status());
        assertEquals(1000, hi.data().get("checkinReward").asInt());
        Res str = call(HttpMethod.PUT, "/admin/checkin-config", adm, Map.of("checkinReward", "5"));
        assertEquals(200, str.status(), str.body().toString());
        assertEquals(5, str.data().get("checkinReward").asInt());
        assertEquals(5, call(HttpMethod.GET, "/admin/checkin-config", adm, null).data().get("checkinReward").asInt(), "非法值不应改写配置");
        ok(HttpMethod.PUT, "/admin/checkin-config", adm, Map.of("checkinReward", 1));
    }
}

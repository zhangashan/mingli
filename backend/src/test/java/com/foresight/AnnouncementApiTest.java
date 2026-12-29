package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.security.SecurityRateLimiter;
import com.foresight.service.SiteConfigService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AnnouncementApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired JdbcTemplate db;
    @Autowired Environment env;
    @Autowired SiteConfigService site;
    @Autowired SecurityRateLimiter limiter;

    static final AtomicInteger SEQ = new AtomicInteger(5000);

    record Res(int status, JsonNode body) { int code() { return body.path("code").asInt(); } JsonNode data() { return body.path("data"); } }

    String adminJwt, userJwt;

    @BeforeEach
    void setup() throws Exception {
        db.update("delete from announcements");
        limiter.resetAll();
        site.update(new SiteConfigService.SiteConfigUpdate(null, null, false, null, true));
        adminJwt = call(HttpMethod.POST, "/auth/login", null, Map.of("username", env.getProperty("app.admin.init-username", "admin"),
                "password", env.getProperty("app.admin.init-password"))).data().path("accessToken").asText();
        userJwt = registerUser();
    }

    @AfterEach
    void cleanup() {
        db.update("delete from announcements");
        site.update(new SiteConfigService.SiteConfigUpdate(null, null, false, null, true));
        limiter.resetAll();
    }

    String registerUser() throws Exception {
        String g = call(HttpMethod.POST, "/guest/session", null, null).data().path("guestToken").asText();
        Map<String, Object> m = new HashMap<>();
        m.put("username", "an" + UUID.randomUUID().toString().replace("-", "").substring(0, 12));
        m.put("password", "secret123");
        m.put("phone", "168" + String.format("%08d", SEQ.incrementAndGet()));
        m.put("deviceId", "anndev-" + UUID.randomUUID());
        var b = request(HttpMethod.POST, "/api/v1/auth/register").header("X-Guest-Token", g)
                .contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(m));
        var r = mvc.perform(b).andReturn().getResponse();
        return om.readTree(r.getContentAsString(StandardCharsets.UTF_8)).at("/data/accessToken").asText();
    }

    Res call(HttpMethod m, String path, String jwt, Object body) throws Exception {
        var b = request(m, "/api/v1" + path).header("X-Real-IP", "10.77." + (SEQ.incrementAndGet() % 200) + "." + (SEQ.incrementAndGet() % 250));
        if (jwt != null) b.header("Authorization", "Bearer " + jwt);
        if (body != null) b.contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body));
        var r = mvc.perform(b).andReturn().getResponse();
        String s = r.getContentAsString(StandardCharsets.UTF_8);
        return new Res(r.getStatus(), s.isBlank() ? om.createObjectNode() : om.readTree(s));
    }

    Res ok(Res r) { assertEquals(200, r.status(), r.body().toString()); assertEquals(0, r.code()); return r; }

    long create(String title, String content, String type, boolean pinned) throws Exception {
        Map<String, Object> m = new HashMap<>();
        m.put("title", title); m.put("content", content); m.put("pinned", pinned);
        if (type != null) m.put("type", type);
        return ok(call(HttpMethod.POST, "/admin/announcements", adminJwt, m)).data().path("id").asLong();
    }

    long published(String title, boolean pinned) throws Exception {
        long id = create(title, "内容 " + title, null, pinned);
        ok(call(HttpMethod.POST, "/admin/announcements/" + id + "/publish", adminJwt, null));
        return id;
    }

    String status(long id) { return db.queryForObject("select status from announcements where id = ?", String.class, id); }

    int audits(String action, long id) {
        return db.queryForObject("select count(*) from admin_audit_logs where action = ? and target_id = ?", Integer.class, action, String.valueOf(id));
    }

    @Test
    void adminEndpointsRequireAdmin() throws Exception {
        long id = create("草稿", "内容", null, false);
        List<Object[]> calls = List.of(
                new Object[]{HttpMethod.GET, "/admin/announcements"},
                new Object[]{HttpMethod.POST, "/admin/announcements"},
                new Object[]{HttpMethod.PUT, "/admin/announcements/" + id},
                new Object[]{HttpMethod.POST, "/admin/announcements/" + id + "/publish"},
                new Object[]{HttpMethod.POST, "/admin/announcements/" + id + "/offline"},
                new Object[]{HttpMethod.DELETE, "/admin/announcements/" + id});
        for (Object[] c : calls) {
            Res anon = call((HttpMethod) c[0], (String) c[1], null, c[0] == HttpMethod.GET || c[0] == HttpMethod.DELETE ? null : Map.of("title", "x", "content", "y"));
            assertEquals(401, anon.status(), c[1] + " anon -> " + anon.body());
            Res user = call((HttpMethod) c[0], (String) c[1], userJwt, c[0] == HttpMethod.GET || c[0] == HttpMethod.DELETE ? null : Map.of("title", "x", "content", "y"));
            assertEquals(403, user.status(), c[1] + " user -> " + user.body());
            assertEquals(40300, user.code());
        }
        assertEquals("DRAFT", status(id));
    }

    @Test
    void createDefaultsToDraftAndValidates() throws Exception {
        Res r = ok(call(HttpMethod.POST, "/admin/announcements", adminJwt, Map.of("title", "标题", "content", "正文")));
        assertEquals("DRAFT", r.data().path("status").asText());
        assertEquals("NORMAL", r.data().path("type").asText());
        assertFalse(r.data().path("pinned").asBoolean());
        assertTrue(r.data().path("publishedAt").isNull());
        long id = r.data().path("id").asLong();
        assertEquals(1, audits("CREATE_ANNOUNCEMENT", id));

        assertEquals(400, call(HttpMethod.POST, "/admin/announcements", adminJwt, Map.of("title", " ", "content", "正文")).status());
        assertEquals(400, call(HttpMethod.POST, "/admin/announcements", adminJwt, Map.of("title", "标题")).status());
        assertEquals(400, call(HttpMethod.POST, "/admin/announcements", adminJwt, Map.of("title", "标题", "content", "正文", "type", "URGENT")).status());
        // 60 字标题：用 60 个补充平面字符（每个占 2 个 char）验证按 code point 计数
        String emoji60 = "😀".repeat(60);
        ok(call(HttpMethod.POST, "/admin/announcements", adminJwt, Map.of("title", emoji60, "content", "正文")));
        assertEquals(400, call(HttpMethod.POST, "/admin/announcements", adminJwt, Map.of("title", "字".repeat(61), "content", "正文")).status());
        ok(call(HttpMethod.POST, "/admin/announcements", adminJwt, Map.of("title", "t", "content", "😀".repeat(5000))));
        assertEquals(400, call(HttpMethod.POST, "/admin/announcements", adminJwt, Map.of("title", "t", "content", "文".repeat(5001))).status());
        // 控制字符与零宽字符
        assertEquals(400, call(HttpMethod.POST, "/admin/announcements", adminJwt, Map.of("title", "a\u0000b", "content", "正文")).status());
        assertEquals(400, call(HttpMethod.POST, "/admin/announcements", adminJwt, Map.of("title", "标题", "content", "a\u0007b")).status());
        assertEquals(400, call(HttpMethod.POST, "/admin/announcements", adminJwt, Map.of("title", "标\u200B题", "content", "正文")).status());
        // 内容允许换行，统一为 \n；按纯文本原样返回
        Res nl = ok(call(HttpMethod.POST, "/admin/announcements", adminJwt, Map.of("title", "换行", "content", "第一行\r\n<b>第二行</b>")));
        assertEquals("第一行\n<b>第二行</b>", nl.data().path("content").asText());
        // 时间范围
        assertEquals(400, call(HttpMethod.POST, "/admin/announcements", adminJwt, Map.of("title", "t", "content", "c",
                "startAt", "2030-01-02T00:00:00", "endAt", "2030-01-01T00:00:00")).status());
        assertEquals(400, call(HttpMethod.POST, "/admin/announcements", adminJwt, Map.of("title", "t", "content", "c",
                "startAt", "2030-01-01T00:00:00", "endAt", "2030-01-01T00:00:00")).status());
        assertEquals(400, call(HttpMethod.POST, "/admin/announcements", adminJwt, Map.of("title", "t", "content", "c", "startAt", "not-a-time")).status());
        ok(call(HttpMethod.POST, "/admin/announcements", adminJwt, Map.of("title", "t", "content", "c",
                "startAt", "2030-01-01T00:00:00", "endAt", "2030-01-02T00:00:00")));
    }

    @Test
    void statusTransitionsAndDeleteOnlyDraft() throws Exception {
        long id = create("流转", "内容", "IMPORTANT", false);
        assertEquals(409, call(HttpMethod.POST, "/admin/announcements/" + id + "/offline", adminJwt, null).status());
        assertEquals(40906, call(HttpMethod.POST, "/admin/announcements/" + id + "/offline", adminJwt, null).code());

        Res p = ok(call(HttpMethod.POST, "/admin/announcements/" + id + "/publish", adminJwt, null));
        assertEquals("PUBLISHED", p.data().path("status").asText());
        String publishedAt = p.data().path("publishedAt").asText();
        assertFalse(publishedAt.isBlank());
        assertEquals(1, audits("PUBLISH_ANNOUNCEMENT", id));
        // 重复发布幂等
        assertEquals(publishedAt, ok(call(HttpMethod.POST, "/admin/announcements/" + id + "/publish", adminJwt, null)).data().path("publishedAt").asText());

        // 已发布的修改后保持发布
        Res u = ok(call(HttpMethod.PUT, "/admin/announcements/" + id, adminJwt, Map.of("title", "流转改")));
        assertEquals("PUBLISHED", u.data().path("status").asText());
        assertEquals("流转改", u.data().path("title").asText());
        assertEquals(1, audits("UPDATE_ANNOUNCEMENT", id));

        Res del = call(HttpMethod.DELETE, "/admin/announcements/" + id, adminJwt, null);
        assertEquals(409, del.status());
        assertEquals(40905, del.code());

        assertEquals("OFFLINE", ok(call(HttpMethod.POST, "/admin/announcements/" + id + "/offline", adminJwt, null)).data().path("status").asText());
        assertEquals(1, audits("OFFLINE_ANNOUNCEMENT", id));
        assertEquals(40905, call(HttpMethod.DELETE, "/admin/announcements/" + id, adminJwt, null).code());
        // 已下线可重新发布
        assertEquals("PUBLISHED", ok(call(HttpMethod.POST, "/admin/announcements/" + id + "/publish", adminJwt, null)).data().path("status").asText());
        ok(call(HttpMethod.POST, "/admin/announcements/" + id + "/offline", adminJwt, null));

        long d = create("待删", "内容", null, false);
        ok(call(HttpMethod.DELETE, "/admin/announcements/" + d, adminJwt, null));
        assertEquals(0, db.queryForObject("select count(*) from announcements where id = ?", Integer.class, d));
        assertEquals(1, audits("DELETE_ANNOUNCEMENT", d));
        assertEquals(404, call(HttpMethod.DELETE, "/admin/announcements/" + d, adminJwt, null).status());
        assertEquals(404, call(HttpMethod.PUT, "/admin/announcements/99999999", adminJwt, Map.of("title", "x")).status());
    }

    @Test
    void adminListFilters() throws Exception {
        long a = create("春节放假通知", "假期安排", "NORMAL", false);
        long b = published("系统维护", false);
        ok(call(HttpMethod.PUT, "/admin/announcements/" + b, adminJwt, Map.of("type", "MAINTENANCE")));
        JsonNode all = ok(call(HttpMethod.GET, "/admin/announcements", adminJwt, null)).data();
        assertEquals(2, all.path("total").asInt());
        assertEquals(0, all.path("page").asInt());
        assertEquals(1, ok(call(HttpMethod.GET, "/admin/announcements?status=draft", adminJwt, null)).data().path("total").asInt());
        assertEquals(b, ok(call(HttpMethod.GET, "/admin/announcements?type=MAINTENANCE", adminJwt, null)).data().at("/list/0/id").asLong());
        assertEquals(a, ok(call(HttpMethod.GET, "/admin/announcements?keyword=放假", adminJwt, null)).data().at("/list/0/id").asLong());
        assertEquals(b, ok(call(HttpMethod.GET, "/admin/announcements?keyword=内容 系统", adminJwt, null)).data().at("/list/0/id").asLong());
        assertEquals(400, call(HttpMethod.GET, "/admin/announcements?status=BAD", adminJwt, null).status());
        assertEquals(400, call(HttpMethod.GET, "/admin/announcements?page=-1", adminJwt, null).status());
    }

    @Test
    void publicListSortsAndHidesInactive() throws Exception {
        long old = published("旧公告", false);
        db.update("update announcements set published_at = ? where id = ?", com.foresight.domain.Times.now().minusDays(2), old);
        long newer = published("新公告", false);
        long pinned = published("置顶公告", true);
        db.update("update announcements set published_at = ? where id = ?", com.foresight.domain.Times.now().minusDays(5), pinned);
        long draft = create("草稿", "内容", null, false);
        long off = published("已下线", false);
        ok(call(HttpMethod.POST, "/admin/announcements/" + off + "/offline", adminJwt, null));
        long future = published("未开始", false);
        db.update("update announcements set start_at = ? where id = ?", com.foresight.domain.Times.now().plusDays(1), future);
        long expired = published("已过期", false);
        db.update("update announcements set end_at = ? where id = ?", com.foresight.domain.Times.now().minusMinutes(1), expired);
        long window = published("范围内", false);
        db.update("update announcements set start_at = ?, end_at = ? where id = ?", com.foresight.domain.Times.now().minusHours(1), com.foresight.domain.Times.now().plusHours(1), window);

        JsonNode d = ok(call(HttpMethod.GET, "/announcements", null, null)).data();
        assertEquals(1, d.path("page").asInt());
        List<Long> ids = new ArrayList<>();
        d.path("list").forEach(n -> ids.add(n.path("id").asLong()));
        assertEquals(4, ids.size(), ids.toString());
        assertEquals(pinned, ids.get(0));
        assertEquals(window, ids.get(1));
        assertEquals(newer, ids.get(2));
        assertEquals(old, ids.get(3));

        for (long hidden : new long[]{draft, off, future, expired, 99999999L}) {
            Res r = call(HttpMethod.GET, "/announcements/" + hidden, null, null);
            assertEquals(404, r.status(), "id " + hidden);
            assertEquals(40401, r.code());
        }
        assertEquals(newer, ok(call(HttpMethod.GET, "/announcements/" + newer, userJwt, null)).data().path("id").asLong());
        assertEquals(400, call(HttpMethod.GET, "/announcements?page=0", null, null).status());
        JsonNode p2 = ok(call(HttpMethod.GET, "/announcements?page=2&size=3", null, null)).data();
        assertEquals(1, p2.path("list").size());
    }

    @Test
    void publicConfigKeepsLegacyFieldsAndAddsSummary() throws Exception {
        site.update(new SiteConfigService.SiteConfigUpdate(true, "旧公告文本", null, null, null));
        try {
            long a = published("公告A", false);
            JsonNode pub = ok(call(HttpMethod.GET, "/site/public-config", null, null)).data();
            assertTrue(pub.path("announcementEnabled").asBoolean());
            assertEquals("旧公告文本", pub.path("announcementText").asText());
            assertEquals(1, pub.at("/announcements/activeCount").asInt());
            assertEquals(a, pub.at("/announcements/latest/0/id").asLong());
        } finally {
            site.update(new SiteConfigService.SiteConfigUpdate(false, "", null, null, null));
        }
    }

    @Test
    void migrationMovedLegacyAnnouncement() {
        // 测试库迁移时旧 announcement_text 为空，因此不应迁入数据；迁移 SQL 本身在 migrationSqlHandlesLegacyRows 中验证
        assertEquals(0, db.queryForObject("select count(*) from announcements where title = '网站公告'", Integer.class));
        assertEquals(1, db.queryForObject("select count(*) from site_configs where config_key = 'announcement_text'", Integer.class));
    }

    @Test
    void migrationSqlHandlesLegacyRows() throws Exception {
        String sql;
        try (var in = getClass().getResourceAsStream("/db/migration/V10__announcements.sql")) {
            sql = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        String insert = sql.substring(sql.indexOf("INSERT INTO announcements"));
        for (String[] c : new String[][]{{"true", "旧公告", "PUBLISHED"}, {"false", "旧公告", "OFFLINE"}, {"true", "   ", null}, {"false", "", null}}) {
            db.execute("drop table if exists mig_announcements");
            db.execute("create table mig_announcements (id bigint primary key auto_increment, title varchar(255) not null, content text not null, "
                    + "type varchar(16) not null default 'NORMAL', pinned tinyint(1) not null default 0, status varchar(16) not null default 'DRAFT', "
                    + "start_at datetime null, end_at datetime null, created_by bigint null, created_at datetime not null default current_timestamp, "
                    + "updated_at datetime not null default current_timestamp, published_at datetime null)");
            db.execute("drop table if exists mig_site_configs");
            db.execute("create table mig_site_configs (config_key varchar(64) primary key, config_value text)");
            db.update("insert into mig_site_configs values ('announcement_enabled', ?), ('announcement_text', ?)", c[0], c[1]);
            db.execute(insert.replace("INSERT INTO announcements", "INSERT INTO mig_announcements").replace("site_configs", "mig_site_configs"));
            List<Map<String, Object>> rows = db.queryForList("select title, content, type, status, published_at from mig_announcements");
            if (c[2] == null) { assertEquals(0, rows.size(), Arrays.toString(c)); continue; }
            assertEquals(1, rows.size(), Arrays.toString(c));
            assertEquals("网站公告", rows.get(0).get("title"));
            assertEquals("旧公告", rows.get(0).get("content"));
            assertEquals("NORMAL", rows.get(0).get("type"));
            assertEquals(c[2], rows.get(0).get("status"));
            assertEquals("PUBLISHED".equals(c[2]), rows.get(0).get("published_at") != null);
        }
        db.execute("drop table if exists mig_announcements");
        db.execute("drop table if exists mig_site_configs");
    }
    
    long publishedType(String title, String type, boolean pinned) throws Exception {
        long id = create(title, "内容 " + title, type, pinned);
        ok(call(HttpMethod.POST, "/admin/announcements/" + id + "/publish", adminJwt, null));
        return id;
    }

    @Test
    void publicConfigSummaryHasLatestPublishedAtRecentIdsAndLatestImportantId() throws Exception {
        JsonNode empty = ok(call(HttpMethod.GET, "/site/public-config", null, null)).data().path("announcements");
        assertTrue(empty.has("latestPublishedAt") && empty.path("latestPublishedAt").isNull(), empty.toString());
        assertEquals(0, empty.path("recentIds").size());
        assertTrue(empty.has("latestImportantId") && empty.path("latestImportantId").isNull(), empty.toString());

        List<Long> pinned = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            long id = publishedType("置顶" + i, "NORMAL", true);
            db.update("update announcements set published_at = ? where id = ?", com.foresight.domain.Times.now().minusDays(10 + i), id);
            pinned.add(id);
        }
        List<Long> normals = new ArrayList<>();
        for (int i = 0; i < 22; i++) {
            long id = publishedType("普通" + i, i == 5 ? "IMPORTANT" : "NORMAL", false);
            db.update("update announcements set published_at = ? where id = ?", com.foresight.domain.Times.now().minusHours(30 - i), id);
            normals.add(id);
        }
        long oldImportantPinned = publishedType("旧重要置顶", "IMPORTANT", true);
        db.update("update announcements set published_at = ? where id = ?", com.foresight.domain.Times.now().minusDays(20), oldImportantPinned);
        long offlineImportant = publishedType("下线重要", "IMPORTANT", false);
        ok(call(HttpMethod.POST, "/admin/announcements/" + offlineImportant + "/offline", adminJwt, null));

        JsonNode s = ok(call(HttpMethod.GET, "/site/public-config", null, null)).data().path("announcements");
        long newest = normals.get(21);
        String expected = db.queryForObject("select published_at from announcements where id = ?", java.time.LocalDateTime.class, newest)
                .atOffset(java.time.ZoneOffset.ofHours(8)).format(java.time.format.DateTimeFormatter.ISO_OFFSET_DATE_TIME);
        assertEquals(expected, s.path("latestPublishedAt").asText(), s.toString());
        List<Long> recent = new ArrayList<>();
        s.path("recentIds").forEach(n -> recent.add(n.asLong()));
        List<Long> want = new ArrayList<>();
        for (int i = 21; i >= 2; i--) want.add(normals.get(i));
        assertEquals(want, recent, "recentIds 按 published_at 倒序、不考虑置顶、最多 20 条");
        assertEquals(normals.get(5).longValue(), s.path("latestImportantId").asLong(), "latestImportantId 取最新发布的生效 IMPORTANT，不考虑置顶");
        assertEquals(pinned.get(0).longValue(), s.at("/latest/0/id").asLong());
    }

    @Test
    void publicListFiltersByType() throws Exception {
        long n = publishedType("普通", "NORMAL", false);
        long imp = publishedType("重要", "IMPORTANT", false);
        long m = publishedType("维护", "MAINTENANCE", false);
        for (var e : Map.of("NORMAL", n, "IMPORTANT", imp, "MAINTENANCE", m).entrySet()) {
            JsonNode d = ok(call(HttpMethod.GET, "/announcements?type=" + e.getKey(), null, null)).data();
            assertEquals(1, d.path("total").asInt(), d.toString());
            assertEquals(e.getValue().longValue(), d.at("/list/0/id").asLong());
        }
        assertEquals(3, ok(call(HttpMethod.GET, "/announcements", null, null)).data().path("total").asInt());
        assertEquals(3, ok(call(HttpMethod.GET, "/announcements?type=", null, null)).data().path("total").asInt());
        Res bad = call(HttpMethod.GET, "/announcements?type=URGENT", null, null);
        assertEquals(400, bad.status());
        assertEquals(40001, bad.code());
    }
}

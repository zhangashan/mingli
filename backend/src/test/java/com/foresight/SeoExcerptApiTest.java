package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

@SpringBootTest(properties = "app.seo.excerpts-location=classpath:seo-fixtures/excerpts.json")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SeoExcerptApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired JdbcTemplate db;
    @Autowired com.foresight.security.SecurityRateLimiter limiter;

    static final AtomicInteger SEQ = new AtomicInteger(300);

    record Who(long id, String jwt, String device, String ip) {}
    record Res(int status, JsonNode body) { JsonNode data() { return body.get("data"); } }

    @BeforeEach void before() { limiter.resetAll(); reset(); }
    @AfterEach void after() { reset(); limiter.resetAll(); }

    void reset() {
        db.update("update content_switches set hidden = false");
        db.update("delete from user_content_grants");
    }

    static Who anon() { int n = SEQ.incrementAndGet(); return new Who(0, null, "cg-" + UUID.randomUUID(), "10.143." + (n / 250 % 250) + "." + (n % 250)); }

    Res call(HttpMethod m, String path, Who w, Object body) throws Exception {
        var b = request(m, "/api/v1" + path).header("X-Real-IP", w.ip()).header("X-Device-Id", w.device());
        if (w.jwt() != null) b.header("Authorization", "Bearer " + w.jwt());
        if (body != null) b.contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body));
        MockHttpServletResponse r = mvc.perform(b).andReturn().getResponse();
        String s = r.getContentAsString(StandardCharsets.UTF_8);
        return new Res(r.getStatus(), s.isBlank() ? om.createObjectNode() : om.readTree(s));
    }

    JsonNode ok(HttpMethod m, String p, Who w, Object b) throws Exception {
        Res r = call(m, p, w, b);
        assertEquals(200, r.status(), r.body().toString());
        return r.data();
    }

    Who reg() throws Exception {
        Who g = anon();
        JsonNode d = ok(HttpMethod.POST, "/auth/register", g, Map.of("username", "g" + UUID.randomUUID().toString().replace("-", "").substring(0, 12),
                "password", "secret123", "phone", "168" + String.format("%08d", SEQ.incrementAndGet()), "deviceId", g.device()));
        return new Who(d.at("/user/id").asLong(), d.get("accessToken").asText(), g.device(), g.ip());
    }

    Who admin() throws Exception {
        Who g = anon();
        JsonNode d = ok(HttpMethod.POST, "/auth/login", g, Map.of("username", "admin", "password", "ForesightAdmin2026!"));
        return new Who(d.at("/user/id").asLong(), d.get("accessToken").asText(), g.device(), g.ip());
    }

    void grant(Who admin, Who u, String... cats) throws Exception {
        ok(HttpMethod.PUT, "/admin/users/" + u.id() + "/content-grants", admin, Map.of("categories", List.of(cats)));
    }


    static final String PAGE = "/books/yuanhaiziping/";
    @Autowired com.foresight.admin.ContentSwitchService content;

    MockHttpServletResponse raw(String page, Who w) throws Exception {
        var b = request(HttpMethod.GET, "/api/v1/site/seo-excerpts").header("X-Real-IP", w.ip()).header("X-Device-Id", w.device());
        if (page != null) b.param("page", page);
        if (w.jwt() != null) b.header("Authorization", "Bearer " + w.jwt());
        return mvc.perform(b).andReturn().getResponse();
    }

    JsonNode fetch(String page, Who w) throws Exception {
        var r = raw(page, w);
        String s = r.getContentAsString(StandardCharsets.UTF_8);
        assertEquals(200, r.getStatus(), s);
        JsonNode n = om.readTree(s);
        assertEquals(0, n.get("code").asInt());
        return n.get("data");
    }

    List<String> got(String page, Who w) throws Exception {
        List<String> out = new ArrayList<>();
        fetch(page, w).get("excerpts").forEach(e -> out.add(e.get("id").asText()));
        return out;
    }

    @Test
    void anonymousAndGuestAndInvalidLoginGetNothing() throws Exception {
        Who a = admin(), u = reg();
        grant(a, u, "SHENSHA", "HEALTH", "OTHER", "DISASTER");
        var r = raw(PAGE, anon());
        assertEquals(200, r.getStatus());
        assertFalse(r.getContentAsString(StandardCharsets.UTF_8).contains("测试神煞"));
        assertEquals(List.of(), got(PAGE, anon()));

        Who g = anon();
        String guest = ok(HttpMethod.POST, "/guest/session", g, null).get("guestToken").asText();
        var gr = mvc.perform(request(HttpMethod.GET, "/api/v1/site/seo-excerpts").param("page", PAGE)
                .header("X-Guest-Token", guest).header("X-Real-IP", g.ip())).andReturn().getResponse();
        assertEquals(200, gr.getStatus());
        assertEquals(0, om.readTree(gr.getContentAsString(StandardCharsets.UTF_8)).at("/data/excerpts").size());

        assertEquals(List.of(), got(PAGE, new Who(0, "invalid-token", g.device(), g.ip())));
        assertEquals(4, got(PAGE, u).size());
        try {
            db.update("update users set token_version = token_version + 1 where id = ?", u.id());
            assertEquals(List.of(), got(PAGE, u), "已失效的登录态按匿名处理");
            db.update("update users set token_version = token_version - 1 where id = ?", u.id());
            db.update("update users set status = 'DISABLED' where id = ?", u.id());
            assertEquals(List.of(), got(PAGE, u), "禁用账号按匿名处理");
            db.update("update users set status = 'ACTIVE', cancelled = true where id = ?", u.id());
            assertEquals(List.of(), got(PAGE, u), "注销账号按匿名处理");
        } finally {
            db.update("update users set status = 'ACTIVE', cancelled = false where id = ?", u.id());
        }
    }

    @Test
    void loggedInWithoutGrantGetsNothing() throws Exception {
        Who a = admin(), u = reg(), v = reg();
        assertEquals(List.of(), got(PAGE, u));
        assertEquals(List.of(), got(PAGE, a), "管理员也需要单独开放");
        grant(a, v, "SHENSHA");
        assertEquals(List.of(), got(PAGE, u), "他人的开放不影响当前用户");
    }

    @Test
    void grantedUserGetsOnlyVisibleCategorizedExcerptsOfThatPage() throws Exception {
        Who a = admin(), u = reg();
        grant(a, u, "SHENSHA");
        assertEquals(List.of("T-1"), got(PAGE, u));
        JsonNode d = fetch(PAGE, u);
        assertEquals(PAGE, d.get("page").asText());
        JsonNode e = d.at("/excerpts/0");
        assertEquals("测试神煞", e.get("title").asText());
        assertEquals("测试神煞原文", e.get("text").asText());
        assertEquals("SHENSHA", e.at("/categories/0").asText());
        assertEquals("《测试书》", e.get("source").asText());
        assertEquals(List.of("T-7"), got("/books/sanmingtonghui/", u));
        assertEquals(List.of(), got("/books/unknown/", u));

        grant(a, u, "SHENSHA", "HEALTH", "OTHER");
        assertEquals(List.of("T-1", "T-2", "T-3"), got(PAGE, u));
        assertEquals("《测试书》", fetch(PAGE, u).at("/excerpts/2/source").asText());
        grant(a, u, "SHENSHA", "DISASTER");
        assertEquals(List.of("T-1", "SUP-BZ-004"), got(PAGE, u));

        grant(a, u);
        assertEquals(List.of(), got(PAGE, u), "收回开放后立即不可见");
    }

    @Test
    void globalHideOverridesGrant() throws Exception {
        Who a = admin(), u = reg();
        grant(a, u, "SHENSHA", "HEALTH", "OTHER");
        db.update("update content_switches set hidden = true where category = 'SHENSHA'");
        assertEquals(List.of("T-2"), got(PAGE, u));
        db.update("update content_switches set hidden = false where category = 'SHENSHA'");
        assertEquals(List.of("T-1", "T-2", "T-3"), got(PAGE, u));
        db.update("update content_switches set hidden = true where category = 'OTHER'");
        assertEquals(List.of("T-1", "T-2"), got(PAGE, u));
    }

    @Test
    void pageIsNormalizedAndValidated() throws Exception {
        Who a = admin(), u = reg();
        grant(a, u, "SHENSHA");
        for (String p : List.of("/books/yuanhaiziping", "/books/yuanhaiziping/index.html", "/books/YuanHaiZiPing/", " /books/yuanhaiziping/ ")) {
            JsonNode d = fetch(p, u);
            assertEquals(PAGE, d.get("page").asText(), p);
            assertEquals(1, d.get("excerpts").size(), p);
        }
        List<String> bad = new ArrayList<>(List.of("", " ", "/", "/books/", "/books", "books/yuanhaiziping/",
                "../seo/excerpts.json", "/books/../yuanhaiziping/", "/books/./yuanhaiziping/", "/books/../../application.yml",
                "/books/%2e%2e/yuanhaiziping/", "/books//yuanhaiziping/",
                "https://example.com/books/yuanhaiziping/", "//example.com/books/yuanhaiziping/",
                "/books/yuanhaiziping/?x=1", "/books/yuanhaiziping/#x", "/books/yuanhaiziping/" + (char) 0,
                "/rules/content/categories.json", "/books/" + "a".repeat(200), "/books/a/b/c/d/e/", "/books/yuanhaiziping//",
                "/books/.." + (char) 92 + "yuanhaiziping/"));
        bad.add(null);
        for (String p : bad) {
            assertEquals(400, raw(p, u).getStatus(), String.valueOf(p));
            assertEquals(400, raw(p, anon()).getStatus(), String.valueOf(p));
        }
        var dup = mvc.perform(request(HttpMethod.GET, "/api/v1/site/seo-excerpts").param("page", PAGE, "/books/sanmingtonghui/"))
                .andReturn().getResponse();
        assertEquals(400, dup.getStatus());
    }

    @Test
    void responseIsNotCached() throws Exception {
        var r = raw(PAGE, anon());
        assertTrue(r.getHeader("Cache-Control").contains("no-store"));
        assertTrue(r.getHeaders("Vary").toString().contains("Authorization"));
    }

    @Test
    void missingOrMalformedDataReturnsEmpty() {
        var caller = new com.foresight.security.Caller(1L, null);
        var missing = new com.foresight.service.SeoExcerptService(content, new org.springframework.core.io.ClassPathResource("seo-fixtures/missing.json"));
        assertEquals(List.of(), missing.visible(PAGE, caller).excerpts());
        var samples = List.of("", "not json", "[]", "{}", "{'pages':{}}", "{'version':1,'pages':[]} {}",
                "{'version':2,'pages':[]}", "{'excerpts':[]}");
        for (String sample : samples) {
            String s = sample.replace((char) 39, (char) 34);
            var broken = new com.foresight.service.SeoExcerptService(content,
                    new org.springframework.core.io.ByteArrayResource(s.getBytes(StandardCharsets.UTF_8)));
            assertEquals(List.of(), broken.visible(PAGE, caller).excerpts(), s);
        }
    }
    @Test
    void loggedInFlagAndBundledExportAreConsistent() throws Exception {
        assertFalse(fetch(PAGE, anon()).get("loggedIn").asBoolean());
        Who a = admin(), u = reg();
        assertTrue(fetch(PAGE, u).get("loggedIn").asBoolean());
        assertFalse(fetch(PAGE, new Who(0, "invalid-token", u.device(), u.ip())).get("loggedIn").asBoolean());

        var caller = new com.foresight.security.Caller(u.id(), null);
        var bundled = new com.foresight.service.SeoExcerptService(content,
                new org.springframework.core.io.ClassPathResource("seo/excerpts.json"));
        // 后端打包的正式导出文件由前端构建生成；尚未导出时接口允许返回空列表。
        var resource = new org.springframework.core.io.ClassPathResource("seo/excerpts.json");
        if (!resource.exists()) {
            assertEquals(List.of(), bundled.visible(PAGE, caller).excerpts());
            return;
        }
        JsonNode root;
        try (var input = resource.getInputStream()) { root = om.readTree(input); }
        var all = com.foresight.output.ContentCatalog.INSTANCE.categories().stream()
                .map(com.foresight.output.ContentCatalog.Category::key).toArray(String[]::new);
        grant(a, u, all);
        int expectedTotal = 0, actualTotal = 0;
        for (JsonNode pg : root.get("pages")) {
            List<String> expected = new ArrayList<>();
            for (JsonNode e : pg.get("excerpts")) if (e.get("categories").size() > 0) expected.add(e.get("id").asText());
            List<String> actual = bundled.visible(pg.get("page").asText(), caller).excerpts().stream()
                    .map(com.foresight.service.SeoExcerptService.Excerpt::id).toList();
            assertEquals(expected, actual, pg.get("page").asText());
            expectedTotal += expected.size();
            actualTotal += actual.size();
        }
        assertEquals(expectedTotal, actualTotal);
    }

}

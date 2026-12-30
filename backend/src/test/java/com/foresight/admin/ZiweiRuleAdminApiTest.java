package com.foresight.admin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ZiweiRuleAdminApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired JdbcTemplate db;
    @Autowired ZiweiRuleAdminService service;
    @Autowired com.foresight.security.SecurityRateLimiter limiter;

    static final AtomicInteger SEQ = new AtomicInteger(300);
    record Who(long id, String jwt, String device, String ip) {}

    @AfterEach void after() {
        db.update("update content_switches set hidden = false");
        limiter.resetAll();
    }

    static Who anon() { int n = SEQ.incrementAndGet(); return new Who(0, null, "zw-" + UUID.randomUUID(), "10.151." + (n / 250 % 250) + "." + (n % 250)); }

    MockHttpServletResponse call(HttpMethod m, String path, Who w) throws Exception {
        var b = request(m, "/api/v1" + path).header("X-Real-IP", w.ip()).header("X-Device-Id", w.device());
        if (w.jwt() != null) b.header("Authorization", "Bearer " + w.jwt());
        return mvc.perform(b).andReturn().getResponse();
    }

    JsonNode body(MockHttpServletResponse r) throws Exception {
        String s = r.getContentAsString(StandardCharsets.UTF_8);
        return s.isBlank() ? om.createObjectNode() : om.readTree(s);
    }

    Who reg() throws Exception {
        Who g = anon();
        var b = request(HttpMethod.POST, "/api/v1/auth/register").header("X-Real-IP", g.ip()).header("X-Device-Id", g.device())
                .contentType(MediaType.APPLICATION_JSON)
                .content(om.writeValueAsString(Map.of("username", "z" + UUID.randomUUID().toString().replace("-", "").substring(0, 12),
                        "password", "secret123", "phone", "164" + String.format("%08d", SEQ.incrementAndGet()), "deviceId", g.device())));
        JsonNode d = body(mvc.perform(b).andReturn().getResponse()).get("data");
        return new Who(d.at("/user/id").asLong(), d.get("accessToken").asText(), g.device(), g.ip());
    }

    Who admin() throws Exception {
        Who g = anon();
        var b = request(HttpMethod.POST, "/api/v1/auth/login").header("X-Real-IP", g.ip()).header("X-Device-Id", g.device())
                .contentType(MediaType.APPLICATION_JSON)
                .content(om.writeValueAsString(Map.of("username", "admin", "password", "ForesightAdmin2026!")));
        JsonNode d = body(mvc.perform(b).andReturn().getResponse()).get("data");
        return new Who(d.at("/user/id").asLong(), d.get("accessToken").asText(), g.device(), g.ip());
    }

    JsonNode ok(String path, Who w) throws Exception {
        MockHttpServletResponse r = call(HttpMethod.GET, path, w);
        assertEquals(200, r.getStatus(), body(r).toString());
        return body(r).get("data");
    }

    static int registered(String category) {
        return (int) com.foresight.output.ContentCatalog.INSTANCE.entries().stream()
                .filter(e -> e.module().equals("ziwei") && e.categories().contains(category)).count();
    }

    @Test
    void requiresAdmin() throws Exception {
        for (String p : List.of("/admin/ziwei/rules", "/admin/ziwei/rules/summary", "/admin/ziwei/rules/ZW-QS-MING-ZI-001")) {
            assertEquals(401, call(HttpMethod.GET, p, anon()).getStatus(), p);
            assertEquals(403, call(HttpMethod.GET, p, reg()).getStatus(), p);
        }
    }

    @Test
    void listsFiltersAndSummarizes() throws Exception {
        Who a = admin();
        JsonNode d = ok("/admin/ziwei/rules?size=100", a);
        assertTrue(d.get("total").asInt() >= 374, d.toString());
        assertEquals(d.get("list"), d.get("items"));
        JsonNode s = d.get("summary");
        assertEquals(d.get("total").asInt(), s.get("total").asInt());
        assertTrue(s.get("modern").asInt() >= 325);
        assertTrue(s.get("stars").size() > 5);
        assertTrue(s.get("palaces").size() >= 12);

        JsonNode star = ok("/admin/ziwei/rules?star=" + enc("天机") + "&size=100", a);
        assertTrue(star.get("total").asInt() > 0);
        for (JsonNode r : star.get("list")) {
            boolean hit = false;
            for (JsonNode x : r.get("stars")) if (x.asText().equals("天机")) hit = true;
            assertTrue(hit, r.get("id").asText());
        }

        JsonNode palace = ok("/admin/ziwei/rules?palace=" + enc("夫妻宫") + "&size=100", a);
        assertTrue(palace.get("total").asInt() >= 28);

        JsonNode cat = ok("/admin/ziwei/rules?contentCategory=KIN_HARM&size=100", a);
        assertEquals(registered("KIN_HARM"), cat.get("total").asInt());

        JsonNode modern = ok("/admin/ziwei/rules?source=B3-M01&size=5", a);
        assertEquals(325, modern.get("total").asInt());
        JsonNode batch = ok("/admin/ziwei/rules?batch=batch1&size=100", a);
        assertEquals(49, batch.get("total").asInt());

        JsonNode kw = ok("/admin/ziwei/rules?keyword=ZW-QS-MING-ZI-001", a);
        assertEquals(1, kw.get("total").asInt());

        JsonNode module = ok("/admin/ziwei/rules?module=pattern&size=100", a);
        assertEquals(31, module.get("total").asInt());

        assertEquals(400, call(HttpMethod.GET, "/admin/ziwei/rules?hidden=maybe", a).getStatus());
        assertEquals(400, call(HttpMethod.GET, "/admin/ziwei/rules?page=-1", a).getStatus());
    }

    @Test
    void modernSourcesOnlyShowAnonymousCodes() throws Exception {
        Who a = admin();
        JsonNode d = ok("/admin/ziwei/rules?sourceType=MODERN&size=100", a);
        String all = d.toString() + ok("/admin/ziwei/rules/summary", a).toString();
        assertFalse(all.contains("星曜飞躔十二宫"), "不得出现现代著作书名");
        for (JsonNode r : d.get("list")) {
            assertTrue(r.get("modern").asBoolean());
            String label = r.get("sourceLabel").asText();
            if (r.get("id").asText().startsWith("ZW-B2B-")) {
                assertTrue(label.matches("B2B-M\\d+"), r.get("id").asText() + " " + label);
                assertEquals("batch2b", r.get("sourceBatch").asText());
            } else if (r.get("id").asText().startsWith("ZW-B3M01")) {
                assertEquals("B3-M01", label, r.get("id").asText());
                assertEquals("batch3", r.get("sourceBatch").asText());
            } else {
                assertTrue(label.matches("(B\\d{1,2}[A-Z]?-)?M\\d{1,3}"), r.get("id").asText() + " " + label);
            }
            for (JsonNode c : r.get("citations")) {
                assertEquals(label, c.get("book").asText());
                assertTrue(c.get("quote").isNull());
            }
            // 「紫微」模块标记不应让非紫微星的规则被归到紫微
            if (!r.get("title").asText().startsWith("紫微")) {
                for (JsonNode s : r.get("stars")) {
                    // 第二批A组中条件明确包含紫微的规则，可以归入紫微星。
                    if (r.get("id").asText().startsWith("ZW-B2A-")
                            && r.get("when").toString().contains("\"紫微\"")) continue;
                    assertNotEquals("紫微", s.asText(), r.get("id").asText());
                }
            }
        }
        JsonNode one = ok("/admin/ziwei/rules/ZW-B3M01-TJ-ZI-001", a);
        assertEquals("天机", one.get("stars").get(0).asText());
        assertEquals("子女宫", one.get("palaces").get(0).asText());
        assertTrue(one.get("condition").asText().contains("子女宫星曜含天机"), one.get("condition").asText());
    }

    @Test
    void batch2bAndBatch3UseMetaSourceIdsAndGenericConditions() throws Exception {
        Who a = admin();
        Map<String, Integer> counts = new TreeMap<>();
        JsonNode b2 = ok("/admin/ziwei/rules?batch=batch2b&size=100", a);
        assertEquals(59, b2.get("total").asInt());
        int generic = 0;
        for (JsonNode r : b2.get("list")) {
            String id = r.get("id").asText();
            String label = r.get("sourceLabel").asText();
            assertTrue(label.matches("B2B-M\\d+"), id + " " + label);
            assertEquals(label, r.get("sourceCode").asText(), id);
            assertEquals("batch2b", r.get("sourceBatch").asText(), id);
            for (JsonNode c : r.get("citations")) assertEquals(label, c.get("book").asText(), id);
            counts.merge(label, 1, Integer::sum);
            if (r.get("when").toString().contains("chart.exists")) {
                generic++;
                assertEquals("通用（不限命盘）", r.get("condition").asText(), id);
            }
        }
        assertEquals(34, generic);
        assertFalse(b2.toString().contains(ZiweiRuleAdminService.MODERN_UNKNOWN));
        for (JsonNode f : b2.get("summary").get("sources"))
            assertNotEquals(ZiweiRuleAdminService.MODERN_UNKNOWN, f.get("value").asText());

        JsonNode b3 = ok("/admin/ziwei/rules?batch=batch3&size=100", a);
        assertEquals(325, b3.get("total").asInt());
        for (int page = 0; page < 4; page++) {
            JsonNode part = ok("/admin/ziwei/rules?batch=batch3&size=100&page=" + page, a);
            for (JsonNode r : part.get("list")) {
                assertTrue(r.get("id").asText().startsWith("ZW-B3M01-"), "后台保留原始 id");
                assertEquals("B3-M01", r.get("sourceLabel").asText());
                assertEquals("batch3", r.get("sourceBatch").asText());
            }
        }
        assertEquals(counts.get("B2B-M01").intValue(), ok("/admin/ziwei/rules?source=B2B-M01&size=100", a).get("total").asInt());

        // 文件不带 batch 时，从 meta.sourceId 推出批次
        String prefix = "{\"id\":\"ZW-T-";
        String cond = "\",\"modern\":true,\"meta\":{\"sourceId\":\"";
        String suffix = "\"},\"citations\":[{\"book\":\"不知名著作\",\"quote\":null}],"
                + "\"when\":{\"all\":[{\"path\":\"chart.exists\",\"op\":\"eq\",\"value\":true}]},"
                + "\"then\":{\"title\":\"通用\",\"textTemplate\":\"x\",\"tags\":[],\"section\":\"overall\"}}";
        List<String> rows = new ArrayList<>();
        String[] codes = {"B2B-M01", "B3-M01", "B2A-M08"};
        for (int i = 0; i < codes.length; i++) rows.add(prefix + i + cond + codes[i] + suffix);
        ZiweiRuleAdminService svc = new ZiweiRuleAdminService(db, resolver(named("t.json", "[" + String.join(",", rows) + "]")));
        String[] batches = {"batch2b", "batch3", "batch2a"};
        for (int i = 0; i < codes.length; i++) {
            ZiweiRuleAdminService.RuleView x = svc.detail("ZW-T-" + i);
            assertEquals(codes[i], x.sourceLabel());
            assertEquals(batches[i], x.sourceBatch());
            assertEquals("通用（不限命盘）", x.condition());
            assertTrue(x.palaces().isEmpty());
            assertTrue(x.stars().isEmpty());
        }
    }

    @Test
    void hiddenReflectsContentSwitches() throws Exception {
        Who a = admin();
        JsonNode before = ok("/admin/ziwei/rules?hidden=true", a);
        assertEquals(0, before.get("total").asInt());
        db.update("update content_switches set hidden = true where category = 'KIN_HARM'");
        JsonNode hidden = ok("/admin/ziwei/rules?hidden=true&size=100", a);
        int kin = registered("KIN_HARM");
        assertEquals(kin, hidden.get("total").asInt());
        for (JsonNode r : hidden.get("list")) assertTrue(r.get("hidden").asBoolean());
        JsonNode visible = ok("/admin/ziwei/rules?hidden=false&size=1", a);
        assertEquals(hidden.get("summary").get("total").asInt() - kin, visible.get("total").asInt());
        assertEquals(kin, ok("/admin/ziwei/rules/summary", a).get("hidden").asInt());
    }

    @Test
    void detailAndMissing() throws Exception {
        Who a = admin();
        JsonNode d = ok("/admin/ziwei/rules/ZW-QS-MING-ZI-001", a);
        assertEquals("紫微在子", d.get("title").asText());
        assertEquals("古籍", d.get("sourceTypeName").asText());
        assertEquals("《紫微斗数全书》", d.get("sourceLabel").asText());
        assertTrue(d.get("palaces").toString().contains("命宫"));
        assertEquals(404, call(HttpMethod.GET, "/admin/ziwei/rules/NOPE", a).getStatus());
    }

    @Test
    void contentSwitchesIncludeZiweiModule() throws Exception {
        Who a = admin();
        JsonNode list = ok("/admin/content-switches", a);
        int ziwei = 0;
        for (JsonNode c : list) for (JsonNode m : c.get("modules")) if (m.get("module").asText().equals("ziwei")) {
            assertEquals("紫微斗数", m.get("name").asText());
            ziwei += m.get("count").asInt();
        }
        assertTrue(ziwei >= 105, "紫微条目 " + ziwei);
        JsonNode items = ok("/admin/content-switches/KIN_HARM/items", a).get("items");
        boolean found = false;
        for (JsonNode it : items) if (it.get("module").asText().equals("ziwei")) {
            found = true;
            assertEquals("紫微斗数", it.get("moduleName").asText());
            if (it.get("source") != null && it.get("id").asText().startsWith("ZW-B3")) assertEquals("不知名著作", it.get("source").asText());
        }
        assertTrue(found);
    }

    @Test
    void toleratesMissingBrokenAndArrayFiles() {
        ResourcePatternResolver empty = resolver();
        ZiweiRuleAdminService s0 = new ZiweiRuleAdminService(db, empty);
        assertEquals(0, s0.summary().total());
        assertFalse(s0.summary().warnings().isEmpty());

        String array = "[{\"id\":\"ZW-B2A-M08-STAR-ZIWEI\",\"name\":\"紫微的事业取象\",\"category\":\"star.career\",\"gender\":\"ANY\","
                + "\"when\":{\"all\":[{\"path\":\"focus.careerStars\",\"op\":\"contains\",\"value\":\"紫微\"}]},"
                + "\"then\":{\"title\":\"紫微主事\",\"textTemplate\":\"示例\",\"tags\":[\"紫微\"]},\"citations\":[{\"book\":\"B2A-M08\"}],\"contentCategories\":[]}]";
        String wrapped = "{\"batch\":\"batch2b\",\"items\":[{\"id\":\"ZW-T-1\",\"name\":\"示例\",\"modern\":true,"
                + "\"citations\":[{\"book\":\"某某现代著作\"}],\"then\":{\"textTemplate\":\"x\"}}]}";
        ZiweiRuleAdminService s1 = new ZiweiRuleAdminService(db, resolver(
                named("a.json", array), named("b.json", wrapped), named("bad.json", "{not json"), named("brightness.json", "{\"scoreMap\":{}}")));
        ZiweiRuleAdminService.Summary sum = s1.summary();
        assertEquals(2, sum.total());
        assertEquals(1, sum.skippedFiles());
        ZiweiRuleAdminService.RuleView b2a = s1.detail("ZW-B2A-M08-STAR-ZIWEI");
        assertEquals("B2A-M08", b2a.sourceLabel());
        assertEquals("batch2a", b2a.sourceBatch());
        ZiweiRuleAdminService.RuleView t = s1.detail("ZW-T-1");
        assertTrue(t.modern());
        assertEquals(ZiweiRuleAdminService.MODERN_UNKNOWN, t.sourceLabel());
        assertFalse(t.toString().contains("某某现代著作"));
        assertEquals("batch2b", t.sourceBatch());

        ZiweiRuleAdminService broken = new ZiweiRuleAdminService(db, new ResourcePatternResolver() {
            public Resource[] getResources(String p) throws IOException { throw new IOException("boom"); }
            public Resource getResource(String p) { return null; }
            public ClassLoader getClassLoader() { return null; }
        });
        assertEquals(0, broken.summary().total());
    }

    static Resource named(String name, String content) {
        return new ByteArrayResource(content.getBytes(StandardCharsets.UTF_8)) {
            @Override public String getFilename() { return name; }
        };
    }

    static ResourcePatternResolver resolver(Resource... rs) {
        return new ResourcePatternResolver() {
            public Resource[] getResources(String p) { return rs; }
            public Resource getResource(String p) { return null; }
            public ClassLoader getClassLoader() { return null; }
        };
    }

    static String enc(String s) { return s; }

    @Test
    void batch2aSourcesAreVisibleToAdmin() throws Exception {
        Who a = admin();
        JsonNode first = ok("/admin/ziwei/rules?batch=batch2a&size=100&page=0", a);
        assertEquals(131, first.get("total").asInt());
        Set<String> ids = new HashSet<>();
        for (int page = 0; page < 2; page++) {
            JsonNode part = ok("/admin/ziwei/rules?batch=batch2a&size=100&page=" + page, a);
            for (JsonNode r : part.get("list")) {
                String id = r.get("id").asText();
                assertTrue(ids.add(id), id);
                assertTrue(id.matches("ZW-B2A-[0-9]{3}"), id);
                String label = r.get("sourceLabel").asText();
                assertTrue(label.matches("B2A-M[0-9]{2}"), id + " " + label);
                assertEquals(label, r.get("sourceCode").asText(), id);
                assertEquals("batch2a", r.get("sourceBatch").asText(), id);
                if (r.get("when").toString().contains("\"chart.exists\""))
                    assertEquals("通用（不限命盘）", r.get("condition").asText(), id);
            }
        }
        assertEquals(131, ids.size());
        assertEquals("B2A-M08", service.detail("ZW-B2A-001").sourceLabel());
        assertEquals("B2A-M03", service.detail("ZW-B2A-093").sourceLabel());
    }
}

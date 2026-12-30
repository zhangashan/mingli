package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ZiweiApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired JdbcTemplate db;

    @AfterEach
    void cleanup() {
        db.update("update content_switches set hidden = false");
        db.update("delete from user_content_grants");
    }

    static final java.util.concurrent.atomic.AtomicInteger SEQ = new java.util.concurrent.atomic.AtomicInteger();

    /** 注册一个用户，并为其开放全部内容类别。 */
    String grantedUser() throws Exception {
        String name = "zw" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        String raw = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .header("X-Device-Id", "zw-" + UUID.randomUUID()).header("X-Real-IP", "10.77.1." + SEQ.incrementAndGet())
                        .content(om.writeValueAsString(Map.of("username", name, "password", "secret123",
                                "phone", "165" + String.format("%08d", SEQ.incrementAndGet() + 100), "deviceId", "zw-device-" + name))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode d = om.readTree(raw).path("data");
        long id = d.at("/user/id").asLong();
        for (String c : db.queryForList("select category from content_switches", String.class))
            db.update("insert into user_content_grants (user_id, category, granted_by, created_at) values (?, ?, 'test', now())", id, c);
        return d.get("accessToken").asText();
    }

    JsonNode reading(Map<String, Object> req, String jwt) throws Exception {
        var b = post("/api/v1/ziwei/reading").contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(req));
        if (jwt != null) b.header("Authorization", "Bearer " + jwt);
        return om.readTree(mvc.perform(b).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8)).path("data");
    }

    static boolean hasCategory(JsonNode reading) {
        for (JsonNode c : reading.path("conclusions")) if (c.path("contentCategories").size() > 0) return true;
        return false;
    }

    @Test
    void metaChartReadingAndContentSwitchesWorkEndToEnd() throws Exception {
        // 1. GET /api/v1/ziwei/meta
        String metaRaw = mvc.perform(get("/api/v1/ziwei/meta"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode meta = om.readTree(metaRaw).path("data");
        assertEquals("ziwei", meta.path("module").asText());
        assertEquals(564, meta.path("ruleCount").asInt());
        assertEquals(12, meta.path("palaceOrder").size());
        assertEquals(14, meta.path("mainStars").size());

        // 2. POST /api/v1/ziwei/chart
        Map<String, Object> req = Map.of(
                "birth", Map.of(
                        "calendarType", "SOLAR",
                        "year", 1995, "month", 6, "day", 15,
                        "hour", 14, "minute", 30, "gender", "MALE"),
                "options", Map.of("targetYear", 2026)
        );
        String chartRaw = mvc.perform(post("/api/v1/ziwei/chart")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(om.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode chart = om.readTree(chartRaw).path("data");
        assertEquals(12, chart.path("palaces").size());
        assertEquals(4, chart.path("sihua").size());
        assertEquals(12, chart.path("majorLimits").size());
        assertFalse(chart.path("fiveElementBureau").asText().isBlank());

        // 3. POST /api/v1/ziwei/reading：匿名访问者默认不开放任何类别，受控规则不展示
        JsonNode anon = reading(req, null);
        assertFalse(hasCategory(anon), "匿名访问者不应看到受控类别的紫微断语");

        // 3b. 已登录但未获开放的用户同样看不到受控类别
        String plain = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .header("X-Device-Id", "zw-plain").header("X-Real-IP", "10.77.2.1")
                        .content(om.writeValueAsString(Map.of("username", "zwplain" + SEQ.incrementAndGet(), "password", "secret123",
                                "phone", "166" + String.format("%08d", SEQ.incrementAndGet() + 200), "deviceId", "zw-plain-device-0001"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode ungranted = reading(req, om.readTree(plain).at("/data/accessToken").asText());
        assertEquals(anon.path("matchedCount").asInt(), ungranted.path("matchedCount").asInt());
        assertFalse(hasCategory(ungranted), "未获开放的用户不应看到受控类别的紫微断语");

        // 3c. 管理员为用户开放全部类别后，全局开关显示时全量命中
        String jwt = grantedUser();
        JsonNode full = reading(req, jwt);
        int fullCount = full.path("matchedCount").asInt();
        assertTrue(fullCount >= 20);
        assertTrue(fullCount > anon.path("matchedCount").asInt(), "开放后命中数应多于匿名");

        // 4. 打开 KIN_HARM 隐藏开关 -> 即使已开放，该用户再次请求也应过滤 KIN_HARM 规则
        db.update("update content_switches set hidden = true where category = 'KIN_HARM'");
        JsonNode hidden = reading(req, jwt);
        assertTrue(hidden.path("matchedCount").asInt() < fullCount, "开启 KIN_HARM 隐藏后命中数应减少");
        for (JsonNode c : hidden.path("conclusions")) {
            for (JsonNode cat : c.path("contentCategories")) {
                assertNotEquals("KIN_HARM", cat.asText());
            }
        }
    }

    @Test
    void batch2aIsAnonymousAndControlledRulesAreHiddenByDefault() throws Exception {
        JsonNode resource;
        try (var in = getClass().getResourceAsStream("/rules/ziwei/modern-batch2a.json")) {
            assertNotNull(in);
            resource = om.readTree(in);
        }
        assertEquals("batch2a", resource.path("batch").asText());
        assertEquals(131, resource.path("rules").size());
        java.util.Map<String, JsonNode> byId = new java.util.LinkedHashMap<>();
        int controlled = 0;
        java.util.regex.Pattern leak = java.util.regex.Pattern.compile(
                "B[0-9][A-Z]?-?M[0-9]+|sourceId|private-mapping", java.util.regex.Pattern.CASE_INSENSITIVE);
        for (JsonNode r : resource.path("rules")) {
            String id = r.path("id").asText();
            assertTrue(id.matches("ZW-B2A-[0-9]{3}"), id);
            assertNull(byId.put(id, r), id);
            assertTrue(r.path("meta").path("sourceId").asText().matches("B2A-M[0-9]{2}"), id);
            assertNotEquals("ZW-B2A-172", id, "从严暂缓的规则不应上线");
            var pub = (com.fasterxml.jackson.databind.node.ObjectNode) r.deepCopy();
            pub.remove("meta");
            assertFalse(leak.matcher(pub.toString()).find(), id + " " + pub);
            for (JsonNode c : r.path("citations")) {
                assertEquals("不知名著作", c.path("book").asText(), id);
                assertTrue(c.path("quote").isNull(), id);
            }
            if (r.path("contentCategories").size() > 0) {
                controlled++;
                var entry = com.foresight.output.ContentCatalog.INSTANCE.entry(id);
                assertNotNull(entry, "未登记内容类别: " + id);
                assertEquals("ziwei", entry.module(), id);
                java.util.Set<String> expected = new java.util.HashSet<>();
                r.path("contentCategories").forEach(c -> expected.add(c.asText()));
                assertEquals(expected, entry.categories(), id);
                var info = com.foresight.output.ContentDetails.INSTANCE.info(id);
                assertNotNull(info, id);
                assertEquals("不知名著作", info.source(), id);
                assertFalse(leak.matcher(info.toString()).find(), id);
            }
        }
        assertEquals(18, controlled);

        String jwt = grantedUser();
        long uid = db.queryForObject("select max(user_id) from user_content_grants", Long.class);

        java.util.Set<String> seenControlled = new java.util.HashSet<>();
        int seen = 0;
        for (int day = 1; day <= 28; day += 3) {
            Map<String, Object> req = Map.of(
                    "birth", Map.of("calendarType", "SOLAR", "year", 1995, "month", 6, "day", day,
                            "hour", 14, "minute", 30, "gender", day % 2 == 0 ? "FEMALE" : "MALE"),
                    "options", Map.of("targetYear", 2026));
            JsonNode anon = reading(req, null);
            java.util.Set<String> anonIds = new java.util.HashSet<>();
            for (String part : java.util.List.of("conclusions", "sections")) {
                JsonNode list = anon.path(part);
                if (part.equals("conclusions")) {
                    for (JsonNode c : list) {
                        anonIds.add(c.path("ruleId").asText());
                        JsonNode r = byId.get(c.path("ruleId").asText());
                        if (r != null) assertEquals(0, r.path("contentCategories").size(), c.toString());
                    }
                } else {
                    for (JsonNode s : list) for (JsonNode c : s.path("conclusions")) {
                        JsonNode r = byId.get(c.path("ruleId").asText());
                        if (r != null) assertEquals(0, r.path("contentCategories").size(), c.toString());
                    }
                }
            }
            String anonText = anon.toString();
            assertFalse(leak.matcher(anonText).find(), anonText);

            JsonNode full = reading(req, jwt);
            String fullText = full.toString();
            assertFalse(leak.matcher(fullText).find(), fullText);
            for (JsonNode c : full.path("conclusions")) {
                String id = c.path("ruleId").asText();
                JsonNode r = byId.get(id);
                if (r == null) continue;
                seen++;
                assertEquals("不知名著作", c.path("citations").path(0).path("book").asText(), id);
                if (r.path("contentCategories").size() > 0) {
                    seenControlled.add(id);
                    assertFalse(anonIds.contains(id), id);
                }
            }
        }
        assertTrue(seen > 0);
        assertTrue(seenControlled.contains("ZW-B2A-032"), "开放后应能看到第二批A组的通用受控规则");

        // 只开放单一类别时，其他类别及跨类别规则继续隐藏。
        db.update("delete from user_content_grants where user_id = ?", uid);
        db.update("insert into user_content_grants (user_id, category, granted_by, created_at) values (?, 'SHENSHA', 'test', now())", uid);
        Map<String, Object> req = Map.of("birth", Map.of("calendarType", "SOLAR", "year", 1995, "month", 6, "day", 15,
                "hour", 14, "minute", 30, "gender", "MALE"));
        JsonNode partial = reading(req, jwt);
        boolean sawShensha = false;
        for (JsonNode c : partial.path("conclusions")) {
            JsonNode r = byId.get(c.path("ruleId").asText());
            if (r == null) continue;
            for (JsonNode cat : r.path("contentCategories")) assertEquals("SHENSHA", cat.asText(), c.toString());
            if (r.path("contentCategories").size() > 0) sawShensha = true;
        }
        assertTrue(sawShensha);

        db.update("update content_switches set hidden = true where category = 'SHENSHA'");
        for (JsonNode c : reading(req, jwt).path("conclusions")) {
            JsonNode r = byId.get(c.path("ruleId").asText());
            if (r != null) assertEquals(0, r.path("contentCategories").size(), c.toString());
        }

        String meta = mvc.perform(get("/api/v1/ziwei/meta")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertFalse(leak.matcher(meta).find(), meta);
    }

    @Test
    void publicIdRewritingRemovesAllZiweiSourceCodePatterns() throws Exception {
        var method = com.foresight.controller.ZiweiController.class
                .getDeclaredMethod("publicConclusion", com.foresight.dto.Ziwei.Conclusion.class);
        method.setAccessible(true);
        String[][] cases = {
                {"ZW-B3M01-ZW-MING-001", "ZW-B3-ZW-MING-001"},
                {"ZW-B2A-M08-STAR-ZIWEI", "ZW-B2A-STAR-ZIWEI"},
                {"ZW-B2A-M08-STAR-ZIWEI".toLowerCase(), "zw-b2a-star-ziwei"},
                {"ZW-B2B-M01-METHOD-001", "ZW-B2B-METHOD-001"},
                {"ZW-B2AM08-001", "ZW-B2A-001"},
                {"ZW-M05-001", "ZW-001"},
                {"ZW-B2A-001", "ZW-B2A-001"},
                {"ZW-QS-MING-ZI-001", "ZW-QS-MING-ZI-001"}
        };
        for (String[] pair : cases) {
            var c = new com.foresight.dto.Ziwei.Conclusion(pair[0], "标题", "内容", "NEUTRAL", 0,
                    "overall", "test", java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of());
            var result = (com.foresight.dto.Ziwei.Conclusion) method.invoke(null, c);
            assertEquals(pair[1], result.ruleId(), pair[0]);
        }
    }
}

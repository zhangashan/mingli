package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.exception.RuleLoadException;
import com.foresight.security.SecurityRateLimiter;
import com.foresight.service.SiteConfigService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MeihuaApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired SecurityRateLimiter limiter;
    @Autowired SiteConfigService site;

    static final String DT = "2024-03-15T16:00";
    static final Map<String, Object> MANUAL = Map.of("method", "MANUAL", "topic", "QIU_CAI", "datetime", DT,
            "upperTrigram", 2, "lowerTrigram", 3, "movingLine", 1);

    JsonNode call(MockHttpServletRequestBuilder b, int status) throws Exception {
        var r = mvc.perform(b).andReturn().getResponse();
        String txt = r.getContentAsString(StandardCharsets.UTF_8);
        assertEquals(status, r.getStatus(), txt);
        return om.readTree(txt);
    }
    MockHttpServletRequestBuilder divine(Object body) throws Exception {
        return post("/api/v1/meihua/divine").contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body));
    }
    JsonNode ok(Object body) throws Exception {
        JsonNode n = call(divine(body), 200);
        assertEquals(0, n.get("code").asInt());
        return n.get("data");
    }
    static Map<String, Object> with(Object... kv) {
        Map<String, Object> m = new HashMap<>(MANUAL);
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }
    static void has(JsonNode n, String... keys) { for (String k : keys) assertTrue(n.has(k), "missing " + k + " in " + n); }

    @Test
    void metaEndpoints() throws Exception {
        JsonNode v = call(get("/api/v1/meta/meihua/version"), 200).get("data");
        assertEquals("meihua-1.1.0", v.get("ruleSetVersion").asText());
        assertEquals(401, v.get("ruleCount").asInt());
        assertEquals(8, v.get("trigramCount").asInt());
        assertEquals(64, v.get("hexagramCount").asInt());
        assertEquals(857, v.get("citationCount").asInt());
        assertEquals(84, v.at("/modules/tiYong").asInt());
        assertEquals(260, v.at("/modules/topics").asInt());
        assertEquals(57, v.at("/modules/yingqiAndWaiying").asInt());

        JsonNode t = call(get("/api/v1/meta/meihua/topics"), 200).get("data");
        assertEquals(19, t.size());
        assertEquals("GENERAL", t.get(0).get("code").asText());
        assertEquals("FEN_MU", t.get(18).get("code").asText());
        t.forEach(x -> {
            has(x, "code", "title", "ignoreTiYong");
            assertEquals(x.get("code").asText().equals("TIAN_SHI"), x.get("ignoreTiYong").asBoolean());
        });

        JsonNode g = call(get("/api/v1/meta/meihua/trigrams"), 200).get("data");
        assertEquals(8, g.size());
        assertEquals("乾", g.get(0).get("name").asText());
        assertEquals("011", g.get(4).get("binary").asText());
        assertTrue(g.get(0).at("/categories/people").size() > 6);
        assertTrue(g.get(0).get("citations").size() > 0);
    }

    @Test
    void allFiveMethods() throws Exception {
        List<Map<String, Object>> bodies = List.of(
                Map.of("method", "TIME", "topic", "GENERAL"),
                Map.of("method", "TIME", "lunarYear", 1964, "lunarMonth", 12, "lunarDay", 17, "lunarHour", 9),
                Map.of("method", "NUMBER", "num1", 3, "num2", 5),
                Map.of("method", "TEXT", "text", "今日动静如何"),
                Map.of("method", "DIRECTION", "objectTrigram", 1, "direction", "SE"),
                Map.of("method", "DIRECTION", "objectTrigram", "QIAN", "direction", "SE"),
                MANUAL);
        for (var b : bodies) {
            JsonNode d = ok(b);
            assertEquals(b.get("method"), d.get("method").asText());
            assertEquals("meihua-1.1.0", d.get("ruleSetVersion").asText());
            assertTrue(d.get("castTime").asText().endsWith("+08:00"));
            assertTrue(d.at("/sections/tiYong").size() > 0);
        }
        assertEquals("泽火革", ok(bodies.get(1)).at("/chart/benGua/fullName").asText());
        assertEquals("地风升", ok(bodies.get(3)).at("/chart/benGua/fullName").asText());
    }

    @Test
    void contractShape() throws Exception {
        JsonNode d = ok(with("question", "此事如何", "monthBranch", "午", "waiyingState", "WALKING", "waiyingDirection", "S", "waiyingColor", "RED"));
        has(d, "ruleSetVersion", "method", "topic", "topicTitle", "question", "castTime", "lunarInfo", "chart", "sections", "trigramInsights", "disclaimer");
        assertEquals("求财", d.get("topicTitle").asText());
        assertEquals("此事如何", d.get("question").asText());
        assertTrue(d.get("disclaimer").asText().contains("古籍研习"));
        JsonNode c = d.get("chart");
        has(c, "movingLine", "tiPosition", "yongPosition", "tiTrigram", "yongTrigram", "tiYongRelation", "monthSeason", "benGua", "huGua", "bianGua");
        assertEquals("UPPER", c.get("tiPosition").asText());
        assertEquals("LOWER", c.get("yongPosition").asText());
        has(c.get("tiYongRelation"), "code", "label", "level");
        has(c.get("monthSeason"), "branch", "element", "tiState");
        assertEquals("午", c.at("/monthSeason/branch").asText());
        for (String k : List.of("benGua", "huGua", "bianGua"))
            has(c.get(k), "key", "kingWenNumber", "name", "fullName", "binary", "upperTrigram", "lowerTrigram", "guaci", "summary", "plainText", "level", "keywords");
        for (String k : List.of("tiYong", "topicReadings", "yingqi", "waiying")) {
            JsonNode s = d.get("sections").get(k);
            assertTrue(s.isArray() && !s.isEmpty(), k);
            s.forEach(x -> {
                has(x, "ruleId", "title", "level", "text", "plainText", "citations");
                assertTrue(x.get("citations").size() > 0);
            });
        }
        has(d.get("trigramInsights"), "ti", "yong");
        assertEquals("兑", d.at("/trigramInsights/ti/name").asText());
    }

    @Test
    void weatherTopic() throws Exception {
        JsonNode d = ok(with("topic", "TIAN_SHI", "upperTrigram", 3, "lowerTrigram", 3, "movingLine", 2));
        assertEquals("天时", d.get("topicTitle").asText());
        assertEquals(0, d.at("/sections/tiYong").size());
        assertTrue(d.at("/sections/topicReadings").size() > 0);
    }

    @Test
    void guestAndUser() throws Exception {
        JsonNode a = ok(MANUAL);
        String guest = call(post("/api/v1/guest/session"), 200).at("/data/guestToken").asText();
        assertEquals(a, call(divine(MANUAL).header("X-Guest-Token", guest), 200).get("data"));
        String u = "m" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        String phone = "137" + String.format("%08d", Math.abs((long) u.hashCode()) % 100000000);
        String jwt = call(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(
                Map.of("username", u, "password", "secret123", "phone", phone, "deviceId", "dev-" + UUID.randomUUID()))), 200).at("/data/accessToken").asText();
        assertEquals(a, call(divine(MANUAL).header("Authorization", "Bearer " + jwt), 200).get("data"));
        assertEquals(40103, call(divine(MANUAL).header("X-Guest-Token", "invalid-token"), 401).get("code").asInt());
    }

    @Test
    void invalidInput() throws Exception {
        List<Map<String, Object>> cases = List.of(
                Map.of("topic", "GENERAL"), Map.of("method", "COIN"), with("topic", "NOPE"),
                with("upperTrigram", 0), with("upperTrigram", 9), with("lowerTrigram", 9), with("lowerTrigram", "X"),
                with("movingLine", 0), with("movingLine", 7), with("movingLine", null),
                with("question", "问".repeat(101)), with("monthBranch", "甲"), with("waiyingState", "FLY"),
                with("waiyingDirection", "UP"), with("waiyingColor", "PINK"),
                Map.of("method", "TEXT", "text", ""), Map.of("method", "TEXT", "text", "梅".repeat(21)),
                Map.of("method", "NUMBER", "num1", -1), Map.of("method", "NUMBER"),
                Map.of("method", "DIRECTION", "objectTrigram", 9, "direction", "N"),
                Map.of("method", "TIME", "lunarYear", 2024, "lunarMonth", 13, "lunarDay", 1, "lunarHour", 1));
        for (var c : cases) assertEquals(40001, call(divine(c), 400).get("code").asInt(), c.toString());
        assertEquals(40002, call(divine(with("datetime", "bad")), 400).get("code").asInt());
        ok(with("question", "问".repeat(100)));
        ok(Map.of("method", "TEXT", "text", "梅".repeat(20)));
    }

    @Test
    void rateLimited() throws Exception {
        String ip = "203.0.113.91";
        int n = 0;
        while (limiter.allowRequest(SecurityRateLimiter.Group.API, ip)) assertTrue(++n < 100000);
        var b = divine(MANUAL);
        b.with(r -> { r.setRemoteAddr(ip); return r; });
        assertEquals(42901, call(b, 429).get("code").asInt());
    }

    @Test
    void maintenance() throws Exception {
        site.update(new SiteConfigService.SiteConfigUpdate(null, null, true, null, null));
        try {
            assertEquals(50301, call(divine(MANUAL), 503).get("code").asInt());
            assertEquals(50301, call(get("/api/v1/meta/meihua/version"), 503).get("code").asInt());
        } finally {
            site.update(new SiteConfigService.SiteConfigUpdate(null, null, false, null, null));
        }
        ok(MANUAL);
    }

    @Test
    void startupFailsWithMissingLibrary(@TempDir Path dir) {
        Throwable t = assertThrows(Throwable.class, () -> new SpringApplicationBuilder(ForesightApplication.class)
                .profiles("test")
                .run("--server.port=0", "--foresight.meihua.location=" + dir.toUri(),
                        "--spring.datasource.url=jdbc:h2:mem:mhstartup;MODE=MySQL;DATABASE_TO_LOWER=TRUE"));
        while (t != null && !(t instanceof RuleLoadException)) t = t.getCause();
        assertNotNull(t);
        assertTrue(t.getMessage().contains("梅花易数"), t.getMessage());
    }
}

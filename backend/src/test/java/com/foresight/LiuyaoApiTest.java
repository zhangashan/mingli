package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.security.SecurityRateLimiter;
import com.foresight.service.SiteConfigService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LiuyaoApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired SecurityRateLimiter limiter;
    @Autowired SiteConfigService site;

    static final String DT = "2024-03-15T16:00";
    static final Map<String, Object> MANUAL = Map.of("method", "MANUAL", "topic", "WEALTH", "datetime", DT,
            "hexagramKey", "1-5", "movingLines", List.of(3));

    JsonNode call(MockHttpServletRequestBuilder b, int status) throws Exception {
        var r = mvc.perform(b).andReturn().getResponse();
        String txt = r.getContentAsString(StandardCharsets.UTF_8);
        assertEquals(status, r.getStatus(), txt);
        return om.readTree(txt);
    }
    MockHttpServletRequestBuilder divine(Object body) throws Exception {
        return post("/api/v1/liuyao/divine").contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body));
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

    static final List<String> TOPICS = List.of("GENERAL", "WEALTH", "CAREER", "MARRIAGE", "HOUSING", "TRAVEL", "LOST_ITEM",
            "STUDY", "COOPERATION", "HEALTH", "AUSPICIOUS_DATE", "ANNUAL");

    @Test
    void metaEndpoints() throws Exception {
        JsonNode v = call(get("/api/v1/meta/liuyao/version"), 200).get("data");
        assertEquals("liuyao-1.1.0", v.get("ruleSetVersion").asText());
        assertEquals(1745, v.get("ruleCount").asInt());
        assertEquals(64, v.get("hexagramCount").asInt());
        assertEquals(78, v.get("documentCount").asInt());
        assertEquals(174, v.at("/modules/wangshuaiDongbian").asInt());
        assertEquals(12, v.get("modules").size());

        JsonNode t = call(get("/api/v1/meta/liuyao/topics"), 200).get("data");
        assertEquals(12, t.size());
        for (int i = 0; i < 12; i++) {
            has(t.get(i), "code", "title", "defaultYongshen", "description");
            assertEquals(TOPICS.get(i), t.get(i).get("code").asText());
        }

        JsonNode r = call(get("/api/v1/meta/liuyao/reference"), 200).get("data");
        assertEquals(30, r.get("liushenLiuqin").size());
        assertEquals(6, r.get("yaowei").size());
        assertEquals(12, r.get("dizhi").size());
        assertEquals(5, r.get("wuxingIndustries").size());
        assertEquals(64, r.get("hexagrams").size());
    }

    @Test
    void allMethods() throws Exception {
        for (Map<String, Object> c : List.<Map<String, Object>>of(MANUAL,
                Map.of("method", "COIN", "coins", List.of(6, 7, 8, 9, 7, 8)), Map.of("method", "AUTO"),
                Map.of("method", "TIME", "datetime", DT), Map.of("method", "NUMBER", "num1", 3, "num2", 5, "num3", 2))) {
            JsonNode d = ok(c);
            assertEquals(c.get("method"), d.get("method").asText());
            assertEquals(6, d.at("/benGua/yaos").size());
        }
        assertEquals("GENERAL", ok(Map.of("method", "TIME")).get("topic").asText());
        assertTrue(ok(with("movingLines", null)).get("bianGua").isNull());
    }

    @Test
    void contractShape() throws Exception {
        JsonNode d = ok(with("question", "此事如何", "hexagramKey", "天风姤"));
        has(d, "ruleSetVersion", "method", "topic", "topicTitle", "question", "castTime", "ganzhi", "benGua", "bianGua", "guaShen", "yongshen", "sections", "disclaimer");
        has(d.get("ganzhi"), "year", "month", "day", "hour", "yueJian", "riChen", "xunKong");
        assertEquals(2, d.at("/ganzhi/xunKong").size());
        assertTrue(d.get("disclaimer").asText().contains("古籍研习"));
        for (String k : List.of("benGua", "bianGua")) {
            has(d.get(k), "key", "name", "fullName", "palace", "palaceElement", "shiYao", "yingYao", "isLiuChong", "isLiuHe", "youhun", "guihun", "yaos");
            for (JsonNode y : d.get(k).get("yaos"))
                has(y, "position", "yinYang", "isMoving", "changeTo", "najiaStem", "branch", "element", "liuqin", "liushen",
                        "isShi", "isYing", "isKong", "isYuePo", "isRiPo", "isAnDong", "changsheng");
        }
        assertFalse(d.at("/benGua/yaos/0").has("fushen"));
        assertEquals("妻财", d.at("/benGua/yaos/1/fushen/liuqin").asText());
        has(d.get("yongshen"), "liuqin", "position", "yuanshen", "jishen", "choushen", "wangshuai");
        for (String k : List.of("wangshuai", "dongbian", "topicReadings", "yingqi", "advanced", "xiangInsights", "alternatives")) {
            JsonNode s = d.get("sections").get(k);
            assertTrue(s.isArray() && !s.isEmpty(), k);
            s.forEach(x -> {
                for (String f : List.of("ruleId", "title", "level", "text", "plainText", "source", "quote")) assertFalse(x.get(f).asText().isBlank(), f);
            });
        }
    }

    @Test
    void topicsAndSchool() throws Exception {
        for (String t : TOPICS) {
            JsonNode d = ok(with("topic", t));
            assertEquals(t, d.get("topic").asText());
            assertTrue(d.at("/sections/xiangInsights").size() > 0);
        }
        assertEquals("LOST_ITEM", ok(with("topic", "lost_item")).get("topic").asText());
        JsonNode d = ok(with("school", "ZHU_CHENBIN", "yongshenOverride", "父母"));
        assertEquals("ZHU_CHENBIN", d.get("school").asText());
        assertEquals("父母", d.at("/yongshen/liuqin").asText());
    }

    @Test
    void methodTopicSchoolMatrix() throws Exception {
        List<Map<String, Object>> bases = List.of(Map.of("method", "COIN", "coins", List.of(9, 8, 7, 6, 7, 8)), Map.of("method", "AUTO"),
                Map.of("method", "TIME"), Map.of("method", "NUMBER", "num1", 8, "num2", 3, "num3", 5),
                Map.of("method", "MANUAL", "hexagramKey", "1-8", "movingLines", List.of(1, 5)));
        for (var base : bases) for (String t : TOPICS) for (String s : List.of("STANDARD", "ZHU_CHENBIN")) {
            Map<String, Object> q = new HashMap<>(base);
            q.putAll(Map.of("topic", t, "school", s, "datetime", DT));
            JsonNode d = call(divine(q).with(r -> { r.setRemoteAddr("203.0.113.93"); return r; }), 200).get("data");
            assertEquals(s, d.get("school").asText());
            d.get("sections").forEach(l -> {
                int n = 0;
                for (JsonNode c : l) if (!c.path("ruleId").asText().startsWith("SUP-")) n++;
                assertTrue(n <= 24);
            });
        }
    }

    @Test
    void batch3Contract() throws Exception {
        JsonNode v = call(get("/api/v1/meta/liuyao/version"), 200).get("data");
        assertEquals(1879, v.get("citationCount").asInt());
        assertEquals(1745, v.get("ruleQuoteCount").asInt());
        has(v.at("/moduleStats/coreB3"), "total", "evaluable", "reference");
        assertEquals(122, v.at("/triggerMapping/mapped").asInt());
        JsonNode d = ok(with("topic", "COOPERATION", "subscene", "纠纷调解", "dominantValue", "日", "isMajorMatter", true, "horizon", "近期"));
        assertEquals("纠纷调解", d.at("/context/subscenes/0").asText());
        assertEquals("REQUEST", d.at("/context/subsceneSource").asText());
        assertTrue(d.at("/context/isMajorMatter").asBoolean());
        int n = 0;
        for (JsonNode c : d.at("/sections/wangshuai")) {
            if (!c.get("ruleId").asText().startsWith("LY-B3")) { assertFalse(c.has("ocr")); continue; }
            has(c, "text", "book", "page", "pageType", "ocr", "relation", "relatedTo", "boardSide");
            assertTrue(c.get("page").isTextual());
            boolean classic = c.get("ruleId").asText().startsWith("LY-B3D");
            if (classic) has(c, "quote", "ocrNotice");
            else assertTrue(c.path("quote").asText("").isEmpty() && !c.has("ocrNotice"));
            assertEquals(classic, c.get("ocr").asBoolean());
            n++;
        }
        assertTrue(n > 0);
        for (var c : List.of(with("subscene", "不存在"), with("dominantValue", "周"), with("horizon", "很久")))
            assertEquals(40001, call(divine(c), 400).get("code").asInt());
    }

    @Test
    void invalidInput() throws Exception {
        List<Map<String, Object>> cases = new ArrayList<>(List.of(
                Map.of("topic", "GENERAL"), Map.of("method", "TEXT"), with("topic", "NOPE"), with("school", "OTHER"),
                with("hexagramKey", null), with("hexagramKey", "不存在"), with("movingLines", List.of(0)), with("movingLines", List.of(7)),
                with("question", "问".repeat(101)), with("yongshenOverride", "朋友"), with("gender", "X"),
                Map.of("method", "COIN"), Map.of("method", "COIN", "coins", List.of(7, 7)),
                Map.of("method", "COIN", "coins", List.of(7, 7, 7, 7, 7, 10)), Map.of("method", "NUMBER"),
                Map.of("method", "NUMBER", "num1", 0), Map.of("method", "NUMBER", "num2", 3)));
        for (var c : cases) assertEquals(40001, call(divine(c), 400).get("code").asInt(), c.toString());
        assertEquals(40002, call(divine(with("datetime", "bad")), 400).get("code").asInt());
        ok(with("question", "问".repeat(100)));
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
    void rateLimited() throws Exception {
        String ip = "203.0.113.92";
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
            assertEquals(50301, call(get("/api/v1/meta/liuyao/version"), 503).get("code").asInt());
        } finally {
            site.update(new SiteConfigService.SiteConfigUpdate(null, null, false, null, null));
        }
        ok(MANUAL);
    }

}

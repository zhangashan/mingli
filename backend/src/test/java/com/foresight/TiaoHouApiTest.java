package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.dto.Report;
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
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TiaoHouApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;

    static final Map<String, Object> SAMPLE = Map.of("calendarType", "SOLAR", "gender", "MALE", "solarDate", "1998-12-23", "birthTime", "20:30");

    JsonNode call(HttpMethod m, String path, String jwt, Object body, int status, int code) throws Exception {
        MockHttpServletRequestBuilder b = request(m, "/api/v1" + path);
        if (jwt != null) b.header("Authorization", "Bearer " + jwt);
        if (body != null) b.contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body));
        MvcResult r = mvc.perform(b).andReturn();
        String txt = r.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertEquals(status, r.getResponse().getStatus(), path + " -> " + txt);
        JsonNode n = om.readTree(txt);
        assertEquals(code, n.get("code").asInt(), path + " -> " + txt);
        return n.get("data");
    }

    JsonNode get(String p, String jwt) throws Exception { return call(HttpMethod.GET, p, jwt, null, 200, 0); }
    JsonNode post(String p, String jwt, Object body) throws Exception { return call(HttpMethod.POST, p, jwt, body, 200, 0); }
    JsonNode put(String p, String jwt, Object body) throws Exception { return call(HttpMethod.PUT, p, jwt, body, 200, 0); }

    String user() throws Exception {
        String id = UUID.randomUUID().toString().replace("-", "");
        String phone = "139" + String.format("%08d", Math.abs(id.hashCode()) % 100000000);
        return post("/auth/register", null, Map.of("username", "qt_" + id.substring(0, 10), "password", "secret123",
                "phone", phone, "deviceId", "dev-" + id)).get("accessToken").asText();
    }

    @Test
    void metaEndpointsExposeTiaoHou() throws Exception {
        JsonNode topics = get("/meta/topics", null);
        assertEquals(13, topics.size());
        JsonNode last = topics.get(topics.size() - 1);
        assertEquals("TIAO_HOU", last.get("topic").asText());
        assertEquals("穷通调候", last.get("name").asText());
        assertFalse(last.get("requiresYear").asBoolean());
        assertFalse(last.get("supportsSchool").asBoolean());

        JsonNode matrix = get("/meta/tiao-hou/matrix", null);
        assertEquals(120, matrix.size());
        JsonNode first = matrix.get(0);
        assertEquals("甲", first.get("dayStem").asText());
        assertEquals("寅", first.get("monthBranch").asText());
        assertEquals("正月", first.get("monthName").asText());
        assertEquals(List.of("丙", "癸"), List.of(first.at("/primaryStems/0").asText(), first.at("/primaryStems/1").asText()));
        assertTrue(first.has("secondaryStems") && first.has("tabooStems"));

        JsonNode ver = get("/meta/tiao-hou/version", null);
        assertEquals("1.0.0", ver.get("version").asText());
        assertEquals(808, ver.get("ruleCount").asInt());
        assertTrue(ver.get("loadedAt").asText().endsWith("+08:00"));
    }

    @Test
    void readingBatchHistoryFavoriteAndMaskedShare() throws Exception {
        String u = user();
        JsonNode d = post("/readings", u, Map.of("birth", SAMPLE, "topic", "TIAO_HOU", "targetYear", 2026));
        assertTrue(d.get("saved").asBoolean());
        long id = d.get("recordId").asLong();
        JsonNode rep = d.get("report");
        assertEquals("TIAO_HOU", rep.get("topic").asText());
        assertEquals("穷通调候", rep.get("topicName").asText());
        assertEquals(2026, rep.get("targetYear").asInt());
        assertEquals("1.0.0", rep.get("ruleSetVersion").asText());
        assertEquals("FAIR", rep.at("/summary/level").asText());
        assertEquals("甲", rep.at("/tiaoHou/dayStem").asText());
        assertEquals("子", rep.at("/tiaoHou/monthBranch").asText());
        assertEquals("LATE", rep.at("/tiaoHou/monthHalf").asText());
        assertEquals(59, rep.at("/tiaoHou/score").asInt());
        assertEquals("平", rep.at("/tiaoHou/grade").asText());
        assertEquals("丙午", rep.at("/tiaoHou/year/ganZhi").asText());
        assertEquals(2026, rep.at("/tiaoHou/year/year").asInt());
        assertFalse(rep.has("yearInfo"));
        assertFalse(rep.has("decadeInfo"));
        assertEquals("QT-MATRIX-JIA-11", rep.at("/sections/0/conclusions/0/ruleId").asText());
        assertTrue(rep.get("notices").toString().contains("以下按调候总表判断"));

        // 读取详情、按 topic 与 keyword 过滤、收藏
        assertEquals("TIAO_HOU", get("/readings/" + id, u).at("/report/topic").asText());
        assertEquals(1, get("/readings?topic=TIAO_HOU", u).get("total").asInt());
        assertEquals(1, get("/readings?keyword=穷通调候", u).get("total").asInt());
        assertTrue(put("/readings/" + id + "/favorite", u, Map.of("favorite", true)).get("favorite").asBoolean());
        assertEquals(1, get("/readings?topic=TIAO_HOU&favorite=true", u).get("total").asInt());

        // 分享脱敏（birthVisible=false）：隐藏大运公历起止年份，避免反推出生年份
        String tok = post("/readings/" + id + "/share", u, Map.of()).get("shareToken").asText();
        JsonNode shared = get("/share/" + tok, null);
        assertFalse(shared.get("birthVisible").asBoolean());
        assertTrue(shared.at("/chart/calendar/solarDateTime").isNull());
        for (JsonNode dec : shared.at("/report/tiaoHou/decades")) {
            assertTrue(dec.get("startYear").isNull(), dec.toString());
            assertTrue(dec.get("endYear").isNull(), dec.toString());
            assertFalse(dec.get("ganZhi").asText().isBlank());
        }
        assertEquals("丙午", shared.at("/report/tiaoHou/year/ganZhi").asText());

        // 批量推算含 TIAO_HOU，其他专项无 tiaoHou 字段
        JsonNode batch = post("/readings/batch", u, Map.of("birth", SAMPLE, "topics", List.of("OVERALL", "TIAO_HOU"), "save", false));
        assertFalse(batch.at("/results/0/report").has("tiaoHou"));
        assertTrue(batch.at("/results/1/report").has("tiaoHou"));
        assertTrue(batch.at("/results/1/report/tiaoHou/year").isNull());
        assertTrue(batch.at("/results/1/report/targetYear").isNull());

        // targetYear 越界校验
        call(HttpMethod.POST, "/readings", u, Map.of("birth", SAMPLE, "topic", "TIAO_HOU", "targetYear", 1800, "save", false), 400, 40001);

        // 直接输入八字无日期：正常推算且跳过 monthHalf
        Map<String, Object> hitBirth = Map.of("calendarType", "PILLARS", "gender", "MALE",
                "pillars", Map.of("year", "庚寅", "month", "戊子", "day", "甲子", "hour", "丁卯"));
        JsonNode hit = post("/readings", null, Map.of("birth", hitBirth, "topic", "TIAO_HOU", "save", false)).get("report");
        assertTrue(hit.at("/tiaoHou/monthHalf").isNull());
        assertEquals(94, hit.at("/tiaoHou/score").asInt());
        assertEquals("GOOD", hit.at("/summary/level").asText());
        assertEquals("QT-JIA-11-01", hit.at("/sections/1/conclusions/0/ruleId").asText());
        assertEquals("吉", hit.at("/sections/1/conclusions/0/grade").asText());
        assertEquals("primary_complete", hit.at("/sections/1/conclusions/0/category").asText());

        // 序列化往返与旧 Report 兼容
        Report parsed = om.treeToValue(rep, Report.class);
        assertEquals(59, parsed.tiaoHou().score());
    }
}

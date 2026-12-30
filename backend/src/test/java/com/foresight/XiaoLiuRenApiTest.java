package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class XiaoLiuRenApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;

    JsonNode call(MockHttpServletRequestBuilder b, int status) throws Exception {
        var r = mvc.perform(b).andReturn().getResponse();
        String txt = r.getContentAsString(StandardCharsets.UTF_8);
        assertEquals(status, r.getStatus(), txt);
        return om.readTree(txt);
    }

    MockHttpServletRequestBuilder divine(Object body) throws Exception {
        return post("/api/v1/xiaoliuren/divine").contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body));
    }

    static final Map<String, Object> BODY = Map.of("mode", "TIME", "topic", "WEALTH", "gender", "MALE",
            "moment", Map.of("calendarType", "SOLAR", "solarDate", "2010-07-20", "time", "20:00"));

    @Test
    void metaIsPublic() throws Exception {
        JsonNode d = call(get("/api/v1/xiaoliuren/meta"), 200).get("data");
        assertEquals("不知名著作", d.get("book").asText());
        assertEquals(6, d.get("palaces").size());
        assertEquals(6, d.get("modes").size());
        // 匿名访问者未获内容类别开放，只为补录开设的专题不展示
        assertEquals(29, d.get("topics").size());
    }

    @Test
    void divineWorksForAnonymousGuestAndUser() throws Exception {
        JsonNode a = call(divine(BODY), 200).get("data");
        assertEquals(6, a.get("cells").size());
        assertEquals("大安", a.at("/steps/1/palace").asText());
        String guest = call(post("/api/v1/guest/session"), 200).at("/data/guestToken").asText();
        assertEquals(a, call(divine(BODY).header("X-Guest-Token", guest), 200).get("data"));
        String u = "x" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        String phone = "139" + String.format("%08d", Math.abs(u.hashCode()) % 100000000);
        String jwt = call(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(
                Map.of("username", u, "password", "secret123", "phone", phone, "deviceId", "dev-" + UUID.randomUUID()))), 200).at("/data/accessToken").asText();
        assertEquals(a, call(divine(BODY).header("Authorization", "Bearer " + jwt), 200).get("data"));
    }

    @Test
    void validationErrors() throws Exception {
        assertEquals(40001, call(divine(Map.of("mode", "NUMBER", "number", "-3")), 400).get("code").asInt());
        call(divine(Map.of("mode", "WHAT")), 400);
        assertEquals(40001, call(divine(Map.of("mode", "TIME", "topic", "X")), 400).get("code").asInt());
        assertEquals(40002, call(divine(Map.of("mode", "TIME", "moment", Map.of("calendarType", "SOLAR", "solarDate", "bad"))), 400).get("code").asInt());
    }

    @Test
    void strokes() throws Exception {
        JsonNode d = call(get("/api/v1/xiaoliuren/strokes").param("text", "吉"), 200).get("data");
        assertEquals(6, d.at("/strokes/0").asInt());
    }
}

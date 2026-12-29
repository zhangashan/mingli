package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.quota.ReadingGate;
import com.foresight.security.SecurityRateLimiter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CeziApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired ReadingGate gate;
    @Autowired SecurityRateLimiter limiter;
    String device = UUID.randomUUID().toString();

    @BeforeEach void on() { gate.setEnabled(true); limiter.resetAll(); }
    @AfterEach void off() { gate.setEnabled(false); }

    MockHttpServletResponse call(Map<String, Object> body, String pass) throws Exception {
        var b = post("/api/v1/meihua/cezi").contentType(MediaType.APPLICATION_JSON).header("X-Device-Id", device)
                .content(om.writeValueAsString(body));
        if (pass != null) b.header("X-Reading-Pass", pass);
        return mvc.perform(b).andReturn().getResponse();
    }
    JsonNode json(MockHttpServletResponse r) throws Exception { return om.readTree(r.getContentAsString(StandardCharsets.UTF_8)); }

    @Test
    void metaIsFreeAndQuotesAreShown() throws Exception {
        var meta = mvc.perform(get("/api/v1/meihua/cezi/meta")).andReturn().getResponse();
        assertEquals(200, meta.getStatus());
        assertNull(meta.getHeader("X-Quota-Remaining"));
        assertEquals(650, json(meta).at("/data/counts/total").asInt());

        var r = call(Map.of("text", "清", "topic", "GENERAL", "datetime", "2024-03-15T16:00"), null);
        assertEquals(200, r.getStatus());
        JsonNode d = json(r).get("data");
        assertEquals("MEIHUA", d.get("module").asText());
        assertEquals("meihua-1.1.0", d.get("ruleSetVersion").asText());
        JsonNode c = d.at("/glyphs/0/glyphReadings/0/citations/0");
        assertEquals("《梅花易数》（邵雍）", c.get("book").asText());
        assertEquals("卷四", c.get("volume").asText());
        assertTrue(c.get("quote").asText().startsWith("清字"));
        assertFalse(d.toString().contains(".pdf"));
    }

    @Test
    void chargesOnceAndFreeTopicSwitch() throws Exception {
        assertEquals(400, call(Map.of("text", "abc"), null).getStatus());
        var first = call(Map.of("text", "安", "datetime", "2024-03-15T16:00"), null);
        assertEquals("2", first.getHeader("X-Quota-Remaining"));
        String pass = first.getHeader("X-Reading-Pass");
        String at = json(first).at("/data/castTime").asText();
        var again = call(Map.of("text", "安", "topic", "WEALTH", "datetime", at), pass);
        assertEquals(200, again.getStatus());
        assertNull(again.getHeader("X-Quota-Remaining"));
        assertEquals("1", call(Map.of("text", "宁", "datetime", at), pass).getHeader("X-Quota-Remaining"));
        assertEquals("0", call(Map.of("text", "和"), null).getHeader("X-Quota-Remaining"));
        assertEquals(200, call(Map.of("text", "安", "topic", "HEALTH", "datetime", at), pass).getStatus());
        var none = call(Map.of("text", "春", "datetime", at), pass);
        assertEquals(403, none.getStatus());
        assertEquals(40305, json(none).get("code").asInt());
        assertEquals(403, call(Map.of("text", "春"), null).getStatus());
    }
}

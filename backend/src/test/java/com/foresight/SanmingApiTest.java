package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.security.SecurityRateLimiter;
import com.foresight.service.SiteConfigService;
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
class SanmingApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired SecurityRateLimiter limiter;
    @Autowired SiteConfigService site;

    static final Map<String, Object> BIRTH = Map.of("calendarType", "PILLARS", "gender", "MALE", "birthYear", 1998,
            "pillars", Map.of("year", "戊寅", "month", "甲子", "day", "甲辰", "hour", "甲戌"));
    static final Map<String, Object> NO_HOUR = Map.of("calendarType", "PILLARS", "gender", "MALE", "hourUnknown", true,
            "pillars", Map.of("year", "戊寅", "month", "甲子", "day", "甲辰"));
    static final int Y1964 = 1964; // 甲辰

    JsonNode call(HttpMethod m, String path, String guest, Object body, int status, int code) throws Exception {
        return call(m, path, guest, body, status, code, null);
    }

    JsonNode call(HttpMethod m, String path, String guest, Object body, int status, int code, String ip) throws Exception {
        MockHttpServletRequestBuilder b = request(m, "/api/v1" + path);
        if (guest != null) b.header("X-Guest-Token", guest);
        if (ip != null) b.with(r -> { r.setRemoteAddr(ip); return r; });
        if (body != null) b.contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body));
        MvcResult r = mvc.perform(b).andReturn();
        String txt = r.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertEquals(status, r.getResponse().getStatus(), path + " -> " + txt);
        JsonNode n = om.readTree(txt);
        assertEquals(code, n.get("code").asInt(), path + " -> " + txt);
        return n.get("data");
    }
    JsonNode post(String p, String g, Object body) throws Exception { return call(HttpMethod.POST, p, g, body, 200, 0); }
    JsonNode bad(String g, Object body, int status, int code) throws Exception { return call(HttpMethod.POST, "/readings/sanming", g, body, status, code); }
    String guest() throws Exception { return post("/guest/session", null, null).get("guestToken").asText(); }
    long saved(String g, Object birth) throws Exception { return post("/readings", g, Map.of("birth", birth, "topic", "OVERALL")).get("recordId").asLong(); }

    static Set<String> keys(JsonNode n) { Set<String> s = new TreeSet<>(); n.fieldNames().forEachRemaining(s::add); return s; }
    static JsonNode sanmingSection(JsonNode rep) {
        for (JsonNode s : rep.get("sections")) if (s.get("key").asText().equals("sanming_topics")) return s;
        return null;
    }
    static Map<String, Object> with(Map<String, Object> m, String k, Object v) { Map<String, Object> o = new HashMap<>(m); o.put(k, v); return o; }

    @Test
    void version() throws Exception {
        JsonNode v = call(HttpMethod.GET, "/meta/sanming/version", null, null, 200, 0);
        assertEquals("sanming-1.0.0", v.get("version").asText());
        assertEquals(1815, v.get("ruleCount").asInt());
        assertEquals(1815, v.get("citationCount").asInt());
        assertTrue(v.get("loadedAt").asText().endsWith("+08:00"));
        Map<String, Integer> m = new LinkedHashMap<>();
        v.get("modules").forEach(x -> m.put(x.get("module").asText(), x.get("ruleCount").asInt()));
        assertEquals(Map.of("day_hour", 1403, "nayin", 198, "special_patterns", 50, "topics", 164), m);
    }

    @Test
    void standaloneContract() throws Exception {
        String g = guest();
        long id = saved(g, BIRTH);
        JsonNode d = post("/readings/sanming", g, Map.of("chartId", String.valueOf(id)));
        assertEquals(Set.of("ruleSetVersion", "modules", "notices"), keys(d));
        assertEquals("sanming-1.0.0", d.get("ruleSetVersion").asText());
        assertTrue(d.get("notices").isArray());

        JsonNode dh = d.at("/modules/0"), ny = d.at("/modules/1"), sp = d.at("/modules/2");
        assertEquals(Set.of("module", "title", "form", "available", "key", "layers"), keys(dh));
        assertEquals("甲辰-甲戌", dh.get("key").asText());
        assertTrue(dh.get("available").asBoolean());
        assertEquals(3, dh.get("layers").size());
        Set<String> layers = new HashSet<>();
        for (JsonNode l : dh.get("layers")) {
            assertEquals(Set.of("layer", "title", "conclusions"), keys(l));
            layers.add(l.get("layer").asText());
        }
        assertEquals(Set.of("stem_hour", "combo", "combo_cond"), layers);

        assertEquals(Set.of("module", "title", "form", "pillars", "conclusions"), keys(ny));
        assertEquals(Set.of("position", "ganZhi", "nayin", "element", "relation"), keys(ny.at("/pillars/0")));
        assertTrue(ny.at("/pillars/0/relation").isNull());
        assertEquals("GENERATED_BY_YEAR", ny.at("/pillars/1/relation").asText());
        assertEquals(Set.of("module", "title", "form", "conclusions"), keys(sp));

        JsonNode c = ny.at("/conclusions/0");
        assertEquals(Set.of("ruleId", "title", "text", "plainText", "polarity", "level", "tags", "school", "citations", "module", "category"), keys(c));
        assertEquals("卷一", c.at("/citations/0/volume").asText());
        assertEquals("《三命通会》", c.at("/citations/0/book").asText());
        assertEquals(c.at("/citations/0/quote"), c.get("text"));

        assertEquals(d, post("/readings/sanming", g, Map.of("chartId", id, "modules", List.of())));
        assertEquals(d, post("/readings/sanming", g, Map.of("birth", BIRTH)));
        JsonNode one = post("/readings/sanming", g, Map.of("chartId", id, "modules", List.of("special_patterns")));
        assertEquals(1, one.get("modules").size());
        assertEquals("special_patterns", one.at("/modules/0/module").asText());
        // 只读，不新增记录
        assertEquals(1, call(HttpMethod.GET, "/readings", g, null, 200, 0).get("total").asInt());
    }

    @Test
    void missingHour() throws Exception {
        String g = guest();
        JsonNode d = post("/readings/sanming", g, Map.of("chartId", saved(g, NO_HOUR)));
        assertFalse(d.at("/modules/0/available").asBoolean(true));
        assertTrue(d.at("/modules/0/key").isNull());
        assertTrue(d.at("/notices/0").asText().contains("出生时辰"));
        assertEquals(3, d.at("/modules/1/pillars").size());
        assertEquals(0, d.at("/modules/2/conclusions").size());
    }

    @Test
    void validationAndOwnership() throws Exception {
        String owner = guest(), other = guest();
        long id = saved(owner, BIRTH);
        bad(other, Map.of("chartId", id), 403, 40301);
        bad(null, Map.of("chartId", id), 401, 40101);
        bad(owner, Map.of("chartId", 99999999L), 404, 40401);
        bad(owner, Map.of(), 400, 40001);
        bad(owner, Map.of("chartId", "abc"), 400, 40001);
        bad(owner, Map.of("chartId", id, "modules", List.of("topics")), 400, 40001);
        bad(owner, Map.of("chartId", id, "modules", List.of("")), 400, 40001);
        bad(owner, Map.of("chartId", id, "birth", BIRTH), 400, 40001);

        long pid = post("/profiles", owner, Map.of("name", "档案", "relation", "SELF", "birth", BIRTH)).get("id").asLong();
        assertEquals("甲辰-甲戌", post("/readings/sanming", owner, Map.of("profileId", pid)).at("/modules/0/key").asText());
        bad(other, Map.of("profileId", pid), 403, 40301);
    }

    @Test
    void interceptorsApply() throws Exception {
        String ip = "203.0.113.77";
        int n = 0;
        while (limiter.allowRequest(SecurityRateLimiter.Group.API, ip)) assertTrue(++n < 100000);
        call(HttpMethod.POST, "/readings/sanming", null, Map.of("birth", BIRTH), 429, 42901, ip);

        site.update(new SiteConfigService.SiteConfigUpdate(null, null, true, null, null));
        try {
            bad(null, Map.of("birth", BIRTH), 503, 50301);
        } finally {
            site.update(new SiteConfigService.SiteConfigUpdate(null, null, false, null, null));
        }
        post("/readings/sanming", null, Map.of("birth", BIRTH));
    }

    @Test
    void toggleSingle() throws Exception {
        Map<String, Object> req = Map.of("birth", BIRTH, "topic", "OVERALL", "save", false);
        JsonNode def = post("/readings", null, req).get("report");
        assertEquals(def, post("/readings", null, with(req, "includeSanming", false)).get("report"));
        assertNull(sanmingSection(def));
        assertFalse(def.has("sanming"));
        assertFalse(def.toString().contains("三命通会"));
        assertFalse(def.at("/sections/0/conclusions/0/citations/0").has("volume"));

        JsonNode on = post("/readings", null, with(req, "includeSanming", true)).get("report");
        JsonNode s = sanmingSection(on);
        assertNotNull(s);
        assertEquals("topics", s.at("/conclusions/0/module").asText());
        assertFalse(on.toString().contains("SMTH-DH-") || on.toString().contains("SMTH-NY-") || on.toString().contains("SMTH-SP-"));
        assertTrue(Math.abs(on.at("/sanming/scoreDelta").asInt()) <= 2);

        String g = guest();
        JsonNode r = post("/readings", g, Map.of("birth", BIRTH, "topic", "YEAR", "targetYear", Y1964, "includeSanming", true));
        assertTrue(r.at("/report/sanming/merged").toString().contains("SMTH-TP-SY-Y06"));
        JsonNode back = call(HttpMethod.GET, "/readings/" + r.get("recordId").asLong(), g, null, 200, 0).get("report");
        assertEquals(r.get("report"), back);
    }

    @Test
    void toggleBatch() throws Exception {
        Map<String, Object> req = Map.of("birth", BIRTH, "topics", List.of("OVERALL", "YEAR", "DECADE", "PERSONALITY", "TIAO_HOU"),
                "targetYear", 2028, "decadeIndex", 3, "save", false);
        JsonNode def = post("/readings/batch", null, req).get("results");
        assertEquals(def, post("/readings/batch", null, with(req, "includeSanming", false)).get("results"));
        for (JsonNode i : def) { assertFalse(i.get("report").has("sanming")); assertNull(sanmingSection(i.get("report"))); }

        JsonNode on = post("/readings/batch", null, with(req, "includeSanming", true)).get("results");
        assertEquals(5, on.size());
        assertNotNull(sanmingSection(on.at("/0/report")));
        for (int i = 0; i < 4; i++) {
            assertEquals("sanming-1.0.0", on.at("/" + i + "/report/sanming/ruleSetVersion").asText());
            assertTrue(Math.abs(on.at("/" + i + "/report/sanming/scoreDelta").asInt()) <= 2);
        }
        assertTrue(on.at("/3/report/sanming/merged").toString().contains("SMTH-TP-DM-01"));
        assertEquals(def.get(4), on.get(4));
    }
}

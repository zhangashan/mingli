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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class HepanApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired ReadingGate gate;
    @Autowired SecurityRateLimiter limiter;
    @Autowired org.springframework.jdbc.core.JdbcTemplate db;

    static final Map<String, Object> A = Map.of("calendarType", "SOLAR", "gender", "FEMALE", "solarDate", "1992-03-08", "birthTime", "10:30");
    static final Map<String, Object> B = Map.of("calendarType", "SOLAR", "gender", "FEMALE", "solarDate", "1994-08-19", "birthTime", "16:00");
    static final Map<String, Object> C = Map.of("calendarType", "SOLAR", "gender", "MALE", "solarDate", "1988-11-02", "birthTime", "06:00");
    static final AtomicInteger SEQ = new AtomicInteger();

    record Who(String guest, String device, String ip) {}
    record Res(int status, JsonNode body, String left, String pass) {
        JsonNode data() { return body.get("data"); }
        int code() { return body.get("code").asInt(); }
    }

    @BeforeEach void on() { gate.setEnabled(true); limiter.resetAll(); }
    @AfterEach void off() {
        db.update("update site_configs set config_value='true' where config_key in ('module_enabled_BAZI','module_enabled_MEIHUA','module_enabled_SANMING','module_enabled_QIONGTONG')"); gate.setEnabled(false); limiter.resetAll(); }

    Who guest() throws Exception {
        Who w = new Who(null, "hp-" + UUID.randomUUID(), "172.20." + SEQ.incrementAndGet() + ".9");
        return new Who(ok(call(w, "/guest/session", null, null)).data().get("guestToken").asText(), w.device(), w.ip());
    }

    Res call(Who w, String path, Object body, String pass) throws Exception {
        var b = post("/api/v1" + path).header("X-Real-IP", w.ip()).header("X-Device-Id", w.device());
        if (w.guest() != null) b.header("X-Guest-Token", w.guest());
        if (pass != null) b.header("X-Reading-Pass", pass);
        if (body != null) b.contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsString(body));
        MockHttpServletResponse r = mvc.perform(b).andReturn().getResponse();
        return new Res(r.getStatus(), om.readTree(r.getContentAsString(StandardCharsets.UTF_8)), r.getHeader("X-Quota-Remaining"), r.getHeader("X-Reading-Pass"));
    }

    int left(Who w) throws Exception {
        var r = mvc.perform(get("/api/v1/quota").header("X-Real-IP", w.ip()).header("X-Device-Id", w.device())).andReturn().getResponse();
        return om.readTree(r.getContentAsString(StandardCharsets.UTF_8)).at("/data/remaining").asInt();
    }

    static Res ok(Res r) { assertEquals(200, r.status(), r.body().toString()); return r; }
    static Map<String, Object> pair(Object a, Object b) { return Map.of("partyA", Map.of("birth", a), "partyB", Map.of("birth", b)); }

    @Test
    void chargesOnceAndPassAllowsRevisit() throws Exception {
        Who w = guest();
        Res first = ok(call(w, "/readings/hepan", pair(A, B), null));
        assertEquals("2", first.left());
        assertNotNull(first.pass());
        assertEquals("甲方", first.data().at("/partyA/label").asText());
        assertEquals("乙方", first.data().at("/partyB/label").asText());
        // 游客未获内容类别开放，旧说补录一节不展示
        assertEquals(6, first.data().get("sections").size());
        assertFalse(keys(first.data().get("sections")).contains("SUPPLEMENT"));
        assertFalse(first.body().toString().contains("穷通宝鉴评注"));
        assertFalse(first.body().toString().contains(".txt"));

        Res again = ok(call(w, "/readings/hepan", pair(A, B), first.pass()));
        assertNull(again.left());
        assertEquals(first.pass(), again.pass());
        assertEquals(2, left(w));

        assertEquals("1", ok(call(w, "/readings/hepan", pair(A, C), first.pass())).left());
        assertEquals("0", ok(call(w, "/readings", Map.of("birth", A, "topic", "OVERALL"), first.pass())).left());
        assertEquals(40305, call(w, "/readings/hepan", pair(A, B), null).code());
        assertNull(ok(call(w, "/readings/hepan", pair(A, B), first.pass())).left());
    }

    @Test
    void singleChartPassDoesNotUnlockHepan() throws Exception {
        Who w = guest();
        String single = ok(call(w, "/readings", Map.of("birth", A, "topic", "OVERALL"), null)).pass();
        assertEquals("1", ok(call(w, "/readings/hepan", pair(A, B), single)).left());
    }

    @Test
    void invalidInputIsNotCharged() throws Exception {
        Who w = guest();
        assertEquals(40001, call(w, "/readings/hepan", Map.of("partyA", Map.of("birth", A)), null).code());
        Res r = call(w, "/readings/hepan", pair(A, Map.of("calendarType", "SOLAR", "solarDate", "1990-01-01", "birthTime", "08:00")), null);
        assertEquals(400, r.status());
        assertEquals("partyB.birth.gender", r.data().at("/errors/0/field").asText());
        assertEquals(40001, call(w, "/readings/hepan", Map.of("partyA", Map.of(), "partyB", Map.of("birth", B)), null).code());
        assertEquals(3, left(w));
    }

    @Test
    void acceptsOwnProfilesOnly() throws Exception {
        Who w = guest();
        long p1 = ok(call(w, "/profiles", Map.of("name", "档案一", "relation", "FRIEND", "birth", A), null)).data().get("id").asLong();
        long p2 = ok(call(w, "/profiles", Map.of("name", "档案二", "relation", "FRIEND", "birth", B), null)).data().get("id").asLong();
        var body = Map.of("partyA", Map.of("profileId", p1), "partyB", Map.of("profileId", p2));
        Res r = ok(call(w, "/readings/hepan", body, null));
        assertEquals("档案一", r.data().at("/partyA/profileName").asText());
        assertEquals(p2, r.data().at("/partyB/profileId").asLong());
        assertEquals(40301, call(guest(), "/readings/hepan", body, null).code());
    }

    void module(String key, boolean on) {
        db.update("update site_configs set config_value=? where config_key=?", String.valueOf(on), "module_enabled_" + key);
    }

    int events(String key) { return db.queryForObject("select count(*) from reading_events where module=?", Integer.class, key); }

    Res fetch(Who w, String path) throws Exception {
        MockHttpServletResponse r = mvc.perform(get("/api/v1" + path).header("X-Real-IP", w.ip()).header("X-Device-Id", w.device())
                .header("X-Guest-Token", w.guest())).andReturn().getResponse();
        return new Res(r.getStatus(), om.readTree(r.getContentAsString(StandardCharsets.UTF_8)), r.getHeader("X-Quota-Remaining"), r.getHeader("X-Reading-Pass"));
    }

    static List<String> keys(JsonNode arr) { List<String> k = new ArrayList<>(); arr.forEach(n -> k.add(n.get("key").asText())); return k; }

    @Test
    void qiongtongOffHidesTiaoHouInHepanAndDeepReport() throws Exception {
        Who w = guest();
        assertTrue(keys(ok(call(w, "/readings/hepan", pair(A, B), null)).data().get("sections")).contains("TIAO_HOU"));
        module("QIONGTONG", false);
        JsonNode h = ok(call(w, "/readings/hepan", pair(A, B), null)).data();
        // 游客未获内容类别开放，旧说补录一节不展示
        assertEquals(List.of("DAY_MASTER", "RELATIONS", "TEN_GODS", "USEFUL_GOD", "PALACE"), keys(h.get("sections")));
        assertFalse(h.get("sections").toString().contains("穷通"));
        List<String> ch = keys(ok(call(w, "/readings/deep-report/preview", Map.of("birth", A), null)).data().get("chapters"));
        assertEquals(8, ch.size());
        assertFalse(ch.contains("tiaohou"));
    }

    @Test
    void moduleSwitchIsCheckedBeforeCharging() throws Exception {
        Who w = guest();
        module("BAZI", false);
        Res r = call(w, "/readings/hepan", pair(A, B), null);
        assertEquals(403, r.status());
        assertEquals(40306, r.code());
        for (String p : List.of("preview", "quote", "pdf")) assertEquals(40306, call(w, "/readings/deep-report/" + p, Map.of("birth", A), null).code());
        assertEquals(3, left(w));
        module("BAZI", true);
        module("SANMING", false);
        assertEquals(40306, call(w, "/readings/deep-report/quote", Map.of("birth", A, "includeSanming", true), null).code());
        ok(call(w, "/readings/deep-report/quote", Map.of("birth", A, "includeSanming", false), null));
        int before = events("BAZI");
        ok(call(w, "/readings/hepan", pair(A, B), null));
        assertEquals(before + 1, events("BAZI"));
    }

    @Test
    void ceziFollowsMeihuaSwitch() throws Exception {
        Who w = guest();
        module("MEIHUA", false);
        assertEquals(40306, fetch(w, "/meihua/cezi/meta").code());
        assertEquals(40306, call(w, "/meihua/cezi", Map.of("text", "春"), null).code());
        assertEquals(3, left(w));
        module("MEIHUA", true);
        int before = events("MEIHUA");
        ok(call(w, "/meihua/cezi", Map.of("text", "春"), null));
        assertEquals(before + 1, events("MEIHUA"));
    }

    @Test
    void recordedInHistoryAndReopenedWithPairPass() throws Exception {
        Who w = guest();
        Res first = ok(call(w, "/readings/hepan", pair(A, B), null));
        ok(call(w, "/readings/hepan", pair(A, B), first.pass()));
        JsonNode list = ok(fetch(w, "/history?module=HEPAN")).data();
        assertEquals(1, list.get("total").asInt());
        JsonNode it = list.at("/list/0");
        assertTrue(it.get("partyASummary").asText().contains("1992-03-08"));
        assertTrue(it.get("partyBSummary").asText().contains("1994-08-19"));
        Res d = ok(fetch(w, "/history/" + it.get("id").asLong()));
        assertNotNull(d.pass());
        assertEquals(d.pass(), d.data().get("readingPass").asText());
        assertEquals(first.data(), d.data().get("result"));
        assertNull(ok(call(w, "/readings/hepan", d.data().get("input"), d.pass())).left());
        assertEquals(2, left(w));
        Res single = ok(call(w, "/readings", Map.of("birth", A, "topic", "OVERALL"), d.pass()));
        assertEquals("1", single.left());
        long hid = ok(fetch(w, "/history?module=BAZI")).data().at("/list/0/id").asLong();
        assertEquals(single.data(), ok(fetch(w, "/history/" + hid)).data().get("result"));
    }
}

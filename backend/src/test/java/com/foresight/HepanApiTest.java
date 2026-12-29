package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.controller.HepanController;
import com.foresight.dto.Hepan;
import com.foresight.exception.ApiException;
import com.foresight.quota.ReadingGate;
import com.foresight.security.Caller;
import com.foresight.security.SecurityRateLimiter;
import com.foresight.service.ModuleSwitch;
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
    @AfterEach void off() { gate.setEnabled(false); limiter.resetAll(); }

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
        assertEquals(6, first.data().get("sections").size());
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

    @Test
    void moduleSwitchIsCheckedBeforeCharging() {
        List<String> asked = new ArrayList<>();
        ModuleSwitch closed = new ModuleSwitch() {
            @Override public boolean enabled(String m) { asked.add(m); return false; }
        };
        HepanController ctl = new HepanController(null, null, closed);
        assertThrows(ApiException.class, () -> ctl.compare(Caller.ANONYMOUS, new Hepan.Request(null, null), null, null));
        assertEquals(List.of("BAZI"), asked);
    }
}

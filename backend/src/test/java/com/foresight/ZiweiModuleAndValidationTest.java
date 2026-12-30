package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.foresight.admin.ModuleSwitchService;
import com.foresight.dto.Ziwei;
import com.foresight.engine.ziwei.ZiweiRuleEngine;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ZiweiModuleAndValidationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @Autowired JdbcTemplate db;
    @Autowired ModuleSwitchService modules;
    @Autowired ZiweiRuleEngine engine;

    @BeforeEach
    void reset() {
        db.update("delete from site_configs where config_key='module_enabled_ZIWEI'");
    }

    @AfterEach
    void restore() {
        db.update("delete from site_configs where config_key='module_enabled_ZIWEI'");
        db.update("insert into site_configs (config_key, config_value) values ('module_enabled_ZIWEI', 'true')");
        set("LIUYAO", true);
    }

    void set(String module, boolean on) {
        db.update("update site_configs set config_value=? where config_key=?", String.valueOf(on), "module_enabled_" + module);
    }

    ObjectNode request() {
        ObjectNode root = om.createObjectNode();
        ObjectNode b = root.putObject("birth");
        b.put("calendarType", "SOLAR").put("year", 1995).put("month", 6).put("day", 15)
                .put("hour", 14).put("minute", 30).put("gender", "MALE");
        return root;
    }

    ObjectNode birth(ObjectNode r) { return (ObjectNode) r.get("birth"); }
    ObjectNode options(ObjectNode r) {
        if (!r.has("options")) r.putObject("options");
        return (ObjectNode) r.get("options");
    }
    void field(ObjectNode target, String name, Object value) { target.set(name, om.valueToTree(value)); }

    MockHttpServletResponse send(String endpoint, Object body) throws Exception {
        String raw = body instanceof String s ? s : om.writeValueAsString(body);
        return mvc.perform(post("/api/v1/ziwei/" + endpoint).contentType(MediaType.APPLICATION_JSON).content(raw))
                .andReturn().getResponse();
    }

    JsonNode json(MockHttpServletResponse r) throws Exception {
        return om.readTree(r.getContentAsString(StandardCharsets.UTF_8));
    }

    void ok(String endpoint, Object body) throws Exception {
        var r = send(endpoint, body);
        assertEquals(200, r.getStatus(), () -> endpoint + " " + body + " -> " + text(r));
    }

    static String text(MockHttpServletResponse r) {
        return new String(r.getContentAsByteArray(), StandardCharsets.UTF_8);
    }

    JsonNode bad(String endpoint, Object body) throws Exception {
        var r = send(endpoint, body);
        String t = text(r);
        String msg = endpoint + " " + body + " -> " + t;
        assertEquals(400, r.getStatus(), msg);
        JsonNode j = json(r);
        int code = j.path("code").asInt();
        assertTrue(code == 40001 || code == 40002, msg);
        assertFalse(t.contains("com.foresight"), msg);
        assertFalse(t.contains("Exception"), msg);
        assertFalse(t.contains("stackTrace"), msg);
        assertFalse(t.contains("\"trace\""), msg);
        assertFalse(j.has("trace"), msg);
        return j;
    }

    void badBirth(String name, Object value) throws Exception {
        ObjectNode r = request();
        field(birth(r), name, value);
        bad("chart", r);
        bad("reading", r);
    }

    @Test
    void moduleIsDefaultOnAndDisablingBlocksAllPublicZiweiEndpoints() throws Exception {
        assertEquals(ModuleSwitchService.Module.ZIWEI, ModuleSwitchService.parse("ziwei"));
        assertTrue(modules.enabled(ModuleSwitchService.Module.ZIWEI), "缺少配置时默认开启");
        db.update("insert into site_configs (config_key, config_value) values ('module_enabled_ZIWEI', 'true')");

        JsonNode pub = json(mvc.perform(get("/api/v1/site/public-config")).andReturn().getResponse()).path("data");
        assertTrue(pub.at("/modules/ZIWEI").isBoolean());
        assertTrue(pub.at("/modules/ZIWEI").asBoolean());
        assertTrue(modules.list().stream().anyMatch(m -> m.key().equals("ZIWEI") && m.name().equals("紫微斗数") && m.enabled()));

        set("ZIWEI", false);
        pub = json(mvc.perform(get("/api/v1/site/public-config")).andReturn().getResponse()).path("data");
        assertTrue(pub.at("/modules/ZIWEI").isBoolean());
        assertFalse(pub.at("/modules/ZIWEI").asBoolean());
        assertTrue(pub.at("/modules/BAZI").asBoolean());

        set("LIUYAO", false);
        var other = mvc.perform(get("/api/v1/meta/liuyao/version")).andReturn().getResponse();
        assertEquals(403, other.getStatus());
        JsonNode otherBody = json(other);

        List<MockHttpServletResponse> responses = List.of(
                mvc.perform(get("/api/v1/ziwei/meta")).andReturn().getResponse(),
                send("chart", request()),
                send("reading", request()));
        for (var r : responses) {
            assertEquals(other.getStatus(), r.getStatus(), text(r));
            JsonNode j = json(r);
            assertEquals(40306, j.path("code").asInt());
            assertEquals(otherBody.path("code"), j.path("code"));
            assertEquals("「紫微斗数」暂未开放", j.path("message").asText());
            assertTrue(j.path("data").isNull());
            Set<String> a = new HashSet<>(), b = new HashSet<>();
            otherBody.fieldNames().forEachRemaining(a::add);
            j.fieldNames().forEachRemaining(b::add);
            assertEquals(a, b);
        }

        set("ZIWEI", true);
        assertEquals(200, mvc.perform(get("/api/v1/ziwei/meta")).andReturn().getResponse().getStatus());
        ok("chart", request());
        ok("reading", request());
    }

    @Test
    void topicsAreLimitedAndMustBeKnown() throws Exception {
        var known = engine.meta().topics().stream().map(Ziwei.TopicInfo::code).toList();
        for (String t : known) {
            ObjectNode r = request();
            r.putArray("topics").add(t);
            ok("reading", r);
        }
        ObjectNode r = request();
        field(r, "topics", null);
        ok("reading", r);
        r.putArray("topics");
        ok("reading", r);
        r.putArray("topics").add("career").add(" WEALTH ");
        ok("reading", r);
        field(r, "topics", Collections.nCopies(20, "OVERALL"));
        ok("reading", r);

        List<Object> invalid = new ArrayList<>();
        invalid.add(Collections.nCopies(21, "OVERALL"));
        invalid.add(Collections.nCopies(1000, "OVERALL"));
        invalid.add(List.of("UNKNOWN"));
        invalid.add(List.of(""));
        invalid.add(List.of("   "));
        invalid.add(List.of("A".repeat(33)));
        invalid.add(Arrays.asList("CAREER", null));
        invalid.add(Collections.emptyMap());
        invalid.add("CAREER");
        for (Object v : invalid) {
            ObjectNode x = request();
            field(x, "topics", v);
            bad("reading", x);
        }
    }

    @Test
    void hourBranchAcceptsOnlyTraditionalBranches() throws Exception {
        for (char c : "子丑寅卯辰巳午未申酉戌亥".toCharArray()) {
            ObjectNode r = request();
            birth(r).remove("hour");
            birth(r).put("hourBranch", String.valueOf(c));
            ok("chart", r);
        }
        ObjectNode r = request();
        birth(r).remove("hour");
        birth(r).put("hourBranch", " 午时 ");
        ok("reading", r);

        for (Object v : List.<Object>of("甲", "午时辰", "时", "abc", "子".repeat(17), "A".repeat(1000), List.of("子"))) {
            badBirth("hourBranch", v);
            ObjectNode x = request();
            birth(x).remove("hour");
            field(birth(x), "hourBranch", v);
            bad("chart", x);
        }
        ObjectNode missing = request();
        birth(missing).remove("hour");
        bad("chart", missing);
        birth(missing).put("hourBranch", "");
        bad("reading", missing);
    }

    @Test
    void birthFieldsRespectBoundsAndEnums() throws Exception {
        Map<String, List<Object>> invalid = new LinkedHashMap<>();
        invalid.put("year", Arrays.asList(null, 1899, 2101, 1995.5, "abc", 999999999999L));
        invalid.put("month", Arrays.asList(null, 0, 13));
        invalid.put("day", Arrays.asList(null, 0, 32));
        invalid.put("hour", List.of(-1, 24));
        invalid.put("minute", List.of(-1, 60));
        invalid.put("gender", Arrays.asList(null, "OTHER", "", 0, 1));
        invalid.put("calendarType", List.of("PILLARS", "UNKNOWN", "", 0, 1));
        for (var e : invalid.entrySet())
            for (Object v : e.getValue()) badBirth(e.getKey(), v);

        for (Map<String, Integer> d : List.of(
                Map.of("year", 1900, "month", 2, "day", 29),
                Map.of("year", 2023, "month", 2, "day", 29),
                Map.of("year", 2024, "month", 4, "day", 31))) {
            ObjectNode r = request();
            d.forEach((k, v) -> birth(r).put(k, v));
            bad("chart", r);
        }

        ObjectNode lunar = request();
        birth(lunar).put("calendarType", "LUNAR").put("year", 2023).put("month", 2).put("day", 1).put("leapMonth", true);
        ok("chart", lunar);
        birth(lunar).put("day", 31);
        bad("chart", lunar);
        birth(lunar).put("year", 2024).put("day", 1);
        bad("reading", lunar);

        for (int[] d : List.of(new int[]{1900, 1, 1, 0, 0}, new int[]{2100, 12, 31, 23, 59}, new int[]{2024, 2, 29, 12, 30})) {
            ObjectNode r = request();
            birth(r).put("year", d[0]).put("month", d[1]).put("day", d[2]).put("hour", d[3]).put("minute", d[4]);
            ok("chart", r);
        }
        ObjectNode defaults = request();
        birth(defaults).remove("calendarType");
        birth(defaults).remove("minute");
        birth(defaults).put("gender", "FEMALE");
        ok("reading", defaults);

        for (String endpoint : List.of("chart", "reading")) {
            bad(endpoint, "{}");
            bad(endpoint, "{\"birth\":null}");
            bad(endpoint, "{");
        }
    }

    @Test
    void optionEnumsAndTargetYearAreValidated() throws Exception {
        Map<String, List<? extends Enum<?>>> valid = new LinkedHashMap<>();
        valid.put("sihuaSchool", List.of(com.foresight.engine.ziwei.ZiweiConfig.SihuaSchool.values()));
        valid.put("majorLimitRule", List.of(com.foresight.engine.ziwei.ZiweiConfig.MajorLimitRule.values()));
        valid.put("minorLimitRule", List.of(com.foresight.engine.ziwei.ZiweiConfig.MinorLimitRule.values()));
        valid.put("ziHourDayChange", List.of(com.foresight.engine.ziwei.ZiweiConfig.ZiHourDayChange.values()));
        valid.put("leapMonthRule", List.of(com.foresight.engine.ziwei.ZiweiConfig.LeapMonthRule.values()));
        for (var e : valid.entrySet()) {
            for (Enum<?> v : e.getValue()) {
                ObjectNode r = request();
                options(r).put(e.getKey(), v.name());
                ok("chart", r);
            }
            for (Object v : List.<Object>of("UNKNOWN", "", 0, true, Map.of())) {
                ObjectNode r = request();
                field(options(r), e.getKey(), v);
                bad("chart", r);
                bad("reading", r);
            }
        }
        for (int y : List.of(1899, 2101)) {
            ObjectNode r = request();
            options(r).put("targetYear", y);
            bad("reading", r);
        }
        for (int y : List.of(1900, 2100)) {
            ObjectNode r = request();
            options(r).put("targetYear", y);
            ok("chart", r);
        }
    }

    @Test
    void migrationSeedsDefaultEnabledZiwei() {
        Integer count = db.queryForObject(
                "select count(*) from flyway_schema_history where script = 'V55__ziwei_module_switch.sql' and success = true",
                Integer.class);
        assertEquals(1, count);
    }
}

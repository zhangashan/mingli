package com.foresight.engine.rule;

import com.foresight.domain.*;
import com.foresight.dto.*;
import com.foresight.engine.feature.ChartFeatures;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.regex.Pattern;

import static com.foresight.engine.rule.RuleEngineTest.*;
import static org.junit.jupiter.api.Assertions.*;

class MigrationTopicTest {
    static final Pattern UNRESOLVED = Pattern.compile("\\{[^}]*}");

    static Chart pillars(String y, String mo, String d, String h) {
        return CHARTS.calculate(new BirthInput(CalendarType.PILLARS, Gender.MALE, null, null, null, null, false, null, h == null,
                new BirthInput.PillarInput(y, mo, d, h), null), null);
    }

    static List<Report.Conclusion> conclusions(Report r) {
        return r.sections().stream().flatMap(s -> s.conclusions().stream()).toList();
    }

    @Test
    void migrationTopicRegistered() {
        assertEquals(12, Topic.values().length);
        assertEquals(Topic.MIGRATION, Topic.parse("MIGRATION"));
        assertEquals("迁移与外出", Topic.MIGRATION.label);
        assertFalse(Topic.MIGRATION.requiresYear);
        assertFalse(Topic.MIGRATION.supportsSchool);
        List<Rule> mig = SET.rules().stream().filter(r -> r.topics().contains("MIGRATION")).toList();
        assertEquals(9, mig.size());
        assertEquals(12, mig.stream().mapToInt(r -> r.citations().size()).sum());
        for (Rule r : mig) {
            assertEquals(List.of("MIGRATION"), r.topics(), r.id());
            r.citations().forEach(c -> assertEquals("渊海子平", c.book(), r.id()));
        }
        assertEquals(407, SET.rules().size());
    }

    @Test
    void yearClashesMonthIsExact() {
        // 子年午月：年月两支直接相冲
        ChartFeatures direct = FX.extract(pillars("甲子", "庚午", "丙寅", "戊辰"));
        assertEquals(Boolean.TRUE, direct.get("relations.yearClashesMonth"));
        assertTrue(direct.bool("pillars.yearZhi.clashed"));
        assertTrue(direct.bool("pillars.monthZhi.clashed"));

        // 子年冲午日、寅月冲申时：年支、月支各自逢冲，但年月之间不相冲 —— 旧近似会误判
        ChartFeatures apart = FX.extract(pillars("甲子", "丙寅", "戊午", "庚申"));
        assertTrue(apart.bool("pillars.yearZhi.clashed"));
        assertTrue(apart.bool("pillars.monthZhi.clashed"));
        assertEquals(Boolean.FALSE, apart.get("relations.yearClashesMonth"));

        // 无冲
        ChartFeatures none = FX.extract(pillars("甲子", "乙丑", "丙寅", "丁卯"));
        assertEquals(Boolean.FALSE, none.get("relations.yearClashesMonth"));

        // 三柱（时辰不详）同样可判断
        ChartFeatures three = FX.extract(pillars("甲子", "庚午", "丙寅", null));
        assertEquals(Boolean.TRUE, three.get("relations.yearClashesMonth"));
    }

    @Test
    void nianYueRuleUsesExactFeatureAndOverridesTiGang() {
        Rule nianyue = SET.rules().stream().filter(r -> r.id().equals("YHZP-QY-NIANYUE-001")).findFirst().orElseThrow();
        assertEquals("relations.yearClashesMonth", nianyue.when().path("path").asText());
        assertEquals(List.of("YHZP-QY-TIGANG-002"), nianyue.overrideIds());

        Report hit = ENGINE.report(pillars("甲子", "庚午", "丙寅", "戊辰"), Topic.MIGRATION, ChildrenSchool.ZHENQUAN_GUANSHA, null);
        List<String> ids = conclusions(hit).stream().map(Report.Conclusion::ruleId).toList();
        assertTrue(ids.contains("YHZP-QY-NIANYUE-001"), ids.toString());
        assertFalse(ids.contains("YHZP-QY-TIGANG-002"), "年冲月令应覆盖冲破提纲: " + ids);

        Report miss = ENGINE.report(pillars("甲子", "丙寅", "戊午", "庚申"), Topic.MIGRATION, ChildrenSchool.ZHENQUAN_GUANSHA, null);
        List<String> ids2 = conclusions(miss).stream().map(Report.Conclusion::ruleId).toList();
        assertFalse(ids2.contains("YHZP-QY-NIANYUE-001"), ids2.toString());
        assertTrue(ids2.contains("YHZP-QY-TIGANG-002"), ids2.toString());
    }

    @Test
    void migrationReportsCarryTextPlainTextAndCitations() {
        List<Chart> charts = List.of(
                pillars("甲子", "庚午", "丙寅", "戊辰"),
                pillars("甲子", "丙寅", "戊午", "庚申"),
                pillars("戊寅", "甲子", "甲辰", "甲戌"),
                pillars("甲子", "庚午", "丙寅", null),
                CHARTS.calculate(sample(Gender.FEMALE, "甲戌"), null));
        int total = 0;
        Set<String> seen = new HashSet<>();
        for (Chart c : charts) {
            Report rep = ENGINE.report(c, Topic.MIGRATION, ChildrenSchool.ZHENQUAN_GUANSHA, null);
            assertEquals(Topic.MIGRATION, rep.topic());
            assertNull(rep.decadeInfo());
            assertNull(rep.yearInfo());
            for (Report.Conclusion k : conclusions(rep)) {
                total++;
                seen.add(k.ruleId());
                assertTrue(k.ruleId().startsWith("YHZP-QY-"), k.ruleId());
                assertNotNull(k.text());
                assertFalse(k.text().isBlank());
                assertFalse(UNRESOLVED.matcher(k.text()).find(), k.ruleId() + " unresolved text: " + k.text());
                assertNotNull(k.plainText(), k.ruleId() + " plainText null");
                assertFalse(k.plainText().isBlank(), k.ruleId() + " plainText blank");
                assertFalse(UNRESOLVED.matcher(k.plainText()).find(), k.ruleId() + " unresolved: " + k.plainText());
                assertFalse(k.citations().isEmpty(), k.ruleId());
            }
            if (!conclusions(rep).isEmpty()) assertTrue(rep.summary().text().startsWith("迁移与外出共命中"), rep.summary().text());
        }
        assertTrue(total > 0, "no migration conclusions");
        System.out.println("MIGRATION CONCLUSIONS " + total + " rules " + seen);
    }
}

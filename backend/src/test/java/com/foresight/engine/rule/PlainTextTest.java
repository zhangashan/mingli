package com.foresight.engine.rule;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.domain.*;
import com.foresight.dto.*;
import com.foresight.engine.feature.ChartFeatures;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.regex.Pattern;

import static com.foresight.engine.rule.RuleEngineTest.*;
import static org.junit.jupiter.api.Assertions.*;

class PlainTextTest {
    static final Pattern UNRESOLVED = Pattern.compile("\\{[^}]*}");

    @Test
    void allRulesHavePlainTextTemplate() {
        assertEquals(482, SET.rules().size());
        for (Rule r : SET.rules()) {
            String p = r.then().plainTextTemplate();
            assertNotNull(p, r.id() + " missing plainTextTemplate");
            assertFalse(p.isBlank(), r.id() + " blank plainTextTemplate");
        }
    }

    static List<Report.Conclusion> conclusions(Report r) {
        return r.sections().stream().flatMap(s -> s.conclusions().stream()).toList();
    }

    @Test
    void renderedConclusionsHavePlainTextWithoutPlaceholders() {
        List<Chart> charts = List.of(
                CHARTS.calculate(sample(Gender.MALE, "甲戌"), null),
                CHARTS.calculate(sample(Gender.FEMALE, "甲戌"), null),
                CHARTS.calculate(sample(Gender.MALE, null), null));
        int total = 0;
        Set<Topic> covered = EnumSet.noneOf(Topic.class);
        for (Chart c : charts) {
            assertEquals("戊寅 甲子 甲辰" + (c.threePillarsOnly() ? "" : " 甲戌"), c.pillarsText());
            for (ChildrenSchool school : ChildrenSchool.values()) {
                for (Topic t : Topic.values()) {
                    for (Integer year : t == Topic.YEAR ? List.of(2024, 2025, 2026, 2027) : Collections.<Integer>singletonList(null)) {
                        Report rep = ENGINE.report(c, t, school, year);
                        for (Report.Conclusion k : conclusions(rep)) {
                            total++;
                            covered.add(t);
                            assertNotNull(k.plainText(), k.ruleId() + " plainText null");
                            assertFalse(k.plainText().isBlank(), k.ruleId() + " plainText blank");
                            assertFalse(UNRESOLVED.matcher(k.plainText()).find(), k.ruleId() + " unresolved: " + k.plainText());
                            assertNotNull(k.text());
                            assertFalse(k.citations().isEmpty());
                        }
                    }
                }
            }
        }
        assertEquals(EnumSet.allOf(Topic.class), covered);
        assertTrue(total > 100, "conclusions " + total);
        System.out.println("PLAINTEXT CONCLUSIONS CHECKED " + total);
    }

    @Test
    void blankTemplateYieldsNull() {
        ChartFeatures f = FX.extract(CHARTS.calculate(sample(Gender.MALE, "甲戌"), null));
        assertNull(RuleEngine.plainText(null, f, List.of()));
        assertNull(RuleEngine.plainText("", f, List.of()));
        assertNull(RuleEngine.plainText("   ", f, List.of()));
        assertEquals("天干透伤官", RuleEngine.plainText("{evidence}", f, List.of("天干透伤官")));
    }

    @Test
    void legacyReportJsonWithoutPlainTextDeserializes() throws Exception {
        ObjectMapper om = new ObjectMapper();
        String legacyConclusion = """
            {"ruleId":"ZPZQ-14-DONGMU-070","title":"冬木","text":"原文断语","polarity":"NEUTRAL","level":null,
             "tags":["a"],"school":"ANY","citations":[{"book":"子平真诠评注","chapter":"论木","quote":"引文","lineStart":1,"lineEnd":1}]}
            """;
        Report.Conclusion c = om.readValue(legacyConclusion, Report.Conclusion.class);
        assertNull(c.plainText());
        assertEquals("原文断语", c.text());
        assertEquals(1, c.citations().size());

        String legacyReport = """
            {"topic":"OVERALL","topicName":"综合","targetYear":null,"childrenSchool":"ZHENQUAN_GUANSHA","ruleSetVersion":"2.0.0",
             "summary":{"level":null,"text":"概述"},
             "sections":[{"key":"pattern","title":"格局","conclusions":[LEGACY]}],
             "notices":[]}
            """.replace("LEGACY", legacyConclusion);
        Report r = om.readValue(legacyReport, Report.class);
        Report.Conclusion k = r.sections().get(0).conclusions().get(0);
        assertNull(k.plainText());
        assertEquals("原文断语", k.text());

        // 新记录序列化后可往返，plainText 保留
        Report fresh = ENGINE.report(CHARTS.calculate(sample(Gender.MALE, "甲戌"), null), Topic.OVERALL, ChildrenSchool.ZHENQUAN_GUANSHA, null);
        Report back = om.readValue(om.writeValueAsString(fresh), Report.class);
        assertEquals(fresh, back);
        assertTrue(conclusions(back).stream().allMatch(x -> x.plainText() != null && !x.plainText().isBlank()));
    }
}

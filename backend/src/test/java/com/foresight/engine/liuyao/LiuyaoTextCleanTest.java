package com.foresight.engine.liuyao;

import com.fasterxml.jackson.databind.JsonNode;
import com.foresight.dto.Liuyao.*;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.regex.Pattern;

import static com.foresight.engine.liuyao.LiuyaoEngineTest.*;
import static org.junit.jupiter.api.Assertions.*;

/** 六爻输出层：「古卜」流派简称与正文中的规则编号。 */
class LiuyaoTextCleanTest {
    final Anonymizer a = Anonymizer.INSTANCE;
    static final Set<String> IDS = Set.of("ruleId", "relatedTo", "ruleIds", "id");
    static final Pattern ID = Pattern.compile("LY-|LY_CORE|(?<![A-Za-z])B[23][A-D]\\d?-\\d{3}");

    @Test
    void schoolName() {
        assertEquals(a.personMask + "体系", LiuyaoRuleSet.ZHU_SCHOOL_NAME);
        assertEquals("该派认为世爻是终点", a.text("古卜一派认为世爻是终点"));
        assertEquals("此与该派之说相反", a.text("此与古卜之说相反"));
        assertEquals("用神多现，该派先取世应", a.text("用神多现，古卜之法先取世应"));
        assertEquals("古卜之法，今不可考", a.quote("古卜之法，今不可考", true));
    }

    @Test
    void idsRemoved() {
        assertEquals("与“世财两旺”同源", a.text("与 LY-B3C-101“世财两旺”同源"));
        assertEquals("与相关条目相近；本条补充。", a.text("与 LY-B3C-025 相近；本条补充。"));
        assertEquals("与“测婚忌六冲卦”相近", a.text("与 LY-TOPIC-MARRIAGE-011 测婚忌六冲卦相近"));
        assertEquals("见前文。", a.text("见前文（LY-B3A-001、LY-B3A-002）。"));
        assertEquals("甲（乙）丙", a.text("甲（乙、LY-B3A-001）丙"));
        assertEquals("甲（乙）丙", a.text("甲（LY-B3A-001、乙）丙"));
        assertEquals("同前。", a.text("同前，LY-B3A-001。"));
        assertEquals("正文", a.text("LY-B3A-001：正文"));
        assertEquals("原句。", a.text("原句。relatedTo 指向本文件 LY-B3D1-176。"));
    }

    static void check(JsonNode n, String key, boolean classic, List<String> bad) {
        if (n.isArray()) { n.forEach(x -> check(x, key, classic, bad)); return; }
        if (n.isObject()) { n.properties().forEach(e -> check(e.getValue(), e.getKey(), classic, bad)); return; }
        if (!n.isTextual()) return;
        String v = n.asText();
        boolean keep = classic && key.equals("quote");
        if (v.contains("古卜体系") || (!keep && v.contains("古卜")) || (!IDS.contains(key) && ID.matcher(v).find())) bad.add(key + ": " + v);
    }

    @Test
    void keptFileMapped() {
        for (String f : a.keptFiles) assertEquals("六爻古籍合集", a.file(f));
    }

    @Test
    void allOutputClean() {
        List<String> bad = new ArrayList<>();
        int school = 0, ids = 0;
        for (var r : SET.rules) {
            Conclusion c = r.view(List.of());
            assertEquals(r.id(), c.ruleId());
            if (r.x() != null) {
                assertEquals(r.x().relatedTo(), c.relatedTo());
                if (r.x().note() != null && r.x().note().contains("LY-")) ids++;
            }
            if (r.text().contains("古卜")) { school++; assertTrue(c.text().contains("该派")); }
            check(OM.valueToTree(c), "", r.classic(), bad);
        }
        assertEquals(43, school);
        assertEquals(41, ids);
        SET.xiang.values().forEach(x -> check(OM.valueToTree(x.view(1)), "", false, bad));
        Reference ref = E.reference();
        for (var c : ref.conflicts()) {
            check(OM.valueToTree(c), "", false, bad);
            assertFalse(c.ruleIds().isEmpty());
        }
        check(OM.valueToTree(E.topics()), "", false, bad);
        assertEquals(List.of(), bad.stream().limit(10).toList());
    }
}

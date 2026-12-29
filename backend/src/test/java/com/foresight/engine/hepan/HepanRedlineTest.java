package com.foresight.engine.hepan;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.dto.Chart;
import com.foresight.dto.Citation;
import com.foresight.dto.Hepan;
import com.foresight.engine.bazi.BaziTables;
import com.foresight.engine.qiongtong.QtRuleSet;
import com.foresight.engine.qiongtong.TiaoHouEngine;
import com.foresight.output.OutputRewriter;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.regex.Pattern;

import static com.foresight.engine.hepan.HepanFixture.*;
import static org.junit.jupiter.api.Assertions.*;

class HepanRedlineTest {
    /** 独立于运行时过滤表，防止过滤表被误删后测试失效。 */
    static final List<String> BANNED = List.of("克夫", "克妻", "剋夫", "剋妻", "不宜结婚", "不能结婚", "相配度", "匹配度", "契合度",
            "评分", "打分", "得分", "神煞", "桃花", "红鸾", "孤辰", "寡宿", "婚期", "结婚", "离婚", "死亡", "死", "夭", "女命", "淫", "贱", "男方", "女方");
    static final Pattern SCORE = Pattern.compile("\\d+\\s*分");

    static void clean(String s) {
        if (s == null) return;
        for (String w : BANNED) assertFalse(s.contains(w), "含禁用词「" + w + "」: " + s);
        assertFalse(SCORE.matcher(s).find(), "含分值: " + s);
        assertNull(ENGINE.rules().violation(s), s);
    }

    static void clean(Citation c) {
        for (Citation x : List.of(c, OutputRewriter.INSTANCE.citation(c))) {
            clean(x.book()); clean(x.chapter()); clean(x.quote()); clean(x.note());
        }
    }

    static void clean(HepanRules.Basis b) {
        clean(b.conclusion()); clean(b.plainText());
        b.citations().forEach(HepanRedlineTest::clean);
    }

    @Test
    void detectorCatchesBannedWords() {
        for (String w : List.of("克夫", "克妻", "不宜结婚", "相配度", "85分", "神煞", "婚期")) assertNotNull(ENGINE.rules().violation(w), w);
    }

    @Test
    void templatesAndCitationsAreClean() {
        HepanRules.Config cfg = ENGINE.rules().config();
        cfg.texts().values().forEach(HepanRedlineTest::clean);
        for (HepanRules.Entry e : cfg.rules()) {
            clean(e.conclusion()); clean(e.plainText());
            e.refs().forEach(r -> clean(r.excerpt()));
        }
        ENGINE.rules().all().values().forEach(HepanRedlineTest::clean);
    }

    @Test
    void everyTiaoHouCellHasCleanBasis() {
        for (QtRuleSet.Cell cell : TiaoHouEngine.standalone().ruleSet().cells()) {
            HepanRules.Basis b = ENGINE.rules().tiaoHou(cell, "");
            assertNotNull(b, cell.dayStem() + cell.monthBranch());
            clean(b);
            clean(cell.monthName());
        }
    }

    @Test
    void renderedOutputIsClean() throws Exception {
        ObjectMapper om = new ObjectMapper();
        Chart[] charts = new Chart[60];
        for (int i = 0; i < 60; i++) charts[i] = chart(String.join(" ", BaziTables.ganZhi(i * 7), BaziTables.ganZhi(i * 11 + 3),
                BaziTables.ganZhi(i), BaziTables.ganZhi(i * 13 + 5)));
        for (int i = 0; i < 60; i++) for (int k = 1; k < 60; k += 6) {
            Hepan.Result r = OutputRewriter.INSTANCE.typed(compare(ENGINE, charts[i], charts[(i + k) % 60]));
            String json = om.writeValueAsString(List.of(r.sections(), r.notices()));
            clean(json);
            assertFalse(json.contains("{var") || json.matches("(?s).*\\{[a-zA-Z]+}.*"), json);
        }
    }
}

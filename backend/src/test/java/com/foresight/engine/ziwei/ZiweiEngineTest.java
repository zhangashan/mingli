package com.foresight.engine.ziwei;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.domain.CalendarType;
import com.foresight.domain.Gender;
import com.foresight.dto.Citation;
import com.foresight.dto.Ziwei.*;
import com.foresight.output.ContentCatalog;
import com.foresight.output.ContentDetails;
import com.foresight.output.ContentFilter;
import com.foresight.output.SourceAnonymizer;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class ZiweiEngineTest {
    private final ZiweiChartEngine chartEngine = new ZiweiChartEngine();
    private final ZiweiRuleSet ruleSet = new ZiweiRuleSet();
    private final ZiweiRuleEngine ruleEngine = new ZiweiRuleEngine(chartEngine, ruleSet);
    private final ObjectMapper om = new ObjectMapper();

    @Test
    void solarAndLunarInputsProduceIdenticalChart() {
        // 1995-06-15 公历 = 农历 1995 年五月十八
        ChartResult solar = chartEngine.calculate(
                new Birth(CalendarType.SOLAR, 1995, 6, 15, 14, 30, null, false, Gender.MALE),
                new Options(null, null, null, null, null, 2026, false));
        ChartResult lunar = chartEngine.calculate(
                new Birth(CalendarType.LUNAR, 1995, 5, 18, null, 0, "未", false, Gender.MALE),
                new Options(null, null, null, null, null, 2026, false));

        assertEquals(solar.solarDate(), lunar.solarDate());
        assertEquals(solar.yearGanZhi(), lunar.yearGanZhi());
        assertEquals(solar.mingPalaceBranch(), lunar.mingPalaceBranch());
        assertEquals(solar.shenPalaceBranch(), lunar.shenPalaceBranch());
        assertEquals(solar.fiveElementBureau(), lunar.fiveElementBureau());
        assertEquals(solar.mingZhu(), lunar.mingZhu());
        assertEquals(solar.shenZhu(), lunar.shenZhu());
        assertEquals(12, solar.palaces().size());

        // 14 主星全盘各现一次
        Set<String> mainPlaced = new HashSet<>();
        for (PalaceInfo p : solar.palaces()) {
            for (StarInfo s : p.mainStars()) {
                assertTrue(mainPlaced.add(s.name()), "重复主星: " + s.name());
                assertNotNull(s.brightness(), "主星缺少亮度: " + s.name() + "@" + p.branch());
            }
        }
        assertEquals(14, mainPlaced.size());
        assertEquals(Set.copyOf(ZiweiTables.MAIN_STARS), mainPlaced);
    }

    @Test
    void ziweiPositionFormulaMatchesClassicTable() {
        // 核对五行局代表日（水二/木三/金四/土五/火六）
        assertEquals("丑", ZiweiTables.BRANCHES.get(ZiweiChartEngine.calcZiweiBranch(2, 1)));
        assertEquals("寅", ZiweiTables.BRANCHES.get(ZiweiChartEngine.calcZiweiBranch(2, 2)));
        assertEquals("辰", ZiweiTables.BRANCHES.get(ZiweiChartEngine.calcZiweiBranch(2, 30)));
        assertEquals("辰", ZiweiTables.BRANCHES.get(ZiweiChartEngine.calcZiweiBranch(3, 1)));
        assertEquals("丑", ZiweiTables.BRANCHES.get(ZiweiChartEngine.calcZiweiBranch(3, 2)));
        assertEquals("亥", ZiweiTables.BRANCHES.get(ZiweiChartEngine.calcZiweiBranch(4, 1)));
        assertEquals("午", ZiweiTables.BRANCHES.get(ZiweiChartEngine.calcZiweiBranch(5, 1)));
        assertEquals("酉", ZiweiTables.BRANCHES.get(ZiweiChartEngine.calcZiweiBranch(6, 1)));
        assertEquals("午", ZiweiTables.BRANCHES.get(ZiweiChartEngine.calcZiweiBranch(6, 30)));
    }

    @Test
    void sanFangSiZhengAndAdjacentIndicesAreConsistent() {
        ChartResult c = chartEngine.calculate(
                new Birth(CalendarType.SOLAR, 1990, 8, 12, 9, 0, null, false, Gender.FEMALE),
                null);
        for (PalaceInfo p : c.palaces()) {
            int i = p.index();
            SanFangSiZheng s = p.sanFangSiZheng();
            assertEquals(ZiweiTables.BRANCHES.get(i), s.self());
            assertEquals(ZiweiTables.BRANCHES.get((i + 6) % 12), s.opposite());
            assertEquals(List.of(ZiweiTables.BRANCHES.get((i + 4) % 12), ZiweiTables.BRANCHES.get((i + 8) % 12)), s.trine());
            assertEquals(List.of(ZiweiTables.BRANCHES.get((i + 11) % 12), ZiweiTables.BRANCHES.get((i + 1) % 12)), s.adjacent());
        }
    }

    @Test
    void switchableSchoolsChangeSihuaLimitsAndZiHour() {
        // 庚年四化切换：1990 为庚午年
        Birth geng = new Birth(CalendarType.SOLAR, 1990, 5, 10, 10, 0, null, false, Gender.MALE);
        ChartResult def = chartEngine.calculate(geng, new Options(ZiweiConfig.SihuaSchool.QUANSHU_MAINSTREAM, null, null, null, null, 2026, false));
        ChartResult alt = chartEngine.calculate(geng, new Options(ZiweiConfig.SihuaSchool.GENG_FU_TONG, null, null, null, null, 2026, false));
        assertEquals("太阴", def.sihua().get(2).star());
        assertEquals("天府", alt.sihua().get(2).star());

        // 壬年四化切换：1992 为壬申年
        Birth ren = new Birth(CalendarType.SOLAR, 1992, 5, 10, 10, 0, null, false, Gender.FEMALE);
        ChartResult renDef = chartEngine.calculate(ren, new Options(ZiweiConfig.SihuaSchool.QUANSHU_MAINSTREAM, null, null, null, null, 2026, false));
        ChartResult renAlt = chartEngine.calculate(ren, new Options(ZiweiConfig.SihuaSchool.REN_LIANG_ZI_FU_WU, null, null, null, null, 2026, false));
        assertEquals("左辅", renDef.sihua().get(2).star());
        assertEquals("天府", renAlt.sihua().get(2).star());

        // 子时换日：23:30 在 MIDNIGHT_0 与 ZI_START_23 下农历日差 1
        Birth lateZi = new Birth(CalendarType.SOLAR, 1995, 6, 15, 23, 30, null, false, Gender.MALE);
        ChartResult c0 = chartEngine.calculate(lateZi, new Options(null, null, null, ZiweiConfig.ZiHourDayChange.MIDNIGHT_0, null, 2026, false));
        ChartResult c23 = chartEngine.calculate(lateZi, new Options(null, null, null, ZiweiConfig.ZiHourDayChange.ZI_START_23, null, 2026, false));
        assertNotEquals(c0.lunarDay(), c23.lunarDay());

        // 闰月口径：2023 闰二月
        Birth leap = new Birth(CalendarType.LUNAR, 2023, 2, 10, 10, 0, null, true, Gender.MALE);
        ChartResult asNext = chartEngine.calculate(leap, new Options(null, null, null, null, ZiweiConfig.LeapMonthRule.AS_NEXT_MONTH, 2026, false));
        ChartResult asCurr = chartEngine.calculate(leap, new Options(null, null, null, null, ZiweiConfig.LeapMonthRule.AS_CURRENT_MONTH, 2026, false));
        assertEquals(3, asNext.effectiveLunarMonth());
        assertEquals(2, asCurr.effectiveLunarMonth());
    }

    @Test
    void rulesLoadedAnonymizedAndMatchedCorrectly() {
        assertEquals(564, ruleSet.rules().size());
        String mask = SourceAnonymizer.INSTANCE.titleMask();
        for (ZiweiRuleSet.ZiweiRule r : ruleSet.rules()) {
            assertFalse(r.text().contains("【草案】"), "残留草案字样: " + r.id());
            assertFalse(r.text().contains("B3-M01"), "残留内部编号: " + r.id());
            if (r.modern()) {
                for (Citation c : r.citations()) {
                    assertEquals(mask, c.book(), "现代文献未匿名: " + r.id());
                    assertNull(c.quote(), "现代文献不可带原文直引: " + r.id());
                }
            }
        }

        ReadingResult res = ruleEngine.reading(new ReadingRequest(
                new Birth(CalendarType.SOLAR, 1995, 6, 15, 14, 30, null, false, Gender.MALE),
                new Options(null, null, null, null, null, 2026, false),
                null));
        assertTrue(res.matchedCount() >= 20, "14主星入十二宫至少应命中20+条规则，实际: " + res.matchedCount());
        assertEquals(res.matchedCount(), res.conclusions().size());
        assertFalse(res.sections().isEmpty());

        // 专题过滤
        ReadingResult wealthOnly = ruleEngine.reading(new ReadingRequest(
                new Birth(CalendarType.SOLAR, 1995, 6, 15, 14, 30, null, false, Gender.MALE),
                null,
                List.of("WEALTH")));
        assertTrue(wealthOnly.matchedCount() > 0);
        assertTrue(wealthOnly.conclusions().stream().allMatch(c -> c.topics().contains("WEALTH")));
    }

    @Test
    void contentSwitchFilteringAndDetailsRegistrationWork() {
        // 核对 categories.json 与 ContentDetails 完整注册
        List<ContentCatalog.Entry> zwEntries = ContentCatalog.INSTANCE.entries().stream()
                .filter(e -> "ziwei".equals(e.module())).toList();
        assertEquals(137, zwEntries.size());
        for (ContentCatalog.Entry e : zwEntries) {
            ContentDetails.Info info = ContentDetails.INSTANCE.info(e.id());
            assertNotNull(info, "ContentDetails 缺少紫微条目: " + e.id());
            assertNotNull(info.title(), "标题为空: " + e.id());
            assertNotNull(info.text(), "正文为空: " + e.id());
        }

        // 测试 ContentFilter 隐藏 KIN_HARM
        ReadingResult full = ruleEngine.reading(new ReadingRequest(
                new Birth(CalendarType.SOLAR, 1995, 6, 15, 14, 30, null, false, Gender.MALE),
                null, null));
        long kinCount = full.conclusions().stream().filter(c -> c.contentCategories().contains("KIN_HARM")).count();
        assertTrue(kinCount > 0, "测试命盘应命中至少一条 KIN_HARM 规则");

        ContentFilter filter = new ContentFilter(Set.of("KIN_HARM"), om);
        ReadingResult filtered = filter.apply(full);
        assertEquals(full.matchedCount() - kinCount, filtered.matchedCount());
        assertEquals(filtered.matchedCount(), filtered.conclusions().size());
        assertTrue(filtered.conclusions().stream().noneMatch(c -> c.contentCategories().contains("KIN_HARM")));
        int secSum = filtered.sections().stream().mapToInt(s -> s.conclusions().size()).sum();
        assertEquals(filtered.matchedCount(), secSum);
    }
}

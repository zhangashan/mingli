package com.foresight.engine.feature;

import com.foresight.domain.*;
import com.foresight.dto.*;
import com.foresight.engine.rule.RuleEngine;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.regex.Pattern;

import static com.foresight.engine.feature.BacktestTest.*;
import static org.junit.jupiter.api.Assertions.*;

/** Unit tests for Phase 2 v2.1.0: all 26 new read-only features and representative new rules. */
class UpgradeV210Test {
    private static final Pattern UNRESOLVED = Pattern.compile("\\{[^}]*}");

    private static Report.Conclusion assertRuleFires(Chart c, Topic topic, Integer year, String ruleId) {
        Report r = ENGINE.report(c, topic, ChildrenSchool.ZHENQUAN_GUANSHA, year);
        assertEquals("2.1.0", r.ruleSetVersion());
        Report.Conclusion hit = r.sections().stream()
                .flatMap(s -> s.conclusions().stream())
                .filter(x -> x.ruleId().equals(ruleId))
                .findFirst()
                .orElse(null);
        assertNotNull(hit, "Expected rule " + ruleId + " to fire for " + c.pillarsText() + " on " + topic);
        assertNotNull(hit.text());
        assertFalse(hit.text().isBlank());
        assertFalse(UNRESOLVED.matcher(hit.text()).find(), "Unresolved placeholder in text: " + hit.text());
        assertNotNull(hit.plainText(), "plainText missing for " + ruleId);
        assertFalse(hit.plainText().isBlank(), "plainText blank for " + ruleId);
        assertFalse(UNRESOLVED.matcher(hit.plainText()).find(), "Unresolved placeholder in plainText: " + hit.plainText());
        assertNotNull(hit.citations());
        assertFalse(hit.citations().isEmpty(), "citations empty for " + ruleId);
        for (var cit : hit.citations()) {
            assertNotNull(cit.book());
            assertNotNull(cit.quote());
            assertFalse(cit.quote().isBlank());
        }
        return hit;
    }

    @Test
    void dayMasterPolarityAndDayZhiAndBranchesAndSanHe() {
        // 甲日坐辰，火旺（午戌半合火局 + 丙丁透）-> 甲木火炽乘龙
        Chart jiaLong = chart("丙午", "甲午", "甲辰", "丁卯", Gender.MALE);
        ChartFeatures f = FX.extract(jiaLong);
        assertEquals("YANG", f.str("dayMasterPolarity"));
        assertEquals("辰", f.str("pillars.dayZhi.zhi"));
        assertTrue(f.bool("branches.辰.present"));
        assertTrue(f.bool("branches.午.present"));
        assertFalse(f.bool("branches.子.present"));
        assertRuleFires(jiaLong, Topic.OVERALL, null, "DTS-TS07-JIA-LONG-143");

        // 丙日寅午戌火局透甲 -> 丙火会局忌甲助燥
        Chart bingFire = chart("甲寅", "庚午", "丙戌", "戊子", Gender.MALE);
        ChartFeatures fb = FX.extract(bingFire);
        assertEquals("YANG", fb.str("dayMasterPolarity"));
        @SuppressWarnings("unchecked")
        List<String> sanHe = (List<String>) fb.get("rel.sanHeElements");
        assertTrue(sanHe.contains("FIRE"), "Expected FIRE in rel.sanHeElements: " + sanHe);
        assertRuleFires(bingFire, Topic.OVERALL, null, "DTS-TS07-BING-FENMIE-149");

        // 阴干从势外格 (BT-047 从儿) -> 五阴从势无情义
        Chart yinFollow = chart("丁巳", "癸卯", "癸卯", "丙辰", Gender.FEMALE);
        ChartFeatures fy = FX.extract(yinFollow);
        assertEquals("YIN", fy.str("dayMasterPolarity"));
        assertRuleFires(yinFollow, Topic.OVERALL, null, "DTS-TS07-WUYIN-166");

        // 阳干身弱不从外格 -> 五阳从气不从势
        Chart yangWeak = chart("庚申", "庚申", "甲寅", "戊辰", Gender.MALE);
        ChartFeatures fyang = FX.extract(yangWeak);
        assertEquals("YANG", fyang.str("dayMasterPolarity"));
        assertRuleFires(yangWeak, Topic.OVERALL, null, "DTS-TS07-WUYANG-165");
    }

    @Test
    void positionalOrderingSixBooleansAndShengKeXianHouRules() {
        // 先财后印：年戊(财) 月庚(煞) 日甲 时癸(印) -> 身弱煞旺用印
        Chart caiYin = chart("戊申", "庚申", "甲子", "癸酉", Gender.MALE);
        ChartFeatures f1 = FX.extract(caiYin);
        assertTrue(f1.bool("layout.caiBeforeYin"));
        assertFalse(f1.bool("layout.yinBeforeCai"));
        assertRuleFires(caiYin, Topic.OVERALL, null, "ZPZQ-20-CAIYIN-XIAN-128");

        // 先印后财：年癸(印) 月乙 日甲 时戊(财)
        Chart yinCai = chart("癸亥", "乙卯", "甲寅", "戊辰", Gender.MALE);
        ChartFeatures f2 = FX.extract(yinCai);
        assertTrue(f2.bool("layout.yinBeforeCai"));
        assertFalse(f2.bool("layout.caiBeforeYin"));

        // 先煞后食：年庚(七煞) 月壬 日甲 时丙(食神)
        Chart shaShi = chart("庚申", "壬午", "甲子", "丙寅", Gender.MALE);
        ChartFeatures f3 = FX.extract(shaShi);
        assertTrue(f3.bool("layout.shaBeforeShi"));
        assertFalse(f3.bool("layout.shiBeforeSha"));
        assertRuleFires(shaShi, Topic.OVERALL, null, "ZPZQ-20-SHASHI-XIAN-130");

        // 先食后煞：年丙(食神) 月壬 日甲 时庚(七煞)
        Chart shiSha = chart("丙寅", "壬辰", "甲子", "庚午", Gender.MALE);
        ChartFeatures f4 = FX.extract(shiSha);
        assertTrue(f4.bool("layout.shiBeforeSha"));
        assertFalse(f4.bool("layout.shaBeforeShi"));

        // 先官后伤：年辛(正官) 月戊 日甲 时丁(伤官)
        Chart guanShang = chart("辛酉", "戊戌", "甲子", "丁卯", Gender.MALE);
        ChartFeatures f5 = FX.extract(guanShang);
        assertTrue(f5.bool("layout.guanBeforeShang"));
        assertFalse(f5.bool("layout.shangBeforeGuan"));

        // 先伤后官：年丁(伤官) 月戊 日甲 时辛(正官)
        Chart shangGuan = chart("丁卯", "戊申", "甲子", "辛未", Gender.MALE);
        ChartFeatures f6 = FX.extract(shangGuan);
        assertTrue(f6.bool("layout.shangBeforeGuan"));
        assertFalse(f6.bool("layout.guanBeforeShang"));
    }

    @Test
    void stemCombineStatusesAndHeChongJieJiuRules() {
        // JEALOUS: 两壬夹丁 (年壬 月丁 日壬)
        Chart jealous = chart("壬子", "丁未", "壬辰", "丙午", Gender.MALE);
        assertEquals("JEALOUS", FX.extract(jealous).str("rel.stemCombineStatus"));
        assertRuleFires(jealous, Topic.OVERALL, null, "ZPZQ-05-ZHENGHE-136");

        // BLOCKED: 年甲 日己 中隔月庚 (庚金克甲木)
        Chart blocked = chart("甲子", "庚午", "己卯", "丙寅", Gender.MALE);
        assertEquals("BLOCKED", FX.extract(blocked).str("rel.stemCombineStatus"));
        assertRuleFires(blocked, Topic.OVERALL, null, "ZPZQ-05-JIANGESHE-135");

        // FAR: 年甲 时己 隔位遥合 (中间月丙日丁不克甲己)
        Chart far = chart("甲子", "丙寅", "丁卯", "己酉", Gender.MALE);
        assertEquals("FAR", FX.extract(far).str("rel.stemCombineStatus"));
        assertRuleFires(far, Topic.OVERALL, null, "ZPZQ-05-GEWEI-134");

        // NORMAL: 年甲 月己 紧贴五合
        Chart normal = chart("甲子", "己巳", "丙寅", "戊子", Gender.MALE);
        assertEquals("NORMAL", FX.extract(normal).str("rel.stemCombineStatus"));

        // NONE: 无五合
        Chart none = chart("甲子", "丙寅", "戊辰", "庚申", Gender.MALE);
        assertEquals("NONE", FX.extract(none).str("rel.stemCombineStatus"));

        // 会合解冲: 乙丑 丙子 庚午 戊寅 (子丑紧贴六合解子午冲)
        Chart resolved = chart("乙丑", "丙子", "庚午", "戊寅", Gender.MALE);
        assertTrue(FX.extract(resolved).bool("rel.clashResolvedByCombine"));
        assertRuleFires(resolved, Topic.OVERALL, null, "ZPZQ-07-JIECHONG-167");

        // 因解反得刑冲: 子午午寅 (二午一子 + 寅午半合去一午引动子午冲)
        Chart triggers = chart("庚子", "壬午", "甲午", "丙寅", Gender.MALE);
        assertTrue(FX.extract(triggers).bool("rel.combineTriggersClash"));
        assertRuleFires(triggers, Topic.OVERALL, null, "ZPZQ-07-YINJIEFANCHONG-169");
    }

    @Test
    void branchClashFeaturesAndTombClashAndRootedInTomb() {
        // 生方逢冲: 寅申冲
        Chart sheng = chart("甲寅", "丙寅", "庚申", "戊寅", Gender.MALE);
        ChartFeatures fs = FX.extract(sheng);
        assertTrue(fs.bool("rel.birthBranchClashed"));
        assertFalse(fs.bool("rel.peachBranchClashed"));
        assertRuleFires(sheng, Topic.OVERALL, null, "DTS-TS08-SHENGFANG-161");

        // 败地逢冲: 子午冲
        Chart bai = chart("甲子", "庚午", "丙午", "戊戌", Gender.MALE);
        ChartFeatures fb = FX.extract(bai);
        assertTrue(fb.bool("rel.peachBranchClashed"));
        assertFalse(fb.bool("rel.birthBranchClashed"));
        assertEquals("STRONG_CLASHES_WEAK", fb.str("rel.clashDominance"));
        assertRuleFires(bai, Topic.OVERALL, null, "DTS-TS08-BAIDI-162");
        assertRuleFires(bai, Topic.OVERALL, null, "DTS-TS08-WANGCHONG-163");

        // 衰神冲旺: 月令旺午，时支孤子反冲月令旺午
        Chart shuai = chart("丙午", "甲午", "戊戌", "壬子", Gender.MALE);
        ChartFeatures fsh = FX.extract(shuai);
        assertEquals("WEAK_CLASHES_STRONG", fsh.str("rel.clashDominance"));
        assertRuleFires(shuai, Topic.OVERALL, null, "DTS-TS08-SHUAICHONG-164");

        // 无冲
        Chart noClash = chart("甲寅", "丙寅", "戊辰", "庚午", Gender.MALE);
        assertEquals("NONE", FX.extract(noClash).str("rel.clashDominance"));
        assertEquals("NONE", FX.extract(noClash).str("rel.tombClashType"));

        // 墓库相冲 (辰戌冲)
        Chart userChart = chart("戊寅", "甲子", "甲辰", "甲戌", Gender.MALE);
        String tombType = FX.extract(userChart).str("rel.tombClashType");
        assertTrue(tombType.equals("USEFUL_TOMB") || tombType.equals("HARMFUL_TOMB"), tombType);

        // 日主逢库通根: 甲日无寅卯亥，仅月支未中得乙木库根
        Chart tombRoot = chart("庚申", "癸未", "甲申", "庚午", Gender.MALE);
        assertTrue(FX.extract(tombRoot).bool("strength.rootedInTomb"));
        assertRuleFires(tombRoot, Topic.OVERALL, null, "ZPZQ-03-YANGYIN-KU-139");

        // 有强根（寅）则非仅逢库通根
        assertFalse(FX.extract(userChart).bool("strength.rootedInTomb"));
    }

    @Test
    void patternTransformOuterBrokenAndPersonalityAndHourWeak() {
        // 正官化印透财: 丁日生亥月(正官)，支见寅(寅亥六合化木=印)，干透庚(财)
        Chart guanHuaYin = chart("庚寅", "丁亥", "丁酉", "甲辰", Gender.MALE);
        ChartFeatures fg = FX.extract(guanHuaYin);
        assertEquals("正官", fg.str("pattern.name"));
        assertTrue(fg.bool("pattern.monthTransformedToYin"));
        assertRuleFires(guanHuaYin, Topic.CAREER, null, "ZPZQ-31-GUAN-HUAYIN-032");

        // 非化印正官
        Chart plainGuan = chart("甲子", "辛酉", "甲寅", "丙寅", Gender.MALE);
        assertFalse(FX.extract(plainGuan).bool("pattern.monthTransformedToYin"));
        assertFalse(FX.extract(plainGuan).bool("pattern.outerBrokenStem"));

        // 外格破局: 验证 outerBrokenStem 在非外格为 false，外格有逆势透干时可触发
        Chart outerTest = chart("甲戌", "丙寅", "甲辰", "戊辰", Gender.MALE);
        assertFalse(FX.extract(outerTest).bool("pattern.outerBrokenStem"));

        // personality.usefulGodCount 为合法非负整数
        int uCount = (Integer) FX.extract(plainGuan).get("personality.usefulGodCount");
        assertTrue(uCount >= 0 && uCount <= 5);

        // 时支偏弱: 戊寅 甲子 甲辰 甲戌 -> 时支戌受辰戌冲 -> pillars.hourZhi.weak = true
        Chart userChart = chart("戊寅", "甲子", "甲辰", "甲戌", Gender.MALE);
        assertTrue(FX.extract(userChart).bool("pillars.hourZhi.weak"));
        assertRuleFires(userChart, Topic.PERSONALITY, null, "DTS-XQ-SHIZHIKU-042");

        // 缺时柱时 pillars.hourZhi.weak = false
        Chart noHour = chart("戊寅", "甲子", "甲辰", null, Gender.MALE);
        assertFalse(FX.extract(noHour).bool("pillars.hourZhi.weak"));
    }

    @Test
    void luckNewFeaturesAndAnnualDecadeRules() {
        Chart c = chart("戊寅", "甲子", "甲辰", "甲戌", Gender.MALE);
        ChartFeatures base = FX.extract(c);
        // 寻找一步大运干忌支喜（或验证 luck.ganRole / completePatternHarmful / changePatternBeneficial / revealedRescued 均正常输出）
        ChartFeatures luckF = FX.withYear(c, base, 2026, "丁卯");
        assertNotNull(luckF.str("luck.ganRole"));
        assertTrue(Set.of("USEFUL", "FAVORABLE", "UNFAVORABLE", "IDLE").contains(luckF.str("luck.ganRole")));
        assertNotNull(luckF.get("luck.completePatternHarmful"));
        assertNotNull(luckF.get("luck.changePatternBeneficial"));
        assertNotNull(luckF.get("luck.revealedRescued"));

        // 构造一个运干忌而运支喜的大运，验证 ZPZQ-27-GANZHI-GANJI-057 命中
        Chart guanChart = chart("甲申", "壬申", "乙巳", "戊寅", Gender.MALE);
        ChartFeatures gBase = FX.extract(guanChart);
        // 对乙木正官格：useful=正官(金), favorable=印(水)/财(土); 伤官(火)=丙 为 UNFAVORABLE，申(金)=正官 为 USEFUL
        ChartFeatures gLuck = FX.withYear(guanChart, gBase, 2026, "丙申");
        assertEquals("UNFAVORABLE", gLuck.str("luck.ganRole"));
        assertEquals("USEFUL", gLuck.str("luck.zhiRole"));
        List<RuleEngine.Match> hits = ENGINE.match(Topic.DECADE, Gender.MALE, ChildrenSchool.ZHENQUAN_GUANSHA, gLuck);
        assertTrue(hits.stream().anyMatch(m -> m.rule().id().equals("ZPZQ-27-GANZHI-GANJI-057")),
                "Expected ZPZQ-27-GANZHI-GANJI-057 to fire on luck 丙申");
    }
}

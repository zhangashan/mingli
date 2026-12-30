package com.foresight.engine.ziwei;

import com.foresight.dto.Ziwei.*;

import java.util.*;

/** 将紫微命盘抽取为规则条件评估所需的特征路径映射（兼容第一批与第三批全部路径）。 */
public final class ZiweiFeatureExtractor {
    private ZiweiFeatureExtractor() {}

    public static Map<String, Object> extract(ChartResult chart) {
        Map<String, Object> f = new HashMap<>();
        f.put("chart.exists", chart != null);

        // 基础出生与性别特征
        f.put("gender", chart.gender().name());
        f.put("birth.yearBranch", chart.yearGanZhi().substring(1));
        f.put("birth.monthBranch", chart.monthGanZhi().substring(1));
        f.put("birth.hourBranch", chart.hourBranch());

        Boolean incChild = chart.appliedOptions() != null ? chart.appliedOptions().includeChildRules() : null;
        boolean isChild = incChild != null ? incChild : chart.nominalAge() <= 12;
        f.put("subject.isChild", isChild);

        // 按地支与宫名索引
        Map<String, PalaceInfo> byBranch = new HashMap<>();
        Map<String, PalaceInfo> byName = new HashMap<>();
        Map<String, String> starToBranch = new HashMap<>();
        PalaceInfo ming = null;

        for (PalaceInfo p : chart.palaces()) {
            byBranch.put(p.branch(), p);
            byName.put(p.name(), p);
            if (p.isMing()) ming = p;
            List<String> allStars = allStarNames(p);
            for (String s : allStars) starToBranch.putIfAbsent(s, p.branch());

            // 第三批路径：ziwei.palaces.<宫名>.hasStar
            f.put("ziwei.palaces." + p.name() + ".hasStar", allStars);
            if ("交友宫".equals(p.name())) {
                f.put("ziwei.palaces.奴仆宫.hasStar", allStars);
            }

            // 规则条件使用已排出的生年四化，不改变排盘结果。
            List<String> palaceSihua = new ArrayList<>();
            List<String> palaceStarSihua = new ArrayList<>();
            for (StarInfo si : allStars(p)) {
                if (si.sihua() != null) {
                    palaceSihua.add(si.sihua());
                    palaceStarSihua.add(si.name() + si.sihua());
                }
            }
            f.put("ziwei.palaces." + p.name() + ".sihua", List.copyOf(palaceSihua));
            f.put("ziwei.palaces." + p.name() + ".starSihua", List.copyOf(palaceStarSihua));
        }
        List<String> chartStarSihua = new ArrayList<>();
        for (SihuaInfo si : chart.sihua()) {
            chartStarSihua.add(si.star() + si.type());
        }
        f.put("chart.starSihua", List.copyOf(chartStarSihua));

        // 命宫与三方四正特征
        if (ming != null) {
            List<String> mingStars = allStarNames(ming);
            f.put("ming.branch", ming.branch());
            f.put("ming.stars", mingStars);
            f.put("ming.majorStarCount", ming.mainStars().size());

            // 三方四正会照星曜（本宫 + 对宫 + 三合两宫）
            Set<String> meets = new LinkedHashSet<>(mingStars);
            PalaceInfo opp = byBranch.get(ming.sanFangSiZheng().opposite());
            if (opp != null) {
                List<String> oppStars = allStarNames(opp);
                meets.addAll(oppStars);
                f.put("migration.stars", oppStars);
            }
            for (String tb : ming.sanFangSiZheng().trine()) {
                PalaceInfo tp = byBranch.get(tb);
                if (tp != null) meets.addAll(allStarNames(tp));
            }
            f.put("ming.meets", List.copyOf(meets));

            // 夹宫星曜（前后两宫）
            Set<String> jia = new LinkedHashSet<>();
            for (String ab : ming.sanFangSiZheng().adjacent()) {
                PalaceInfo ap = byBranch.get(ab);
                if (ap != null) jia.addAll(allStarNames(ap));
            }
            f.put("ming.夹", List.copyOf(jia));

            // 空亡、煞星、四化、亮度
            boolean mingVoid = mingStars.contains("地空") || mingStars.contains("地劫") || mingStars.contains("截空");
            f.put("ming.void", mingVoid);

            boolean hasMalefic = mingStars.stream().anyMatch(ZiweiTables.MALEFIC_STARS::contains);
            f.put("ming.hasMalefic", hasMalefic);

            List<String> mingSihua = new ArrayList<>();
            for (StarInfo si : allStars(ming)) {
                if (si.sihua() != null) mingSihua.add(si.sihua());
                if (si.brightness() != null) {
                    f.put("ming.brightness." + si.name(), si.brightness());
                }
            }
            f.put("ming.sihua", List.copyOf(mingSihua));
        }

        // 全局星曜特征
        String sunBranch = starToBranch.get("太阳");
        String moonBranch = starToBranch.get("太阴");
        if (sunBranch != null) f.put("chart.sunBranch", sunBranch);
        if (moonBranch != null) f.put("chart.moonBranch", moonBranch);

        // 紫微是否得左辅/右弼同宫、三方四正会照或夹宫
        boolean hasFubiWithZiwei = false;
        String zwBranch = starToBranch.get("紫微");
        if (zwBranch != null) {
            PalaceInfo zwPalace = byBranch.get(zwBranch);
            if (zwPalace != null) {
                Set<String> around = new HashSet<>(allStarNames(zwPalace));
                PalaceInfo opp = byBranch.get(zwPalace.sanFangSiZheng().opposite());
                if (opp != null) around.addAll(allStarNames(opp));
                for (String b : zwPalace.sanFangSiZheng().trine()) {
                    PalaceInfo p = byBranch.get(b);
                    if (p != null) around.addAll(allStarNames(p));
                }
                for (String b : zwPalace.sanFangSiZheng().adjacent()) {
                    PalaceInfo p = byBranch.get(b);
                    if (p != null) around.addAll(allStarNames(p));
                }
                hasFubiWithZiwei = around.contains("左辅") || around.contains("右弼");
            }
        }
        f.put("chart.hasFubiWithZiwei", hasFubiWithZiwei);

        return f;
    }

    private static List<StarInfo> allStars(PalaceInfo p) {
        List<StarInfo> out = new ArrayList<>();
        out.addAll(p.mainStars());
        out.addAll(p.auxStars());
        out.addAll(p.shaStars());
        out.addAll(p.miscStars());
        return out;
    }

    private static List<String> allStarNames(PalaceInfo p) {
        return allStars(p).stream().map(StarInfo::name).toList();
    }
}

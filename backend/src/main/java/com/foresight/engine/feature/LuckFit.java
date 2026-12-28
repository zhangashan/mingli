package com.foresight.engine.feature;

import java.util.*;

import static com.foresight.engine.feature.Bazi.*;

/** 本格取运表 (§13.2). Entries may be groups or single ten gods. */
record LuckFit(Set<String> good, Set<String> bad) {

    private static LuckFit of(String g, String b) { return new LuckFit(split(g), split(b)); }
    private static Set<String> split(String s) { return s.isEmpty() ? Set.of() : new LinkedHashSet<>(Arrays.asList(s.split("、"))); }

    boolean isGood(String god) { return good.contains(god) || good.contains(group(god)); }
    boolean isBad(String god) { return bad.contains(god) || bad.contains(group(god)); }

    Set<String> badGroups() {
        Set<String> s = new LinkedHashSet<>();
        for (String b : bad) s.add(GROUPS.contains(b) ? b : group(b));
        return s;
    }

    String fit(String ganGod, String zhiGod) {
        if (isBad(zhiGod)) return "BAD";
        if (isGood(zhiGod)) return isBad(ganGod) ? "NEUTRAL" : "GOOD";
        if (isGood(ganGod)) return "GOOD";
        if (isBad(ganGod)) return "BAD";
        return "NEUTRAL";
    }

    static LuckFit forModel(ChartModel m) {
        boolean weak = m.score < 50;
        double cai = m.grp("财").share, yin = m.grp("印").share, shi = m.grp("食伤").share, sha = m.grp("官煞").share;
        String key = m.outer != null ? m.outer : m.subtype;
        return switch (key) {
            case "官用财" -> of(weak ? "印、比劫" : "财、官煞", "食伤");
            case "官佩印" -> weak ? of("比劫、印", "财") : of("财、食伤", "");
            case "官财印并用" -> of("官煞、比劫", "食伤");
            case "官带伤用印" -> of("官煞、印", "财");
            case "官带煞" -> of("食伤、财", "七煞");
            case "孤官" -> of("财、印", "食伤");
            case "财旺生官" -> of("比劫、印", "七煞、伤官");
            case "财用食生" -> of(weak ? "比劫" : "财、食伤", "正官、印");
            case "财格佩印" -> of("官煞、印", "食伤");
            case "财用食印" -> of(weak ? "比劫、印" : "财、食伤", "正官");
            case "财带伤官" -> of("财、食伤", "七煞、印");
            case "财带七煞" -> of("食伤、比劫", "财");
            case "财用煞印" -> of("印", "财");
            case "单用财" -> weak ? of("比劫、印", "财") : of("食伤、财", "");
            case "印绶用官" -> of("财、食伤", "比劫");
            case "印用官带伤食" -> of("官煞、印", "食伤");
            case "印用伤食" -> of("财、食伤", "正官");
            case "印用七煞" -> of("食伤、比劫", "财");
            case "印用煞带伤食" -> of("比劫、印、食伤", "正官、财");
            case "印绶遇财" -> atLeast(m.grp("印").level, "STRONG") ? of("财、食伤", "比劫、印") : of("比劫、印", "财、食伤");
            case "印官煞竞透" -> of("食伤、印、比劫", "财、官煞");
            case "单用印" -> weak ? of("官煞、比劫", "食伤、财") : of("食伤、财", "官煞、比劫");
            case "食神生财" -> of(weak ? "比劫" : "财、食伤", "官煞");
            case "食用煞印" -> of("印、比劫", "财");
            case "食神带煞" -> of("印、食伤", "财");
            case "食神带印", "食神带印透财" -> of("财、食伤", "印、官煞");
            case "单用食神" -> of("财", "印");
            case "煞用食制" -> of(m.weakBody() ? "比劫" : sha >= shi ? "食伤" : "官煞", "印、正官");
            case "煞用印绶" -> of("印、比劫", "财");
            case "七煞用财" -> of("财、食伤", "印、比劫");
            case "煞带正官" -> of("比劫、食伤", "印");
            case "煞用刃当" -> of(atLeast(m.grp("官煞").level, "STRONG") ? "食伤、印" : "官煞", "正官");
            case "煞无制" -> of("食伤、印", "财");
            case "伤官用财" -> of(weak ? "印、比劫" : "财、食伤", "官煞");
            case "伤官佩印" -> of("官煞、印", "财");
            case "伤官兼用财印" -> cai >= yin ? of("印", "财") : of("财", "印");
            case "伤官用煞印" -> of("印、食伤", "财、正官");
            case "伤官带煞" -> of("印、食伤", "财");
            case "伤官用官" -> of("财、印", "食伤");
            case "单用伤官" -> of("财、印", "官煞");
            case "阳刃用官" -> of("官煞、财", "食伤");
            case "阳刃用煞" -> atLeast(m.grp("官煞").level, "STRONG") ? of("比劫、印", "官煞") : of("官煞", "比劫、印");
            case "阳刃官煞并出", "禄劫官煞并出" -> of("食伤、比劫", "财、官煞");
            case "阳刃用财", "禄劫用财", "禄劫无用" -> of("食伤、财", "比劫");
            case "阳刃用食伤" -> of("财、食伤", "印");
            case "阳刃无制" -> of("官煞、食伤", "比劫");
            case "禄劫用官印护" -> of("财", "七煞");
            case "禄劫用官财生" -> of("印、财", "食伤、七煞");
            case "禄劫用财带伤食" -> of(cai + shi >= 50 ? "印" : "财、食伤", "正官");
            case "禄劫用煞食制" -> of(shi >= sha ? "官煞" : "食伤", "印");
            case "禄劫用伤食" -> of("财", "印、正官");
            case "专旺" -> of("比劫、食伤", "官煞");
            case "从财" -> of("食伤、财", "比劫、印");
            case "从煞" -> of("财、官煞", "食伤、比劫");
            case "从儿" -> of("食伤、财", "官煞、印");
            case "化气" -> { String g = m.eGroup(m.transformE); yield of(g + "、" + generatedBy(g), controlledBy(g)); }
            case "假化" -> { String g = m.eGroup(m.transformE); yield of(g, controlledBy(g)); }
            case "假从" -> of(m.followGroup + "、" + generatedBy(m.followGroup), "比劫、印");
            default -> of("", "");
        };
    }
}

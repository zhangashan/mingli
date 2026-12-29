package com.foresight.engine.meihua;

import com.foresight.engine.meihua.MeihuaRuleSet.Gua;
import com.foresight.engine.meihua.MeihuaRuleSet.Term;

import java.util.*;

import static com.foresight.engine.meihua.MeihuaRuleSet.*;

/** 把一卦展开为 conditionSpec 与应期外应规则所用的特征表。 */
final class MeihuaFeatures {
    private MeihuaFeatures() {}

    static final List<String> OTHERS = List.of("yong", "hu.ti", "hu.yong", "bian");
    static final Set<String> PATHS;
    static {
        Set<String> p = new HashSet<>(List.of(
                "ben.hexagram", "ben.upper", "ben.lower", "ben.movingLine",
                "ti.trigram", "ti.element", "ti.position", "ti.strength", "yong.supported",
                "hu.trigrams", "hu.relations", "huBian.support", "inner.tendency",
                "others.generatesTiTrigrams", "others.controlsTiTrigrams", "others.maxGenerateStrength",
                "others.maxControlStrength", "others.generatorControlled", "others.controllerControlled",
                "party.ti", "party.yong", "party.balance", "party.allWeak",
                "month.zhi", "month.term", "month.season"));
        for (String o : OTHERS) for (String k : List.of("trigram", "element", "relation", "strength")) p.add(o + "." + k);
        for (String r : RELATIONS) { p.add("hu.count." + r); p.add("others.count." + r); }
        for (String c : CODES) p.add("chart.count." + c);
        for (String e : ELEMENTS) p.add("chart.countEl." + e);
        for (String c : "posture intent hasExternal external.relation external.tendency external.motion external.facing external.intensity direction.relation day.relation employed weather".split(" "))
            p.add("context." + c);
        p.addAll(List.of("casting.system", "casting.method", "casting.quietRoom", "casting.forOther", "casting.hasTrigger",
                "querent.posture", "question.tone", "question.topic", "timing.horizon", "timing.useShengKeMonth",
                "chart.hasShengTi", "chart.hasKeTi", "chart.hasHu", "chart.hasBian", "chart.complete",
                "chart.shengKeCount", "chart.dominantElement", "hu.shengTi", "bian.shengTi", "season.rulingElement",
                "reading.needReason", "reading.overrideTiYong", "waiying.present", "waiying.channel",
                "waiying.objectShape", "waiying.type", "waiying.direction", "waiying.motion"));
        PATHS = Set.copyOf(p);
    }

    /** 「凡占天时，不分体用」：只保留本卦、全卦卦象、时令及不含体用取用的方法类特征。 */
    static final Set<String> NEUTRAL = Set.of("hu.trigrams", "casting.system", "casting.method", "casting.hasTrigger",
            "querent.posture", "context.posture", "context.weather", "question.topic", "timing.horizon",
            "chart.hasHu", "chart.hasBian", "reading.needReason");

    static boolean neutral(String path) {
        if (path.equals("casting.system")) return false; // 先/后天应期取法都牵涉体用卦气
        return NEUTRAL.contains(path) || path.startsWith("ben.") || path.startsWith("month.")
                || path.startsWith("chart.count.") || path.startsWith("chart.countEl.");
    }

    static String tendency(String rel) {
        return switch (rel) {
            case "YONG_SHENG_TI", "BI_HE", "TI_KE_YONG" -> "FAVORABLE";
            default -> "UNFAVORABLE";
        };
    }

    static String season(String zhi) {
        int i = Math.floorMod(ZHI.indexOf(zhi) - 2, 12) / 3;
        return List.of("SPRING", "SUMMER", "AUTUMN", "WINTER").get(i);
    }

    static Map<String, Object> of(MeihuaRuleSet s, MeihuaCaster.Board b, String zhi) {
        Map<String, Object> f = new HashMap<>();
        Term t = s.terms.get(zhi);
        Gua ti = b.ti(), yong = b.yong();
        List<Gua> huBian = List.of(b.huTi(), b.huYong(), b.bianGua());
        List<Gua> others = List.of(yong, b.huTi(), b.huYong(), b.bianGua());
        List<Gua> all = List.of(ti, yong, b.huTi(), b.huYong(), b.bianGua());

        f.put("ben.hexagram", s.hexagram(b.upper(), b.lower()).name());
        f.put("ben.upper", b.upper().code());
        f.put("ben.lower", b.lower().code());
        f.put("ben.movingLine", b.movingLine());
        f.put("month.zhi", zhi);
        f.put("month.term", t.term());
        f.put("month.season", season(zhi));
        f.put("season.rulingElement", t.element());

        f.put("ti.trigram", ti.code());
        f.put("ti.element", ti.element());
        f.put("ti.position", b.tiPosition());
        f.put("ti.strength", t.strength().get(ti.code()));
        List<String> rels = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Gua g = others.get(i);
            String o = OTHERS.get(i), r = s.relation(ti, g);
            rels.add(r);
            f.put(o + ".trigram", g.code());
            f.put(o + ".element", g.element());
            f.put(o + ".relation", r);
            f.put(o + ".strength", t.strength().get(g.code()));
        }
        List<String> hu = rels.subList(1, 3), hb = rels.subList(1, 4);
        f.put("yong.supported", huBian.stream().anyMatch(g -> s.generates.get(g.element()).equals(yong.element())));
        f.put("hu.trigrams", List.of(b.huUpper().code(), b.huLower().code()));
        f.put("hu.relations", List.of(s.relation(ti, b.huUpper()), s.relation(ti, b.huLower())));
        for (String r : RELATIONS) {
            f.put("hu.count." + r, Collections.frequency(hu, r));
            f.put("others.count." + r, Collections.frequency(rels, r));
        }

        List<Gua> gen = others.stream().filter(g -> s.relation(ti, g).equals("YONG_SHENG_TI")).toList();
        List<Gua> ctl = others.stream().filter(g -> s.relation(ti, g).equals("YONG_KE_TI")).toList();
        f.put("others.generatesTiTrigrams", gen.stream().map(Gua::code).distinct().toList());
        f.put("others.controlsTiTrigrams", ctl.stream().map(Gua::code).distinct().toList());
        if (!gen.isEmpty()) f.put("others.maxGenerateStrength", maxStrength(gen, t));
        if (!ctl.isEmpty()) f.put("others.maxControlStrength", maxStrength(ctl, t));
        f.put("others.generatorControlled", controlled(s, gen, others));
        f.put("others.controllerControlled", controlled(s, ctl, others));

        boolean good = hb.contains("YONG_SHENG_TI") || hb.contains("BI_HE"), bad = hb.contains("YONG_KE_TI");
        f.put("huBian.support", good && !bad ? "GOOD" : bad && !good ? "BAD" : "MIXED");
        f.put("inner.tendency", tendency(rels.get(0)));

        List<Gua> party = huBian.stream().filter(g -> g.element().equals(ti.element())).toList();
        int py = ti.element().equals(yong.element()) ? 0
                : (int) huBian.stream().filter(g -> g.element().equals(yong.element())).count();
        f.put("party.ti", party.size());
        f.put("party.yong", py);
        f.put("party.balance", party.size() - py);
        f.put("party.allWeak", !party.isEmpty() && party.stream().allMatch(g -> t.strength().get(g.code()).equals("SHUAI")));

        for (String c : CODES) f.put("chart.count." + c, (int) all.stream().filter(g -> g.code().equals(c)).count());
        for (String e : ELEMENTS) f.put("chart.countEl." + e, (int) all.stream().filter(g -> g.element().equals(e)).count());
        for (String e : ELEMENTS) {
            // 约定：某五行在全卦五卦中占三卦以上，且其所克五行亦在卦中
            if ((int) f.get("chart.countEl." + e) >= 3 && (int) f.get("chart.countEl." + s.controls.get(e)) >= 1) f.put("chart.dominantElement", e);
        }

        f.put("chart.hasShengTi", !gen.isEmpty());
        f.put("chart.hasKeTi", !ctl.isEmpty());
        f.put("chart.hasHu", true);
        f.put("chart.hasBian", true);
        f.put("chart.complete", true);
        f.put("chart.shengKeCount", gen.size() + ctl.size());
        f.put("hu.shengTi", hu.contains("YONG_SHENG_TI"));
        f.put("bian.shengTi", rels.get(3).equals("YONG_SHENG_TI"));
        return f;
    }

    private static String maxStrength(List<Gua> l, Term t) {
        List<String> st = l.stream().map(g -> t.strength().get(g.code())).toList();
        return st.contains("WANG") ? "WANG" : st.contains("PING") ? "PING" : "SHUAI";
    }

    private static boolean controlled(MeihuaRuleSet s, List<Gua> targets, List<Gua> others) {
        return targets.stream().anyMatch(g -> others.stream().anyMatch(o -> s.controls.get(o.element()).equals(g.element())));
    }
}

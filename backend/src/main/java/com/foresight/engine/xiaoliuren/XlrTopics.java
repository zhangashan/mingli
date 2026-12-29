package com.foresight.engine.xiaoliuren;

import com.fasterxml.jackson.databind.JsonNode;
import com.foresight.domain.Gender;
import com.foresight.dto.XiaoLiuRen.*;

import java.time.LocalTime;
import java.util.*;

import static com.foresight.engine.xiaoliuren.XlrRules.*;

/** Topic interpretation following 第十一章 分类断法. */
final class XlrTopics {
    record Outcome(int yongShen, Summary summary, List<Section> sections) {}

    static final Map<String, String> REL_TEXT = Map.of(
            "生", "相生", "助", "比和相助", "克", "相克", "泄", "泄气", "耗", "耗力", "空", "天空不论生克");

    private final XlrRules rules;

    XlrTopics(XlrRules rules) { this.rules = rules; }

    static String yongLabel(String y) {
        if (y.startsWith("REL:") || y.startsWith("GOD:")) return y.substring(4);
        return switch (y) {
            case "PAL:小吉" -> "小吉宫";
            case "SPOUSE" -> "男看妻财，女看官鬼";
            case "DAY" -> "日宫";
            case "SUBJECT" -> "所问六亲";
            default -> "落宫";
        };
    }

    static String starText(XlrChart c, int p) {
        String s = c.starName(p), b = c.branchName(p) + XlrChart.ELEMENTS.get(c.branchEl(p));
        return switch (c.starRelation(p)) {
            case "生" -> s + "生" + b + "，受生";
            case "助" -> s + "与" + b + "比和，受助";
            case "克" -> s + "克" + b + "，受克";
            case "泄" -> b + "生" + s + "，受泄";
            case "耗" -> b + "克" + s + "，受耗";
            default -> "天空临" + c.relative[p] + "，不论生克";
        };
    }

    Conclusion starConclusion(XlrChart c, int p) {
        String r = c.relative[p], rel = c.starRelation(p), t = starText(c, p);
        return switch (rel) {
            case "克" -> conclusion(c.starName(p) + "克" + r, rules.at("/starControl/" + r), "五星");
            case "空" -> conclusion("天空临" + r, rules.at("/skyOn/" + r), "五星");
            case "生", "助" -> derived(c.starName(p) + rel + r, rules.at("/principles/starHelp"), t + "，" + r + "得到助力，较为有利。", "POSITIVE", "五星");
            case "泄" -> derived(r + "受" + c.starName(p) + "泄", rules.at("/principles/starRole"), t + "，" + r + "力量外泄，不太有利。", "CAUTION", "五星");
            default -> derived(r + "受" + c.starName(p) + "耗", rules.at("/principles/starRole"), t + "，" + r + "力量有所消耗。", "NEUTRAL", "五星");
        };
    }

    Conclusion palaceMeaning(int p) { return conclusion(PALACES.get(p) + "宫所主", rules.palace(p).get("meaning"), "六宫"); }

    static String pol(int p) { return XlrChart.isGood(p) ? "POSITIVE" : "NEGATIVE"; }
    static String fortune(int p) { return XlrChart.isGood(p) ? "吉宫" : "凶宫"; }
    static String dir(XlrChart c, int p) {
        String a = c.direction(p), b = c.fineDirection(p);
        return a.equals(b) ? a + "方" : a + "方（细分" + b + "）";
    }

    int yong(JsonNode t, XlrChart c, Gender g, String subject) {
        String y = t.get("yongShen").asText();
        if (y.startsWith("REL:")) return c.palaceOfRelative(y.substring(4));
        if (y.startsWith("GOD:")) return c.palaceOfGod(y.substring(4));
        return switch (y) {
            case "PAL:小吉" -> 4;
            case "DAY" -> c.day;
            case "SPOUSE" -> c.palaceOfRelative(g == Gender.FEMALE ? "官鬼" : "妻财");
            case "SUBJECT" -> c.palaceOfRelative(subject);
            default -> c.self;
        };
    }

    String yongName(JsonNode t, XlrChart c, int p) {
        String y = t.get("yongShen").asText();
        if (y.startsWith("GOD:")) return c.godName(p);
        if (y.startsWith("PAL:")) return "小吉";
        if (y.equals("DAY")) return "日宫";
        return c.relative[p];
    }

    Outcome judge(JsonNode t, XlrChart c, Gender g, String subject, LocalTime time) {
        String id = t.get("id").asText();
        int y = yong(t, c, g, subject);
        String yn = yongName(t, c, y);
        String pn = PALACES.get(y);
        List<Conclusion> list = new ArrayList<>();
        List<Fact> facts = new ArrayList<>();
        String where = yn.equals(pn) ? pn + "宫" : yn.equals("日宫") ? "日宫" + pn : yn + "临" + pn;
        facts.add(new Fact("用神", where + "（" + fortune(y) + "）"));
        facts.add(new Fact("地支 · 六神 · 五星", c.branchName(y) + " · " + c.godName(y) + " · " + c.starName(y)));
        facts.add(new Fact("五星作用", starText(c, y)));

        Conclusion main = null;
        JsonNode onP = XlrRules.optional(t.path("onPalace"), pn);
        JsonNode onG = XlrRules.optional(t.path("onGod"), c.godName(y));
        if (onP != null) { main = conclusion(yn + "临" + pn, onP, "专项"); list.add(main); }
        if (onG != null && !id.equals("LUCKY_DIRECTION")) {
            Conclusion gc = conclusion(c.godName(y) + "临" + (yn.equals(pn) ? pn + "宫" : yn), onG, "专项");
            list.add(gc);
            if (main == null || id.equals("VILLAIN")) main = gc;
        }
        JsonNode onS = t.path("onStar").get(XlrChart.starKey(c.starRelation(y)));
        if (onS != null) list.add(conclusion("五星 · " + starText(c, y), onS, "五星"));

        String verdict = null, polarity = null;
        switch (id) {
            case "GENERAL" -> {
                main = conclusion("自身临" + pn, rules.relative("自身").get("onPalace").get(pn), "自身");
                list.add(main);
                list.add(conclusion(c.godName(y) + "临自身", rules.god(c.godName(y)).get("onRelative").get("自身"), "六神"));
                list.add(conclusion(c.godName(y) + "临" + pn, rules.god(c.godName(y)).get("onPalace").get(pn), "六神"));
                list.add(starConclusion(c, y));
                for (String r : List.of("妻财", "官鬼", "父母", "兄弟", "子孙")) {
                    int p = c.palaceOfRelative(r);
                    list.add(conclusion(r + "临" + PALACES.get(p), rules.relative(r).get("onPalace").get(PALACES.get(p)), r));
                }
            }
            case "WEALTH" -> {
                int bn = rules.branch(c.branch[y]).get("wealthNumber").asInt();
                int pp = rules.palace(y).get("wealthNumber").asInt();
                double amt = (bn + pp) / 2.0;
                String a = amt == Math.floor(amt) ? String.valueOf((int) amt) : String.valueOf(amt);
                Cite ci = cite(t.get("amount"));
                list.add(new Conclusion("财量参考", ci.quote(), "地支" + c.branchName(y) + "为" + bn + "，" + pn + "为" + pp + "，相加除以二得" + a + "分财，仅供参考。",
                        "NEUTRAL", List.of("仅供参考"), List.of(ci)));
                facts.add(new Fact("财量参考", a + "分财"));
                list.add(starConclusion(c, y));
            }
            case "MARRIAGE" -> {
                int d = c.palaceOfGod("青龙");
                String r = c.starRelation(d);
                boolean good = XlrChart.isGood(d) && !r.equals("克");
                list.add(derived("参看青龙 · 临" + PALACES.get(d), t.get("dragon"), "青龙落" + PALACES.get(d) + fortune(d) + "，" + starText(c, d) + "。",
                        good ? "POSITIVE" : XlrChart.isGood(d) ? "CAUTION" : "NEGATIVE", "青龙"));
                facts.add(new Fact("青龙", PALACES.get(d) + "（" + fortune(d) + "）"));
            }
            case "NOBLE" -> {
                String z = rules.branch(c.branch[y]).get("zodiac").asText();
                Cite ci = cite(t.get("zodiac"));
                list.add(new Conclusion("贵人属相", ci.quote(), "父母临" + c.branchName(y) + "，贵人属" + z + "。", "NEUTRAL", List.of("属相"), List.of(ci)));
                facts.add(new Fact("贵人属相", z));
                facts.add(new Fact("贵人方向（青龙）", dir(c, c.palaceOfGod("青龙"))));
            }
            case "VILLAIN" -> {
                int x = c.palaceOfGod("玄武"), s = c.palaceOfGod("腾蛇");
                list.add(derived("小人方向与相貌", t.get("extra"), "玄武临" + PALACES.get(x) + "，小人方向在" + dir(c, x) + "；腾蛇临" + PALACES.get(s)
                        + "。原书未载十二地支相貌，参六宫相貌：" + rules.palace(y).get("appearance").asText() + "。", "NEUTRAL", "方位"));
                facts.add(new Fact("小人方向", dir(c, x)));
            }
            case "LAWSUIT" -> {
                boolean o = XlrChart.isGood(y), me = XlrChart.isGood(c.self);
                String txt = "对方（勾陈）临" + pn + fortune(y) + "，" + (o ? "对方占优" : "对方不利") + "；自己临" + PALACES.get(c.self) + fortune(c.self) + "，" + (me ? "自己占优" : "自己不利") + "。";
                polarity = me && !o ? "POSITIVE" : !me && o ? "NEGATIVE" : "CAUTION";
                verdict = me && !o ? "己方占优" : !me && o ? "对方占优" : me ? "双方皆吉" : "双方皆不利";
                main = derived("官司胜负", t.get("rule"), txt, polarity, "专项");
                list.add(main);
            }
            case "NEWS" -> {
                boolean good = XlrChart.isGood(y) && !c.starRelation(y).equals("克");
                polarity = good ? "POSITIVE" : XlrChart.isGood(y) ? "CAUTION" : "NEGATIVE";
                verdict = good ? "有信息" : XlrChart.isGood(y) ? "信息受阻" : "无信息或凶信";
                main = derived("信息有无", t.get("rule"), "朱雀临" + pn + fortune(y) + "，" + starText(c, y) + "，" + verdict + "。", polarity, "专项");
                list.add(main);
            }
            case "MISSING" -> {
                main = derived("寻人吉凶", t.get("rule"), "朱雀临" + pn + fortune(y) + "。", pol(y), "专项");
                list.add(main);
                boolean both = XlrChart.isGood(y) && XlrChart.isGood(c.self), none = !XlrChart.isGood(y) && !XlrChart.isGood(c.self);
                list.add(derived("用神与自身", t.get("self"), "用神临" + pn + "，自身临" + PALACES.get(c.self) + "，" + (both ? "两者皆吉。" : none ? "两者皆凶。" : "一吉一凶。"),
                        both ? "POSITIVE" : none ? "NEGATIVE" : "CAUTION", "自身"));
                list.add(derived("走失方向", t.get("dir"), "以自身" + PALACES.get(c.self) + "为北，朱雀所在的" + pn + "为" + dir(c, y) + "。", "NEUTRAL", "方位"));
                facts.add(new Fact("走失方向", dir(c, y)));
            }
            case "LOST" -> {
                list.add(derived("失物方向", t.get("dir"), "以自身" + PALACES.get(c.self) + "为北，玄武所在的" + pn + "为" + dir(c, y) + "。", "NEUTRAL", "方位"));
                list.add(conclusion("取物人相貌（参考）", t.get("thief").get(pn), "仅供参考"));
                String up = rules.star(c.starName(y)).get("color").asText(), down = rules.palace(y).get("color").asText();
                list.add(derived("肤色与衣着（参考）", t.get("color"), "肤色与上衣参考" + c.starName(y) + "为" + up + "，下身参考" + pn + "为" + down + "。", "NEUTRAL", "仅供参考"));
                facts.add(new Fact("失物方向", dir(c, y)));
                facts.add(new Fact("衣着参考", "上" + up + " · 下" + down));
            }
            case "ILLNESS" -> {
                int d = c.palaceOfGod("青龙");
                String body = rules.palace(y).get("body").asText();
                list.add(derived("病位参考", t.get("organ"), "子孙临" + pn + "，对应" + body + "。身体不适请及时就医。", "NEUTRAL", "仅供参考"));
                list.add(derived("求医方向", t.get("dir"), "以自身为北，青龙所在的" + PALACES.get(d) + "为" + dir(c, d) + "。", "NEUTRAL", "方位"));
                facts.add(new Fact("病位参考", body));
                facts.add(new Fact("求医方向", dir(c, d)));
            }
            case "HYSTERIA" -> {
                if (main == null) {
                    main = derived("腾蛇临速喜", rules.god("腾蛇").get("onPalace").get("速喜"), "癔病断法未载腾蛇临速喜，此处参看六神临六宫：与神佛信仰有关，也指小人得势。", "NEUTRAL", "原文未载");
                    list.add(main);
                }
                int hb = c.branch[c.hour];
                boolean yang = hb % 2 == 0;
                list.add(derived("时辰阴阳", t.get("yin"), "起课为" + BRANCHES.get(hb) + "时，属" + (yang ? "阳时辰，对应男。" : "阴时辰，对应女。"), "NEUTRAL"));
                if (time != null) {
                    int mins = ((time.getHour() + 1) % 2) * 60 + time.getMinute();
                    String seg = mins < 40 ? "时辰头，对应少年" : mins < 80 ? "时辰中，对应中年" : "时辰末，对应老年";
                    list.add(derived("时辰分段", t.get("age"), "起课时间处于" + seg + "。", "NEUTRAL"));
                    facts.add(new Fact("时辰分段", seg));
                } else {
                    list.add(conclusion("时辰分段", t.get("age")));
                }
            }
            case "DIRECTION" -> {
                String[][] items = {{"青龙", "贵人、喜事"}, {"朱雀", "口舌、信息"}, {"勾陈", "官司、争斗"}, {"腾蛇", "鬼怪、癔病"}, {"白虎", "凶灾、横祸"}, {"玄武", "盗贼、小人"}};
                StringBuilder sb = new StringBuilder();
                for (String[] it : items) {
                    int p = c.palaceOfGod(it[0]);
                    facts.add(new Fact(it[1], dir(c, p)));
                    sb.append(it[1]).append("在").append(dir(c, p)).append("；");
                }
                main = derived("六神方位", rules.at("/principles/dirGods"), "以自身" + PALACES.get(c.self) + "为北：" + sb, "NEUTRAL", "方位");
                list.add(main);
                polarity = "NEUTRAL"; verdict = "方位参考";
            }
            case "WEATHER" -> {
                facts.add(new Fact("天气参考", main.plainText().replace("。", "")));
                verdict = main.plainText().replace("。", "");
            }
            case "KINSHIP" -> {
                int ss = c.star[c.self];
                for (String r : List.of("父母", "兄弟", "子孙", "妻财", "官鬼")) {
                    int p = c.palaceOfRelative(r), os = c.star[p];
                    Conclusion k;
                    String v;
                    if (ss == 5 || os == 5) { v = "缘分较浅"; k = derived("与" + r, t.get("sky"), "自身" + c.starName(c.self) + "，" + r + c.starName(p) + "，彼此缘分较浅。", "CAUTION", r); }
                    else {
                        String rel = XlrChart.relation(ss, os);
                        boolean gen = rel.equals("生") || rel.equals("泄");
                        v = gen ? "关系亲近" : "关系淡薄";
                        k = derived("与" + r, t.get(gen ? "good" : "bad"), "自身" + c.starName(c.self) + "与" + r + c.starName(p) + (gen ? "相生，关系较好、比较亲近。" : "相克，关系不好或比较淡。"), gen ? "POSITIVE" : "NEGATIVE", r);
                    }
                    list.add(k);
                    facts.add(new Fact(r, v));
                }
                main = conclusion("六亲关系", t.get("intro"));
                polarity = "NEUTRAL"; verdict = "逐一参看";
            }
            case "SPOUSE_DISTANCE" -> {
                int off = XlrChart.offset(c.self, y);
                String key, v;
                if (off == 1 || off == 5) { key = "near"; v = "近处"; }
                else if (off == 3) {
                    int k = c.self % 3;
                    key = k == 2 ? "ex1" : k == 1 ? "ex2" : "ex3";
                    v = k == 2 ? "近处" : k == 1 ? "适中" : "远方";
                } else { key = "far"; v = "远方"; }
                main = derived("配偶距离 · " + v, t.get(key), "自身临" + PALACES.get(c.self) + "，" + yn + "临" + pn + "，配偶距离为" + v + "。", "NEUTRAL", "专项");
                list.add(main);
                facts.add(new Fact("配偶距离", v));
                polarity = "NEUTRAL"; verdict = v;
            }
            case "GENDER" -> {
                boolean same = (c.self % 2) == (y % 2);
                boolean male = (g == Gender.MALE) == same;
                verdict = male ? "男" : "女";
                main = derived(subject + "的性别", t.get("intro"), "自身临" + PALACES.get(c.self) + (c.self % 2 == 0 ? "阳宫" : "阴宫") + "，" + subject + "临" + pn + (y % 2 == 0 ? "阳宫" : "阴宫")
                        + "，" + (same ? "阴阳相同，与问事人同性别" : "阴阳相异，与问事人异性") + "，为" + verdict + "性。仅供参考。", "NEUTRAL", "仅供参考");
                list.add(main);
                polarity = "NEUTRAL";
            }
            case "FIRSTBORN" -> {
                boolean same = (c.self % 2) == (y % 2);
                boolean boy = g == Gender.MALE ? same : !same;
                verdict = boy ? "男" : "女";
                main = derived("头胎性别", t.get(g == Gender.MALE ? "male" : "female"), "自身临" + PALACES.get(c.self) + "，子孙临" + pn + "，两宫阴阳" + (same ? "相同" : "相异") + "，头胎为" + verdict + "。仅供参考。", "NEUTRAL", "仅供参考");
                list.add(main);
                polarity = "NEUTRAL";
            }
            case "PREGNANCY" -> {
                verdict = y % 2 == 0 ? "男" : "女";
                main = derived("怀胎性别", t.get("rule"), "以" + c.branchName(c.self) + "为自身，子孙落" + pn + (y % 2 == 0 ? "阳宫，为男孩。" : "阴宫，为女孩。") + "仅供参考。", "NEUTRAL", "仅供参考");
                list.add(main);
                polarity = "NEUTRAL";
            }
            case "TIMING" -> {
                String speed = switch (y) { case 2, 5 -> "较早"; case 3, 4 -> "适中"; default -> "较晚"; };
                List<String> cands = new ArrayList<>();
                Integer pick = null;
                for (JsonNode n : rules.palace(y).get("numbers")) {
                    int k = n.asInt();
                    int land = XlrChart.count(c.hour, k);
                    cands.add(k + "日（落" + PALACES.get(land) + (land == 5 ? "，不计" : "") + "）");
                    if (pick == null && land != 5) pick = k;
                }
                list.add(derived("应期快慢", t.get("speed"), yn + "落" + pn + "，应期" + speed + "。", "NEUTRAL"));
                list.add(conclusion("应期定数", t.get("nums")));
                main = derived("应期推算", t.get("count"), "从时辰落宫" + PALACES.get(c.hour) + "起数：" + String.join("、", cands) + "。"
                        + (pick == null ? "" : "参考应期为第" + pick + "日。") + "仅供参考。", "NEUTRAL", "仅供参考");
                list.add(0, main);
                facts.add(new Fact("应期快慢", speed));
                facts.add(new Fact("候选应期", String.join("、", cands)));
                polarity = "NEUTRAL"; verdict = pick == null ? speed : "第" + pick + "日";
            }
            case "LUCKY_DIRECTION" -> {
                List<String> best = new ArrayList<>();
                for (int k = 0; k < 6; k++) {
                    int p = (c.self + k) % 6;
                    String gd = c.godName(p);
                    JsonNode e = t.get("onGod").get(gd);
                    String d = c.fineDirection(p) + "方";
                    String lv = switch (gd) { case "青龙" -> "大吉"; case "朱雀" -> "中吉"; case "勾陈" -> "不吉"; case "腾蛇" -> "不吉"; case "白虎" -> "大凶"; default -> "中凶"; };
                    if (gd.equals("青龙")) best.add(d);
                    list.add(derived(d + " · " + gd + " · " + lv, e, d + "（" + PALACES.get(p) + "）临" + gd + "：" + e.get("plainText").asText(), e.get("polarity").asText(), lv));
                    facts.add(new Fact(d, gd + " · " + lv));
                }
                main = derived("吉方", t.get("intro"), "以自身" + PALACES.get(c.self) + "为北，青龙所在的" + String.join("", best) + "最为吉利。", "POSITIVE", "方位");
                list.add(0, main);
                polarity = "POSITIVE"; verdict = "宜往" + String.join("", best);
            }
            case "EXAM" -> {
                int z = c.palaceOfGod("朱雀"), o = c.palaceOfRelative("官鬼");
                boolean good = XlrChart.isGood(y) || XlrChart.isGood(z);
                polarity = XlrChart.isGood(y) && XlrChart.isGood(z) ? "POSITIVE" : good ? "CAUTION" : "NEGATIVE";
                verdict = polarity.equals("POSITIVE") ? "有望通过" : good ? "吉凶参半" : "不太顺利";
                main = derived("考试参断", t.get("intro"), "父母临" + pn + fortune(y) + "，朱雀临" + PALACES.get(z) + fortune(z) + "，官鬼临" + PALACES.get(o) + fortune(o) + "。此为书中课例的参断方式。", polarity, "课例");
                list.add(main);
            }
            default -> {}
        }

        if (!id.equals("GENERAL") && !id.equals("PREGNANCY") && !id.equals("LUCKY_DIRECTION") && !id.equals("KINSHIP")) {
            if (onP == null) list.add(conclusion(c.relative[y] + "临" + pn, rules.relative(c.relative[y]).get("onPalace").get(pn), "六亲"));
            if (onG == null) list.add(conclusion(c.godName(y) + "临" + c.relative[y], rules.god(c.godName(y)).get("onRelative").get(c.relative[y]), "六神"));
            list.add(conclusion(c.godName(y) + "临" + pn, rules.god(c.godName(y)).get("onPalace").get(pn), "六神"));
            if (onS == null && !id.equals("WEALTH")) list.add(starConclusion(c, y));
        }
        if (main == null || main.tags().contains("withheld"))
            main = list.stream().filter(x -> !x.tags().contains("withheld")).findFirst().orElseGet(() -> palaceMeaning(y));
        if (polarity == null) {
            polarity = main.polarity();
            if (c.starRelation(y).equals("克") && polarity.equals("POSITIVE") && !id.equals("VILLAIN")) polarity = "CAUTION";
        }
        if (verdict == null) verdict = switch (polarity) { case "POSITIVE" -> "吉"; case "NEGATIVE" -> "不吉"; case "CAUTION" -> "需谨慎"; default -> "平"; };
        list.add(conclusion("取用依据", t.get("intro"), "用神"));
        Summary s = new Summary(t.get("name").asText() + " · " + where, polarity, verdict, main.text(), main.plainText(), yn, pn, facts);
        return new Outcome(y, s, List.of(new Section("topic", t.get("name").asText() + "断语", list)));
    }
}

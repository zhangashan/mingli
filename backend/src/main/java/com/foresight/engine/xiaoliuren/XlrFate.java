package com.foresight.engine.xiaoliuren;

import com.fasterxml.jackson.databind.JsonNode;
import com.foresight.domain.Gender;
import com.foresight.dto.XiaoLiuRen.*;

import java.util.*;

import static com.foresight.engine.xiaoliuren.XlrRules.*;

/** 第七章 天地人三盘占命. */
final class XlrFate {
    static final class Roles {
        final String[] star = new String[6];
        final String[] branch = new String[6];
        final String[] palace = new String[6];
    }

    private final XlrRules rules;
    XlrFate(XlrRules rules) { this.rules = rules; }

    Roles roles(XlrChart c, Gender g) {
        Roles r = new Roles();
        int me = c.branchEl(c.self);
        for (int p = 0; p < 6; p++) {
            if (c.star[p] < 5) r.star[p] = switch (XlrChart.relation(c.star[p], me)) {
                case "生" -> "父亲"; case "助" -> "兄弟"; case "克" -> "偏职"; case "耗" -> "偏财"; default -> "儿子"; };
            if (p != 5) r.palace[p] = switch (XlrChart.relation(XlrChart.PALACE_EL[p], me)) {
                case "生" -> "母亲"; case "助" -> "姐妹"; case "克" -> "正职"; case "耗" -> "正财"; default -> "女儿"; };
            boolean male = g != Gender.FEMALE;
            r.branch[p] = switch (c.relative[p]) {
                case "自身" -> "自身";
                case "父母" -> "贵人";
                case "兄弟" -> "朋友";
                case "子孙" -> "疾病";
                case "妻财" -> male ? "妻妾" : "小人";
                default -> male ? "小人" : "夫君";
            };
        }
        return r;
    }

    private static String ruleKey(String role) {
        return switch (role) {
            case "偏财", "正财" -> "财运";
            case "偏职", "正职" -> "官职";
            default -> role;
        };
    }

    XlrTopics.Outcome judge(XlrChart c, Roles r, String label, XlrTopics topics) {
        int s = c.self;
        JsonNode sp = rules.palace(s);
        String el = XlrChart.ELEMENTS.get(c.branchEl(s));
        List<Conclusion> self = new ArrayList<>();
        Conclusion main = derived("自身" + c.branchName(s) + el + "临" + PALACES.get(s), sp.get("meaning"),
                "自身地支属" + el + "，性情偏" + rules.at("/elements/" + el + "/nature").asText() + "；落" + PALACES.get(s) + "宫，" + sp.get("meaning").get("plainText").asText(),
                XlrTopics.pol(s), "自身");
        self.add(main);
        self.add(conclusion(c.godName(s) + "临自身", rules.god(c.godName(s)).get("onRelative").get("自身"), "六神"));
        self.add(conclusion("天地人三盘", rules.at("/fate/method/plates")));

        List<Conclusion> kin = new ArrayList<>(), wealth = new ArrayList<>(), other = new ArrayList<>();
        List<Fact> facts = new ArrayList<>();
        facts.add(new Fact("自身", c.branchName(s) + el + " · " + PALACES.get(s)));
        for (int p = 0; p < 6; p++) {
            String pn = PALACES.get(p);
            JsonNode pi = rules.palace(p);
            String bel = XlrChart.ELEMENTS.get(c.branchEl(p));
            String trait = "地支" + c.branchName(p) + bel + "，性情偏" + rules.at("/elements/" + bel + "/nature").asText() + "；临" + pn + "宫，" + pi.get("keywords").asText();
            add(r.star[p], "天盘" + c.starName(p), p, trait, kin, wealth, other);
            if (!"自身".equals(r.branch[p])) {
                String extra = "疾病".equals(r.branch[p]) ? "对应" + rules.at("/elements/" + bel + "/organs").asText() + "及" + pi.get("body").asText() : trait;
                add(r.branch[p], "人盘" + c.branchName(p), p, extra, kin, wealth, other);
            }
            add(r.palace[p], "地盘" + pn, p, trait, kin, wealth, other);
            int b = c.branch[p];
            if (b == 1 || b == 4) {
                JsonNode e = rules.at("/fate/rules/阴宅");
                other.add(derived("阴宅 · " + c.branchName(p) + "临" + pn, e, "阴土" + c.branchName(p) + "落" + pn + XlrTopics.fortune(p) + "，" + pi.get("keywords").asText() + "。", XlrTopics.pol(p), "阴宅"));
            }
        }
        for (int p = 0; p < 6; p++) {
            if ("正财".equals(r.palace[p])) facts.add(new Fact("正财", PALACES.get(p)));
            if ("正职".equals(r.palace[p])) facts.add(new Fact("正职", PALACES.get(p)));
            if ("贵人".equals(r.branch[p])) facts.add(new Fact("贵人", PALACES.get(p)));
        }
        Summary sum = new Summary(label + " · 自身临" + PALACES.get(s), XlrTopics.pol(s), XlrTopics.fortune(s), main.text(), main.plainText(), "自身", PALACES.get(s), facts);
        return new XlrTopics.Outcome(s, sum, List.of(new Section("self", "自身", self), new Section("kin", "六亲人事", kin),
                new Section("wealth", "财运官职", wealth), new Section("other", "贵人小人与疾病", other)));
    }

    private void add(String role, String plate, int p, String trait, List<Conclusion> kin, List<Conclusion> wealth, List<Conclusion> other) {
        if (role == null) return;
        String key = ruleKey(role);
        JsonNode e = rules.at("/fate/rules/" + key);
        String pol = XlrTopics.pol(p);
        if (role.equals("小人")) pol = XlrChart.isGood(p) ? "CAUTION" : "NEGATIVE";
        Conclusion k = derived(role + " · " + plate + " · " + PALACES.get(p), e, role + "在" + PALACES.get(p) + XlrTopics.fortune(p) + "。" + trait + "。", pol, role);
        switch (key) {
            case "财运", "官职" -> wealth.add(k);
            case "贵人", "小人", "疾病", "朋友" -> other.add(k);
            default -> kin.add(k);
        }
    }
}

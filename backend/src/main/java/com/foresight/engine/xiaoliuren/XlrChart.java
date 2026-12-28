package com.foresight.engine.xiaoliuren;

import java.util.List;

/** Pure, deterministic 小六壬 chart arithmetic. Palace indices 0..5 = 大安..空亡; branch indices 0..11 = 子..亥. */
public final class XlrChart {
    public static final List<String> ELEMENTS = List.of("木", "火", "土", "金", "水");
    static final int[] PALACE_EL = {0, 1, 2, 3, 4, 2};
    static final int[] BRANCH_EL = {4, 2, 0, 0, 2, 1, 1, 2, 3, 3, 2, 4};
    /** 青龙0 朱雀1 勾陈2 腾蛇3 白虎4 玄武5 */
    static final int[] BRANCH_GOD = {5, 2, 0, 0, 2, 1, 1, 3, 4, 4, 3, 5};
    static final String[] COARSE = {"北", "东", "东", "南", "西", "西"};
    static final String[] FINE = {"北", "东北", "东南", "南", "西南", "西北"};

    public final int day;
    public final int hour;
    public final int starBase;
    public final int[] branch = new int[6];
    public final int[] star = new int[6];
    public final int[] god = new int[6];
    public final String[] relative = new String[6];
    public int self;

    /** Count n positions forward starting on {@code from} as 1. */
    public static int count(int from, long n) { return (int) Math.floorMod(from + n - 1, 6L); }

    public static int countBack(int from, long n) { return (int) Math.floorMod(from - (n - 1), 6L); }

    public static int offset(int from, int to) { return Math.floorMod(to - from, 6); }

    public static boolean isGood(int palace) { return palace % 2 == 0; }

    public static int monthBranch(int lunarMonth) { return (lunarMonth + 1) % 12; }

    public static int yearBranch(int year) { return Math.floorMod(year - 4, 12); }

    public XlrChart(XlrRules rules, int day, int hour, int hourBranch, int starBase) {
        this.day = day;
        this.hour = hour;
        this.starBase = starBase;
        for (int k = 0; k < 6; k++) {
            int p = (hour + k) % 6;
            branch[p] = (hourBranch + 2 * k) % 12;
            god[p] = BRANCH_GOD[branch[p]];
            star[(starBase + k) % 6] = k;
        }
        setSelf(rules, hour);
    }

    public void setSelf(XlrRules rules, int palace) {
        self = palace;
        for (int p = 0; p < 6; p++) relative[p] = rules.relativeOf(branch[palace], branch[p]);
    }

    public int palaceOfRelative(String r) {
        for (int p = 0; p < 6; p++) if (relative[p].equals(r)) return p;
        throw new IllegalArgumentException(r);
    }

    public int palaceOfGod(String g) {
        int gi = XlrRules.GODS.indexOf(g);
        for (int p = 0; p < 6; p++) if (god[p] == gi) return p;
        throw new IllegalArgumentException(g);
    }

    public String godName(int p) { return XlrRules.GODS.get(god[p]); }
    public String starName(int p) { return XlrRules.STARS.get(star[p]); }
    public String branchName(int p) { return XlrRules.BRANCHES.get(branch[p]); }
    public int branchEl(int p) { return BRANCH_EL[branch[p]]; }

    public String direction(int p) { return COARSE[offset(self, p)]; }
    public String fineDirection(int p) { return FINE[offset(self, p)]; }

    /** How the star acts on the branch of the same palace. */
    public String starRelation(int p) {
        if (star[p] == 5) return "空";
        return relation(star[p], branchEl(p));
    }

    /** Relation of actor a towards subject b. */
    public static String relation(int a, int b) {
        return switch (Math.floorMod(b - a, 5)) {
            case 0 -> "助";
            case 1 -> "生";
            case 2 -> "克";
            case 3 -> "耗";
            default -> "泄";
        };
    }

    public static String starKey(String rel) { return rel.equals("生") || rel.equals("助") ? "生助" : rel; }
}

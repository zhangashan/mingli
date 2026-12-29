package com.foresight.engine.liuyao;

import java.util.List;

/** 干支五行基础运算，下标均从 0 起，口径同 zhuanggua_spec.json。 */
final class Gz {
    private Gz() {}

    static final String GAN = "甲乙丙丁戊己庚辛壬癸";
    static final String ZHI = "子丑寅卯辰巳午未申酉戌亥";
    static final String WX = "木火土金水";
    static final List<String> LIUQIN = List.of("兄弟", "子孙", "妻财", "官鬼", "父母");
    static final List<String> LIUSHEN = List.of("青龙", "朱雀", "勾陈", "腾蛇", "白虎", "玄武");
    static final List<String> STAGES = List.of("长生", "沐浴", "冠带", "临官", "帝旺", "衰", "病", "死", "墓", "绝", "胎", "养");
    static final List<String> DELTA = List.of("比和", "生", "克", "受克", "受生");
    static final List<String> STATES = List.of("旺", "相", "死", "囚", "休");
    static final List<String> POS = List.of("初爻", "二爻", "三爻", "四爻", "五爻", "上爻");

    private static final int[] ELEM = {4, 2, 0, 0, 2, 1, 1, 2, 3, 3, 2, 4};
    private static final int[] HE = {1, 0, 11, 10, 9, 8, 7, 6, 5, 4, 3, 2};
    private static final int[] BIRTH = {11, 2, 8, 5, 8};
    static final int[] SPIRIT_START = {0, 0, 1, 1, 2, 3, 4, 4, 5, 5};
    static final int[][] SANHE = {{8, 0, 4, 4}, {11, 3, 7, 0}, {2, 6, 10, 1}, {5, 9, 1, 3}};

    static String zhi(int i) { return String.valueOf(ZHI.charAt(i)); }
    static String gan(int i) { return String.valueOf(GAN.charAt(i)); }
    static String wx(int i) { return String.valueOf(WX.charAt(i)); }
    static int zi(String s) { return s.length() == 1 ? ZHI.indexOf(s.charAt(0)) : -1; }
    static int gi(String s) { return s.length() == 1 ? GAN.indexOf(s.charAt(0)) : -1; }
    static int wi(String s) { return s.length() == 1 ? WX.indexOf(s.charAt(0)) : -1; }
    static String ganzhi(int i) { return gan(i % 10) + zhi(i % 12); }

    static int elem(int b) { return ELEM[b]; }
    /** 0 比和，1 from 生 to，2 from 克 to，3 from 受 to 克，4 to 生 from。 */
    static int delta(int from, int to) { return (to - from + 5) % 5; }
    static boolean gen(int from, int to) { return delta(from, to) == 1; }
    static boolean ctl(int from, int to) { return delta(from, to) == 2; }
    static boolean helps(int from, int to) { return delta(from, to) <= 1; }
    static int chong(int b) { return (b + 6) % 12; }
    static int he(int b) { return HE[b]; }
    static boolean isChong(int a, int b) { return chong(a) == b; }
    static boolean isHe(int a, int b) { return HE[a] == b; }
    static int stageOf(int e, int ref) { return (ref - BIRTH[e] + 12) % 12; }
    static String stage(int e, int ref) { return STAGES.get(stageOf(e, ref)); }
    static int tomb(int e) { return (BIRTH[e] + 8) % 12; }
    static boolean jue(int e, int ref) { return stageOf(e, ref) == 9; }
    static int strengthIdx(int month, int e) { return delta(elem(month), e); }
    static boolean inSeason(int month, int e) { return strengthIdx(month, e) <= 1; }
    static String state(int month, int e) { return STATES.get(strengthIdx(month, e)); }
    static int qin(int palace, int e) { return delta(palace, e); }
    static boolean isTombBranch(int b) { return ELEM[b] == 2; }
    static int xunOffset(int g, int z) { return (z - g + 12) % 12; }

    /** 余气：丑月水、辰月木、未月火、戌月金。 */
    static boolean yuqi(int month, int e) {
        return (month == 1 && e == 4) || (month == 4 && e == 0) || (month == 7 && e == 1) || (month == 10 && e == 3);
    }
    static int advance(int b) {
        return switch (b) { case 2 -> 3; case 5 -> 6; case 8 -> 9; case 11 -> 0; case 1 -> 4; case 4 -> 7; case 7 -> 10; case 10 -> 1; default -> -1; };
    }
    static boolean jin(int a, int b) { return advance(a) == b; }
    /** 驿马 */
    static int horse(int b) {
        return switch (b % 4) { case 0 -> 2; case 1 -> 11; case 2 -> 8; default -> 5; };
    }
    static boolean xing(int a, int b) {
        if (a == b) return b == 4 || b == 6 || b == 9 || b == 11;
        int x = Math.min(a, b), y = Math.max(a, b);
        return (x == 0 && y == 3) || (group(a) >= 0 && group(a) == group(b));
    }
    private static int group(int a) {
        return switch (a) { case 2, 5, 8 -> 0; case 1, 10, 7 -> 1; default -> -1; };
    }
}

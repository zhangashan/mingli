package com.foresight.engine.qiongtong;

import java.util.*;

/** 穷通调候专用的干支、藏干与关系表（engine-spec §4）。 */
public final class QtTables {
    private QtTables() {}

    public static final List<String> GAN = chars("甲乙丙丁戊己庚辛壬癸");
    public static final List<String> ZHI = chars("子丑寅卯辰巳午未申酉戌亥");
    public static final List<String> MONTHS = chars("寅卯辰巳午未申酉戌亥子丑");
    public static final List<String> MONTH_NAMES = List.of("正月", "二月", "三月", "四月", "五月", "六月", "七月", "八月", "九月", "十月", "十一月", "十二月");
    public static final List<String> PINYIN = List.of("JIA", "YI", "BING", "DING", "WU", "JI", "GENG", "XIN", "REN", "GUI");
    public static final List<String> ELEMENTS = List.of("WOOD", "FIRE", "EARTH", "METAL", "WATER");
    public static final List<String> ELEMENT_NAMES = chars("木火土金水");
    public static final List<String> POSITIONS = List.of("year", "month", "day", "hour");

    public static final Map<String, List<String>> HIDDEN = Map.ofEntries(
            Map.entry("子", chars("癸")), Map.entry("丑", chars("己癸辛")), Map.entry("寅", chars("甲丙戊")),
            Map.entry("卯", chars("乙")), Map.entry("辰", chars("戊乙癸")), Map.entry("巳", chars("丙庚戊")),
            Map.entry("午", chars("丁己")), Map.entry("未", chars("己丁乙")), Map.entry("申", chars("庚壬戊")),
            Map.entry("酉", chars("辛")), Map.entry("戌", chars("戊辛丁")), Map.entry("亥", chars("壬甲")));

    public static final Map<String, List<List<String>>> COMBOS = Map.of(
            "木局", List.of(chars("亥卯未"), chars("寅卯辰")),
            "火局", List.of(chars("寅午戌"), chars("巳午未")),
            "金局", List.of(chars("巳酉丑"), chars("申酉戌")),
            "水局", List.of(chars("申子辰"), chars("亥子丑")),
            "土局", List.of(chars("辰戌丑未")));
    public static final Map<String, String> COMBO_OF = Map.of("WOOD", "木局", "FIRE", "火局", "METAL", "金局", "WATER", "水局", "EARTH", "土局");

    public static final Set<String> HE = Set.of("甲己", "乙庚", "丙辛", "丁壬", "戊癸");
    public static final Map<String, Set<String>> RELATIONS = Map.of(
            "LIUHE", Set.of("子丑", "寅亥", "卯戌", "辰酉", "巳申", "午未"),
            "CHONG", Set.of("子午", "丑未", "寅申", "卯酉", "辰戌", "巳亥"),
            "XING", Set.of("寅巳", "巳申", "申寅", "丑戌", "戌未", "未丑", "子卯", "辰辰", "午午", "酉酉", "亥亥"));

    public static List<String> chars(String s) {
        List<String> out = new ArrayList<>();
        s.codePoints().forEach(c -> out.add(new String(Character.toChars(c))));
        return List.copyOf(out);
    }

    public static boolean isGan(String s) { return s != null && GAN.contains(s); }
    public static boolean isZhi(String s) { return s != null && ZHI.contains(s); }

    public static String element(String gan) { return ELEMENTS.get(GAN.indexOf(gan) / 2); }
    public static String elementName(String gan) { return ELEMENT_NAMES.get(GAN.indexOf(gan) / 2); }
    public static String mainStem(String zhi) { return HIDDEN.get(zhi).get(0); }

    /** a 的五行是否克 b 的五行。 */
    public static boolean controls(String a, String b) {
        int x = GAN.indexOf(a) / 2, y = GAN.indexOf(b) / 2;
        return (x + 2) % 5 == y;
    }

    public static boolean combines(String a, String b) { return HE.contains(a + b) || HE.contains(b + a); }

    public static String cellKey(String dayStem, String monthBranch) { return dayStem + monthBranch; }

    public static String cellCode(String dayStem, String monthBranch) {
        return PINYIN.get(GAN.indexOf(dayStem)) + "-" + String.format("%02d", MONTHS.indexOf(monthBranch) + 1);
    }
}

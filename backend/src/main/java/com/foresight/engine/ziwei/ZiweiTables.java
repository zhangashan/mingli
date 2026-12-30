package com.foresight.engine.ziwei;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.exception.RuleLoadException;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;

/** 紫微斗数静态安星表、五行局表、生年四化表与星曜亮度表。 */
public final class ZiweiTables {
    private ZiweiTables() {}

    public static final List<String> STEMS = List.of("甲", "乙", "丙", "丁", "戊", "己", "庚", "辛", "壬", "癸");
    public static final List<String> BRANCHES = List.of("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥");

    /** 十二宫标准名称（自命宫起逆行；对外统一称「交友宫」，规则引擎兼容「奴仆宫」别名）。 */
    public static final List<String> PALACE_ORDER = List.of(
            "命宫", "兄弟宫", "夫妻宫", "子女宫", "财帛宫", "疾厄宫",
            "迁移宫", "交友宫", "官禄宫", "田宅宫", "福德宫", "父母宫"
    );

    public static final List<String> MAIN_STARS = List.of(
            "紫微", "天机", "太阳", "武曲", "天同", "廉贞",
            "天府", "太阴", "贪狼", "巨门", "天相", "天梁", "七杀", "破军"
    );

    public static final List<String> AUX_STARS = List.of(
            "左辅", "右弼", "文昌", "文曲", "天魁", "天钺", "禄存", "天马"
    );

    public static final List<String> SHA_STARS = List.of(
            "擎羊", "陀罗", "火星", "铃星", "地空", "地劫"
    );

    public static final Set<String> MALEFIC_STARS = Set.of("擎羊", "陀罗", "火星", "铃星", "地空", "地劫");

    /** 紫微星系偏移（相对紫微宫位地支，负数逆行）。 */
    public static final Map<String, Integer> ZIWEI_SERIES = linkedMap(
            "紫微", 0, "天机", -1, "太阳", -3, "武曲", -4, "天同", -5, "廉贞", -8
    );

    /** 天府星系偏移（相对天府宫位地支，正数顺行）。 */
    public static final Map<String, Integer> TIANFU_SERIES = linkedMap(
            "天府", 0, "太阴", 1, "贪狼", 2, "巨门", 3, "天相", 4, "天梁", 5, "七杀", 6, "破军", 10
    );

    /** 命宫干支纳音五行局：按 (stemIndex / 2) 与 (branchIndex / 2) 查表。 */
    private static final String[][] BUREAU_GRID = {
            // 子丑,   寅卯,   辰巳,   午未,   申酉,   戌亥
            {"金四局", "水二局", "火六局", "金四局", "水二局", "火六局"}, // 甲乙
            {"水二局", "火六局", "土五局", "水二局", "火六局", "土五局"}, // 丙丁
            {"火六局", "土五局", "木三局", "火六局", "土五局", "木三局"}, // 戊己
            {"土五局", "木三局", "金四局", "土五局", "木三局", "金四局"}, // 庚辛
            {"木三局", "金四局", "水二局", "木三局", "金四局", "水二局"}  // 壬癸
    };

    public static final Map<String, Integer> BUREAU_NUMBER = Map.of(
            "水二局", 2, "木三局", 3, "金四局", 4, "土五局", 5, "火六局", 6
    );

    public static final Map<String, String> LUCUN_BY_STEM = Map.of(
            "甲", "寅", "乙", "卯", "丙", "巳", "丁", "午", "戊", "巳",
            "己", "午", "庚", "申", "辛", "酉", "壬", "亥", "癸", "子"
    );

    public static final Map<String, String> KUI_BY_STEM = Map.of(
            "甲", "丑", "戊", "丑", "庚", "丑", "乙", "子", "己", "子",
            "辛", "午", "丙", "亥", "丁", "亥", "壬", "卯", "癸", "卯"
    );

    public static final Map<String, String> YUE_BY_STEM = Map.of(
            "甲", "未", "戊", "未", "庚", "未", "乙", "申", "己", "申",
            "辛", "寅", "丙", "酉", "丁", "酉", "壬", "巳", "癸", "巳"
    );

    public static final Map<String, String> TIANMA_BY_BRANCH = Map.ofEntries(
            Map.entry("寅", "申"), Map.entry("午", "申"), Map.entry("戌", "申"),
            Map.entry("申", "寅"), Map.entry("子", "寅"), Map.entry("辰", "寅"),
            Map.entry("巳", "亥"), Map.entry("酉", "亥"), Map.entry("丑", "亥"),
            Map.entry("亥", "巳"), Map.entry("卯", "巳"), Map.entry("未", "巳")
    );

    public static final Map<String, String> HUO_START_BY_BRANCH = Map.ofEntries(
            Map.entry("寅", "丑"), Map.entry("午", "丑"), Map.entry("戌", "丑"),
            Map.entry("申", "寅"), Map.entry("子", "寅"), Map.entry("辰", "寅"),
            Map.entry("巳", "卯"), Map.entry("酉", "卯"), Map.entry("丑", "卯"),
            Map.entry("亥", "酉"), Map.entry("卯", "酉"), Map.entry("未", "酉")
    );

    public static final Map<String, String> LING_START_BY_BRANCH = Map.ofEntries(
            Map.entry("寅", "卯"), Map.entry("午", "卯"), Map.entry("戌", "卯"),
            Map.entry("申", "戌"), Map.entry("子", "戌"), Map.entry("辰", "戌"),
            Map.entry("巳", "戌"), Map.entry("酉", "戌"), Map.entry("丑", "戌"),
            Map.entry("亥", "戌"), Map.entry("卯", "戌"), Map.entry("未", "戌")
    );

    public static final Map<String, String> MINOR_LIMIT_START = Map.ofEntries(
            Map.entry("寅", "辰"), Map.entry("午", "辰"), Map.entry("戌", "辰"),
            Map.entry("申", "戌"), Map.entry("子", "戌"), Map.entry("辰", "戌"),
            Map.entry("亥", "丑"), Map.entry("卯", "丑"), Map.entry("未", "丑"),
            Map.entry("巳", "未"), Map.entry("酉", "未"), Map.entry("丑", "未")
    );

    public static final Map<String, String> MING_ZHU_BY_BRANCH = Map.ofEntries(
            Map.entry("子", "贪狼"), Map.entry("丑", "巨门"), Map.entry("寅", "禄存"), Map.entry("卯", "文曲"),
            Map.entry("辰", "廉贞"), Map.entry("巳", "武曲"), Map.entry("午", "破军"), Map.entry("未", "武曲"),
            Map.entry("申", "廉贞"), Map.entry("酉", "文曲"), Map.entry("戌", "禄存"), Map.entry("亥", "巨门")
    );

    public static final Map<String, String> SHEN_ZHU_BY_BRANCH = Map.ofEntries(
            Map.entry("子", "铃星"), Map.entry("丑", "天相"), Map.entry("寅", "天梁"), Map.entry("卯", "天同"),
            Map.entry("辰", "文昌"), Map.entry("巳", "天机"), Map.entry("午", "火星"), Map.entry("未", "天相"),
            Map.entry("申", "天梁"), Map.entry("酉", "天同"), Map.entry("戌", "文昌"), Map.entry("亥", "天机")
    );

    public static final Map<String, String> TIANGUAN_BY_STEM = Map.of(
            "甲", "未", "乙", "辰", "丙", "巳", "丁", "寅", "戊", "卯",
            "己", "酉", "庚", "亥", "辛", "酉", "壬", "戌", "癸", "午"
    );

    public static final Map<String, String> TIANFU_STAR_BY_STEM = Map.of(
            "甲", "酉", "乙", "申", "丙", "子", "丁", "亥", "戊", "卯",
            "己", "寅", "庚", "午", "辛", "巳", "壬", "午", "癸", "巳"
    );

    public static final Map<String, List<String>> JIEKONG_BY_STEM = Map.of(
            "甲", List.of("申", "酉"), "己", List.of("申", "酉"),
            "乙", List.of("午", "未"), "庚", List.of("午", "未"),
            "丙", List.of("辰", "巳"), "辛", List.of("辰", "巳"),
            "丁", List.of("寅", "卯"), "壬", List.of("寅", "卯"),
            "戊", List.of("子", "丑"), "癸", List.of("子", "丑")
    );

    public static final Map<String, String> GUCHEN_BY_BRANCH = Map.ofEntries(
            Map.entry("寅", "巳"), Map.entry("卯", "巳"), Map.entry("辰", "巳"),
            Map.entry("巳", "申"), Map.entry("午", "申"), Map.entry("未", "申"),
            Map.entry("申", "亥"), Map.entry("酉", "亥"), Map.entry("戌", "亥"),
            Map.entry("亥", "寅"), Map.entry("子", "寅"), Map.entry("丑", "寅")
    );

    public static final Map<String, String> GUASU_BY_BRANCH = Map.ofEntries(
            Map.entry("寅", "丑"), Map.entry("卯", "丑"), Map.entry("辰", "丑"),
            Map.entry("巳", "辰"), Map.entry("午", "辰"), Map.entry("未", "辰"),
            Map.entry("申", "未"), Map.entry("酉", "未"), Map.entry("戌", "未"),
            Map.entry("亥", "戌"), Map.entry("子", "戌"), Map.entry("丑", "戌")
    );

    public static final Map<String, String> HUAGAI_BY_BRANCH = Map.ofEntries(
            Map.entry("申", "辰"), Map.entry("子", "辰"), Map.entry("辰", "辰"),
            Map.entry("亥", "未"), Map.entry("卯", "未"), Map.entry("未", "未"),
            Map.entry("寅", "戌"), Map.entry("午", "戌"), Map.entry("戌", "戌"),
            Map.entry("巳", "丑"), Map.entry("酉", "丑"), Map.entry("丑", "丑")
    );

    public static final Map<String, String> XIANCHI_BY_BRANCH = Map.ofEntries(
            Map.entry("申", "酉"), Map.entry("子", "酉"), Map.entry("辰", "酉"),
            Map.entry("亥", "子"), Map.entry("卯", "子"), Map.entry("未", "子"),
            Map.entry("寅", "卯"), Map.entry("午", "卯"), Map.entry("戌", "卯"),
            Map.entry("巳", "午"), Map.entry("酉", "午"), Map.entry("丑", "午")
    );

    /** 默认生年四化表（[禄, 权, 科, 忌]）。 */
    private static final Map<String, List<String>> SIHUA_DEFAULT = Map.of(
            "甲", List.of("廉贞", "破军", "武曲", "太阳"),
            "乙", List.of("天机", "天梁", "紫微", "太阴"),
            "丙", List.of("天同", "天机", "文昌", "廉贞"),
            "丁", List.of("太阴", "天同", "天机", "巨门"),
            "戊", List.of("贪狼", "太阴", "右弼", "天机"),
            "己", List.of("武曲", "贪狼", "天梁", "文曲"),
            "庚", List.of("太阳", "武曲", "太阴", "天同"),
            "辛", List.of("巨门", "太阳", "文曲", "文昌"),
            "壬", List.of("天梁", "紫微", "左辅", "武曲"),
            "癸", List.of("破军", "巨门", "太阴", "贪狼")
    );

    public static final List<String> SIHUA_TYPES = List.of("禄", "权", "科", "忌");

    public record Brightness(int score, String label) {}

    private static final Map<String, Map<String, Brightness>> BRIGHTNESS = loadBrightness();

    private static Map<String, Map<String, Brightness>> loadBrightness() {
        try (InputStream in = ZiweiTables.class.getClassLoader().getResourceAsStream("rules/ziwei/brightness.json")) {
            if (in == null) throw new RuleLoadException("缺少紫微亮度表 rules/ziwei/brightness.json");
            JsonNode root = new ObjectMapper().readTree(in).path("byBranch");
            Map<String, Map<String, Brightness>> out = new HashMap<>();
            root.properties().forEach(e -> {
                Map<String, Brightness> stars = new HashMap<>();
                e.getValue().properties().forEach(se -> {
                    JsonNode v = se.getValue();
                    if (!v.isNull() && v.has("label")) {
                        stars.put(se.getKey(), new Brightness(v.path("score").asInt(), v.path("label").asText()));
                    }
                });
                out.put(e.getKey(), Map.copyOf(stars));
            });
            return Map.copyOf(out);
        } catch (IOException e) {
            throw new RuleLoadException("读取紫微亮度表失败: " + e.getMessage());
        }
    }

    public static Brightness brightnessOf(String branch, String star) {
        Map<String, Brightness> m = BRIGHTNESS.get(branch);
        return m == null ? null : m.get(star);
    }

    public static String bureauOf(int stemIdx, int branchIdx) {
        return BUREAU_GRID[stemIdx / 2][branchIdx / 2];
    }

    public static List<String> sihuaFor(String yearStem, ZiweiConfig.SihuaSchool school) {
        if (school == ZiweiConfig.SihuaSchool.GENG_FU_TONG && "庚".equals(yearStem)) {
            return List.of("太阳", "武曲", "天府", "天同");
        }
        if (school == ZiweiConfig.SihuaSchool.REN_LIANG_ZI_FU_WU && "壬".equals(yearStem)) {
            return List.of("天梁", "紫微", "天府", "武曲");
        }
        return SIHUA_DEFAULT.get(yearStem);
    }

    public static int stemIndex(String stem) {
        int i = STEMS.indexOf(stem);
        if (i < 0) throw new IllegalArgumentException("未知天干: " + stem);
        return i;
    }

    public static int branchIndex(String branch) {
        int i = BRANCHES.indexOf(branch);
        if (i < 0) throw new IllegalArgumentException("未知地支: " + branch);
        return i;
    }

    public static int mod12(int x) { return ((x % 12) + 12) % 12; }

    public static int mod10(int x) { return ((x % 10) + 10) % 10; }

    private static Map<String, Integer> linkedMap(Object... kv) {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], (Integer) kv[i + 1]);
        return Collections.unmodifiableMap(m);
    }
}

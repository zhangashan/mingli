package com.foresight.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.*;

import java.util.List;
import java.util.Map;

/** Request and response shapes for the 梅花易数 endpoints. */
public final class Meihua {
    private Meihua() {}

    public enum Method { TIME, NUMBER, TEXT, DIRECTION, MANUAL }

    /** code 为接口专题代码；ruleCode 为 topics_18.json 中的 topicCode（请求时两者都接受）。 */
    public enum Topic {
        GENERAL(null, "综合"),
        TIAN_SHI("WEATHER", "天时"), REN_SHI("AFFAIRS", "人事"), JIA_ZHAI("HOUSEHOLD", "家宅"),
        WU_SHE("DWELLING", "屋舍"), HUN_YIN("MARRIAGE", "婚姻"), SHENG_CHAN("CHILDBIRTH", "生产"),
        YIN_SHI("DINING", "饮食"), QIU_MOU("PLANNING", "求谋"), QIU_MING("CAREER", "求名"),
        QIU_CAI("WEALTH", "求财"), JIAO_YI("TRADE", "交易"), CHU_XING("TRAVEL", "出行"),
        XING_REN("TRAVELER", "行人"), YE_JIAN("VISIT", "谒见"), SHI_WU("LOST_ITEM", "失物"),
        JI_BING("HEALTH", "疾病"), GUAN_SONG("DISPUTE", "官讼"), FEN_MU("TOMB", "坟墓");

        public final String ruleCode;
        public final String title;
        Topic(String ruleCode, String title) { this.ruleCode = ruleCode; this.title = title; }

        public static Topic parse(String s) {
            if (s == null) return null;
            for (Topic t : values()) if (t.name().equals(s) || s.equals(t.ruleCode)) return t;
            return null;
        }
    }

    static final String TOPIC_PATTERN = "GENERAL|TIAN_SHI|REN_SHI|JIA_ZHAI|WU_SHE|HUN_YIN|SHENG_CHAN|YIN_SHI|QIU_MOU|QIU_MING"
            + "|QIU_CAI|JIAO_YI|CHU_XING|XING_REN|YE_JIAN|SHI_WU|JI_BING|GUAN_SONG|FEN_MU"
            + "|WEATHER|AFFAIRS|HOUSEHOLD|DWELLING|MARRIAGE|CHILDBIRTH|DINING|PLANNING|CAREER|WEALTH|TRADE|TRAVEL"
            + "|TRAVELER|VISIT|LOST_ITEM|HEALTH|DISPUTE|TOMB";
    /** 先天八卦数 1–8，兼容卦代码。JSON 数字会按文本接收。 */
    static final String TRIGRAM_PATTERN = "[1-8]|QIAN|DUI|LI|ZHEN|XUN|KAN|GEN|KUN";
    static final String MAX_NUM_MSG = "数字应为 1–999999999 的正整数";

    /**
     * datetime 为北京时间（yyyy-MM-ddTHH:mm[:ss]，也可带时区偏移）。
     * lunarYear 为农历年份（1900–2100）或年支数 1–12；lunarHour 为时支数 1–12（子..亥），也可填地支。
     * leftStrokes/rightStrokes、strokes、tones 为字占的可选覆盖值。
     */
    public record DivineRequest(
            @NotNull(message = "请选择起卦方式") Method method,
            @Pattern(regexp = TOPIC_PATTERN, message = "不支持的占问专题") String topic,
            @Size(max = 40, message = "起卦时间格式过长") String datetime,
            @Min(value = 1, message = "农历年份无效") @Max(value = 2100, message = "农历年份超出支持范围（1900–2100）")
            Integer lunarYear,
            @Min(value = 1, message = "农历月份应为 1–12") @Max(value = 12, message = "农历月份应为 1–12")
            Integer lunarMonth,
            @Min(value = 1, message = "农历日应为 1–30") @Max(value = 30, message = "农历日应为 1–30")
            Integer lunarDay,
            @JsonAlias({"hourBranch", "lunarHourBranch", "hourNum", "lunarShichen"})
            @Size(max = 4, message = "时辰无效") String lunarHour,
            @JsonAlias({"leapMonth", "isLeapMonth", "leap"}) Boolean lunarLeapMonth,
            @Size(max = 4, message = "年支无效")
            @JsonAlias({"yearNum", "lunarYearBranch"}) String yearBranch,
            @Min(value = 1, message = MAX_NUM_MSG) @Max(value = 999_999_999, message = MAX_NUM_MSG) Long num1,
            @Min(value = 1, message = MAX_NUM_MSG) @Max(value = 999_999_999, message = MAX_NUM_MSG) Long num2,
            @Min(value = 1, message = MAX_NUM_MSG) @Max(value = 999_999_999, message = MAX_NUM_MSG) Long num3,
            @Size(min = 1, max = 20, message = "起卦文字应为 1–20 个字") String text,
            @Pattern(regexp = TRIGRAM_PATTERN, message = "物象卦应为 1–8") String objectTrigram,
            @Size(max = 16, message = "方位无效") String direction,
            @Pattern(regexp = TRIGRAM_PATTERN, message = "上卦应为 1–8") String upperTrigram,
            @Pattern(regexp = TRIGRAM_PATTERN, message = "下卦应为 1–8") String lowerTrigram,
            @Min(value = 1, message = "动爻应为 1–6") @Max(value = 6, message = "动爻应为 1–6") Integer movingLine,
            @Size(max = 4, message = "月支无效") String monthBranch,
            @Size(max = 16, message = "动静状态无效") String waiyingState,
            @Size(max = 16, message = "外应方位无效") String waiyingDirection,
            @Size(max = 16, message = "外应颜色无效") String waiyingColor,
            @Size(max = 100, message = "所问事项不能超过100个字") String question,
            @Min(value = 1, message = "左侧笔画应为 1–64") @Max(value = 64, message = "左侧笔画应为 1–64") Integer leftStrokes,
            @Min(value = 1, message = "右侧笔画应为 1–64") @Max(value = 64, message = "右侧笔画应为 1–64") Integer rightStrokes,
            @Size(max = 3, message = "仅二、三字可指定笔画")
            List<@NotNull(message = "笔画不能为空") @Min(value = 1, message = "笔画应为 1–64") @Max(value = 64, message = "笔画应为 1–64") Integer> strokes,
            @Size(max = 10, message = "仅四至十字可指定声调")
            List<@NotNull(message = "声调不能为空") @Pattern(regexp = "PING|SHANG|QU|RU", message = "声调应为 PING/SHANG/QU/RU") String> tones) {}

    public record Conclusion(String ruleId, String title, String level, String text, String plainText,
                             List<Citation> citations, String category) {}

    public record Trigram(String code, int number, String name, String symbol, String binary, String element,
                          String elementName, String yinYang, String houtianDirection, String directionCode,
                          String nature, String familyRole) {}

    public record Hexagram(String key, int kingWenNumber, String name, String fullName, String binary,
                           List<Integer> lines, Trigram upperTrigram, Trigram lowerTrigram, String guaci,
                           String summary, String plainText, String level, List<String> keywords) {}

    public record Relation(String code, String label, String level, String name, String text) {}

    /** tiState 为通行五态 WANG/XIANG/XIU/QIU/SI（旺相休囚死）；tiStrength 为原典旺衰三档，核心规则据此判断。 */
    public record MonthSeason(String branch, String element, String tiState, String tiStateName, String elementName,
                              String monthBranch, String term, String name, String rulingElement,
                              String tiStrength, String tiStrengthName, String yongStrength, String yongStrengthName) {}

    public record Chart(int movingLine, String tiPosition, String yongPosition, Trigram tiTrigram, Trigram yongTrigram,
                        Relation tiYongRelation, MonthSeason monthSeason, Hexagram benGua, Hexagram huGua, Hexagram bianGua,
                        Relation huTiRelation, Relation huYongRelation, Relation bianRelation,
                        boolean huFromBian, boolean ignoreTiYong, List<String> notes) {}

    public record LunarInfo(String solarDateTime, Integer lunarYear, int lunarMonth, int lunarDay, boolean leap,
                            String lunarText, String yearGanZhi, String monthGanZhi, String dayGanZhi, String hourGanZhi,
                            int yearNum, int monthNum, int dayNum, int hourNum, String yearBranch, String hourBranch,
                            String hourName, String monthBranch) {}

    public record Sections(List<Conclusion> tiYong, List<Conclusion> topicReadings,
                           List<Conclusion> yingqi, List<Conclusion> waiying) {}

    public record Insight(String role, String roleName, int number, String code, String name, String symbol,
                          String element, String elementName, String direction, String season, String nature,
                          String familyRole, Trigram trigram, Map<String, List<String>> categories,
                          String text, String plainText, List<Citation> citations) {}

    public record Insights(Insight ti, Insight yong) {}

    public record Casting(String methodId, String title, String tradition, String basis,
                          Long upperSum, Long lowerSum, Long movingSum) {}

    public record DivineResult(String ruleSetVersion, Method method, String methodName, Topic topic, String topicTitle,
                               String question, String castTime, LunarInfo lunarInfo, Chart chart, Sections sections,
                               Insights trigramInsights, Casting casting, List<String> castingNotes, String disclaimer) {}

    public record TopicInfo(Topic code, String title, boolean ignoreTiYong, int order, String ruleCode, String topicCode,
                            String topic, String name, boolean usesTiYong, String chapter, Map<String, String> roles,
                            String plainText, int ruleCount) {}

    public record TrigramInfo(int number, String code, String name, String symbol, String binary, String element,
                              String elementName, String yinYang, String xiantianDirection, String houtianDirection,
                              String directionCode, String season, String nature, String familyRole,
                              List<String> timing, List<String> numbers, Map<String, List<String>> categories,
                              String text, String plainText, List<Citation> citations) {}

    public record ModuleCounts(int tiYong, int topics, int yingqiAndWaiying) {}

    public record Version(String ruleSetVersion, String version, int ruleCount, int totalRules, int trigramCount,
                          int hexagramCount, int citationCount, ModuleCounts modules, String loadedAt) {}
}

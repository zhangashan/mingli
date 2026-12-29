package com.foresight.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.*;

import java.util.List;
import java.util.Map;

/** Request and response shapes for the 六爻 endpoints. */
public final class Liuyao {
    private Liuyao() {}

    public enum Method { COIN, AUTO, TIME, NUMBER, MANUAL }
    public enum School { STANDARD, ZHU_CHENBIN }

    /** 专题代码取自 topics_rules.json（其中首项即 general），请求时大小写均接受。 */
    static final String TOPIC_PATTERN = "(?i)GENERAL|WEALTH|CAREER|MARRIAGE|HOUSING|TRAVEL|LOST_ITEM|STUDY|COOPERATION|HEALTH|AUSPICIOUS_DATE|ANNUAL";
    static final String MAX_NUM_MSG = "数字应为 1–999999999 的正整数";
    static final String COIN_MSG = "每爻应为 6、7、8、9（老阴、少阳、少阴、老阳）";

    /**
     * coins 自下而上；datetime 为北京时间（yyyy-MM-ddTHH:mm[:ss]，也可带时区偏移）。
     * hexagramKey 接受「上卦数-下卦数」（与梅花易数一致）、H01–H64、卦名或自下而上的六位爻串。
     * yongshenOverride 接受父母、兄弟、子孙、妻财、官鬼、世爻、应爻及其拼音或英文代码。
     * gender 为可选辅助字段（MALE/FEMALE），仅用于婚姻专题的默认取用。
     * subscene 为可选细分场景，缺省时按专题推断；dominantValue、isMajorMatter、horizon 缺省时依赖它们的第三批规则不触发。
     */
    public record DivineRequest(
            @NotNull(message = "请选择起卦方式") Method method,
            @Pattern(regexp = TOPIC_PATTERN, message = "不支持的占问专题") String topic,
            @Size(min = 6, max = 6, message = "摇钱结果须为 6 爻")
            List<@NotNull(message = COIN_MSG) @Min(value = 6, message = COIN_MSG) @Max(value = 9, message = COIN_MSG) Integer> coins,
            @Size(max = 40, message = "起卦时间格式过长") String datetime,
            @Min(value = 1, message = MAX_NUM_MSG) @Max(value = 999_999_999, message = MAX_NUM_MSG) Long num1,
            @Min(value = 1, message = MAX_NUM_MSG) @Max(value = 999_999_999, message = MAX_NUM_MSG) Long num2,
            @Min(value = 1, message = MAX_NUM_MSG) @Max(value = 999_999_999, message = MAX_NUM_MSG) Long num3,
            @Size(max = 16, message = "卦名无效") @JsonAlias({"hexagram", "hexagramId"}) String hexagramKey,
            @Size(max = 6, message = "动爻不能超过 6 个")
            List<@NotNull(message = "动爻应为 1–6") @Min(value = 1, message = "动爻应为 1–6") @Max(value = 6, message = "动爻应为 1–6") Integer> movingLines,
            @Size(max = 16, message = "用神无效") String yongshenOverride,
            School school,
            @Size(max = 100, message = "所问事项不能超过100个字") String question,
            @Pattern(regexp = "MALE|FEMALE|M|F|男|女", message = "性别应为 MALE 或 FEMALE")
            @JsonAlias({"askerGender", "sex"}) String gender,
            @Size(max = 20, message = "细分场景无效") String subscene,
            @Pattern(regexp = "年|月|日|时", message = "主事四值应为年、月、日或时") String dominantValue,
            Boolean isMajorMatter,
            @Pattern(regexp = "一日内|数日|一日至一月|一月至一年|一年以上|近期|远期", message = "不支持的时间跨度") String horizon) {}

    /**
     * level 统一为 GOOD/FAIR/MIXED/CAUTION；sourceLevel 保留规则库原值。
     * positions 为命中的爻位；section 为该条所属分区（另说中可据此归位）。
     * book 起为第三批条目附加字段，基线条目省略。page 原样为「12」「12-13」或「L5-18」，pageType 为 PDF / LINE；
     * 古籍 quote 保留识别原文，现代著作对外 quote 为 null、不附 OCR 说明，text 用规范字或改写稿；boardSide 为 MAIN / CHANGED。
     * relatedTitles 与 relatedTo 一一对应。现代书名、人名在输出时匿名化，school 枚举代码不变。
     */
    public record Conclusion(String ruleId, String title, String level, String text, String plainText,
                             String source, String quote, String category, String section, String school,
                             String schoolLabel, String sourceLevel, List<Integer> positions, List<String> timing,
                             String timingRule, String condition,
                             @JsonInclude(JsonInclude.Include.NON_NULL) String book, @JsonInclude(JsonInclude.Include.NON_NULL) String page, @JsonInclude(JsonInclude.Include.NON_NULL) String pageType, @JsonInclude(JsonInclude.Include.NON_NULL) String chapter,
                             @JsonInclude(JsonInclude.Include.NON_NULL) Boolean ocr, @JsonInclude(JsonInclude.Include.NON_NULL) String ocrNotice, @JsonInclude(JsonInclude.Include.NON_NULL) String lineage,
                             @JsonInclude(JsonInclude.Include.NON_NULL) String relation, @JsonInclude(JsonInclude.Include.NON_NULL) List<String> relatedTo, @JsonInclude(JsonInclude.Include.NON_NULL) List<String> relatedTitles, @JsonInclude(JsonInclude.Include.NON_NULL) String note,
                             @JsonInclude(JsonInclude.Include.NON_NULL) List<String> conflicts, @JsonInclude(JsonInclude.Include.NON_NULL) String boardSide) {}

    public record Ganzhi(String year, String month, String day, String hour,
                         String yearGanZhi, String monthGanZhi, String dayGanZhi, String hourGanZhi,
                         String yueJian, String riChen, List<String> xunKong,
                         String yearBranch, String monthBranch, String dayStem, String dayBranch, String hourBranch,
                         String yueJianElement, String riChenElement, String xun, String xunKongText,
                         String jieqi, String lunarText) {}

    /** 变爻；六亲依本卦宫五行，changsheng 为本爻在变爻上所处的长生阶段。 */
    public record ChangeTo(int position, String yinYang, int yinYangValue, String najiaStem, String branch,
                           String element, String liuqin, boolean isKong, boolean isYuePo, String monthState,
                           String changsheng, List<String> relations) {}

    public record Fushen(int position, String najiaStem, String branch, String element, String liuqin,
                         String feishenBranch, String feishenElement, String feishenLiuqin, String relation,
                         String tendency, boolean isKong, boolean isYuePo, String monthState, String changsheng) {}

    public record Yao(int position, String name, String yinYang, int yinYangValue, Integer value,
                      boolean isMoving, ChangeTo changeTo, String najiaStem, String branch, String element,
                      String liuqin, String liushen, boolean isShi, boolean isYing, boolean isKong,
                      boolean isYuePo, boolean isRiPo, boolean isAnDong, String changsheng,
                      @JsonInclude(JsonInclude.Include.NON_NULL) Fushen fushen,
                      String monthState, String dayRelation, boolean isLinMonth, boolean isLinDay,
                      boolean isDayHe, boolean isDayChong, boolean changedFrom) {}

    public record Trigram(int number, String name, String symbol, String binary, String element, String nature) {}

    /**
     * 变卦的宫位与世应为变卦自身所属；变卦各爻六亲按规范仍依本卦宫五行（liuqinBasis）。
     */
    public record Hexagram(String key, String id, String name, String fullName, String binary, List<Integer> lines,
                           Trigram upperTrigram, Trigram lowerTrigram, String palace, String palaceName,
                           String palaceElement, String palaceRole, String liuqinBasis, int shiYao, int yingYao,
                           boolean isLiuChong, boolean isLiuHe, boolean youhun, boolean guihun,
                           boolean isYouhun, boolean isGuihun, List<Yao> yaos) {}

    public record GuaShen(String name, String branch, String element, List<Integer> positions, String status,
                          boolean present, String basis) {}

    public record ShenRole(String role, String liuqin, String element, List<Integer> positions, boolean present,
                           boolean hidden, String wangshuai) {}

    /** source 为 BEN_GUA（本卦现爻）或 FUSHEN（伏神）。 */
    public record Yongshen(String target, String liuqin, String defaultTarget, String defaultRule, boolean overridden,
                           String basis, int position, String source, boolean isFushen, String branch, String element,
                           String liushen, List<Integer> candidates, ShenRole yuanshen, ShenRole jishen, ShenRole choushen,
                           String wangshuai, String strength, String state, String monthState, String dayRelation,
                           int score, String summary) {}

    public record MovingAction(int from, int to, boolean targetMoving, List<String> relations) {}
    public record Tomb(int position, String type, String tomb, Integer fromPosition, String note) {}
    public record Sanhe(String element, String status, List<String> branches, String filler) {}
    public record Yin(String part, String type, String from, String to) {}
    public record Patterns(List<Integer> movingLines, List<Integer> kongPositions, List<Integer> yuePoPositions,
                           List<Integer> anDongPositions, List<Integer> riPoPositions, List<MovingAction> movingActions,
                           List<Tomb> tombs, List<Sanhe> sanhe, List<Yin> fanyinFuyin, String chongheTransition) {}

    public record Sections(List<Conclusion> wangshuai, List<Conclusion> dongbian, List<Conclusion> topicReadings,
                           List<Conclusion> yingqi, List<Conclusion> advanced, List<Conclusion> xiangInsights,
                           List<Conclusion> alternatives) {}

    public record DivineResult(String ruleSetVersion, Method method, String methodName, String topic, String topicTitle,
                               String question, String castTime, School school, String schoolName, Ganzhi ganzhi,
                               List<Integer> coins, Hexagram benGua, Hexagram bianGua, GuaShen guaShen, Yongshen yongshen,
                               Sections sections, Patterns patterns, List<String> castingNotes, String disclaimer, AskContext context) {}

    /** 本卦实际采用的问事情境；subsceneSource 为 REQUEST / QUESTION / TOPIC / NONE。 */
    public record AskContext(List<String> subscenes, String subsceneSource, String dominantValue,
                             Boolean isMajorMatter, String horizon) {}

    public record TopicInfo(String code, String title, String defaultYongshen, String defaultYongshenCode,
                            String defaultYongshenText, String description, String topic, String name,
                            String yuanshen, String jishen, String choushen, List<String> auxSignals,
                            String notes, int order, int ruleCount, List<String> subscenes) {}

    public record HexagramInfo(String key, String id, String name, String fullName, String binary, String upper,
                               String lower, String palace, String palaceElement, String palaceRole, int shiYao,
                               int yingYao, boolean isLiuChong, boolean isLiuHe, boolean youhun, boolean guihun) {}

    public record Reference(String ruleSetVersion, JsonNode liushenOverview, JsonNode liushenLiuqin, JsonNode yaowei,
                            JsonNode dizhi, JsonNode wuxingIndustries, JsonNode industryCrossReference,
                            JsonNode zodiacInference, JsonNode numbers, JsonNode guashen, JsonNode trigrams,
                            List<HexagramInfo> hexagrams, List<Conclusion> methodNotes, Map<String, String> levels,
                            List<SystemConflict> conflicts) {}

    /** 各家体系冲突点；组内规则均列入另说；ruleTitles 与 ruleIds 一一对应。 */
    public record SystemConflict(String point, String note, List<String> ruleIds, List<String> ruleTitles) {}

    public record Version(String ruleSetVersion, String version, int ruleCount, int totalRules, int hexagramCount,
                          int trigramCount, int topicCount, int documentCount, int sourceCount, int citationCount,
                          int ruleQuoteCount, int evaluatedRuleCount, int descriptiveRuleCount, int divergentRuleCount,
                          Map<String, Integer> modules, Map<String, Integer> xiang, String loadedAt,
                          Map<String, ModuleStat> moduleStats, TriggerMapping triggerMapping) {}

    public record ModuleStat(int total, int evaluable, int reference) {}

    /** D2 触发词映射统计。 */
    public record TriggerMapping(int rules, int mapped, int degraded, int exactOccurrences, int recombinedOccurrences,
                                 Map<String, String> degradedReasons) {}
}

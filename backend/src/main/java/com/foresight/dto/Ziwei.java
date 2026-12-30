package com.foresight.dto;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import com.foresight.domain.CalendarType;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import com.foresight.domain.Gender;
import com.foresight.engine.ziwei.ZiweiConfig;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.Map;

/** 紫微斗数请求与响应 DTO。 */
public final class Ziwei {
    private Ziwei() {}

    public record Birth(
            @JsonDeserialize(using = CalendarTypeReader.class) CalendarType calendarType,
            @JsonDeserialize(using = StrictIntegerDeserializer.class) @NotNull @Min(1900) @Max(2100) Integer year,
            @JsonDeserialize(using = StrictIntegerDeserializer.class) @NotNull @Min(1) @Max(12) Integer month,
            @JsonDeserialize(using = StrictIntegerDeserializer.class) @NotNull @Min(1) @Max(31) Integer day,
            @JsonDeserialize(using = StrictIntegerDeserializer.class) @Min(0) @Max(23) Integer hour,
            @JsonDeserialize(using = StrictIntegerDeserializer.class) @Min(0) @Max(59) Integer minute,
            @Size(max = 16, message = "时辰地支最多 16 个字符")
            @Pattern(regexp = "[\\x00-\\x20]*(?:[子丑寅卯辰巳午未申酉戌亥]时?)?[\\x00-\\x20]*",
                    message = "时辰地支须为子、丑、寅、卯、辰、巳、午、未、申、酉、戌、亥")
            String hourBranch,
            Boolean leapMonth,
            @JsonDeserialize(using = GenderReader.class) @NotNull Gender gender
    ) {
        public CalendarType resolvedCalendarType() { return calendarType == null ? CalendarType.SOLAR : calendarType; }
        public int resolvedMinute() { return minute == null ? 0 : minute; }
        public boolean isLeapMonth() { return Boolean.TRUE.equals(leapMonth); }

        @com.fasterxml.jackson.annotation.JsonIgnore
        @AssertTrue(message = "birth.calendarType 仅支持 SOLAR 或 LUNAR")
        public boolean isSupportedCalendarType() {
            return calendarType == null || calendarType == CalendarType.SOLAR || calendarType == CalendarType.LUNAR;
        }

        @com.fasterxml.jackson.annotation.JsonIgnore
        @AssertTrue(message = "请提供出生小时（hour）或时辰地支（hourBranch）")
        public boolean isTimeProvided() {
            return hour != null || (hourBranch != null && !hourBranch.isBlank());
        }
    }

    public record Options(
            @JsonDeserialize(using = SihuaSchoolReader.class) ZiweiConfig.SihuaSchool sihuaSchool,
            @JsonDeserialize(using = MajorLimitRuleReader.class) ZiweiConfig.MajorLimitRule majorLimitRule,
            @JsonDeserialize(using = MinorLimitRuleReader.class) ZiweiConfig.MinorLimitRule minorLimitRule,
            @JsonDeserialize(using = ZiHourDayChangeReader.class) ZiweiConfig.ZiHourDayChange ziHourDayChange,
            @JsonDeserialize(using = LeapMonthRuleReader.class) ZiweiConfig.LeapMonthRule leapMonthRule,
            @JsonDeserialize(using = StrictIntegerDeserializer.class) @Min(1900) @Max(2100) Integer targetYear,
            Boolean includeChildRules
    ) {
        public static Options defaults() {
            return new Options(
                    ZiweiConfig.DEFAULT_SIHUA_SCHOOL,
                    ZiweiConfig.DEFAULT_MAJOR_LIMIT_RULE,
                    ZiweiConfig.DEFAULT_MINOR_LIMIT_RULE,
                    ZiweiConfig.DEFAULT_ZI_HOUR_DAY_CHANGE,
                    ZiweiConfig.DEFAULT_LEAP_MONTH_RULE,
                    null,
                    null
            );
        }

        public Options resolved(int defaultTargetYear) {
            return new Options(
                    sihuaSchool != null ? sihuaSchool : ZiweiConfig.DEFAULT_SIHUA_SCHOOL,
                    majorLimitRule != null ? majorLimitRule : ZiweiConfig.DEFAULT_MAJOR_LIMIT_RULE,
                    minorLimitRule != null ? minorLimitRule : ZiweiConfig.DEFAULT_MINOR_LIMIT_RULE,
                    ziHourDayChange != null ? ziHourDayChange : ZiweiConfig.DEFAULT_ZI_HOUR_DAY_CHANGE,
                    leapMonthRule != null ? leapMonthRule : ZiweiConfig.DEFAULT_LEAP_MONTH_RULE,
                    targetYear != null ? targetYear : defaultTargetYear,
                    includeChildRules
            );
        }
    }


    /** 紫微请求仅接受 JSON 整数，避免小数被截断后绕过参数检查。 */
    public static class StrictIntegerDeserializer extends JsonDeserializer<Integer> {
        @Override
        public Integer deserialize(JsonParser p, DeserializationContext c) throws IOException {
            if (p.currentToken() == JsonToken.VALUE_NUMBER_INT) {
                java.math.BigInteger value = p.getBigIntegerValue();
                if (value.bitLength() < 32) return value.intValue();
            }
            p.skipChildren();
            throw InvalidFormatException.from(p, "须为整数", null, Integer.class);
        }
    }

    /** 紫微枚举仅接受已定义的名称，不接受数字序号。 */
    public abstract static class StrictEnumDeserializer<E extends Enum<E>> extends JsonDeserializer<E> {
        private final Class<E> type;

        protected StrictEnumDeserializer(Class<E> type) { this.type = type; }

        @Override
        public E deserialize(JsonParser p, DeserializationContext c) throws IOException {
            if (p.currentToken() == JsonToken.VALUE_STRING) {
                String value = p.getText();
                for (E e : type.getEnumConstants()) if (e.name().equals(value)) return e;
            }
            p.skipChildren();
            throw InvalidFormatException.from(p, "取值不合法", null, type);
        }
    }

    public static class CalendarTypeReader extends StrictEnumDeserializer<CalendarType> {
        public CalendarTypeReader() { super(CalendarType.class); }
    }

    public static class GenderReader extends StrictEnumDeserializer<Gender> {
        public GenderReader() { super(Gender.class); }
    }

    public static class SihuaSchoolReader extends StrictEnumDeserializer<com.foresight.engine.ziwei.ZiweiConfig.SihuaSchool> {
        public SihuaSchoolReader() { super(com.foresight.engine.ziwei.ZiweiConfig.SihuaSchool.class); }
    }

    public static class MajorLimitRuleReader extends StrictEnumDeserializer<com.foresight.engine.ziwei.ZiweiConfig.MajorLimitRule> {
        public MajorLimitRuleReader() { super(com.foresight.engine.ziwei.ZiweiConfig.MajorLimitRule.class); }
    }

    public static class MinorLimitRuleReader extends StrictEnumDeserializer<com.foresight.engine.ziwei.ZiweiConfig.MinorLimitRule> {
        public MinorLimitRuleReader() { super(com.foresight.engine.ziwei.ZiweiConfig.MinorLimitRule.class); }
    }

    public static class ZiHourDayChangeReader extends StrictEnumDeserializer<com.foresight.engine.ziwei.ZiweiConfig.ZiHourDayChange> {
        public ZiHourDayChangeReader() { super(com.foresight.engine.ziwei.ZiweiConfig.ZiHourDayChange.class); }
    }

    public static class LeapMonthRuleReader extends StrictEnumDeserializer<com.foresight.engine.ziwei.ZiweiConfig.LeapMonthRule> {
        public LeapMonthRuleReader() { super(com.foresight.engine.ziwei.ZiweiConfig.LeapMonthRule.class); }
    }

    public record ChartRequest(@NotNull @Valid Birth birth, @Valid Options options) {}

    public record ReadingRequest(
            @NotNull @Valid Birth birth,
            @Valid Options options,
            @Size(max = 20, message = "专题最多选择 20 项")
            List<@NotNull(message = "专题不能为空")
                 @Size(max = 32, message = "单个专题最多 32 个字符")
                 @Pattern(regexp = "[\\x00-\\x20]*(?:OVERALL|PERSONALITY|CAREER|WEALTH|MARRIAGE|SIBLINGS|CHILDREN|HEALTH|PARENTS|YEAR)[\\x00-\\x20]*",
                          flags = Pattern.Flag.CASE_INSENSITIVE, message = "专题取值不合法") String> topics
    ) {}

    public record StarInfo(String name, String category, String brightness, Integer brightnessScore, String sihua) {}

    public record AgeRange(int startAge, int endAge) {}

    public record SanFangSiZheng(String self, String opposite, List<String> trine, List<String> adjacent) {}

    public record PalaceInfo(
            int index,
            String branch,
            String stem,
            String ganZhi,
            String name,
            boolean isMing,
            boolean isShen,
            List<StarInfo> mainStars,
            List<StarInfo> auxStars,
            List<StarInfo> shaStars,
            List<StarInfo> miscStars,
            AgeRange majorLimit,
            List<Integer> minorLimitAges,
            SanFangSiZheng sanFangSiZheng
    ) {}

    public record SihuaInfo(String type, String star, String palaceBranch, String palaceName) {}

    public record MajorLimitInfo(int order, String palaceBranch, String palaceName, String ganZhi, int startAge, int endAge) {}

    public record ChartResult(
            String solarDate,
            String lunarDate,
            int lunarYear,
            int lunarMonth,
            int lunarDay,
            boolean leapMonth,
            int effectiveLunarMonth,
            String hourBranch,
            Gender gender,
            String yinYangGender,
            String yearGanZhi,
            String monthGanZhi,
            String dayGanZhi,
            String hourGanZhi,
            String mingPalaceBranch,
            String shenPalaceBranch,
            String shenPalaceName,
            String fiveElementBureau,
            int bureauNumber,
            String mingZhu,
            String shenZhu,
            List<SihuaInfo> sihua,
            List<PalaceInfo> palaces,
            List<MajorLimitInfo> majorLimits,
            int targetYear,
            int nominalAge,
            MajorLimitInfo currentMajorLimit,
            String currentMinorLimitBranch,
            String douJunBranch,
            Options appliedOptions
    ) {}

    public record Conclusion(
            String ruleId,
            String title,
            String text,
            String polarity,
            int score,
            String section,
            String category,
            List<String> topics,
            List<String> tags,
            List<Citation> citations,
            List<String> contentCategories
    ) {}

    public record Section(String key, String title, List<Conclusion> conclusions) {}

    public record ReadingResult(
            ChartResult chart,
            String summary,
            int matchedCount,
            List<Section> sections,
            List<Conclusion> conclusions,
            Options appliedOptions,
            String disclaimer
    ) {}

    public record TopicInfo(String code, String label) {}

    public record Meta(
            String module,
            String ruleSetVersion,
            int ruleCount,
            List<String> palaceOrder,
            List<String> mainStars,
            List<String> auxStars,
            List<String> shaStars,
            List<TopicInfo> topics,
            Options defaultOptions,
            Map<String, String> optionDescriptions
    ) {}
}

package com.foresight.dto;

import com.foresight.domain.CalendarType;
import com.foresight.domain.Gender;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;

/** Request and response shapes for the 小六壬 endpoints. */
public final class XiaoLiuRen {
    private XiaoLiuRen() {}

    public enum Mode { TIME, DRAW, CHAR, NUMBER, FATE, QUICK }

    public enum FateScope { NATAL, DECADE, YEAR, MONTH, CHILD }

    /** A moment. hourBranch is 1..12 (子..亥); time is HH:mm. */
    public record Moment(CalendarType calendarType, @Size(max = 16, message = "公历日期格式应为 yyyy-MM-dd") String solarDate, Integer lunarYear, Integer lunarMonth,
                         Integer lunarDay, Boolean lunarLeapMonth, @Size(max = 20, message = "时间格式应为 HH:mm") String time, Integer hourBranch) {}

    public record DivineRequest(
            Mode mode,
            @Size(max = 64, message = "占项名称过长") String topic,
            Gender gender,
            @Valid Moment moment,
            @Valid Moment birth,
            Integer drawBranch,
            @Size(max = 32, message = "测字内容过长") String character,
            Integer strokes,
            @Size(max = 32, message = "数字输入过长") String number,
            @Size(max = 64, message = "主题过长") String subject,
            @Size(max = 64, message = "太极点过长") String taiji,
            FateScope fateScope,
            Integer age,
            Integer yearBranch,
            Integer flowMonth,
            Integer pregnancyMonth,
            @Size(max = 32, message = "姓名过长") String name,
            @Size(max = 16, message = "姓名笔画数量过多") List<Integer> nameStrokes,
            @Size(max = 32, message = "速断码过长") String code,
            @Size(max = 200, message = "所问事项不能超过200个字符") String question) {}

    public record Cite(String book, String chapter, String source, int lineStart, int lineEnd, String quote, String note) {}

    public record Conclusion(String title, String text, String plainText, String polarity, List<String> tags, List<Cite> citations) {}

    public record Section(String key, String title, List<Conclusion> conclusions) {}

    public record Fact(String label, String value) {}

    public record Step(int order, String label, String input, int count, int palaceIndex, String palace) {}

    public record PalaceInfo(int index, String name, String element, String elementLabel, String yinYang, String fortune,
                             String direction, String season, String color, String appearance, String age, String palm,
                             int palmCol, int palmRow, List<Integer> numbers, int wealthNumber, String body, String organs,
                             String keywords, Conclusion meaning, Conclusion character) {}

    public record BranchInfo(int index, String name, String zodiac, String yinYang, String element, String god, String hours) {}

    public record Cell(int palaceIndex, String palace, String element, String elementLabel, String yinYang, String fortune,
                       String branch, String branchElement, String zodiac,
                       String relative, String god, String star, String starElement,
                       String starRelation, String starRelationText, String direction, String fineDirection,
                       boolean dayPalace, boolean hourPalace, boolean self, boolean yongShen,
                       String starRole, String branchRole, String palaceRole,
                       List<Conclusion> readings) {}

    public record MomentInfo(String solarDate, Integer lunarYear, int lunarMonth, int lunarDay, boolean leap, String lunarText,
                             int hourBranch, String hourName, String time) {}

    public record Summary(String title, String polarity, String verdict, String text, String plainText,
                          String yongShen, String yongShenPalace, List<Fact> facts) {}

    public record Relation(String from, String to, String relation, String text) {}

    public record DivineResult(String mode, String modeName, String topic, String topicName, String gender, String question,
                               MomentInfo moment, MomentInfo birth, List<Step> steps, boolean reverse,
                               int dayPalace, int hourPalace, int selfPalace, Integer yongShenPalace,
                               List<Cell> cells, List<Relation> relations, Summary summary, List<Section> sections,
                               List<Cite> methodCitations, List<String> notes, String ruleVersion) {}

    public record ModeInfo(String id, String name, String description, Conclusion rule) {}

    public record TopicInfo(String id, String name, String section, String yongShen, boolean needsGender, boolean needsSubject,
                            String special, String description) {}

    public record Meta(String book, String version, List<String> chapters, List<ModeInfo> modes, List<TopicInfo> topics,
                       List<PalaceInfo> palaces, List<BranchInfo> branches, List<String> relatives, List<String> gods,
                       List<String> stars, List<String> quickItems, List<Cite> palaceCitations, List<Conclusion> principles,
                       Map<String, String> fateScopes, List<String> notes) {}

    public record Strokes(String text, List<Integer> strokes) {}
}

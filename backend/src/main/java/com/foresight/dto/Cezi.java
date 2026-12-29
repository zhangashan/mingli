package com.foresight.dto;

import jakarta.validation.constraints.Size;

import java.util.List;

/** 《梅花易数》卷四、卷五测字（拆字）接口的请求与响应。 */
public final class Cezi {
    private Cezi() {}

    /** 除 text 外均可省略。datetime 为北京时间，缺省取当前时间。 */
    public record Request(
            @Size(max = 12, message = "测字请输入 1–3 个汉字") String text,
            @Size(max = 16, message = "不支持的测字专题") String topic,
            @Size(max = 16, message = "书写风格无效") String style,
            @Size(max = 16, message = "笔画疏密无效") String spacing,
            @Size(max = 16, message = "字形体态无效") String shape,
            @Size(max = 3, message = "书写时的所见所闻最多选 3 项") List<@Size(max = 24, message = "所见所闻无效") String> omens,
            @Size(max = 16, message = "方位无效") String direction,
            @Size(max = 8, message = "本人五行无效") String ownElement,
            @Size(max = 40, message = "时间格式过长") String datetime) {}

    public record Option(String code, String label) {}
    public record TopicOption(String code, String label, int ruleCount) {}
    public record Counts(int core, int coreEvaluable, int dict, int practice, int practiceEvaluable,
                         int total, int withheld, int active) {}

    public record Meta(String ruleSetVersion, String module, String source, Counts counts,
                       List<TopicOption> topics, List<Option> styles, List<Option> spacings, List<Option> shapes,
                       List<Option> omens, List<Option> directions, List<Option> elements,
                       String disclaimer) {}

    /** 一条古籍依据：quote 在 citations 中，plainText 为白话。 */
    public record Entry(String ruleId, String glyph, String title, String level, String category, String basis,
                        String plainText, List<Citation> citations) {}

    public record ElementShare(String element, String elementName, int count) {}

    /** basis 说明主五行的取法。 */
    public record ElementInfo(String element, String elementName, String basis, List<ElementShare> shares,
                              String state, String stateName, String changSheng, Entry evidence) {}

    public record TrigramInfo(String code, int number, String name, String symbol, String elementName,
                              String nature, String image, Entry basis, List<Entry> references) {}

    public record Spirit(String code, String name, String basis) {}

    public record Glyph(String glyph, String classical, int strokes, String radical, String structure,
                        String structureName, List<String> parts, ElementInfo element, List<TrigramInfo> trigrams,
                        TrigramInfo numberTrigram,
                        List<Spirit> sixSpirits, List<Entry> glyphReadings, List<Entry> radicalImages) {}

    public record Context(String season, String seasonName, String timeOfDay, String hourName, String dayStemElement,
                          String hourElement, String daySpirit, List<String> choices) {}

    public record Result(String ruleSetVersion, String module, String input, String topic, String topicTitle,
                         String castTime, Meihua.LunarInfo lunarInfo, Context context, List<Glyph> glyphs,
                         List<Entry> topicReadings, List<Entry> generalReadings, List<Entry> waiying,
                         List<Entry> references, List<Entry> methodNotes, List<String> notes,
                         String notice, String disclaimer) {}
}

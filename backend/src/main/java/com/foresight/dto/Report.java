package com.foresight.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.foresight.domain.ChildrenSchool;
import com.foresight.domain.Topic;
import java.util.List;

public record Report(
        Topic topic,
        String topicName,
        Integer targetYear,
        ChildrenSchool childrenSchool,
        String ruleSetVersion,
        Summary summary,
        List<Section> sections,
        List<String> notices,
        @JsonInclude(JsonInclude.Include.NON_NULL) YearInfo yearInfo,
        @JsonInclude(JsonInclude.Include.NON_NULL) DecadeInfo decadeInfo) {

    /** 兼容旧调用：无 decadeInfo。 */
    public Report(Topic topic, String topicName, Integer targetYear, ChildrenSchool childrenSchool, String ruleSetVersion,
                  Summary summary, List<Section> sections, List<String> notices, YearInfo yearInfo) {
        this(topic, topicName, targetYear, childrenSchool, ruleSetVersion, summary, sections, notices, yearInfo, null);
    }

    public Report withoutBirthDate() {
        YearInfo yi = yearInfo;
        if (yi != null && yi.decade() != null)
            yi = new YearInfo(yi.year(), yi.ganZhi(), new YearDecade(yi.decade().ganZhi(), null, null), yi.trend());
        DecadeInfo di = decadeInfo;
        if (di != null) {
            List<DecadeTrend> trend = di.trend() == null ? null : di.trend().stream()
                    .map(t -> new DecadeTrend(t.index(), t.ganZhi(), t.startAge(), t.endAge(), null, null, t.level())).toList();
            di = new DecadeInfo(di.index(), di.ganZhi(), di.startAge(), di.endAge(), null, null, trend);
        }
        if (yi == yearInfo && di == decadeInfo) return this;
        return new Report(topic, topicName, targetYear, childrenSchool, ruleSetVersion, summary, sections, notices, yi, di);
    }

    public record Summary(String level, String text) {}
    public record Section(String key, String title, List<Conclusion> conclusions) {}
    public record Conclusion(String ruleId, String title, String text, String polarity, String level,
                             List<String> tags, String school, List<Citation> citations,
                             String plainText) {}
    public record YearInfo(int year, String ganZhi, YearDecade decade, List<Trend> trend) {}
    public record YearDecade(String ganZhi, Integer startYear, Integer endYear) {}
    public record Trend(int year, String ganZhi, String level) {}
    public record DecadeInfo(int index, String ganZhi, Integer startAge, Integer endAge,
                             Integer startYear, Integer endYear, List<DecadeTrend> trend) {}
    public record DecadeTrend(int index, String ganZhi, Integer startAge, Integer endAge,
                              Integer startYear, Integer endYear, String level) {}
}

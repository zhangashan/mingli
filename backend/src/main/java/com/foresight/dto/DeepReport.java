package com.foresight.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 八字深度报告。放在 dto 包内，由 OutputRewriter 统一匿名化并隐藏现代引文。
 * profileName 为用户输入的回显，隐藏姓名或未提供时为 null。
 */
public record DeepReport(String title, String profileName, boolean nameHidden, int targetYear, Integer decadeIndex,
                         boolean includeSanming, String ruleSetVersion, Chart chart, List<Chapter> chapters, String disclaimer) {

    public record Chapter(String key, String title, List<Part> parts) {}

    /** 一章中的一部分；report 为现有规则引擎的输出。 */
    public record Part(String title, Report report) {}

    public record Request(
            Long profileId,
            @Valid BirthInput birth,
            @Valid ChartOptions options,
            @Size(max = 32, message = "姓名不能超过32个字符") String name,
            Boolean hideName,
            Integer targetYear,
            Integer decadeIndex,
            Boolean includeSanming) {}

    /** freeUntil 非空表示该报告处于免重复扣次期内。 */
    public record Quote(boolean enabled, int cost, int remaining, String freeUntil, int freeHours) {}
}

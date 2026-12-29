package com.foresight.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/** 《三命通会》独立推算结果（engine-spec §6.1）。 */
public record Sanming(String ruleSetVersion, List<Module> modules, List<String> notices) {

    public sealed interface Module permits DayHour, Nayin, SpecialPatterns { String module(); }

    public record DayHour(String module, String title, String form, boolean available, String key, List<Layer> layers) implements Module {}
    public record Layer(String layer, String title, List<Report.Conclusion> conclusions) {}
    public record Nayin(String module, String title, String form, List<NayinPillar> pillars, List<Report.Conclusion> conclusions) implements Module {}
    public record NayinPillar(String position, String ganZhi, String nayin, String element, String relation) {}
    public record SpecialPatterns(String module, String title, String form, List<Report.Conclusion> conclusions) implements Module {}

    /** 专题增强摘要，仅 includeSanming=true 时随 Report 输出。scoreDelta 为封顶 ±2 后的评分贡献。 */
    @JsonInclude(JsonInclude.Include.ALWAYS)
    public record Enhancement(String ruleSetVersion, int scoreDelta, List<Merged> merged) {}
    /** 被合并到子平结论 baseRuleId 的增强规则。 */
    public record Merged(String ruleId, String baseRuleId) {}

    public record Version(String version, int ruleCount, String loadedAt, int citationCount, List<ModuleCount> modules) {}
    public record ModuleCount(String module, String title, String integration, String form, int ruleCount) {}
}

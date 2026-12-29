package com.foresight.engine.rule;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.foresight.dto.Citation;
import java.util.List;

/** module 与 integration（ENHANCE / INDEPENDENT）由《三命通会》规则库使用，phase2 规则为 null。 */
public record Rule(
        String id, String name, List<String> topics, String category, String ruleType,
        String school, String gender, Boolean requiresHourPillar, JsonNode when,
        List<String> overrides, Integer priority, Then then, List<Citation> citations,
        String status, String notes,
        @JsonInclude(JsonInclude.Include.NON_NULL) String module,
        @JsonInclude(JsonInclude.Include.NON_NULL) String integration) {

    public static final String ENHANCE = "ENHANCE";
    public static final String INDEPENDENT = "INDEPENDENT";

    public Rule(String id, String name, List<String> topics, String category, String ruleType,
                String school, String gender, Boolean requiresHourPillar, JsonNode when,
                List<String> overrides, Integer priority, Then then, List<Citation> citations,
                String status, String notes) {
        this(id, name, topics, category, ruleType, school, gender, requiresHourPillar, when, overrides, priority,
                then, citations, status, notes, null, null);
    }

    public record Then(String title, String textTemplate, String polarity, String level, Integer score, List<String> tags, String section, String plainTextTemplate) {}

    public boolean needsHour() { return Boolean.TRUE.equals(requiresHourPillar); }
    public List<String> overrideIds() { return overrides == null ? List.of() : overrides; }
}

package com.foresight.engine.rule;

import com.fasterxml.jackson.databind.JsonNode;
import com.foresight.dto.Citation;
import java.util.List;

public record Rule(
        String id, String name, List<String> topics, String category, String ruleType,
        String school, String gender, Boolean requiresHourPillar, JsonNode when,
        List<String> overrides, Integer priority, Then then, List<Citation> citations,
        String status, String notes) {

    public record Then(String title, String textTemplate, String polarity, String level, Integer score, List<String> tags, String section, String plainTextTemplate) {}

    public boolean needsHour() { return Boolean.TRUE.equals(requiresHourPillar); }
    public List<String> overrideIds() { return overrides == null ? List.of() : overrides; }
}

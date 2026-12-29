package com.foresight.engine.rule;

import com.fasterxml.jackson.databind.JsonNode;
import com.foresight.domain.Gender;
import com.foresight.domain.Topic;
import com.foresight.dto.Report;
import com.foresight.engine.feature.ChartFeatures;
import com.foresight.exception.RuleLoadException;
import com.foresight.output.ContentCatalog;

import java.util.*;

/** 八字与《三命通会》的补录规则。只追加展示，不参与评分与摘要。 */
public final class SupplementRules {
    public static final SupplementRules NONE = new SupplementRules(List.of());

    public record Item(String id, String module, String category, Set<String> topics, String gender, boolean needsHour,
                       JsonNode when, Report.Conclusion conclusion) {}

    private final List<Item> items;

    private SupplementRules(List<Item> items) { this.items = items; }

    public static SupplementRules load(String file) {
        List<Item> out = new ArrayList<>();
        for (JsonNode r : ContentCatalog.INSTANCE.file(file)) {
            String id = r.path("id").asText();
            try { ConditionEvaluator.validate(r.get("when"), id); }
            catch (IllegalArgumentException e) { throw new RuleLoadException(id + ": " + e.getMessage()); }
            Set<String> topics = Set.copyOf(ContentCatalog.list(r.path("topics")));
            for (String t : topics) Topic.valueOf(t);
            String module = r.path("module").asText(null), category = r.path("category").asText(null);
            Report.Conclusion c = new Report.Conclusion(id, r.path("title").asText(), r.path("text").asText(),
                    r.path("polarity").asText(), r.path("level").asText(null), List.of(), "ANY", ContentCatalog.citations(r),
                    r.path("plainText").asText(null), category, null, module, null, null, null);
            out.add(new Item(id, module, category, topics, r.path("gender").asText("ANY"), r.path("requiresHourPillar").asBoolean(), r.get("when"), c));
        }
        return new SupplementRules(List.copyOf(out));
    }

    public List<Item> items() { return items; }

    /** topic 为空时不限专题。 */
    public List<Report.Conclusion> match(String category, Topic topic, Gender gender, ChartFeatures f) {
        if (items.isEmpty()) return List.of();
        boolean hasHour = Boolean.TRUE.equals(f.get("hasHourPillar"));
        List<Report.Conclusion> out = new ArrayList<>();
        for (Item i : items) {
            if (category != null && !category.equals(i.category())) continue;
            if (topic != null && !i.topics().contains(topic.name())) continue;
            if (!i.gender().equals("ANY") && !i.gender().equals(gender.name())) continue;
            if (i.needsHour() && !hasHour) continue;
            if (ConditionEvaluator.eval(i.when(), f, new ArrayList<>())) out.add(i.conclusion());
        }
        return out;
    }

    public static List<Report.Conclusion> plus(List<Report.Conclusion> a, List<Report.Conclusion> b) {
        if (b.isEmpty()) return a;
        List<Report.Conclusion> o = new ArrayList<>(a);
        o.addAll(b);
        return o;
    }
}

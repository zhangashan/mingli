package com.foresight.engine.ziwei;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.dto.Citation;
import com.foresight.exception.RuleLoadException;
import com.foresight.output.SourceAnonymizer;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;

/**
 * 紫微斗数模块化规则库加载器。
 * 从 classpath:rules/ziwei/index.json 按序加载所有规则文件，便于后续 batch2a / batch2b 直接增量合入。
 */
@Component
public class ZiweiRuleSet {
    public static final String DIR = "rules/ziwei/";

    public record ZiweiRule(
            String id,
            String name,
            List<String> topics,
            String category,
            String ruleType,
            String gender,
            int priority,
            boolean modern,
            JsonNode when,
            String title,
            String text,
            String polarity,
            int score,
            List<String> tags,
            String section,
            List<Citation> citations,
            List<String> contentCategories
    ) {}

    private final String version;
    private final List<String> files;
    private final List<ZiweiRule> rules;

    public ZiweiRuleSet() {
        ObjectMapper om = new ObjectMapper();
        JsonNode idx = read(om, "index.json");
        this.version = idx.path("ruleSetVersion").asText("0.1.0");
        List<String> fs = new ArrayList<>();
        idx.path("files").forEach(n -> fs.add(n.asText()));
        this.files = List.copyOf(fs);

        List<ZiweiRule> loaded = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        String titleMask = SourceAnonymizer.INSTANCE.titleMask();

        for (String f : this.files) {
            JsonNode doc = read(om, f);
            for (JsonNode r : doc.path("rules")) {
                String id = r.path("id").asText();
                if (id.isBlank()) throw new RuleLoadException("紫微规则缺少 id: " + f);
                if (!seen.add(id)) throw new RuleLoadException("紫微规则 id 重复: " + id);
                if ("lookup".equalsIgnoreCase(r.path("ruleType").asText())) continue;

                boolean modern = r.path("modern").asBoolean(false);
                JsonNode then = r.path("then");
                List<Citation> cites = new ArrayList<>();
                if (modern) {
                    cites.add(new Citation(titleMask, null, null, null, null, null));
                } else {
                    for (JsonNode c : r.path("citations")) {
                        String book = textOrNull(c, "book");
                        if (book == null) continue;
                        cites.add(new Citation(
                                book,
                                textOrNull(c, "chapter"),
                                intOrNull(c, "lineStart"),
                                intOrNull(c, "lineEnd"),
                                textOrNull(c, "quote"),
                                null
                        ));
                    }
                }
                loaded.add(new ZiweiRule(
                        id,
                        r.path("name").asText(id),
                        strList(r.path("topics")),
                        r.path("category").asText(""),
                        r.path("ruleType").asText("composite"),
                        r.path("gender").asText("ANY"),
                        r.path("priority").asInt(50),
                        modern,
                        r.path("when"),
                        then.path("title").asText(r.path("name").asText(id)),
                        then.path("textTemplate").asText(""),
                        then.path("polarity").asText("NEUTRAL"),
                        then.path("score").asInt(0),
                        strList(then.path("tags")),
                        then.path("section").asText("other"),
                        List.copyOf(cites),
                        strList(r.path("contentCategories"))
                ));
            }
        }
        this.rules = List.copyOf(loaded);
    }

    public String version() { return version; }
    public List<String> files() { return files; }
    public List<ZiweiRule> rules() { return rules; }

    private static JsonNode read(ObjectMapper om, String file) {
        try (InputStream in = ZiweiRuleSet.class.getClassLoader().getResourceAsStream(DIR + file)) {
            if (in == null) throw new RuleLoadException("紫微规则文件不存在: " + DIR + file);
            return om.readTree(in);
        } catch (IOException e) {
            throw new RuleLoadException("无法读取紫微规则文件 " + file + ": " + e.getMessage());
        }
    }

    private static List<String> strList(JsonNode arr) {
        List<String> o = new ArrayList<>();
        if (arr != null && arr.isArray()) arr.forEach(n -> o.add(n.asText()));
        return List.copyOf(o);
    }

    private static String textOrNull(JsonNode n, String k) {
        JsonNode v = n.get(k);
        if (v == null || v.isNull()) return null;
        String s = v.asText().trim();
        return s.isEmpty() ? null : s;
    }

    private static Integer intOrNull(JsonNode n, String k) {
        JsonNode v = n.get(k);
        return (v == null || v.isNull() || !v.isNumber()) ? null : v.asInt();
    }
}

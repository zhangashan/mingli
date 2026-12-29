package com.foresight.output;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.dto.Citation;
import com.foresight.exception.RuleLoadException;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;

/**
 * 受内容显示控制的条目登记表（rules/content/）。既有规则在 categories.json 中标注类别，
 * 重新收录的旧说放在各模块的补充文件里。
 */
public final class ContentCatalog {
    public static final String DIR = "rules/content/";
    public static final String SECTION = "supplement";
    public static final String SECTION_TITLE = "旧说补录";
    static final List<String> FILES = List.of("bazi", "sanming", "qiongtong", "meihua", "liuyao", "xiaoliuren", "hepan");
    public static final ContentCatalog INSTANCE = new ContentCatalog();

    public record Category(String key, String label, String description) {}
    public record Entry(String id, String module, Set<String> categories) {}
    record Term(String term, String module, Set<String> categories, boolean inline) {}
    record Phrase(String text, Set<String> categories) {}

    private final ObjectMapper om = new ObjectMapper();
    private final Map<String, Category> categories = new LinkedHashMap<>();
    private final Map<String, String> modules = new LinkedHashMap<>();
    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private final Map<String, JsonNode> files = new HashMap<>();
    final Map<String, Set<String>> xlrTopics = new LinkedHashMap<>();
    final Map<Integer, Set<String>> xlrLines = new HashMap<>();
    final List<Phrase> xlrNotes = new ArrayList<>();
    final Map<String, List<String>> ceziTopics = new HashMap<>();
    final Map<String, Set<String>> xlrTitles = new HashMap<>();
    final List<Term> terms = new ArrayList<>();

    private JsonNode read(String name) {
        try (InputStream in = ContentCatalog.class.getClassLoader().getResourceAsStream(DIR + name + ".json")) {
            if (in == null) throw new RuleLoadException("内容控制文件不存在 " + name);
            return om.readTree(in);
        } catch (IOException e) {
            throw new RuleLoadException("内容控制文件无法读取 " + name + ": " + e.getMessage());
        }
    }

    public static List<String> list(JsonNode n) {
        List<String> o = new ArrayList<>();
        n.forEach(x -> o.add(x.asText()));
        return List.copyOf(o);
    }

    private Set<String> cats(String id, JsonNode n) {
        Set<String> s = new LinkedHashSet<>(list(n));
        if (s.isEmpty()) throw new RuleLoadException(id + " 未标注内容类别");
        for (String c : s) if (!categories.containsKey(c)) throw new RuleLoadException(id + " 内容类别未知 " + c);
        return Collections.unmodifiableSet(s);
    }

    private void add(String id, String module, Set<String> c) {
        if (!modules.containsKey(module)) throw new RuleLoadException(id + " 模块未知 " + module);
        if (entries.put(id, new Entry(id, module, c)) != null) throw new RuleLoadException("内容条目重复 " + id);
    }

    private void supplement(String module, JsonNode r) {
        String id = r.path("id").asText();
        Set<String> c = cats(id, r.path("contentCategories"));
        add(id, module, c);
        if (module.equals("xiaoliuren")) xlrTitles.put(r.path("title").asText(), c);
    }

    private ContentCatalog() {
        JsonNode cfg = read("categories");
        for (JsonNode c : cfg.path("categories"))
            categories.put(c.get("key").asText(), new Category(c.get("key").asText(), c.get("label").asText(), c.get("description").asText()));
        cfg.path("modules").properties().forEach(e -> modules.put(e.getKey(), e.getValue().asText()));
        cfg.path("rules").properties().forEach(e -> add(e.getKey(), e.getValue().path("module").asText(),
                cats(e.getKey(), e.getValue().path("contentCategories"))));
        cfg.path("xlrTopics").properties().forEach(e -> {
            Set<String> c = cats(e.getKey(), e.getValue());
            xlrTopics.put(e.getKey(), c);
            add("xlr:" + e.getKey(), "xiaoliuren", c);
        });
        cfg.path("ceziTopics").properties().forEach(e -> ceziTopics.put(e.getKey(), list(e.getValue())));
        for (JsonNode r : cfg.path("xlrRules")) {
            Set<String> c = cats(r.path("path").asText(), r.path("contentCategories"));
            xlrLines.put(r.path("line").asInt(), c);
            add("xlr:" + r.path("path").asText(), "xiaoliuren", c);
        }
        for (JsonNode r : cfg.path("xlrNotes")) xlrNotes.add(new Phrase(r.path("contains").asText(), cats("note", r.path("contentCategories"))));
        for (JsonNode r : cfg.path("terms")) {
            Term t = new Term(r.path("term").asText(), r.path("module").asText(), cats(r.path("term").asText(), r.path("contentCategories")), r.path("inline").asBoolean());
            terms.add(t);
            add("term:" + t.term(), t.module(), t.categories());
        }
        for (String f : FILES) {
            JsonNode n = read(f);
            files.put(f, n);
            n.forEach(r -> supplement(f, r));
        }
        JsonNode cezi = read("cezi");
        files.put("cezi", cezi);
        cezi.path("extra").forEach(r -> supplement("cezi", r));
    }

    public JsonNode file(String module) { return files.get(module); }
    public Collection<Category> categories() { return Collections.unmodifiableCollection(categories.values()); }
    public Category category(String key) { return key == null ? null : categories.get(key); }
    public Map<String, String> modules() { return Collections.unmodifiableMap(modules); }
    public Collection<Entry> entries() { return Collections.unmodifiableCollection(entries.values()); }
    public Entry entry(String id) { return entries.get(id); }
    public Set<String> xlrTopic(String topic) { return topic == null ? Set.of() : xlrTopics.getOrDefault(topic, Set.of()); }

    /** 某类别在各模块的条目数。 */
    public Map<String, Integer> counts(String category) {
        Map<String, Integer> o = new LinkedHashMap<>();
        for (String m : modules.keySet()) {
            int n = (int) entries.values().stream().filter(e -> e.module().equals(m) && e.categories().contains(category)).count();
            if (n > 0) o.put(m, n);
        }
        return o;
    }

    /** 补充规则的对外引文。现代来源只保留匿名出处，不带原文。 */
    public static List<Citation> citations(JsonNode r) {
        if (r.path("modern").asBoolean(false))
            return List.of(new Citation(SourceAnonymizer.INSTANCE.titleMask(), "现代批注", null, null, null, null));
        List<Citation> o = new ArrayList<>();
        for (JsonNode c : r.path("citations"))
            o.add(new Citation(c.path("book").asText(), c.path("chapter").asText(null), c.path("lineStart").asInt(), c.path("lineEnd").asInt(),
                    c.path("quote").asText(), null, c.path("source").asText(c.path("file").asText(null)), c.path("volume").asText(null)));
        return List.copyOf(o);
    }
}

package com.foresight.output;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.foresight.dto.Citation;
import com.foresight.exception.RuleLoadException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 全站内容红线（rules/redline.json）。各规则库在校验通过后调用：登记在 withheld 中或命中红线词的条目不进入对外规则集，
 * 源文件不改。不可省略的固定内容命中时拒绝加载。
 */
public final class ContentRedline {
    public static final String CONFIG = "rules/redline.json";
    private static final Logger log = LoggerFactory.getLogger(ContentRedline.class);
    private static final Map<String, ContentRedline> MODULES = new LinkedHashMap<>();
    private static final List<String> IGNORE = new ArrayList<>();

    static {
        try (InputStream in = ContentRedline.class.getClassLoader().getResourceAsStream(CONFIG)) {
            if (in == null) throw new RuleLoadException("内容红线配置不存在 " + CONFIG);
            JsonNode c = new ObjectMapper().readTree(in);
            c.path("ignore").forEach(x -> IGNORE.add(x.asText()));
            c.path("modules").properties().forEach(e -> MODULES.put(e.getKey(), new ContentRedline(e.getKey(), c.path("categories"), e.getValue())));
        } catch (IOException e) {
            throw new RuleLoadException("内容红线配置无法读取: " + e.getMessage());
        }
    }

    public static ContentRedline of(String module) {
        ContentRedline r = MODULES.get(module);
        if (r == null) throw new RuleLoadException("内容红线配置缺少模块 " + module);
        return r;
    }
    public static Set<String> modules() { return Collections.unmodifiableSet(MODULES.keySet()); }

    private final String module;
    private final Map<String, Pattern> patterns = new LinkedHashMap<>();
    private final Map<String, String> registered = new LinkedHashMap<>(), exempt = new LinkedHashMap<>();
    /** 最近一次加载实际隐藏的条目：id → 原因。 */
    private final Map<String, String> hidden = new ConcurrentHashMap<>();

    private ContentRedline(String module, JsonNode categories, JsonNode m) {
        this.module = module;
        for (JsonNode c : categories) {
            List<String> ps = new ArrayList<>();
            c.path("patterns").forEach(p -> ps.add("(?:" + p.asText() + ")"));
            m.path("extra").path(c.path("key").asText()).forEach(p -> ps.add("(?:" + p.asText() + ")"));
            patterns.put(c.path("label").asText(), Pattern.compile(String.join("|", ps)));
        }
        if (patterns.isEmpty()) throw new RuleLoadException("内容红线配置为空");
        m.path("withheld").properties().forEach(e -> registered.put(e.getKey(), e.getValue().asText()));
        m.path("exempt").properties().forEach(e -> exempt.put(e.getKey(), e.getValue().asText()));
    }

    public Map<String, String> registered() { return Collections.unmodifiableMap(registered); }
    public Map<String, String> hidden() { return new TreeMap<>(hidden); }

    /** 命中时返回「类别：词」，否则 null。 */
    public String find(String s) {
        if (s == null || s.isEmpty()) return null;
        for (String i : IGNORE) if (s.contains(i)) s = s.replace(i, "");
        for (var e : patterns.entrySet()) {
            Matcher m = e.getValue().matcher(s);
            if (m.find()) return e.getKey() + "：" + m.group();
        }
        return null;
    }

    public String find(Collection<String> ss) {
        if (ss != null) for (String s : ss) { String h = find(s); if (h != null) return h; }
        return null;
    }

    public static List<String> texts(List<Citation> cs, String... more) {
        List<String> out = new ArrayList<>(Arrays.asList(more));
        if (cs != null) for (Citation c : cs) { out.add(c.quote()); out.add(c.chapter()); out.add(c.note()); }
        return out;
    }

    /** 该条目是否不输出。 */
    public boolean withhold(String id, Collection<String> texts) {
        String why = registered.get(id);
        if (why == null && !exempt.containsKey(id)) {
            why = find(texts);
            if (why != null) log.warn("content_redline_unregistered module={} id={} hit={}", module, id, why);
        }
        if (why == null) return false;
        hidden.put(id, why);
        return true;
    }

    public boolean withhold(String id, String... texts) { return withhold(id, Arrays.asList(texts)); }

    /** 不可省略的固定内容。 */
    public void require(String id, Collection<String> texts) {
        if (exempt.containsKey(id)) return;
        String h = find(texts);
        if (h != null) throw new RuleLoadException("内容红线 " + module + " " + id + " 命中 " + h);
    }

    public void require(String id, String... texts) { require(id, Arrays.asList(texts)); }

    /** 去掉列表中命中的词条。 */
    public List<String> filter(String id, List<String> items) {
        if (items == null) return null;
        List<String> out = new ArrayList<>();
        for (String s : items) {
            String h = find(s);
            if (h == null) out.add(s); else hidden.put(id + "#" + s, h);
        }
        return out.size() == items.size() ? items : List.copyOf(out);
    }

    /** 从顿号列举中删去命中的词条；删后仍命中则拒绝加载。 */
    public String strip(String id, String s) {
        if (s == null || find(s) == null) return s;
        String out = s;
        Matcher m = Pattern.compile("[^、：:，。；]+").matcher(s);
        while (m.find()) {
            String w = m.group(), h = find(w);
            if (h == null) continue;
            hidden.put(id + "#" + w, h);
            out = out.replace("、" + w, "").replace(w + "、", "");
        }
        require(id, out);
        return out;
    }

    public List<Citation> strip(String id, List<Citation> cs) {
        return cs.stream().map(c -> find(c.quote()) == null ? c
                : new Citation(c.book(), c.chapter(), c.lineStart(), c.lineEnd(), strip(id, c.quote()), c.note(), c.source(), c.volume())).toList();
    }

    /** 原地清理速查数据：删去数组中命中的字符串，其余字段不得命中。 */
    public JsonNode clean(String id, JsonNode n) {
        if (n instanceof ArrayNode a) {
            for (int i = a.size() - 1; i >= 0; i--) {
                JsonNode x = a.get(i);
                if (x.isTextual()) {
                    String h = find(x.asText());
                    if (h != null) { hidden.put(id + "#" + x.asText(), h); a.remove(i); }
                } else clean(id, x);
            }
        } else if (n instanceof ObjectNode o) {
            for (var e : o.properties()) {
                if (e.getValue().isTextual()) require(id + "." + e.getKey(), e.getValue().asText());
                else clean(id, e.getValue());
            }
            if (o.has("industryCount") && o.path("industries").isArray()) o.put("industryCount", o.get("industries").size());
        }
        return n;
    }
}

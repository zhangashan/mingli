package com.foresight.engine.xiaoliuren;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.dto.XiaoLiuRen.Cite;
import com.foresight.dto.XiaoLiuRen.Conclusion;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Rule library extracted from 《小六壬马前课》. */
@Component
public class XlrRules {
    public static final List<String> PALACES = List.of("大安", "留连", "速喜", "赤口", "小吉", "空亡");
    public static final List<String> BRANCHES = List.of("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥");
    public static final List<String> RELATIVES = List.of("自身", "父母", "兄弟", "子孙", "妻财", "官鬼");
    public static final List<String> GODS = List.of("青龙", "朱雀", "勾陈", "腾蛇", "白虎", "玄武");
    public static final List<String> STARS = List.of("木星", "火星", "土星", "金星", "水星", "天空");

    private final JsonNode root;
    private final Map<String, JsonNode> topics = new LinkedHashMap<>();
    private final String strokes;

    public XlrRules() {
        try {
            root = new ObjectMapper().readTree(read("xiaoliuren-rules.json"));
            strokes = read("strokes.txt").trim();
            List<String> excerpts = read("source-excerpts.txt").lines().toList();
            verify(root, excerpts);
        } catch (IOException e) {
            throw new IllegalStateException("小六壬规则库加载失败", e);
        }
        root.get("topics").forEach(t -> topics.put(t.get("id").asText(), t));
        for (int i = 0; i < 6; i++) {
            if (!PALACES.get(i).equals(palace(i).get("name").asText())) throw new IllegalStateException("六宫顺序错误");
        }
        for (String b : BRANCHES) {
            JsonNode row = root.get("relativeTable").get(b);
            if (row == null || row.size() != 6) throw new IllegalStateException("六亲排列表缺失：" + b);
        }
    }

    private static String read(String name) throws IOException {
        try (InputStream in = XlrRules.class.getResourceAsStream("/rules/xiaoliuren/" + name)) {
            if (in == null) throw new IOException("missing " + name);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void verify(JsonNode n, List<String> excerpts) {
        if (n.isObject()) {
            if (n.has("quote") && n.has("lineStart")) {
                int line = n.get("lineStart").asInt();
                if (line < 1 || line > excerpts.size() || !excerpts.get(line - 1).equals(n.get("quote").asText()))
                    throw new IllegalStateException("小六壬引文与原文不符：" + n.get("quote").asText());
                return;
            }
            if (n.has("plainText") && n.get("plainText").asText().isBlank())
                throw new IllegalStateException("小六壬规则缺少白话解读：" + n.get("text").asText());
        }
        n.forEach(c -> verify(c, excerpts));
    }

    public JsonNode root() { return root; }
    public JsonNode at(String path) { return root.at(path); }
    public JsonNode palace(int i) { return root.get("palaces").get(i); }
    public JsonNode branch(int i) { return root.get("branches").get(i); }
    public JsonNode relative(String r) { return root.get("relatives").get(r); }
    public JsonNode god(String g) { return root.get("gods").get(g); }
    public JsonNode star(String s) { return root.get("stars").get(s); }
    public JsonNode topic(String id) { return topics.get(id); }
    public Collection<JsonNode> topics() { return topics.values(); }
    public String version() { return root.get("version").asText(); }

    public String relativeOf(int self, int other) {
        return root.get("relativeTable").get(BRANCHES.get(self)).get(BRANCHES.get(other)).asText();
    }

    public int strokesOf(char c) {
        if (c < 0x4E00 || c > 0x9FFF) return 0;
        return strokes.charAt(c - 0x4E00) - 48;
    }

    public static Cite cite(JsonNode c) {
        return new Cite(c.get("book").asText(), c.get("chapter").asText(), c.get("source").asText(),
                c.get("lineStart").asInt(), c.get("lineEnd").asInt(), c.get("quote").asText(),
                c.path("note").isTextual() ? c.get("note").asText() : null);
    }

    public static Conclusion conclusion(String title, JsonNode e, String... tags) {
        return new Conclusion(title, e.get("text").asText(), e.get("plainText").asText(), e.get("polarity").asText(),
                List.of(tags), List.of(cite(e.get("citation"))));
    }

    /** A conclusion whose plain reading is computed for this chart, still grounded on a verbatim rule. */
    public static Conclusion derived(String title, JsonNode e, String plain, String polarity, String... tags) {
        return new Conclusion(title, e.get("text").asText(), plain, polarity, List.of(tags), List.of(cite(e.get("citation"))));
    }
}

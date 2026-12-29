package com.foresight;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.*;
import java.util.*;

/** 独立于输出层的检查：现代来源不得带引文，对外文案与现代原文不得有连续 12 个汉字重合。 */
public final class ModernOverlap {
    public static final Path RULES = Path.of("src/main/resources/rules");
    public static final int N = 12;
    public static final String BOOK = "不知名著作";

    private final String corpus;
    private final Map<String, String> grams = new HashMap<>();
    private final Set<String> seen = new HashSet<>();
    public final List<String> leaks = new ArrayList<>();
    public final Set<String> classicBooks = new HashSet<>();
    public int modern, classic;

    public ModernOverlap(String module) { corpus = corpus(module); }

    static List<Path> files(String dir) {
        try (var s = Files.walk(RULES.resolve(dir))) { return s.filter(Files::isRegularFile).toList(); }
        catch (IOException e) { throw new UncheckedIOException(e); }
    }

    static String read(Path p) {
        try { return Files.readString(p); } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    public static String corpus(String module) {
        try {
            JsonNode c = new ObjectMapper().readTree(RULES.resolve("anonymize.json").toFile());
            Set<Path> fs = new LinkedHashSet<>();
            if (module.equals("xiaoliuren")) fs.add(RULES.resolve("xiaoliuren/source-excerpts.txt"));
            for (JsonNode t : c.get("titles")) {
                String m = t.path("module").asText("liuyao");
                if (!m.equals(module)) continue;
                if (m.equals("meihua")) fs.add(RULES.resolve("meihua/sources/" + t.get("title").asText() + ".txt"));
                for (JsonNode f : t.path("files")) fs.add(RULES.resolve("liuyao/sources/" + f.asText()));
            }
            StringBuilder b = new StringBuilder();
            for (Path p : fs) b.append(han(read(p))).append('|');
            return b.toString();
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    public static String han(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 0x3400 && c <= 0x9fff) || (c >= 0xf900 && c <= 0xfaff)) b.append(c);
        }
        return b.toString();
    }

    public void text(String s) {
        if (s == null || !seen.add(s)) return;
        String h = han(s);
        for (int i = 0; i + N <= h.length(); i++) grams.putIfAbsent(h.substring(i, i + N), s);
    }

    public JsonNode scan(JsonNode n) {
        if (n.isArray()) { n.forEach(this::scan); return n; }
        if (n.isTextual()) { text(n.asText()); return n; }
        if (!n.isObject()) return n;
        String q = n.has("quote") ? "quote" : n.has("sourceQuote") ? "sourceQuote" : null;
        if (q != null) {
            String src = n.path("book").asText("") + n.path("source").asText("") + n.path("sourceFile").asText("");
            boolean empty = n.path(q).asText("").isBlank();
            String rid = n.path("ruleId").asText("");
            boolean classicItem = rid.isEmpty() ? !src.contains(BOOK) && !q.equals("sourceQuote") : rid.startsWith("LY-B3D") || (rid.startsWith("SUP-") && !src.contains(BOOK));
            if (classicItem) {
                classic++;
                classicBooks.add(n.path("book").asText(""));
                if (empty) leaks.add("古籍引文缺失 " + n);
                n.properties().forEach(e -> { if (e.getValue().isContainerNode()) scan(e.getValue()); });
                return n;
            }
            modern++;
            if (!empty) leaks.add("现代引文外泄 " + n);
        }
        n.properties().forEach(e -> { if (!e.getKey().equals("question")) scan(e.getValue()); });
        return n;
    }

    public List<String> overlaps() {
        Map<String, String> hit = new LinkedHashMap<>();
        for (int i = 0; i + N <= corpus.length(); i++) {
            String g = corpus.substring(i, i + N);
            String s = grams.get(g);
            if (s != null) hit.putIfAbsent(s, g + " ← " + s);
        }
        return List.copyOf(hit.values());
    }
}

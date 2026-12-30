package com.foresight.service;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.admin.ContentSwitchService;
import com.foresight.exception.ApiException;
import com.foresight.output.ContentCatalog;
import com.foresight.security.Caller;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;

/** 古籍导读静态页的带类别「旧说摘录」。页面路径只用作内存索引，不参与文件读取。 */
@Service
public class SeoExcerptService {
    private static final Logger log = LoggerFactory.getLogger(SeoExcerptService.class);
    public static final int MAX_PAGE_LENGTH = 200;
    private static final int MAX_FILE_BYTES = 5 * 1024 * 1024;
    private static final Pattern PATH = Pattern.compile("/books/[A-Za-z0-9][A-Za-z0-9_-]*(?:/[A-Za-z0-9][A-Za-z0-9_-]*)*/?");
    private static final Pattern ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_.:-]{0,99}");

    public record Excerpt(String id, String title, String text, List<String> categories, String source) {}
    public record Result(String page, boolean loggedIn, List<Excerpt> excerpts) {}

    private final ContentSwitchService content;
    private final Resource resource;
    private final ObjectMapper om = new ObjectMapper().enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private volatile Map<String, List<Excerpt>> cached;

    @Autowired
    public SeoExcerptService(ContentSwitchService content,
                             @Value("${app.seo.excerpts-location:classpath:seo/excerpts.json}") String location) {
        this(content, new DefaultResourceLoader(SeoExcerptService.class.getClassLoader()).getResource(location));
    }

    public SeoExcerptService(ContentSwitchService content, Resource resource) {
        this.content = content;
        this.resource = resource;
    }

    /** 规范化为 /books/.../ 形式（小写、首尾带斜杠）。非法路径抛 400。 */
    public static String normalizePage(String raw) {
        if (raw == null || raw.isEmpty() || raw.length() > MAX_PAGE_LENGTH) throw invalid();
        for (int i = 0; i < raw.length(); i++) if (Character.isISOControl(raw.charAt(i))) throw invalid();
        String p = raw.strip();
        if (p.length() >= 11 && p.substring(p.length() - 11).equalsIgnoreCase("/index.html")) p = p.substring(0, p.length() - "index.html".length());
        if (p.contains("//") || !PATH.matcher(p).matches()) throw invalid();
        p = p.toLowerCase(Locale.ROOT);
        if (!p.startsWith("/books/")) throw invalid();
        if (!p.endsWith("/")) p = p + "/";
        if (p.split("/").length - 1 > 5) throw invalid();
        if (p.length() > MAX_PAGE_LENGTH || p.equals("/books/")) throw invalid();
        return p;
    }

    private static ApiException invalid() {
        return ApiException.invalid("page", "page 须为古籍导读页路径，例如 /books/yuanhaiziping/");
    }

    public Result visible(String rawPage, Caller caller) {
        String page = normalizePage(rawPage);
        if (caller == null || !caller.isUser()) return new Result(page, false, List.of());
        List<Excerpt> all = data().getOrDefault(page, List.of());
        if (all.isEmpty()) return new Result(page, true, List.of());
        var filter = content.filter(caller);
        List<Excerpt> out = all.stream().filter(e -> !e.categories().isEmpty() && !filter.hides(e.categories())).toList();
        return new Result(page, true, out);
    }

    private Map<String, List<Excerpt>> data() {
        Map<String, List<Excerpt>> c = cached;
        if (c != null) return c;
        synchronized (this) {
            if (cached != null) return cached;
            try {
                if (!resource.exists()) return Map.of();
                byte[] bytes;
                try (InputStream in = resource.getInputStream()) {
                    bytes = in.readNBytes(MAX_FILE_BYTES + 1);
                }
                if (bytes.length > MAX_FILE_BYTES) throw new IOException("摘录文件过大");
                String s = new String(bytes, StandardCharsets.UTF_8);
                if (s.startsWith("\uFEFF")) s = s.substring(1);
                JsonNode root = om.readTree(s);
                JsonNode pages = root == null || !root.isObject() ? null : root.get("pages");
                if (pages == null || !pages.isArray()) throw new IOException("缺少 pages 数组");
                JsonNode version = root.get("version");
                if (version == null || !version.isInt() || version.asInt() != 1) throw new IOException("不支持的摘录文件版本");
                List<Pending> list = new ArrayList<>();
                Map<String, List<Excerpt>> map = new HashMap<>();
                Set<String> ids = new HashSet<>();
                int skipped = 0;
                for (JsonNode pg : pages) {
                    String pgPath;
                    JsonNode entries = pg.get("excerpts");
                    try {
                        pgPath = normalizePage(text(pg, "page", true));
                        if (entries == null || !entries.isArray()) throw new IllegalArgumentException("excerpts");
                    } catch (ApiException | IllegalArgumentException ex) {
                        skipped++;
                        continue;
                    }
                    String book = pg.path("book").isTextual() ? pg.path("book").asText() : "";
                    for (JsonNode n : entries) list.add(new Pending(pgPath, book, n));
                }
                for (Pending pending : list) {
                    JsonNode n = pending.node();
                    // 不带类别的公开摘录仍由静态页输出，本接口不返回。
                    JsonNode cats = n == null ? null : n.get("categories");
                    if (cats != null && cats.isArray() && cats.isEmpty()) continue;
                    try {
                        String page = pending.page();
                        String id = text(n, "id", true);
                        if (!ID.matcher(id).matches() || !ids.add(id)) throw new IllegalArgumentException("id");
                        if (cats == null || !cats.isArray()) throw new IllegalArgumentException("categories");
                        LinkedHashSet<String> categories = new LinkedHashSet<>();
                        for (JsonNode cat : cats) {
                            if (!cat.isTextual()) throw new IllegalArgumentException("category");
                            String key = cat.asText().strip().toUpperCase(Locale.ROOT);
                            if (ContentCatalog.INSTANCE.category(key) == null) throw new IllegalArgumentException("category");
                            categories.add(key);
                        }
                        // 摘录 id 对应内容控制登记表时，同时遵守该条目登记的类别。
                        ContentCatalog.Entry entry = ContentCatalog.INSTANCE.entry(id);
                        if (entry != null) categories.addAll(entry.categories());
                        String source = text(n, "source", false);
                        if (source.isEmpty() && !pending.book().isBlank()) source = "《" + pending.book() + "》";
                        Excerpt e = new Excerpt(id, text(n, "title", true), text(n, "text", true),
                                List.copyOf(categories), source);
                        map.computeIfAbsent(page, k -> new ArrayList<>()).add(e);
                    } catch (ApiException | IllegalArgumentException ex) {
                        skipped++;
                    }
                }
                if (skipped > 0) log.warn("古籍导读摘录文件中有 {} 条数据无效，已忽略", skipped);
                Map<String, List<Excerpt>> frozen = new HashMap<>();
                map.forEach((k, v) -> frozen.put(k, List.copyOf(v)));
                cached = Map.copyOf(frozen);
                return cached;
            } catch (java.io.FileNotFoundException e) {
                return Map.of();
            } catch (IOException | RuntimeException e) {
                log.warn("古籍导读摘录文件无法读取，本次返回空列表：{}", e.getClass().getSimpleName());
                return Map.of();
            }
        }
    }

    private record Pending(String page, String book, JsonNode node) {}

    private static String text(JsonNode n, String field, boolean required) {
        JsonNode v = n == null ? null : n.get(field);
        if (v == null || v.isNull()) {
            if (required) throw new IllegalArgumentException(field);
            return "";
        }
        if (!v.isTextual() || (required && v.asText().isBlank())) throw new IllegalArgumentException(field);
        return v.asText();
    }
}


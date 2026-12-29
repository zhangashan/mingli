package com.foresight.output;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.exception.RuleLoadException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/**
 * 现代来源文案的对外改写表。内部规则、条件与引文回源校验保持原样，只在生成对外文案时按原文查表替换。
 * 表见 rules/modern-rewrite.json，键为内部原文 SHA-256 的前 32 位。
 */
public final class ModernRewrites {
    public static final String CONFIG = "rules/modern-rewrite.json";
    public static final ModernRewrites LIUYAO, MEIHUA, XIAOLIUREN;

    static {
        JsonNode c;
        try (InputStream in = ModernRewrites.class.getClassLoader().getResourceAsStream(CONFIG)) {
            if (in == null) throw new RuleLoadException("现代文案改写表不存在 " + CONFIG);
            c = new ObjectMapper().readTree(in);
        } catch (IOException e) {
            throw new RuleLoadException("现代文案改写表无法读取: " + e.getMessage());
        }
        LIUYAO = new ModernRewrites(c, "liuyao");
        MEIHUA = new ModernRewrites(c, "meihua");
        XIAOLIUREN = new ModernRewrites(c, "xiaoliuren");
    }

    private final Map<String, String> text = new HashMap<>();
    private final Map<String, String> embedded = new LinkedHashMap<>();

    private ModernRewrites(JsonNode c, String module) {
        if (!c.path("text").path(module).isObject()) throw new RuleLoadException("现代文案改写表缺少 " + module);
        c.path("text").path(module).properties().forEach(e -> {
            String v = e.getValue().asText();
            if (v.isBlank()) throw new RuleLoadException("现代文案改写为空 " + e.getKey());
            text.put(e.getKey(), v);
        });
        for (JsonNode e : c.path("embedded").path(module)) embedded.put(e.path("from").asText(), e.path("to").asText());
    }

    static String key(String s) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(h, 0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public int size() { return text.size(); }
    public Collection<String> values() { return Collections.unmodifiableCollection(text.values()); }

    /** 查表结果；未登记返回 null。 */
    public String find(String s) { return s == null || s.length() < 4 ? null : text.get(key(s)); }

    public String apply(String s) {
        if (s == null) return null;
        String hit = find(s);
        if (hit != null) return hit;
        for (var e : embedded.entrySet()) if (s.contains(e.getKey())) s = s.replace(e.getKey(), e.getValue());
        return s;
    }

    public List<String> apply(List<String> l) { return l == null ? null : l.stream().map(this::apply).toList(); }
}

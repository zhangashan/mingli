package com.foresight.engine.liuyao;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.*;
import java.util.regex.*;

/** 第三批原文：按【第N页】分页，或以行号定位。 */
final class PagedSource {
    private static final Pattern MARK = Pattern.compile("【第(\\d+)页】");
    private static final Pattern RANGE = Pattern.compile("(L?)(\\d{1,6})-(\\d{1,6})");

    record Loc(String text, boolean lines, int from, int to) {}

    private final Map<Integer, String> pages = new HashMap<>();
    private String[] lines;
    private final String raw;

    PagedSource(String raw) {
        this.raw = raw;
        Matcher m = MARK.matcher(raw);
        int prev = -1, start = 0;
        while (m.find()) {
            if (prev >= 0) add(prev, raw.substring(start, m.start()));
            prev = Integer.parseInt(m.group(1));
            start = m.end();
        }
        if (prev >= 0) add(prev, raw.substring(start));
    }

    private void add(int p, String s) { pages.merge(p, squeeze(s), String::concat); }

    static Loc loc(JsonNode n) {
        if (n == null) return null;
        if (n.isInt()) return n.asInt() > 0 ? new Loc(n.asText(), false, n.asInt(), n.asInt()) : null;
        if (!n.isTextual()) return null;
        Matcher m = RANGE.matcher(n.asText());
        if (!m.matches()) return null;
        int a = Integer.parseInt(m.group(2)), z = Integer.parseInt(m.group(3));
        return a >= 1 && a <= z ? new Loc(n.asText(), !m.group(1).isEmpty(), a, z) : null;
    }

    static String squeeze(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (!Character.isWhitespace(c) && !Character.isSpaceChar(c) && c != '\u0085') b.append(c);
        }
        return b.toString();
    }

    /** 忽略空白；「……」分段须均在所标范围内；古籍摘录中的 □ 可代一个无法确认的字。 */
    boolean contains(Loc l, String quote, boolean wildcard) {
        StringBuilder w = new StringBuilder();
        if (l.lines()) {
            if (lines == null) lines = raw.split("\\r?\\n", -1);
            if (l.to() > lines.length) return false;
            for (int i = l.from(); i <= l.to(); i++) w.append(squeeze(lines[i - 1]));
        } else {
            for (int i = l.from(); i <= l.to(); i++) {
                String p = pages.get(i);
                if (p == null) return false;
                w.append(p);
            }
        }
        String text = w.toString();
        int n = 0;
        for (String part : quote.split("……")) {
            String p = squeeze(part);
            if (p.isEmpty()) continue;
            n++;
            if (text.contains(p)) continue;
            if (!wildcard || p.indexOf('□') < 0 || p.replace("□", "").isEmpty()) return false;
            String re = String.join(".", Arrays.stream(p.split("□", -1)).map(Pattern::quote).toList());
            if (!Pattern.compile(re, Pattern.DOTALL).matcher(text).find()) return false;
        }
        return n > 0;
    }
}

package com.foresight.output;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.exception.RuleLoadException;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import java.util.regex.Pattern;

/** 全站共用的输出层匿名化：只改写对外文案，不触及内部数据与回源校验。名单见 rules/anonymize.json。 */
public final class SourceAnonymizer {
    public static final String CONFIG = "rules/anonymize.json";
    public static final SourceAnonymizer INSTANCE = load();

    private enum Kind { TITLE, ANNOTATED, PERSON, KEEP }
    private record Term(String text, Kind kind, String value, boolean keepChapter) {}
    private record Hit(int from, int to, Term term, String chapter) {}

    /** 一组按序执行的正则替换。 */
    public record Rules(List<Pattern> patterns, List<String> replacements) {
        public static Rules of(JsonNode arr) {
            List<Pattern> p = new ArrayList<>();
            List<String> r = new ArrayList<>();
            for (JsonNode n : arr) {
                p.add(Pattern.compile(n.path("pattern").asText()));
                r.add(n.path("replace").asText());
            }
            return new Rules(List.copyOf(p), List.copyOf(r));
        }
        public String apply(String s) {
            for (int i = 0; i < patterns.size(); i++) s = patterns.get(i).matcher(s).replaceAll(replacements.get(i));
            return s;
        }
    }

    private final JsonNode config;
    private final String titleMask, personMask, annotation, annotationFormat, bookFormat;
    private final List<String> labels;
    private final Set<String> keptTitles = new HashSet<>(), quotedOnly = new HashSet<>();
    private final Map<Character, List<Term>> index = new HashMap<>();
    private final Map<String, String> sourceAliases = new HashMap<>(), sourceByBook = new HashMap<>();
    private final Rules siteRules;

    private static SourceAnonymizer load() {
        try (InputStream in = SourceAnonymizer.class.getClassLoader().getResourceAsStream(CONFIG)) {
            if (in == null) throw new RuleLoadException("匿名化名单不存在 " + CONFIG);
            return new SourceAnonymizer(new ObjectMapper().readTree(in));
        } catch (IOException | RuntimeException e) {
            if (e instanceof RuleLoadException r) throw r;
            throw new RuleLoadException("匿名化名单无法读取: " + e.getMessage());
        }
    }

    public static List<String> list(JsonNode n) {
        List<String> o = new ArrayList<>();
        n.forEach(x -> o.add(x.asText()));
        return o;
    }

    private void add(String s, Kind k, String value, boolean keepChapter) {
        if (s == null || s.isBlank()) throw new RuleLoadException("匿名化名单含空词");
        List<Term> b = index.computeIfAbsent(s.charAt(0), c -> new ArrayList<>());
        if (b.stream().anyMatch(t -> t.text().equals(s))) throw new RuleLoadException("匿名化名单重复 " + s);
        b.add(new Term(s, k, value, keepChapter));
    }

    private static String need(JsonNode c, String k) {
        String v = c.path(k).asText();
        if (v.isBlank()) throw new RuleLoadException("匿名化名单缺少 " + k);
        return v;
    }

    private SourceAnonymizer(JsonNode c) {
        config = c;
        titleMask = need(c, "titleMask");
        personMask = need(c, "personMask");
        annotation = personMask + need(c, "annotationSuffix");
        annotationFormat = need(c, "annotationFormat");
        bookFormat = need(c, "bookFormat");
        labels = list(c.path("personLabels"));
        if (labels.isEmpty()) throw new RuleLoadException("匿名化名单缺少 personLabels");
        keptTitles.addAll(list(c.path("keptTitles")));
        keptTitles.forEach(s -> add(s, Kind.KEEP, null, false));
        list(c.path("keptPersons")).forEach(s -> add(s, Kind.KEEP, null, false));
        for (JsonNode t : c.path("titles")) {
            boolean keep = t.path("keepChapter").asBoolean(false);
            list(t.path("keywords")).forEach(s -> add(s, Kind.TITLE, null, keep));
            quotedOnly.addAll(list(t.path("quotedOnly")));
        }
        for (JsonNode t : c.path("annotatedTitles")) {
            String classic = need(t, "classic");
            list(t.path("keywords")).forEach(s -> add(s, Kind.ANNOTATED, classic, false));
            list(t.path("annotatedForms")).forEach(s -> add(s, Kind.ANNOTATED, classic, false));
        }
        for (JsonNode p : c.path("persons")) {
            String n = p.path("name").asText();
            add(n, Kind.PERSON, n, false);
            list(p.path("aliases")).forEach(s -> add(s, Kind.PERSON, n, false));
        }
        index.values().forEach(b -> b.sort(Comparator.comparingInt((Term t) -> t.text().length()).reversed()));
        siteRules = Rules.of(c.path("siteRules"));
        c.path("sourceAliases").properties().forEach(e -> sourceAliases.put(e.getKey(), e.getValue().asText()));
        c.path("sourceByBook").properties().forEach(e -> sourceByBook.put(e.getKey(), e.getValue().asText()));
    }

    public JsonNode config() { return config; }
    public String titleMask() { return titleMask; }
    public String personMask() { return personMask; }

    private Term at(String s, int i, int end) {
        List<Term> b = index.get(s.charAt(i));
        if (b == null) return null;
        for (Term t : b) if (i + t.text().length() <= end && s.startsWith(t.text(), i)) return t;
        return null;
    }

    /** 书名号内第一个需要改写的词。 */
    private Term modern(String s, int from, int to) {
        String inner = s.substring(from, to).strip();
        if (keptTitles.contains(inner)) return null;
        if (quotedOnly.contains(inner)) return QUOTED;
        for (int i = from; i < to; ) {
            Term t = at(s, i, to);
            if (t == null) { i++; continue; }
            if (t.kind() != Kind.KEEP) return t;
            i += t.text().length();
        }
        return null;
    }

    private static final Term QUOTED = new Term("", Kind.TITLE, null, false);

    private List<Hit> hits(String s) {
        List<Hit> o = null;
        int n = s.length();
        for (int i = 0; i < n; ) {
            char ch = s.charAt(i);
            Term t = at(s, i, n);
            Hit h = null;
            int next = i + 1;
            if (t != null && t.kind() == Kind.ANNOTATED) {
                next = i + t.text().length();
                h = new Hit(i, next, t, null);
            } else if (ch == '《' || ch == '〈') {
                int end = s.indexOf(ch == '《' ? '》' : '〉', i + 1);
                Term m = null;
                if (ch == '《') {
                    int again = s.indexOf('《', i + 1);
                    if (end > i && end - i <= 80 && (again < 0 || again > end)) m = modern(s, i + 1, end);
                } else if (end > i && quotedOnly.contains(s.substring(i + 1, end))) m = QUOTED;
                if (m != null) {
                    String inner = s.substring(i + 1, end);
                    int dot = inner.indexOf('·');
                    boolean split = dot > 0 && inner.startsWith(m.text()) && dot == m.text().length();
                    String chapter = split ? inner.substring(dot) : null;
                    if (m.kind() == Kind.ANNOTATED && (split || inner.equals(m.text()))) h = new Hit(i, end + 1, m, chapter);
                    else h = new Hit(i + 1, end, QUOTED, m.keepChapter() ? chapter : null);
                    next = end + 1;
                }
            }
            if (h == null && t != null) {
                next = i + t.text().length();
                if (t.kind() != Kind.KEEP) h = new Hit(i, next, t, null);
            }
            if (h != null) {
                if (o == null) o = new ArrayList<>();
                o.add(h);
            }
            i = next;
        }
        return o == null ? List.of() : o;
    }

    private String format(String f, String classic, String chapter) {
        String c = chapter == null ? classic : classic + text(chapter);
        return f.replace("{classic}", c).replace("{annotation}", annotation);
    }

    /** 词表替换。同段出现多位人物时按首次出现顺序加（甲）（乙）…… */
    public String mask(String s) {
        if (s == null || s.isEmpty()) return s;
        List<Hit> hs = hits(s);
        if (hs.isEmpty()) return s;
        Map<String, Integer> order = new HashMap<>();
        for (Hit h : hs) if (h.term().kind() == Kind.PERSON) order.putIfAbsent(h.term().value(), order.size());
        StringBuilder b = new StringBuilder(s.length() + 16);
        int at = 0;
        for (Hit h : hs) {
            b.append(s, at, h.from());
            switch (h.term().kind()) {
                case TITLE -> { b.append(titleMask); if (h.chapter() != null) b.append(text(h.chapter())); }
                case ANNOTATED -> b.append(format(annotationFormat, h.term().value(), h.chapter()));
                default -> {
                    b.append(personMask);
                    if (order.size() > 1) {
                        int k = order.get(h.term().value());
                        b.append('（').append(k < labels.size() ? labels.get(k) : String.valueOf(k + 1)).append('）');
                    }
                }
            }
            at = h.to();
        }
        return b.append(s, at, s.length()).toString();
    }

    /** 通用对外文案（六爻另有专用规则，直接使用 mask）。 */
    public String text(String s) {
        if (s == null || s.length() < 2 || ascii(s)) return s;
        return mask(siteRules.apply(s));
    }

    private static boolean ascii(String s) {
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) > 127) return false;
        return true;
    }

    /** 出处书名字段：保留原有是否带书名号的写法；评注本改为原典书名并注明评注。 */
    public String book(String s) {
        if (s == null || s.isEmpty()) return s;
        boolean wrapped = s.length() > 2 && s.startsWith("《") && s.endsWith("》");
        String inner = wrapped ? s.substring(1, s.length() - 1) : s;
        Term t = at(inner, 0, inner.length());
        if (t != null && t.kind() == Kind.ANNOTATED && t.text().equals(inner)) return format(bookFormat, t.value(), null);
        return text(s);
    }

    /** 出处是否属于 titles 中登记的现代著作；古籍与评注本不算。 */
    public boolean isModern(String s) {
        if (s == null || s.isEmpty() || ascii(s)) return false;
        if (s.contains(titleMask)) return true;
        for (Hit h : hits(s)) if (h.term().kind() == Kind.TITLE) return true;
        return false;
    }

    /** 出处来源字段：内部文件名换成公开出处。 */
    public String source(String book, String s) {
        if (s == null) return null;
        String a = sourceAliases.get(s);
        if (a != null) return a;
        if (book != null && sourceByBook.containsKey(book) && s.matches(".*\\.(txt|md|pdf|json)$")) return sourceByBook.get(book);
        return text(s);
    }
}

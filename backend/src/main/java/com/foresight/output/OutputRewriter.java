package com.foresight.output;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.foresight.dto.*;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.*;

/** 把对外 DTO 复制为匿名化版本。原对象不变，因此入库内容与内部规则保持原样。 */
public final class OutputRewriter {
    public static final OutputRewriter INSTANCE = new OutputRewriter(SourceAnonymizer.INSTANCE);

    private record Shape(String[] names, Method[] getters, Constructor<?> ctor) {}

    private final SourceAnonymizer a;
    private final ClassValue<Shape> shapes = new ClassValue<>() {
        @Override protected Shape computeValue(Class<?> c) {
            RecordComponent[] rc = c.getRecordComponents();
            String[] n = new String[rc.length];
            Method[] g = new Method[rc.length];
            Class<?>[] t = new Class<?>[rc.length];
            for (int i = 0; i < rc.length; i++) { n[i] = rc[i].getName(); g[i] = rc[i].getAccessor(); t[i] = rc[i].getType(); }
            try { return new Shape(n, g, c.getDeclaredConstructor(t)); }
            catch (NoSuchMethodException e) { throw new IllegalStateException(e); }
        }
    };

    private OutputRewriter(SourceAnonymizer a) { this.a = a; }

    public Citation citation(Citation c) {
        String quote = a.isModern(c.book()) || a.isModern(c.source()) ? null : a.text(c.quote());
        return new Citation(a.book(c.book()), a.text(c.chapter()), c.lineStart(), c.lineEnd(), quote,
                a.text(c.note()), a.source(c.book(), c.source()), a.text(c.volume()));
    }

    public XiaoLiuRen.Cite cite(XiaoLiuRen.Cite c) {
        return new XiaoLiuRen.Cite(a.book(c.book()), a.text(c.chapter()), a.source(c.book(), c.source()), c.lineStart(),
                c.lineEnd(), null, xlr(c.note()));
    }

    private String xlr(String s) { return a.text(ModernRewrites.XIAOLIUREN.apply(s)); }

    /** 小六壬的内部 text 即现代原文：对外只给改写稿，未登记时退回白话。 */
    private String xlrBody(String text, String plain) {
        String body = ModernRewrites.XIAOLIUREN.find(text);
        return body != null ? a.text(body) : text == null ? null : xlr(plain);
    }

    private XiaoLiuRen.Conclusion conclusion(XiaoLiuRen.Conclusion c) {
        return new XiaoLiuRen.Conclusion(xlr(c.title()), xlrBody(c.text(), c.plainText()), xlr(c.plainText()), c.polarity(),
                c.tags() == null ? null : c.tags().stream().map(this::xlr).toList(), typed(c.citations()));
    }

    private XiaoLiuRen.Summary summary(XiaoLiuRen.Summary s) {
        String title = echo(s, "title", s.title()) ? s.title() : xlr(s.title());
        return new XiaoLiuRen.Summary(title, s.polarity(), xlr(s.verdict()), xlrBody(s.text(), s.plainText()), xlr(s.plainText()),
                xlr(s.yongShen()), xlr(s.yongShenPalace()), typed(s.facts()));
    }

    @SuppressWarnings("unchecked")
    public <T> T typed(T o) { return (T) rewrite(o); }

    public Object rewrite(Object o) {
        if (o == null) return null;
        if (o instanceof String s) return a.text(ModernRewrites.MEIHUA.apply(s));
        if (o instanceof Citation c) { Citation r = citation(c); return r.equals(c) ? c : r; }
        if (o instanceof XiaoLiuRen.Cite c) { XiaoLiuRen.Cite r = cite(c); return r.equals(c) ? c : r; }
        if (o instanceof XiaoLiuRen.Conclusion c) return conclusion(c);
        if (o instanceof XiaoLiuRen.Summary s) return summary(s);
        if (o instanceof List<?> l) return list(l);
        if (o instanceof Map<?, ?> m) return map(m);
        if (o instanceof JsonNode j) return tree(j);
        Class<?> c = o.getClass();
        if (!c.isRecord() || !c.getPackageName().equals("com.foresight.dto") || untouched(o, c)) return o;
        Shape s = shapes.get(c);
        try {
            Object[] v = new Object[s.names.length];
            boolean changed = false;
            for (int i = 0; i < v.length; i++) {
                Object x = s.getters[i].invoke(o);
                String f = s.names[i];
                Object y = x;
                if (x != null && !echo(o, f, x)) {
                    if (f.equals("book") && x instanceof String b) y = a.book(b);
                    else if (c.getEnclosingClass() == XiaoLiuRen.class && x instanceof String t) y = xlr(t);
                    else if (c.getEnclosingClass() == XiaoLiuRen.class && x instanceof List<?> l && !l.isEmpty() && l.get(0) instanceof String)
                        y = l.stream().map(t -> (Object) xlr((String) t)).toList();
                    else if (c.getEnclosingClass() == XiaoLiuRen.class && x instanceof Map<?, ?> fm && fm.values().stream().allMatch(String.class::isInstance)) {
                        Map<Object, Object> out = new LinkedHashMap<>();
                        fm.forEach((k, t) -> out.put(k instanceof String ks ? xlr(ks) : k, xlr((String) t)));
                        y = out;
                    }
                    else y = rewrite(x);
                }
                v[i] = y;
                if (x != y && !Objects.equals(x, y)) changed = true;
            }
            return changed ? s.ctor.newInstance(v) : o;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("输出改写失败 " + c.getName(), e);
        }
    }

    /** 六爻在加载时已用同一份名单改写；输入与地区数据不含规则文案。 */
    private static boolean untouched(Object o, Class<?> c) {
        return c.getEnclosingClass() == Liuyao.class || o instanceof XiaoLiuRen.Strokes || o instanceof Responses.Province
                || o instanceof BirthInput || o instanceof Birthplace || o instanceof ChartOptions;
    }

    /** 用户输入的回显保持原样。 */
    private static boolean echo(Object o, String f, Object x) {
        return switch (f) {
            case "input", "glyph", "classical" -> o.getClass().getEnclosingClass() == Cezi.class;
            case "question", "profileName", "shareToken", "shareUrl" -> true;
            case "title" -> o instanceof XiaoLiuRen.Summary && x instanceof String s && (s.startsWith("姓名「") || s.startsWith("号码「"));
            default -> false;
        };
    }

    private List<?> list(List<?> l) {
        List<Object> out = null;
        int i = 0;
        for (Object x : l) {
            Object y = rewrite(x);
            if (out == null && x != y) out = new ArrayList<>(l.subList(0, i));
            if (out != null) out.add(y);
            i++;
        }
        return out == null ? l : out;
    }

    private Map<?, ?> map(Map<?, ?> m) {
        Map<Object, Object> out = new LinkedHashMap<>();
        boolean changed = false;
        for (var e : m.entrySet()) {
            Object k = rewrite(e.getKey()), v = rewrite(e.getValue());
            changed |= k != e.getKey() || v != e.getValue();
            out.put(k, v);
        }
        return changed ? out : m;
    }

    public JsonNode tree(JsonNode n) {
        if (n instanceof ArrayNode arr) {
            ArrayNode o = arr.arrayNode();
            arr.forEach(x -> o.add(tree(x)));
            return o;
        }
        if (n instanceof ObjectNode obj) {
            ObjectNode o = obj.objectNode();
            String book = obj.path("book").asText(null);
            boolean modern = obj.has("quote") && (a.isModern(book) || a.isModern(obj.path("source").asText(null)));
            for (var e : obj.properties()) {
                JsonNode v = e.getValue();
                if (modern && e.getKey().equals("quote")) o.putNull("quote");
                else if (v.isTextual() && e.getKey().equals("book")) o.put("book", a.book(v.asText()));
                else if (v.isTextual() && e.getKey().equals("source")) o.put("source", a.source(book, v.asText()));
                else o.set(a.text(e.getKey()), tree(v));
            }
            return o;
        }
        return n.isTextual() ? TextNode.valueOf(a.text(n.asText())) : n;
    }
}

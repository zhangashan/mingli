package com.foresight.output;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.foresight.dto.*;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 按当前隐藏的类别过滤一份新生成的输出。引擎始终算出完整内容，
 * 过滤发生在生成结果之后、入库与输出之前；已保存的记录不再回改。
 */
public final class ContentFilter {
    public static final String HIDDEN = "该内容暂不展示";
    private static final Pattern SUMMARY = Pattern.compile("^(.*共命中)(\\d+)(条文档规则：)(.*?)(。?)$", Pattern.DOTALL);
    private static final Set<String> SKIP = Set.of("chart", "birth", "options", "question", "profileName", "input", "glyph",
            "classical", "benGua", "bianGua", "ganzhi", "shareToken", "hexagrams", "trigrams");
    private static final ContentCatalog CAT = ContentCatalog.INSTANCE;

    private final Set<String> hidden;
    private final ObjectMapper om;

    public ContentFilter(Set<String> hidden, ObjectMapper om) { this.hidden = Set.copyOf(hidden); this.om = om; }

    public boolean active() { return !hidden.isEmpty(); }
    public boolean hides(Collection<String> cats) { return cats != null && !Collections.disjoint(cats, hidden); }
    public boolean hidesRule(String id) {
        ContentCatalog.Entry e = id == null ? null : CAT.entry(id);
        return e != null && hides(e.categories());
    }
    public boolean hidesXlrTopic(String topic) { return hides(CAT.xlrTopic(topic)); }
    /** 只为补录内容开设的测字专题，其条目全部隐藏时一并隐藏。 */
    public boolean hidesCeziTopic(String topic) {
        List<String> ids = topic == null ? null : CAT.ceziTopics.get(topic.strip());
        return active() && ids != null && ids.stream().allMatch(this::hidesRule);
    }

    /** 当前开关状态的稳定标识，无隐藏类别时为空串。 */
    public String state() { return String.join(",", new TreeSet<>(hidden)); }

    // ---------------- typed ----------------

    @SuppressWarnings("unchecked")
    public <T> T apply(T o) { return (T) any(o); }

    private Object any(Object o) {
        if (o == null || !active()) return o;
        if (o instanceof ApiResponse<?> r) return new ApiResponse<>(r.code(), r.message(), any(r.data()));
        if (o instanceof Report r) return convert(r, Report.class);
        if (o instanceof Sanming s) return sanming(s);
        if (o instanceof Ziwei.ReadingResult z) return ziwei(z);
        if (o instanceof List<?> l) {
            if (l.isEmpty() || !divination(l.get(0))) return o;
            return convert(l, null);
        }
        return divination(o) ? convert(o, o.getClass()) : o;
    }

    private static boolean divination(Object o) {
        Class<?> c = o.getClass().getEnclosingClass();
        return c == Meihua.class || c == Liuyao.class || c == Cezi.class || c == Hepan.class
                || o instanceof XiaoLiuRen.DivineResult || o instanceof XiaoLiuRen.Meta;
    }

    private Object convert(Object o, Class<?> type) {
        JsonNode n = om.valueToTree(o);
        if (!tree(n)) return o;
        if (type == null) return n;
        try { return om.treeToValue(n, type); }
        catch (Exception e) { throw new IllegalStateException("内容过滤失败", e); }
    }

    private List<Report.Conclusion> keep(List<Report.Conclusion> l) {
        return l == null ? null : l.stream().filter(c -> !hidesRule(c.ruleId())).toList();
    }

    private Ziwei.ReadingResult ziwei(Ziwei.ReadingResult r) {
        List<Ziwei.Conclusion> kept = r.conclusions() == null ? List.of()
                : r.conclusions().stream().filter(c -> !hidesRule(c.ruleId())).toList();
        List<Ziwei.Section> secs = new ArrayList<>();
        if (r.sections() != null) {
            for (Ziwei.Section s : r.sections()) {
                List<Ziwei.Conclusion> cs = s.conclusions().stream().filter(c -> !hidesRule(c.ruleId())).toList();
                if (!cs.isEmpty()) secs.add(new Ziwei.Section(s.key(), s.title(), cs));
            }
        }
        String sum = "命宫在" + r.chart().mingPalaceBranch() + "（" + r.chart().fiveElementBureau()
                + "），共命中 " + kept.size() + " 条规则断语。";
        return new Ziwei.ReadingResult(r.chart(), sum, kept.size(), List.copyOf(secs), kept, r.appliedOptions(), r.disclaimer());
    }

        private Sanming sanming(Sanming s) {
        List<Sanming.Module> out = new ArrayList<>();
        for (Sanming.Module m : s.modules()) {
            if (m instanceof Sanming.DayHour d) out.add(new Sanming.DayHour(d.module(), d.title(), d.form(), d.available(), d.key(),
                    d.layers().stream().map(l -> new Sanming.Layer(l.layer(), l.title(), keep(l.conclusions()))).toList()));
            else if (m instanceof Sanming.Nayin d) out.add(new Sanming.Nayin(d.module(), d.title(), d.form(), d.pillars(), keep(d.conclusions())));
            else if (m instanceof Sanming.SpecialPatterns d) out.add(new Sanming.SpecialPatterns(d.module(), d.title(), d.form(), keep(d.conclusions())));
            else out.add(m);
        }
        return new Sanming(s.ruleSetVersion(), out, s.notices());
    }

    // ---------------- tree ----------------

    /** 原地过滤；返回是否有改动。 */
    public boolean tree(JsonNode n) {
        if (n == null || !active()) return false;
        return walk(n);
    }

    private boolean walk(JsonNode n) {
        if (n instanceof ArrayNode a) {
            boolean ch = false;
            for (int i = a.size() - 1; i >= 0; i--) {
                JsonNode x = a.get(i);
                if (x.isTextual() ? hidesTerm(x.asText()) : drops(x)) { a.remove(i); ch = true; }
                else if (x.isTextual()) {
                    String s = strip(x.asText());
                    if (!s.equals(x.asText())) { a.set(i, TextNode.valueOf(s)); ch = true; }
                } else ch |= walk(x);
            }
            return ch;
        }
        if (!(n instanceof ObjectNode o)) return false;
        boolean ch = false;
        if (o.path("sections").isArray() && o.has("topicName") && o.has("summary")) ch = report(o);
        if (o.has("modeName") && o.has("hourPalace")) {
            ch = xlr(o);
        }
        if (o.path("quickItems").isArray() && o.path("topics") instanceof ArrayNode ts) {
            for (int i = ts.size() - 1; i >= 0; i--) if (hidesXlrTopic(ts.get(i).path("id").asText())) { ts.remove(i); ch = true; }
            if (o.path("notes") instanceof ArrayNode ns) for (int i = ns.size() - 1; i >= 0; i--) {
                String s = ns.get(i).asText();
                if (CAT.xlrNotes.stream().anyMatch(p -> s.contains(p.text()) && hides(p.categories()))) { ns.remove(i); ch = true; }
            }
        }
        if (o.has("spacings") && o.path("topics") instanceof ArrayNode ts)
            for (int i = ts.size() - 1; i >= 0; i--) if (hidesCeziTopic(ts.get(i).path("code").asText())) { ts.remove(i); ch = true; }
        ch |= unlink(o, "relatedTo", "relatedTitles");
        ch |= unlink(o, "ruleIds", "ruleTitles");
        for (var e : o.properties()) {
            String k = e.getKey();
            JsonNode v = e.getValue();
            if (SKIP.contains(k) && !(k.equals("trigrams") && o.has("numberTrigram"))) continue;
            if (v.isTextual()) {
                String s = strip(v.asText());
                if (!s.equals(v.asText())) { e.setValue(TextNode.valueOf(s)); ch = true; }
            } else ch |= walk(v);
        }
        if (ch && o.has("partyA") && o.path("sections") instanceof ArrayNode a) prune(a, "items");
        if (ch && o.has("industryCount") && o.path("industries").isArray()) o.put("industryCount", o.get("industries").size());
        if (ch && o.path("industryTotal").isInt())
            o.put("industryTotal", o.get("industryTotal").asInt() - (int) CAT.terms.stream().filter(t -> !t.inline() && t.categories().contains("GAMBLING_FINANCE") && hides(t.categories())).count());
        return ch;
    }

    private boolean unlink(ObjectNode o, String ids, String titles) {
        if (!(o.path(ids) instanceof ArrayNode a) || !(o.path(titles) instanceof ArrayNode t)) return false;
        boolean ch = false;
        for (int i = a.size() - 1; i >= 0; i--) if (hidesRule(a.get(i).asText())) {
            a.remove(i);
            if (i < t.size()) t.remove(i);
            ch = true;
        }
        return ch;
    }

    private boolean hidesTerm(String s) {
        for (ContentCatalog.Term t : CAT.terms) if (t.term().equals(s) && hides(t.categories())) return true;
        return false;
    }

    private String strip(String s) {
        for (ContentCatalog.Term t : CAT.terms)
            if (t.inline() && hides(t.categories()) && s.contains(t.term())) s = s.replace("、" + t.term(), "").replace(t.term() + "、", "");
        return s;
    }

    private boolean drops(JsonNode x) {
        if (!x.isObject()) return false;
        if (x.path("ruleId").isTextual() && hidesRule(x.get("ruleId").asText())) return true;
        if (x.has("sourced") && x.path("ruleIds").isArray()) for (JsonNode i : x.get("ruleIds")) if (hidesRule(i.asText())) return true;
        if (x.has("baseRuleId") && hidesRule(x.get("baseRuleId").asText())) return true;
        return hidesXlr(x);
    }

    private boolean hidesXlr(JsonNode x) {
        if (!x.has("polarity") || x.has("ruleId") || !x.path("citations").isArray()) return false;
        if (hides(CAT.xlrTitles.get(x.path("title").asText()))) return true;
        for (JsonNode c : x.get("citations")) if (hides(CAT.xlrLines.get(c.path("lineStart").asInt()))) return true;
        return false;
    }

    private static void prune(ArrayNode sections, String field) {
        for (int i = sections.size() - 1; i >= 0; i--) {
            JsonNode s = sections.get(i);
            if (ContentCatalog.SECTION.equalsIgnoreCase(s.path("key").asText()) && s.path(field).isEmpty()) sections.remove(i);
        }
    }

    private boolean report(ObjectNode r) {
        ArrayNode sections = (ArrayNode) r.get("sections");
        List<String> gone = new ArrayList<>();
        boolean ch = false;
        for (JsonNode s : sections) {
            if (!(s.path("conclusions") instanceof ArrayNode cs)) continue;
            for (int i = cs.size() - 1; i >= 0; i--) {
                JsonNode c = cs.get(i);
                if (!hidesRule(c.path("ruleId").asText())) continue;
                if (!ContentCatalog.SECTION.equals(s.path("key").asText()) && !c.path("ruleId").asText().startsWith("SUP-"))
                    gone.add(c.path("title").asText());
                cs.remove(i);
                ch = true;
            }
        }
        if (!ch) return false;
        for (int i = sections.size() - 1; i >= 0; i--) {
            JsonNode s = sections.get(i);
            if (s.path("conclusions").isEmpty() && (!"TIAO_HOU".equals(r.path("topic").asText())
                    || ContentCatalog.SECTION.equals(s.path("key").asText()))) sections.remove(i);
        }
        if (!gone.isEmpty() && r.path("summary") instanceof ObjectNode sum && sum.path("text").isTextual())
            sum.put("text", summary(sum.get("text").asText(), gone));
        return true;
    }

    /** 从「共命中N条文档规则：甲、乙。」中去掉被隐藏的标题。 */
    static String summary(String text, List<String> gone) {
        Matcher m = SUMMARY.matcher(text);
        if (!m.matches()) return text;
        List<String> titles = new ArrayList<>(Arrays.asList(m.group(4).split("、")));
        int n = Integer.parseInt(m.group(2));
        for (String g : gone) {
            List<String> parts = Arrays.asList(g.split("、"));
            int at = Collections.indexOfSubList(titles, parts);
            if (at < 0) continue;
            titles.subList(at, at + parts.size()).clear();
            n--;
        }
        if (titles.isEmpty() || n <= 0) return "本专项暂无匹配的文档规则";
        return m.group(1) + n + m.group(3) + String.join("、", titles) + m.group(5);
    }

    private boolean xlr(ObjectNode r) {
        if (!(r.path("sections") instanceof ArrayNode sections)) return false;
        boolean ch = false;
        ObjectNode sum = r.path("summary") instanceof ObjectNode s ? s : null;
        for (JsonNode s : sections) {
            if (!(s.path("conclusions") instanceof ArrayNode cs)) continue;
            for (int i = cs.size() - 1; i >= 0; i--) {
                JsonNode c = cs.get(i);
                if (!hidesXlr(c)) continue;
                cs.remove(i);
                ch = true;
                if (sum != null && sum.path("plainText").equals(c.path("plainText"))) {
                    JsonNode next = cs.isEmpty() ? null : cs.get(0);
                    for (JsonNode k : cs) if (!hidesXlr(k)) { next = k; break; }
                    if (next == null || hidesXlr(next)) { sum.put("text", HIDDEN); sum.put("plainText", HIDDEN); }
                    else { sum.set("text", next.get("text")); sum.set("plainText", next.get("plainText")); }
                }
            }
        }
        prune(sections, "conclusions");
        return ch;
    }
}

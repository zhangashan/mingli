package com.foresight.engine.liuyao;

import com.fasterxml.jackson.databind.JsonNode;
import com.foresight.dto.Liuyao.*;
import com.foresight.output.ModernRewrites;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.UnaryOperator;

/** 已校验的六爻规则库。 */
public final class LiuyaoRuleSet {
    public static final String VERSION = "liuyao-1.1.0";
    static final String DISCLAIMER = "本结果依据「知微札记」整理的传统历法与六爻古籍研习资料生成，仅供文化参考与方法研习，"
            + "不构成对现实事项的预测或建议，也不替代医疗、法律或财务等专业意见。";

    /** 内部显示名，对外只经 Anonymizer 输出。 */
    private static final String ZHU_LABEL = "朱辰彬古卜体系";
    static final String ZHU_SCHOOL_NAME = Anonymizer.INSTANCE.text(ZHU_LABEL);

    enum Side { SHARED, STANDARD, ZHU, OTHER }

    /** out 为已匿名化的对外版本，加载结束时生成；其余字段保留内部原值。 */
    record Rule(String id, String module, String category, String section, String topic, String title, String level,
                String sourceLevel, String text, String plain, String source, String sourceFile, String quote,
                Condition when, String descriptive, Side side, int order, List<String> timing, String timingRule, Extra x,
                Conclusion out) {
        boolean classic() { return x != null && x.classic(); }
        Rule published(Map<String, String> titles) {
            Anonymizer a = Anonymizer.INSTANCE;
            String[] sc = switch (side) {
                case SHARED -> new String[]{"COMMON", "通行"};
                case STANDARD -> new String[]{"STANDARD", "通行口径"};
                case ZHU -> new String[]{"ZHU_CHENBIN", ZHU_LABEL};
                case OTHER -> new String[]{"OTHER", "一家之说"};
            };
            boolean old = classic();
            UnaryOperator<String> w = old ? a::text : a::modern;
            String t = w.apply(title), tx = w.apply(body()), pl = w.apply(plain), src = a.source(source),
                    q = old ? a.quote(quote, true) : null,
                    label = a.text(sc[1]), cond = w.apply(old || descriptive == null ? descriptive : REWRITTEN_DESC.getOrDefault(descriptive, descriptive)), rule = w.apply(timingRule);
            List<String> tm = old ? a.text(timing) : a.modern(timing);
            Conclusion c = x == null
                    ? plainView(id, t, level, tx, pl, src, q, category, section, sc[0], label, sourceLevel, List.of(), tm, rule, cond)
                    : new Conclusion(id, t, level, tx, pl, src, q, category, section, sc[0], label, sourceLevel, List.of(), tm, rule, cond,
                    a.source(x.book()), x.page(), x.pageType(), w.apply(x.chapter()), old && x.ocrNotice() != null, old ? a.text(x.ocrNotice()) : null,
                    a.person(x.lineage()), x.relation(), x.relatedTo(), titlesOf(x.relatedTo(), titles), w.apply(x.note()),
                    x.conflicts().isEmpty() ? null : a.text(x.conflicts()), x.changed() ? "CHANGED" : "MAIN");
            return new Rule(id, module, category, section, topic, title, level, sourceLevel, text, plain, source, sourceFile, quote,
                    when, descriptive, side, order, timing, timingRule, x, c);
        }
        /** 现代条目若正文就是原文且未登记改写，对外退回白话。 */
        private String body() { return !classic() && ModernRewrites.LIUYAO.find(text) == null && same(text, quote) ? plain : text; }
        Conclusion view(List<Integer> pos) { return at(out, pos); }
    }

    record Extra(boolean classic, String book, String page, String pageType, String chapter, String ocrNotice,
                 String lineage, String relation, List<String> relatedTo, String note, List<String> conflicts, boolean changed) {}

    /** 对象型条件由多项拼成：拼接串 → 逐项改写后的串，仅供对外输出。 */
    static final Map<String, String> REWRITTEN_DESC = new java.util.concurrent.ConcurrentHashMap<>();

    static boolean same(String a, String b) {
        return a != null && b != null && a.replaceAll("[^\u3400-\u9fff]", "").equals(b.replaceAll("[^\u3400-\u9fff]", ""));
    }

    static List<String> titlesOf(List<String> ids, Map<String, String> titles) {
        return ids.stream().map(id -> Objects.requireNonNull(titles.get(id), id)).toList();
    }

    private static Conclusion at(Conclusion c, List<Integer> pos) {
        return new Conclusion(c.ruleId(), c.title(), c.level(), c.text(), c.plainText(), c.source(), c.quote(), c.category(),
                c.section(), c.school(), c.schoolLabel(), c.sourceLevel(), pos, c.timing(), c.timingRule(), c.condition(),
                c.book(), c.page(), c.pageType(), c.chapter(), c.ocr(), c.ocrNotice(), c.lineage(), c.relation(), c.relatedTo(),
                c.relatedTitles(), c.note(), c.conflicts(), c.boardSide());
    }

    private static Conclusion plainView(String id, String title, String level, String text, String plain, String source, String quote,
                                        String category, String section, String school, String label, String sourceLevel,
                                        List<Integer> pos, List<String> timing, String timingRule, String condition) {
        return new Conclusion(id, title, level, text, plain, source, quote, category, section, school, label, sourceLevel,
                pos, timing, timingRule, condition, null, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    record Xiang(String id, String category, Conclusion out) {
        static Xiang of(String id, String category, String title, String text, String plain, String source, String quote) {
            Anonymizer a = Anonymizer.INSTANCE;
            return new Xiang(id, category, plainView(id, a.modern(title), "FAIR", a.modern(text), a.modern(plain), a.source(source),
                    null, category, "xiangInsights", "COMMON", "通行", null, List.of(), null, null, null));
        }
        Conclusion view(int pos) { return at(out, pos > 0 ? List.of(pos) : List.of()); }
    }

    final LocalDateTime loadedAt = LocalDateTime.now(com.foresight.domain.Times.BEIJING);
    final Board.Gua[] gua = new Board.Gua[64];
    final Board.Tri[] tri = new Board.Tri[9];
    final Map<String, Board.Gua> lookup = new HashMap<>();
    final List<Board.Gua> ordered = new ArrayList<>();
    final Map<String, String> tendencies = new HashMap<>();
    final List<JsonNode> testCases = new ArrayList<>();
    final List<Rule> rules = new ArrayList<>();
    final Map<String, TopicInfo> topics = new LinkedHashMap<>();
    final Map<String, Xiang> xiang = new HashMap<>();
    final Map<String, Integer> modules = new LinkedHashMap<>(), xiangCounts = new LinkedHashMap<>();
    Reference reference;
    /** 对外版本；reference 与 conflicts 保留内部原值。 */
    Reference publicReference;
    Map<String, TopicInfo> publicTopics;
    final List<SystemConflict> conflicts = new ArrayList<>();
    Subscenes subscenes;
    TriggerMapping mapping;
    int quotes, ruleQuotes, documents, tolerantQuotes;

    public String version() { return VERSION; }
    public int ruleCount() { return rules.size(); }
    public int hexagramCount() { return ordered.size(); }
    public int citationCount() { return quotes; }
    public int documentCount() { return documents; }
    public LocalDateTime loadedAt() { return loadedAt; }
}

package com.foresight.engine.meihua;

import com.fasterxml.jackson.databind.JsonNode;
import com.foresight.dto.Meihua;
import com.foresight.dto.Meihua.*;

import java.time.LocalDateTime;
import java.util.*;

/** 已通过校验的梅花易数规则库与索引。 */
public final class MeihuaRuleSet {
    public static final String VERSION = "meihua-1.1.0";
    static final List<String> CODES = List.of("QIAN", "DUI", "LI", "ZHEN", "XUN", "KAN", "GEN", "KUN");
    static final List<String> ELEMENTS = List.of("WOOD", "FIRE", "EARTH", "METAL", "WATER");
    static final List<String> RELATIONS = List.of("TI_KE_YONG", "YONG_KE_TI", "TI_SHENG_YONG", "YONG_SHENG_TI", "BI_HE");
    static final List<String> ZHI = List.of("子", "丑", "寅", "卯", "辰", "巳", "午", "未", "申", "酉", "戌", "亥");

    record Gua(int number, String code, String element, String binary, Trigram view, TrigramInfo info) {}

    record Term(String term, String name, String element, Map<String, String> strength, Map<String, String> fiveStates) {}

    record MeihuaRule(String id, String category, int priority, MeihuaCondition when, Conclusion view) {}

    record Formula(String op, List<String> terms, int modulus, int zeroAs, String input, String table, String constant) {}

    record CastMethod(String id, String title, String tradition, String basis, String splitFrom, Map<String, Integer> splitMap,
                      Formula upper, Formula lower, Formula moving, List<MeihuaCondition> reject, List<String> rejectReasons) {}

    final LocalDateTime loadedAt;
    final String disclaimer;
    final int citationCount;
    final List<Gua> guas;
    final Map<String, Gua> byCode = new HashMap<>();
    final Map<String, Gua> byBinary = new HashMap<>();
    final Map<String, Hexagram> hexagrams;
    final Map<String, Map<String, String>> matrix;
    final Map<String, String> generates;
    final Map<String, String> controls;
    final Map<String, String> elementNames;
    final Map<String, String> zhiElement;
    final Map<String, Term> terms;
    final Map<String, Relation> relations = new HashMap<>();
    final Map<String, CastMethod> methods;
    final Map<String, Map<String, String>> lookups;
    final List<JsonNode> examples;
    final Map<String, Long> toneValues;
    final List<MeihuaRule> tiYong;
    final List<MeihuaRule> topics;
    final List<MeihuaRule> practice;
    final Map<Meihua.Topic, List<MeihuaRule>> byTopic = new EnumMap<>(Meihua.Topic.class);
    final Map<Meihua.Topic, TopicInfo> topicInfo;
    final String tones;
    final String leftStrokes;

    MeihuaRuleSet(MeihuaLoader l) {
        loadedAt = com.foresight.domain.Times.now();
        disclaimer = l.disclaimer;
        citationCount = l.citationCount;
        guas = List.copyOf(l.guas);
        for (Gua g : guas) { byCode.put(g.code(), g); byBinary.put(g.binary(), g); }
        hexagrams = Map.copyOf(l.hexagrams);
        matrix = l.matrix; generates = l.generates; controls = l.controls; elementNames = l.elementNames;
        zhiElement = l.zhiElement; terms = l.terms; methods = l.methods; lookups = l.lookups;
        examples = List.copyOf(l.examples); toneValues = l.toneValues;
        tiYong = List.copyOf(l.tiYong); topics = List.copyOf(l.topics); practice = List.copyOf(l.practice);
        byTopic.putAll(l.byTopic);
        topicInfo = l.topicInfo;
        tones = l.tones; leftStrokes = l.leftStrokes;
        relations.putAll(l.relations);
    }

    public String version() { return VERSION; }
    public LocalDateTime loadedAt() { return loadedAt; }
    public int ruleCount() { return tiYong.size() + topics.size() + practice.size(); }
    public int trigramCount() { return guas.size(); }
    public int hexagramCount() { return hexagrams.size(); }
    public int citationCount() { return citationCount; }
    public ModuleCounts modules() { return new ModuleCounts(tiYong.size(), topics.size(), practice.size()); }

    Gua gua(int number) { return guas.get(number - 1); }
    Hexagram hexagram(Gua upper, Gua lower) { return hexagrams.get(upper.number() + "-" + lower.number()); }
    String relation(String tiElement, String otherElement) { return matrix.get(tiElement).get(otherElement); }
    String relation(Gua ti, Gua other) { return relation(ti.element(), other.element()); }

    int toneOf(char c) { return c < 0x4E00 || c > 0x9FFF ? 0 : tones.charAt(c - 0x4E00) - '0'; }
    int leftStrokesOf(char c) { return leftStrokes.charAt(c - 0x4E00) - '0'; }
}

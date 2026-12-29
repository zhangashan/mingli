package com.foresight.engine.liuyao;

import com.fasterxml.jackson.databind.JsonNode;
import com.foresight.dto.Liuyao.*;

import java.time.LocalDateTime;
import java.util.*;

/** 已校验的六爻规则库。 */
public final class LiuyaoRuleSet {
    public static final String VERSION = "liuyao-1.0.0";
    static final String DISCLAIMER = "本结果依据「知微札记」整理的传统历法与六爻古籍研习资料生成，仅供文化参考与方法研习，"
            + "不构成对现实事项的预测或建议，也不替代医疗、法律或财务等专业意见。";

    enum Side { SHARED, STANDARD, ZHU, OTHER }

    record Rule(String id, String module, String category, String section, String topic, String title, String level,
                String sourceLevel, String text, String plain, String source, String sourceFile, String quote,
                Condition when, String descriptive, Side side, int order, List<String> timing, String timingRule) {
        Conclusion view(List<Integer> pos) {
            String[] sc = switch (side) {
                case SHARED -> new String[]{"COMMON", "通行"};
                case STANDARD -> new String[]{"STANDARD", "通行口径"};
                case ZHU -> new String[]{"ZHU_CHENBIN", "朱辰彬古卜体系"};
                case OTHER -> new String[]{"OTHER", "一家之说"};
            };
            return new Conclusion(id, title, level, text, plain, source, quote, category, section, sc[0], sc[1],
                    sourceLevel, pos, timing, timingRule, descriptive);
        }
    }

    record Xiang(String id, String category, String title, String text, String plain, String source, String quote) {
        Conclusion view(int pos) {
            return new Conclusion(id, title, "FAIR", text, plain, source, quote, category, "xiangInsights", "COMMON", "通行",
                    null, pos > 0 ? List.of(pos) : List.of(), null, null, null);
        }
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
    int quotes, ruleQuotes, documents, tolerantQuotes;

    public String version() { return VERSION; }
    public int ruleCount() { return rules.size(); }
    public int hexagramCount() { return ordered.size(); }
    public int citationCount() { return quotes; }
    public int documentCount() { return documents; }
    public LocalDateTime loadedAt() { return loadedAt; }
}

package com.foresight.engine.qiongtong;

import com.foresight.dto.Citation;
import com.foresight.dto.TiaoHou;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public record QtRuleSet(String version, List<Cell> cells, Map<String, Cell> byKey, List<Rule> rules, int citationCount,
                        LocalDateTime loadedAt) {

    public record Cell(String dayStem, String monthBranch, String monthName, String climate,
                       List<String> primaryStems, List<String> secondaryStems, List<String> tabooStems,
                       TiaoHou.CorePrinciple corePrinciple, List<Citation> citations,
                       List<Rule> natalRules, List<Rule> luckRules, boolean hasMonthHalf) {}

    public record Rule(String id, String dayStem, String monthBranch, int priority, QtCategory category, QtGrade grade,
                       QtCondition when, String textTemplate, String plainTextTemplate, List<Citation> citations) {}

    public Cell cell(String dayStem, String monthBranch) {
        Cell c = byKey.get(QtTables.cellKey(dayStem, monthBranch));
        if (c == null) throw new IllegalArgumentException("无对应调候组合 " + dayStem + monthBranch);
        return c;
    }
}

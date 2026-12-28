package com.foresight.dto;

import java.util.List;

/** 穷通调候报告扩展（engine-spec §3.2）。 */
public record TiaoHou(
        String mode,
        String dayStem,
        String monthBranch,
        String monthName,
        String monthHalf,
        String climate,
        int score,
        String grade,
        CorePrinciple corePrinciple,
        List<StemStatus> stems,
        List<Decade> decades,
        Year year) {

    public record CorePrinciple(String classical, String plain) {}
    public record StemStatus(String stem, String role, int order, String status, boolean rooted, List<String> positions) {}
    public record Effect(String type, String stem) {}
    public record Decade(int index, String ganZhi, Integer startYear, Integer endYear, int score, String grade,
                         List<Effect> effects, List<String> ruleIds) {}
    public record Year(int year, String ganZhi, int score, String grade, List<Effect> effects, List<String> ruleIds) {}

    /** 脱敏：隐藏大运公历起止年份，避免反推出生年份。 */
    public TiaoHou withoutBirthDate() {
        List<Decade> ds = decades == null ? null : decades.stream()
                .map(d -> new Decade(d.index(), d.ganZhi(), null, null, d.score(), d.grade(), d.effects(), d.ruleIds())).toList();
        return new TiaoHou(mode, dayStem, monthBranch, monthName, monthHalf, climate, score, grade, corePrinciple, stems, ds, year);
    }
}

package com.foresight.engine.qiongtong;

/** 调候等级及其到 Report 等级的映射（engine-spec §3.3、§5.2）。 */
public enum QtGrade {
    JI("吉", 2, "POSITIVE", "GOOD"),
    PING("平", 0, "NEUTRAL", "FAIR"),
    SHEN("慎", -1, "CAUTION", "MIXED"),
    XIONG("凶", -2, "NEGATIVE", "CAUTION");

    public final String label;
    public final int levelScore;
    public final String polarity;
    public final String level;

    QtGrade(String label, int levelScore, String polarity, String level) {
        this.label = label; this.levelScore = levelScore; this.polarity = polarity; this.level = level;
    }

    public static QtGrade of(String label) {
        for (QtGrade g : values()) if (g.label.equals(label)) return g;
        return null;
    }

    public static QtGrade ofScore(int score) {
        if (score >= 75) return JI;
        if (score >= 50) return PING;
        if (score >= 30) return SHEN;
        return XIONG;
    }
}

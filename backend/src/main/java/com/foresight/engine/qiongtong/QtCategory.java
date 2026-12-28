package com.foresight.engine.qiongtong;

/** 规则类别与结论标题。 */
public enum QtCategory {
    primary_complete("首选调候用神齐备"),
    taboo_break("忌神透出或破局"),
    root_and_combo("通根、地支成局、合化"),
    variant_pattern("变例、从化等特殊格局"),
    secondary_assist("辅助或备选用神"),
    primary_partial("首选部分具备"),
    primary_missing("首选缺失"),
    luck_guidance("行运喜忌");

    public final String title;
    QtCategory(String title) { this.title = title; }

    public static QtCategory of(String s) {
        for (QtCategory c : values()) if (c.name().equals(s)) return c;
        return null;
    }
}

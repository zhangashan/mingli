package com.foresight.domain;

import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;

public enum Topic {
    OVERALL("命盘总览", false, false),
    YEAR("流年运势", true, false),
    DECADE("十年大运", false, false),
    MARRIAGE("婚姻", false, false),
    CHILDREN("子女", false, true),
    CAREER("事业", false, false),
    WEALTH("财运", false, false),
    PARENTS("父母", false, false),
    SIBLINGS("兄弟", false, false),
    HEALTH("健康", false, false),
    PERSONALITY("性情", false, false),
    MIGRATION("迁移与外出", false, false),
    TIAO_HOU("穷通调候", false, false);

    public final String label;
    public final boolean requiresYear;
    public final boolean supportsSchool;

    Topic(String label, boolean requiresYear, boolean supportsSchool) {
        this.label = label;
        this.requiresYear = requiresYear;
        this.supportsSchool = supportsSchool;
    }

    public static Topic parse(String value) {
        if (value == null || value.isBlank()) throw ApiException.invalid("topic", "请选择专项");
        for (Topic t : values()) if (t.name().equals(value)) return t;
        throw new ApiException(ErrorCode.UNSUPPORTED_TOPIC);
    }
}

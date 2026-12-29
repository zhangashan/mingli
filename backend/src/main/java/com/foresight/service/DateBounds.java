package com.foresight.service;

import com.foresight.exception.ApiException;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** 接口时间参数的允许范围。超出 MySQL DATETIME 可存储范围或业务合理范围的时间一律按参数错误返回 400。 */
public final class DateBounds {
    public static final int MIN_YEAR = 1900;
    public static final int MAX_YEAR = 2100;

    private DateBounds() {}

    public static LocalDateTime check(LocalDateTime t, String field) {
        if (t != null && (t.getYear() < MIN_YEAR || t.getYear() > MAX_YEAR))
            throw ApiException.invalid(field, field + " 超出允许范围（" + MIN_YEAR + "–" + MAX_YEAR + " 年）");
        return t;
    }

    public static LocalDate check(LocalDate d, String field) {
        if (d != null && (d.getYear() < MIN_YEAR || d.getYear() > MAX_YEAR))
            throw ApiException.invalid(field, field + " 超出允许范围（" + MIN_YEAR + "–" + MAX_YEAR + " 年）");
        return d;
    }
}

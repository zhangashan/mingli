package com.foresight.dto;

import com.foresight.domain.ChildrenSchool;

public record ChartOptions(Boolean trueSolarTime, @jakarta.validation.Valid Birthplace birthplace, ChildrenSchool childrenSchool) {
    public static ChartOptions defaults() { return new ChartOptions(false, null, ChildrenSchool.ZHENQUAN_GUANSHA); }
    public boolean solar() { return Boolean.TRUE.equals(trueSolarTime); }
    public ChildrenSchool school() { return childrenSchool == null ? ChildrenSchool.ZHENQUAN_GUANSHA : childrenSchool; }
}

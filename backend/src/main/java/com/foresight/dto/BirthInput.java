package com.foresight.dto;

import com.foresight.domain.CalendarType;
import com.foresight.domain.Gender;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;

public record BirthInput(
        CalendarType calendarType,
        Gender gender,
        @Size(max = 10, message = "日期格式错误") String solarDate,
        Integer lunarYear,
        Integer lunarMonth,
        Integer lunarDay,
        Boolean lunarLeapMonth,
        @Size(max = 8, message = "时间格式错误") String birthTime,
        Boolean hourUnknown,
        @Valid PillarInput pillars,
        Integer birthYear) {

    public record PillarInput(
            @Size(max = 8, message = "干支格式错误") String year,
            @Size(max = 8, message = "干支格式错误") String month,
            @Size(max = 8, message = "干支格式错误") String day,
            @Size(max = 8, message = "干支格式错误") String hour) {}

    public boolean leap() { return Boolean.TRUE.equals(lunarLeapMonth); }
    public boolean unknownHour() { return Boolean.TRUE.equals(hourUnknown); }
}

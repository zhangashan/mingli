package com.foresight.dto;

import com.foresight.domain.CalendarType;
import com.foresight.domain.Gender;

public record BirthInput(
        CalendarType calendarType,
        Gender gender,
        String solarDate,
        Integer lunarYear,
        Integer lunarMonth,
        Integer lunarDay,
        Boolean lunarLeapMonth,
        String birthTime,
        Boolean hourUnknown,
        PillarInput pillars,
        Integer birthYear) {

    public record PillarInput(String year, String month, String day, String hour) {}

    public boolean leap() { return Boolean.TRUE.equals(lunarLeapMonth); }
    public boolean unknownHour() { return Boolean.TRUE.equals(hourUnknown); }
}

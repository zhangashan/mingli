package com.foresight.domain;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

public final class Times {
    public static final ZoneOffset BEIJING = ZoneOffset.ofHours(8);
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

    private Times() {}

    public static LocalDateTime now() { return LocalDateTime.now(BEIJING).truncatedTo(ChronoUnit.SECONDS); }

    public static String format(LocalDateTime t) { return t == null ? null : t.atOffset(BEIJING).format(FMT); }

    public static String hhmm(LocalTime t) { return t == null ? null : String.format("%02d:%02d", t.getHour(), t.getMinute()); }
}

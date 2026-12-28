package com.foresight.dto;

import com.foresight.domain.Gender;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public record Chart(
        Pillars pillars,
        String dayMaster,
        Gender gender,
        String zodiac,
        boolean threePillarsOnly,
        CalendarInfo calendar,
        MonthCommand monthCommand,
        Luck luck,
        Features features) {

    public record Pillars(Pillar year, Pillar month, Pillar day, Pillar hour) {}
    public record Pillar(String gan, String zhi, String ganZhi, String ganTenGod, List<HiddenStem> hiddenStems, String naYin, String palace) {}
    public record HiddenStem(String gan, String tenGod, String weight) {}
    public record CalendarInfo(String solarDateTime, String lunarText, String beijingTime, boolean trueSolarTimeApplied,
                               String trueSolarDateTime, Birthplace birthplace, String lateZiDayPolicy) {}
    public record MonthCommand(String monthZhi, String solarTerm, Integer daysAfterTerm, String rulingStem) {}
    public record Luck(String direction, String startAgeText, String startDateTime, List<Decade> decades) {}
    public record Decade(int index, String ganZhi, Integer startYear, Integer endYear, Integer startAge, String ganTenGod) {}
    public record Features(String dayMasterStrength, Integer strengthScore, String pattern, String usefulGod,
                           List<String> favorable, List<String> unfavorable, List<RelationInfo> relations) {}
    public record RelationInfo(String type, List<String> positions, List<String> members, boolean resolved) {}

    public String pillarsText() {
        return Stream.of(pillars.year(), pillars.month(), pillars.day(), pillars.hour())
                .filter(p -> p != null).map(Pillar::ganZhi).collect(Collectors.joining(" "));
    }

    public Chart withoutBirthDate() {
        CalendarInfo c = new CalendarInfo(null, null, null, calendar.trueSolarTimeApplied(), null, null, calendar.lateZiDayPolicy());
        MonthCommand m = monthCommand == null ? null : new MonthCommand(monthCommand.monthZhi(), monthCommand.solarTerm(), null, monthCommand.rulingStem());
        List<Decade> decades = luck.decades().stream()
                .map(d -> new Decade(d.index(), d.ganZhi(), null, null, d.startAge(), d.ganTenGod())).toList();
        Luck l = new Luck(luck.direction(), luck.startAgeText(), null, decades);
        return new Chart(pillars, dayMaster, gender, zodiac, threePillarsOnly, c, m, l, features);
    }
}

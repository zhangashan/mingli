package com.foresight.entity;

import com.foresight.domain.*;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.math.BigDecimal;
import java.time.*;

@Entity
@Table(name = "bazi_profiles")
public class BaziProfile {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long userId;
    private Long guestSessionId;
    private String name;
    @Enumerated(EnumType.STRING)
    private Relation relation;
    @Enumerated(EnumType.STRING)
    private Gender gender;
    @Enumerated(EnumType.STRING)
    private CalendarType calendarType;
    private LocalDate solarDate;
    private Integer lunarYear;
    private Integer lunarMonth;
    private Integer lunarDay;
    private boolean lunarLeapMonth;
    private LocalTime birthTime;
    private boolean hourUnknown;
    private String inputPillars;
    private Integer birthYear;
    private boolean trueSolarTime;
    private String birthplaceCode;
    private String birthplaceName;
    private BigDecimal longitude;
    @Enumerated(EnumType.STRING)
    private ChildrenSchool childrenSchool;
    private String yearPillar;
    private String monthPillar;
    private String dayPillar;
    private String hourPillar;
    private LocalDateTime solarDatetime;
    @JdbcTypeCode(SqlTypes.JSON)
    private String chartJson;
    @Column(name = "is_default")
    private boolean isDefault;
    private String remark;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Long getId() { return id; }
    public void setId(Long v) { this.id = v; }
    public Long getUserId() { return userId; }
    public void setUserId(Long v) { this.userId = v; }
    public Long getGuestSessionId() { return guestSessionId; }
    public void setGuestSessionId(Long v) { this.guestSessionId = v; }
    public String getName() { return name; }
    public void setName(String v) { this.name = v; }
    public Relation getRelation() { return relation; }
    public void setRelation(Relation v) { this.relation = v; }
    public Gender getGender() { return gender; }
    public void setGender(Gender v) { this.gender = v; }
    public CalendarType getCalendarType() { return calendarType; }
    public void setCalendarType(CalendarType v) { this.calendarType = v; }
    public LocalDate getSolarDate() { return solarDate; }
    public void setSolarDate(LocalDate v) { this.solarDate = v; }
    public Integer getLunarYear() { return lunarYear; }
    public void setLunarYear(Integer v) { this.lunarYear = v; }
    public Integer getLunarMonth() { return lunarMonth; }
    public void setLunarMonth(Integer v) { this.lunarMonth = v; }
    public Integer getLunarDay() { return lunarDay; }
    public void setLunarDay(Integer v) { this.lunarDay = v; }
    public boolean getLunarLeapMonth() { return lunarLeapMonth; }
    public void setLunarLeapMonth(boolean v) { this.lunarLeapMonth = v; }
    public LocalTime getBirthTime() { return birthTime; }
    public void setBirthTime(LocalTime v) { this.birthTime = v; }
    public boolean getHourUnknown() { return hourUnknown; }
    public void setHourUnknown(boolean v) { this.hourUnknown = v; }
    public String getInputPillars() { return inputPillars; }
    public void setInputPillars(String v) { this.inputPillars = v; }
    public Integer getBirthYear() { return birthYear; }
    public void setBirthYear(Integer v) { this.birthYear = v; }
    public boolean getTrueSolarTime() { return trueSolarTime; }
    public void setTrueSolarTime(boolean v) { this.trueSolarTime = v; }
    public String getBirthplaceCode() { return birthplaceCode; }
    public void setBirthplaceCode(String v) { this.birthplaceCode = v; }
    public String getBirthplaceName() { return birthplaceName; }
    public void setBirthplaceName(String v) { this.birthplaceName = v; }
    public BigDecimal getLongitude() { return longitude; }
    public void setLongitude(BigDecimal v) { this.longitude = v; }
    public ChildrenSchool getChildrenSchool() { return childrenSchool; }
    public void setChildrenSchool(ChildrenSchool v) { this.childrenSchool = v; }
    public String getYearPillar() { return yearPillar; }
    public void setYearPillar(String v) { this.yearPillar = v; }
    public String getMonthPillar() { return monthPillar; }
    public void setMonthPillar(String v) { this.monthPillar = v; }
    public String getDayPillar() { return dayPillar; }
    public void setDayPillar(String v) { this.dayPillar = v; }
    public String getHourPillar() { return hourPillar; }
    public void setHourPillar(String v) { this.hourPillar = v; }
    public LocalDateTime getSolarDatetime() { return solarDatetime; }
    public void setSolarDatetime(LocalDateTime v) { this.solarDatetime = v; }
    public String getChartJson() { return chartJson; }
    public void setChartJson(String v) { this.chartJson = v; }
    public boolean getIsDefault() { return isDefault; }
    public void setIsDefault(boolean v) { this.isDefault = v; }
    public String getRemark() { return remark; }
    public void setRemark(String v) { this.remark = v; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime v) { this.createdAt = v; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime v) { this.updatedAt = v; }
}

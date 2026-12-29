package com.foresight.entity;

import com.foresight.domain.*;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.math.BigDecimal;
import java.time.*;

@Entity
@Table(name = "fortune_records")
public class FortuneRecord {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long userId;
    private Long guestSessionId;
    private Long profileId;
    @Enumerated(EnumType.STRING)
    private Topic topic;
    private Integer targetYear;
    @Enumerated(EnumType.STRING)
    private ChildrenSchool childrenSchool;
    @Enumerated(EnumType.STRING)
    private Gender gender;
    @JdbcTypeCode(SqlTypes.JSON)
    private String inputJson;
    private String pillarsText;
    @JdbcTypeCode(SqlTypes.JSON)
    private String chartJson;
    @JdbcTypeCode(SqlTypes.JSON)
    private String reportJson;
    private String summaryText;
    private String ruleSetVersion;
    private boolean favorite;
    private String shareToken;
    private boolean shareShowBirth;
    private LocalDateTime createdAt;
    private String dedupeKey;
    private int storedBytes;

    public void setDedupeKey(String v) { this.dedupeKey = v; }
    public void setStoredBytes(int v) { this.storedBytes = v; }

    public Long getId() { return id; }
    public void setId(Long v) { this.id = v; }
    public Long getUserId() { return userId; }
    public void setUserId(Long v) { this.userId = v; }
    public Long getGuestSessionId() { return guestSessionId; }
    public void setGuestSessionId(Long v) { this.guestSessionId = v; }
    public Long getProfileId() { return profileId; }
    public void setProfileId(Long v) { this.profileId = v; }
    public Topic getTopic() { return topic; }
    public void setTopic(Topic v) { this.topic = v; }
    public Integer getTargetYear() { return targetYear; }
    public void setTargetYear(Integer v) { this.targetYear = v; }
    public ChildrenSchool getChildrenSchool() { return childrenSchool; }
    public void setChildrenSchool(ChildrenSchool v) { this.childrenSchool = v; }
    public Gender getGender() { return gender; }
    public void setGender(Gender v) { this.gender = v; }
    public String getInputJson() { return inputJson; }
    public void setInputJson(String v) { this.inputJson = v; }
    public String getPillarsText() { return pillarsText; }
    public void setPillarsText(String v) { this.pillarsText = v; }
    public String getChartJson() { return chartJson; }
    public void setChartJson(String v) { this.chartJson = v; }
    public String getReportJson() { return reportJson; }
    public void setReportJson(String v) { this.reportJson = v; }
    public String getSummaryText() { return summaryText; }
    public void setSummaryText(String v) { this.summaryText = v; }
    public String getRuleSetVersion() { return ruleSetVersion; }
    public void setRuleSetVersion(String v) { this.ruleSetVersion = v; }
    public boolean getFavorite() { return favorite; }
    public void setFavorite(boolean v) { this.favorite = v; }
    public String getShareToken() { return shareToken; }
    public void setShareToken(String v) { this.shareToken = v; }
    public boolean getShareShowBirth() { return shareShowBirth; }
    public void setShareShowBirth(boolean v) { this.shareShowBirth = v; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime v) { this.createdAt = v; }
}

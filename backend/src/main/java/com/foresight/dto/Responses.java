package com.foresight.dto;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.foresight.domain.*;
import java.util.List;

public final class Responses {
    private Responses() {}

    public record GuestSession(String guestToken, String expiresAt) {}
    public record Claim(int claimedProfiles, int claimedRecords) {}
    public record UserBrief(Long id, String username, String nickname, String role, String status) {}
    /** inviteApplied：null 未填邀请码，true 邀请已生效，false 已注册但该邀请不符合奖励条件。 */
    public record Auth(String accessToken, String expiresAt, UserBrief user, Claim claimed, Boolean inviteApplied) {
        public Auth(String accessToken, String expiresAt, UserBrief user, Claim claimed) { this(accessToken, expiresAt, user, claimed, null); }
    }
    public record DefaultProfile(Long id, String name, Gender gender, String pillarsText, String birthText) {}
    /** phone 为脱敏后的手机号（如 138****1234），未填写时为 null。 */
    public record Me(Long id, String username, String nickname, String createdAt, ChartOptions preferences, DefaultProfile defaultProfile, String phone, String role, String status) {}
    public record Province(String code, String name, List<City> children) {}
    public record City(String code, String name, Double longitude) {}
    public record TopicMeta(Topic topic, String name, boolean requiresYear, boolean supportsSchool) {}
    public record RuleVersion(String version, int ruleCount, String loadedAt) {}
    public record TiaoHouCell(String dayStem, String monthBranch, String monthName, List<String> primaryStems,
                              List<String> secondaryStems, List<String> tabooStems) {}
    public record Profile(Long id, String name, Relation relation, Gender gender, BirthInput birth, ChartOptions options,
                          String pillarsText, String birthText, boolean isDefault, String remark, String createdAt, String updatedAt) {}
    public record ProfileDetail(@JsonUnwrapped Profile profile, Chart chart) {}
    public record ReadingResult(Long recordId, boolean saved, Chart chart, Report report, String createdAt) {}
    public record ReadingDetail(Long recordId, boolean saved, Chart chart, Report report, String createdAt, boolean favorite, String shareToken,
                                BirthInput birth, ChartOptions options, Long profileId) {}
    public record BatchItem(Long recordId, boolean saved, Report report) {}
    public record BatchResult(Chart chart, List<BatchItem> results) {}
    public record ReadingItem(Long id, Topic topic, String topicName, Integer targetYear, ChildrenSchool childrenSchool,
                              Long profileId, String profileName, String pillarsText, String summaryText, boolean favorite, String createdAt) {}
    public record ShareLink(String shareToken, String shareUrl) {}
    public record Shared(Chart chart, Report report, boolean birthVisible) {}
    public record Favorite(boolean favorite) {}
}

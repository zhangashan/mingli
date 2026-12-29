package com.foresight.quota;

import java.util.List;

public final class QuotaDtos {
    private QuotaDtos() {}

    /** guestDailyQuota 为每个游客设备的每日次数；guestIpDailyQuota 为每个出口 IP（IPv6 按 /64）的每日次数。 */
    public record Config(int initialQuota, int guestDailyQuota, int guestIpDailyQuota, int inviteReward, int inviteDailyCap, int invitePendingCap, int reportPdfCost, int inviteTotalCap) {}
    /** 字段为 null 表示不修改。 */
    public record ConfigUpdate(Integer initialQuota, Integer guestDailyQuota, Integer guestIpDailyQuota, Integer inviteReward, Integer inviteDailyCap, Integer invitePendingCap, Integer reportPdfCost, Integer inviteTotalCap) {}

    /** kind = USER / GUEST；guestDailyLimit 与 resetAt 仅游客有值。 */
    public record Status(String kind, boolean enabled, int remaining, Integer guestDailyLimit, String resetAt,
                         int initialQuota, int inviteReward) {}

    public record LedgerEntry(long id, int delta, int balanceAfter, String reason, String reasonText,
                              String ref, String note, String createdAt) {}
    public record AdminLedgerEntry(long id, int delta, int balanceAfter, String reason, String reasonText,
                                   String ref, String note, Long operatorId, String createdAt) {}

    public record CodeCheck(boolean valid) {}
    public record Invitee(String name, String status, int reward, String registeredAt) {}
    public record MyInvites(String inviteCode, String inviteUrl, String invitePath, int rewardPerInvite,
                            long invitedCount, long rewardsEarned, List<Invitee> invitees) {}

    /** delta 只接受 JSON 整数，1.9 或 "1" 直接报 400，不再被截断。requestId 可选，用于防止重复提交。 */
    public record Adjust(@com.fasterxml.jackson.databind.annotation.JsonDeserialize(using = StrictIntDeserializer.class) Integer delta,
                         String reason, String requestId) {
        public Adjust(Integer delta, String reason) { this(delta, reason, null); }
    }

    public static class StrictIntDeserializer extends com.fasterxml.jackson.databind.JsonDeserializer<Integer> {
        @Override
        public Integer deserialize(com.fasterxml.jackson.core.JsonParser p, com.fasterxml.jackson.databind.DeserializationContext c) throws java.io.IOException {
            if (p.currentToken() == com.fasterxml.jackson.core.JsonToken.VALUE_NULL) return null;
            if (p.currentToken() != com.fasterxml.jackson.core.JsonToken.VALUE_NUMBER_INT) {
                throw com.fasterxml.jackson.databind.exc.InvalidFormatException.from(p, "delta 须为整数", p.getText(), Integer.class);
            }
            return p.getIntValue();
        }
    }
    public record UserRef(long userId, String username, String nickname) {}
    public record AdminUserQuota(long userId, String username, String nickname, String phone, String role, String status,
                                 int remaining, String inviteCode, long invitedCount, UserRef invitedBy, String createdAt) {}
    public record AdminInvite(long id, UserRef inviter, UserRef invitee, String inviteCode, String status,
                              String statusText, int reward, String registeredAt) {}
    public record AdminUserDetail(AdminUserQuota user, long rewardsEarned, AdminInvite inviter,
                                  List<AdminLedgerEntry> ledger) {}
}

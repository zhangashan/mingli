package com.foresight.quota;

import java.util.List;

public final class QuotaDtos {
    private QuotaDtos() {}

    /** guestDailyQuota 为每个游客设备的每日次数；guestIpDailyQuota 为每个出口 IP（IPv6 按 /64）的每日次数。 */
    public record Config(int initialQuota, int guestDailyQuota, int guestIpDailyQuota, int inviteReward, int reportPdfCost) {}
    /** 字段为 null 表示不修改。 */
    public record ConfigUpdate(Integer initialQuota, Integer guestDailyQuota, Integer guestIpDailyQuota, Integer inviteReward, Integer reportPdfCost) {}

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

    public record Adjust(Integer delta, String reason) {}
    public record UserRef(long userId, String username, String nickname) {}
    public record AdminUserQuota(long userId, String username, String nickname, String phone, String role, String status,
                                 int remaining, String inviteCode, long invitedCount, UserRef invitedBy, String createdAt) {}
    public record AdminInvite(long id, UserRef inviter, UserRef invitee, String inviteCode, String status,
                              String statusText, int reward, String registeredAt) {}
    public record AdminUserDetail(AdminUserQuota user, long rewardsEarned, AdminInvite inviter,
                                  List<AdminLedgerEntry> ledger) {}
}

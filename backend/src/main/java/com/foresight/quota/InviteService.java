package com.foresight.quota;

import com.foresight.domain.Times;
import com.foresight.entity.User;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.security.SecurityAuditLogger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class InviteService {
    public static final String REWARDED = "REWARDED";
    public static final String PENDING = "PENDING";
    /** 同一 IP（IPv6 按 /64）当天用同一邀请码注册的账号，按注册顺序超过该名次的不再发奖励。 */
    static final int IP_DAILY_SAME_CODE_LIMIT = 3;
    public static final Map<String, String> STATUS = Map.ofEntries(
            Map.entry(REWARDED, "已发放"),
            Map.entry(PENDING, "待发放：等待被邀请人首次测算"),
            Map.entry("DAILY_CAP", "待发放：邀请人当日奖励次数已达上限，次日再结算"),
            Map.entry("IP_LIMIT", "不发放：同一网络当天使用该邀请码注册的账号过多"),
            Map.entry("INVITEE_INACTIVE", "不发放：被邀请人账号已注销或被禁用"),
            Map.entry("INVITER_INACTIVE", "不发放：邀请人账号已注销或被禁用"),
            Map.entry("PENDING_LIMIT", "不发放：邀请人待发放的邀请奖励已达累计上限"),
            Map.entry("TOTAL_LIMIT", "不发放：邀请人累计获得的邀请奖励已达上限"),
            Map.entry("SELF_INVITE", "未发放：自己邀请自己"),
            Map.entry("SAME_DEVICE", "未发放：与邀请人同一设备"),
            Map.entry("DUPLICATE_DEVICE", "未发放：该设备已注册或已领过奖励"),
            Map.entry("DUPLICATE_PHONE", "未发放：该手机号已注册或已领过奖励"),
            Map.entry("BALANCE_LIMIT", "未发放：邀请人次数已达上限"));

    public record Inviter(long userId, String code) {}

    private final JdbcTemplate db;
    private final QuotaService quota;
    private final QuotaConfigService config;
    private final String baseUrl;

    public InviteService(JdbcTemplate db, QuotaService quota, QuotaConfigService config,
                         @Value("${app.quota.invite-base-url:}") String baseUrl) {
        this.db = db; this.quota = quota; this.config = config;
        this.baseUrl = baseUrl == null ? "" : baseUrl.trim().replaceAll("/+$", "");
    }

    public Inviter find(String raw) {
        String code = InviteCodes.normalize(raw);
        if (code == null) return null;
        List<Long> ids = db.queryForList("select q.user_id from user_quotas q join users u on u.id = q.user_id "
                + "where q.invite_code = ? and u.status = 'ACTIVE' and u.cancelled = false", Long.class, code);
        return ids.isEmpty() ? null : new Inviter(ids.get(0), code);
    }

    /** 未填写返回 null；填写但无效则拒绝本次注册。 */
    public Inviter resolveForRegister(String raw) {
        if (raw == null || raw.isBlank()) return null;
        Inviter i = find(raw);
        if (i == null) throw new ApiException(ErrorCode.INVALID_INVITE_CODE);
        return i;
    }

    /** 在注册事务内、新用户落库之后调用。通过防刷校验的邀请记为 PENDING，奖励等被邀请人首次成功测算后再发放。返回邀请结果状态。 */
    public String onRegistered(User invitee, Inviter inviter, String ip) {
        String device = invitee.getRegisterDeviceId();
        String status = null;
        if (inviter != null) {
            // 锁住邀请人账户，串行化同一邀请人名下的奖励判定
            db.queryForObject("select remaining from user_quotas where user_id = ? for update", Integer.class, inviter.userId());
            status = check(inviter.userId(), invitee);
            if (REWARDED.equals(status)) {
                // 注册事务在加锁前已建立快照，这里必须用当前读，才能看到其他注册刚提交的邀请
                List<String> held = db.queryForList("select status from invitations where inviter_id = ? "
                        + "and status in ('PENDING','DAILY_CAP','REWARDED') for update", String.class, inviter.userId());
                long rewarded = held.stream().filter(REWARDED::equals).count();
                QuotaDtos.Config cfg = config.get();
                if (rewarded >= cfg.inviteTotalCap()) status = "TOTAL_LIMIT";
                else status = held.size() - rewarded >= cfg.invitePendingCap() ? "PENDING_LIMIT" : PENDING;
            }
            db.update("insert into invitations (inviter_id, invitee_id, invite_code, status, reward, created_at, register_ip_bucket) values (?,?,?,?,?,?,?)",
                    inviter.userId(), invitee.getId(), inviter.code(), status, 0, Times.now(), QuotaService.ipBucket(ip));
            if (PENDING.equals(status)) {
                // 注册时即占用设备 / 手机号标记，避免同一设备在奖励发放前重复登记待发放邀请
                Long id = db.queryForObject("select id from invitations where invitee_id = ?", Long.class, invitee.getId());
                mark("DEVICE", device, id);
                mark("PHONE", invitee.getPhone(), id);
            } else {
                SecurityAuditLogger.log("INVITE_REWARD_DENIED", ip, invitee.getId(), invitee.getUsername(),
                        "/api/v1/auth/register", "inviter=" + inviter.userId() + ",reason=" + status);
            }
        }
        quota.rememberDevice(invitee.getId(), device);
        return status;
    }

    /**
     * 被邀请人完成一次成功测算后调用。幂等：只有状态仍为 PENDING / DAILY_CAP 的邀请会被结算，
     * 并用条件更新抢占结算权，并发调用只有一个能发放。失败不影响测算结果。
     */
    public void settleForInvitee(long inviteeId) {
        try {
            // 在结算事务之外查出邀请人：结算事务内的第一条语句必须是对邀请人账户行加锁，
            // 否则普通查询会先建立 REPEATABLE READ 快照，之后的统计看不到其他事务刚提交的奖励（N-01）。
            List<Long> inviterIds = db.queryForList("select inviter_id from invitations where invitee_id = ?", Long.class, inviteeId);
            if (inviterIds.isEmpty()) return;
            long lockedInviter = inviterIds.get(0);
            settleTx.executeWithoutResult(st -> settle(inviteeId, lockedInviter));
        } catch (RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(InviteService.class).warn("settle invite reward failed: {}", e.toString());
        }
    }

    private org.springframework.transaction.support.TransactionTemplate settleTx;

    @org.springframework.beans.factory.annotation.Autowired
    void setTransactionManager(org.springframework.transaction.PlatformTransactionManager tm) {
        this.settleTx = new org.springframework.transaction.support.TransactionTemplate(tm);
        this.settleTx.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    void settle(long inviteeId, long lockedInviter) {
        db.queryForObject("select remaining from user_quotas where user_id = ? for update", Integer.class, lockedInviter);
        List<Map<String, Object>> rows = db.queryForList("select id, inviter_id, invite_code, status, register_ip_bucket, created_at from invitations where invitee_id = ?", inviteeId);
        if (rows.isEmpty()) return;
        Map<String, Object> row = rows.get(0);
        String status = (String) row.get("status");
        if (!PENDING.equals(status) && !"DAILY_CAP".equals(status)) return;
        long id = ((Number) row.get("id")).longValue();
        long inviterId = ((Number) row.get("inviter_id")).longValue();
        if (inviterId != lockedInviter) return;

        String deny = null;
        Map<String, Object> iu = db.queryForMap("select status, cancelled from users where id = ?", inviteeId);
        Object cancelled = iu.get("cancelled");
        boolean isCancelled = Boolean.TRUE.equals(cancelled) || (cancelled instanceof Number n && n.intValue() != 0);
        if (!"ACTIVE".equals(iu.get("status")) || isCancelled) deny = "INVITEE_INACTIVE";
        if (deny == null) {
            Map<String, Object> ir = db.queryForMap("select status, cancelled from users where id = ?", inviterId);
            Object ic = ir.get("cancelled");
            boolean inviterCancelled = Boolean.TRUE.equals(ic) || (ic instanceof Number n && n.intValue() != 0);
            if (!"ACTIVE".equals(ir.get("status")) || inviterCancelled) deny = "INVITER_INACTIVE";
        }
        if (deny == null && overIpLimit(id, (String) row.get("invite_code"), (String) row.get("register_ip_bucket"), row.get("created_at"))) deny = "IP_LIMIT";
        if (deny == null) {
            Integer total = db.queryForObject("select count(*) from invitations where inviter_id = ? and status = 'REWARDED'", Integer.class, inviterId);
            if (total != null && total >= config.get().inviteTotalCap()) deny = "TOTAL_LIMIT";
        }
        if (deny != null) {
            db.update("update invitations set status = ?, reward = 0, settled_at = ? where id = ? and status in ('PENDING','DAILY_CAP')", deny, Times.now(), id);
            SecurityAuditLogger.log("INVITE_REWARD_DENIED", null, inviteeId, null, "invite:settle", "inviter=" + inviterId + ",reason=" + deny);
            return;
        }
        int cap = config.inviteDailyCap();
        java.time.LocalDate today = Times.now().toLocalDate();
        Integer granted = db.queryForObject("select count(*) from invitations where inviter_id = ? and status = 'REWARDED' and settled_at >= ? and settled_at < ?",
                Integer.class, inviterId, today.atStartOfDay(), today.plusDays(1).atStartOfDay());
        if (granted != null && granted >= cap) {
            // 顺延的待发奖励（PENDING + DAILY_CAP）累计超过上限时不再顺延，直接记为不发放
            Integer deferred = db.queryForObject("select count(*) from invitations where inviter_id = ? and status in ('PENDING','DAILY_CAP')",
                    Integer.class, inviterId);
            if (deferred != null && deferred > config.invitePendingCap()) {
                db.update("update invitations set status = 'PENDING_LIMIT', reward = 0, settled_at = ? where id = ? and status in ('PENDING','DAILY_CAP')", Times.now(), id);
                SecurityAuditLogger.log("INVITE_REWARD_DENIED", null, inviteeId, null, "invite:settle", "inviter=" + inviterId + ",reason=PENDING_LIMIT");
                return;
            }
            db.update("update invitations set status = 'DAILY_CAP' where id = ? and status in ('PENDING','DAILY_CAP')", id);
            return;
        }
        int claimed = db.update("update invitations set status = 'REWARDED', settled_at = ? where id = ? and status in ('PENDING','DAILY_CAP')", Times.now(), id);
        if (claimed != 1) return;
        int reward = config.get().inviteReward();
        if (!quota.reward(inviterId, reward, "invite:" + id)) {
            db.update("update invitations set status = 'BALANCE_LIMIT', reward = 0 where id = ?", id);
            return;
        }
        db.update("update invitations set reward = ? where id = ?", reward, id);
    }

    private boolean overIpLimit(long id, String code, String bucket, Object createdAt) {
        if (bucket == null || createdAt == null) return false;
        java.time.LocalDateTime t = createdAt instanceof java.sql.Timestamp ts ? ts.toLocalDateTime() : (java.time.LocalDateTime) createdAt;
        java.time.LocalDate d = t.toLocalDate();
        Integer earlier = db.queryForObject("select count(*) from invitations where invite_code = ? and register_ip_bucket = ? "
                + "and created_at >= ? and created_at < ? and id < ?", Integer.class, code, bucket, d.atStartOfDay(), d.plusDays(1).atStartOfDay(), id);
        return earlier != null && earlier >= IP_DAILY_SAME_CODE_LIMIT;
    }

    String check(long inviterId, User invitee) {
        if (invitee.getId() != null && inviterId == invitee.getId()) return "SELF_INVITE";
        Map<String, Object> inviter = db.queryForMap("select username, phone, register_device_id from users where id = ?", inviterId);
        String iPhone = (String) inviter.get("phone");
        String iDevice = (String) inviter.get("register_device_id");
        String phone = invitee.getPhone(), device = invitee.getRegisterDeviceId();
        if ((phone != null && phone.equals(iPhone)) || invitee.getUsername().equalsIgnoreCase((String) inviter.get("username"))) return "SELF_INVITE";
        long self = invitee.getId() == null ? -1L : invitee.getId();
        if (device != null) {
            if (device.equalsIgnoreCase(iDevice)
                    || exists("select count(*) from user_devices where user_id = ? and lower(device_id) = ?", inviterId, device.toLowerCase(Locale.ROOT)))
                return "SAME_DEVICE";
            if (marked("DEVICE", device)
                    || exists("select count(*) from user_devices where user_id <> ? and lower(device_id) = ?", self, device.toLowerCase(Locale.ROOT))
                    || exists("select count(*) from users where id <> ? and lower(register_device_id) = ?", self, device.toLowerCase(Locale.ROOT)))
                return "DUPLICATE_DEVICE";
        }
        if (phone != null && (marked("PHONE", phone) || exists("select count(*) from users where id <> ? and phone = ?", self, phone)))
            return "DUPLICATE_PHONE";
        return REWARDED;
    }

    private boolean exists(String sql, Object... args) {
        Integer n = db.queryForObject(sql, Integer.class, args);
        return n != null && n > 0;
    }

    private static String markHash(String type, String v) { return InviteCodes.sha256(type + ":" + v.trim().toLowerCase(Locale.ROOT)); }

    private boolean marked(String type, String v) {
        return exists("select count(*) from invite_reward_marks where mark_type = ? and mark_hash = ?", type, markHash(type, v));
    }

    private void mark(String type, String v, Long id) {
        if (v == null) return;
        db.update("insert into invite_reward_marks (mark_type, mark_hash, invitation_id, created_at) values (?,?,?,?)",
                type, markHash(type, v), id, Times.now());
    }

    public QuotaDtos.MyInvites mine(long userId) {
        quota.ensureAccount(userId);
        String code = quota.inviteCode(userId);
        // invitations.created_at 与被邀请人注册在同一事务内写入，即注册时间
        String path = "/register?invite=" + code;
        Map<String, Object> agg = db.queryForMap("select count(*) as c, coalesce(sum(reward), 0) as r from invitations where inviter_id = ? and status = ?",
                userId, REWARDED);
        List<QuotaDtos.Invitee> list = db.query("select u.username, i.status, i.reward, i.created_at from invitations i "
                + "join users u on u.id = i.invitee_id where i.inviter_id = ? and i.status in (?, ?, 'DAILY_CAP') order by i.id desc limit 100",
                (rs, n) -> new QuotaDtos.Invitee(mask(rs.getString("username")), rs.getString("status"), rs.getInt("reward"),
                        QuotaService.time(rs, "created_at")), userId, REWARDED, PENDING);
        return new QuotaDtos.MyInvites(code, baseUrl.isEmpty() ? null : baseUrl + path, path, config.get().inviteReward(),
                ((Number) agg.get("c")).longValue(), ((Number) agg.get("r")).longValue(), list);
    }

    static String mask(String s) {
        if (s == null || s.length() < 3) return "***";
        return s.substring(0, 2) + "***" + s.charAt(s.length() - 1);
    }
}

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
    public static final Map<String, String> STATUS = Map.of(
            REWARDED, "已发放",
            "SELF_INVITE", "未发放：自己邀请自己",
            "SAME_DEVICE", "未发放：与邀请人同一设备",
            "DUPLICATE_DEVICE", "未发放：该设备已注册或已领过奖励",
            "DUPLICATE_PHONE", "未发放：该手机号已注册或已领过奖励",
            "BALANCE_LIMIT", "未发放：邀请人次数已达上限");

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
                + "where q.invite_code = ? and u.status = 'ACTIVE'", Long.class, code);
        return ids.isEmpty() ? null : new Inviter(ids.get(0), code);
    }

    /** 未填写返回 null；填写但无效则拒绝本次注册。 */
    public Inviter resolveForRegister(String raw) {
        if (raw == null || raw.isBlank()) return null;
        Inviter i = find(raw);
        if (i == null) throw new ApiException(ErrorCode.INVALID_INVITE_CODE);
        return i;
    }

    /** 在注册事务内、新用户落库之后调用。返回邀请结果状态。 */
    public String onRegistered(User invitee, Inviter inviter, String ip) {
        String device = invitee.getRegisterDeviceId();
        String status = null;
        if (inviter != null) {
            // 锁住邀请人账户，串行化同一邀请人名下的奖励判定
            db.queryForObject("select remaining from user_quotas where user_id = ? for update", Integer.class, inviter.userId());
            status = check(inviter.userId(), invitee);
            int reward = REWARDED.equals(status) ? config.get().inviteReward() : 0;
            if (REWARDED.equals(status) && !quota.reward(inviter.userId(), reward, "invite:" + invitee.getId())) {
                status = "BALANCE_LIMIT";
                reward = 0;
            }
            db.update("insert into invitations (inviter_id, invitee_id, invite_code, status, reward, created_at) values (?,?,?,?,?,?)",
                    inviter.userId(), invitee.getId(), inviter.code(), status, reward, Times.now());
            if (REWARDED.equals(status)) {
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
                + "join users u on u.id = i.invitee_id where i.inviter_id = ? and i.status = ? order by i.id desc limit 100",
                (rs, n) -> new QuotaDtos.Invitee(mask(rs.getString("username")), rs.getString("status"), rs.getInt("reward"),
                        QuotaService.time(rs, "created_at")), userId, REWARDED);
        return new QuotaDtos.MyInvites(code, baseUrl.isEmpty() ? null : baseUrl + path, path, config.get().inviteReward(),
                ((Number) agg.get("c")).longValue(), ((Number) agg.get("r")).longValue(), list);
    }

    static String mask(String s) {
        if (s == null || s.length() < 3) return "***";
        return s.substring(0, 2) + "***" + s.charAt(s.length() - 1);
    }
}

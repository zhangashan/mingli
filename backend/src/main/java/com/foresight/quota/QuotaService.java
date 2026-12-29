package com.foresight.quota;

import com.foresight.domain.Times;
import com.foresight.dto.PageResult;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.service.AdminService;
import com.foresight.service.Paging;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.InetAddress;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** 次数账户与流水。所有余额变动都是单条条件 UPDATE，并在同一事务内写流水。 */
@Service
public class QuotaService {
    public static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    static final int MAX_BALANCE = 1_000_000;
    static final int MAX_ADJUST = 100_000;
    private static final int MAX_DEVICES_PER_USER = 20;

    public static final Map<String, String> REASONS = Map.of(
            "INITIAL_GRANT", "初始赠送",
            "READING", "测算消耗",
            "INVITE_REWARD", "邀请奖励",
            "ADMIN_ADJUST", "后台调整",
            "GIFT_CODE", "礼品码兑换",
            "CHECKIN", "每日签到");

    public record Subject(String type, String hash) {}

    private final JdbcTemplate db;
    private final QuotaConfigService config;
    private final AdminService admin;
    private final TransactionTemplate tx;
    private final TransactionTemplate freshTx;
    private volatile Clock clock = Clock.system(ZONE);

    public QuotaService(JdbcTemplate db, QuotaConfigService config, AdminService admin, PlatformTransactionManager tm) {
        this.db = db; this.config = config; this.admin = admin;
        this.tx = new TransactionTemplate(tm);
        this.freshTx = new TransactionTemplate(tm);
        this.freshTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** 供测试注入可控时钟。 */
    public void setClock(Clock c) { clock = c == null ? Clock.system(ZONE) : c.withZone(ZONE); }

    LocalDate today() { return LocalDate.now(clock); }

    /** 启动时为存量用户补发邀请码，并为通过初始化创建的账号（如首个管理员）开户。 */
    @EventListener(ApplicationReadyEvent.class)
    public void backfill() {
        for (Long id : db.queryForList("select u.id from users u left join user_quotas q on q.user_id = u.id "
                + "where q.user_id is null or q.invite_code is null", Long.class)) {
            ensureAccount(id);
        }
    }

    // ---------- 注册用户 ----------

    /** 注册事务内开户。 */
    public void openAccount(long userId) {
        int grant = config.get().initialQuota();
        LocalDateTime now = Times.now();
        db.update("insert into user_quotas (user_id, remaining, invite_code, created_at, updated_at) values (?,?,?,?,?)",
                userId, grant, freshCode(), now, now);
        ledger(userId, grant, grant, "INITIAL_GRANT", "register", null, null);
    }

    private String freshCode() {
        for (int i = 0; i < 10; i++) {
            String c = InviteCodes.generate();
            Integer n = db.queryForObject("select count(*) from user_quotas where invite_code = ?", Integer.class, c);
            if (n == null || n == 0) return c;
        }
        throw new IllegalStateException("invite code generation failed");
    }

    /** 保证账户与邀请码存在；须在调用方事务之外调用。 */
    public void ensureAccount(long userId) {
        List<String> rows = db.query("select invite_code from user_quotas where user_id = ?", (rs, i) -> rs.getString(1), userId);
        if (!rows.isEmpty() && rows.get(0) != null) return;
        for (int attempt = 0; attempt < 5; attempt++) {
            try {
                freshTx.executeWithoutResult(s -> {
                    Integer exists = db.queryForObject("select count(*) from users where id = ?", Integer.class, userId);
                    if (exists == null || exists == 0) throw new ApiException(ErrorCode.NOT_FOUND, "用户不存在");
                    Integer has = db.queryForObject("select count(*) from user_quotas where user_id = ?", Integer.class, userId);
                    if (has == null || has == 0) openAccount(userId);
                    else db.update("update user_quotas set invite_code = ? where user_id = ? and invite_code is null", freshCode(), userId);
                });
                return;
            } catch (DuplicateKeyException | PessimisticLockingFailureException e) {
                // 并发开户或邀请码碰撞，重试
            }
        }
        throw new ApiException(ErrorCode.INTERNAL);
    }

    public int balance(long userId) {
        List<Integer> r = db.queryForList("select remaining from user_quotas where user_id = ?", Integer.class, userId);
        if (r.isEmpty()) throw new ApiException(ErrorCode.NOT_FOUND, "用户不存在");
        return r.get(0);
    }

    public String inviteCode(long userId) {
        return db.queryForObject("select invite_code from user_quotas where user_id = ?", String.class, userId);
    }

    /** 原子扣减 1 次。 */
    public int deduct(long userId, String ref) {
        return tx.execute(s -> {
            int n = db.update("update user_quotas set remaining = remaining - 1, updated_at = ? where user_id = ? and remaining > 0",
                    Times.now(), userId);
            if (n == 0) throw new ApiException(ErrorCode.QUOTA_EXHAUSTED);
            int after = lockedBalance(userId);
            ledger(userId, -1, after, "READING", ref, null, null);
            return after;
        });
    }

    /** 原子扣减 amount 次（amount ≥ 1），余额不足时不扣。 */
    public int deduct(long userId, int amount, String ref, String note) {
        if (amount < 1) throw new IllegalArgumentException("amount");
        return tx.execute(s -> {
            int n = db.update("update user_quotas set remaining = remaining - ?, updated_at = ? where user_id = ? and remaining >= ?",
                    amount, Times.now(), userId, amount);
            if (n == 0) throw new ApiException(ErrorCode.QUOTA_EXHAUSTED);
            int after = lockedBalance(userId);
            ledger(userId, -amount, after, "READING", ref, note, null);
            return after;
        });
    }

    /** 在调用方事务内锁住该用户的次数账户，串行化同一用户的计费判断。 */
    public void lockAccount(long userId) { lockedBalance(userId); }

    /** 在调用方事务内锁住游客计数行。 */
    public void lockGuest(List<Subject> subjects) {
        LocalDate d = today();
        for (Subject s : subjects) db.queryForList("select used_count from guest_quota_usage "
                + "where usage_date = ? and subject_type = ? and subject_hash = ? for update", Integer.class, d, s.type(), s.hash());
    }

    int credit(long userId, int delta, String reason, String ref, String note, Long operator) {
        return tx.execute(s -> {
            int n = db.update("update user_quotas set remaining = remaining + ?, updated_at = ? "
                    + "where user_id = ? and remaining + ? >= 0 and remaining + ? <= ?",
                    delta, Times.now(), userId, delta, delta, MAX_BALANCE);
            if (n == 0) throw ApiException.invalid("delta", "调整后的次数须在 0–" + MAX_BALANCE + " 之间");
            int after = lockedBalance(userId);
            ledger(userId, delta, after, reason, ref, note, operator);
            return after;
        });
    }

    /** 礼品码兑换入账，须在兑换事务内调用；超过余额上限时抛出异常使整个兑换回滚。 */
    public int grantGift(long userId, int amount, String ref) {
        return credit(userId, amount, "GIFT_CODE", ref, null, null);
    }

    /** 签到奖励入账（调用方事务内）；奖励为 0 或已达上限时不写流水，返回当前余额。 */
    public int grantCheckin(long userId, int amount, String ref) {
        if (amount > 0) {
            int n = db.update("update user_quotas set remaining = remaining + ?, updated_at = ? where user_id = ? and remaining + ? <= ?",
                    amount, Times.now(), userId, amount, MAX_BALANCE);
            if (n > 0) ledger(userId, amount, lockedBalance(userId), "CHECKIN", ref, null, null);
        }
        return balance(userId);
    }

    /** 奖励入账；账户已达上限时不入账并返回 false，不阻断注册。 */
    boolean reward(long userId, int amount, String ref) {
        if (amount <= 0) return true;
        int n = db.update("update user_quotas set remaining = remaining + ?, updated_at = ? where user_id = ? and remaining + ? <= ?",
                amount, Times.now(), userId, amount, MAX_BALANCE);
        if (n == 0) return false;
        ledger(userId, amount, lockedBalance(userId), "INVITE_REWARD", ref, null, null);
        return true;
    }

    public int adjust(long adminId, long userId, QuotaDtos.Adjust req, String ip) {
        if (req == null || req.delta() == null || req.delta() == 0) throw ApiException.invalid("delta", "请填写非零的调整次数");
        if (req.delta() > MAX_ADJUST || req.delta() < -MAX_ADJUST) throw ApiException.invalid("delta", "单次调整不能超过 " + MAX_ADJUST + " 次");
        String reason = req.reason() == null ? "" : req.reason().trim();
        if (reason.isEmpty()) throw ApiException.invalid("reason", "请填写调整原因");
        if (reason.length() > 200) throw ApiException.invalid("reason", "调整原因不能超过200个字符");
        if (adminId == userId) throw new ApiException(ErrorCode.QUOTA_SELF_ADJUST, "不能调整自己账号的次数");
        String requestId = req.requestId() == null ? null : req.requestId().trim();
        if (requestId != null && (requestId.isEmpty() || !requestId.matches("[A-Za-z0-9_-]{8,64}")))
            throw ApiException.invalid("requestId", "requestId 须为 8–64 位字母、数字、下划线或短横线");
        ensureAccount(userId);
        return tx.execute(s -> {
            db.queryForObject("select remaining from user_quotas where user_id = ? for update", Integer.class, userId);
            if (requestId != null) {
                Integer dup = db.queryForObject("select count(*) from quota_ledger where reason = 'ADMIN_ADJUST' and operator_id = ? and ref = ?",
                        Integer.class, adminId, "req:" + requestId);
                if (dup != null && dup > 0) return balance(userId);
            } else {
                // 未提供 requestId 时，同一管理员对同一用户在 10 秒内提交完全相同的调整视为重复提交
                Integer dup = db.queryForObject("select count(*) from quota_ledger where reason = 'ADMIN_ADJUST' and operator_id = ? and user_id = ? "
                        + "and delta = ? and note = ? and created_at >= ?", Integer.class, adminId, userId, req.delta(), reason, Times.now().minusSeconds(10));
                if (dup != null && dup > 0) return balance(userId);
            }
            int after = credit(userId, req.delta(), "ADMIN_ADJUST", requestId == null ? "admin:" + adminId : "req:" + requestId, reason, adminId);
            admin.audit(adminId, "ADJUST_QUOTA", "USER", String.valueOf(userId), ip,
                    "delta=" + req.delta() + ",after=" + after + ",reason=" + reason);
            return after;
        });
    }

    private int lockedBalance(long userId) {
        return db.queryForObject("select remaining from user_quotas where user_id = ? for update", Integer.class, userId);
    }

    private void ledger(long userId, int delta, int after, String reason, String ref, String note, Long operator) {
        db.update("insert into quota_ledger (user_id, delta, balance_after, reason, ref, note, operator_id, created_at) values (?,?,?,?,?,?,?,?)",
                userId, delta, after, reason, ref, note, operator, Times.now());
    }

    private static Long nullableLong(ResultSet rs, String col) throws SQLException {
        long v = rs.getLong(col);
        return rs.wasNull() ? null : v;
    }

    static String time(ResultSet rs, String col) throws SQLException {
        return Times.format(rs.getObject(col, LocalDateTime.class));
    }

    private static String reasonText(String r) { return REASONS.getOrDefault(r, r); }

    /** 用户自己的流水；后台操作人及其内部备注不外露。 */
    /** 用户侧流水不返回管理员调整与邀请奖励的 ref/note，避免暴露被邀请人的内部标识。 */
    private static boolean hiddenRef(String reason) { return "ADMIN_ADJUST".equals(reason) || "INVITE_REWARD".equals(reason); }

    public PageResult<QuotaDtos.LedgerEntry> myLedger(long userId, Integer page, Integer size) {
        PageRequest pr = Paging.of(page, size, Sort.unsorted());
        if (pr.getOffset() > 1_000_000) throw ApiException.invalid("page", "page 过大");
        long total = db.queryForObject("select count(*) from quota_ledger where user_id = ?", Long.class, userId);
        List<QuotaDtos.LedgerEntry> list = db.query(
                "select id, delta, balance_after, reason, ref, note, created_at from quota_ledger where user_id = ? order by id desc limit ? offset ?",
                (rs, i) -> {
                    String reason = rs.getString("reason");
                    return new QuotaDtos.LedgerEntry(rs.getLong("id"), rs.getInt("delta"), rs.getInt("balance_after"), reason,
                            reasonText(reason), hiddenRef(reason) ? null : rs.getString("ref"),
                            hiddenRef(reason) ? null : rs.getString("note"), time(rs, "created_at"));
                }, userId, pr.getPageSize(), pr.getOffset());
        return new PageResult<>(list, pr.getPageNumber() + 1, pr.getPageSize(), total);
    }

    List<QuotaDtos.AdminLedgerEntry> adminLedger(long userId, int limit) {
        return db.query("select id, delta, balance_after, reason, ref, note, operator_id, created_at from quota_ledger "
                + "where user_id = ? order by id desc limit ?",
                (rs, i) -> new QuotaDtos.AdminLedgerEntry(rs.getLong("id"), rs.getInt("delta"), rs.getInt("balance_after"),
                        rs.getString("reason"), reasonText(rs.getString("reason")), rs.getString("ref"), rs.getString("note"),
                        nullableLong(rs, "operator_id"), time(rs, "created_at")), userId, limit);
    }

    // ---------- 设备记录 ----------

    public void rememberDevice(long userId, String deviceId) {
        if (deviceId == null) return;
        Integer n = db.queryForObject("select count(*) from user_devices where user_id = ? and device_id = ?", Integer.class, userId, deviceId);
        if (n != null && n > 0) return;
        Integer total = db.queryForObject("select count(*) from user_devices where user_id = ?", Integer.class, userId);
        if (total != null && total >= MAX_DEVICES_PER_USER) return;
        db.update("insert into user_devices (user_id, device_id, created_at) values (?,?,?) on duplicate key update device_id = device_id",
                userId, deviceId, Times.now());
    }

    // ---------- 游客 ----------

    /** 计数维度：IP 必计，提供了设备标识时再计设备，设备与 IP 各有独立的每日上限，任一维度用尽即拒绝。IP 固定排第一，避免交叉加锁。 */
    public static List<Subject> subjects(String ip, String deviceId) {
        List<Subject> out = new ArrayList<>(2);
        out.add(new Subject("IP", InviteCodes.sha256("ip:" + ipBucket(ip))));
        if (deviceId != null) out.add(new Subject("DEVICE", InviteCodes.sha256("device:" + deviceId.toLowerCase(java.util.Locale.ROOT))));
        return out;
    }

    /** IPv6 按 /64 归并，防止同一网段内轮换地址。 */
    public static String ipBucket(String ip) {
        if (ip == null || ip.isBlank()) return "unknown";
        String s = ip.trim();
        if (s.indexOf(':') < 0 || !s.matches("^[0-9a-fA-F:.]{2,45}$")) return s;
        try {
            byte[] b = InetAddress.getByName(s).getAddress();
            if (b.length != 16) return InetAddress.getByAddress(b).getHostAddress();
            return java.util.HexFormat.of().formatHex(b, 0, 8) + "/64";
        } catch (Exception e) { return s; }
    }

    /** 各计数维度的每日上限：设备按 quota_guest_daily，IP 按 quota_guest_ip_daily。 */
    public record GuestLimits(int deviceDaily, int ipDaily) {
        int of(Subject s) { return "DEVICE".equals(s.type()) ? deviceDaily : ipDaily; }
    }

    /** 游客剩余次数 = 各维度剩余的最小值。 */
    public int guestRemaining(List<Subject> subjects, GuestLimits limits) {
        LocalDate d = today();
        int left = Integer.MAX_VALUE;
        for (Subject s : subjects) {
            List<Integer> r = db.queryForList("select used_count from guest_quota_usage where usage_date = ? and subject_type = ? and subject_hash = ?",
                    Integer.class, d, s.type(), s.hash());
            int used = r.isEmpty() ? 0 : r.get(0);
            left = Math.min(left, Math.max(0, limits.of(s) - used));
        }
        return left == Integer.MAX_VALUE ? 0 : left;
    }

    public String guestResetAt() { return Times.format(today().plusDays(1).atStartOfDay()); }

    /** 在调用方事务前建好计数行，减少扣减事务内的插入竞争。 */
    public void ensureGuestRows(List<Subject> subjects) {
        LocalDate d = today();
        for (Subject s : subjects) insertGuestRow(d, s);
    }

    private void insertGuestRow(LocalDate d, Subject s) {
        db.update("insert into guest_quota_usage (usage_date, subject_type, subject_hash, used_count) values (?,?,?,0) "
                + "on duplicate key update used_count = used_count", d, s.type(), s.hash());
    }

    public int deductGuest(List<Subject> subjects, GuestLimits limits) { return deductGuest(subjects, limits, 1); }

    public int deductGuest(List<Subject> subjects, GuestLimits limits, int amount) {
        if (amount < 1) throw new IllegalArgumentException("amount");
        return tx.execute(st -> {
            LocalDate d = today();
            int left = Integer.MAX_VALUE;
            for (Subject s : subjects) {
                int limit = limits.of(s);
                String sql = "update guest_quota_usage set used_count = used_count + ? "
                        + "where usage_date = ? and subject_type = ? and subject_hash = ? and used_count + ? <= ?";
                int n = db.update(sql, amount, d, s.type(), s.hash(), amount, limit);
                if (n == 0) {
                    // 极少数情况下恰逢跨日，计数行尚未建立
                    Integer has = db.queryForObject("select count(*) from guest_quota_usage where usage_date = ? and subject_type = ? and subject_hash = ?",
                            Integer.class, d, s.type(), s.hash());
                    if ((has == null || has == 0) && limit >= amount) {
                        insertGuestRow(d, s);
                        n = db.update(sql, amount, d, s.type(), s.hash(), amount, limit);
                    }
                    if (n == 0) throw new ApiException(ErrorCode.GUEST_QUOTA_EXHAUSTED);
                }
                int used = db.queryForObject("select used_count from guest_quota_usage "
                        + "where usage_date = ? and subject_type = ? and subject_hash = ? for update", Integer.class, d, s.type(), s.hash());
                left = Math.min(left, Math.max(0, limit - used));
            }
            return left == Integer.MAX_VALUE ? 0 : left;
        });
    }

    @Scheduled(cron = "0 30 3 * * ?", zone = "Asia/Shanghai")
    public void cleanupGuests() {
        db.update("delete from guest_quota_usage where usage_date < ?", today().minusDays(7));
    }
}

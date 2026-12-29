package com.foresight.admin;

import com.foresight.domain.Times;
import com.foresight.entity.User;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.quota.QuotaService;
import com.foresight.service.AdminService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.SecureRandom;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Pattern;

/**
 * 礼品码：管理端增查停用与兑换记录；用户端兑换。
 * 兑换在一个事务内完成：先插入兑换记录（唯一约束防同一用户重复兑换），再用条件 UPDATE 原子占用次数，最后给用户加次数并写 quota_ledger（GIFT_CODE）。
 */
@Service
public class GiftCodeService {
    public static final Set<String> TYPES = Set.of("UNIVERSAL", "SINGLE", "MULTI");
    static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    static final int GENERATED_LENGTH = 16;
    static final int MAX_QUANTITY = 500;
    static final int MAX_GRANT = 100_000;
    private static final Pattern CUSTOM = Pattern.compile("^[A-Z0-9_-]{8,32}$");
    private static final SecureRandom RND = new SecureRandom();

    private final JdbcTemplate db;
    private final QuotaService quota;
    private final AdminService admin;
    private final TransactionTemplate tx;

    public GiftCodeService(JdbcTemplate db, QuotaService quota, AdminService admin, PlatformTransactionManager tm) {
        this.db = db; this.quota = quota; this.admin = admin; this.tx = new TransactionTemplate(tm);
    }

    public record GiftCodeView(long id, String code, String type, int grantQuota, Integer maxRedemptions, int redeemedCount,
                               String validFrom, String validTo, String status, String remark, String createdBy, String createdAt) {}

    /** 数值字段只接受 JSON 整数，小数或字符串返回 400。 */
    public record CreateRequest(String type, String code,
                                @com.fasterxml.jackson.databind.annotation.JsonDeserialize(using = com.foresight.quota.QuotaDtos.StrictIntDeserializer.class) Integer grantQuota,
                                @com.fasterxml.jackson.databind.annotation.JsonDeserialize(using = com.foresight.quota.QuotaDtos.StrictIntDeserializer.class) Integer maxRedemptions,
                                String validFrom, String validTo, String remark,
                                @com.fasterxml.jackson.databind.annotation.JsonDeserialize(using = com.foresight.quota.QuotaDtos.StrictIntDeserializer.class) Integer quantity) {}

    public record RedemptionView(long id, long giftCodeId, String code, long userId, String username, String nickname,
                                 int grantQuota, String redeemedAt) {}

    public record RedeemRequest(String code) {}
    public record RedeemResult(int grantQuota, int remaining) {}

    // ---------- 管理端 ----------

    private static final String SELECT = "select g.*, u.username as creator from gift_codes g left join users u on u.id = g.created_by";

    private record Row(long id, String code, String type, int grant, Integer max, int used, LocalDateTime from, LocalDateTime to,
                       String status, String remark, String creator, LocalDateTime created) {}

    private static Row row(ResultSet rs) throws SQLException {
        int max = rs.getInt("max_redemptions");
        Integer m = rs.wasNull() ? null : max;
        return new Row(rs.getLong("id"), rs.getString("code"), rs.getString("type"), rs.getInt("grant_quota"), m,
                rs.getInt("redeemed_count"), rs.getObject("valid_from", LocalDateTime.class), rs.getObject("valid_to", LocalDateTime.class),
                rs.getString("status"), rs.getString("remark"), rs.getString("creator"), rs.getObject("created_at", LocalDateTime.class));
    }

    static String effectiveStatus(String stored, LocalDateTime to, Integer max, int used, LocalDateTime now) {
        if ("DISABLED".equals(stored)) return "DISABLED";
        if (to != null && now.isAfter(to)) return "EXPIRED";
        if (max != null && used >= max) return "EXHAUSTED";
        return "ACTIVE";
    }

    private static GiftCodeView view(Row r, LocalDateTime now) {
        return new GiftCodeView(r.id(), r.code(), r.type(), r.grant(), r.max(), r.used(), Times.format(r.from()), Times.format(r.to()),
                effectiveStatus(r.status(), r.to(), r.max(), r.used(), now), r.remark() == null ? "" : r.remark(), r.creator(), Times.format(r.created()));
    }

    public AdminPages.Page<GiftCodeView> list(String keyword, String type, String status, Integer page, Integer size) {
        int[] p = AdminPages.page(page, size);
        LocalDateTime now = Times.now();
        StringBuilder where = new StringBuilder(" where 1=1");
        List<Object> args = new ArrayList<>();
        String kw = AdminPages.like(keyword);
        if (kw != null) {
            where.append(" and (lower(g.code) like ? escape '!' or lower(g.remark) like ? escape '!')");
            args.add(kw); args.add(kw);
        }
        if (type != null && !type.isBlank()) {
            String t = type.trim().toUpperCase(Locale.ROOT);
            if (!TYPES.contains(t)) throw ApiException.invalid("type", "type 须为 UNIVERSAL、SINGLE 或 MULTI");
            where.append(" and g.type = ?"); args.add(t);
        }
        if (status != null && !status.isBlank()) {
            String s = status.trim().toUpperCase(Locale.ROOT);
            switch (s) {
                case "DISABLED" -> where.append(" and g.status = 'DISABLED'");
                case "EXPIRED" -> { where.append(" and g.status <> 'DISABLED' and g.valid_to is not null and g.valid_to < ?"); args.add(now); }
                case "EXHAUSTED" -> {
                    where.append(" and g.status <> 'DISABLED' and (g.valid_to is null or g.valid_to >= ?)"
                            + " and g.max_redemptions is not null and g.redeemed_count >= g.max_redemptions");
                    args.add(now);
                }
                case "ACTIVE" -> {
                    where.append(" and g.status <> 'DISABLED' and (g.valid_to is null or g.valid_to >= ?)"
                            + " and (g.max_redemptions is null or g.redeemed_count < g.max_redemptions)");
                    args.add(now);
                }
                default -> throw ApiException.invalid("status", "status 须为 ACTIVE、DISABLED、EXPIRED 或 EXHAUSTED");
            }
        }
        long total = db.queryForObject("select count(*) from gift_codes g" + where, Long.class, args.toArray());
        args.add(p[1]); args.add((long) p[0] * p[1]);
        List<Row> rows = db.query(SELECT + where + " order by g.id desc limit ? offset ?", (rs, n) -> row(rs), args.toArray());
        return new AdminPages.Page<>(rows.stream().map(r -> view(r, now)).toList(), total, p[0], p[1]);
    }

    private GiftCodeView byId(long id) {
        LocalDateTime now = Times.now();
        return db.query(SELECT + " where g.id = ?", (rs, n) -> row(rs), id).stream().map(r -> view(r, now)).findFirst()
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "礼品码不存在"));
    }

    static LocalDateTime parseTime(String raw, String field) {
        if (raw == null || raw.isBlank()) return null;
        String s = raw.trim();
        try {
            if (s.length() == 10) {
                LocalDate d = com.foresight.service.DateBounds.check(LocalDate.parse(s), field);
                return field.equals("validTo") ? d.atTime(23, 59, 59) : d.atStartOfDay();
            }
            if (s.endsWith("Z") || s.matches(".*[+-]\\d{2}:?\\d{2}$")) {
                String t = s;
                if (t.matches(".*[+-]\\d{4}$")) t = t.substring(0, t.length() - 2) + ":" + t.substring(t.length() - 2);
                return com.foresight.service.DateBounds.check(OffsetDateTime.parse(t).withOffsetSameInstant(Times.BEIJING).toLocalDateTime().withNano(0), field);
            }
            return com.foresight.service.DateBounds.check(LocalDateTime.parse(s.replace(' ', 'T'), DateTimeFormatter.ISO_LOCAL_DATE_TIME).withNano(0), field);
        } catch (java.time.DateTimeException e) {
            throw ApiException.invalid(field, field + " 时间格式错误");
        }
    }

    public List<GiftCodeView> create(User adminUser, CreateRequest req, String ip) {
        if (req == null) throw ApiException.invalid("body", "请提供礼品码信息");
        String type = req.type() == null ? "" : req.type().trim().toUpperCase(Locale.ROOT);
        if (!TYPES.contains(type)) throw ApiException.invalid("type", "type 须为 UNIVERSAL、SINGLE 或 MULTI");
        if (req.grantQuota() == null || req.grantQuota() <= 0 || req.grantQuota() > MAX_GRANT)
            throw ApiException.invalid("grantQuota", "赠送次数须为 1–" + MAX_GRANT + " 的整数");
        Integer max = req.maxRedemptions();
        if ("SINGLE".equals(type)) max = 1;
        else if ("MULTI".equals(type)) {
            if (max == null || max <= 0 || max > 1_000_000) throw ApiException.invalid("maxRedemptions", "多次码须填写 1–1000000 的可用总次数");
        } else if (max != null && (max <= 0 || max > 1_000_000)) {
            throw ApiException.invalid("maxRedemptions", "可用总次数须为 1–1000000 的整数，或留空表示不限");
        }
        LocalDateTime from = parseTime(req.validFrom(), "validFrom");
        LocalDateTime to = parseTime(req.validTo(), "validTo");
        if (from != null && to != null && from.isAfter(to)) throw ApiException.invalid("validFrom", "有效期开始时间不能晚于结束时间");
        String remark = req.remark() == null ? null : req.remark().trim();
        if (remark != null && remark.length() > 255) throw ApiException.invalid("remark", "备注不能超过255个字符");
        String custom = req.code() == null ? "" : req.code().trim().toUpperCase(Locale.ROOT);
        int quantity = 1;
        if (custom.isEmpty()) {
            quantity = req.quantity() == null ? 1 : req.quantity();
            if (quantity < 1 || quantity > MAX_QUANTITY) throw ApiException.invalid("quantity", "生成数量须为 1–" + MAX_QUANTITY);
        } else if (!CUSTOM.matcher(custom).matches()) {
            throw ApiException.invalid("code", "自定义码须为 8–32 位字母、数字、下划线或短横线");
        }
        final Integer fmax = max;
        final int fq = quantity;
        List<Long> ids = tx.execute(st -> {
            List<Long> out = new ArrayList<>();
            LocalDateTime now = Times.now();
            for (int i = 0; i < fq; i++) {
                String code = custom.isEmpty() ? freshCode() : custom;
                try {
                    db.update("insert into gift_codes (code, type, grant_quota, max_redemptions, redeemed_count, valid_from, valid_to, status, remark, created_by, created_at, updated_at) "
                                    + "values (?,?,?,?,0,?,?,'ACTIVE',?,?,?,?)",
                            code, type, req.grantQuota(), fmax, from, to, remark, adminUser.getId(), now, now);
                } catch (DuplicateKeyException e) {
                    throw ApiException.invalid("code", "礼品码已存在");
                }
                out.add(db.queryForObject("select id from gift_codes where code = ?", Long.class, code));
            }
            admin.audit(adminUser.getId(), "CREATE_GIFT_CODE", "GIFT_CODE", out.size() == 1 ? String.valueOf(out.get(0)) : out.get(0) + "-" + out.get(out.size() - 1),
                    ip, "type=" + type + ",quantity=" + out.size() + ",grantQuota=" + req.grantQuota() + ",maxRedemptions=" + fmax);
            return out;
        });
        return ids.stream().map(this::byId).toList();
    }

    private String freshCode() {
        for (int i = 0; i < 20; i++) {
            StringBuilder sb = new StringBuilder(GENERATED_LENGTH);
            for (int j = 0; j < GENERATED_LENGTH; j++) sb.append(ALPHABET.charAt(RND.nextInt(ALPHABET.length())));
            String c = sb.toString();
            Integer n = db.queryForObject("select count(*) from gift_codes where code = ?", Integer.class, c);
            if (n == null || n == 0) return c;
        }
        throw new ApiException(ErrorCode.INTERNAL);
    }

    public GiftCodeView disable(User adminUser, long id, String ip) {
        tx.executeWithoutResult(st -> {
            int n = db.update("update gift_codes set status = 'DISABLED', updated_at = ? where id = ? and status <> 'DISABLED'", Times.now(), id);
            Integer exists = db.queryForObject("select count(*) from gift_codes where id = ?", Integer.class, id);
            if (exists == null || exists == 0) throw new ApiException(ErrorCode.NOT_FOUND, "礼品码不存在");
            if (n > 0) admin.audit(adminUser.getId(), "DISABLE_GIFT_CODE", "GIFT_CODE", String.valueOf(id), ip, "disabled");
        });
        return byId(id);
    }

    public AdminPages.Page<RedemptionView> redemptions(long id, Integer page, Integer size) {
        int[] p = AdminPages.page(page, size);
        Integer exists = db.queryForObject("select count(*) from gift_codes where id = ?", Integer.class, id);
        if (exists == null || exists == 0) throw new ApiException(ErrorCode.NOT_FOUND, "礼品码不存在");
        long total = db.queryForObject("select count(*) from gift_code_redemptions where gift_code_id = ?", Long.class, id);
        List<RedemptionView> list = db.query("select r.id, r.gift_code_id, g.code, r.user_id, u.username, u.nickname, r.grant_quota, r.redeemed_at "
                        + "from gift_code_redemptions r join gift_codes g on g.id = r.gift_code_id left join users u on u.id = r.user_id "
                        + "where r.gift_code_id = ? order by r.id desc limit ? offset ?",
                (rs, n) -> new RedemptionView(rs.getLong("id"), rs.getLong("gift_code_id"), rs.getString("code"), rs.getLong("user_id"),
                        rs.getString("username"), rs.getString("nickname"), rs.getInt("grant_quota"),
                        Times.format(rs.getObject("redeemed_at", LocalDateTime.class))),
                id, p[1], (long) p[0] * p[1]);
        return new AdminPages.Page<>(list, total, p[0], p[1]);
    }

    // ---------- 用户端 ----------

    /** 所有失败原因统一返回 400 / 40007 与同一提示，避免泄露礼品码是否存在。 */
    private static ApiException invalidCode() { return new ApiException(ErrorCode.GIFT_CODE_INVALID); }

    public RedeemResult redeem(long userId, String raw) {
        String code = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        if (code.isEmpty() || code.length() > 32) throw invalidCode();
        quota.ensureAccount(userId);
        return tx.execute(st -> {
            List<Row> found = db.query(SELECT + " where g.code = ?", (rs, n) -> row(rs), code);
            if (found.isEmpty()) throw invalidCode();
            Row g = found.get(0);
            LocalDateTime now = Times.now();
            if (!"ACTIVE".equals(effectiveStatus(g.status(), g.to(), g.max(), g.used(), now))) throw invalidCode();
            // 管理员不能兑换自己创建的礼品码
            Integer own = db.queryForObject("select count(*) from gift_codes g join users u on u.id = g.created_by "
                    + "where g.id = ? and g.created_by = ? and u.role = 'ADMIN'", Integer.class, g.id(), userId);
            if (own != null && own > 0) throw invalidCode();
            if (g.from() != null && now.isBefore(g.from())) throw invalidCode();
            try {
                db.update("insert into gift_code_redemptions (gift_code_id, user_id, grant_quota, redeemed_at) values (?,?,?,?)",
                        g.id(), userId, g.grant(), now);
            } catch (DuplicateKeyException e) {
                throw invalidCode();
            }
            int n = db.update("update gift_codes set redeemed_count = redeemed_count + 1, updated_at = ? where id = ? and status = 'ACTIVE' "
                            + "and (max_redemptions is null or redeemed_count < max_redemptions) "
                            + "and (valid_from is null or valid_from <= ?) and (valid_to is null or valid_to >= ?)",
                    now, g.id(), now, now);
            if (n == 0) throw invalidCode();
            int remaining = quota.grantGift(userId, g.grant(), "gift:" + g.id());
            return new RedeemResult(g.grant(), remaining);
        });
    }
}

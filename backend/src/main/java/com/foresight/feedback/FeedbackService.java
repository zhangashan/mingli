package com.foresight.feedback;

import com.foresight.domain.Times;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.quota.InviteCodes;
import com.foresight.quota.QuotaService;
import com.foresight.security.Caller;
import com.foresight.service.AdminService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.*;

/**
 * 留言反馈（私信式，不公开展示）。
 * 限流：同一登录用户、同一设备、同一 IP（IPv6 按 /64）在北京时间自然日内各最多 5 条；全站每天最多 2000 条。
 * 日志只记录留言 ID、类型与提交者类别，不记录 content 与 contact 原文。
 */
@Service
public class FeedbackService {
    public static final int DAILY_PER_SUBJECT = 5;
    public static final int CONTENT_MAX = 1000;
    public static final int CONTACT_MAX = 100;
    public static final int ADMIN_NOTE_MAX = 1000;
    static final List<String> TYPES = List.of("SUGGESTION", "BUG", "OTHER");
    static final List<String> STATUSES = List.of("NEW", "HANDLED");
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(FeedbackService.class);

    private final JdbcTemplate db;
    private final AdminService admin;
    private final int globalDaily;

    public FeedbackService(JdbcTemplate db, AdminService admin, @Value("${app.feedback.global-daily-limit:2000}") int globalDaily) {
        this.db = db; this.admin = admin; this.globalDaily = globalDaily;
    }

    public record SubmitRequest(String type, String content, String contact) {}
    public record SubmitResult(long id, String type, String status, String createdAt) {}
    public record MyItem(long id, String type, String content, String contact, String status, String createdAt, String handledAt) {}
    public record AdminItem(long id, Long userId, String submitter, String type, String content, String contact, String status,
                            String adminNote, Long handledBy, String handledByName, String handledAt, String ip, String createdAt) {}
    public record AdminPage(List<AdminItem> list, List<AdminItem> items, long total, int page, int size) {}
    public record UpdateRequest(String status, String adminNote) {}

    // ---------- 文本校验 ----------

    static int codePoints(String s) { return s.codePointCount(0, s.length()); }

    /** 控制字符（换行、回车、制表除外）、零宽字符、双向控制符、BOM 等不可见格式字符。 */
    static boolean forbidden(int cp) {
        if (cp == '\n' || cp == '\r' || cp == '\t') return false;
        if (Character.isISOControl(cp)) return true;
        int type = Character.getType(cp);
        if (type == Character.FORMAT || type == Character.SURROGATE || type == Character.LINE_SEPARATOR || type == Character.PARAGRAPH_SEPARATOR) return true;
        return cp == 0x00AD || cp == 0x034F || cp == 0x061C || cp == 0x180E || (cp >= 0x200B && cp <= 0x200F)
                || (cp >= 0x202A && cp <= 0x202E) || (cp >= 0x2060 && cp <= 0x2064) || (cp >= 0x2066 && cp <= 0x2069) || cp == 0xFEFF;
    }

    static String clean(String raw, String field, String label, int max, boolean required) {
        String s = raw == null ? "" : raw.replace("\r\n", "\n").strip();
        if (s.isEmpty()) {
            if (required) throw ApiException.invalid(field, "请填写" + label);
            return null;
        }
        if (codePoints(s) > max) throw ApiException.invalid(field, label + "不能超过" + max + "字");
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            if (forbidden(cp)) throw ApiException.invalid(field, label + "包含不支持的字符");
            i += Character.charCount(cp);
        }
        return s;
    }

    // ---------- 提交 ----------

    private static LocalDateTime dayStart() { return LocalDate.now(QuotaService.ZONE).atStartOfDay(); }

    private int count(String where, Object... args) {
        Integer n = db.queryForObject("select count(*) from feedback where created_at >= ? and " + where, Integer.class, args);
        return n == null ? 0 : n;
    }

    @Transactional
    public SubmitResult submit(Caller c, String deviceHeader, String ip, SubmitRequest req) {
        if (req == null) throw ApiException.invalid("content", "请填写留言内容");
        String type = req.type() == null ? "" : req.type().trim().toUpperCase(Locale.ROOT);
        if (!TYPES.contains(type)) throw ApiException.invalid("type", "留言类型须为 SUGGESTION、BUG 或 OTHER");
        String content = clean(req.content(), "content", "留言内容", CONTENT_MAX, true);
        String contact = clean(req.contact(), "contact", "联系方式", CONTACT_MAX, false);
        String device = InviteCodes.device(deviceHeader);
        String ipKey = ip == null ? null : QuotaService.ipBucket(ip);
        LocalDateTime start = dayStart();
        Timestamp from = Timestamp.valueOf(start);
        db.queryForObject("select lock_key from feedback_rate_lock where lock_key = 'global' for update", String.class);

        if (count("1 = 1", from) >= globalDaily) throw new ApiException(ErrorCode.FEEDBACK_LIMIT, "今日留言数量已达上限，请明天再试");
        if (c != null && c.isUser() && count("user_id = ?", from, c.userId()) >= DAILY_PER_SUBJECT)
            throw new ApiException(ErrorCode.FEEDBACK_LIMIT, "今天已提交 5 条留言，请明天再试");
        if (device != null && count("guest_device_id = ?", from, device) >= DAILY_PER_SUBJECT)
            throw new ApiException(ErrorCode.FEEDBACK_LIMIT, "今天已提交 5 条留言，请明天再试");
        if (ipKey != null && count("ip = ?", from, ipKey) >= DAILY_PER_SUBJECT)
            throw new ApiException(ErrorCode.FEEDBACK_LIMIT, "今天已提交 5 条留言，请明天再试");

        GeneratedKeyHolder kh = new GeneratedKeyHolder();
        LocalDateTime now = Times.now();
        Long uid = c != null && c.isUser() ? c.userId() : null;
        db.update(con -> {
            PreparedStatement ps = con.prepareStatement("insert into feedback (user_id, guest_device_id, ip, type, content, contact, status, created_at) "
                    + "values (?,?,?,?,?,?, 'NEW', ?)", new String[]{"id"});
            ps.setObject(1, uid);
            ps.setString(2, device);
            ps.setString(3, ipKey);
            ps.setString(4, type);
            ps.setString(5, content);
            ps.setString(6, contact);
            ps.setTimestamp(7, Timestamp.valueOf(now));
            return ps;
        }, kh);
        long id = kh.getKey().longValue();
        log.info("feedback submitted: id={}, type={}, submitter={}", id, type, uid != null ? "user" : "guest");
        return new SubmitResult(id, type, "NEW", Times.format(now));
    }

    // ---------- 我的留言 ----------

    @Transactional(readOnly = true)
    public List<MyItem> mine(Caller c) {
        long uid = c.requireUser();
        return db.query("select id, type, content, contact, status, created_at, handled_at from feedback where user_id = ? order by id desc limit 200",
                (rs, i) -> new MyItem(rs.getLong("id"), rs.getString("type"), rs.getString("content"), rs.getString("contact"),
                        rs.getString("status"), Times.format(rs.getTimestamp("created_at").toLocalDateTime()),
                        rs.getTimestamp("handled_at") == null ? null : Times.format(rs.getTimestamp("handled_at").toLocalDateTime())), uid);
    }

    // ---------- 后台 ----------

    static String maskDevice(String d) {
        if (d == null || d.isBlank()) return "";
        if (d.length() <= 6) return d.charAt(0) + "***";
        return d.substring(0, 3) + "***" + d.substring(d.length() - 3);
    }

    private static LocalDateTime bound(String s, String field, boolean end) {
        return com.foresight.service.DateBounds.check(parseBound(s, field, end), field);
    }

    private static LocalDateTime parseBound(String s, String field, boolean end) {
        if (s == null || s.isBlank()) return null;
        try {
            if (s.trim().length() == 10) {
                LocalDate d = LocalDate.parse(s.trim());
                return end ? d.atTime(23, 59, 59) : d.atStartOfDay();
            }
            return LocalDateTime.parse(s.trim());
        } catch (DateTimeParseException e) {
            throw ApiException.invalid(field, field + " 日期格式错误");
        }
    }

    private static final String ADMIN_SELECT = "select f.*, u.username, h.username as handler_name from feedback f "
            + "left join users u on u.id = f.user_id left join users h on h.id = f.handled_by ";

    private AdminItem mapAdmin(java.sql.ResultSet rs) throws java.sql.SQLException {
        long uid = rs.getLong("user_id");
        Long userId = rs.wasNull() ? null : uid;
        String submitter = userId != null ? rs.getString("username") : "游客" + maskDevice(rs.getString("guest_device_id"));
        long hb = rs.getLong("handled_by");
        Long handledBy = rs.wasNull() ? null : hb;
        return new AdminItem(rs.getLong("id"), userId, submitter, rs.getString("type"), rs.getString("content"), rs.getString("contact"),
                rs.getString("status"), rs.getString("admin_note"), handledBy, rs.getString("handler_name"),
                rs.getTimestamp("handled_at") == null ? null : Times.format(rs.getTimestamp("handled_at").toLocalDateTime()),
                rs.getString("ip"), Times.format(rs.getTimestamp("created_at").toLocalDateTime()));
    }

    @Transactional(readOnly = true)
    public AdminPage adminList(String status, String type, String keyword, String from, String to, Integer page, Integer size) {
        int p = page == null ? 0 : page, s = size == null ? 20 : size;
        if (p < 0) throw ApiException.invalid("page", "page 须从0开始");
        if (s < 1) s = 1;
        if (s > 100) s = 100;
        StringBuilder w = new StringBuilder(" where 1 = 1");
        List<Object> args = new ArrayList<>();
        if (status != null && !status.isBlank()) {
            String st = status.trim().toUpperCase(Locale.ROOT);
            if (!STATUSES.contains(st)) throw ApiException.invalid("status", "状态须为 NEW 或 HANDLED");
            w.append(" and f.status = ?");
            args.add(st);
        }
        if (type != null && !type.isBlank()) {
            String t = type.trim().toUpperCase(Locale.ROOT);
            if (!TYPES.contains(t)) throw ApiException.invalid("type", "类型须为 SUGGESTION、BUG 或 OTHER");
            w.append(" and f.type = ?");
            args.add(t);
        }
        if (keyword != null && !keyword.isBlank()) {
            if (keyword.trim().length() > 64) throw ApiException.invalid("keyword", "搜索关键词不能超过64个字符");
            String k = "%" + keyword.trim().replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
            w.append(" and (f.content like ? escape '!' or f.contact like ? escape '!' or u.username like ? escape '!')");
            args.add(k); args.add(k); args.add(k);
        }
        LocalDateTime start = bound(from, "from", false), end = bound(to, "to", true);
        if (start != null) { w.append(" and f.created_at >= ?"); args.add(Timestamp.valueOf(start)); }
        if (end != null) { w.append(" and f.created_at <= ?"); args.add(Timestamp.valueOf(end)); }
        long total = db.queryForObject("select count(*) from feedback f left join users u on u.id = f.user_id" + w, Long.class, args.toArray());
        args.add(s);
        args.add((long) p * s);
        List<AdminItem> list = db.query(ADMIN_SELECT + w + " order by f.id desc limit ? offset ?", (rs, i) -> mapAdmin(rs), args.toArray());
        return new AdminPage(list, list, total, p, s);
    }

    @Transactional(readOnly = true)
    public AdminItem adminGet(long id) {
        List<AdminItem> l = db.query(ADMIN_SELECT + " where f.id = ?", (rs, i) -> mapAdmin(rs), id);
        if (l.isEmpty()) throw new ApiException(ErrorCode.NOT_FOUND, "留言不存在");
        return l.get(0);
    }

    @Transactional
    public AdminItem adminUpdate(long adminId, long id, UpdateRequest req, String ip) {
        if (req == null || ((req.status() == null || req.status().isBlank()) && req.adminNote() == null))
            throw ApiException.invalid("status", "请提供要修改的状态或备注");
        AdminItem before = adminGet(id);
        String status = before.status();
        if (req.status() != null && !req.status().isBlank()) {
            status = req.status().trim().toUpperCase(Locale.ROOT);
            if (!STATUSES.contains(status)) throw ApiException.invalid("status", "状态须为 NEW 或 HANDLED");
        }
        String note = before.adminNote();
        if (req.adminNote() != null) note = clean(req.adminNote(), "adminNote", "处理备注", ADMIN_NOTE_MAX, false);
        if ("HANDLED".equals(status)) {
            if (!"HANDLED".equals(before.status())) {
                db.update("update feedback set status = ?, admin_note = ?, handled_by = ?, handled_at = ? where id = ?",
                        status, note, adminId, Timestamp.valueOf(Times.now()), id);
            } else {
                db.update("update feedback set status = ?, admin_note = ? where id = ?", status, note, id);
            }
        } else {
            db.update("update feedback set status = 'NEW', admin_note = ?, handled_by = null, handled_at = null where id = ?", note, id);
        }
        admin.audit(adminId, "UPDATE_FEEDBACK", "FEEDBACK", String.valueOf(id), ip,
                "status:" + before.status() + "->" + status + ",noteChanged=" + !Objects.equals(before.adminNote(), note));
        return adminGet(id);
    }
}

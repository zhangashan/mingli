package com.foresight.admin;

import com.foresight.domain.Times;
import com.foresight.dto.PageResult;
import com.foresight.entity.User;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.service.AdminService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 多条网站公告。内容只保存纯文本，输出时不做 HTML 转义，由前端按文本渲染（不得使用 v-html）。
 *
 * 状态流转：
 * - 新增默认为 DRAFT。
 * - publish：DRAFT 或 OFFLINE -> PUBLISHED，published_at 更新为当前时间；已是 PUBLISHED 时幂等返回，不改 published_at。
 * - offline：PUBLISHED -> OFFLINE；已是 OFFLINE 时幂等返回；DRAFT 不能下线（40906）。
 * - 修改不改变状态：已发布的公告修改后仍为已发布。
 * - 只有 DRAFT 可以删除，其他状态返回 40905。
 */
@Service
public class AnnouncementService {
    public static final Set<String> TYPES = Set.of("NORMAL", "IMPORTANT", "MAINTENANCE");
    public static final Set<String> STATUSES = Set.of("DRAFT", "PUBLISHED", "OFFLINE");
    static final int MAX_TITLE = 60, MAX_CONTENT = 5000, PUBLIC_SUMMARY_SIZE = 3;

    private final JdbcTemplate db;
    private final AdminService admin;

    public AnnouncementService(JdbcTemplate db, AdminService admin) { this.db = db; this.admin = admin; }

    public record Upsert(String title, String content, String type, Boolean pinned, String startAt, String endAt) {}

    public record AdminAnnouncement(long id, String title, String content, String type, boolean pinned, String status,
                                    String startAt, String endAt, Long createdBy, String createdAt, String updatedAt, String publishedAt) {}

    public record PublicAnnouncement(long id, String title, String content, String type, boolean pinned,
                                     String startAt, String endAt, String publishedAt) {}

    public record SummaryItem(long id, String title, String type, boolean pinned, String publishedAt) {}

    /**
     * latestPublishedAt：所有生效公告中最新的 published_at（无生效公告时为 null）；
     * recentIds：生效公告按 published_at 倒序（不考虑置顶）的最近 20 条 id，供前端判断红点；
     * latestImportantId：当前生效的 IMPORTANT 公告中 published_at 最新那条的 id（不考虑置顶），没有时为 null。
     */
    public record Summary(long activeCount, List<SummaryItem> latest, String latestPublishedAt, List<Long> recentIds,
                          Long latestImportantId) {}

    private static final String COLS = "id, title, content, type, pinned, status, start_at, end_at, created_by, created_at, updated_at, published_at";
    private static final String ACTIVE = " status = 'PUBLISHED' and (start_at is null or start_at <= ?) and (end_at is null or end_at >= ?) ";

    // ---------------- 管理端 ----------------

    @Transactional(readOnly = true)
    public AdminPages.Page<AdminAnnouncement> list(String status, String type, String keyword, Integer page, Integer size) {
        int[] p = AdminPages.page(page, size);
        StringBuilder where = new StringBuilder(" where 1 = 1");
        List<Object> args = new ArrayList<>();
        if (status != null && !status.isBlank()) {
            String s = status.trim().toUpperCase(Locale.ROOT);
            if (!STATUSES.contains(s)) throw ApiException.invalid("status", "status 须为 DRAFT、PUBLISHED 或 OFFLINE");
            where.append(" and status = ?"); args.add(s);
        }
        if (type != null && !type.isBlank()) {
            String t = type.trim().toUpperCase(Locale.ROOT);
            if (!TYPES.contains(t)) throw ApiException.invalid("type", "type 须为 NORMAL、IMPORTANT 或 MAINTENANCE");
            where.append(" and type = ?"); args.add(t);
        }
        String kw = AdminPages.like(keyword);
        if (kw != null) {
            where.append(" and (lower(title) like ? escape '!' or lower(content) like ? escape '!')");
            args.add(kw); args.add(kw);
        }
        long total = db.queryForObject("select count(*) from announcements" + where, Long.class, args.toArray());
        args.add(p[1]); args.add((long) p[0] * p[1]);
        List<AdminAnnouncement> items = db.query("select " + COLS + " from announcements" + where
                + " order by pinned desc, updated_at desc, id desc limit ? offset ?", (rs, i) -> admin(rs), args.toArray());
        return new AdminPages.Page<>(items, total, p[0], p[1]);
    }

    @Transactional
    public AdminAnnouncement create(User a, Upsert u, String ip) {
        if (u == null) throw ApiException.invalid("body", "请提供公告内容");
        String title = cleanTitle(u.title(), true);
        String content = cleanContent(u.content(), true);
        String type = cleanType(u.type(), "NORMAL");
        boolean pinned = Boolean.TRUE.equals(u.pinned());
        LocalDateTime start = parseTime(u.startAt(), "startAt"), end = parseTime(u.endAt(), "endAt");
        checkWindow(start, end);
        LocalDateTime now = Times.now();
        org.springframework.jdbc.support.GeneratedKeyHolder kh = new org.springframework.jdbc.support.GeneratedKeyHolder();
        db.update(con -> {
            var ps = con.prepareStatement("insert into announcements (title, content, type, pinned, status, start_at, end_at, created_by, created_at, updated_at) "
                    + "values (?,?,?,?,'DRAFT',?,?,?,?,?)", java.sql.Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, title); ps.setString(2, content); ps.setString(3, type); ps.setInt(4, pinned ? 1 : 0);
            ps.setObject(5, start); ps.setObject(6, end); ps.setLong(7, a.getId()); ps.setObject(8, now); ps.setObject(9, now);
            return ps;
        }, kh);
        long id = ((Number) kh.getKeys().entrySet().stream()
                .filter(e -> e.getKey().equalsIgnoreCase("id")).map(java.util.Map.Entry::getValue).findFirst()
                .orElseGet(() -> kh.getKeys().values().iterator().next())).longValue();
        admin.audit(a.getId(), "CREATE_ANNOUNCEMENT", "ANNOUNCEMENT", String.valueOf(id), ip, "title=" + title + ",type=" + type);
        return load(id);
    }

    /** 字段为 null 表示不修改；startAt / endAt 传空字符串表示清除。 */
    @Transactional
    public AdminAnnouncement update(User a, long id, Upsert u, String ip) {
        if (u == null) throw ApiException.invalid("body", "请提供要修改的内容");
        AdminAnnouncement cur = lock(id);
        String title = u.title() == null ? cur.title() : cleanTitle(u.title(), true);
        String content = u.content() == null ? cur.content() : cleanContent(u.content(), true);
        String type = u.type() == null ? cur.type() : cleanType(u.type(), null);
        boolean pinned = u.pinned() == null ? cur.pinned() : u.pinned();
        LocalDateTime start = u.startAt() == null ? parseStored(cur.startAt()) : parseTime(u.startAt(), "startAt");
        LocalDateTime end = u.endAt() == null ? parseStored(cur.endAt()) : parseTime(u.endAt(), "endAt");
        checkWindow(start, end);
        db.update("update announcements set title = ?, content = ?, type = ?, pinned = ?, start_at = ?, end_at = ?, updated_at = ? where id = ?",
                title, content, type, pinned ? 1 : 0, start, end, Times.now(), id);
        admin.audit(a.getId(), "UPDATE_ANNOUNCEMENT", "ANNOUNCEMENT", String.valueOf(id), ip, "status=" + cur.status() + ",title=" + title);
        return load(id);
    }

    @Transactional
    public AdminAnnouncement publish(User a, long id, String ip) {
        AdminAnnouncement cur = lock(id);
        if (!"PUBLISHED".equals(cur.status())) {
            LocalDateTime now = Times.now();
            db.update("update announcements set status = 'PUBLISHED', published_at = ?, updated_at = ? where id = ?", now, now, id);
            admin.audit(a.getId(), "PUBLISH_ANNOUNCEMENT", "ANNOUNCEMENT", String.valueOf(id), ip, "from=" + cur.status());
        }
        return load(id);
    }

    @Transactional
    public AdminAnnouncement offline(User a, long id, String ip) {
        AdminAnnouncement cur = lock(id);
        if ("DRAFT".equals(cur.status())) throw new ApiException(ErrorCode.ANNOUNCEMENT_STATE, "草稿尚未发布，不能下线");
        if ("PUBLISHED".equals(cur.status())) {
            db.update("update announcements set status = 'OFFLINE', updated_at = ? where id = ?", Times.now(), id);
            admin.audit(a.getId(), "OFFLINE_ANNOUNCEMENT", "ANNOUNCEMENT", String.valueOf(id), ip, "from=PUBLISHED");
        }
        return load(id);
    }

    @Transactional
    public void delete(User a, long id, String ip) {
        AdminAnnouncement cur = lock(id);
        if (!"DRAFT".equals(cur.status())) throw new ApiException(ErrorCode.ANNOUNCEMENT_NOT_DRAFT);
        db.update("delete from announcements where id = ?", id);
        admin.audit(a.getId(), "DELETE_ANNOUNCEMENT", "ANNOUNCEMENT", String.valueOf(id), ip, "title=" + cur.title());
    }

    // ---------------- 公开 ----------------

    @Transactional(readOnly = true)
    public PageResult<PublicAnnouncement> publicList(Integer page, Integer size) {
        return publicList(page, size, null);
    }

    @Transactional(readOnly = true)
    public PageResult<PublicAnnouncement> publicList(Integer page, Integer size, String type) {
        String t = type == null || type.isBlank() ? null : type.trim().toUpperCase(java.util.Locale.ROOT);
        if (t != null && !TYPES.contains(t)) throw ApiException.invalid("type", "type 须为 NORMAL、IMPORTANT 或 MAINTENANCE");
        int p = page == null ? 1 : page, s = size == null ? 20 : size;
        if (p < 1 || p > 100_000) throw ApiException.invalid("page", "page 须从1开始且不超过100000");
        if (s < 1 || s > 100) throw ApiException.invalid("size", "size 须在1–100之间");
        LocalDateTime now = Times.now();
        String filter = ACTIVE + (t == null ? "" : " and type = ? ");
        Object[] base = t == null ? new Object[]{now, now} : new Object[]{now, now, t};
        long total = db.queryForObject("select count(*) from announcements where" + filter, Long.class, base);
        Object[] args = java.util.Arrays.copyOf(base, base.length + 2);
        args[base.length] = s; args[base.length + 1] = (long) (p - 1) * s;
        List<PublicAnnouncement> list = db.query("select " + COLS + " from announcements where" + filter
                + " order by pinned desc, published_at desc, id desc limit ? offset ?", (rs, i) -> pub(rs), args);
        return new PageResult<>(list, p, s, total);
    }

    @Transactional(readOnly = true)
    public PublicAnnouncement publicGet(long id) {
        LocalDateTime now = Times.now();
        return db.query("select " + COLS + " from announcements where id = ? and" + ACTIVE, (rs, i) -> pub(rs), id, now, now)
                .stream().findFirst().orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "公告不存在"));
    }

    @Transactional(readOnly = true)
    public Summary summary() {
        LocalDateTime now = Times.now();
        long total = db.queryForObject("select count(*) from announcements where" + ACTIVE, Long.class, now, now);
        List<SummaryItem> latest = db.query("select id, title, type, pinned, published_at from announcements where" + ACTIVE
                + " order by pinned desc, published_at desc, id desc limit " + PUBLIC_SUMMARY_SIZE,
                (rs, i) -> new SummaryItem(rs.getLong("id"), rs.getString("title"), rs.getString("type"), rs.getBoolean("pinned"),
                        fmt(rs, "published_at")), now, now);
        List<String> newest = db.query("select published_at from announcements where" + ACTIVE
                + " order by published_at desc, id desc limit 1", (rs, i) -> fmt(rs, "published_at"), now, now);
        List<Long> recentIds = db.queryForList("select id from announcements where" + ACTIVE
                + " order by published_at desc, id desc limit 20", Long.class, now, now);
        List<Long> important = db.queryForList("select id from announcements where" + ACTIVE
                + " and type = 'IMPORTANT' order by published_at desc, id desc limit 1", Long.class, now, now);
        return new Summary(total, latest, newest.isEmpty() ? null : newest.get(0), recentIds, important.isEmpty() ? null : important.get(0));
    }

    // ---------------- 校验 ----------------

    static int codePoints(String s) { return s.codePointCount(0, s.length()); }

    static String cleanTitle(String raw, boolean required) {
        if (raw == null || raw.isBlank()) { if (required) throw ApiException.invalid("title", "请填写公告标题"); return null; }
        String s = raw.replace("\r\n", "\n").replace('\r', '\n').replace('\n', ' ').replace('\t', ' ').trim();
        checkChars(s, "title", false);
        if (s.isEmpty()) throw ApiException.invalid("title", "请填写公告标题");
        if (codePoints(s) > MAX_TITLE) throw ApiException.invalid("title", "公告标题不能超过 " + MAX_TITLE + " 字");
        return s;
    }

    static String cleanContent(String raw, boolean required) {
        if (raw == null || raw.isBlank()) { if (required) throw ApiException.invalid("content", "请填写公告内容"); return null; }
        String s = raw.replace("\r\n", "\n").replace('\r', '\n').trim();
        checkChars(s, "content", true);
        if (s.isEmpty()) throw ApiException.invalid("content", "请填写公告内容");
        if (codePoints(s) > MAX_CONTENT) throw ApiException.invalid("content", "公告内容不能超过 " + MAX_CONTENT + " 字");
        return s;
    }

    /** 拒绝控制字符、零宽字符、BOM 与双向控制符；内容允许换行和制表符。 */
    static void checkChars(String s, String field, boolean allowNewline) {
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            i += Character.charCount(cp);
            if (allowNewline && (cp == '\n' || cp == '\t')) continue;
            int t = Character.getType(cp);
            if (Character.isISOControl(cp) || t == Character.FORMAT || cp == 0x2028 || cp == 0x2029)
                throw ApiException.invalid(field, field + " 含有不允许的控制字符或不可见字符");
        }
    }

    static String cleanType(String raw, String def) {
        if (raw == null || raw.isBlank()) {
            if (def != null) return def;
            throw ApiException.invalid("type", "type 须为 NORMAL、IMPORTANT 或 MAINTENANCE");
        }
        String t = raw.trim().toUpperCase(Locale.ROOT);
        if (!TYPES.contains(t)) throw ApiException.invalid("type", "type 须为 NORMAL、IMPORTANT 或 MAINTENANCE");
        return t;
    }

    static void checkWindow(LocalDateTime start, LocalDateTime end) {
        if (start != null && end != null && !end.isAfter(start)) throw ApiException.invalid("endAt", "endAt 必须晚于 startAt");
    }

    static LocalDateTime parseTime(String raw, String field) {
        if (raw == null || raw.isBlank()) return null;
        String s = raw.trim();
        try {
            LocalDateTime t;
            if (s.length() == 10) t = LocalDate.parse(s).atStartOfDay();
            else if (s.endsWith("Z") || s.matches(".*[+-]\\d{2}:\\d{2}$")) t = OffsetDateTime.parse(s).withOffsetSameInstant(Times.BEIJING).toLocalDateTime();
            else t = LocalDateTime.parse(s.replace(' ', 'T'));
            com.foresight.service.DateBounds.check(t, field);
            return t.withNano(0);
        } catch (java.time.DateTimeException e) {
            throw ApiException.invalid(field, field + " 时间格式错误");
        }
    }

    private static LocalDateTime parseStored(String formatted) {
        return formatted == null ? null : OffsetDateTime.parse(formatted).withOffsetSameInstant(Times.BEIJING).toLocalDateTime();
    }

    // ---------------- 读取 ----------------

    private AdminAnnouncement lock(long id) {
        return db.query("select " + COLS + " from announcements where id = ? for update", (rs, i) -> admin(rs), id)
                .stream().findFirst().orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "公告不存在"));
    }

    private AdminAnnouncement load(long id) {
        return db.query("select " + COLS + " from announcements where id = ?", (rs, i) -> admin(rs), id)
                .stream().findFirst().orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "公告不存在"));
    }

    private static String fmt(ResultSet rs, String col) throws SQLException {
        return Times.format(rs.getObject(col, LocalDateTime.class));
    }

    private static AdminAnnouncement admin(ResultSet rs) throws SQLException {
        long by = rs.getLong("created_by");
        Long createdBy = rs.wasNull() ? null : by;
        return new AdminAnnouncement(rs.getLong("id"), rs.getString("title"), rs.getString("content"), rs.getString("type"),
                rs.getBoolean("pinned"), rs.getString("status"), fmt(rs, "start_at"), fmt(rs, "end_at"), createdBy,
                fmt(rs, "created_at"), fmt(rs, "updated_at"), fmt(rs, "published_at"));
    }

    private static PublicAnnouncement pub(ResultSet rs) throws SQLException {
        return new PublicAnnouncement(rs.getLong("id"), rs.getString("title"), rs.getString("content"), rs.getString("type"),
                rs.getBoolean("pinned"), fmt(rs, "start_at"), fmt(rs, "end_at"), fmt(rs, "published_at"));
    }
}

package com.foresight.retention;

import com.foresight.domain.Times;
import com.foresight.dto.PageResult;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.security.Caller;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.*;

/** 个人笔记：给一条测算历史或一份命盘档案写的私密纯文本笔记，最多 2000 字，仅本人可见。 */
@Service
public class NoteService {
    public static final int MAX_LENGTH = 2000;
    private final JdbcTemplate db;
    private final HistoryService history;

    public NoteService(JdbcTemplate db, HistoryService history) { this.db = db; this.history = history; }

    public record NoteRequest(
            @NotNull(message = "请提供笔记内容") @Size(max = MAX_LENGTH, message = "笔记不能超过2000字") String content) {}

    public record NoteItem(long id, String targetType, long targetId, String targetTitle, boolean targetExists,
                           String content, String createdAt, String updatedAt) {}

    private static String ownerWhere(Caller c) { return c.isUser() ? "user_id = ?" : "guest_session_id = ?"; }
    private static Long ownerId(Caller c) { return c.isUser() ? c.userId() : c.guestId(); }

    static String targetType(String t) {
        String s = t == null ? "" : t.trim().toUpperCase(Locale.ROOT);
        if (!s.equals("HISTORY") && !s.equals("PROFILE")) throw ApiException.invalid("targetType", "笔记对象须为 HISTORY 或 PROFILE");
        return s;
    }

    /** 纯文本校验：按 Unicode 码点计长度；拒绝除换行、回车、制表符以外的控制字符。HTML 不解析，按原文保存。 */
    static String clean(String content) {
        if (content == null) throw ApiException.invalid("content", "请提供笔记内容");
        String s = content.replace("\r\n", "\n").strip();
        if (s.codePointCount(0, s.length()) > MAX_LENGTH) throw ApiException.invalid("content", "笔记不能超过2000字");
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (Character.isISOControl(ch) && ch != '\n' && ch != '\t' && ch != '\r') throw ApiException.invalid("content", "笔记包含不支持的控制字符");
        }
        return s;
    }

    private void checkTarget(Caller c, String type, long id) {
        if (type.equals("HISTORY")) { history.requireOwned(c, id); return; }
        List<Map<String, Object>> rows = db.queryForList("select user_id, guest_session_id from bazi_profiles where id = ?", id);
        if (rows.isEmpty()) throw new ApiException(ErrorCode.NOT_FOUND, "档案不存在");
        Map<String, Object> row = rows.get(0);
        c.checkOwner(row.get("user_id") == null ? null : ((Number) row.get("user_id")).longValue(),
                row.get("guest_session_id") == null ? null : ((Number) row.get("guest_session_id")).longValue());
    }

    private NoteItem map(java.sql.ResultSet rs) throws java.sql.SQLException {
        String type = rs.getString("target_type");
        long tid = rs.getLong("target_id");
        String title = null;
        boolean exists = false;
        if ("HISTORY".equals(type)) {
            List<String> t = db.queryForList("select title from reading_history where id = ?", String.class, tid);
            exists = !t.isEmpty();
            title = exists ? t.get(0) : null;
        } else {
            List<String> t = db.queryForList("select name from bazi_profiles where id = ?", String.class, tid);
            exists = !t.isEmpty();
            title = exists ? t.get(0) : null;
        }
        return new NoteItem(rs.getLong("id"), type, tid, title, exists, rs.getString("content"),
                Times.format(rs.getTimestamp("created_at").toLocalDateTime()), Times.format(rs.getTimestamp("updated_at").toLocalDateTime()));
    }

    private NoteItem byId(long id) {
        return db.query("select * from user_notes where id = ?", (rs, i) -> map(rs), id).get(0);
    }

    /** 新建或覆盖当前用户对该对象的笔记；内容为空白时删除笔记。 */
    @Transactional
    public NoteItem save(Caller c, String targetType, long targetId, NoteRequest req) {
        c.requireOwner();
        String type = targetType(targetType);
        checkTarget(c, type, targetId);
        String content = clean(req == null ? null : req.content());
        String w = ownerWhere(c);
        List<Long> ids = db.queryForList("select id from user_notes where " + w + " and target_type = ? and target_id = ? order by id",
                Long.class, ownerId(c), type, targetId);
        Timestamp now = Timestamp.valueOf(Times.now());
        if (content.isEmpty()) {
            for (Long id : ids) db.update("delete from user_notes where id = ?", id);
            return null;
        }
        if (!ids.isEmpty()) {
            db.update("update user_notes set content = ?, updated_at = ? where id = ?", content, now, ids.get(0));
            for (int i = 1; i < ids.size(); i++) db.update("delete from user_notes where id = ?", ids.get(i));
            return byId(ids.get(0));
        }
        GeneratedKeyHolder kh = new GeneratedKeyHolder();
        db.update(con -> {
            PreparedStatement ps = con.prepareStatement("insert into user_notes (user_id, guest_session_id, target_type, target_id, content, created_at, updated_at) "
                    + "values (?,?,?,?,?,?,?)", new String[]{"id"});
            ps.setObject(1, c.userId());
            ps.setObject(2, c.guestId());
            ps.setString(3, type);
            ps.setLong(4, targetId);
            ps.setString(5, content);
            ps.setTimestamp(6, now);
            ps.setTimestamp(7, now);
            return ps;
        }, kh);
        return byId(kh.getKey().longValue());
    }

    @Transactional(readOnly = true)
    public NoteItem forTarget(Caller c, String targetType, long targetId) {
        c.requireOwner();
        String type = targetType(targetType);
        checkTarget(c, type, targetId);
        List<NoteItem> l = db.query("select * from user_notes where " + ownerWhere(c) + " and target_type = ? and target_id = ? order by id",
                (rs, i) -> map(rs), ownerId(c), type, targetId);
        return l.isEmpty() ? null : l.get(0);
    }

    @Transactional(readOnly = true)
    public PageResult<NoteItem> list(Caller c, String targetType, Integer page, Integer size) {
        c.requireOwner();
        String type = targetType == null || targetType.isBlank() ? null : targetType(targetType);
        int p = page == null ? 1 : page, s = size == null ? 20 : size;
        if (p < 1) throw ApiException.invalid("page", "page 须从1开始");
        if (s < 1 || s > 100) throw ApiException.invalid("size", "size 须在1–100之间");
        String w = ownerWhere(c) + (type == null ? "" : " and target_type = ?");
        List<Object> args = new ArrayList<>(List.of(ownerId(c)));
        if (type != null) args.add(type);
        long total = db.queryForObject("select count(*) from user_notes where " + w, Long.class, args.toArray());
        args.add(s);
        args.add((long) (p - 1) * s);
        List<NoteItem> list = db.query("select * from user_notes where " + w + " order by updated_at desc, id desc limit ? offset ?",
                (rs, i) -> map(rs), args.toArray());
        return new PageResult<>(list, p, s, total);
    }

    private void owned(Caller c, long id) {
        c.requireOwner();
        List<Map<String, Object>> rows = db.queryForList("select user_id, guest_session_id from user_notes where id = ?", id);
        if (rows.isEmpty()) throw new ApiException(ErrorCode.NOT_FOUND, "笔记不存在");
        Map<String, Object> row = rows.get(0);
        c.checkOwner(row.get("user_id") == null ? null : ((Number) row.get("user_id")).longValue(),
                row.get("guest_session_id") == null ? null : ((Number) row.get("guest_session_id")).longValue());
    }

    @Transactional(readOnly = true)
    public NoteItem get(Caller c, long id) { owned(c, id); return byId(id); }

    @Transactional
    public NoteItem update(Caller c, long id, NoteRequest req) {
        owned(c, id);
        String content = clean(req == null ? null : req.content());
        if (content.isEmpty()) throw ApiException.invalid("content", "笔记内容不能为空");
        db.update("update user_notes set content = ?, updated_at = ? where id = ?", content, Timestamp.valueOf(Times.now()), id);
        return byId(id);
    }

    @Transactional
    public void delete(Caller c, long id) { owned(c, id); db.update("delete from user_notes where id = ?", id); }
}

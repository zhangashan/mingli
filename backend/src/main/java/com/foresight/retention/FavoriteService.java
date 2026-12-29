package com.foresight.retention;

import com.foresight.domain.Times;
import com.foresight.dto.PageResult;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.security.Caller;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.*;

/** 收藏：某条结论或某段古籍原文，仅本人可见。 */
@Service
public class FavoriteService {
    public static final int MAX_PER_OWNER = 1000;
    private final JdbcTemplate db;
    private final HistoryService history;

    public FavoriteService(JdbcTemplate db, HistoryService history) { this.db = db; this.history = history; }

    public record FavoriteRequest(
            @NotBlank(message = "请提供收藏类型") @Size(max = 16) String kind,
            @Size(max = 16) String module,
            @Size(max = 200, message = "标题不能超过200个字") String title,
            @NotBlank(message = "收藏内容不能为空") @Size(max = 5000, message = "收藏内容不能超过5000个字") String content,
            @Size(max = 200, message = "出处不能超过200个字") String sourceLabel,
            @Size(max = 128, message = "引用标识过长") String refKey,
            Long historyId) {}

    public record FavoriteItem(long id, String kind, String module, String title, String content, String sourceLabel,
                               String refKey, Long historyId, String createdAt) {}

    static String ownerWhere(Caller c) { return c.isUser() ? "user_id = ?" : "guest_session_id = ?"; }
    static Long ownerId(Caller c) { return c.isUser() ? c.userId() : c.guestId(); }

    private static String sha256(String s) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(s.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    private static String blankToNull(String s) { return s == null || s.isBlank() ? null : s.trim(); }

    /** 不包在事务里：唯一约束冲突后的重查必须读到对方已提交的记录。 */
    public FavoriteItem add(Caller c, FavoriteRequest req) {
        c.requireOwner();
        String kind = req.kind().trim().toUpperCase(Locale.ROOT);
        if (!kind.equals("CONCLUSION") && !kind.equals("CLASSIC")) throw ApiException.invalid("kind", "收藏类型须为 CONCLUSION 或 CLASSIC");
        String module = blankToNull(req.module());
        if (module != null) {
            module = module.toUpperCase(Locale.ROOT);
            if (!HistoryService.MODULES.contains(module)) throw ApiException.invalid("module", "板块无效");
        }
        String content = req.content().trim();
        if (content.isEmpty()) throw ApiException.invalid("content", "收藏内容不能为空");
        if (req.historyId() != null) history.requireOwned(c, req.historyId());
        String hash = sha256(kind + "|" + content);
        String w = ownerWhere(c);
        List<Long> dup = db.queryForList("select id from user_favorites where " + w + " and content_hash = ?", Long.class, ownerId(c), hash);
        if (!dup.isEmpty()) return get(c, dup.get(0));
        Integer n = db.queryForObject("select count(*) from user_favorites where " + w, Integer.class, ownerId(c));
        if (n != null && n >= MAX_PER_OWNER) throw ApiException.invalid("content", "收藏数量已达上限 " + MAX_PER_OWNER + " 条，请先删除部分收藏");
        GeneratedKeyHolder kh = new GeneratedKeyHolder();
        String m = module;
        try {
        db.update(con -> {
            PreparedStatement ps = con.prepareStatement("insert into user_favorites (user_id, guest_session_id, kind, module, title, content, "
                    + "source_label, ref_key, history_id, content_hash, created_at) values (?,?,?,?,?,?,?,?,?,?,?)", new String[]{"id"});
            ps.setObject(1, c.userId());
            ps.setObject(2, c.guestId());
            ps.setString(3, kind);
            ps.setString(4, m);
            ps.setString(5, blankToNull(req.title()));
            ps.setString(6, content);
            ps.setString(7, blankToNull(req.sourceLabel()));
            ps.setString(8, blankToNull(req.refKey()));
            ps.setObject(9, req.historyId());
            ps.setString(10, hash);
            ps.setTimestamp(11, Timestamp.valueOf(Times.now()));
            return ps;
        }, kh);
        } catch (org.springframework.dao.DuplicateKeyException e) {
            List<Long> won = db.queryForList("select id from user_favorites where " + w + " and content_hash = ?", Long.class, ownerId(c), hash);
            if (won.isEmpty()) throw e;
            return get(c, won.get(0));
        }
        return get(c, kh.getKey().longValue());
    }

    private static FavoriteItem map(java.sql.ResultSet rs) throws java.sql.SQLException {
        long h = rs.getLong("history_id");
        Long hid = rs.wasNull() ? null : h;
        return new FavoriteItem(rs.getLong("id"), rs.getString("kind"), rs.getString("module"), rs.getString("title"),
                rs.getString("content"), rs.getString("source_label"), rs.getString("ref_key"), hid,
                Times.format(rs.getTimestamp("created_at").toLocalDateTime()));
    }

    @Transactional(readOnly = true)
    public PageResult<FavoriteItem> list(Caller c, String kind, Integer page, Integer size) {
        c.requireOwner();
        String k = blankToNull(kind);
        if (k != null) {
            k = k.toUpperCase(Locale.ROOT);
            if (!k.equals("CONCLUSION") && !k.equals("CLASSIC")) throw ApiException.invalid("kind", "收藏类型须为 CONCLUSION 或 CLASSIC");
        }
        int p = page == null ? 1 : page, s = size == null ? 20 : size;
        if (p < 1) throw ApiException.invalid("page", "page 须从1开始");
        if (s < 1 || s > 100) throw ApiException.invalid("size", "size 须在1–100之间");
        String w = ownerWhere(c) + (k == null ? "" : " and kind = ?");
        List<Object> args = new ArrayList<>(List.of(ownerId(c)));
        if (k != null) args.add(k);
        long total = db.queryForObject("select count(*) from user_favorites where " + w, Long.class, args.toArray());
        args.add(s);
        args.add((long) (p - 1) * s);
        List<FavoriteItem> list = db.query("select * from user_favorites where " + w + " order by id desc limit ? offset ?",
                (rs, i) -> map(rs), args.toArray());
        return new PageResult<>(list, p, s, total);
    }

    private void owned(Caller c, long id) {
        c.requireOwner();
        List<Map<String, Object>> rows = db.queryForList("select user_id, guest_session_id from user_favorites where id = ?", id);
        if (rows.isEmpty()) throw new ApiException(ErrorCode.NOT_FOUND, "收藏不存在");
        Map<String, Object> row = rows.get(0);
        c.checkOwner(row.get("user_id") == null ? null : ((Number) row.get("user_id")).longValue(),
                row.get("guest_session_id") == null ? null : ((Number) row.get("guest_session_id")).longValue());
    }

    @Transactional(readOnly = true)
    public FavoriteItem get(Caller c, long id) {
        owned(c, id);
        return db.query("select * from user_favorites where id = ?", (rs, i) -> map(rs), id).get(0);
    }

    @Transactional
    public void delete(Caller c, long id) {
        owned(c, id);
        db.update("delete from user_favorites where id = ?", id);
    }
}

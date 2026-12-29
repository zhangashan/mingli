package com.foresight.service;

import com.foresight.security.Caller;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * fortune_records 的每人条数与字节上限。所有写入先锁住所有者行，再统计用量。
 * 调用方事务须为 READ COMMITTED，否则 MySQL 可重复读快照会低估用量。
 */
@Component
public class RecordQuota {
    public record Limits(int userRows, long userBytes, int guestRows, long guestBytes) {}
    public static final Limits DEFAULTS = new Limits(2000, 32L * 1024 * 1024, 300, 8L * 1024 * 1024);

    private final JdbcTemplate db;
    private volatile Limits limits = DEFAULTS;

    public RecordQuota(JdbcTemplate db) { this.db = db; }

    /** 供测试调整；传 null 恢复默认值。 */
    public void configure(Limits l) { limits = l == null ? DEFAULTS : l; }

    static String where(Caller c) { return c.isUser() ? "user_id = ?" : "guest_session_id = ?"; }
    static Long owner(Caller c) { return c.isUser() ? c.userId() : c.guestId(); }

    /** 同一所有者的写入串行化。游客会话已被认领或清理时返回 null。 */
    Usage lock(Caller c) {
        Limits l = limits;
        if (c.isUser()) {
            if (db.queryForList("select id from users where id = ? for update", Long.class, c.userId()).isEmpty()) return null;
            return new Usage(c, l.userRows(), l.userBytes());
        }
        if (db.queryForList("select id from guest_sessions where id = ? and claimed_by_user_id is null for update", Long.class, c.guestId()).isEmpty()) return null;
        return new Usage(c, l.guestRows(), l.guestBytes());
    }

    final class Usage {
        private final Caller c;
        private final int maxRows;
        private final long maxBytes;
        private long rows, bytes;

        Usage(Caller c, int maxRows, long maxBytes) {
            this.c = c; this.maxRows = maxRows; this.maxBytes = maxBytes;
            db.query("select count(*), coalesce(sum(stored_bytes), 0) from fortune_records where " + where(c),
                    rs -> { rows = rs.getLong(1); bytes = rs.getLong(2); }, owner(c));
        }

        private boolean fits(int size) { return rows + 1 <= maxRows && bytes + size <= maxBytes; }

        /** 为新记录腾出空间。免扣写入不淘汰旧记录；付费写入淘汰最旧的未收藏、未分享记录。 */
        boolean reserve(int size, boolean mayEvict) {
            if (!fits(size)) {
                if (!mayEvict || maxRows < 1 || size > maxBytes) return false;
                List<long[]> old = db.query("select id, stored_bytes from fortune_records where " + where(c)
                        + " and favorite = false and share_token is null order by id asc", (rs, i) -> new long[]{rs.getLong(1), rs.getLong(2)}, owner(c));
                long r = rows, b = bytes;
                List<Long> drop = new ArrayList<>();
                for (long[] o : old) {
                    if (r + 1 <= maxRows && b + size <= maxBytes) break;
                    drop.add(o[0]); r--; b -= o[1];
                }
                if (r + 1 > maxRows || b + size > maxBytes) return false;
                for (Long id : drop) {
                    db.update("update reading_history set record_id = null where record_id = ?", id);
                    db.update("delete from fortune_records where id = ?", id);
                }
                rows = r; bytes = b;
            }
            rows++; bytes += size;
            return true;
        }
    }

    /**
     * 游客记录并入账号前，删去超出账号上限的部分（保留较新的）。
     * 调用方已锁住游客行，这里再锁用户行，同一所有者的写入因此串行。
     * 调用方事务须为 READ COMMITTED；不对 fortune_records 做范围加锁，否则间隙锁会让不同用户的并发认领死锁。
     */
    void trimForClaim(long guestId, long userId) {
        List<Integer> guest = db.queryForList("select stored_bytes from fortune_records where guest_session_id = ?", Integer.class, guestId);
        if (guest.isEmpty()) return;
        db.queryForList("select id from users where id = ? for update", Long.class, userId);
        Limits l = limits;
        List<Integer> mine = db.queryForList("select stored_bytes from fortune_records where user_id = ?", Integer.class, userId);
        long rows = mine.size(), bytes = mine.stream().mapToLong(Integer::longValue).sum();
        List<long[]> moving = db.query("select id, stored_bytes from fortune_records where guest_session_id = ? order by id desc",
                (rs, i) -> new long[]{rs.getLong(1), rs.getLong(2)}, guestId);
        for (long[] m : moving) {
            if (rows + 1 <= l.userRows() && bytes + m[1] <= l.userBytes()) { rows++; bytes += m[1]; continue; }
            db.update("update reading_history set record_id = null where record_id = ?", m[0]);
            db.update("delete from fortune_records where id = ?", m[0]);
        }
    }
}

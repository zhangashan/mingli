package com.foresight.retention;

import com.foresight.domain.Times;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 游客留存数据清理：游客 30 天没有活动时，删除其测算历史、收藏与笔记。
 *
 * 「活动」以现有游客会话的 last_seen_at 判定：游客每次带令牌发起非只读请求都会刷新该字段，
 * 与游客令牌 30 天有效期的顺延口径一致。只读请求不刷新 last_seen_at，这是现有机制的既有行为。
 * 只删除仍归属游客（user_id 为空）的数据；已登录账号的数据 user_id 不为空，不受影响。
 * 游客会话已被现有过期清理删除、但仍残留的游客数据，按其自身最近时间（笔记取 updated_at，其余取 created_at）判断。
 */
@Component
public class GuestRetentionCleanup {
    private static final Logger log = LoggerFactory.getLogger(GuestRetentionCleanup.class);
    static final Duration INACTIVE = Duration.ofDays(30);

    private final JdbcTemplate db;
    private final boolean enabled;

    public GuestRetentionCleanup(JdbcTemplate db, @Value("${app.retention.guest-cleanup-enabled:true}") boolean enabled) {
        this.db = db; this.enabled = enabled;
    }

    public record Result(int history, int favorites, int notes) {}

    @Scheduled(cron = "${app.retention.guest-cleanup-cron:0 15 3 * * ?}", zone = "Asia/Shanghai")
    public void scheduled() {
        if (!enabled) return;
        Result r = cleanup(Times.now());
        if (r.history() + r.favorites() + r.notes() > 0) {
            log.info("Cleaned inactive guest retention data: history={}, favorites={}, notes={}", r.history(), r.favorites(), r.notes());
        }
    }

    @Transactional
    public Result cleanup(LocalDateTime now) {
        LocalDateTime cutoff = now.minus(INACTIVE);
        int h = cleanTable("reading_history", "created_at", cutoff);
        int f = cleanTable("user_favorites", "created_at", cutoff);
        int n = cleanTable("user_notes", "updated_at", cutoff);
        return new Result(h, f, n);
    }

    private int cleanTable(String table, String ownTime, LocalDateTime cutoff) {
        // 1) 游客会话仍在，且最后活跃早于 30 天前
        int a = db.update("delete from " + table + " where user_id is null and guest_session_id in "
                + "(select id from guest_sessions where last_seen_at < ?)", cutoff);
        // 2) 游客会话已不存在的残留游客数据，按数据自身最近时间判断
        List<Long> orphans = db.queryForList("select t.id from " + table + " t left join guest_sessions g on g.id = t.guest_session_id "
                + "where t.user_id is null and t.guest_session_id is not null and g.id is null and t." + ownTime + " < ?", Long.class, cutoff);
        int b = 0;
        for (Long id : orphans) b += db.update("delete from " + table + " where id = ? and user_id is null", id);
        return a + b;
    }
}

package com.foresight.admin;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** 记录登录用户的活跃日（北京时间），供留存统计。每个用户每天只写库一次，失败不影响请求。 */
@Component
public class ActivityTracker {
    private static final Logger log = LoggerFactory.getLogger(ActivityTracker.class);
    public static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    private final JdbcTemplate db;
    private final Map<Long, LocalDate> seen = new ConcurrentHashMap<>();

    public ActivityTracker(JdbcTemplate db) { this.db = db; }

    public static LocalDate today() { return LocalDate.now(ZONE); }

    public void touch(long userId) {
        LocalDate d = today();
        if (d.equals(seen.get(userId))) return;
        try {
            db.update("insert into user_activity_days (user_id, activity_date) values (?, ?) on duplicate key update activity_date = activity_date",
                    userId, d);
            if (seen.size() > 200_000) seen.clear();
            seen.put(userId, d);
        } catch (RuntimeException e) {
            log.warn("record activity failed: {}", e.toString());
        }
    }
}

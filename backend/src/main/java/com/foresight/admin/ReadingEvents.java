package com.foresight.admin;

import com.foresight.domain.Times;
import com.foresight.quota.InviteCodes;
import com.foresight.security.Caller;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Collection;

/** 测算事件埋点：只记录板块、调用者标识与时间，不保存出生信息。写入失败不影响测算结果。 */
@Component
public class ReadingEvents {
    private static final Logger log = LoggerFactory.getLogger(ReadingEvents.class);
    private final JdbcTemplate db;
    private final com.foresight.quota.InviteService invites;

    public ReadingEvents(JdbcTemplate db, com.foresight.quota.InviteService invites) { this.db = db; this.invites = invites; }

    public void record(Caller c, Collection<String> modules) {
        if (modules == null || modules.isEmpty()) return;
        // 被邀请人首次成功测算后结算待发放的邀请奖励（幂等）
        if (c != null && c.isUser()) invites.settleForInvitee(c.userId());
        try {
            String type;
            Long userId = null;
            String key;
            if (c != null && c.isUser()) {
                type = "USER";
                userId = c.userId();
                key = InviteCodes.sha256("u:" + userId);
            } else if (c != null && c.isGuest()) {
                type = "GUEST";
                key = InviteCodes.sha256("g:" + c.guestId());
            } else {
                type = "ANON";
                key = null;
            }
            var now = Times.now();
            for (String m : modules) {
                db.update("insert into reading_events (module, subject_type, user_id, subject_key, created_at) values (?,?,?,?,?)",
                        m, type, userId, key, now);
            }
        } catch (RuntimeException e) {
            log.warn("record reading event failed: {}", e.toString());
        }
    }
}

package com.foresight.admin;

import com.foresight.domain.Times;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.quota.QuotaService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** 后台查看某个用户的次数流水，分页从 0 开始。 */
@Service
public class AdminLedgerService {
    /** 数据库 reason 到后台前端 source 枚举的映射。 */
    static final Map<String, String> SOURCES = Map.of(
            "INITIAL_GRANT", "REGISTER",
            "READING", "CONSUME",
            "INVITE_REWARD", "INVITE_REWARD",
            "ADMIN_ADJUST", "ADMIN_ADJUST",
            "GIFT_CODE", "GIFT_CODE");

    private final JdbcTemplate db;
    private final QuotaService quota;

    public AdminLedgerService(JdbcTemplate db, QuotaService quota) { this.db = db; this.quota = quota; }

    public record LedgerItem(long id, long userId, int change, int balanceAfter, String source, String reason,
                             String operator, String createdAt) {}

    public AdminPages.Page<LedgerItem> ledger(long userId, Integer page, Integer size) {
        int[] p = AdminPages.page(page, size);
        Integer exists = db.queryForObject("select count(*) from users where id = ?", Integer.class, userId);
        if (exists == null || exists == 0) throw new ApiException(ErrorCode.NOT_FOUND, "用户不存在");
        quota.ensureAccount(userId);
        long total = db.queryForObject("select count(*) from quota_ledger where user_id = ?", Long.class, userId);
        List<LedgerItem> list = db.query("select l.id, l.user_id, l.delta, l.balance_after, l.reason, l.note, l.ref, l.created_at, o.username as operator "
                        + "from quota_ledger l left join users o on o.id = l.operator_id where l.user_id = ? order by l.id desc limit ? offset ?",
                (rs, n) -> {
                    String reason = rs.getString("reason");
                    String note = rs.getString("note");
                    String text = QuotaService.REASONS.getOrDefault(reason, reason);
                    if (note != null && !note.isBlank()) text = text + "：" + note;
                    return new LedgerItem(rs.getLong("id"), rs.getLong("user_id"), rs.getInt("delta"), rs.getInt("balance_after"),
                            SOURCES.getOrDefault(reason, reason), text, rs.getString("operator"),
                            Times.format(rs.getObject("created_at", LocalDateTime.class)));
                }, userId, p[1], (long) p[0] * p[1]);
        return new AdminPages.Page<>(list, total, p[0], p[1]);
    }
}

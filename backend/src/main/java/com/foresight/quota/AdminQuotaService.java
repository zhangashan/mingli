package com.foresight.quota;

import com.foresight.domain.Times;
import com.foresight.exception.ApiException;
import com.foresight.repository.UserRepository;
import com.foresight.exception.ErrorCode;
import com.foresight.service.AdminService.AdminPage;
import com.foresight.service.UserService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** 后台查询。分页与其他后台接口一致，从 0 开始。 */
@Service
public class AdminQuotaService {
    private final JdbcTemplate db;
    private final QuotaService quota;
    private final UserRepository users;

    public AdminQuotaService(JdbcTemplate db, QuotaService quota, UserRepository users) { this.db = db; this.quota = quota; this.users = users; }

    /** users.created_at 由 Hibernate 写入，须同样经 JPA 读取，避免 JVM 时区非东八区时出现偏移。 */
    private List<QuotaDtos.AdminUserQuota> withTimes(List<QuotaDtos.AdminUserQuota> rows) {
        Map<Long, String> t = new java.util.HashMap<>();
        users.findAllById(rows.stream().map(QuotaDtos.AdminUserQuota::userId).toList())
                .forEach(u -> t.put(u.getId(), Times.format(u.getCreatedAt())));
        return rows.stream().map(r -> new QuotaDtos.AdminUserQuota(r.userId(), r.username(), r.nickname(), r.phone(), r.role(), r.status(),
                r.remaining(), r.inviteCode(), r.invitedCount(), r.invitedBy(), t.get(r.userId()))).toList();
    }

    private static final String USER_FROM = " from users u left join user_quotas q on q.user_id = u.id "
            + "left join invitations i on i.invitee_id = u.id left join users r on r.id = i.inviter_id";
    private static final String USER_SELECT = "select u.id, u.username, u.nickname, u.phone, u.role, u.status, "
            + "q.remaining, q.invite_code, r.id as r_id, r.username as r_username, r.nickname as r_nickname, "
            + "(select count(*) from invitations x where x.inviter_id = u.id and x.status = 'REWARDED') as invited" + USER_FROM;

    private static final String INVITE_FROM = " from invitations i join users a on a.id = i.inviter_id join users b on b.id = i.invitee_id";
    private static final String INVITE_SELECT = "select i.id, i.invite_code, i.status, i.reward, i.created_at, "
            + "a.id as a_id, a.username as a_username, a.nickname as a_nickname, "
            + "b.id as b_id, b.username as b_username, b.nickname as b_nickname" + INVITE_FROM;

    public AdminPage<QuotaDtos.AdminUserQuota> users(String keyword, Integer page, Integer size) {
        int[] p = page(page, size);
        String kw = like(keyword);
        List<Object> args = new ArrayList<>();
        String where = "";
        if (kw != null) {
            where = " where (lower(u.username) like ? escape '!' or lower(u.nickname) like ? escape '!' "
                    + "or u.phone like ? escape '!' or lower(q.invite_code) like ? escape '!')";
            for (int i = 0; i < 4; i++) args.add(kw);
        }
        long total = db.queryForObject("select count(*)" + USER_FROM + where, Long.class, args.toArray());
        args.add(p[1]); args.add((long) p[0] * p[1]);
        String sql = USER_SELECT + where + " order by u.id desc limit ? offset ?";
        List<QuotaDtos.AdminUserQuota> items = db.query(sql, (rs, n) -> user(rs), args.toArray());
        if (items.stream().anyMatch(x -> x.inviteCode() == null)) {
            items.stream().filter(x -> x.inviteCode() == null).forEach(x -> quota.ensureAccount(x.userId()));
            items = db.query(sql, (rs, n) -> user(rs), args.toArray());
        }
        return new AdminPage<>(withTimes(items), total, p[0], p[1]);
    }

    public QuotaDtos.AdminUserDetail detail(long userId) {
        quota.ensureAccount(userId);
        QuotaDtos.AdminUserQuota u = withTimes(db.query(USER_SELECT + " where u.id = ?", (rs, n) -> user(rs), userId)).stream().findFirst()
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "用户不存在"));
        Map<String, Object> agg = db.queryForMap("select coalesce(sum(reward), 0) as r from invitations where inviter_id = ?", userId);
        QuotaDtos.AdminInvite by = db.query(INVITE_SELECT + " where i.invitee_id = ?", (rs, n) -> invite(rs), userId).stream().findFirst().orElse(null);
        return new QuotaDtos.AdminUserDetail(u, ((Number) agg.get("r")).longValue(), by, quota.adminLedger(userId, 50));
    }

    /** inviterId 为空时在全站邀请关系中搜索。 */
    public AdminPage<QuotaDtos.AdminInvite> invites(Long inviterId, String keyword, Integer page, Integer size) {
        int[] p = page(page, size);
        String kw = like(keyword);
        List<Object> args = new ArrayList<>();
        StringBuilder where = new StringBuilder(" where 1 = 1");
        if (inviterId != null) {
            Integer n = db.queryForObject("select count(*) from users where id = ?", Integer.class, inviterId);
            if (n == null || n == 0) throw new ApiException(ErrorCode.NOT_FOUND, "用户不存在");
            where.append(" and i.inviter_id = ?");
            args.add(inviterId);
        }
        if (kw != null) {
            List<String> cols = new ArrayList<>(List.of("b.username", "b.nickname", "b.phone", "i.invite_code"));
            if (inviterId == null) cols.addAll(List.of("a.username", "a.nickname", "a.phone"));
            where.append(" and (").append(String.join(" or ", cols.stream().map(c -> "lower(" + c + ") like ? escape '!'").toList())).append(")");
            cols.forEach(c -> args.add(kw));
        }
        long total = db.queryForObject("select count(*)" + INVITE_FROM + where, Long.class, args.toArray());
        args.add(p[1]); args.add((long) p[0] * p[1]);
        var items = db.query(INVITE_SELECT + where + " order by i.id desc limit ? offset ?", (rs, n) -> invite(rs), args.toArray());
        return new AdminPage<>(items, total, p[0], p[1]);
    }

    private static QuotaDtos.UserRef ref(ResultSet rs, String p) throws SQLException {
        long id = rs.getLong(p + "_id");
        return rs.wasNull() ? null : new QuotaDtos.UserRef(id, rs.getString(p + "_username"), rs.getString(p + "_nickname"));
    }

    private static QuotaDtos.AdminUserQuota user(ResultSet rs) throws SQLException {
        return new QuotaDtos.AdminUserQuota(rs.getLong("id"), rs.getString("username"), rs.getString("nickname"),
                UserService.maskPhone(rs.getString("phone")), rs.getString("role"), rs.getString("status"),
                rs.getInt("remaining"), rs.getString("invite_code"), rs.getLong("invited"), ref(rs, "r"), null);
    }

    private static QuotaDtos.AdminInvite invite(ResultSet rs) throws SQLException {
        String st = rs.getString("status");
        return new QuotaDtos.AdminInvite(rs.getLong("id"), ref(rs, "a"), ref(rs, "b"), rs.getString("invite_code"), st,
                InviteService.STATUS.getOrDefault(st, st), rs.getInt("reward"), QuotaService.time(rs, "created_at"));
    }

    private static int[] page(Integer page, Integer size) {
        int p = page == null ? 0 : page, s = size == null ? 20 : size;
        if (p < 0 || p > 100_000) throw ApiException.invalid("page", "page 须从0开始且不超过100000");
        return new int[]{p, Math.max(1, Math.min(100, s))};
    }

    private static String like(String keyword) {
        if (keyword == null || keyword.isBlank()) return null;
        String k = keyword.trim();
        if (k.length() > 64) throw ApiException.invalid("keyword", "搜索关键词不能超过64个字符");
        return "%" + k.toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }
}

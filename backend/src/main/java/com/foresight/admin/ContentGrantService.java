package com.foresight.admin;

import com.foresight.domain.Times;
import com.foresight.dto.PageResult;
import com.foresight.entity.User;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.output.ContentCatalog;
import com.foresight.service.AdminService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.*;

/** 管理员按用户单独开放内容类别。整体覆盖，写入管理员审计日志。 */
@Service
public class ContentGrantService {
    public record CategoryOption(String key, String name, List<String> modules, boolean hidden) {}
    public record UserGrants(long userId, String username, List<String> categories, List<CategoryOption> allCategories) {}
    public record GrantUpdate(List<String> categories) {}
    public record GrantUser(long userId, String username, String category, String grantedBy, String createdAt) {}

    private final JdbcTemplate db;
    private final AdminService admin;
    private final ContentCatalog catalog = ContentCatalog.INSTANCE;

    public ContentGrantService(JdbcTemplate db, AdminService admin) { this.db = db; this.admin = admin; }

    private String username(long userId) {
        List<String> names = db.queryForList("select username from users where id = ?", String.class, userId);
        if (names.isEmpty()) throw new ApiException(ErrorCode.NOT_FOUND, "用户不存在");
        return names.get(0);
    }

    private ContentCatalog.Category category(String key) {
        ContentCatalog.Category c = catalog.category(key == null ? null : key.trim().toUpperCase(Locale.ROOT));
        if (c == null) throw ApiException.invalid("category", "内容类别不存在");
        return c;
    }

    private List<String> ordered(Collection<String> keys) {
        return catalog.categories().stream().map(ContentCatalog.Category::key).filter(keys::contains).toList();
    }

    private Set<String> granted(long userId) {
        return new HashSet<>(db.queryForList("select category from user_content_grants where user_id = ?", String.class, userId));
    }

    private UserGrants view(long userId, String username) {
        Set<String> g = granted(userId);
        Set<String> hidden = new HashSet<>(db.queryForList("select category from content_switches where hidden = true", String.class));
        List<CategoryOption> all = new ArrayList<>();
        for (ContentCatalog.Category c : catalog.categories())
            all.add(new CategoryOption(c.key(), c.label(), List.copyOf(catalog.counts(c.key()).keySet()), hidden.contains(c.key())));
        return new UserGrants(userId, username, ordered(g), all);
    }

    public UserGrants get(long userId) { return view(userId, username(userId)); }

    @Transactional
    public UserGrants update(User adminUser, long userId, GrantUpdate body, String ip) {
        String username = username(userId);
        if (body == null || body.categories() == null) throw ApiException.invalid("categories", "请提供 categories");
        Set<String> next = new LinkedHashSet<>();
        for (String k : body.categories()) {
            if (k == null || k.isBlank()) throw ApiException.invalid("categories", "类别键不能为空");
            next.add(category(k).key());
        }
        db.queryForList("select id from users where id = ? for update", Long.class, userId);
        Set<String> old = granted(userId);
        if (old.equals(next)) return view(userId, username);
        Timestamp now = Timestamp.valueOf(Times.now());
        for (String k : old) if (!next.contains(k))
            db.update("delete from user_content_grants where user_id = ? and category = ?", userId, k);
        for (String k : ordered(next)) if (!old.contains(k))
            db.update("insert into user_content_grants (user_id, category, granted_by, created_at) values (?, ?, ?, ?)",
                    userId, k, adminUser.getUsername(), now);
        admin.audit(adminUser.getId(), "UPDATE_CONTENT_GRANTS", "USER", String.valueOf(userId), ip,
                "categories=" + ordered(old).toString().replace(" ", "") + "->" + ordered(next).toString().replace(" ", ""));
        return view(userId, username);
    }

    public PageResult<GrantUser> listByCategory(String category, Integer page, Integer size) {
        ContentCatalog.Category c = category(category);
        int p = page == null ? 1 : page, s = size == null ? 20 : size;
        if (p < 1) throw ApiException.invalid("page", "page 须从1开始");
        if (s < 1 || s > 100) throw ApiException.invalid("size", "size 须在1–100之间");
        long total = db.queryForObject("select count(*) from user_content_grants where category = ?", Long.class, c.key());
        List<GrantUser> list = db.query("select g.user_id, u.username, g.category, g.granted_by, g.created_at from user_content_grants g "
                        + "join users u on u.id = g.user_id where g.category = ? order by g.created_at desc, g.id desc limit ? offset ?",
                (rs, i) -> new GrantUser(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        Times.format(rs.getTimestamp(5).toLocalDateTime())),
                c.key(), s, (long) (p - 1) * s);
        return new PageResult<>(list, p, s, total);
    }
}

package com.foresight.admin;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.domain.Times;
import com.foresight.entity.User;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.output.ContentCatalog;
import com.foresight.output.ContentFilter;
import com.foresight.service.AdminService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.*;

/** 内容类别隐藏开关。每次输出都读取当前状态，修改后立即对所有实例生效。 */
@Service
public class ContentSwitchService {
    public record ModuleCount(String module, String name, int count) {}
    public record ContentSwitch(String key, String name, String description, boolean hidden, int count,
                                List<ModuleCount> modules, String updatedAt, String updatedBy) {}
    public record ContentUpdate(Boolean hidden) {}

    private final JdbcTemplate db;
    private final AdminService admin;
    private final ObjectMapper om;
    private final ContentCatalog catalog = ContentCatalog.INSTANCE;
    private final ContentFilter none;

    public ContentSwitchService(JdbcTemplate db, AdminService admin, ObjectMapper om) {
        this.db = db; this.admin = admin; this.om = om;
        this.none = new ContentFilter(Set.of(), om);
    }

    public ContentFilter filter() {
        List<String> h = db.queryForList("select category from content_switches where hidden = true", String.class);
        return h.isEmpty() ? none : new ContentFilter(new HashSet<>(h), om);
    }

    public <T> T apply(T o) { return filter().apply(o); }

    /** 当前被隐藏的类别键，按类别定义顺序排列，供公开配置接口返回给静态页做运行时过滤。 */
    public List<String> hiddenCategories() {
        Set<String> h = new HashSet<>(db.queryForList("select category from content_switches where hidden = true", String.class));
        return catalog.categories().stream().map(ContentCatalog.Category::key).filter(h::contains).toList();
    }

    /** 整个占项所属类别被隐藏时，按板块关闭的同一错误码拒绝。 */
    public void requireVisible(boolean hidden) {
        if (hidden) throw new ApiException(ErrorCode.MODULE_DISABLED, "该占问事项暂未开放");
    }

    private List<ContentSwitch> query(String only) {
        Map<String, ContentSwitch> rows = new HashMap<>();
        db.query("select category, hidden, updated_by, updated_at from content_switches" + (only == null ? "" : " where category = ?"), rs -> {
            ContentCatalog.Category c = catalog.category(rs.getString(1));
            if (c == null) return;
            List<ModuleCount> ms = new ArrayList<>();
            catalog.counts(c.key()).forEach((m, n) -> ms.add(new ModuleCount(m, catalog.modules().get(m), n)));
            Timestamp at = rs.getTimestamp(4);
            rows.put(c.key(), new ContentSwitch(c.key(), c.label(), c.description(), rs.getBoolean(2),
                    ms.stream().mapToInt(ModuleCount::count).sum(), ms, at == null ? null : Times.format(at.toLocalDateTime()), rs.getString(3)));
        }, only == null ? new Object[0] : new Object[]{only});
        return catalog.categories().stream().map(c -> rows.get(c.key())).filter(Objects::nonNull).toList();
    }

    public List<ContentSwitch> list() { return query(null); }

    @Transactional
    public ContentSwitch update(User adminUser, String key, ContentUpdate body, String ip) {
        ContentCatalog.Category c = catalog.category(key == null ? null : key.trim().toUpperCase(Locale.ROOT));
        if (c == null) throw new ApiException(ErrorCode.NOT_FOUND, "内容类别不存在");
        if (body == null || body.hidden() == null) throw ApiException.invalid("hidden", "请提供 hidden");
        List<Boolean> cur = db.queryForList("select hidden from content_switches where category = ? for update", Boolean.class, c.key());
        if (cur.isEmpty()) throw new ApiException(ErrorCode.NOT_FOUND, "内容类别不存在");
        boolean old = cur.get(0), next = body.hidden();
        if (old == next) return query(c.key()).get(0);
        db.update("update content_switches set hidden = ?, updated_by = ?, updated_at = ? where category = ?",
                next, adminUser.getUsername(), Timestamp.valueOf(Times.now()), c.key());
        admin.audit(adminUser.getId(), "UPDATE_CONTENT", "CONTENT", c.key(), ip, "hidden=" + old + "->" + next);
        return query(c.key()).get(0);
    }
}

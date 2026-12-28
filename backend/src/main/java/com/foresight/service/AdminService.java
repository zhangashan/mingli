package com.foresight.service;

import com.foresight.domain.Times;
import com.foresight.domain.Topic;
import com.foresight.entity.FortuneRecord;
import com.foresight.entity.User;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.repository.FortuneRecordRepository;
import com.foresight.repository.UserRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/** 运营后台业务：统计、用户管理、分享管理。 */
@Service
public class AdminService {
    private final UserRepository users;
    private final FortuneRecordRepository records;
    private final PasswordEncoder encoder;

    public AdminService(UserRepository users, FortuneRecordRepository records, PasswordEncoder encoder) {
        this.users = users; this.records = records; this.encoder = encoder;
    }

    public record TopicCount(String topic, String topicName, long count) {}
    public record DailyPoint(String date, long users, long readings) {}
    public record Overview(long totalUsers, long todayUsers, long disabledUsers, long totalReadings, long todayReadings,
                           long totalShares, List<TopicCount> topicBreakdown, List<DailyPoint> dailyTrend) {}
    public record AdminUser(Long id, String username, String nickname, String phone, String role, String status,
                            String registerDeviceId, String createdAt, long readingCount) {}
    public record AdminShare(String shareToken, Long readingId, String topic, String topicName, String ownerUsername,
                             boolean birthVisible, String createdAt) {}
    public record AdminPage<T>(List<T> items, long total, int page, int size) {}

    /** 后台分页为 0 起始；page < 0 报错，size 限制在 1–100。 */
    static PageRequest pageOf(Integer page, Integer size, Sort sort) {
        int p = page == null ? 0 : page;
        int s = size == null ? 20 : size;
        if (p < 0) throw ApiException.invalid("page", "page 须从0开始");
        if (s < 1) s = 1;
        if (s > 100) s = 100;
        return PageRequest.of(p, s, sort);
    }

    @Transactional(readOnly = true)
    public Overview overview() {
        LocalDate today = Times.now().toLocalDate();
        LocalDateTime todayStart = today.atStartOfDay();
        LocalDateTime tomorrow = today.plusDays(1).atStartOfDay();
        LocalDate first = today.minusDays(6);

        Map<LocalDate, Long> userDays = new HashMap<>();
        for (LocalDateTime t : users.createdSince(first.atStartOfDay())) userDays.merge(t.toLocalDate(), 1L, Long::sum);
        Map<LocalDate, Long> readingDays = new HashMap<>();
        for (LocalDateTime t : records.createdSince(first.atStartOfDay())) readingDays.merge(t.toLocalDate(), 1L, Long::sum);
        List<DailyPoint> trend = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate d = first.plusDays(i);
            trend.add(new DailyPoint(d.toString(), userDays.getOrDefault(d, 0L), readingDays.getOrDefault(d, 0L)));
        }

        Map<Topic, Long> byTopic = new EnumMap<>(Topic.class);
        for (Object[] row : records.countByTopic()) byTopic.put((Topic) row[0], ((Number) row[1]).longValue());
        List<TopicCount> breakdown = new ArrayList<>();
        for (Topic t : Topic.values()) {
            Long c = byTopic.get(t);
            if (c != null && c > 0) breakdown.add(new TopicCount(t.name(), t.label, c));
        }

        return new Overview(users.count(), users.countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(todayStart, tomorrow),
                users.countByStatus("DISABLED"), records.count(),
                records.countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(todayStart, tomorrow),
                records.countByShareTokenIsNotNull(), breakdown, trend);
    }

    @Transactional(readOnly = true)
    public AdminPage<AdminUser> listUsers(String keyword, String status, Integer page, Integer size) {
        PageRequest pr = pageOf(page, size, Sort.by(Sort.Direction.DESC, "id"));
        String st = status == null || status.isBlank() ? null : status.trim().toUpperCase(Locale.ROOT);
        if (st != null && !st.equals("ACTIVE") && !st.equals("DISABLED")) throw ApiException.invalid("status", "status 须为 ACTIVE 或 DISABLED");
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim().toLowerCase(Locale.ROOT);
        Specification<User> spec = (root, q, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (st != null) ps.add(cb.equal(root.get("status"), st));
            if (kw != null) {
                String like = "%" + kw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
                ps.add(cb.or(
                        cb.like(cb.lower(root.get("username")), like, '\\'),
                        cb.like(cb.lower(root.get("nickname")), like, '\\'),
                        cb.like(cb.lower(root.get("phone")), like, '\\')));
            }
            return cb.and(ps.toArray(Predicate[]::new));
        };
        Page<User> pg = users.findAll(spec, pr);
        List<Long> ids = pg.getContent().stream().map(User::getId).toList();
        Map<Long, Long> counts = new HashMap<>();
        if (!ids.isEmpty()) for (Object[] row : records.countByUserIds(ids)) counts.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        List<AdminUser> items = pg.getContent().stream().map(u -> new AdminUser(u.getId(), u.getUsername(), u.getNickname(), u.getPhone(),
                u.getRole(), u.getStatus(), u.getRegisterDeviceId(), Times.format(u.getCreatedAt()), counts.getOrDefault(u.getId(), 0L))).toList();
        return new AdminPage<>(items, pg.getTotalElements(), pr.getPageNumber(), pr.getPageSize());
    }

    private User load(Long id) {
        return users.findById(id).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "用户不存在"));
    }

    @Transactional
    public void resetPassword(Long id, String newPassword) {
        User u = load(id);
        if (newPassword == null || newPassword.length() < 6) throw ApiException.invalid("newPassword", "新密码长度须至少6位");
        if (newPassword.length() > 64 || newPassword.getBytes(StandardCharsets.UTF_8).length > 72) throw ApiException.invalid("newPassword", "密码过长");
        u.setPasswordHash(encoder.encode(newPassword));
        u.setUpdatedAt(Times.now());
    }

    @Transactional
    public void unbindDevice(Long id) {
        User u = load(id);
        u.setRegisterDeviceId(null);
        u.setUpdatedAt(Times.now());
    }

    @Transactional
    public Map<String, Object> setStatus(Long adminId, Long id, String status) {
        String st = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
        if (!st.equals("ACTIVE") && !st.equals("DISABLED")) throw ApiException.invalid("status", "status 须为 ACTIVE 或 DISABLED");
        User u = load(id);
        if (st.equals("DISABLED") && id.equals(adminId)) throw ApiException.invalid("status", "不能禁用当前登录的管理员账号");
        u.setStatus(st);
        u.setUpdatedAt(Times.now());
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.getId());
        m.put("status", st);
        return m;
    }

    @Transactional(readOnly = true)
    public AdminPage<AdminShare> listShares(Integer page, Integer size) {
        PageRequest pr = pageOf(page, size, Sort.by(Sort.Direction.DESC, "id"));
        Page<FortuneRecord> pg = records.findByShareTokenIsNotNull(pr);
        Set<Long> ownerIds = new HashSet<>();
        for (FortuneRecord r : pg.getContent()) if (r.getUserId() != null) ownerIds.add(r.getUserId());
        Map<Long, String> names = new HashMap<>();
        if (!ownerIds.isEmpty()) for (User u : users.findAllById(ownerIds)) names.put(u.getId(), u.getUsername());
        List<AdminShare> items = pg.getContent().stream().map(r -> new AdminShare(r.getShareToken(), r.getId(),
                r.getTopic().name(), r.getTopic().label, r.getUserId() == null ? null : names.get(r.getUserId()),
                r.getShareShowBirth(), Times.format(r.getCreatedAt()))).toList();
        return new AdminPage<>(items, pg.getTotalElements(), pr.getPageNumber(), pr.getPageSize());
    }

    /** 下架分享：清除分享令牌，原分享链接随即失效。 */
    @Transactional
    public void revokeShare(String shareToken) {
        FortuneRecord r = records.findByShareToken(shareToken)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "分享不存在或已下架"));
        r.setShareToken(null);
        r.setShareShowBirth(false);
    }
}

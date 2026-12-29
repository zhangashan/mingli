package com.foresight.admin;

import com.foresight.exception.ApiException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * 数据报表。日期按北京时间自然日，from / to 均含当天。
 * 留存：某注册日队列中的用户，在注册后第 1 / 7 / 30 天当天有活跃记录（携带有效登录凭证访问过接口）的比例。
 */
@Service
public class ReportService {
    static final int MAX_DAYS = 366;

    private final JdbcTemplate db;

    public ReportService(JdbcTemplate db) { this.db = db; }

    public record DailyCount(String date, long count) {}
    public record ModuleCount(String module, String moduleName, long count) {}
    public record Registrations(long total, List<DailyCount> daily) {}
    public record Readings(long total, List<ModuleCount> byModule, List<DailyCount> daily) {}
    public record InviteConversion(long registrations, long invitedRegistrations, long inviters, double conversionRate) {}
    public record RetentionPoint(String date, long cohortSize, Double nextDay, Double day7, Double day30) {}
    public record RetentionSummary(Double nextDay, Double day7, Double day30) {}
    public record Retention(RetentionSummary summary, List<RetentionPoint> cohorts) {}
    public record GiftRedemptions(long total, long quotaGranted, List<DailyCount> daily) {}
    public record Overview(String from, String to, Registrations registrations, Readings readings, InviteConversion inviteConversion,
                           Retention retention, GiftRedemptions giftRedemptions) {}

    private static LocalDate parse(String s, String field) {
        if (s == null || s.isBlank()) return null;
        try { return com.foresight.service.DateBounds.check(LocalDate.parse(s.trim()), field); }
        catch (java.time.DateTimeException e) { throw ApiException.invalid(field, field + " 须为 YYYY-MM-DD"); }
    }

    private static Double ratio(long a, long b) { return b == 0 ? null : Math.round(a * 10000.0 / b) / 10000.0; }

    @Transactional(readOnly = true)
    public Overview overview(String fromRaw, String toRaw) {
        LocalDate today = ActivityTracker.today();
        LocalDate to = parse(toRaw, "to");
        LocalDate from = parse(fromRaw, "from");
        if (to == null) to = today;
        if (from == null) from = to.minusDays(29);
        if (from.isAfter(to)) throw ApiException.invalid("from", "开始日期不能晚于结束日期");
        if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_DAYS) throw ApiException.invalid("from", "统计区间不能超过 " + MAX_DAYS + " 天");
        LocalDateTime start = from.atStartOfDay(), end = to.plusDays(1).atStartOfDay();

        List<LocalDate> days = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) days.add(d);

        // 注册：users.created_at 由 JPA 写入，这里同样经 JPA 读取，避免时区偏移。
        Map<LocalDate, List<Long>> cohorts = new TreeMap<>();
        Map<Long, LocalDate> regDay = new HashMap<>();
        for (UserRow u : userRows()) {
            regDay.put(u.id(), u.day());
            if (!u.day().isBefore(from) && !u.day().isAfter(to)) cohorts.computeIfAbsent(u.day(), k -> new ArrayList<>()).add(u.id());
        }
        List<DailyCount> regDaily = new ArrayList<>();
        long regTotal = 0;
        for (LocalDate d : days) {
            long c = cohorts.getOrDefault(d, List.of()).size();
            regDaily.add(new DailyCount(d.toString(), c));
            regTotal += c;
        }

        // 测算量
        Map<LocalDate, Long> readDaily = new HashMap<>();
        db.query("select created_at from reading_events where created_at >= ? and created_at < ?", rs -> {
            readDaily.merge(rs.getObject(1, LocalDateTime.class).toLocalDate(), 1L, Long::sum);
        }, start, end);
        Map<String, Long> byModule = new HashMap<>();
        db.query("select module, count(*) from reading_events where created_at >= ? and created_at < ? group by module", rs -> {
            byModule.put(rs.getString(1), rs.getLong(2));
        }, start, end);
        List<ModuleCount> modules = new ArrayList<>();
        long readTotal = 0;
        for (ModuleSwitchService.Module m : ModuleSwitchService.Module.values()) {
            long c = byModule.getOrDefault(m.name(), 0L);
            modules.add(new ModuleCount(m.name(), m.label, c));
            readTotal += c;
        }
        modules.sort((a, b) -> Long.compare(b.count(), a.count()));
        List<DailyCount> readingsDaily = days.stream().map(d -> new DailyCount(d.toString(), readDaily.getOrDefault(d, 0L))).toList();

        // 邀请转化：区间内注册的用户中，通过邀请码注册（存在邀请关系）的比例
        Set<Long> invited = new HashSet<>(db.queryForList("select invitee_id from invitations", Long.class));
        long invitedCount = 0;
        Set<Long> inviters = new HashSet<>();
        Set<Long> cohortUsers = new HashSet<>();
        cohorts.values().forEach(cohortUsers::addAll);
        for (Long id : cohortUsers) if (invited.contains(id)) invitedCount++;
        db.query("select inviter_id, invitee_id from invitations", rs -> {
            if (cohortUsers.contains(rs.getLong(2))) inviters.add(rs.getLong(1));
        });
        double conv = regTotal == 0 ? 0 : Math.round(invitedCount * 10000.0 / regTotal) / 10000.0;

        // 留存
        Map<Long, Set<LocalDate>> active = new HashMap<>();
        if (!regDay.isEmpty()) {
            db.query("select user_id, activity_date from user_activity_days where activity_date >= ?", rs -> {
                active.computeIfAbsent(rs.getLong(1), k -> new HashSet<>()).add(rs.getObject(2, Date.class).toLocalDate());
            }, from.plusDays(1));
        }
        List<RetentionPoint> points = new ArrayList<>();
        long[] sumSize = new long[3], sumRet = new long[3];
        int[] offs = {1, 7, 30};
        for (LocalDate d : days) {
            List<Long> ids = cohorts.getOrDefault(d, List.of());
            Double[] rates = new Double[3];
            for (int k = 0; k < 3; k++) {
                LocalDate target = d.plusDays(offs[k]);
                if (target.isAfter(today) || ids.isEmpty()) continue;
                long ret = 0;
                for (Long id : ids) if (active.getOrDefault(id, Set.of()).contains(target)) ret++;
                rates[k] = ratio(ret, ids.size());
                sumSize[k] += ids.size();
                sumRet[k] += ret;
            }
            points.add(new RetentionPoint(d.toString(), ids.size(), rates[0], rates[1], rates[2]));
        }
        RetentionSummary summary = new RetentionSummary(ratio(sumRet[0], sumSize[0]), ratio(sumRet[1], sumSize[1]), ratio(sumRet[2], sumSize[2]));

        // 礼品码兑换
        Map<LocalDate, Long> giftDaily = new HashMap<>();
        long[] granted = {0};
        db.query("select redeemed_at, grant_quota from gift_code_redemptions where redeemed_at >= ? and redeemed_at < ?", rs -> {
            giftDaily.merge(rs.getObject(1, LocalDateTime.class).toLocalDate(), 1L, Long::sum);
            granted[0] += rs.getInt(2);
        }, start, end);
        List<DailyCount> gDaily = days.stream().map(d -> new DailyCount(d.toString(), giftDaily.getOrDefault(d, 0L))).toList();
        long gTotal = gDaily.stream().mapToLong(DailyCount::count).sum();

        return new Overview(from.toString(), to.toString(), new Registrations(regTotal, regDaily),
                new Readings(readTotal, modules, readingsDaily),
                new InviteConversion(regTotal, invitedCount, inviters.size(), conv),
                new Retention(summary, points),
                new GiftRedemptions(gTotal, granted[0], gDaily));
    }

    private record UserRow(long id, LocalDate day) {}

    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager em;

    @SuppressWarnings("unchecked")
    private List<UserRow> userRows() {
        List<Object[]> rows = em.createQuery("select u.id, u.createdAt from User u where u.role <> 'ADMIN'").getResultList();
        List<UserRow> out = new ArrayList<>();
        for (Object[] r : rows) out.add(new UserRow((Long) r[0], ((LocalDateTime) r[1]).toLocalDate()));
        return out;
    }
}

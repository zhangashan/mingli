package com.foresight.retention;

import com.foresight.domain.Times;
import com.foresight.entity.SiteConfig;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.quota.QuotaService;
import com.foresight.repository.SiteConfigRepository;
import com.foresight.security.Caller;
import com.foresight.service.AdminService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Date;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

/** 每日签到：仅登录用户，北京时间自然日每天一次；签到记录与次数入账在同一事务内。 */
@Service
public class CheckinService {
    public static final String REWARD = "checkin_reward";
    public static final String ENABLED = "checkin_enabled";
    public static final int DEFAULT_REWARD = 1;
    public static final boolean DEFAULT_ENABLED = true;
    static final int MAX_REWARD = 1000;

    private final JdbcTemplate db;
    private final SiteConfigRepository configs;
    private final QuotaService quota;
    private final AdminService admin;
    private final TransactionTemplate tx;
    private volatile Clock clock = Clock.system(QuotaService.ZONE);

    public CheckinService(JdbcTemplate db, SiteConfigRepository configs, QuotaService quota, AdminService admin, PlatformTransactionManager tm) {
        this.db = db; this.configs = configs; this.quota = quota; this.admin = admin;
        this.tx = new TransactionTemplate(tm);
    }

    /** 供测试注入可控时钟。 */
    public void setClock(Clock c) { clock = c == null ? Clock.system(QuotaService.ZONE) : c.withZone(QuotaService.ZONE); }

    LocalDate today() { return LocalDate.now(clock); }

    public record Config(int checkinReward, boolean checkinEnabled) {}
    public record ConfigUpdate(Integer checkinReward, Boolean checkinEnabled) {}
    public record Status(boolean enabled, int reward, boolean checkedInToday, int streak, String today,
                         int monthCheckins, List<String> monthDates, Integer remaining) {}
    public record Result(String date, int reward, int streak, int remaining) {}

    public Config config() {
        int reward = DEFAULT_REWARD;
        boolean enabled = DEFAULT_ENABLED;
        for (SiteConfig c : configs.findAllById(List.of(REWARD, ENABLED))) {
            if (REWARD.equals(c.getKey())) {
                try { int n = Integer.parseInt(c.getValue().trim()); if (n >= 0 && n <= MAX_REWARD) reward = n; } catch (RuntimeException ignored) { }
            } else if (ENABLED.equals(c.getKey())) {
                enabled = !"false".equalsIgnoreCase(String.valueOf(c.getValue()).trim());
            }
        }
        return new Config(reward, enabled);
    }

    public Config updateConfig(long adminId, ConfigUpdate u, String ip) {
        if (u == null || (u.checkinReward() == null && u.checkinEnabled() == null)) throw ApiException.invalid("config", "请提供要修改的配置");
        if (u.checkinReward() != null && (u.checkinReward() < 0 || u.checkinReward() > MAX_REWARD))
            throw ApiException.invalid("checkinReward", "签到奖励次数须在 0–" + MAX_REWARD + " 之间");
        Config before = config();
        tx.executeWithoutResult(s -> {
            put(REWARD, u.checkinReward() == null ? null : u.checkinReward().toString());
            put(ENABLED, u.checkinEnabled() == null ? null : u.checkinEnabled().toString());
        });
        Config after = config();
        admin.audit(adminId, "UPDATE_CHECKIN_CONFIG", "SITE_CONFIG", "checkin", ip, "before=" + before + ",after=" + after);
        return after;
    }

    private void put(String key, String v) {
        if (v == null) return;
        SiteConfig c = configs.findById(key).orElseGet(() -> new SiteConfig(key, null, null));
        c.setValue(v);
        c.setUpdatedAt(Times.now());
        configs.save(c);
    }

    private record Row(LocalDate date, int streak) {}

    private Row last(long userId) {
        List<Row> rows = db.query("select checkin_date, streak from user_checkins where user_id = ? order by checkin_date desc limit 1",
                (rs, i) -> new Row(rs.getDate(1).toLocalDate(), rs.getInt(2)), userId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    public Status status(Caller c, String month) {
        long uid = c.requireUser();
        LocalDate today = today();
        YearMonth ym;
        try { ym = month == null || month.isBlank() ? YearMonth.from(today) : YearMonth.parse(month.trim()); }
        catch (RuntimeException e) { throw ApiException.invalid("month", "月份格式应为 YYYY-MM"); }
        com.foresight.service.DateBounds.check(ym.atDay(1), "month");
        Config cfg = config();
        Row last = last(uid);
        boolean checkedToday = last != null && last.date().equals(today);
        int streak = 0;
        if (last != null && (checkedToday || last.date().equals(today.minusDays(1)))) streak = last.streak();
        List<String> dates = db.query("select checkin_date from user_checkins where user_id = ? and checkin_date >= ? and checkin_date <= ? order by checkin_date",
                (rs, i) -> rs.getDate(1).toLocalDate().toString(), uid, Date.valueOf(ym.atDay(1)), Date.valueOf(ym.atEndOfMonth()));
        quota.ensureAccount(uid);
        return new Status(cfg.checkinEnabled(), cfg.checkinReward(), checkedToday, streak, today.toString(), dates.size(), dates, quota.balance(uid));
    }

    public Result checkin(Caller c) {
        long uid = c.requireUser();
        Config cfg = config();
        if (!cfg.checkinEnabled()) throw new ApiException(ErrorCode.CHECKIN_DISABLED);
        quota.ensureAccount(uid);
        LocalDate today = today();
        try {
            return tx.execute(s -> {
                Row last = last(uid);
                if (last != null && last.date().equals(today)) throw new ApiException(ErrorCode.ALREADY_CHECKED_IN);
                int streak = last != null && last.date().equals(today.minusDays(1)) ? last.streak() + 1 : 1;
                db.update("insert into user_checkins (user_id, checkin_date, streak, reward, created_at) values (?,?,?,?,?)",
                        uid, Date.valueOf(today), streak, cfg.checkinReward(), Times.now());
                int remaining = quota.grantCheckin(uid, cfg.checkinReward(), "checkin:" + today);
                return new Result(today.toString(), cfg.checkinReward(), streak, remaining);
            });
        } catch (DuplicateKeyException e) {
            throw new ApiException(ErrorCode.ALREADY_CHECKED_IN);
        }
    }
}

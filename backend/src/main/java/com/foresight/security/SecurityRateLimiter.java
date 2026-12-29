package com.foresight.security;

import com.foresight.domain.Times;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.ToLongFunction;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 进程内有界线程安全限流与防暴力破解组件：
 * - 接口级每分钟滑动窗口限流（Auth / Guest / API）
 * - 登录按 (IP + 用户名) 连续失败 N 次锁定 M 分钟
 * - 单 IP 每日创建游客会话上限
 * - 单 IP 每日注册账号上限
 */
@Component
public class SecurityRateLimiter {
    private static final int MAX_ENTRIES = 50_000;
    private static final long MINUTE_MS = 60_000L;

    private final int authPerMinute;
    private final int guestPerMinute;
    private final int apiPerMinute;
    private final int loginMaxFailures;
    private final int loginLockoutMinutes;
    private final int guestSessionsPerIpPerDay;
    private final int registerPerIpPerDay;

    @Value("${app.security.rate-limit.invite-check-per-minute:10}")
    private int inviteCheckPerMinute = 10;

    private Clock clock = Clock.system(Times.BEIJING);

    private final ConcurrentHashMap<String, WindowBucket> minuteBuckets = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, LoginState> loginStates = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, DailyCounter> guestDaily = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, DailyCounter> registerDaily = new ConcurrentHashMap<>();

    public SecurityRateLimiter(
            @Value("${app.security.rate-limit.auth-per-minute:20}") int authPerMinute,
            @Value("${app.security.rate-limit.guest-per-minute:20}") int guestPerMinute,
            @Value("${app.security.rate-limit.api-per-minute:60}") int apiPerMinute,
            @Value("${app.security.rate-limit.login-max-failures:5}") int loginMaxFailures,
            @Value("${app.security.rate-limit.login-lockout-minutes:15}") int loginLockoutMinutes,
            @Value("${app.security.rate-limit.guest-sessions-per-ip-per-day:20}") int guestSessionsPerIpPerDay,
            @Value("${app.security.rate-limit.register-per-ip-per-day:3}") int registerPerIpPerDay) {
        this.authPerMinute = Math.max(1, authPerMinute);
        this.guestPerMinute = Math.max(1, guestPerMinute);
        this.apiPerMinute = Math.max(1, apiPerMinute);
        this.loginMaxFailures = Math.max(1, loginMaxFailures);
        this.loginLockoutMinutes = Math.max(1, loginLockoutMinutes);
        this.guestSessionsPerIpPerDay = Math.max(1, guestSessionsPerIpPerDay);
        this.registerPerIpPerDay = Math.max(1, registerPerIpPerDay);
    }

    @Value("${app.security.rate-limit.gift-redeem-user-per-minute:5}")
    private int giftRedeemUserPerMinute = 5;
    @Value("${app.security.rate-limit.gift-redeem-ip-per-minute:10}")
    private int giftRedeemIpPerMinute = 10;

    public enum Group { AUTH, GUEST, API, INVITE }

    /** 礼品码兑换限流：同一用户与同一 IP 各自按分钟计数，防止枚举礼品码。 */
    public boolean allowGiftRedeem(long userId, String ip) {
        if (minuteBuckets.size() > MAX_ENTRIES) pruneMinuteBuckets();
        long now = clock.millis();
        boolean user = minuteBuckets.computeIfAbsent("GIFT_USER|" + userId, k -> new WindowBucket())
                .tryAcquire(now, MINUTE_MS, Math.max(1, giftRedeemUserPerMinute));
        boolean addr = minuteBuckets.computeIfAbsent("GIFT_IP|" + safeIp(ip), k -> new WindowBucket())
                .tryAcquire(now, MINUTE_MS, Math.max(1, giftRedeemIpPerMinute));
        return user && addr;
    }

    /** 邀请码校验限流（含注册时提交的邀请码），防止枚举。在调用点检查，不受 URL 编码影响。 */
    public void checkInviteLookup(String ip, String path) {
        if (allowRequest(Group.INVITE, ip)) return;
        SecurityAuditLogger.log("RATE_LIMIT_EXCEEDED", ip, null, null, path, "group=INVITE");
        throw new ApiException(ErrorCode.TOO_MANY_REQUESTS, "邀请码校验过于频繁，请稍后再试");
    }

    public boolean allowRequest(Group group, String ip) {
        int limit = switch (group) {
            case AUTH -> authPerMinute;
            case GUEST -> guestPerMinute;
            case API -> apiPerMinute;
            case INVITE -> Math.max(1, inviteCheckPerMinute);
        };
        if (minuteBuckets.size() > MAX_ENTRIES) pruneMinuteBuckets();
        String key = group.name() + "|" + safeIp(ip);
        long now = clock.millis();
        WindowBucket bucket = minuteBuckets.computeIfAbsent(key, k -> new WindowBucket());
        return bucket.tryAcquire(now, MINUTE_MS, limit);
    }

    /** 规范化用户名：NFKC、去掉零宽等格式字符与组合附加符号、去空白、转小写，使 MySQL ai_ci 视为相同的写法落到同一个锁定键。 */
    public static String normalizeUsername(String raw) {
        if (raw == null) return "";
        String s = java.text.Normalizer.normalize(raw, java.text.Normalizer.Form.NFKC);
        s = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD);
        StringBuilder sb = new StringBuilder(s.length());
        s.codePoints().forEach(cp -> {
            int t = Character.getType(cp);
            if (t == Character.FORMAT || t == Character.NON_SPACING_MARK || t == Character.ENCLOSING_MARK || t == Character.COMBINING_SPACING_MARK) return;
            if (Character.isISOControl(cp) || Character.isWhitespace(cp) || Character.isSpaceChar(cp)) return;
            sb.appendCodePoint(cp);
        });
        return java.text.Normalizer.normalize(sb.toString(), java.text.Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
    }

    private boolean locked(String key) {
        LoginState st = loginStates.get(key);
        if (st == null) return false;
        long now = clock.millis();
        synchronized (st) {
            if (st.lockedUntil > now) return true;
            if (st.lockedUntil > 0) { st.lockedUntil = 0; st.failures = 0; }
            return false;
        }
    }

    private void lockedError(String ip, String username, String scope) {
        SecurityAuditLogger.log("LOGIN_LOCKED", ip, null, username, "/api/v1/auth/login", scope);
        throw new ApiException(ErrorCode.TOO_MANY_REQUESTS, "登录失败次数过多，请" + loginLockoutMinutes + "分钟后再试");
    }

    /** 按 IP + 规范化用户名检查锁定。 */
    public void checkLoginLockout(String ip, String username) {
        if (locked(loginKey(ip, username))) lockedError(ip, username, "account_ip_locked");
    }

    /** 账号存在时再按 userId 检查锁定，防止用等价写法或更换 IP 绕过。 */
    public void checkLoginLockoutByUser(String ip, long userId, String username) {
        if (locked("uid|" + safeIp(ip) + "|" + userId)) lockedError(ip, username, "account_locked");
    }

    private void fail(String key) {
        if (loginStates.size() > MAX_ENTRIES) pruneLoginStates();
        long now = clock.millis();
        LoginState st = loginStates.computeIfAbsent(key, k -> new LoginState());
        synchronized (st) {
            if (st.lockedUntil > now) return;
            st.failures++;
            st.lastFailureAt = now;
            if (st.failures >= loginMaxFailures) {
                st.lockedUntil = now + loginLockoutMinutes * MINUTE_MS;
                st.failures = 0;
            }
        }
    }

    public void recordLoginFailureByUser(String ip, long userId) {
        fail("uid|" + safeIp(ip) + "|" + userId);
    }

    public void clearLoginFailuresByUser(String ip, long userId) {
        loginStates.remove("uid|" + safeIp(ip) + "|" + userId);
    }

    /** 修改密码时原密码错误的次数限制，按用户计数。 */
    public void checkPasswordChangeLockout(long userId) {
        if (locked("pwd|" + userId)) throw new ApiException(ErrorCode.TOO_MANY_REQUESTS, "原密码错误次数过多，请" + loginLockoutMinutes + "分钟后再试");
    }

    public void recordPasswordChangeFailure(long userId) { fail("pwd|" + userId); }

    public void clearPasswordChangeFailures(long userId) { loginStates.remove("pwd|" + userId); }

    public void recordLoginFailure(String ip, String username) {
        String key = loginKey(ip, username);
        boolean wasLocked = locked(key);
        fail(key);
        if (!wasLocked && locked(key)) {
            SecurityAuditLogger.log("LOGIN_LOCKED", ip, null, username, "/api/v1/auth/login",
                    "consecutive_failures=" + loginMaxFailures + ",lockoutMinutes=" + loginLockoutMinutes);
        }
    }

    public void clearLoginFailures(String ip, String username) {
        loginStates.remove(loginKey(ip, username));
    }

    public void checkGuestSessionDaily(String ip) {
        if (!acquireDaily(guestDaily, safeIp(ip), guestSessionsPerIpPerDay)) {
            SecurityAuditLogger.log("RATE_LIMIT_EXCEEDED", ip, null, null, "/api/v1/guest/session", "daily_guest_session_cap");
            throw new ApiException(ErrorCode.TOO_MANY_REQUESTS, "今日创建游客会话次数已达上限，请明天再试");
        }
    }

    public void checkRegisterDaily(String ip) {
        if (!acquireDaily(registerDaily, safeIp(ip), registerPerIpPerDay)) {
            SecurityAuditLogger.log("RATE_LIMIT_EXCEEDED", ip, null, null, "/api/v1/auth/register", "daily_register_cap");
            throw new ApiException(ErrorCode.TOO_MANY_REQUESTS, "当前网络今日注册次数已达上限，请明天再试");
        }
    }

    /** 供测试清理状态。 */
    public void resetAll() {
        minuteBuckets.clear();
        loginStates.clear();
        guestDaily.clear();
        registerDaily.clear();
    }

    /** 供测试注入可控时钟。 */
    public void setClock(Clock clock) {
        this.clock = clock == null ? Clock.system(Times.BEIJING) : clock;
    }

    private boolean acquireDaily(ConcurrentHashMap<String, DailyCounter> map, String ip, int limit) {
        LocalDate today = LocalDate.now(clock);
        if (map.size() > MAX_ENTRIES) {
            map.entrySet().removeIf(e -> !e.getValue().date.equals(today));
            evictOldest(map, e -> e.getValue().createdAt);
        }
        String key = ip + "|" + today;
        DailyCounter counter = map.computeIfAbsent(key, k -> new DailyCounter(today));
        while (true) {
            int cur = counter.count.get();
            if (cur >= limit) return false;
            if (counter.count.compareAndSet(cur, cur + 1)) return true;
        }
    }

    private void pruneMinuteBuckets() {
        long cutoff = clock.millis() - MINUTE_MS;
        minuteBuckets.entrySet().removeIf(e -> e.getValue().isIdleBefore(cutoff));
        evictOldest(minuteBuckets, e -> e.getValue().lastSeen());
    }

    private void pruneLoginStates() {
        long now = clock.millis();
        long stale = now - Math.max(loginLockoutMinutes, 30) * MINUTE_MS;
        loginStates.entrySet().removeIf(e -> {
            LoginState s = e.getValue();
            synchronized (s) {
                return s.lockedUntil <= now && s.lastFailureAt < stale;
            }
        });
        if (loginStates.size() > MAX_ENTRIES) {
            // 绝不淘汰仍处于锁定期的条目；只淘汰未锁定且最久未失败的条目。
            List<Map.Entry<String, LoginState>> candidates = new ArrayList<>();
            for (Map.Entry<String, LoginState> e : loginStates.entrySet()) {
                LoginState s = e.getValue();
                synchronized (s) {
                    if (s.lockedUntil <= now) candidates.add(e);
                }
            }
            candidates.sort(Comparator.comparingLong(e -> {
                LoginState s = e.getValue();
                synchronized (s) { return s.lastFailureAt; }
            }));
            int overflow = loginStates.size() - MAX_ENTRIES;
            for (int i = 0; i < overflow && i < candidates.size(); i++) {
                loginStates.remove(candidates.get(i).getKey(), candidates.get(i).getValue());
            }
        }
    }


    /** 超出上限时仅淘汰最旧条目，绝不整体 clear。 */
    private static <V> void evictOldest(ConcurrentHashMap<String, V> map, ToLongFunction<Map.Entry<String, V>> age) {
        int overflow = map.size() - MAX_ENTRIES;
        if (overflow <= 0) return;
        List<Map.Entry<String, V>> entries = new ArrayList<>(map.entrySet());
        entries.sort(Comparator.comparingLong(age));
        for (int i = 0; i < overflow && i < entries.size(); i++) {
            map.remove(entries.get(i).getKey(), entries.get(i).getValue());
        }
    }

    private static String loginKey(String ip, String username) {
        return safeIp(ip) + "|" + normalizeUsername(username);
    }

    /** IPv6 按 /64 归并，防止同一网段内轮换地址绕过限流。 */
    static String safeIp(String ip) {
        return com.foresight.quota.QuotaService.ipBucket(ip);
    }

    private static final class WindowBucket {
        private final Deque<Long> timestamps = new ArrayDeque<>();
        private long lastSeen;

        synchronized long lastSeen() { return lastSeen; }

        synchronized boolean tryAcquire(long now, long windowMs, int limit) {
            long cutoff = now - windowMs;
            while (!timestamps.isEmpty() && timestamps.peekFirst() <= cutoff) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= limit) {
                lastSeen = now;
                return false;
            }
            timestamps.addLast(now);
            lastSeen = now;
            return true;
        }

        synchronized boolean isIdleBefore(long cutoff) {
            return lastSeen < cutoff;
        }
    }

    private static final class LoginState {
        int failures;
        long lastFailureAt;
        long lockedUntil;
    }

    private static final class DailyCounter {
        final LocalDate date;
        final long createdAt = System.nanoTime();
        final AtomicInteger count = new AtomicInteger(0);
        DailyCounter(LocalDate date) { this.date = date; }
    }
}

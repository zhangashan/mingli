package com.foresight.quota;

import com.foresight.dto.Chart;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.security.Caller;
import com.foresight.security.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.function.Supplier;

/** 测算入口的扣次闸门。先算出结果，成功后才原子扣减；失败或参数错误不扣。 */
@Component
public class ReadingGate {
    public static final String DEVICE_HEADER = "X-Device-Id";
    public static final String PASS_HEADER = "X-Reading-Pass";
    public static final String REMAINING_HEADER = "X-Quota-Remaining";

    private final QuotaService quota;
    private final QuotaConfigService config;
    private final ReadingPass passes;
    private final TransactionTemplate tx;
    private volatile boolean enabled;

    public ReadingGate(QuotaService quota, QuotaConfigService config, ReadingPass passes, PlatformTransactionManager tm,
                       @Value("${app.quota.enabled:true}") boolean enabled) {
        this.quota = quota; this.config = config; this.passes = passes;
        this.tx = new TransactionTemplate(tm);
        this.enabled = enabled;
    }

    /** 供测试开关。 */
    public void setEnabled(boolean v) { enabled = v; }
    public boolean enabled() { return enabled; }

    public static String device(HttpServletRequest req) { return InviteCodes.device(req.getHeader(DEVICE_HEADER)); }

    private record Payer(Long userId, List<QuotaService.Subject> subjects, QuotaService.GuestLimits limits, boolean hasDevice, String owner) {
        boolean user() { return userId != null; }
    }

    private record Done<X>(X out, Integer left, String pass) {}

    private Payer payer(Caller c, HttpServletRequest req) {
        if (c.isUser()) {
            quota.ensureAccount(c.userId());
            return new Payer(c.userId(), null, null, false, "u:" + c.userId());
        }
        String device = device(req);
        String ip = ClientIpResolver.resolve(req);
        QuotaDtos.Config cfg = config.get();
        return new Payer(null, QuotaService.subjects(ip, device),
                new QuotaService.GuestLimits(cfg.guestDailyQuota(), cfg.guestIpDailyQuota()), device != null, guestOwner(ip, device));
    }

    private static String guestOwner(String ip, String device) {
        return device != null ? "d:" + device.toLowerCase(Locale.ROOT) : "i:" + QuotaService.ipBucket(ip);
    }

    private int remaining(Payer p) { return p.user() ? quota.balance(p.userId()) : quota.guestRemaining(p.subjects(), p.limits()); }

    private void requireAvailable(Payer p) {
        if (remaining(p) <= 0) throw new ApiException(p.user() ? ErrorCode.QUOTA_EXHAUSTED : ErrorCode.GUEST_QUOTA_EXHAUSTED);
        if (!p.user()) quota.ensureGuestRows(p.subjects());
    }

    private int charge(Payer p, String ref) {
        return p.user() ? quota.deduct(p.userId(), ref) : quota.deductGuest(p.subjects(), p.limits());
    }

    public QuotaDtos.Status status(Caller c, HttpServletRequest req) {
        QuotaDtos.Config cfg = config.get();
        Payer p = payer(c, req);
        if (p.user()) quota.rememberDevice(p.userId(), device(req));
        return new QuotaDtos.Status(p.user() ? "USER" : "GUEST", enabled, remaining(p), p.user() ? null : p.hasDevice() ? p.limits().deviceDaily() : p.limits().ipDaily(),
                p.user() ? null : quota.guestResetAt(), cfg.initialQuota(), cfg.inviteReward());
    }

    /** 无状态占卜：每次提交扣 1 次。 */
    public <T> T divine(Caller c, HttpServletRequest req, HttpServletResponse res, String system, Supplier<T> work) {
        if (!enabled) return work.get();
        Payer p = payer(c, req);
        requireAvailable(p);
        T out = work.get();
        res.setHeader(REMAINING_HEADER, String.valueOf(charge(p, system)));
        return out;
    }

    /** 无状态占卜，带续看凭证：凭证与指纹相符时免扣。 */
    public <T> T divineWithPass(Caller c, HttpServletRequest req, HttpServletResponse res, String system, Supplier<T> work, Function<T, String> fpOf) {
        if (!enabled) return work.get();
        Payer p = payer(c, req);
        String pass = req.getHeader(PASS_HEADER);
        boolean mayBeFree = ReadingPass.expiry(pass) != null;
        if (!mayBeFree) requireAvailable(p);
        T out = work.get();
        String fp = fpOf.apply(out);
        if (mayBeFree && passes.valid(pass, p.owner(), fp)) {
            res.setHeader(PASS_HEADER, pass);
            return out;
        }
        if (mayBeFree) requireAvailable(p);
        res.setHeader(REMAINING_HEADER, String.valueOf(charge(p, system)));
        res.setHeader(PASS_HEADER, passes.issue(p.owner(), fp));
        return out;
    }

    /**
     * 八字推算：结果落库与扣次在同一事务内。携带同一命盘的有效凭证时免扣。
     */
    public <T> T bazi(Caller c, HttpServletRequest req, HttpServletResponse res, Supplier<T> work,
                      Function<T, Chart> chartOf, Function<T, String> refOf) {
        if (!enabled) return work.get();
        Payer p = payer(c, req);
        String pass = req.getHeader(PASS_HEADER);
        boolean mayBeFree = ReadingPass.expiry(pass) != null;
        if (!mayBeFree) requireAvailable(p);
        else if (!p.user()) quota.ensureGuestRows(p.subjects());

        Done<T> done = tx.execute(s -> {
            T out = work.get();
            String fp = ReadingPass.fingerprint(chartOf.apply(out));
            if (mayBeFree && passes.valid(pass, p.owner(), fp)) return new Done<>(out, null, pass);
            return new Done<>(out, charge(p, refOf.apply(out)), passes.issue(p.owner(), fp));
        });
        if (done.left() != null) res.setHeader(REMAINING_HEADER, String.valueOf(done.left()));
        res.setHeader(PASS_HEADER, done.pass());
        return done.out();
    }

    /** 打开本人已保存的记录时补发凭证，便于从历史记录继续切换专题。 */
    public void grantFor(Caller c, HttpServletRequest req, HttpServletResponse res, Supplier<Chart> chart) {
        if (!enabled) return;
        String owner = c.isUser() ? "u:" + c.userId() : guestOwner(ClientIpResolver.resolve(req), device(req));
        res.setHeader(PASS_HEADER, passes.issue(owner, ReadingPass.fingerprint(chart.get())));
    }
}

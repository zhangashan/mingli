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
    private final TransactionTemplate baziTx;
    private volatile boolean enabled;

    public ReadingGate(QuotaService quota, QuotaConfigService config, ReadingPass passes, PlatformTransactionManager tm,
                       @Value("${app.quota.enabled:true}") boolean enabled) {
        this.quota = quota; this.config = config; this.passes = passes;
        this.tx = new TransactionTemplate(tm);
        // 读已提交：锁住所有者行之后统计到的记录用量包含其他事务刚提交的写入
        this.baziTx = new TransactionTemplate(tm);
        this.baziTx.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_READ_COMMITTED);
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
        return gated(baziTx, c, req, res, work, out -> ReadingPass.fingerprint(chartOf.apply(out)), refOf);
    }

    /** 本次八字推算是否凭续看凭证免扣。在 {@link #bazi} 返回后调用。 */
    public boolean freePass(HttpServletResponse res) { return enabled && res.getHeader(REMAINING_HEADER) == null; }

    /** 八字合盘：每次新提交扣 1 次，携带同一组合盘的有效凭证时免扣。 */
    public <T> T hepan(Caller c, HttpServletRequest req, HttpServletResponse res, Supplier<T> work,
                       Function<T, Chart> a, Function<T, Chart> b) {
        return gated(tx, c, req, res, work, out -> ReadingPass.pairFingerprint(a.apply(out), b.apply(out)), out -> "hepan");
    }

    private <T> T gated(TransactionTemplate tx, Caller c, HttpServletRequest req, HttpServletResponse res, Supplier<T> work,
                        Function<T, String> fingerprintOf, Function<T, String> refOf) {
        if (!enabled) return work.get();
        Payer p = payer(c, req);
        String pass = req.getHeader(PASS_HEADER);
        boolean mayBeFree = ReadingPass.expiry(pass) != null;
        if (!mayBeFree) requireAvailable(p);
        else if (!p.user()) quota.ensureGuestRows(p.subjects());

        Done<T> done = tx.execute(s -> {
            T out = work.get();
            String fp = fingerprintOf.apply(out);
            if (mayBeFree && passes.valid(pass, p.owner(), fp)) return new Done<>(out, null, pass);
            return new Done<>(out, charge(p, refOf.apply(out)), passes.issue(p.owner(), fp));
        });
        if (done.left() != null) res.setHeader(REMAINING_HEADER, String.valueOf(done.left()));
        res.setHeader(PASS_HEADER, done.pass());
        return done.out();
    }

    // ---------- 八字深度报告 ----------

    /** 同一报告免重复扣次的凭证存储，由报告模块实现。 */
    public interface ReportGrants {
        /** 有效期内返回到期时间，否则 null。 */
        java.time.LocalDateTime activeUntil(String ownerHash, String fingerprint);
        /** 在计费事务内写入，返回到期时间。 */
        java.time.LocalDateTime grant(String ownerHash, String fingerprint, int cost);
    }

    public record ReportQuote(boolean enabled, int cost, int remaining, java.time.LocalDateTime freeUntil) {}

    /** 调用者标识的摘要，与续看凭证的归属口径一致（用户 / 游客设备 / 游客 IP）。 */
    public String ownerKey(Caller c, HttpServletRequest req) {
        return InviteCodes.sha256("report:" + (c.isUser() ? "u:" + c.userId() : guestOwner(ClientIpResolver.resolve(req), device(req))));
    }

    /** 游客的出口 IP 摘要，用于防止轮换设备标识绕过限流；登录用户返回 null。 */
    public String guestIpKey(Caller c, HttpServletRequest req) {
        return c.isUser() ? null : InviteCodes.sha256("report-ip:" + QuotaService.ipBucket(ClientIpResolver.resolve(req)));
    }

    /** 报告指纹：沿用续看凭证的命盘指纹，再拼接报告选项。 */
    public static String reportFingerprint(Chart chart, String options) {
        return InviteCodes.sha256("deep-report:v1|" + ReadingPass.fingerprint(chart) + "|" + options);
    }

    /**
     * 深度报告预览等同于在同一结果内查看多个专题：沿用 bazi() 的续看凭证规则。
     * 计算在事务之外完成，避免长时间占用数据库连接。
     */
    public <T> T preview(Caller c, HttpServletRequest req, HttpServletResponse res, Chart chart, Function<Boolean, T> work) {
        if (!enabled) return work.apply(false);
        Payer p = payer(c, req);
        String pass = req.getHeader(PASS_HEADER);
        String fp = ReadingPass.fingerprint(chart);
        if (passes.valid(pass, p.owner(), fp)) {
            T out = work.apply(true);
            res.setHeader(PASS_HEADER, pass);
            return out;
        }
        requireAvailable(p);
        T out = work.apply(false);
        res.setHeader(REMAINING_HEADER, String.valueOf(charge(p, "bazi:deep-report")));
        res.setHeader(PASS_HEADER, passes.issue(p.owner(), fp));
        return out;
    }

    public ReportQuote quote(Caller c, HttpServletRequest req, String fingerprint, ReportGrants grants) {
        int cost = config.get().reportPdfCost();
        if (!enabled) return new ReportQuote(false, 0, 0, null);
        Payer p = payer(c, req);
        return new ReportQuote(true, cost, remaining(p), grants.activeUntil(InviteCodes.sha256("report:" + p.owner()), fingerprint));
    }

    /**
     * 生成 PDF：每份按 report_pdf_cost 扣次，同一报告在凭证有效期内免扣。
     * X-Reading-Pass 只免普通续看，不免 PDF 费用；付费成功后签发（或沿用）该命盘的续看凭证。
     * 生成成功后才在同一事务内扣次并写入免扣凭证。
     */
    public <T> T reportPdf(Caller c, HttpServletRequest req, HttpServletResponse res, Chart chart, String fingerprint,
                           ReportGrants grants, Function<Boolean, T> work) {
        if (!enabled) {
            T out = work.apply(false);
            res.setHeader("X-Report-Charged", "0");
            return out;
        }
        Payer p = payer(c, req);
        String owner = InviteCodes.sha256("report:" + p.owner());
        int cost = config.get().reportPdfCost();
        boolean free = grants.activeUntil(owner, fingerprint) != null;
        if (cost > 0 && !free && remaining(p) < cost)
            throw new ApiException(p.user() ? ErrorCode.QUOTA_EXHAUSTED : ErrorCode.GUEST_QUOTA_EXHAUSTED);
        if (!p.user()) quota.ensureGuestRows(p.subjects());
        T out = work.apply(free);
        record Paid(Integer left, int charged, java.time.LocalDateTime until) {}
        Paid paid = tx.execute(s -> {
            if (p.user()) quota.lockAccount(p.userId()); else quota.lockGuest(p.subjects());
            java.time.LocalDateTime until = grants.activeUntil(owner, fingerprint);
            if (until != null) return new Paid(null, 0, until);
            if (cost == 0) return new Paid(null, 0, null);
            Integer left = p.user()
                    ? quota.deduct(p.userId(), cost, "report_pdf:" + fingerprint.substring(0, 16), "导出八字深度报告 PDF")
                    : quota.deductGuest(p.subjects(), p.limits(), cost);
            return new Paid(left, cost, grants.grant(owner, fingerprint, cost));
        });
        if (paid.left() != null) res.setHeader(REMAINING_HEADER, String.valueOf(paid.left()));
        res.setHeader("X-Report-Charged", String.valueOf(paid.charged()));
        if (paid.until() != null) res.setHeader("X-Report-Free-Until", com.foresight.domain.Times.format(paid.until()));
        String fp = ReadingPass.fingerprint(chart);
        String pass = req.getHeader(PASS_HEADER);
        if (passes.valid(pass, p.owner(), fp)) res.setHeader(PASS_HEADER, pass);
        else if (paid.until() != null) res.setHeader(PASS_HEADER, passes.issue(p.owner(), fp));
        return out;
    }

    /** 重新打开合盘历史时补发绑定甲乙两张盘的凭证。 */
    public void grantForHepan(Caller c, HttpServletRequest req, HttpServletResponse res, Chart a, Chart b) {
        if (!enabled) return;
        String owner = c.isUser() ? "u:" + c.userId() : guestOwner(ClientIpResolver.resolve(req), device(req));
        res.setHeader(PASS_HEADER, passes.issue(owner, ReadingPass.pairFingerprint(a, b)));
    }

    /** 打开本人已保存的记录时补发凭证，便于从历史记录继续切换专题。 */
    public void grantFor(Caller c, HttpServletRequest req, HttpServletResponse res, Supplier<Chart> chart) {
        if (!enabled) return;
        String owner = c.isUser() ? "u:" + c.userId() : guestOwner(ClientIpResolver.resolve(req), device(req));
        res.setHeader(PASS_HEADER, passes.issue(owner, ReadingPass.fingerprint(chart.get())));
    }
}

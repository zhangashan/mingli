package com.foresight.quota;

import com.foresight.domain.Times;
import com.foresight.entity.SiteConfig;
import com.foresight.exception.ApiException;
import com.foresight.repository.SiteConfigRepository;
import com.foresight.service.AdminService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 次数相关的站点配置，存放在 site_configs。 */
@Service
public class QuotaConfigService {
    public static final String INITIAL = "quota_initial";
    public static final String GUEST_DAILY = "quota_guest_daily";
    public static final String GUEST_IP_DAILY = "quota_guest_ip_daily";
    public static final String INVITE_REWARD = "quota_invite_reward";
    public static final String REPORT_PDF_COST = "report_pdf_cost";
    public static final String INVITE_DAILY_CAP = "quota_invite_daily_cap";
    public static final String INVITE_TOTAL_CAP = "quota_invite_total_cap";
    public static final String INVITE_PENDING_CAP = "quota_invite_pending_cap";
    public static final QuotaDtos.Config DEFAULTS = new QuotaDtos.Config(99, 3, 30, 10, 5, 30, 1, 100);
    static final int MAX_INITIAL = 100_000, MAX_GUEST = 1_000, MAX_GUEST_IP = 100_000, MAX_REWARD = 10_000, MAX_DAILY_CAP = 1_000, MAX_PENDING_CAP = 10_000, MAX_REPORT_PDF_COST = 1_000, MAX_TOTAL_CAP = 100_000;

    private final SiteConfigRepository repo;
    private final AdminService admin;

    public QuotaConfigService(SiteConfigRepository repo, AdminService admin) { this.repo = repo; this.admin = admin; }

    @Transactional(readOnly = true)
    public QuotaDtos.Config get() {
        int a = DEFAULTS.initialQuota(), g = DEFAULTS.guestDailyQuota(), gi = DEFAULTS.guestIpDailyQuota(), r = DEFAULTS.inviteReward(), dc = DEFAULTS.inviteDailyCap(), pc = DEFAULTS.invitePendingCap(), pdf = DEFAULTS.reportPdfCost(), tc = DEFAULTS.inviteTotalCap();
        for (SiteConfig c : repo.findAllById(java.util.List.of(INITIAL, GUEST_DAILY, GUEST_IP_DAILY, INVITE_REWARD, INVITE_DAILY_CAP, INVITE_PENDING_CAP, REPORT_PDF_COST, INVITE_TOTAL_CAP))) {
            switch (c.getKey()) {
                case INITIAL -> a = parse(c.getValue(), a, MAX_INITIAL);
                case GUEST_DAILY -> g = parse(c.getValue(), g, MAX_GUEST);
                case GUEST_IP_DAILY -> gi = parse(c.getValue(), gi, MAX_GUEST_IP);
                case INVITE_REWARD -> r = parse(c.getValue(), r, MAX_REWARD);
                case INVITE_DAILY_CAP -> dc = parse(c.getValue(), dc, MAX_DAILY_CAP);
                case INVITE_TOTAL_CAP -> tc = parse(c.getValue(), tc, MAX_TOTAL_CAP);
                case INVITE_PENDING_CAP -> pc = parse(c.getValue(), pc, MAX_PENDING_CAP);
                case REPORT_PDF_COST -> pdf = parse(c.getValue(), pdf, MAX_REPORT_PDF_COST);
                default -> {}
            }
        }
        return new QuotaDtos.Config(a, g, gi, r, dc, pc, pdf, tc);
    }

    @Transactional(readOnly = true)
    public int inviteDailyCap() { return get().inviteDailyCap(); }
    public int invitePendingCap() { return get().invitePendingCap(); }

    @Transactional
    public QuotaDtos.Config update(Long adminId, QuotaDtos.ConfigUpdate u, String ip) {
        if (u == null) throw ApiException.invalid("config", "请提供要修改的配置");
        check("initialQuota", u.initialQuota(), MAX_INITIAL);
        check("guestDailyQuota", u.guestDailyQuota(), MAX_GUEST);
        check("guestIpDailyQuota", u.guestIpDailyQuota(), MAX_GUEST_IP);
        check("inviteReward", u.inviteReward(), MAX_REWARD);
        check("inviteDailyCap", u.inviteDailyCap(), MAX_DAILY_CAP);
        check("invitePendingCap", u.invitePendingCap(), MAX_PENDING_CAP);
        check("inviteTotalCap", u.inviteTotalCap(), MAX_TOTAL_CAP);
        check("reportPdfCost", u.reportPdfCost(), MAX_REPORT_PDF_COST);
        QuotaDtos.Config before = get();
        put(INITIAL, u.initialQuota());
        put(GUEST_DAILY, u.guestDailyQuota());
        put(GUEST_IP_DAILY, u.guestIpDailyQuota());
        put(INVITE_REWARD, u.inviteReward());
        put(INVITE_DAILY_CAP, u.inviteDailyCap());
        put(INVITE_PENDING_CAP, u.invitePendingCap());
        put(INVITE_TOTAL_CAP, u.inviteTotalCap());
        put(REPORT_PDF_COST, u.reportPdfCost());
        repo.flush();
        QuotaDtos.Config after = get();
        admin.audit(adminId, "UPDATE_QUOTA_CONFIG", "SITE_CONFIG", "quota", ip, "before=" + before + ",after=" + after);
        return after;
    }

    private static void check(String field, Integer v, int max) {
        if (v != null && (v < 0 || v > max)) throw ApiException.invalid(field, "次数须在 0–" + max + " 之间");
    }

    private static int parse(String v, int def, int max) {
        try {
            int n = Integer.parseInt(v.trim());
            return n < 0 || n > max ? def : n;
        } catch (RuntimeException e) { return def; }
    }

    private void put(String key, Integer v) {
        if (v == null) return;
        SiteConfig c = repo.findById(key).orElseGet(() -> new SiteConfig(key, null, null));
        c.setValue(v.toString());
        c.setUpdatedAt(Times.now());
        repo.save(c);
    }
}

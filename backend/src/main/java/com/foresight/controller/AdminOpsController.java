package com.foresight.controller;

import com.foresight.admin.*;
import com.foresight.dto.ApiResponse;
import com.foresight.entity.User;
import com.foresight.security.Caller;
import com.foresight.security.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** 后台：礼品码、数据报表、联系作者二维码、账号注销标记、板块开关、用户次数流水。全部要求 ADMIN。 */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminOpsController {
    private final AdminAuth auth;
    private final GiftCodeService gifts;
    private final ReportService reports;
    private final ContactQrService qr;
    private final CancellationService cancellation;
    private final ModuleSwitchService modules;
    private final AdminLedgerService ledger;

    public AdminOpsController(AdminAuth auth, GiftCodeService gifts, ReportService reports, ContactQrService qr,
                              CancellationService cancellation, ModuleSwitchService modules, AdminLedgerService ledger) {
        this.auth = auth; this.gifts = gifts; this.reports = reports; this.qr = qr;
        this.cancellation = cancellation; this.modules = modules; this.ledger = ledger;
    }

    // ---------- 礼品码 ----------

    @GetMapping("/gift-codes")
    public ApiResponse<AdminPages.Page<GiftCodeService.GiftCodeView>> giftCodes(Caller c, HttpServletRequest req,
            @RequestParam(required = false) String keyword, @RequestParam(required = false) String type,
            @RequestParam(required = false) String status, @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        auth.requireAdmin(c, req);
        return ApiResponse.ok(gifts.list(keyword, type, status, page, size));
    }

    @PostMapping("/gift-codes")
    public ApiResponse<List<GiftCodeService.GiftCodeView>> createGiftCodes(Caller c, HttpServletRequest req,
            @RequestBody(required = false) GiftCodeService.CreateRequest body) {
        User a = auth.requireAdmin(c, req);
        return ApiResponse.ok(gifts.create(a, body, ClientIpResolver.resolve(req)));
    }

    @PostMapping("/gift-codes/{id}/disable")
    public ApiResponse<GiftCodeService.GiftCodeView> disableGiftCode(Caller c, HttpServletRequest req, @PathVariable Long id) {
        User a = auth.requireAdmin(c, req);
        return ApiResponse.ok(gifts.disable(a, id, ClientIpResolver.resolve(req)));
    }

    @GetMapping("/gift-codes/{id}/redemptions")
    public ApiResponse<AdminPages.Page<GiftCodeService.RedemptionView>> redemptions(Caller c, HttpServletRequest req, @PathVariable Long id,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        auth.requireAdmin(c, req);
        return ApiResponse.ok(gifts.redemptions(id, page, size));
    }

    // ---------- 报表 ----------

    @GetMapping("/reports/overview")
    public ApiResponse<ReportService.Overview> reports(Caller c, HttpServletRequest req,
            @RequestParam(required = false) String from, @RequestParam(required = false) String to) {
        auth.requireAdmin(c, req);
        return ApiResponse.ok(reports.overview(from, to));
    }

    // ---------- 联系作者二维码 ----------

    @GetMapping("/site-config/contact-qr")
    public ApiResponse<ContactQrService.ContactQr> contactQr(Caller c, HttpServletRequest req) {
        auth.requireAdmin(c, req);
        return ApiResponse.ok(qr.view());
    }

    @PostMapping(value = "/site-config/contact-qr", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<ContactQrService.ContactQr> uploadContactQr(Caller c, HttpServletRequest req,
            @RequestParam(value = "file", required = false) MultipartFile file) {
        User a = auth.requireAdmin(c, req);
        return ApiResponse.ok(qr.upload(a, file, ClientIpResolver.resolve(req)));
    }

    @DeleteMapping("/site-config/contact-qr")
    public ApiResponse<ContactQrService.ContactQr> deleteContactQr(Caller c, HttpServletRequest req) {
        User a = auth.requireAdmin(c, req);
        return ApiResponse.ok(qr.remove(a, ClientIpResolver.resolve(req)));
    }

    // ---------- 注销标记 ----------

    @GetMapping("/users/{id}/cancellation")
    public ApiResponse<CancellationService.CancellationView> cancellation(Caller c, HttpServletRequest req, @PathVariable Long id) {
        auth.requireAdmin(c, req);
        return ApiResponse.ok(cancellation.get(id));
    }

    @PutMapping("/users/{id}/cancellation")
    public ApiResponse<CancellationService.CancellationView> setCancellation(Caller c, HttpServletRequest req, @PathVariable Long id,
            @RequestBody(required = false) CancellationService.CancellationUpdate body) {
        User a = auth.requireAdmin(c, req);
        return ApiResponse.ok(cancellation.set(a, id, body, ClientIpResolver.resolve(req)));
    }

    // ---------- 板块开关 ----------

    @GetMapping("/modules")
    public ApiResponse<List<ModuleSwitchService.ModuleSwitch>> modules(Caller c, HttpServletRequest req) {
        auth.requireAdmin(c, req);
        return ApiResponse.ok(modules.list());
    }

    @PutMapping("/modules/{key}")
    public ApiResponse<ModuleSwitchService.ModuleSwitch> setModule(Caller c, HttpServletRequest req, @PathVariable String key,
            @RequestBody(required = false) ModuleSwitchService.ModuleUpdate body) {
        User a = auth.requireAdmin(c, req);
        return ApiResponse.ok(modules.update(a, key, body, ClientIpResolver.resolve(req)));
    }

    // ---------- 次数流水 ----------

    @GetMapping("/users/{id}/quota/ledger")
    public ApiResponse<AdminPages.Page<AdminLedgerService.LedgerItem>> ledger(Caller c, HttpServletRequest req, @PathVariable Long id,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        auth.requireAdmin(c, req);
        return ApiResponse.ok(ledger.ledger(id, page, size));
    }
}

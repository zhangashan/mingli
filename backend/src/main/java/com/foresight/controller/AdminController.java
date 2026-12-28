package com.foresight.controller;

import com.foresight.dto.ApiResponse;
import com.foresight.entity.User;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.repository.UserRepository;
import com.foresight.security.Caller;
import com.foresight.service.AdminService;
import com.foresight.service.SiteConfigService;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** 运营后台接口：须登录且 role == ADMIN。被禁用的账号已由 DisabledAccountInterceptor 拦截。 */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {
    private final AdminService admin;
    private final SiteConfigService site;
    private final UserRepository users;

    public AdminController(AdminService admin, SiteConfigService site, UserRepository users) {
        this.admin = admin; this.site = site; this.users = users;
    }

    public record ResetPassword(String newPassword) {}
    public record StatusUpdate(String status) {}

    private User requireAdmin(Caller c) {
        if (c == null || c.userId() == null) throw new ApiException(ErrorCode.UNAUTHORIZED);
        User u = users.findById(c.userId()).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        if (u.isDisabled()) throw new ApiException(ErrorCode.ACCOUNT_DISABLED);
        if (!u.isAdmin()) throw new ApiException(ErrorCode.ADMIN_REQUIRED);
        return u;
    }

    @GetMapping("/stats/overview")
    public ApiResponse<AdminService.Overview> overview(Caller c) {
        requireAdmin(c);
        return ApiResponse.ok(admin.overview());
    }

    @GetMapping("/users")
    public ApiResponse<AdminService.AdminPage<AdminService.AdminUser>> users(Caller c,
            @RequestParam(required = false) String keyword, @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        requireAdmin(c);
        return ApiResponse.ok(admin.listUsers(keyword, status, page, size));
    }

    @PostMapping("/users/{id}/reset-password")
    public ApiResponse<Void> resetPassword(Caller c, @PathVariable Long id, @RequestBody(required = false) ResetPassword req) {
        requireAdmin(c);
        admin.resetPassword(id, req == null ? null : req.newPassword());
        return ApiResponse.ok();
    }

    @PostMapping("/users/{id}/unbind-device")
    public ApiResponse<Void> unbindDevice(Caller c, @PathVariable Long id) {
        requireAdmin(c);
        admin.unbindDevice(id);
        return ApiResponse.ok();
    }

    @PostMapping("/users/{id}/status")
    public ApiResponse<Map<String, Object>> status(Caller c, @PathVariable Long id, @RequestBody(required = false) StatusUpdate req) {
        User a = requireAdmin(c);
        return ApiResponse.ok(admin.setStatus(a.getId(), id, req == null ? null : req.status()));
    }

    @GetMapping("/shares")
    public ApiResponse<AdminService.AdminPage<AdminService.AdminShare>> shares(Caller c,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        requireAdmin(c);
        return ApiResponse.ok(admin.listShares(page, size));
    }

    @DeleteMapping("/shares/{shareToken}")
    public ApiResponse<Void> revokeShare(Caller c, @PathVariable String shareToken) {
        requireAdmin(c);
        admin.revokeShare(shareToken);
        return ApiResponse.ok();
    }

    @GetMapping("/site-config")
    public ApiResponse<SiteConfigService.SiteConfigView> siteConfig(Caller c) {
        requireAdmin(c);
        return ApiResponse.ok(site.view());
    }

    @PutMapping("/site-config")
    public ApiResponse<SiteConfigService.SiteConfigView> updateSiteConfig(Caller c,
            @RequestBody(required = false) SiteConfigService.SiteConfigUpdate req) {
        requireAdmin(c);
        if (req == null) return ApiResponse.ok(site.view());
        if (req.announcementText() != null && req.announcementText().length() > 2000) throw ApiException.invalid("announcementText", "公告内容不能超过2000个字符");
        if (req.maintenanceMessage() != null && req.maintenanceMessage().length() > 500) throw ApiException.invalid("maintenanceMessage", "维护提示不能超过500个字符");
        return ApiResponse.ok(site.update(req));
    }
}

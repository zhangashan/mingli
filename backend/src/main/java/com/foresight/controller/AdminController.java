package com.foresight.controller;

import com.foresight.dto.ApiResponse;
import com.foresight.entity.User;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.repository.UserRepository;
import com.foresight.security.Caller;
import com.foresight.security.ClientIpResolver;
import com.foresight.security.DisabledAccountInterceptor;
import com.foresight.security.SecurityAuditLogger;
import com.foresight.service.AdminService;
import com.foresight.service.SiteConfigService;
import jakarta.servlet.http.HttpServletRequest;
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

    private User requireAdmin(Caller c, HttpServletRequest req) {
        if (c == null || c.userId() == null) throw new ApiException(ErrorCode.UNAUTHORIZED);
        User u = null;
        Object attr = req == null ? null : req.getAttribute(DisabledAccountInterceptor.ATTR_AUTH_USER);
        if (attr instanceof User cached && c.userId().equals(cached.getId())) {
            u = cached;
        }
        if (u == null) {
            u = users.findById(c.userId()).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        }
        if (u.isDisabled()) throw new ApiException(ErrorCode.ACCOUNT_DISABLED);
        if (!u.isAdmin()) {
            SecurityAuditLogger.log("ADMIN_DENIED", ClientIpResolver.resolve(req), u.getId(), u.getUsername(),
                    req == null ? "-" : req.getRequestURI(), "role=" + u.getRole());
            throw new ApiException(ErrorCode.ADMIN_REQUIRED);
        }
        return u;
    }

    @GetMapping("/stats/overview")
    public ApiResponse<AdminService.Overview> overview(Caller c, HttpServletRequest req) {
        requireAdmin(c, req);
        return ApiResponse.ok(admin.overview());
    }

    @GetMapping("/users")
    public ApiResponse<AdminService.AdminPage<AdminService.AdminUser>> users(Caller c, HttpServletRequest req,
            @RequestParam(required = false) String keyword, @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        requireAdmin(c, req);
        return ApiResponse.ok(admin.listUsers(keyword, status, page, size));
    }

    @PostMapping("/users/{id}/reset-password")
    public ApiResponse<Void> resetPassword(Caller c, HttpServletRequest req, @PathVariable Long id,
            @RequestBody(required = false) ResetPassword body) {
        User a = requireAdmin(c, req);
        admin.resetPassword(a.getId(), id, body == null ? null : body.newPassword(), ClientIpResolver.resolve(req));
        return ApiResponse.ok();
    }

    @PostMapping("/users/{id}/unbind-device")
    public ApiResponse<Void> unbindDevice(Caller c, HttpServletRequest req, @PathVariable Long id) {
        User a = requireAdmin(c, req);
        admin.unbindDevice(a.getId(), id, ClientIpResolver.resolve(req));
        return ApiResponse.ok();
    }

    @PostMapping("/users/{id}/status")
    public ApiResponse<Map<String, Object>> status(Caller c, HttpServletRequest req, @PathVariable Long id,
            @RequestBody(required = false) StatusUpdate body) {
        User a = requireAdmin(c, req);
        return ApiResponse.ok(admin.setStatus(a.getId(), id, body == null ? null : body.status(), ClientIpResolver.resolve(req)));
    }

    @GetMapping("/shares")
    public ApiResponse<AdminService.AdminPage<AdminService.AdminShare>> shares(Caller c, HttpServletRequest req,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        requireAdmin(c, req);
        return ApiResponse.ok(admin.listShares(page, size));
    }

    @DeleteMapping("/shares/{shareToken}")
    public ApiResponse<Void> revokeShare(Caller c, HttpServletRequest req, @PathVariable String shareToken) {
        User a = requireAdmin(c, req);
        admin.revokeShare(a.getId(), shareToken, ClientIpResolver.resolve(req));
        return ApiResponse.ok();
    }

    @GetMapping("/site-config")
    public ApiResponse<SiteConfigService.SiteConfigView> siteConfig(Caller c, HttpServletRequest req) {
        requireAdmin(c, req);
        return ApiResponse.ok(site.view());
    }

    @PutMapping("/site-config")
    public ApiResponse<SiteConfigService.SiteConfigView> updateSiteConfig(Caller c, HttpServletRequest req,
            @RequestBody(required = false) SiteConfigService.SiteConfigUpdate body) {
        User a = requireAdmin(c, req);
        if (body == null) return ApiResponse.ok(site.view());
        if (body.announcementText() != null && body.announcementText().length() > 2000) throw ApiException.invalid("announcementText", "公告内容不能超过2000个字符");
        if (body.maintenanceMessage() != null && body.maintenanceMessage().length() > 500) throw ApiException.invalid("maintenanceMessage", "维护提示不能超过500个字符");
        SiteConfigService.SiteConfigView view = site.update(body);
        admin.recordSiteConfigAudit(a.getId(), body, ClientIpResolver.resolve(req));
        return ApiResponse.ok(view);
    }
}

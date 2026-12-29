package com.foresight.controller;

import com.foresight.dto.ApiResponse;
import com.foresight.entity.User;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.quota.*;
import com.foresight.repository.UserRepository;
import com.foresight.security.*;
import com.foresight.service.AdminService.AdminPage;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

/** 后台次数与邀请管理，每个接口都校验管理员角色。 */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminQuotaController {
    private final QuotaConfigService config;
    private final QuotaService quota;
    private final AdminQuotaService admin;
    private final UserRepository users;

    public AdminQuotaController(QuotaConfigService config, QuotaService quota, AdminQuotaService admin, UserRepository users) {
        this.config = config; this.quota = quota; this.admin = admin; this.users = users;
    }

    private User requireAdmin(Caller c, HttpServletRequest req) {
        User u = users.findById(c.requireUser()).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        if (u.isDisabled()) throw new ApiException(ErrorCode.ACCOUNT_DISABLED);
        if (!u.isAdmin()) {
            SecurityAuditLogger.log("ADMIN_DENIED", ClientIpResolver.resolve(req), u.getId(), u.getUsername(),
                    req.getRequestURI(), "role=" + u.getRole());
            throw new ApiException(ErrorCode.ADMIN_REQUIRED);
        }
        return u;
    }

    @GetMapping("/quota-config")
    public ApiResponse<QuotaDtos.Config> config(Caller c, HttpServletRequest req) {
        requireAdmin(c, req);
        return ApiResponse.ok(config.get());
    }

    @PutMapping("/quota-config")
    public ApiResponse<QuotaDtos.Config> update(Caller c, HttpServletRequest req, @RequestBody(required = false) QuotaDtos.ConfigUpdate body) {
        User a = requireAdmin(c, req);
        return ApiResponse.ok(config.update(a.getId(), body, ClientIpResolver.resolve(req)));
    }

    @GetMapping("/quotas")
    public ApiResponse<AdminPage<QuotaDtos.AdminUserQuota>> list(Caller c, HttpServletRequest req,
            @RequestParam(required = false) String keyword, @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        requireAdmin(c, req);
        return ApiResponse.ok(admin.users(keyword, page, size));
    }

    @GetMapping("/users/{id}/quota")
    public ApiResponse<QuotaDtos.AdminUserDetail> detail(Caller c, HttpServletRequest req, @PathVariable Long id) {
        requireAdmin(c, req);
        return ApiResponse.ok(admin.detail(id));
    }

    @PostMapping("/users/{id}/quota/adjust")
    public ApiResponse<QuotaDtos.AdminUserDetail> adjust(Caller c, HttpServletRequest req, @PathVariable Long id,
                                                         @RequestBody(required = false) QuotaDtos.Adjust body) {
        User a = requireAdmin(c, req);
        quota.adjust(a.getId(), id, body, ClientIpResolver.resolve(req));
        return ApiResponse.ok(admin.detail(id));
    }

    @GetMapping("/users/{id}/invites")
    public ApiResponse<AdminPage<QuotaDtos.AdminInvite>> invitesOf(Caller c, HttpServletRequest req, @PathVariable Long id,
            @RequestParam(required = false) String keyword, @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        requireAdmin(c, req);
        return ApiResponse.ok(admin.invites(id, keyword, page, size));
    }

    @GetMapping("/invites")
    public ApiResponse<AdminPage<QuotaDtos.AdminInvite>> invites(Caller c, HttpServletRequest req,
            @RequestParam(required = false) String keyword, @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        requireAdmin(c, req);
        return ApiResponse.ok(admin.invites(null, keyword, page, size));
    }
}

package com.foresight.retention;

import com.foresight.dto.ApiResponse;
import com.foresight.entity.User;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.repository.UserRepository;
import com.foresight.security.Caller;
import com.foresight.security.ClientIpResolver;
import com.foresight.security.SecurityAuditLogger;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

/** 后台签到配置，命名与校验方式参考 /admin/quota-config。 */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminCheckinController {
    private final CheckinService checkins;
    private final UserRepository users;

    public AdminCheckinController(CheckinService checkins, UserRepository users) { this.checkins = checkins; this.users = users; }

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

    @GetMapping("/checkin-config")
    public ApiResponse<CheckinService.Config> config(Caller c, HttpServletRequest req) {
        requireAdmin(c, req);
        return ApiResponse.ok(checkins.config());
    }

    @PutMapping("/checkin-config")
    public ApiResponse<CheckinService.Config> update(Caller c, HttpServletRequest req, @RequestBody(required = false) CheckinService.ConfigUpdate body) {
        User a = requireAdmin(c, req);
        return ApiResponse.ok(checkins.updateConfig(a.getId(), body, ClientIpResolver.resolve(req)));
    }
}

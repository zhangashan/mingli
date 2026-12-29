package com.foresight.admin;

import com.foresight.entity.User;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.repository.UserRepository;
import com.foresight.security.Caller;
import com.foresight.security.ClientIpResolver;
import com.foresight.security.DisabledAccountInterceptor;
import com.foresight.security.SecurityAuditLogger;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

/** 后台接口统一的管理员校验：须登录、未禁用、未注销且 role == ADMIN。 */
@Component
public class AdminAuth {
    private final UserRepository users;

    public AdminAuth(UserRepository users) { this.users = users; }

    public User requireAdmin(Caller c, HttpServletRequest req) {
        if (c == null || c.userId() == null) throw new ApiException(ErrorCode.UNAUTHORIZED);
        User u = null;
        Object attr = req == null ? null : req.getAttribute(DisabledAccountInterceptor.ATTR_AUTH_USER);
        if (attr instanceof User cached && c.userId().equals(cached.getId())) u = cached;
        if (u == null) u = users.findById(c.userId()).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        if (u.isDisabled()) throw new ApiException(ErrorCode.ACCOUNT_DISABLED);
        if (u.isCancelled()) throw new ApiException(ErrorCode.ACCOUNT_CANCELLED);
        if (!u.isAdmin()) {
            SecurityAuditLogger.log("ADMIN_DENIED", ClientIpResolver.resolve(req), u.getId(), u.getUsername(),
                    req == null ? "-" : req.getRequestURI(), "role=" + u.getRole());
            throw new ApiException(ErrorCode.ADMIN_REQUIRED);
        }
        return u;
    }
}

package com.foresight.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.dto.ApiResponse;
import com.foresight.entity.User;
import com.foresight.exception.ErrorCode;
import com.foresight.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;

/**
 * 任何携带有效 JWT 的请求：
 * 1. 校验 token 中的 ver 与数据库 users.token_version 是否一致（不一致返回 401 / 40101）；
 * 2. 若用户已被禁用，返回 403 / 40303（ACCOUNT_DISABLED）；
 * 3. 将已加载的 User 缓存在 HttpServletRequest attribute，供 CallerResolver 与下游控制器复用，避免单请求重复查库。
 */
@Component
public class DisabledAccountInterceptor implements HandlerInterceptor {
    public static final String ATTR_AUTH_USER = "foresight.auth.user";

    private final JwtService jwt;
    private final UserRepository users;
    private final ObjectMapper om;
    private final com.foresight.admin.ActivityTracker activity;

    public DisabledAccountInterceptor(JwtService jwt, UserRepository users, ObjectMapper om,
                                      com.foresight.admin.ActivityTracker activity) {
        this.jwt = jwt; this.users = users; this.om = om; this.activity = activity;
    }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(req.getMethod())) return true;
        String auth = req.getHeader("Authorization");
        if (auth == null || !auth.startsWith("Bearer ")) return true;
        JwtService.Verified verified;
        try {
            verified = jwt.verifyClaims(auth.substring(7).trim());
        } catch (RuntimeException e) {
            return true;
        }
        User u = users.findById(verified.userId()).orElse(null);
        if (u == null) return true;

        String ip = ClientIpResolver.resolve(req);
        String path = req.getRequestURI();
        if (verified.tokenVersion() != u.getTokenVersion()) {
            SecurityAuditLogger.log("TOKEN_REVOKED", ip, u.getId(), u.getUsername(), path,
                    "jwt_ver=" + verified.tokenVersion() + ",db_ver=" + u.getTokenVersion());
            writeError(res, ErrorCode.UNAUTHORIZED);
            return false;
        }
        if (u.isDisabled()) {
            SecurityAuditLogger.log("ACCOUNT_DISABLED", ip, u.getId(), u.getUsername(), path, "account_disabled");
            writeError(res, ErrorCode.ACCOUNT_DISABLED);
            return false;
        }
        if (u.isCancelled()) {
            SecurityAuditLogger.log("ACCOUNT_CANCELLED", ip, u.getId(), u.getUsername(), path, "account_cancelled");
            writeError(res, ErrorCode.ACCOUNT_CANCELLED);
            return false;
        }
        req.setAttribute(ATTR_AUTH_USER, u);
        activity.touch(u.getId());
        return true;
    }

    private void writeError(HttpServletResponse res, ErrorCode e) throws Exception {
        res.setStatus(e.http);
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding(StandardCharsets.UTF_8.name());
        res.getWriter().write(om.writeValueAsString(ApiResponse.fail(e.code, e.message, null)));
    }
}

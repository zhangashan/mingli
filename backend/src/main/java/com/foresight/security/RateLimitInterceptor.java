package com.foresight.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.dto.ApiResponse;
import com.foresight.exception.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;

/** 接口级限流拦截器：保护认证、游客会话、排盘、解读、小六壬与梅花易数等高频计算/写入端点。 */
@Component
public class RateLimitInterceptor implements HandlerInterceptor {
    private final SecurityRateLimiter limiter;
    private final ObjectMapper om;

    public RateLimitInterceptor(SecurityRateLimiter limiter, ObjectMapper om) {
        this.limiter = limiter;
        this.om = om;
    }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(req.getMethod())) return true;
        String path = RequestPaths.normalized(req);
        SecurityRateLimiter.Group group = resolveGroup(path);
        if (group == null) return true;
        String ip = ClientIpResolver.resolve(req);
        if (limiter.allowRequest(group, ip)) return true;

        SecurityAuditLogger.log("RATE_LIMIT_EXCEEDED", ip, null, null, path, "group=" + group.name());
        ErrorCode e = ErrorCode.TOO_MANY_REQUESTS;
        res.setStatus(e.http);
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding(StandardCharsets.UTF_8.name());
        res.getWriter().write(om.writeValueAsString(ApiResponse.fail(e.code, e.message, null)));
        return false;
    }

    /**
     * 按规范化路径（解码、合并斜杠、忽略大小写与结尾斜杠）分组。
     * /api/v1/** 下未单独分组的接口一律按 API 组限流，避免新增接口漏配。
     */
    public static SecurityRateLimiter.Group resolveGroup(String path) {
        if (path == null) return null;
        String p = RequestPaths.normalize(path);
        if (p.startsWith("/api/v1/auth/")) return SecurityRateLimiter.Group.AUTH;
        if (p.startsWith("/api/v1/guest/")) return SecurityRateLimiter.Group.GUEST;
        if (p.startsWith("/api/v1/admin/") || p.equals("/api/v1/admin")) return null;
        if (p.startsWith("/api/v1/")) return SecurityRateLimiter.Group.API;
        return null;
    }
}

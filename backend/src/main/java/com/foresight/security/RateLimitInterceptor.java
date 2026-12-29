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
        String path = req.getRequestURI();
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

    private static SecurityRateLimiter.Group resolveGroup(String path) {
        if (path == null) return null;
        if (path.startsWith("/api/v1/auth/")) return SecurityRateLimiter.Group.AUTH;
        if (path.startsWith("/api/v1/quota")) return SecurityRateLimiter.Group.API;
        if (path.startsWith("/api/v1/guest/")) return SecurityRateLimiter.Group.GUEST;
        if (path.startsWith("/api/v1/charts/")
                || path.startsWith("/api/v1/bazi/")
                || path.startsWith("/api/v1/readings")
                || path.startsWith("/api/v1/share/")
                || path.startsWith("/api/v1/xiaoliuren/")
                || path.startsWith("/api/v1/meihua/")
                || path.startsWith("/api/v1/liuyao/")) {
            return SecurityRateLimiter.Group.API;
        }
        return null;
    }
}

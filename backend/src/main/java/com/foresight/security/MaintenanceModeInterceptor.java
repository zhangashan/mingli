package com.foresight.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.foresight.dto.ApiResponse;
import com.foresight.entity.User;
import com.foresight.exception.ErrorCode;
import com.foresight.service.SiteConfigService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;

/**
 * 维护模式后端止写拦截器：开启 maintenanceMode 后仅放行公开站点配置、登录/登出及管理员接口，
 * 其余 /api/v1/** 请求统一返回 HTTP 503 / 50301。
 * 例外：携带有效管理员 JWT 的 GET /api/v1/users/me 放行，供前端后台路由守卫读取当前管理员信息。
 * 依赖 DisabledAccountInterceptor 先执行并写入已校验（令牌版本一致且未禁用）的 User。
 */
@Component
public class MaintenanceModeInterceptor implements HandlerInterceptor {
    private final SiteConfigService site;
    private final ObjectMapper om;

    public MaintenanceModeInterceptor(SiteConfigService site, ObjectMapper om) {
        this.site = site;
        this.om = om;
    }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(req.getMethod())) return true;
        String path = RequestPaths.normalized(req);
        if (isAllowedDuringMaintenance(path)) return true;
        if (!site.maintenanceMode()) return true;
        if (isAdminSelfLookup(req, path)) return true;

        String msg = site.maintenanceMessage();
        if (msg == null || msg.isBlank()) msg = ErrorCode.MAINTENANCE_MODE.message;
        ErrorCode e = ErrorCode.MAINTENANCE_MODE;
        res.setStatus(e.http);
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding(StandardCharsets.UTF_8.name());
        res.getWriter().write(om.writeValueAsString(ApiResponse.fail(e.code, msg, null)));
        return false;
    }

    static boolean isAllowedDuringMaintenance(String path) {
        if (path == null) return true;
        return path.equals("/api/v1/site/public-config")
                || path.equals("/api/v1/site/contact-qr")
                || path.equals("/api/v1/auth/login")
                || path.equals("/api/v1/auth/logout")
                || path.equals("/api/v1/admin")
                || path.startsWith("/api/v1/admin/");
    }

    private static boolean isAdminSelfLookup(HttpServletRequest req, String path) {
        if (!"GET".equalsIgnoreCase(req.getMethod())) return false;
        if (!"/api/v1/users/me".equals(path)) return false;
        Object attr = req.getAttribute(DisabledAccountInterceptor.ATTR_AUTH_USER);
        return attr instanceof User u && u.isAdmin() && !u.isDisabled();
    }
}

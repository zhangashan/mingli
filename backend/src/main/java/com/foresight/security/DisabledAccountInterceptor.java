package com.foresight.security;

import com.foresight.dto.ApiResponse;
import com.foresight.entity.User;
import com.foresight.exception.ErrorCode;
import com.foresight.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;

/**
 * 任何携带有效 JWT 的请求，若该用户已被禁用，直接返回 403 / 40301（ACCOUNT_DISABLED）。
 * 无效令牌不在此处理，交由原有的 CallerResolver 返回 401。
 */
@Component
public class DisabledAccountInterceptor implements HandlerInterceptor {
    private final JwtService jwt;
    private final UserRepository users;
    private final ObjectMapper om;

    public DisabledAccountInterceptor(JwtService jwt, UserRepository users, ObjectMapper om) {
        this.jwt = jwt; this.users = users; this.om = om;
    }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) throws Exception {
        String auth = req.getHeader("Authorization");
        if (auth == null || !auth.startsWith("Bearer ")) return true;
        Long id;
        try { id = jwt.verify(auth.substring(7).trim()); } catch (RuntimeException e) { return true; }
        User u = users.findById(id).orElse(null);
        if (u == null || !u.isDisabled()) return true;
        ErrorCode e = ErrorCode.ACCOUNT_DISABLED;
        res.setStatus(e.http);
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding(StandardCharsets.UTF_8.name());
        res.getWriter().write(om.writeValueAsString(ApiResponse.fail(e.code, e.message, null)));
        return false;
    }
}

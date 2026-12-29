package com.foresight.security;

import com.foresight.entity.User;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.repository.UserRepository;
import com.foresight.service.GuestService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.MethodParameter;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

@Component
public class CallerResolver implements HandlerMethodArgumentResolver {
    public static final String GUEST_HEADER = "X-Guest-Token";
    private final JwtService jwt;
    private final UserRepository users;
    private final GuestService guests;

    public CallerResolver(JwtService jwt, UserRepository users, GuestService guests) {
        this.jwt = jwt; this.users = users; this.guests = guests;
    }

    @Override
    public boolean supportsParameter(MethodParameter p) { return p.getParameterType() == Caller.class; }

    @Override
    public Caller resolveArgument(MethodParameter p, ModelAndViewContainer m, NativeWebRequest req, WebDataBinderFactory b) {
        HttpServletRequest r = req.getNativeRequest(HttpServletRequest.class);
        String auth = r.getHeader("Authorization");
        if (auth != null && !auth.isBlank()) {
            if (!auth.startsWith("Bearer ")) throw new ApiException(ErrorCode.UNAUTHORIZED);
            Object attr = r.getAttribute(DisabledAccountInterceptor.ATTR_AUTH_USER);
            if (attr instanceof User cached) {
                return new Caller(cached.getId(), null);
            }
            JwtService.Verified verified = jwt.verifyClaims(auth.substring(7).trim());
            User u = users.findById(verified.userId()).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
            if (verified.tokenVersion() != u.getTokenVersion()) {
                SecurityAuditLogger.log("TOKEN_REVOKED", ClientIpResolver.resolve(r), u.getId(), u.getUsername(),
                        r.getRequestURI(), "jwt_ver=" + verified.tokenVersion() + ",db_ver=" + u.getTokenVersion());
                throw new ApiException(ErrorCode.UNAUTHORIZED);
            }
            if (u.isDisabled()) {
                SecurityAuditLogger.log("ACCOUNT_DISABLED", ClientIpResolver.resolve(r), u.getId(), u.getUsername(),
                        r.getRequestURI(), "account_disabled");
                throw new ApiException(ErrorCode.ACCOUNT_DISABLED);
            }
            if (u.isCancelled()) {
                SecurityAuditLogger.log("ACCOUNT_CANCELLED", ClientIpResolver.resolve(r), u.getId(), u.getUsername(),
                        r.getRequestURI(), "account_cancelled");
                throw new ApiException(ErrorCode.ACCOUNT_CANCELLED);
            }
            r.setAttribute(DisabledAccountInterceptor.ATTR_AUTH_USER, u);
            return new Caller(u.getId(), null);
        }
        String guest = r.getHeader(GUEST_HEADER);
        if (guest != null && !guest.isBlank()) {
            boolean readOnly = p.hasParameterAnnotation(ReadOnlyCaller.class);
            return new Caller(null, guests.resolve(guest, !readOnly));
        }
        return Caller.ANONYMOUS;
    }
}

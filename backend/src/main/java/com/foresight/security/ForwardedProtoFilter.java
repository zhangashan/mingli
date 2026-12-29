package com.foresight.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 同机 Nginx 终止 TLS 后，后端看到的是 http。仅当请求来自可信代理且 X-Forwarded-Proto 恰为 https 时，
 * 把协议视为 https，使同源判断成立。
 * 不使用 server.forward-headers-strategy：它会无条件采信转发头、改写 remoteAddr 并移除 X-Forwarded-For，
 * 破坏 ClientIpResolver 的可信代理判断。这里不改 remoteAddr、主机名和任何请求头。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 5)
public class ForwardedProtoFilter extends OncePerRequestFilter {
    private final ClientIpResolver ips;

    public ForwardedProtoFilter(ClientIpResolver ips) { this.ips = ips; }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        String proto = req.getHeader("X-Forwarded-Proto");
        if (proto != null && "https".equalsIgnoreCase(proto.trim()) && !req.isSecure() && ips.isTrusted(req.getRemoteAddr())) {
            chain.doFilter(new Https(req), res);
        } else {
            chain.doFilter(req, res);
        }
    }

    private static final class Https extends HttpServletRequestWrapper {
        private final int port;
        Https(HttpServletRequest req) {
            super(req);
            int p = req.getServerPort();
            port = p == 80 || p <= 0 ? 443 : p;
        }
        @Override public String getScheme() { return "https"; }
        @Override public boolean isSecure() { return true; }
        @Override public int getServerPort() { return port; }
        @Override public StringBuffer getRequestURL() {
            StringBuffer b = new StringBuffer("https://").append(getServerName());
            if (port != 443) b.append(':').append(port);
            return b.append(getRequestURI());
        }
    }
}

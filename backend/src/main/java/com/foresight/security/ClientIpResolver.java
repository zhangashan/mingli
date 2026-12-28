package com.foresight.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 统一提取客户端 IP。
 * 仅当 request.getRemoteAddr() 属于可信代理（app.security.trusted-proxies，默认仅本机回环）时，
 * 才读取 X-Real-IP / X-Forwarded-For；否则完全忽略转发头，直接使用 remoteAddr，防止客户端伪造 IP 绕过限流与登录锁定。
 * 可信代理场景下优先使用非空 X-Real-IP；否则从右向左解析 X-Forwarded-For，取第一个非可信代理地址。
 */
@Component
public class ClientIpResolver {
    private static final String DEFAULT_TRUSTED = "127.0.0.1,::1,0:0:0:0:0:0:0:1";

    /** 供仍使用静态调用的位置委托到 Spring 注入的实例；容器启动前使用默认回环可信代理。 */
    private static volatile ClientIpResolver instance = new ClientIpResolver(DEFAULT_TRUSTED);

    private final Set<String> trustedProxies;

    public ClientIpResolver(
            @Value("${app.security.trusted-proxies:127.0.0.1,::1,0:0:0:0:0:0:0:1}") String trustedProxies) {
        this.trustedProxies = parseTrusted(trustedProxies);
        instance = this;
    }

    public static String resolve(HttpServletRequest req) {
        return instance.resolveClientIp(req);
    }

    public String resolveClientIp(HttpServletRequest req) {
        if (req == null) return "unknown";
        String remote = normalize(req.getRemoteAddr());
        if (remote.isEmpty()) remote = "unknown";
        if (!isTrusted(remote)) return cap(remote);

        String realIp = normalize(req.getHeader("X-Real-IP"));
        if (!realIp.isEmpty()) return cap(realIp);

        String xff = req.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            String[] parts = xff.split(",");
            for (int i = parts.length - 1; i >= 0; i--) {
                String candidate = normalize(parts[i]);
                if (candidate.isEmpty()) continue;
                if (!isTrusted(candidate)) return cap(candidate);
            }
        }
        return cap(remote);
    }

    boolean isTrusted(String ip) {
        return trustedProxies.contains(normalize(ip));
    }

    private static Set<String> parseTrusted(String raw) {
        Set<String> set = new LinkedHashSet<>();
        String src = raw == null || raw.isBlank() ? DEFAULT_TRUSTED : raw;
        for (String part : src.split(",")) {
            String n = normalize(part);
            if (!n.isEmpty()) set.add(n);
        }
        if (set.isEmpty()) {
            for (String part : DEFAULT_TRUSTED.split(",")) set.add(normalize(part));
        }
        return Set.copyOf(set);
    }

    static String normalize(String ip) {
        if (ip == null) return "";
        String v = ip.trim();
        if (v.isEmpty()) return "";
        if (v.startsWith("[") && v.contains("]")) {
            v = v.substring(1, v.indexOf(']'));
        } else if (v.indexOf('.') >= 0 && v.indexOf(':') == v.lastIndexOf(':') && v.indexOf(':') > 0) {
            // IPv4:port
            v = v.substring(0, v.indexOf(':'));
        }
        return v.toLowerCase(Locale.ROOT);
    }

    private static String cap(String ip) {
        return ip.length() > 64 ? ip.substring(0, 64) : ip;
    }
}

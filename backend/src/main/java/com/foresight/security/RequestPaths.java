package com.foresight.security;

import jakarta.servlet.http.HttpServletRequest;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * 安全相关拦截器统一使用的路径规范化：百分号解码（最多两轮，防止双重编码）、去掉矩阵参数（;...）、
 * 合并重复斜杠、去掉结尾斜杠、转小写。Spring MVC 按解码后的路径路由，直接用原始 getRequestURI() 做前缀匹配会被
 * /api/v1/%61uth/login 之类的写法绕过。
 */
public final class RequestPaths {
    private RequestPaths() {}

    public static String normalized(HttpServletRequest req) {
        String p = req.getRequestURI();
        String ctx = req.getContextPath();
        if (ctx != null && !ctx.isEmpty() && p.startsWith(ctx)) p = p.substring(ctx.length());
        return normalize(p);
    }

    public static String normalize(String raw) {
        if (raw == null) return "";
        String p = raw;
        for (int i = 0; i < 2 && p.indexOf('%') >= 0; i++) p = percentDecode(p);
        // 矩阵参数
        StringBuilder sb = new StringBuilder(p.length());
        boolean inMatrix = false;
        for (int i = 0; i < p.length(); i++) {
            char c = p.charAt(i);
            if (c == ';') { inMatrix = true; continue; }
            if (c == '/') inMatrix = false;
            if (!inMatrix) sb.append(c);
        }
        p = sb.toString().replace('\\', '/');
        while (p.contains("//")) p = p.replace("//", "/");
        while (p.length() > 1 && p.endsWith("/")) p = p.substring(0, p.length() - 1);
        return p.toLowerCase(Locale.ROOT);
    }

    private static String percentDecode(String s) {
        byte[] bytes = new byte[s.length() * 3];
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '%' && i + 2 < s.length()) {
                int hi = Character.digit(s.charAt(i + 1), 16), lo = Character.digit(s.charAt(i + 2), 16);
                if (hi >= 0 && lo >= 0) {
                    int v = (hi << 4) | lo;
                    if (v == '/' || v == '\\' || v == ';' || v == '%') {
                        // 编码后的分隔符保留原样，避免把路径段内的 %2F 当成目录分隔
                        byte[] lit = s.substring(i, i + 3).getBytes(StandardCharsets.US_ASCII);
                        System.arraycopy(lit, 0, bytes, n, lit.length);
                        n += lit.length;
                    } else {
                        bytes[n++] = (byte) v;
                    }
                    i += 2;
                    continue;
                }
            }
            if (c < 128) bytes[n++] = (byte) c;
            else {
                byte[] u = String.valueOf(c).getBytes(StandardCharsets.UTF_8);
                System.arraycopy(u, 0, bytes, n, u.length);
                n += u.length;
            }
        }
        return new String(bytes, 0, n, StandardCharsets.UTF_8);
    }
}

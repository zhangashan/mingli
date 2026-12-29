package com.foresight.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 结构化安全事件日志（登录失败、爆破锁定、限流、越权、封禁拦截、Token 撤销等）。 */
public final class SecurityAuditLogger {
    private static final Logger log = LoggerFactory.getLogger("SECURITY_AUDIT");

    private SecurityAuditLogger() {}

    public static void log(String action, String ip, Long userId, String username, String path, String reason) {
        log.warn("SECURITY_EVENT action={} ip={} userId={} username={} path={} reason={}",
                safe(action), safe(ip), userId == null ? "-" : userId, safe(username), safe(path), safe(reason));
    }

    /** 字段加引号并转义，防止用户输入中的空格、引号或 "key=" 片段伪造其他日志字段。 */
    public static String safe(String v) {
        if (v == null || v.isBlank()) return "\"-\"";
        StringBuilder sb = new StringBuilder("\"");
        v.trim().codePoints().forEach(cp -> {
            if (cp == '\\') sb.append("\\\\");
            else if (cp == (char)34) sb.append((char)92).append((char)34);
            else if (Character.isISOControl(cp) || cp == 0x2028 || cp == 0x2029) sb.append(' ');
            else sb.appendCodePoint(cp);
        });
        if (sb.length() > 300) sb.setLength(300);
        return sb.append('"').toString();
    }
}

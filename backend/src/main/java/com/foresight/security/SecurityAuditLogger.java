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

    private static String safe(String v) {
        if (v == null || v.isBlank()) return "-";
        return v.replace('\r', ' ').replace('\n', ' ').trim();
    }
}

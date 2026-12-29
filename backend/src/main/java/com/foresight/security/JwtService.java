package com.foresight.security;

import com.foresight.config.ForesightProperties;
import com.foresight.domain.Times;
import com.foresight.entity.User;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.Locale;
import java.util.Set;

@Component
public class JwtService {
    public static final String CLAIM_VER = "ver";

    /** 启动校验失败时的统一排查提示（绝不包含密钥本身）。 */
    static final String SECRET_HINT =
            "请在环境文件（生产环境为仅 root 可读的 EnvironmentFile，如 /etc/foresight/foresight.env）中配置 JWT_SECRET："
            + "长度至少 32 字节（UTF-8），建议使用 64 字节随机高熵字符串，例如执行 openssl rand -base64 48 生成；"
            + "配置后重启服务。日志不会输出密钥内容。";

    private static final Set<String> KNOWN_INSECURE_SECRETS = Set.of(
            "foresight-dev-only-secret-change-me-0123456789abcdef",
            "change-me",
            "changeme",
            "secret",
            "default"
    );

    public record Issued(String token, LocalDateTime expiresAt) {}
    public record Verified(Long userId, int tokenVersion) {}

    private final SecretKey key;
    private final Duration userTtl;
    private final Duration adminTtl;

    public JwtService(ForesightProperties props,
                      @Value("${app.jwt.admin-ttl-hours:4}") int adminTtlHours) {
        String raw = props.jwt() == null ? null : props.jwt().secret();
        validateSecret(raw);
        byte[] secret = raw.getBytes(StandardCharsets.UTF_8);
        this.key = Keys.hmacShaKeyFor(secret);
        this.userTtl = props.jwt().ttl();
        int clampedHours = Math.max(2, Math.min(8, adminTtlHours));
        this.adminTtl = Duration.ofHours(clampedHours);
    }

    /**
     * 部署模板（.env.prod.example 等）里的占位串，例如尖括号包裹的说明文字，或含 placeholder / replace / example 等字样。
     * 这类串长度可能超过 32 字节，必须单独拒绝。
     */
    static boolean isTemplatePlaceholder(String v) {
        if (v.startsWith("<") || v.endsWith(">") || v.contains(String.valueOf((char)36) + "{")) return true;
        String lower = v.toLowerCase(Locale.ROOT);
        for (String w : new String[]{"placeholder", "replace", "example", "your-", "your_", "todo", "xxxx", "请替换", "占位", "填写"}) {
            if (lower.contains(w)) return true;
        }
        return false;
    }

    public static void validateSecret(String raw) {
        // 配置绑定时若环境变量缺失，未解析的占位符 "${JWT_SECRET}" 可能被原样传入，同样视为未配置。
        if (raw == null || raw.isBlank() || raw.trim().startsWith("${")) {
            throw new IllegalStateException("JWT_SECRET 未配置或为空（JWT secret must be configured via JWT_SECRET environment variable）。" + SECRET_HINT);
        }
        String lower = raw.trim().toLowerCase(Locale.ROOT);
        if (KNOWN_INSECURE_SECRETS.contains(lower)
                || lower.contains("dev-only-secret")
                || lower.contains("change-me")) {
            throw new IllegalStateException("JWT_SECRET 使用了已知的开发默认串或占位串，已被拒绝（JWT secret cannot use a known development/default placeholder）。" + SECRET_HINT);
        }
        if (isTemplatePlaceholder(raw.trim())) {
            throw new IllegalStateException("JWT_SECRET 仍是部署模板中的占位符，已被拒绝（JWT secret is a template placeholder）。" + SECRET_HINT);
        }
        if (raw.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT_SECRET 长度不足 32 字节（JWT secret must be at least 32 UTF-8 bytes）。" + SECRET_HINT);
        }
    }

    public Issued issue(User user) {
        return issue(user.getId(), user.getTokenVersion(), user.isAdmin());
    }

    public Issued issue(Long userId) {
        return issue(userId, 0, false);
    }

    public Issued issue(Long userId, int tokenVersion, boolean isAdmin) {
        LocalDateTime now = Times.now();
        LocalDateTime exp = now.plus(isAdmin ? adminTtl : userTtl);
        String token = Jwts.builder()
                .subject(userId.toString())
                .claim(CLAIM_VER, tokenVersion)
                .issuedAt(Date.from(now.toInstant(Times.BEIJING)))
                .expiration(Date.from(exp.toInstant(Times.BEIJING)))
                .signWith(key)
                .compact();
        return new Issued(token, exp);
    }

    public Verified verifyClaims(String token) {
        try {
            Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
            Long userId = Long.valueOf(claims.getSubject());
            Object verObj = claims.get(CLAIM_VER);
            if (!(verObj instanceof Number n)) {
                throw new ApiException(ErrorCode.UNAUTHORIZED);
            }
            return new Verified(userId, n.intValue());
        } catch (ApiException e) {
            throw e;
        } catch (JwtException | IllegalArgumentException e) {
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }
    }

    public Long verify(String token) {
        return verifyClaims(token).userId();
    }
}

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

    static void validateSecret(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalStateException("JWT secret must be configured via JWT_SECRET environment variable");
        }
        String lower = raw.trim().toLowerCase(Locale.ROOT);
        if (KNOWN_INSECURE_SECRETS.contains(lower)
                || lower.contains("dev-only-secret")
                || lower.contains("change-me")) {
            throw new IllegalStateException("JWT secret cannot use a known development/default placeholder");
        }
        if (raw.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT secret must be at least 32 UTF-8 bytes");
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

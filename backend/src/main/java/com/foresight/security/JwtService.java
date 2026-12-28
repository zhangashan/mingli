package com.foresight.security;

import com.foresight.config.ForesightProperties;
import com.foresight.domain.Times;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Date;

@Component
public class JwtService {
    public record Issued(String token, LocalDateTime expiresAt) {}

    private final SecretKey key;
    private final java.time.Duration ttl;

    public JwtService(ForesightProperties props) {
        byte[] secret = props.jwt().secret().getBytes(StandardCharsets.UTF_8);
        if (secret.length < 32) throw new IllegalStateException("JWT secret must be at least 32 bytes");
        this.key = Keys.hmacShaKeyFor(secret);
        this.ttl = props.jwt().ttl();
    }

    public Issued issue(Long userId) {
        LocalDateTime now = Times.now();
        LocalDateTime exp = now.plus(ttl);
        String token = Jwts.builder().subject(userId.toString())
                .issuedAt(Date.from(now.toInstant(Times.BEIJING)))
                .expiration(Date.from(exp.toInstant(Times.BEIJING)))
                .signWith(key).compact();
        return new Issued(token, exp);
    }

    public Long verify(String token) {
        try {
            return Long.valueOf(Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload().getSubject());
        } catch (JwtException | IllegalArgumentException e) {
            throw new ApiException(ErrorCode.UNAUTHORIZED);
        }
    }
}

package com.foresight.service;

import com.foresight.domain.ChildrenSchool;
import com.foresight.domain.Times;
import com.foresight.dto.Requests;
import com.foresight.dto.Responses;
import com.foresight.entity.User;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.repository.UserRepository;
import com.foresight.security.CaptchaVerifier;
import com.foresight.security.JwtService;
import com.foresight.security.PasswordPolicy;
import com.foresight.security.SecurityAuditLogger;
import com.foresight.security.SecurityRateLimiter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

@Service
public class AuthService {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final GuestService guests;
    private final SiteConfigService site;
    private final SecurityRateLimiter rateLimiter;
    private final CaptchaVerifier captchaVerifier;
    private final com.foresight.quota.QuotaService quota;
    private final com.foresight.quota.InviteService invites;

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt, GuestService guests,
                       SiteConfigService site, SecurityRateLimiter rateLimiter, CaptchaVerifier captchaVerifier,
                       com.foresight.quota.QuotaService quota, com.foresight.quota.InviteService invites) {
        this.quota = quota;
        this.invites = invites;
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.guests = guests;
        this.site = site;
        this.rateLimiter = rateLimiter;
        this.captchaVerifier = captchaVerifier;
    }

    public static void checkPasswordBytes(String pw, String field) {
        PasswordPolicy.validate(pw, field);
    }

    // 自动认领游客数据要求 READ COMMITTED，见 RecordQuota.trimForClaim
    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Responses.Auth register(Requests.Register req, String guestToken, String clientIp) {
        if (!site.registrationEnabled()) throw new ApiException(ErrorCode.REGISTRATION_CLOSED);
        captchaVerifier.verify(req.captchaToken(), clientIp);
        PasswordPolicy.validate(req.password(), "password");
        if (users.existsByUsername(req.username())) throw new ApiException(ErrorCode.USERNAME_EXISTS);
        String phone = req.phone().trim();
        String deviceId = req.deviceId().trim();
        if (users.existsByPhone(phone)) throw new ApiException(ErrorCode.PHONE_EXISTS);
        if (users.existsByRegisterDeviceId(deviceId)) throw new ApiException(ErrorCode.DEVICE_REGISTERED);
        if (req.inviteCode() != null && !req.inviteCode().isBlank()) rateLimiter.checkInviteLookup(clientIp, "/api/v1/auth/register");
        var inviter = invites.resolveForRegister(req.inviteCode());
        rateLimiter.checkRegisterDaily(clientIp);

        LocalDateTime now = Times.now();
        User u = new User();
        u.setUsername(req.username());
        u.setPhone(phone);
        u.setRegisterDeviceId(deviceId);
        u.setPasswordHash(encoder.encode(req.password()));
        u.setNickname(req.nickname() == null || req.nickname().isBlank() ? req.username() : req.nickname());
        u.setPrefChildrenSchool(ChildrenSchool.ZHENQUAN_GUANSHA);
        u.setTokenVersion(0);
        u.setCreatedAt(now);
        u.setUpdatedAt(now);
        try { users.saveAndFlush(u); }
        catch (DataIntegrityViolationException e) { throw duplicateOf(e); }
        quota.openAccount(u.getId());
        String invite = invites.onRegistered(u, inviter, clientIp);
        Responses.Auth a = issue(u, guestToken);
        return invite == null ? a : new Responses.Auth(a.accessToken(), a.expiresAt(), a.user(), a.claimed(),
                (com.foresight.quota.InviteService.REWARDED.equals(invite) || com.foresight.quota.InviteService.PENDING.equals(invite)));
    }

    /** 并发注册撞上唯一索引时，按冲突的索引给出对应的 409 提示。 */
    public static ApiException duplicateOf(DataIntegrityViolationException e) {
        StringBuilder sb = new StringBuilder();
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t.getMessage() != null) sb.append(t.getMessage()).append(' ');
            if (t.getCause() == t) break;
        }
        String msg = sb.toString().toLowerCase(java.util.Locale.ROOT);
        // 只看 "for key '...'" 之后的索引名：INSERT 语句本身同时列出 phone 与 register_device_id 两列，按整条消息匹配会误判
        int k = msg.lastIndexOf("for key");
        String key = msg;
        if (k >= 0) {
            key = msg.substring(k);
            int q1 = key.indexOf((char) 39);
            int q2 = q1 >= 0 ? key.indexOf((char) 39, q1 + 1) : -1;
            if (q2 > q1) key = key.substring(q1 + 1, q2);
        }
        if (key.contains("uk_users_username") || (k >= 0 && key.contains("username"))) return new ApiException(ErrorCode.USERNAME_EXISTS);
        if (key.contains("uk_users_phone") || (k >= 0 && key.contains("phone"))) return new ApiException(ErrorCode.PHONE_EXISTS);
        if (key.contains("uk_users_register_device_id") || (k >= 0 && key.contains("register_device_id"))) return new ApiException(ErrorCode.DEVICE_REGISTERED);
        if (msg.contains("uk_users_phone")) return new ApiException(ErrorCode.PHONE_EXISTS);
        if (msg.contains("uk_users_register_device_id")) return new ApiException(ErrorCode.DEVICE_REGISTERED);
        return new ApiException(ErrorCode.USERNAME_EXISTS);
    }

    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Responses.Auth login(Requests.Login req, String guestToken, String clientIp) {
        rateLimiter.checkLoginLockout(clientIp, req.username());
        User u = users.findByUsername(req.username()).orElse(null);
        if (u == null) {
            // 数据库排序规则可能把等价写法（全角、带重音、零宽字符）视为同一账号；按规范化用户名再查一次，确保按 userId 计数生效
            String norm = SecurityRateLimiter.normalizeUsername(req.username());
            if (!norm.isEmpty()) u = users.findByUsername(norm).orElse(null);
        }
        if (u != null) rateLimiter.checkLoginLockoutByUser(clientIp, u.getId(), req.username());
        if (u == null || req.password().getBytes(StandardCharsets.UTF_8).length > 72 || !encoder.matches(req.password(), u.getPasswordHash())) {
            rateLimiter.recordLoginFailure(clientIp, req.username());
            if (u != null) rateLimiter.recordLoginFailureByUser(clientIp, u.getId());
            SecurityAuditLogger.log("LOGIN_FAILED", clientIp, u == null ? null : u.getId(), req.username(), "/api/v1/auth/login", "bad_credentials");
            throw new ApiException(ErrorCode.BAD_CREDENTIALS);
        }
        if (u.isDisabled()) {
            SecurityAuditLogger.log("ACCOUNT_DISABLED", clientIp, u.getId(), u.getUsername(), "/api/v1/auth/login", "account_disabled");
            throw new ApiException(ErrorCode.ACCOUNT_DISABLED);
        }
        if (u.isCancelled()) {
            SecurityAuditLogger.log("ACCOUNT_CANCELLED", clientIp, u.getId(), u.getUsername(), "/api/v1/auth/login", "account_cancelled");
            throw new ApiException(ErrorCode.ACCOUNT_CANCELLED);
        }
        rateLimiter.clearLoginFailures(clientIp, req.username());
        rateLimiter.clearLoginFailuresByUser(clientIp, u.getId());
        return issue(u, guestToken);
    }

    @Transactional
    public void logout(Long userId) {
        User u = users.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        u.bumpTokenVersion();
        u.setUpdatedAt(Times.now());
    }

    private Responses.Auth issue(User u, String guestToken) {
        Responses.Claim claimed = guests.autoClaim(u.getId(), guestToken);
        JwtService.Issued t = jwt.issue(u);
        return new Responses.Auth(t.token(), Times.format(t.expiresAt()),
                new Responses.UserBrief(u.getId(), u.getUsername(), u.getNickname(), u.getRole(), u.getStatus()), claimed);
    }
}

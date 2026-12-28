package com.foresight.service;

import com.foresight.domain.ChildrenSchool;
import com.foresight.domain.Times;
import com.foresight.dto.Requests;
import com.foresight.dto.Responses;
import com.foresight.entity.User;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.repository.UserRepository;
import com.foresight.security.JwtService;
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

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt, GuestService guests, SiteConfigService site) {
        this.users = users; this.encoder = encoder; this.jwt = jwt; this.guests = guests; this.site = site;
    }

    public static void checkPasswordBytes(String pw, String field) {
        if (pw.getBytes(StandardCharsets.UTF_8).length > 72) throw ApiException.invalid(field, "密码过长");
    }

    @Transactional
    public Responses.Auth register(Requests.Register req, String guestToken) {
        if (!site.registrationEnabled()) throw new ApiException(ErrorCode.REGISTRATION_CLOSED);
        checkPasswordBytes(req.password(), "password");
        if (users.existsByUsername(req.username())) throw new ApiException(ErrorCode.USERNAME_EXISTS);
        String phone = req.phone().trim();
        String deviceId = req.deviceId().trim();
        if (users.existsByPhone(phone)) throw new ApiException(ErrorCode.PHONE_EXISTS);
        if (users.existsByRegisterDeviceId(deviceId)) throw new ApiException(ErrorCode.DEVICE_REGISTERED);
        LocalDateTime now = Times.now();
        User u = new User();
        u.setUsername(req.username());
        u.setPhone(phone);
        u.setRegisterDeviceId(deviceId);
        u.setPasswordHash(encoder.encode(req.password()));
        u.setNickname(req.nickname() == null || req.nickname().isBlank() ? req.username() : req.nickname());
        u.setPrefChildrenSchool(ChildrenSchool.ZHENQUAN_GUANSHA);
        u.setCreatedAt(now);
        u.setUpdatedAt(now);
        try { users.saveAndFlush(u); }
        catch (DataIntegrityViolationException e) { throw duplicateOf(e); }
        return issue(u, guestToken);
    }

    /** 并发注册撞上唯一索引时，按冲突的索引给出对应的 409 提示。 */
    public static ApiException duplicateOf(DataIntegrityViolationException e) {
        StringBuilder sb = new StringBuilder();
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t.getMessage() != null) sb.append(t.getMessage()).append(' ');
            if (t.getCause() == t) break;
        }
        String msg = sb.toString().toLowerCase(java.util.Locale.ROOT);
        if (msg.contains("uk_users_register_device_id") || msg.contains("register_device_id")) return new ApiException(ErrorCode.DEVICE_REGISTERED);
        if (msg.contains("uk_users_phone") || msg.contains("phone")) return new ApiException(ErrorCode.PHONE_EXISTS);
        return new ApiException(ErrorCode.USERNAME_EXISTS);
    }

    @Transactional
    public Responses.Auth login(Requests.Login req, String guestToken) {
        User u = users.findByUsername(req.username()).orElse(null);
        if (u == null || req.password().getBytes(StandardCharsets.UTF_8).length > 72 || !encoder.matches(req.password(), u.getPasswordHash()))
            throw new ApiException(ErrorCode.BAD_CREDENTIALS);
        if (u.isDisabled()) throw new ApiException(ErrorCode.ACCOUNT_DISABLED);
        return issue(u, guestToken);
    }

    private Responses.Auth issue(User u, String guestToken) {
        Responses.Claim claimed = guests.autoClaim(u.getId(), guestToken);
        JwtService.Issued t = jwt.issue(u.getId());
        return new Responses.Auth(t.token(), Times.format(t.expiresAt()),
                new Responses.UserBrief(u.getId(), u.getUsername(), u.getNickname(), u.getRole(), u.getStatus()), claimed);
    }
}

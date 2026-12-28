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

    public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt, GuestService guests) {
        this.users = users; this.encoder = encoder; this.jwt = jwt; this.guests = guests;
    }

    public static void checkPasswordBytes(String pw, String field) {
        if (pw.getBytes(StandardCharsets.UTF_8).length > 72) throw ApiException.invalid(field, "密码过长");
    }

    @Transactional
    public Responses.Auth register(Requests.Register req, String guestToken) {
        checkPasswordBytes(req.password(), "password");
        if (users.existsByUsername(req.username())) throw new ApiException(ErrorCode.USERNAME_EXISTS);
        LocalDateTime now = Times.now();
        User u = new User();
        u.setUsername(req.username());
        u.setPasswordHash(encoder.encode(req.password()));
        u.setNickname(req.nickname() == null || req.nickname().isBlank() ? req.username() : req.nickname());
        u.setPrefChildrenSchool(ChildrenSchool.ZHENQUAN_GUANSHA);
        u.setCreatedAt(now);
        u.setUpdatedAt(now);
        try { users.saveAndFlush(u); }
        catch (DataIntegrityViolationException e) { throw new ApiException(ErrorCode.USERNAME_EXISTS); }
        return issue(u, guestToken);
    }

    @Transactional
    public Responses.Auth login(Requests.Login req, String guestToken) {
        User u = users.findByUsername(req.username()).orElse(null);
        if (u == null || req.password().getBytes(StandardCharsets.UTF_8).length > 72 || !encoder.matches(req.password(), u.getPasswordHash()))
            throw new ApiException(ErrorCode.BAD_CREDENTIALS);
        return issue(u, guestToken);
    }

    private Responses.Auth issue(User u, String guestToken) {
        Responses.Claim claimed = guests.autoClaim(u.getId(), guestToken);
        JwtService.Issued t = jwt.issue(u.getId());
        return new Responses.Auth(t.token(), Times.format(t.expiresAt()),
                new Responses.UserBrief(u.getId(), u.getUsername(), u.getNickname()), claimed);
    }
}

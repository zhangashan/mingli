package com.foresight.service;

import com.foresight.domain.Times;
import com.foresight.dto.*;
import com.foresight.entity.User;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.repository.BaziProfileRepository;
import com.foresight.repository.UserRepository;
import com.foresight.security.PasswordPolicy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {
    private final UserRepository users;
    private final BaziProfileRepository profiles;
    private final ProfileService profileService;
    private final ChartService charts;
    private final MetaService meta;
    private final PasswordEncoder encoder;
    private final com.foresight.security.SecurityRateLimiter limiter;

    public UserService(UserRepository users, BaziProfileRepository profiles, ProfileService profileService, ChartService charts, MetaService meta, PasswordEncoder encoder, com.foresight.security.SecurityRateLimiter limiter) {
        this.limiter = limiter;
        this.users = users; this.profiles = profiles; this.profileService = profileService; this.charts = charts; this.meta = meta; this.encoder = encoder;
    }

    private User load(Long id) { return users.findById(id).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED)); }

    @Transactional(readOnly = true)
    public Responses.Me me(Long id) { return toDto(load(id)); }

    @Transactional
    public Responses.Me update(Long id, Requests.UpdateMe req) {
        User u = load(id);
        if (req.nickname() != null) {
            if (req.nickname().isBlank()) throw ApiException.invalid("nickname", "昵称不能为空");
            u.setNickname(req.nickname().trim());
        }
        ChartOptions p = req.preferences();
        if (p != null) {
            String code = u.getPrefBirthplaceCode();
            if (p.birthplace() != null) {
                code = p.birthplace().code();
                if (code == null || meta.byCode(code) == null) throw ApiException.invalid("preferences.birthplace.code", "默认出生地须从出生地列表中选择");
            } else if (p.trueSolarTime() != null) {
                code = null;
            }
            boolean solar = p.trueSolarTime() != null ? p.trueSolarTime() : u.getPrefTrueSolar();
            if (solar && code == null) throw new ApiException(ErrorCode.BIRTHPLACE_REQUIRED);
            u.setPrefTrueSolar(solar);
            u.setPrefBirthplaceCode(code);
            if (p.childrenSchool() != null) u.setPrefChildrenSchool(p.childrenSchool());
        }
        u.setUpdatedAt(Times.now());
        return toDto(u);
    }

    @Transactional
    public void changePassword(Long id, Requests.ChangePassword req) {
        User u = load(id);
        PasswordPolicy.validate(req.newPassword(), "newPassword");
        limiter.checkPasswordChangeLockout(u.getId());
        if (req.oldPassword().getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72 || !encoder.matches(req.oldPassword(), u.getPasswordHash())) {
            limiter.recordPasswordChangeFailure(u.getId());
            throw ApiException.invalid("oldPassword", "原密码错误");
        }
        limiter.clearPasswordChangeFailures(u.getId());
        u.setPasswordHash(encoder.encode(req.newPassword()));
        u.bumpTokenVersion();
        u.setUpdatedAt(Times.now());
    }

    public static String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) return null;
        if (phone.length() < 8) return "****";
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }

    private Responses.Me toDto(User u) {
        Responses.DefaultProfile dp = null;
        if (u.getDefaultProfileId() != null) {
            dp = profiles.findById(u.getDefaultProfileId()).map(profileService::toDto)
                    .map(p -> new Responses.DefaultProfile(p.id(), p.name(), p.gender(), p.pillarsText(), p.birthText())).orElse(null);
        }
        return new Responses.Me(u.getId(), u.getUsername(), u.getNickname(), Times.format(u.getCreatedAt()), charts.preferences(u), dp, maskPhone(u.getPhone()), u.getRole(), u.getStatus());
    }
}

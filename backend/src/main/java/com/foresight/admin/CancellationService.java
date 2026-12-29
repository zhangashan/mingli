package com.foresight.admin;

import com.foresight.domain.Times;
import com.foresight.entity.User;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.repository.UserRepository;
import com.foresight.service.AdminService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;

/** 账号注销：只打标记并递增 token_version 吊销已签发的 token，不删除任何数据。 */
@Service
public class CancellationService {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final AdminService admin;
    private final com.foresight.security.SecurityRateLimiter limiter;

    public CancellationService(UserRepository users, PasswordEncoder encoder, AdminService admin, com.foresight.security.SecurityRateLimiter limiter) {
        this.users = users; this.encoder = encoder; this.admin = admin; this.limiter = limiter;
    }

    public record CancelRequest(String password, String reason) {}
    public record CancellationUpdate(Boolean cancelled, String reason) {}
    public record CancellationView(long userId, boolean cancelled, String cancelledAt, String reason, String operator) {}

    private static CancellationView view(User u) {
        return new CancellationView(u.getId(), u.isCancelled(), u.isCancelled() ? Times.format(u.getCancelledAt()) : null,
                u.getCancelReason(), u.getCancelOperator());
    }

    private static String reason(String raw, boolean required) {
        String r = raw == null ? "" : raw.trim();
        if (r.isEmpty()) {
            if (required) throw ApiException.invalid("reason", "请填写原因");
            return null;
        }
        if (r.length() > 255) throw ApiException.invalid("reason", "原因不能超过255个字符");
        return r;
    }

    private void mark(User u, String reason, String operator) {
        u.setCancelled(true);
        u.setCancelledAt(Times.now());
        u.setCancelReason(reason);
        u.setCancelOperator(operator);
        u.bumpTokenVersion();
        u.setUpdatedAt(Times.now());
    }

    @Transactional
    public void cancelSelf(long userId, CancelRequest req) {
        User u = users.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        if (req == null || req.password() == null || req.password().isEmpty()) throw ApiException.invalid("password", "请输入密码");
        // 管理员在校验密码前直接拒绝，避免把注销接口当作无副作用的密码校验
        if (u.isAdmin()) throw ApiException.invalid("account", "管理员账号不能自助注销");
        // 与修改密码共用按用户计数的失败锁定
        limiter.checkPasswordChangeLockout(u.getId());
        if (req.password().getBytes(StandardCharsets.UTF_8).length > 72 || !encoder.matches(req.password(), u.getPasswordHash())) {
            limiter.recordPasswordChangeFailure(u.getId());
            throw new ApiException(ErrorCode.BAD_CREDENTIALS, "密码错误");
        }
        limiter.clearPasswordChangeFailures(u.getId());
        if (u.isCancelled()) return;
        mark(u, reason(req.reason(), false), u.getUsername());
    }

    @Transactional(readOnly = true)
    public CancellationView get(long userId) {
        return view(users.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "用户不存在")));
    }

    @Transactional
    public CancellationView set(User adminUser, long userId, CancellationUpdate body, String ip) {
        if (body == null || body.cancelled() == null) throw ApiException.invalid("cancelled", "请提供 cancelled");
        String r = reason(body.reason(), true);
        User u = users.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "用户不存在"));
        if (body.cancelled()) {
            if (u.isAdmin()) throw ApiException.invalid("userId", "不能注销管理员账号");
            if (!u.isCancelled()) mark(u, r, adminUser.getUsername());
            else { u.setCancelReason(r); u.setCancelOperator(adminUser.getUsername()); }
        } else if (u.isCancelled()) {
            u.setCancelled(false);
            u.setCancelledAt(null);
            u.setCancelReason(r);
            u.setCancelOperator(adminUser.getUsername());
            u.setUpdatedAt(Times.now());
        }
        admin.audit(adminUser.getId(), body.cancelled() ? "CANCEL_USER" : "RESTORE_USER", "USER", String.valueOf(userId), ip, "reason=" + r);
        return view(u);
    }
}

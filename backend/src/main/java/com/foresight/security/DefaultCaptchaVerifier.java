package com.foresight.security;

import com.foresight.exception.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 默认人机校验实现：
 * - app.security.captcha.enabled=false（默认）时放行；
 * - enabled=true 时采用 fail-closed 策略，要求提供 captchaToken 并由具体服务商实现覆盖。
 */
@Component
public class DefaultCaptchaVerifier implements CaptchaVerifier {
    private final boolean enabled;
    private final String provider;

    public DefaultCaptchaVerifier(
            @Value("${app.security.captcha.enabled:false}") boolean enabled,
            @Value("${app.security.captcha.provider:none}") String provider) {
        this.enabled = enabled;
        this.provider = provider;
    }

    @Override
    public void verify(String captchaToken, String clientIp) {
        if (!enabled) return;
        if (captchaToken == null || captchaToken.isBlank()) {
            SecurityAuditLogger.log("CAPTCHA_MISSING", clientIp, null, null, "/api/v1/auth/register", "missing_captcha_token");
            throw ApiException.invalid("captchaToken", "请完成人机验证");
        }
        SecurityAuditLogger.log("CAPTCHA_PROVIDER_UNCONFIGURED", clientIp, null, null, "/api/v1/auth/register", "provider=" + provider);
        throw ApiException.invalid("captchaToken", "人机验证服务未配置或校验失败");
    }
}

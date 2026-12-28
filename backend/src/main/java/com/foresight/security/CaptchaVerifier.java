package com.foresight.security;

/** 注册等高风险接口的人机校验扩展点（可接入 Cloudflare Turnstile / 阿里云验证码等）。 */
public interface CaptchaVerifier {
    void verify(String captchaToken, String clientIp);
}

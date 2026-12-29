package com.foresight.quota;

import com.foresight.config.ForesightProperties;
import com.foresight.dto.Chart;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.Base64;

/**
 * 八字结果通行凭证：绑定调用者与命盘，有效期内对同一命盘切换专题、大运、流年不再扣次。
 * 无状态 HMAC，密钥由 JWT_SECRET 按用途派生。
 */
@Component
public class ReadingPass {
    private final SecretKeySpec key;
    private final long ttlSeconds;

    /** 依赖 JwtService，确保 JWT_SECRET 已通过校验。 */
    public ReadingPass(ForesightProperties props, com.foresight.security.JwtService validated, @Value("${app.quota.pass-ttl:24h}") Duration ttl) {
        this.key = new SecretKeySpec(mac(new SecretKeySpec(props.jwt().secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"),
                "foresight:reading-pass:v1"), "HmacSHA256");
        this.ttlSeconds = Math.max(60, ttl.toSeconds());
    }

    public String issue(String owner, String fingerprint) {
        long exp = nowSec() + ttlSeconds;
        return exp + "." + sign(owner, fingerprint, exp);
    }

    public boolean valid(String pass, String owner, String fingerprint) {
        Long exp = expiry(pass);
        if (exp == null) return false;
        String sig = pass.substring(pass.indexOf('.') + 1);
        return MessageDigest.isEqual(sig.getBytes(StandardCharsets.US_ASCII),
                sign(owner, fingerprint, exp).getBytes(StandardCharsets.US_ASCII));
    }

    /** 格式正确且未过期时返回过期时间。 */
    public static Long expiry(String pass) {
        if (pass == null || pass.length() > 80) return null;
        int dot = pass.indexOf('.');
        if (dot < 1 || dot > 12) return null;
        String head = pass.substring(0, dot);
        if (!head.chars().allMatch(ch -> ch >= '0' && ch <= '9')) return null;
        long exp = Long.parseLong(head);
        return exp > nowSec() ? exp : null;
    }

    public static String fingerprint(Chart c) {
        Chart.CalendarInfo cal = c.calendar();
        String when = cal == null ? null : cal.beijingTime() != null ? cal.beijingTime() : cal.solarDateTime();
        Integer start = c.luck() == null || c.luck().decades() == null || c.luck().decades().isEmpty()
                ? null : c.luck().decades().get(0).startYear();
        return c.pillarsText() + "|" + c.gender() + "|" + (when == null ? "" : when) + "|" + (cal != null && cal.trueSolarTimeApplied()) + "|" + start;
    }

    /** 合盘指纹带独立前缀，与单盘凭证互不通用。 */
    static String pairFingerprint(Chart a, Chart b) {
        String fa = fingerprint(a), fb = fingerprint(b);
        return "hepan|" + fa.length() + ":" + fa + "|" + fb;
    }

    private static long nowSec() { return System.currentTimeMillis() / 1000; }

    private String sign(String owner, String fp, long exp) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(mac(key, owner.length() + ":" + owner + "|" + exp + "|" + fp));
    }

    private static byte[] mac(SecretKeySpec k, String s) {
        try {
            Mac m = Mac.getInstance("HmacSHA256");
            m.init(k);
            return m.doFinal(s.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
    }
}

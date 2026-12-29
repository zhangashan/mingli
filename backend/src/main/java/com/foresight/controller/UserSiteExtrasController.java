package com.foresight.controller;

import com.foresight.admin.CancellationService;
import com.foresight.admin.ContactQrService;
import com.foresight.admin.GiftCodeService;
import com.foresight.dto.ApiResponse;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.security.Caller;
import com.foresight.security.ClientIpResolver;
import com.foresight.security.SecurityAuditLogger;
import com.foresight.security.SecurityRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;

/** 用户站：礼品码兑换、自助注销、公开读取联系作者二维码。 */
@RestController
@RequestMapping("/api/v1")
public class UserSiteExtrasController {
    private final GiftCodeService gifts;
    private final CancellationService cancellation;
    private final ContactQrService qr;
    private final SecurityRateLimiter limiter;

    public UserSiteExtrasController(GiftCodeService gifts, CancellationService cancellation, ContactQrService qr, SecurityRateLimiter limiter) {
        this.gifts = gifts; this.cancellation = cancellation; this.qr = qr; this.limiter = limiter;
    }

    /** 须登录。按用户与 IP 双重限流，防止枚举礼品码。 */
    @PostMapping("/gift-codes/redeem")
    public ApiResponse<GiftCodeService.RedeemResult> redeem(Caller c, HttpServletRequest req,
                                                            @RequestBody(required = false) GiftCodeService.RedeemRequest body) {
        long userId = c.requireUser();
        String ip = ClientIpResolver.resolve(req);
        if (!limiter.allowGiftRedeem(userId, ip)) {
            SecurityAuditLogger.log("RATE_LIMIT_EXCEEDED", ip, userId, null, req.getRequestURI(), "group=GIFT_REDEEM");
            throw new ApiException(ErrorCode.TOO_MANY_REQUESTS);
        }
        return ApiResponse.ok(gifts.redeem(userId, body == null ? null : body.code()));
    }

    @PostMapping("/users/me/cancel")
    public ApiResponse<Void> cancel(Caller c, @RequestBody(required = false) CancellationService.CancelRequest body) {
        cancellation.cancelSelf(c.requireUser(), body);
        return ApiResponse.ok();
    }

    /** 公开读取二维码图片；未上传时返回 404 / 40401。 */
    @GetMapping("/site/contact-qr")
    public ResponseEntity<?> contactQr() {
        ContactQrService.Image img = qr.read();
        if (img == null) {
            return ResponseEntity.status(404).contentType(MediaType.APPLICATION_JSON)
                    .body(ApiResponse.fail(ErrorCode.NOT_FOUND.code, "尚未上传联系作者二维码", null));
        }
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Disposition", "inline; filename=\"contact-qr.png\"")
                .eTag('"' + img.etag() + '"')
                .body(img.bytes());
    }
}

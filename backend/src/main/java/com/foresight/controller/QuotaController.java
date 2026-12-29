package com.foresight.controller;

import com.foresight.dto.ApiResponse;
import com.foresight.dto.PageResult;
import com.foresight.quota.*;
import com.foresight.security.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

/** 用户侧次数与邀请。用户身份只取自登录凭证，不接受任何用户 ID 参数。 */
@RestController
@RequestMapping("/api/v1")
public class QuotaController {
    private final ReadingGate gate;
    private final QuotaService quota;
    private final InviteService invites;
    private final SecurityRateLimiter limiter;

    public QuotaController(ReadingGate gate, QuotaService quota, InviteService invites, SecurityRateLimiter limiter) {
        this.gate = gate; this.quota = quota; this.invites = invites; this.limiter = limiter;
    }

    @GetMapping("/quota")
    public ApiResponse<QuotaDtos.Status> status(@ReadOnlyCaller Caller c, HttpServletRequest req) {
        return ApiResponse.ok(gate.status(c, req));
    }

    @GetMapping("/quota/ledger")
    public ApiResponse<PageResult<QuotaDtos.LedgerEntry>> ledger(Caller c, @RequestParam(required = false) Integer page,
                                                               @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(quota.myLedger(c.requireUser(), page, size));
    }

    @GetMapping("/quota/invites")
    public ApiResponse<QuotaDtos.MyInvites> mine(Caller c, HttpServletRequest req) {
        long id = c.requireUser();
        quota.rememberDevice(id, ReadingGate.device(req));
        return ApiResponse.ok(invites.mine(id));
    }

    /** 公开校验，只回答是否有效，不返回邀请人信息。 */
    @GetMapping("/invites/check")
    public ApiResponse<QuotaDtos.CodeCheck> check(@RequestParam(required = false) String code, HttpServletRequest req) {
        limiter.checkInviteLookup(ClientIpResolver.resolve(req), "/api/v1/invites/check");
        return ApiResponse.ok(new QuotaDtos.CodeCheck(invites.find(code) != null));
    }
}

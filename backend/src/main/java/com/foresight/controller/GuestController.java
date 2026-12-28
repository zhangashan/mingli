package com.foresight.controller;

import com.foresight.dto.*;
import com.foresight.security.*;
import com.foresight.service.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/guest")
public class GuestController {
    private final GuestService guests;
    private final SecurityRateLimiter rateLimiter;

    public GuestController(GuestService guests, SecurityRateLimiter rateLimiter) {
        this.guests = guests;
        this.rateLimiter = rateLimiter;
    }

    @PostMapping("/session")
    public ApiResponse<Responses.GuestSession> session(HttpServletRequest req) {
        rateLimiter.checkGuestSessionDaily(ClientIpResolver.resolve(req));
        return ApiResponse.ok(guests.create());
    }

    @PostMapping("/claim")
    public ApiResponse<Responses.Claim> claim(Caller c, @RequestHeader(value = CallerResolver.GUEST_HEADER, required = false) String guest) {
        return ApiResponse.ok(guests.claim(c.requireUser(), guest));
    }
}

package com.foresight.controller;

import com.foresight.dto.*;
import com.foresight.security.*;
import com.foresight.service.*;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/v1/guest")
public class GuestController {
    private final GuestService guests;
    public GuestController(GuestService guests) { this.guests = guests; }

    @PostMapping("/session")
    public ApiResponse<Responses.GuestSession> session() { return ApiResponse.ok(guests.create()); }

    @PostMapping("/claim")
    public ApiResponse<Responses.Claim> claim(Caller c, @RequestHeader(value = CallerResolver.GUEST_HEADER, required = false) String guest) {
        return ApiResponse.ok(guests.claim(c.requireUser(), guest));
    }
}

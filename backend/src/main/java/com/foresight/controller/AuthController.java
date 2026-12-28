package com.foresight.controller;

import com.foresight.dto.*;
import com.foresight.security.*;
import com.foresight.service.*;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final AuthService auth;
    public AuthController(AuthService auth) { this.auth = auth; }

    @PostMapping("/register")
    public ApiResponse<Responses.Auth> register(@Valid @RequestBody Requests.Register req,
            @RequestHeader(value = CallerResolver.GUEST_HEADER, required = false) String guest) {
        return ApiResponse.ok(auth.register(req, guest));
    }

    @PostMapping("/login")
    public ApiResponse<Responses.Auth> login(@Valid @RequestBody Requests.Login req,
            @RequestHeader(value = CallerResolver.GUEST_HEADER, required = false) String guest) {
        return ApiResponse.ok(auth.login(req, guest));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(Caller c) { c.requireUser(); return ApiResponse.ok(); }
}

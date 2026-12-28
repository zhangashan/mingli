package com.foresight.controller;

import com.foresight.dto.*;
import com.foresight.security.*;
import com.foresight.service.*;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/v1/users/me")
public class UserController {
    private final UserService users;
    public UserController(UserService users) { this.users = users; }

    @GetMapping
    public ApiResponse<Responses.Me> me(Caller c) { return ApiResponse.ok(users.me(c.requireUser())); }

    @PutMapping
    public ApiResponse<Responses.Me> update(Caller c, @Valid @RequestBody Requests.UpdateMe req) { return ApiResponse.ok(users.update(c.requireUser(), req)); }

    @PutMapping("/password")
    public ApiResponse<Void> password(Caller c, @Valid @RequestBody Requests.ChangePassword req) {
        users.changePassword(c.requireUser(), req);
        return ApiResponse.ok();
    }
}

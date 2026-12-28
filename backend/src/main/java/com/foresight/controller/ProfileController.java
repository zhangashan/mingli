package com.foresight.controller;

import com.foresight.dto.*;
import com.foresight.security.*;
import com.foresight.service.*;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/v1/profiles")
public class ProfileController {
    private final ProfileService profiles;
    public ProfileController(ProfileService profiles) { this.profiles = profiles; }

    @GetMapping
    public ApiResponse<PageResult<Responses.Profile>> list(Caller c, @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(profiles.list(c, keyword, page, size));
    }

    @PostMapping
    public ApiResponse<Responses.Profile> create(Caller c, @Valid @RequestBody Requests.ProfileUpsert req) { return ApiResponse.ok(profiles.create(c, req)); }

    @GetMapping("/{id}")
    public ApiResponse<Responses.ProfileDetail> get(Caller c, @PathVariable Long id) { return ApiResponse.ok(profiles.get(c, id)); }

    @PutMapping("/{id}")
    public ApiResponse<Responses.Profile> update(Caller c, @PathVariable Long id, @Valid @RequestBody Requests.ProfileUpsert req) {
        return ApiResponse.ok(profiles.update(c, id, req));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(Caller c, @PathVariable Long id) { profiles.delete(c, id); return ApiResponse.ok(); }

    @PutMapping("/{id}/default")
    public ApiResponse<Responses.Profile> setDefault(Caller c, @PathVariable Long id) { return ApiResponse.ok(profiles.setDefault(c, id)); }
}

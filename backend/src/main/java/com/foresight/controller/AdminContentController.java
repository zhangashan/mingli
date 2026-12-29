package com.foresight.controller;

import com.foresight.admin.AdminAuth;
import com.foresight.admin.ContentSwitchService;
import com.foresight.dto.ApiResponse;
import com.foresight.entity.User;
import com.foresight.security.Caller;
import com.foresight.security.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** 内容显示控制，仅管理员可用。 */
@RestController
@RequestMapping("/api/v1/admin/content-switches")
public class AdminContentController {
    private final AdminAuth auth;
    private final ContentSwitchService content;

    public AdminContentController(AdminAuth auth, ContentSwitchService content) { this.auth = auth; this.content = content; }

    @GetMapping
    public ApiResponse<List<ContentSwitchService.ContentSwitch>> list(Caller c, HttpServletRequest req) {
        auth.requireAdmin(c, req);
        return ApiResponse.ok(content.list());
    }

    @PutMapping("/{key}")
    public ApiResponse<ContentSwitchService.ContentSwitch> update(Caller c, HttpServletRequest req, @PathVariable String key,
            @RequestBody(required = false) ContentSwitchService.ContentUpdate body) {
        User a = auth.requireAdmin(c, req);
        return ApiResponse.ok(content.update(a, key, body, ClientIpResolver.resolve(req)));
    }
}

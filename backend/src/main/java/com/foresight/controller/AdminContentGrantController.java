package com.foresight.controller;

import com.foresight.admin.AdminAuth;
import com.foresight.admin.ContentGrantService;
import com.foresight.dto.ApiResponse;
import com.foresight.dto.PageResult;
import com.foresight.entity.User;
import com.foresight.security.Caller;
import com.foresight.security.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

/** 按用户开放内容类别，仅管理员可用。 */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminContentGrantController {
    private final AdminAuth auth;
    private final ContentGrantService grants;

    public AdminContentGrantController(AdminAuth auth, ContentGrantService grants) { this.auth = auth; this.grants = grants; }

    @GetMapping("/users/{id}/content-grants")
    public ApiResponse<ContentGrantService.UserGrants> get(Caller c, HttpServletRequest req, @PathVariable long id) {
        auth.requireAdmin(c, req);
        return ApiResponse.ok(grants.get(id));
    }

    @PutMapping("/users/{id}/content-grants")
    public ApiResponse<ContentGrantService.UserGrants> update(Caller c, HttpServletRequest req, @PathVariable long id,
            @RequestBody(required = false) ContentGrantService.GrantUpdate body) {
        User a = auth.requireAdmin(c, req);
        return ApiResponse.ok(grants.update(a, id, body, ClientIpResolver.resolve(req)));
    }

    @GetMapping("/content-grants")
    public ApiResponse<PageResult<ContentGrantService.GrantUser>> list(Caller c, HttpServletRequest req,
            @RequestParam(required = false) String category, @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        auth.requireAdmin(c, req);
        return ApiResponse.ok(grants.listByCategory(category, page, size));
    }
}

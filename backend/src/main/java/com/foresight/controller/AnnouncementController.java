package com.foresight.controller;

import com.foresight.admin.AdminAuth;
import com.foresight.admin.AdminPages;
import com.foresight.admin.AnnouncementService;
import com.foresight.dto.ApiResponse;
import com.foresight.dto.PageResult;
import com.foresight.entity.User;
import com.foresight.security.Caller;
import com.foresight.security.ClientIpResolver;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

/** 网站公告：管理端要求 ADMIN；公开接口无需登录，只返回生效中的公告。 */
@RestController
public class AnnouncementController {
    private final AdminAuth auth;
    private final AnnouncementService svc;

    public AnnouncementController(AdminAuth auth, AnnouncementService svc) { this.auth = auth; this.svc = svc; }

    @GetMapping("/api/v1/admin/announcements")
    public ApiResponse<AdminPages.Page<AnnouncementService.AdminAnnouncement>> list(Caller c, HttpServletRequest req,
            @RequestParam(required = false) String status, @RequestParam(required = false) String type,
            @RequestParam(required = false) String keyword, @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        auth.requireAdmin(c, req);
        return ApiResponse.ok(svc.list(status, type, keyword, page, size));
    }

    @PostMapping("/api/v1/admin/announcements")
    public ApiResponse<AnnouncementService.AdminAnnouncement> create(Caller c, HttpServletRequest req,
            @RequestBody(required = false) AnnouncementService.Upsert body) {
        User a = auth.requireAdmin(c, req);
        return ApiResponse.ok(svc.create(a, body, ClientIpResolver.resolve(req)));
    }

    @PutMapping("/api/v1/admin/announcements/{id}")
    public ApiResponse<AnnouncementService.AdminAnnouncement> update(Caller c, HttpServletRequest req, @PathVariable Long id,
            @RequestBody(required = false) AnnouncementService.Upsert body) {
        User a = auth.requireAdmin(c, req);
        return ApiResponse.ok(svc.update(a, id, body, ClientIpResolver.resolve(req)));
    }

    @PostMapping("/api/v1/admin/announcements/{id}/publish")
    public ApiResponse<AnnouncementService.AdminAnnouncement> publish(Caller c, HttpServletRequest req, @PathVariable Long id) {
        User a = auth.requireAdmin(c, req);
        return ApiResponse.ok(svc.publish(a, id, ClientIpResolver.resolve(req)));
    }

    @PostMapping("/api/v1/admin/announcements/{id}/offline")
    public ApiResponse<AnnouncementService.AdminAnnouncement> offline(Caller c, HttpServletRequest req, @PathVariable Long id) {
        User a = auth.requireAdmin(c, req);
        return ApiResponse.ok(svc.offline(a, id, ClientIpResolver.resolve(req)));
    }

    @DeleteMapping("/api/v1/admin/announcements/{id}")
    public ApiResponse<Void> delete(Caller c, HttpServletRequest req, @PathVariable Long id) {
        User a = auth.requireAdmin(c, req);
        svc.delete(a, id, ClientIpResolver.resolve(req));
        return ApiResponse.ok();
    }

    @GetMapping("/api/v1/announcements")
    public ApiResponse<PageResult<AnnouncementService.PublicAnnouncement>> publicList(
            @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String type) {
        return ApiResponse.ok(svc.publicList(page, size, type));
    }

    @GetMapping("/api/v1/announcements/{id}")
    public ApiResponse<AnnouncementService.PublicAnnouncement> publicGet(@PathVariable Long id) {
        return ApiResponse.ok(svc.publicGet(id));
    }
}

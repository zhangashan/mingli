package com.foresight.controller;

import com.foresight.admin.ContentSwitchService;
import com.foresight.dto.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 当前访问者的内容可见性。不要求登录；登录态无效时按匿名处理。 */
@RestController
@RequestMapping("/api/v1/user")
public class ContentVisibilityController {
    private final ContentSwitchService content;

    public ContentVisibilityController(ContentSwitchService content) { this.content = content; }

    @GetMapping("/content-visibility")
    public ApiResponse<ContentSwitchService.Visibility> visibility(HttpServletRequest req) {
        return ApiResponse.ok(content.visibility(content.optionalUser(req)));
    }
}

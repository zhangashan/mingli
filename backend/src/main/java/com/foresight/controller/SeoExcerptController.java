package com.foresight.controller;

import com.foresight.admin.ContentSwitchService;
import com.foresight.dto.ApiResponse;
import com.foresight.exception.ApiException;
import com.foresight.security.OptionalLogin;
import com.foresight.service.SeoExcerptService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 按当前登录用户下发古籍导读页的带类别摘录。匿名及登录失效时返回空列表。 */
@RestController
@RequestMapping("/api/v1/site")
@OptionalLogin
public class SeoExcerptController {
    private final ContentSwitchService content;
    private final SeoExcerptService excerpts;

    public SeoExcerptController(ContentSwitchService content, SeoExcerptService excerpts) {
        this.content = content;
        this.excerpts = excerpts;
    }

    @GetMapping("/seo-excerpts")
    public ApiResponse<SeoExcerptService.Result> excerpts(HttpServletRequest req, HttpServletResponse res) {
        res.setHeader(HttpHeaders.CACHE_CONTROL, "private, no-store");
        res.addHeader(HttpHeaders.VARY, HttpHeaders.AUTHORIZATION);
        String[] values = req.getParameterValues("page");
        if (values == null || values.length != 1) throw ApiException.invalid("page", "请提供一个 page 参数");
        String page = SeoExcerptService.normalizePage(values[0]);
        return ApiResponse.ok(excerpts.visible(page, content.optionalUser(req)));
    }
}

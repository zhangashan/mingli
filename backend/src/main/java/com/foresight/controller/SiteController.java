package com.foresight.controller;

import com.foresight.dto.ApiResponse;
import com.foresight.service.SiteConfigService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 公开只读站点配置，无需登录。 */
@RestController
@RequestMapping("/api/v1/site")
public class SiteController {
    private final SiteConfigService site;
    public SiteController(SiteConfigService site) { this.site = site; }

    @GetMapping("/public-config")
    public ApiResponse<SiteConfigService.SiteConfigView> publicConfig() { return ApiResponse.ok(site.view()); }
}

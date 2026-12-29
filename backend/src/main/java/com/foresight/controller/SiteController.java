package com.foresight.controller;

import com.foresight.admin.ContactQrService;
import com.foresight.admin.ModuleSwitchService;
import com.foresight.dto.ApiResponse;
import com.foresight.service.SiteConfigService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** 公开只读站点配置，无需登录。 */
@RestController
@RequestMapping("/api/v1/site")
public class SiteController {
    private final SiteConfigService site;
    private final ModuleSwitchService modules;
    private final ContactQrService qr;

    public SiteController(SiteConfigService site, ModuleSwitchService modules, ContactQrService qr) {
        this.site = site; this.modules = modules; this.qr = qr;
    }

    /** 在原有站点配置字段之外增加 modules（六个板块开关）与 contactQrUrl（未上传时为 null）。 */
    public record PublicConfig(boolean announcementEnabled, String announcementText, boolean maintenanceMode,
                               String maintenanceMessage, boolean registrationEnabled,
                               Map<String, Boolean> modules, String contactQrUrl) {}

    @GetMapping("/public-config")
    public ApiResponse<PublicConfig> publicConfig() {
        SiteConfigService.SiteConfigView v = site.view();
        return ApiResponse.ok(new PublicConfig(v.announcementEnabled(), v.announcementText(), v.maintenanceMode(),
                v.maintenanceMessage(), v.registrationEnabled(), modules.publicModules(), qr.contactQrUrl()));
    }
}

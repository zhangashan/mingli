package com.foresight.controller;

import com.foresight.admin.ContactQrService;
import com.foresight.admin.ContentSwitchService;
import com.foresight.admin.ModuleSwitchService;
import com.foresight.dto.ApiResponse;
import com.foresight.service.SiteConfigService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** 公开只读站点配置，无需登录。 */
@RestController
@RequestMapping("/api/v1/site")
public class SiteController {
    private final SiteConfigService site;
    private final ModuleSwitchService modules;
    private final ContactQrService qr;
    private final com.foresight.admin.AnnouncementService announcements;
    private final ContentSwitchService content;

    public SiteController(SiteConfigService site, ModuleSwitchService modules, ContactQrService qr,
                          com.foresight.admin.AnnouncementService announcements, ContentSwitchService content) {
        this.site = site; this.modules = modules; this.qr = qr; this.announcements = announcements; this.content = content;
    }

    /** 在原有站点配置字段之外增加 modules（六个板块开关）与 contactQrUrl（未上传时为 null）。 */
    public record PublicConfig(boolean announcementEnabled, String announcementText, boolean maintenanceMode,
                               String maintenanceMessage, boolean registrationEnabled,
                               Map<String, Boolean> modules, String contactQrUrl,
                               com.foresight.admin.AnnouncementService.Summary announcements,
                               List<String> hiddenContentCategories) {}

    // hiddenContentCategories 为后台「内容显示控制」中当前隐藏的类别键；古籍导读静态页在浏览器中据此过滤「旧说摘录」。

    // announcementEnabled / announcementText 为旧的单条公告字段，继续返回 site_configs 中的旧值（兼容一个版本）；
    // announcements 为生效中多条公告的摘要（activeCount 与最新 3 条的 id、title、type、pinned、publishedAt）。

    @GetMapping("/public-config")
    public ApiResponse<PublicConfig> publicConfig() {
        SiteConfigService.SiteConfigView v = site.view();
        return ApiResponse.ok(new PublicConfig(v.announcementEnabled(), v.announcementText(), v.maintenanceMode(),
                v.maintenanceMessage(), v.registrationEnabled(), modules.publicModules(), qr.contactQrUrl(), announcements.summary(), content.hiddenCategories()));
    }
}

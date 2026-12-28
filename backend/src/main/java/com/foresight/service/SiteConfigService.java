package com.foresight.service;

import com.foresight.domain.Times;
import com.foresight.entity.SiteConfig;
import com.foresight.repository.SiteConfigRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

/** 站点配置（公告、维护模式、注册开关），存于 site_configs 表。 */
@Service
public class SiteConfigService {
    public static final String ANNOUNCEMENT_ENABLED = "announcement_enabled";
    public static final String ANNOUNCEMENT_TEXT = "announcement_text";
    public static final String MAINTENANCE_MODE = "maintenance_mode";
    public static final String MAINTENANCE_MESSAGE = "maintenance_message";
    public static final String REGISTRATION_ENABLED = "registration_enabled";

    private static final Map<String, String> DEFAULTS = new LinkedHashMap<>();
    static {
        DEFAULTS.put(ANNOUNCEMENT_ENABLED, "false");
        DEFAULTS.put(ANNOUNCEMENT_TEXT, "");
        DEFAULTS.put(MAINTENANCE_MODE, "false");
        DEFAULTS.put(MAINTENANCE_MESSAGE, "系统正在维护中，请稍后再试。");
        DEFAULTS.put(REGISTRATION_ENABLED, "true");
    }

    private final SiteConfigRepository repo;

    public SiteConfigService(SiteConfigRepository repo) { this.repo = repo; }

    public record SiteConfigView(boolean announcementEnabled, String announcementText, boolean maintenanceMode,
                                 String maintenanceMessage, boolean registrationEnabled) {}

    /** 更新请求：字段为 null 表示不修改。 */
    public record SiteConfigUpdate(Boolean announcementEnabled, String announcementText, Boolean maintenanceMode,
                                   String maintenanceMessage, Boolean registrationEnabled) {}

    @Transactional(readOnly = true)
    public String get(String key) {
        return repo.findById(key).map(SiteConfig::getValue).filter(v -> v != null).orElse(DEFAULTS.get(key));
    }

    private boolean flag(String key) { return "true".equalsIgnoreCase(get(key).trim()); }

    @Transactional(readOnly = true)
    public boolean registrationEnabled() { return flag(REGISTRATION_ENABLED); }

    @Transactional(readOnly = true)
    public SiteConfigView view() {
        return new SiteConfigView(flag(ANNOUNCEMENT_ENABLED), get(ANNOUNCEMENT_TEXT), flag(MAINTENANCE_MODE),
                get(MAINTENANCE_MESSAGE), flag(REGISTRATION_ENABLED));
    }

    @Transactional
    public SiteConfigView update(SiteConfigUpdate u) {
        if (u.announcementEnabled() != null) put(ANNOUNCEMENT_ENABLED, u.announcementEnabled().toString());
        if (u.announcementText() != null) put(ANNOUNCEMENT_TEXT, u.announcementText());
        if (u.maintenanceMode() != null) put(MAINTENANCE_MODE, u.maintenanceMode().toString());
        if (u.maintenanceMessage() != null) put(MAINTENANCE_MESSAGE, u.maintenanceMessage());
        if (u.registrationEnabled() != null) put(REGISTRATION_ENABLED, u.registrationEnabled().toString());
        return view();
    }

    private void put(String key, String value) {
        SiteConfig c = repo.findById(key).orElseGet(() -> new SiteConfig(key, null, null));
        c.setValue(value);
        c.setUpdatedAt(Times.now());
        repo.save(c);
    }
}

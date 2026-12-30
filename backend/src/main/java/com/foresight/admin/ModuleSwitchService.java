package com.foresight.admin;

import com.foresight.domain.Times;
import com.foresight.entity.SiteConfig;
import com.foresight.entity.User;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.repository.SiteConfigRepository;
import com.foresight.service.AdminService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** 七个板块的独立开关，存放在 site_configs（module_enabled_<KEY> 及更新人 module_updated_by_<KEY>）。 */
@Service
public class ModuleSwitchService {
    public enum Module {
        BAZI("八字排盘"), MEIHUA("梅花易数"), QIONGTONG("穷通调候"), LIUYAO("六爻纳甲"), XIAOLIUREN("小六壬起课"), SANMING("《三命通会》"), ZIWEI("紫微斗数");
        public final String label;
        Module(String label) { this.label = label; }
    }

    public record ModuleSwitch(String key, String name, boolean enabled, String updatedAt, String updatedBy) {}
    public record ModuleUpdate(Boolean enabled) {}

    private final SiteConfigRepository repo;
    private final AdminService admin;

    public ModuleSwitchService(SiteConfigRepository repo, AdminService admin) { this.repo = repo; this.admin = admin; }

    public static Module parse(String key) {
        if (key != null) for (Module m : Module.values()) if (m.name().equals(key.trim().toUpperCase(Locale.ROOT))) return m;
        throw new ApiException(ErrorCode.NOT_FOUND, "板块不存在");
    }

    private Optional<SiteConfig> cfg(String key) { return repo.findById(key); }

    @Transactional(readOnly = true)
    public boolean enabled(Module m) {
        return cfg("module_enabled_" + m.name()).map(SiteConfig::getValue).map(v -> !"false".equalsIgnoreCase(v.trim())).orElse(true);
    }

    /** 板块关闭时抛出 403 / 40306。 */
    public void require(Module m) {
        if (!enabled(m)) throw new ApiException(ErrorCode.MODULE_DISABLED, "「" + m.label + "」暂未开放");
    }

    public void requireAll(Collection<Module> ms) { for (Module m : ms) require(m); }

    private ModuleSwitch view(Module m) {
        Optional<SiteConfig> flag = cfg("module_enabled_" + m.name());
        boolean on = flag.map(SiteConfig::getValue).map(v -> !"false".equalsIgnoreCase(v.trim())).orElse(true);
        String by = cfg("module_updated_by_" + m.name()).map(SiteConfig::getValue).filter(v -> v != null && !v.isBlank()).orElse(null);
        String at = by == null ? null : flag.map(SiteConfig::getUpdatedAt).map(Times::format).orElse(null);
        return new ModuleSwitch(m.name(), m.label, on, at, by);
    }

    @Transactional(readOnly = true)
    public List<ModuleSwitch> list() {
        List<ModuleSwitch> out = new ArrayList<>();
        for (Module m : Module.values()) out.add(view(m));
        return out;
    }

    @Transactional(readOnly = true)
    public Map<String, Boolean> publicModules() {
        Map<String, Boolean> out = new LinkedHashMap<>();
        for (Module m : Module.values()) out.put(m.name(), enabled(m));
        return out;
    }

    @Transactional
    public ModuleSwitch update(User adminUser, String key, ModuleUpdate body, String ip) {
        Module m = parse(key);
        if (body == null || body.enabled() == null) throw ApiException.invalid("enabled", "请提供 enabled");
        put("module_enabled_" + m.name(), body.enabled().toString());
        put("module_updated_by_" + m.name(), adminUser.getUsername());
        admin.audit(adminUser.getId(), "UPDATE_MODULE", "MODULE", m.name(), ip, "enabled=" + body.enabled());
        return view(m);
    }

    private void put(String key, String value) {
        SiteConfig c = repo.findById(key).orElseGet(() -> new SiteConfig(key, null, null));
        c.setValue(value);
        c.setUpdatedAt(Times.now());
        repo.save(c);
    }
}

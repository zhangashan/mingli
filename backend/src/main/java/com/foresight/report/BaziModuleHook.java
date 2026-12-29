package com.foresight.report;

import com.foresight.admin.ModuleSwitchService;
import com.foresight.admin.ModuleSwitchService.Module;
import org.springframework.stereotype.Component;

/**
 * 深度报告的板块开关。全部接口在计算和扣次之前检查 BAZI；
 * 请求附加《三命通会》时与普通测算一致，还要求 SANMING 开启。
 */
@Component
public class BaziModuleHook {
    public static final String MODULE = "BAZI";
    private final ModuleSwitchService modules;

    public BaziModuleHook(ModuleSwitchService modules) { this.modules = modules; }

    public void require(Boolean includeSanming) {
        modules.require(Module.BAZI);
        if (Boolean.TRUE.equals(includeSanming)) modules.require(Module.SANMING);
    }
}

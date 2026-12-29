package com.foresight.report;

import org.springframework.stereotype.Component;

/**
 * 八字板块开关（BAZI）的接入点。深度报告的全部接口在计算和扣次之前都会调用 {@link #require()}。
 * 当前分支尚无板块开关，这里不做拦截。
 */
@Component
public class BaziModuleHook {
    public static final String MODULE = "BAZI";

    public void require() {
        // TODO(modules): 与板块开关分支合并后，在此注入模块开关服务并调用 modules.require(MODULE)。
    }
}

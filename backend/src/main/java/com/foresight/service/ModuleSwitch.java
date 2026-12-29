package com.foresight.service;

import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import org.springframework.stereotype.Component;

/** 板块开关的预留调用点。板块开关尚未实现，目前一律放行。 */
@Component
public class ModuleSwitch {
    public static final String BAZI = "BAZI";

    public void require(String module) {
        if (!enabled(module)) throw new ApiException(ErrorCode.UNSUPPORTED_TOPIC, "该板块暂未开放");
    }

    /** TODO 接入全站板块开关后，在此返回 module 对应板块是否开放。 */
    public boolean enabled(String module) {
        return true;
    }
}

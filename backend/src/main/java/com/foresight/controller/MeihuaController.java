package com.foresight.controller;

import com.foresight.dto.ApiResponse;
import com.foresight.dto.Meihua.DivineRequest;
import com.foresight.dto.Meihua.DivineResult;
import com.foresight.engine.meihua.MeihuaEngine;
import com.foresight.security.Caller;
import com.foresight.security.ReadOnlyCaller;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/** Stateless 梅花易数 divination, open to guests and signed-in users alike. */
@RestController
@RequestMapping("/api/v1/meihua")
public class MeihuaController {
    private final MeihuaEngine engine;
    public MeihuaController(MeihuaEngine engine) { this.engine = engine; }

    /** caller 仅用于校验携带的游客或登录凭证；结果不落库。 */
    @PostMapping("/divine")
    public ApiResponse<DivineResult> divine(@ReadOnlyCaller Caller caller, @Valid @RequestBody DivineRequest req) {
        return ApiResponse.ok(engine.divine(req));
    }
}

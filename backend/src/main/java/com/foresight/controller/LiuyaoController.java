package com.foresight.controller;

import com.foresight.dto.ApiResponse;
import com.foresight.dto.Liuyao.DivineRequest;
import com.foresight.dto.Liuyao.DivineResult;
import com.foresight.engine.liuyao.LiuyaoEngine;
import com.foresight.security.Caller;
import com.foresight.security.ReadOnlyCaller;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/** Stateless 六爻 divination, open to guests and signed-in users alike. */
@RestController
@RequestMapping("/api/v1/liuyao")
public class LiuyaoController {
    private final LiuyaoEngine engine;
    public LiuyaoController(LiuyaoEngine engine) { this.engine = engine; }

    /** caller 仅用于校验携带的游客或登录凭证；结果不落库。 */
    @PostMapping("/divine")
    public ApiResponse<DivineResult> divine(@ReadOnlyCaller Caller caller, @Valid @RequestBody DivineRequest req) {
        return ApiResponse.ok(engine.divine(req));
    }
}

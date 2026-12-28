package com.foresight.controller;

import com.foresight.dto.ApiResponse;
import com.foresight.dto.XiaoLiuRen.*;
import com.foresight.engine.xiaoliuren.XiaoLiuRenEngine;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/** Stateless 小六壬 divination, open to guests and signed-in users alike. */
@RestController
@RequestMapping("/api/v1/xiaoliuren")
public class XiaoLiuRenController {
    private final XiaoLiuRenEngine engine;

    public XiaoLiuRenController(XiaoLiuRenEngine engine) { this.engine = engine; }

    @GetMapping("/meta")
    public ApiResponse<Meta> meta() { return ApiResponse.ok(engine.meta()); }

    @GetMapping("/strokes")
    public ApiResponse<Strokes> strokes(@RequestParam String text) { return ApiResponse.ok(engine.strokes(text)); }

    @PostMapping("/divine")
    public ApiResponse<DivineResult> divine(@Valid @RequestBody DivineRequest req) { return ApiResponse.ok(engine.divine(req)); }
}

package com.foresight.controller;

import com.foresight.dto.ApiResponse;
import com.foresight.dto.Cezi;
import com.foresight.dto.Meihua.DivineRequest;
import com.foresight.dto.Meihua.DivineResult;
import com.foresight.engine.meihua.CeziEngine;
import com.foresight.engine.meihua.MeihuaEngine;
import com.foresight.security.Caller;
import com.foresight.security.ReadOnlyCaller;
import com.foresight.quota.ReadingGate;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/** Stateless 梅花易数 divination, open to guests and signed-in users alike. */
@RestController
@RequestMapping("/api/v1/meihua")
public class MeihuaController {
    private final MeihuaEngine engine;
    private final CeziEngine cezi;
    private final ReadingGate gate;
    public MeihuaController(MeihuaEngine engine, CeziEngine cezi, ReadingGate gate) { this.engine = engine; this.cezi = cezi; this.gate = gate; }

    /** caller 决定扣减谁的次数；结果不落库。 */
    @PostMapping("/divine")
    public ApiResponse<DivineResult> divine(@ReadOnlyCaller Caller caller, @Valid @RequestBody DivineRequest req,
            HttpServletRequest hr, HttpServletResponse hs) {
        return ApiResponse.ok(gate.divine(caller, hr, hs, "meihua", () -> engine.divine(req)));
    }

    /** 测字可选项，属 MEIHUA 板块。 */
    @GetMapping("/cezi/meta")
    public ApiResponse<Cezi.Meta> ceziMeta() { return ApiResponse.ok(cezi.meta()); }

    /** 测字，属 MEIHUA 板块，与起卦一样扣 1 次；同一组字切换专题凭 X-Reading-Pass 免扣。 */
    @PostMapping("/cezi")
    public ApiResponse<Cezi.Result> cezi(@ReadOnlyCaller Caller caller, @Valid @RequestBody Cezi.Request req,
            HttpServletRequest hr, HttpServletResponse hs) {
        return ApiResponse.ok(gate.divineWithPass(caller, hr, hs, "meihua", () -> cezi.divine(req), CeziEngine::fingerprint));
    }
}

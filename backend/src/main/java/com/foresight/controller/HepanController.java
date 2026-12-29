package com.foresight.controller;

import com.foresight.dto.ApiResponse;
import com.foresight.dto.Hepan;
import com.foresight.quota.ReadingGate;
import com.foresight.security.Caller;
import com.foresight.service.HepanService;
import com.foresight.service.ModuleSwitch;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class HepanController {
    private final HepanService hepan;
    private final ReadingGate gate;
    private final ModuleSwitch modules;

    public HepanController(HepanService hepan, ReadingGate gate, ModuleSwitch modules) {
        this.hepan = hepan; this.gate = gate; this.modules = modules;
    }

    @PostMapping("/readings/hepan")
    public ApiResponse<Hepan.Result> compare(Caller c, @Valid @RequestBody Hepan.Request req,
                                             HttpServletRequest hr, HttpServletResponse hs) {
        // BAZI 板块开关调用点：先于扣次检查
        modules.require(ModuleSwitch.BAZI);
        return ApiResponse.ok(gate.hepan(c, hr, hs, () -> hepan.compare(c, req), r -> r.partyA().chart(), r -> r.partyB().chart()));
    }
}

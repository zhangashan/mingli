package com.foresight.controller;

import com.foresight.dto.ApiResponse;
import com.foresight.dto.Meihua.DivineRequest;
import com.foresight.dto.Meihua.DivineResult;
import com.foresight.engine.meihua.MeihuaEngine;
import com.foresight.security.Caller;
import com.foresight.security.ReadOnlyCaller;
import com.foresight.quota.ReadingGate;
import com.foresight.admin.ModuleSwitchService;
import com.foresight.admin.ReadingEvents;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/** Stateless 梅花易数 divination, open to guests and signed-in users alike. */
@RestController
@RequestMapping("/api/v1/meihua")
public class MeihuaController {
    private final MeihuaEngine engine;
    private final ReadingGate gate;
    private ModuleSwitchService modules;
    private ReadingEvents events;
    private final com.foresight.retention.HistoryService history;
    public MeihuaController(MeihuaEngine engine, ReadingGate gate, com.foresight.retention.HistoryService history) { this.engine = engine; this.gate = gate; this.history = history; }
    @org.springframework.beans.factory.annotation.Autowired
    void extras(ModuleSwitchService modules, ReadingEvents events) { this.modules = modules; this.events = events; }

    /** caller 决定扣减谁的次数；结果不落库。 */
    @PostMapping("/divine")
    public ApiResponse<DivineResult> divine(@ReadOnlyCaller Caller caller, @Valid @RequestBody DivineRequest req,
            HttpServletRequest hr, HttpServletResponse hs) {
        modules.require(ModuleSwitchService.Module.MEIHUA);
        var out = gate.divine(caller, hr, hs, "meihua", () -> engine.divine(req));
        events.record(caller, java.util.List.of("MEIHUA"));
        history.recordMeihua(caller, req, out);
        return ApiResponse.ok(out);
    }
}

package com.foresight.controller;

import com.foresight.dto.ApiResponse;
import com.foresight.dto.Liuyao.DivineRequest;
import com.foresight.dto.Liuyao.DivineResult;
import com.foresight.engine.liuyao.LiuyaoEngine;
import com.foresight.security.Caller;
import com.foresight.security.ReadOnlyCaller;
import com.foresight.quota.ReadingGate;
import com.foresight.admin.ModuleSwitchService;
import com.foresight.admin.ReadingEvents;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/** Stateless 六爻 divination, open to guests and signed-in users alike. */
@RestController
@RequestMapping("/api/v1/liuyao")
public class LiuyaoController {
    private final LiuyaoEngine engine;
    private final ReadingGate gate;
    private ModuleSwitchService modules;
    private ReadingEvents events;
    private final com.foresight.retention.HistoryService history;
    public LiuyaoController(LiuyaoEngine engine, ReadingGate gate, com.foresight.retention.HistoryService history) { this.engine = engine; this.gate = gate; this.history = history; }
    @org.springframework.beans.factory.annotation.Autowired
    void extras(ModuleSwitchService modules, ReadingEvents events, com.foresight.admin.ContentSwitchService content) { this.modules = modules; this.events = events; this.content = content; }
    private com.foresight.admin.ContentSwitchService content;

    /** caller 决定扣减谁的次数；结果不落库。 */
    @PostMapping("/divine")
    public ApiResponse<DivineResult> divine(@ReadOnlyCaller Caller caller, @Valid @RequestBody DivineRequest req,
            HttpServletRequest hr, HttpServletResponse hs) {
        modules.require(ModuleSwitchService.Module.LIUYAO);
        var out = gate.divine(caller, hr, hs, "liuyao", () -> content.apply(caller, engine.divine(req)));
        events.record(caller, java.util.List.of("LIUYAO"));
        history.recordLiuyao(caller, req, out);
        return ApiResponse.ok(out);
    }
}

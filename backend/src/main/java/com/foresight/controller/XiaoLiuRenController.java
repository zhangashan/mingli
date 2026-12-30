package com.foresight.controller;

import com.foresight.dto.ApiResponse;
import com.foresight.dto.XiaoLiuRen.*;
import com.foresight.engine.xiaoliuren.XiaoLiuRenEngine;
import com.foresight.quota.ReadingGate;
import com.foresight.admin.ModuleSwitchService;
import com.foresight.admin.ReadingEvents;
import com.foresight.security.Caller;
import com.foresight.security.ReadOnlyCaller;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/** Stateless 小六壬 divination, open to guests and signed-in users alike. */
@RestController
@RequestMapping("/api/v1/xiaoliuren")
public class XiaoLiuRenController {
    private final XiaoLiuRenEngine engine;

    private final ReadingGate gate;
    private ModuleSwitchService modules;
    private ReadingEvents events;
    private final com.foresight.retention.HistoryService history;
    public XiaoLiuRenController(XiaoLiuRenEngine engine, ReadingGate gate, com.foresight.retention.HistoryService history) { this.engine = engine; this.gate = gate; this.history = history; }
    @org.springframework.beans.factory.annotation.Autowired
    void extras(ModuleSwitchService modules, ReadingEvents events, com.foresight.admin.ContentSwitchService content) { this.modules = modules; this.events = events; this.content = content; }
    private com.foresight.admin.ContentSwitchService content;

    @GetMapping("/meta")
    public ApiResponse<Meta> meta(@ReadOnlyCaller Caller caller) { modules.require(ModuleSwitchService.Module.XIAOLIUREN); return ApiResponse.ok(content.apply(caller, engine.meta())); }

    @GetMapping("/strokes")
    public ApiResponse<Strokes> strokes(@RequestParam String text) { modules.require(ModuleSwitchService.Module.XIAOLIUREN); return ApiResponse.ok(engine.strokes(text)); }

    @PostMapping("/divine")
    public ApiResponse<DivineResult> divine(@ReadOnlyCaller Caller caller, @Valid @RequestBody DivineRequest req,
            HttpServletRequest hr, HttpServletResponse hs) {
        modules.require(ModuleSwitchService.Module.XIAOLIUREN);
        var filter = content.filter(caller);
        content.requireVisible(filter.hidesXlrTopic(req.topic()));
        var out = gate.divine(caller, hr, hs, "xiaoliuren", () -> filter.apply(engine.divine(req)));
        events.record(caller, java.util.List.of("XIAOLIUREN"));
        history.recordXiaoliuren(caller, req, out);
        return ApiResponse.ok(out);
    }
}

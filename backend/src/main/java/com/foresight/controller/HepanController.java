package com.foresight.controller;

import com.foresight.admin.ModuleSwitchService;
import com.foresight.admin.ReadingEvents;
import com.foresight.dto.ApiResponse;
import com.foresight.dto.Hepan;
import com.foresight.quota.ReadingGate;
import com.foresight.retention.HistoryService;
import com.foresight.security.Caller;
import com.foresight.service.HepanService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class HepanController {
    private final HepanService hepan;
    private final ReadingGate gate;
    private final ModuleSwitchService modules;
    private final ReadingEvents events;
    private final HistoryService history;

    private final com.foresight.admin.ContentSwitchService content;

    public HepanController(com.foresight.admin.ContentSwitchService content, HepanService hepan, ReadingGate gate, ModuleSwitchService modules, ReadingEvents events, HistoryService history) {
        this.content = content;
        this.hepan = hepan; this.gate = gate; this.modules = modules; this.events = events; this.history = history;
    }

    @PostMapping("/readings/hepan")
    public ApiResponse<Hepan.Result> compare(Caller c, @Valid @RequestBody Hepan.Request req,
                                             HttpServletRequest hr, HttpServletResponse hs) {
        // 合盘归 BAZI 板块，先于扣次检查
        modules.require(ModuleSwitchService.Module.BAZI);
        Hepan.Result out = gate.hepan(c, hr, hs, () -> content.apply(c, hepan.compare(c, req)), r -> r.partyA().chart(), r -> r.partyB().chart());
        events.record(c, java.util.List.of("BAZI"));
        // 凭同一组凭证续看时不再重复写入历史
        if (!gate.enabled() || hs.getHeader(ReadingGate.REMAINING_HEADER) != null) history.recordHepan(c, req, out);
        return ApiResponse.ok(out);
    }
}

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
    private final CeziEngine cezi;
    private final ReadingGate gate;
    private ModuleSwitchService modules;
    private ReadingEvents events;
    private final com.foresight.retention.HistoryService history;
    public MeihuaController(MeihuaEngine engine, CeziEngine cezi, ReadingGate gate, com.foresight.retention.HistoryService history) { this.engine = engine; this.cezi = cezi; this.gate = gate; this.history = history; }
    @org.springframework.beans.factory.annotation.Autowired
    void extras(ModuleSwitchService modules, ReadingEvents events, com.foresight.admin.ContentSwitchService content) { this.modules = modules; this.events = events; this.content = content; }
    private com.foresight.admin.ContentSwitchService content;

    /** caller 决定扣减谁的次数；结果不落库。 */
    @PostMapping("/divine")
    public ApiResponse<DivineResult> divine(@ReadOnlyCaller Caller caller, @Valid @RequestBody DivineRequest req,
            HttpServletRequest hr, HttpServletResponse hs) {
        modules.require(ModuleSwitchService.Module.MEIHUA);
        var out = gate.divine(caller, hr, hs, "meihua", () -> content.apply(caller, engine.divine(req)));
        events.record(caller, java.util.List.of("MEIHUA"));
        history.recordMeihua(caller, req, out);
        return ApiResponse.ok(out);
    }

    /** 测字可选项，属 MEIHUA 板块。 */
    @GetMapping("/cezi/meta")
    public ApiResponse<Cezi.Meta> ceziMeta(@ReadOnlyCaller Caller caller) { modules.require(ModuleSwitchService.Module.MEIHUA); return ApiResponse.ok(content.apply(caller, cezi.meta())); }

    /** 测字，属 MEIHUA 板块，与起卦一样扣 1 次；同一组字切换专题凭 X-Reading-Pass 免扣。 */
    @PostMapping("/cezi")
    public ApiResponse<Cezi.Result> cezi(@ReadOnlyCaller Caller caller, @Valid @RequestBody Cezi.Request req,
            HttpServletRequest hr, HttpServletResponse hs) {
        modules.require(ModuleSwitchService.Module.MEIHUA);
        var filter = content.filter(caller);
        content.requireVisible(filter.hidesCeziTopic(req.topic()));
        var out = gate.divineWithPass(caller, hr, hs, "meihua", () -> filter.apply(cezi.divine(req)), CeziEngine::fingerprint);
        events.record(caller, java.util.List.of("MEIHUA"));
        return ApiResponse.ok(out);
    }
}

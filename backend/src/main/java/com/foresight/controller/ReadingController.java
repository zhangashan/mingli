package com.foresight.controller;

import com.foresight.dto.*;
import com.foresight.domain.Topic;
import com.foresight.security.*;
import com.foresight.service.*;
import com.foresight.quota.ReadingGate;
import com.foresight.admin.ModuleSwitchService;
import com.foresight.admin.ReadingEvents;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class ReadingController {
    private final ReadingService readings;
    private final ReadingGate gate;
    private final com.foresight.retention.HistoryService history;
    private final ModuleSwitchService modules;
    private final ReadingEvents events;
    public ReadingController(ReadingService readings, ReadingGate gate, ModuleSwitchService modules, ReadingEvents events, com.foresight.retention.HistoryService history) {
        this.history = history;
        this.readings = readings; this.gate = gate; this.modules = modules; this.events = events;
    }

    /** 与服务层一致：无法识别的专项按原有错误返回，不在这里判断板块。 */
    private static boolean isTiaoHou(String topic) { return "TIAO_HOU".equals(topic); }

    private static void parseTopic(String topic) { if (topic != null && !topic.isBlank()) Topic.parse(topic); }

    /** 穷通调候（topic = TIAO_HOU）归 QIONGTONG 板块，其余专项归 BAZI；includeSanming = true 时还要求 SANMING 开启。 */
    private void checkReading(String topic, Boolean includeSanming) {
        parseTopic(topic);
        modules.require(isTiaoHou(topic) ? ModuleSwitchService.Module.QIONGTONG : ModuleSwitchService.Module.BAZI);
        if (Boolean.TRUE.equals(includeSanming)) modules.require(ModuleSwitchService.Module.SANMING);
    }

    private java.util.List<String> readingModules(java.util.Collection<String> topics, Boolean includeSanming) {
        java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
        for (String t : topics) out.add(isTiaoHou(t) ? "QIONGTONG" : "BAZI");
        if (Boolean.TRUE.equals(includeSanming)) out.add("SANMING");
        return new java.util.ArrayList<>(out);
    }

    @PostMapping("/readings")
    public ApiResponse<Responses.ReadingResult> create(Caller c, @Valid @RequestBody Requests.Reading req,
            HttpServletRequest hr, HttpServletResponse hs) {
        checkReading(req.topic(), req.includeSanming());
        Responses.ReadingResult out = gate.bazi(c, hr, hs, () -> readings.create(c, req), Responses.ReadingResult::chart,
                r -> r.recordId() == null ? "bazi" : "bazi:" + r.recordId());
        events.record(c, readingModules(java.util.List.of(req.topic()), req.includeSanming()));
        history.recordReading(c, req, out, gate.freePass(hs));
        return ApiResponse.ok(out);
    }

    @PostMapping("/readings/sanming")
    public ApiResponse<Sanming> sanming(Caller c, @Valid @RequestBody Requests.SanmingReading req,
            HttpServletRequest hr, HttpServletResponse hs) {
        modules.require(ModuleSwitchService.Module.SANMING);
        // chartId 指向本人已扣次并保存的记录（服务层校验归属），视为同一结果内查看，不再扣次
        Sanming out;
        if (!gate.enabled() || req.chartId() != null) out = readings.sanming(c, req);
        else out = gate.bazi(c, hr, hs, () -> readings.sanming(c, req), r -> readings.sanmingChart(c, req), r -> "sanming");
        events.record(c, java.util.List.of("SANMING"));
        history.recordSanming(c, req, out, gate.freePass(hs));
        return ApiResponse.ok(out);
    }

    @PostMapping("/readings/batch")
    public ApiResponse<Responses.BatchResult> batch(Caller c, @Valid @RequestBody Requests.BatchReading req,
            HttpServletRequest hr, HttpServletResponse hs) {
        java.util.List<String> topics = req.topics() == null ? java.util.List.of() : req.topics();
        topics.forEach(ReadingController::parseTopic);
        boolean anyTiaoHou = topics.stream().anyMatch(ReadingController::isTiaoHou);
        boolean anyOther = topics.isEmpty() || topics.stream().anyMatch(t -> !isTiaoHou(t));
        if (anyOther) modules.require(ModuleSwitchService.Module.BAZI);
        if (anyTiaoHou) modules.require(ModuleSwitchService.Module.QIONGTONG);
        if (Boolean.TRUE.equals(req.includeSanming())) modules.require(ModuleSwitchService.Module.SANMING);
        Responses.BatchResult out = gate.bazi(c, hr, hs, () -> readings.batch(c, req), Responses.BatchResult::chart, r -> "bazi:batch");
        events.record(c, readingModules(topics.isEmpty() ? java.util.List.of("") : topics, req.includeSanming()));
        history.recordBatch(c, req, out, gate.freePass(hs));
        return ApiResponse.ok(out);
    }

    @GetMapping("/readings")
    public ApiResponse<PageResult<Responses.ReadingItem>> list(Caller c,
            @RequestParam(required = false) String topic, @RequestParam(required = false) Long profileId,
            @RequestParam(required = false) Boolean favorite, @RequestParam(required = false) String from,
            @RequestParam(required = false) String to, @RequestParam(required = false) String keyword, @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(readings.list(c, topic, profileId, favorite, from, to, keyword, page, size));
    }

    @GetMapping("/readings/{id}")
    public ApiResponse<Responses.ReadingDetail> get(Caller c, @PathVariable Long id, HttpServletRequest hr, HttpServletResponse hs) {
        Responses.ReadingDetail d = readings.get(c, id);
        gate.grantFor(c, hr, hs, () -> readings.chartFor(d));
        return ApiResponse.ok(d);
    }

    @DeleteMapping("/readings/{id}")
    public ApiResponse<Void> delete(Caller c, @PathVariable Long id) { readings.delete(c, id); return ApiResponse.ok(); }

    @PutMapping("/readings/{id}/favorite")
    public ApiResponse<Responses.Favorite> favorite(Caller c, @PathVariable Long id, @Valid @RequestBody Requests.Favorite req) {
        return ApiResponse.ok(readings.favorite(c, id, req.favorite()));
    }

    @PostMapping("/readings/{id}/share")
    public ApiResponse<Responses.ShareLink> share(Caller c, @PathVariable Long id, @RequestBody(required = false) Requests.Share req) {
        return ApiResponse.ok(readings.share(c, id, req != null && Boolean.TRUE.equals(req.showBirthDate())));
    }

    @DeleteMapping("/readings/{id}/share")
    public ApiResponse<Void> unshare(Caller c, @PathVariable Long id) { readings.unshare(c, id); return ApiResponse.ok(); }

    @GetMapping("/share/{shareToken}")
    public ApiResponse<Responses.Shared> shared(@PathVariable String shareToken) { return ApiResponse.ok(readings.shared(shareToken)); }
}

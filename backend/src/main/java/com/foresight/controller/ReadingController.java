package com.foresight.controller;

import com.foresight.dto.*;
import com.foresight.security.*;
import com.foresight.service.*;
import com.foresight.quota.ReadingGate;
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
    public ReadingController(ReadingService readings, ReadingGate gate, com.foresight.retention.HistoryService history) { this.readings = readings; this.gate = gate; this.history = history; }

    @PostMapping("/readings")
    public ApiResponse<Responses.ReadingResult> create(Caller c, @Valid @RequestBody Requests.Reading req,
            HttpServletRequest hr, HttpServletResponse hs) {
        Responses.ReadingResult out = gate.bazi(c, hr, hs, () -> readings.create(c, req), Responses.ReadingResult::chart,
                r -> r.recordId() == null ? "bazi" : "bazi:" + r.recordId());
        history.recordReading(c, req, out);
        return ApiResponse.ok(out);
    }

    @PostMapping("/readings/sanming")
    public ApiResponse<Sanming> sanming(Caller c, @Valid @RequestBody Requests.SanmingReading req,
            HttpServletRequest hr, HttpServletResponse hs) {
        // chartId 指向本人已扣次并保存的记录（服务层校验归属），视为同一结果内查看，不再扣次
        Sanming out;
        if (!gate.enabled() || req.chartId() != null) out = readings.sanming(c, req);
        else out = gate.bazi(c, hr, hs, () -> readings.sanming(c, req), r -> readings.sanmingChart(c, req), r -> "sanming");
        history.recordSanming(c, req, out);
        return ApiResponse.ok(out);
    }

    @PostMapping("/readings/batch")
    public ApiResponse<Responses.BatchResult> batch(Caller c, @Valid @RequestBody Requests.BatchReading req,
            HttpServletRequest hr, HttpServletResponse hs) {
        Responses.BatchResult out = gate.bazi(c, hr, hs, () -> readings.batch(c, req), Responses.BatchResult::chart, r -> "bazi:batch");
        history.recordBatch(c, req, out);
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

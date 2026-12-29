package com.foresight.controller;

import com.foresight.dto.*;
import com.foresight.security.*;
import com.foresight.service.*;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class ReadingController {
    private final ReadingService readings;
    public ReadingController(ReadingService readings) { this.readings = readings; }

    @PostMapping("/readings")
    public ApiResponse<Responses.ReadingResult> create(Caller c, @Valid @RequestBody Requests.Reading req) { return ApiResponse.ok(readings.create(c, req)); }

    @PostMapping("/readings/sanming")
    public ApiResponse<Sanming> sanming(Caller c, @Valid @RequestBody Requests.SanmingReading req) { return ApiResponse.ok(readings.sanming(c, req)); }

    @PostMapping("/readings/batch")
    public ApiResponse<Responses.BatchResult> batch(Caller c, @Valid @RequestBody Requests.BatchReading req) { return ApiResponse.ok(readings.batch(c, req)); }

    @GetMapping("/readings")
    public ApiResponse<PageResult<Responses.ReadingItem>> list(Caller c,
            @RequestParam(required = false) String topic, @RequestParam(required = false) Long profileId,
            @RequestParam(required = false) Boolean favorite, @RequestParam(required = false) String from,
            @RequestParam(required = false) String to, @RequestParam(required = false) String keyword, @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.ok(readings.list(c, topic, profileId, favorite, from, to, keyword, page, size));
    }

    @GetMapping("/readings/{id}")
    public ApiResponse<Responses.ReadingDetail> get(Caller c, @PathVariable Long id) { return ApiResponse.ok(readings.get(c, id)); }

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

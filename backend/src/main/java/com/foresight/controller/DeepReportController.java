package com.foresight.controller;

import com.foresight.domain.Times;
import com.foresight.dto.ApiResponse;
import com.foresight.dto.DeepReport;
import com.foresight.report.DeepReportService;
import com.foresight.security.Caller;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.format.DateTimeFormatter;

/** 八字深度报告。路径位于 /readings 下，沿用该组接口的 IP 限流。 */
@RestController
@RequestMapping("/api/v1/readings/deep-report")
public class DeepReportController {
    private final DeepReportService service;

    public DeepReportController(DeepReportService service) { this.service = service; }

    @PostMapping("/preview")
    public ApiResponse<DeepReport> preview(Caller c, @Valid @RequestBody DeepReport.Request req, HttpServletRequest hr, HttpServletResponse hs) {
        return ApiResponse.ok(service.preview(c, req, hr, hs));
    }

    @PostMapping("/quote")
    public ApiResponse<DeepReport.Quote> quote(Caller c, @Valid @RequestBody DeepReport.Request req, HttpServletRequest hr) {
        return ApiResponse.ok(service.quote(c, req, hr));
    }

    /** 成功时直接返回 PDF 二进制；失败时仍为统一 JSON 错误。 */
    @PostMapping("/pdf")
    public ResponseEntity<byte[]> pdf(Caller c, @Valid @RequestBody DeepReport.Request req, HttpServletRequest hr, HttpServletResponse hs) {
        byte[] pdf = service.pdf(c, req, hr, hs);
        String file = "zhiwei-bazi-report-" + Times.now().format(DateTimeFormatter.BASIC_ISO_DATE) + ".pdf";
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF).contentLength(pdf.length)
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file + "\"")
                .body(pdf);
    }
}

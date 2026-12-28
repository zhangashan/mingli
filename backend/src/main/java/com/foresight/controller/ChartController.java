package com.foresight.controller;

import com.foresight.dto.*;
import com.foresight.security.*;
import com.foresight.service.*;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class ChartController {
    private final ChartService charts;
    public ChartController(ChartService charts) { this.charts = charts; }

    /** Stateless chart calculation; never writes to the database. /bazi/chart is an alias. */
    @PostMapping({"/charts/calculate", "/bazi/chart"})
    public ApiResponse<Chart> calculate(@ReadOnlyCaller Caller c, @Valid @RequestBody Requests.Calculate req) {
        return ApiResponse.ok(charts.compute(req.birth(), charts.options(c, req.options())).chart());
    }
}

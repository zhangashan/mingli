package com.foresight.controller;

import com.foresight.admin.ContentSwitchService;
import com.foresight.admin.ModuleSwitchService;
import com.foresight.dto.ApiResponse;
import com.foresight.dto.Ziwei.*;
import com.foresight.engine.ziwei.ZiweiRuleEngine;
import com.foresight.security.Caller;
import com.foresight.security.ReadOnlyCaller;
import jakarta.validation.Valid;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.web.bind.annotation.*;

/** 紫微斗数无状态排盘与规则解读接口（支持游客与已登录用户）。 */
@RestController
@RequestMapping("/api/v1/ziwei")
public class ZiweiController {
    private final ZiweiRuleEngine engine;
    private final ContentSwitchService content;
    private final ModuleSwitchService modules;

    public ZiweiController(ZiweiRuleEngine engine, ContentSwitchService content, ModuleSwitchService modules) {
        this.engine = engine;
        this.content = content;
        this.modules = modules;
    }

    private void requireEnabled() {
        modules.require(ModuleSwitchService.Module.ZIWEI);
    }

    @GetMapping("/meta")
    public ApiResponse<Meta> meta() {
        requireEnabled();
        return ApiResponse.ok(engine.meta());
    }

    @PostMapping("/chart")
    public ApiResponse<ChartResult> chart(@ReadOnlyCaller Caller caller, @Valid @RequestBody ChartRequest req) {
        requireEnabled();
        return ApiResponse.ok(engine.chart(req));
    }

    @PostMapping("/reading")
    public ApiResponse<ReadingResult> reading(@ReadOnlyCaller Caller caller, @Valid @RequestBody ReadingRequest req) {
        requireEnabled();
        ReadingResult filtered = content.apply(caller, engine.reading(req));
        return ApiResponse.ok(publicReading(filtered));
    }

    // 先按原始规则 ID 完成内容过滤，再隐藏旧版规则 ID 中包含的来源编号。
    private static final Pattern LEGACY_SOURCE_ID = Pattern.compile(
            "^ZW-(B[0-9]+[A-Z]?)[-_]?M[0-9]+[-_]", Pattern.CASE_INSENSITIVE);
    private static final Pattern OTHER_SOURCE_ID = Pattern.compile(
            "(?<=[-_])(?:B[0-9]+[A-Z]?[-_]?)?M[0-9]{2,}([-_]|$)", Pattern.CASE_INSENSITIVE);

    private static String publicId(String id) {
        Matcher first = LEGACY_SOURCE_ID.matcher(id);
        if (first.find()) {
            id = id.substring(0, 3) + first.group(1) + "-" + id.substring(first.end());
        }
        return OTHER_SOURCE_ID.matcher(id).replaceAll("");
    }

    private static Conclusion publicConclusion(Conclusion c) {
        String id = c.ruleId();
        if (id != null) id = publicId(id);
        return new Conclusion(id, c.title(), c.text(), c.polarity(), c.score(), c.section(),
                c.category(), c.topics(), c.tags(), c.citations(), c.contentCategories());
    }

    private static ReadingResult publicReading(ReadingResult r) {
        if (r == null) return null;
        List<Conclusion> conclusions = r.conclusions() == null ? null
                : r.conclusions().stream().map(ZiweiController::publicConclusion).toList();
        List<Section> sections = r.sections() == null ? null
                : r.sections().stream().map(s -> new Section(s.key(), s.title(),
                    s.conclusions() == null ? null
                            : s.conclusions().stream().map(ZiweiController::publicConclusion).toList())).toList();
        return new ReadingResult(r.chart(), r.summary(), r.matchedCount(), sections, conclusions,
                r.appliedOptions(), r.disclaimer());
    }
}

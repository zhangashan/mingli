package com.foresight.admin;

import com.foresight.dto.ApiResponse;
import com.foresight.security.Caller;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

/** 紫微斗数规则库只读浏览，仅管理员可用。 */
@RestController
@RequestMapping("/api/v1/admin/ziwei/rules")
public class AdminZiweiRuleController {
    private final AdminAuth auth;
    private final ZiweiRuleAdminService rules;

    public AdminZiweiRuleController(AdminAuth auth, ZiweiRuleAdminService rules) { this.auth = auth; this.rules = rules; }

    /**
     * 规则列表：keyword 关键词；category 分类（规则 category 或其中文名）；section 输出分节；star 星曜；palace 宫位；
     * contentCategory 敏感类别（NONE 表示未标注）；source 来源（古籍书名或现代著作匿名编号）；batch 来源批次；
     * sourceType CLASSIC / MODERN；hidden true / false 是否被内容开关隐藏。page 从 0 开始。
     */
    @GetMapping
    public ApiResponse<ZiweiRuleAdminService.RulePage> list(Caller c, HttpServletRequest req,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String module,
            @RequestParam(required = false) String section,
            @RequestParam(required = false) String star,
            @RequestParam(required = false) String palace,
            @RequestParam(required = false) String contentCategory,
            @RequestParam(required = false) String source,
            @RequestParam(required = false) String batch,
            @RequestParam(required = false) String sourceType,
            @RequestParam(required = false) String hidden,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        auth.requireAdmin(c, req);
        String cat = category != null && !category.isBlank() ? category : module;
        return ApiResponse.ok(rules.list(new ZiweiRuleAdminService.Query(keyword, cat, section, star, palace, contentCategory,
                source, batch, sourceType, hidden, page, size)));
    }

    /** 全库统计与筛选项。 */
    @GetMapping("/summary")
    public ApiResponse<ZiweiRuleAdminService.Summary> summary(Caller c, HttpServletRequest req) {
        auth.requireAdmin(c, req);
        return ApiResponse.ok(rules.summary());
    }

    /** 单条规则详情。 */
    @GetMapping("/{id}")
    public ApiResponse<ZiweiRuleAdminService.RuleView> detail(Caller c, HttpServletRequest req, @PathVariable String id) {
        auth.requireAdmin(c, req);
        return ApiResponse.ok(rules.detail(id));
    }
}

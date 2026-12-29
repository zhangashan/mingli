package com.foresight.retention;

import com.fasterxml.jackson.databind.JsonNode;
import com.foresight.dto.ApiResponse;
import com.foresight.entity.User;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.repository.UserRepository;
import com.foresight.security.Caller;
import com.foresight.security.ClientIpResolver;
import com.foresight.security.SecurityAuditLogger;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

/** 后台签到配置，命名与校验方式参考 /admin/quota-config。 */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminCheckinController {
    private final CheckinService checkins;
    private final UserRepository users;

    public AdminCheckinController(CheckinService checkins, UserRepository users) { this.checkins = checkins; this.users = users; }

    private User requireAdmin(Caller c, HttpServletRequest req) {
        User u = users.findById(c.requireUser()).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
        if (u.isDisabled()) throw new ApiException(ErrorCode.ACCOUNT_DISABLED);
        if (!u.isAdmin()) {
            SecurityAuditLogger.log("ADMIN_DENIED", ClientIpResolver.resolve(req), u.getId(), u.getUsername(),
                    req.getRequestURI(), "role=" + u.getRole());
            throw new ApiException(ErrorCode.ADMIN_REQUIRED);
        }
        return u;
    }

    @GetMapping("/checkin-config")
    public ApiResponse<CheckinService.Config> config(Caller c, HttpServletRequest req) {
        requireAdmin(c, req);
        return ApiResponse.ok(checkins.config());
    }

    @PutMapping("/checkin-config")
    public ApiResponse<CheckinService.Config> update(Caller c, HttpServletRequest req, @RequestBody(required = false) JsonNode body) {
        User a = requireAdmin(c, req);
        return ApiResponse.ok(checkins.updateConfig(a.getId(), parseConfig(body), ClientIpResolver.resolve(req)));
    }

    /**
     * checkinReward 只接受整数（JSON 整数，或内容为整数的字符串），范围 0–1000。
     * 直接绑定 Integer 时 Jackson 会把 1.5 截断为 1，因此这里按 JsonNode 原样校验，不影响其他接口的反序列化。
     */
    static CheckinService.ConfigUpdate parseConfig(JsonNode body) {
        if (body == null || body.isNull() || body.isMissingNode()) return null;
        if (!body.isObject()) throw ApiException.invalid("config", "请求体须为 JSON 对象");
        Integer reward = null;
        JsonNode r = body.get("checkinReward");
        if (r != null && !r.isNull()) {
            java.math.BigDecimal d = null;
            if (r.isIntegralNumber()) d = r.decimalValue();
            else if (r.isTextual() && r.asText().trim().matches("[+-]?[0-9]{1,10}")) d = new java.math.BigDecimal(r.asText().trim());
            if (d == null || d.stripTrailingZeros().scale() > 0)
                throw ApiException.invalid("checkinReward", "签到奖励次数须为整数");
            if (d.compareTo(java.math.BigDecimal.ZERO) < 0 || d.compareTo(java.math.BigDecimal.valueOf(CheckinService.MAX_REWARD)) > 0)
                throw ApiException.invalid("checkinReward", "签到奖励次数须在 0–" + CheckinService.MAX_REWARD + " 之间");
            reward = d.intValueExact();
        }
        Boolean enabled = null;
        JsonNode e = body.get("checkinEnabled");
        if (e != null && !e.isNull()) {
            if (e.isBoolean()) enabled = e.asBoolean();
            else if (e.isTextual() && ("true".equalsIgnoreCase(e.asText().trim()) || "false".equalsIgnoreCase(e.asText().trim())))
                enabled = Boolean.parseBoolean(e.asText().trim());
            else throw ApiException.invalid("checkinEnabled", "checkinEnabled 须为布尔值");
        }
        return new CheckinService.ConfigUpdate(reward, enabled);
    }
}

package com.foresight.feedback;

import com.foresight.dto.ApiResponse;
import com.foresight.entity.User;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.quota.ReadingGate;
import com.foresight.repository.UserRepository;
import com.foresight.security.Caller;
import com.foresight.security.ClientIpResolver;
import com.foresight.security.SecurityAuditLogger;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** 留言反馈：提交与「我的留言」，以及后台处理接口。 */
@RestController
@RequestMapping("/api/v1")
public class FeedbackController {
    private final FeedbackService feedback;
    private final UserRepository users;

    public FeedbackController(FeedbackService feedback, UserRepository users) { this.feedback = feedback; this.users = users; }

    @PostMapping("/feedback")
    public ApiResponse<FeedbackService.SubmitResult> submit(Caller c, @RequestBody(required = false) FeedbackService.SubmitRequest req, HttpServletRequest hr) {
        return ApiResponse.ok(feedback.submit(c, hr.getHeader(ReadingGate.DEVICE_HEADER), ClientIpResolver.resolve(hr), req));
    }

    @GetMapping("/feedback/mine")
    public ApiResponse<List<FeedbackService.MyItem>> mine(Caller c) { return ApiResponse.ok(feedback.mine(c)); }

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

    @GetMapping("/admin/feedback")
    public ApiResponse<FeedbackService.AdminPage> list(Caller c, HttpServletRequest req,
            @RequestParam(required = false) String status, @RequestParam(required = false) String type,
            @RequestParam(required = false) String keyword, @RequestParam(required = false) String from,
            @RequestParam(required = false) String to, @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        requireAdmin(c, req);
        return ApiResponse.ok(feedback.adminList(status, type, keyword, from, to, page, size));
    }

    @GetMapping("/admin/feedback/{id}")
    public ApiResponse<FeedbackService.AdminItem> get(Caller c, HttpServletRequest req, @PathVariable long id) {
        requireAdmin(c, req);
        return ApiResponse.ok(feedback.adminGet(id));
    }

    @PutMapping("/admin/feedback/{id}")
    public ApiResponse<FeedbackService.AdminItem> update(Caller c, HttpServletRequest req, @PathVariable long id,
                                                         @RequestBody(required = false) FeedbackService.UpdateRequest body) {
        User a = requireAdmin(c, req);
        return ApiResponse.ok(feedback.adminUpdate(a.getId(), id, body, ClientIpResolver.resolve(req)));
    }
}

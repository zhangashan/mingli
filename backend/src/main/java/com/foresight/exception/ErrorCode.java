package com.foresight.exception;

public enum ErrorCode {
    VALIDATION(400, 40001, "参数校验失败"),
    INVALID_DATE(400, 40002, "历法日期不存在"),
    INVALID_PILLAR(400, 40003, "八字非法，干支组合不存在"),
    BIRTHPLACE_REQUIRED(400, 40004, "开启真太阳时需要提供出生地"),
    GENDER_REQUIRED(400, 40005, "直接输入八字时需要提供性别"),
    INVALID_INVITE_CODE(400, 40006, "邀请码无效，请检查或清空后再注册"),
    UNAUTHORIZED(401, 40101, "未登录或登录已过期"),
    BAD_CREDENTIALS(401, 40102, "用户名或密码错误"),
    INVALID_GUEST(401, 40103, "游客令牌无效或已过期"),
    FORBIDDEN(403, 40301, "无权访问该资源"),
    ACCOUNT_DISABLED(403, 40303, "账号已被禁用，请联系管理员"),
    ADMIN_REQUIRED(403, 40300, "需要管理员权限"),
    REGISTRATION_CLOSED(403, 40302, "注册已关闭"),
    QUOTA_EXHAUSTED(403, 40304, "免费测算次数已用完，邀请好友注册可获得更多次数"),
    GUEST_QUOTA_EXHAUSTED(403, 40305, "今日游客免费测算次数已用完，注册或登录后可继续使用"),
    MODULE_DISABLED(403, 40306, "该功能暂未开放"),
    ACCOUNT_CANCELLED(403, 40307, "账号已注销，无法继续使用"),
    QUOTA_SELF_ADJUST(403, 40309, "不能调整自己账号的次数"),
    GIFT_CODE_INVALID(400, 40007, "礼品码无效或不可用"),
    PAYLOAD_TOO_LARGE(413, 41301, "提交的内容过长"),
    NOT_FOUND(404, 40401, "资源不存在"),
    ALREADY_CHECKED_IN(409, 40907, "今天已经签到过了"),
    CHECKIN_DISABLED(403, 40308, "签到功能暂未开放"),
    USERNAME_EXISTS(409, 40901, "用户名已存在"),
    PHONE_EXISTS(409, 40902, "该手机号已注册，请直接登录或更换手机号"),
    DEVICE_REGISTERED(409, 40903, "当前设备已注册过账号，每个设备仅限注册一个账号，请直接登录"),
    PROFILE_LIMIT(409, 40904, "命盘档案数量已达上限"),
    ANNOUNCEMENT_NOT_DRAFT(409, 40905, "只能删除草稿状态的公告，已发布的公告请先下线"),
    ANNOUNCEMENT_STATE(409, 40906, "当前公告状态不允许该操作"),
    UNSUPPORTED_TOPIC(422, 42201, "该专项暂不支持"),
    TOO_MANY_REQUESTS(429, 42901, "请求过于频繁"),
    FEEDBACK_LIMIT(429, 42902, "今天已提交 5 条留言，请明天再试"),
    INTERNAL(500, 50001, "服务器内部错误"),
    RULE_LOAD(500, 50002, "规则库加载或校验失败"),
    MAINTENANCE_MODE(503, 50301, "系统正在维护中，请稍后再试。"),
    REPORT_TIMEOUT(504, 50401, "报告生成超时，本次未扣次数，请稍后重试");

    public final int http;
    public final int code;
    public final String message;

    ErrorCode(int http, int code, String message) {
        this.http = http;
        this.code = code;
        this.message = message;
    }
}

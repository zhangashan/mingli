package com.foresight.exception;

public enum ErrorCode {
    VALIDATION(400, 40001, "参数校验失败"),
    INVALID_DATE(400, 40002, "历法日期不存在"),
    INVALID_PILLAR(400, 40003, "八字非法，干支组合不存在"),
    BIRTHPLACE_REQUIRED(400, 40004, "开启真太阳时需要提供出生地"),
    GENDER_REQUIRED(400, 40005, "直接输入八字时需要提供性别"),
    UNAUTHORIZED(401, 40101, "未登录或登录已过期"),
    BAD_CREDENTIALS(401, 40102, "用户名或密码错误"),
    INVALID_GUEST(401, 40103, "游客令牌无效或已过期"),
    FORBIDDEN(403, 40301, "无权访问该资源"),
    NOT_FOUND(404, 40401, "资源不存在"),
    USERNAME_EXISTS(409, 40901, "用户名已存在"),
    UNSUPPORTED_TOPIC(422, 42201, "该专项暂不支持"),
    TOO_MANY_REQUESTS(429, 42901, "请求过于频繁"),
    INTERNAL(500, 50001, "服务器内部错误"),
    RULE_LOAD(500, 50002, "规则库加载或校验失败");

    public final int http;
    public final int code;
    public final String message;

    ErrorCode(int http, int code, String message) {
        this.http = http;
        this.code = code;
        this.message = message;
    }
}

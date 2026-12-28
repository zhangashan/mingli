package com.foresight.security;

import com.foresight.exception.ApiException;

import java.nio.charset.StandardCharsets;

/** 统一强密码策略：8–64 位（且 UTF-8 不超过 72 字节，适配 bcrypt），同时包含字母与数字。 */
public final class PasswordPolicy {
    public static final int MIN_LENGTH = 8;
    public static final int MAX_LENGTH = 64;
    public static final int MAX_BYTES = 72;

    private PasswordPolicy() {}

    public static boolean isValid(String password) {
        if (password == null || password.length() < MIN_LENGTH || password.length() > MAX_LENGTH) return false;
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) return false;
        boolean hasLetter = false;
        boolean hasDigit = false;
        for (int i = 0; i < password.length(); i++) {
            char c = password.charAt(i);
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')) hasLetter = true;
            else if (c >= '0' && c <= '9') hasDigit = true;
            if (hasLetter && hasDigit) return true;
        }
        return false;
    }

    public static void validate(String password, String field) {
        if (password == null || password.length() < MIN_LENGTH) {
            throw ApiException.invalid(field, "密码长度须至少8位，且同时包含字母与数字");
        }
        if (password.length() > MAX_LENGTH || password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw ApiException.invalid(field, "密码过长");
        }
        if (!isValid(password)) {
            throw ApiException.invalid(field, "密码须至少8位，且同时包含字母与数字");
        }
    }
}

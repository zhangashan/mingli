package com.foresight.config;

import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

/**
 * 生产配置中 ${JWT_SECRET} 没有默认值：环境变量缺失时 Spring 在绑定配置阶段即失败。
 * 这里把该失败转换为清晰的排查提示（不输出任何密钥内容）。
 */
public class MissingJwtSecretFailureAnalyzer extends AbstractFailureAnalyzer<IllegalArgumentException> {

    @Override
    protected FailureAnalysis analyze(Throwable rootFailure, IllegalArgumentException cause) {
        String msg = cause.getMessage();
        if (msg == null || !msg.contains("Could not resolve placeholder 'JWT_SECRET'")) {
            return null;
        }
        return new FailureAnalysis(
                "JWT_SECRET 未配置：生产环境（SPRING_PROFILES_ACTIVE=prod）要求通过环境变量注入 JWT_SECRET，且没有默认值。",
                "请在环境文件（生产环境为仅 root 可读、权限 600 的 EnvironmentFile，如 /etc/foresight/foresight.env）中添加一行 JWT_SECRET=<随机高熵密钥>，"
                        + "长度至少 32 字节（UTF-8），建议 64 字节，可用 openssl rand -base64 48 生成；然后重启服务。"
                        + "同时确认 DB_URL、DB_USERNAME、DB_PASSWORD 也已在该环境文件中配置。",
                cause);
    }
}

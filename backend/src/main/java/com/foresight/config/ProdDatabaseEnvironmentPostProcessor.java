package com.foresight.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Profiles;

/** 生产环境在创建数据源之前校验数据库配置，缺失或为空时拒绝启动。 */
public class ProdDatabaseEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        if (!environment.acceptsProfiles(Profiles.of("prod"))) return;
        require(environment, "spring.datasource.url", "DB_URL");
        require(environment, "spring.datasource.username", "DB_USERNAME");
        require(environment, "spring.datasource.password", "DB_PASSWORD");
    }

    private static void require(ConfigurableEnvironment environment, String property, String name) {
        String value;
        try {
            value = environment.getProperty(property);
        } catch (IllegalArgumentException e) {
            throw failure(name);
        }
        if (value == null || value.isBlank() || value.trim().equals(" + name + ")) {
            throw failure(name);
        }
    }

    private static IllegalStateException failure(String name) {
        return new IllegalStateException("生产环境必须配置非空的 " + name
                + "，已拒绝启动。请在环境文件（如 /etc/foresight/foresight.env）中设置 DB_URL、DB_USERNAME、DB_PASSWORD 后重启服务。");
    }
}

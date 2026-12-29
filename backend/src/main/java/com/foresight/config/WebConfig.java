package com.foresight.config;

import com.foresight.security.CallerResolver;
import com.foresight.security.DisabledAccountInterceptor;
import com.foresight.security.MaintenanceModeInterceptor;
import com.foresight.security.RateLimitInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;

@Configuration
public class WebConfig implements WebMvcConfigurer {
    private final CallerResolver resolver;
    private final ForesightProperties props;
    private final MaintenanceModeInterceptor maintenance;
    private final RateLimitInterceptor rateLimit;
    private final DisabledAccountInterceptor disabled;

    public WebConfig(CallerResolver resolver, ForesightProperties props,
                     MaintenanceModeInterceptor maintenance,
                     RateLimitInterceptor rateLimit,
                     DisabledAccountInterceptor disabled) {
        this.resolver = resolver;
        this.props = props;
        this.maintenance = maintenance;
        this.rateLimit = rateLimit;
        this.disabled = disabled;
    }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) { resolvers.add(resolver); }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 先校验 JWT / 禁用状态并缓存 User，维护模式据此判断是否为有效管理员。
        registry.addInterceptor(disabled).addPathPatterns("/api/**").order(1);
        registry.addInterceptor(maintenance).addPathPatterns("/api/v1/**").order(2);
        registry.addInterceptor(rateLimit).addPathPatterns("/api/v1/**").order(3);
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOriginPatterns(props.cors().allowedOrigins().toArray(String[]::new))
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("Authorization", "Content-Type", "X-Guest-Token", "X-Device-Id", "X-Reading-Pass")
                .exposedHeaders("X-Reading-Pass", "X-Quota-Remaining", "X-Report-Charged", "X-Report-Free-Until", "Content-Disposition")
                .maxAge(3600);
    }
}

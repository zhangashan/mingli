package com.foresight.config;

import com.foresight.security.CallerResolver;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import java.util.List;
import com.foresight.security.DisabledAccountInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;

@Configuration
public class WebConfig implements WebMvcConfigurer {
    private final CallerResolver resolver;
    private final ForesightProperties props;
    private final DisabledAccountInterceptor disabled;

    public WebConfig(CallerResolver resolver, ForesightProperties props, DisabledAccountInterceptor disabled) { this.resolver = resolver; this.props = props; this.disabled = disabled; }

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) { resolvers.add(resolver); }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(disabled).addPathPatterns("/api/**");
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOriginPatterns(props.cors().allowedOrigins().toArray(String[]::new))
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .maxAge(3600);
    }
}

package com.foresight.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import java.time.Duration;
import java.util.List;

@ConfigurationProperties(prefix = "foresight")
public record ForesightProperties(Jwt jwt, Guest guest, Cors cors, Rules rules) {
    public record Jwt(String secret, @DefaultValue("7d") Duration ttl) {}
    public record Guest(@DefaultValue("30d") Duration ttl) {}
    public record Cors(List<String> allowedOrigins) {}
    public record Rules(@DefaultValue("classpath:rules/") String location,
                        @DefaultValue("true") boolean loadDraft,
                        @DefaultValue("true") boolean verifySources,
                        @DefaultValue Level level,
                        @DefaultValue("2") int trendSpan) {}
    public record Level(@DefaultValue("3") int good, @DefaultValue("1") int fair, @DefaultValue("-1") int caution) {}
}

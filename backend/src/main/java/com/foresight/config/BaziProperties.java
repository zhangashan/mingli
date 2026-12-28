package com.foresight.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "bazi")
public record BaziProperties(
        @DefaultValue("false") boolean lateZiChangesDay,
        @DefaultValue("8") int luckDecades,
        @DefaultValue Strength strength) {

    public record Strength(
            @DefaultValue("40") double monthWeight,
            @DefaultValue("35") double rootWeight,
            @DefaultValue("25") double stemWeight,
            @DefaultValue("80") int veryStrong,
            @DefaultValue("58") int strong,
            @DefaultValue("42") int weak,
            @DefaultValue("20") int veryWeak) {}

    public static BaziProperties defaults() {
        return new BaziProperties(false, 8, new Strength(40, 35, 25, 80, 58, 42, 20));
    }
}

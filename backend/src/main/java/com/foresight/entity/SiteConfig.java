package com.foresight.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "site_configs")
public class SiteConfig {
    @Id
    @Column(name = "config_key", length = 64)
    private String key;
    @Column(name = "config_value", columnDefinition = "TEXT")
    private String value;
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public SiteConfig() {}
    public SiteConfig(String key, String value, LocalDateTime updatedAt) { this.key = key; this.value = value; this.updatedAt = updatedAt; }

    public String getKey() { return key; }
    public void setKey(String v) { this.key = v; }
    public String getValue() { return value; }
    public void setValue(String v) { this.value = v; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime v) { this.updatedAt = v; }
}

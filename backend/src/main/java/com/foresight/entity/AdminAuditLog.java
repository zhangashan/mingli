package com.foresight.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "admin_audit_logs")
public class AdminAuditLog {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "admin_id", nullable = false)
    private Long adminId;
    @Column(length = 64, nullable = false)
    private String action;
    @Column(name = "target_type", length = 64, nullable = false)
    private String targetType;
    @Column(name = "target_id", length = 128)
    private String targetId;
    @Column(name = "client_ip", length = 64)
    private String clientIp;
    @Column(length = 1000)
    private String detail;
    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public Long getId() { return id; }
    public void setId(Long v) { this.id = v; }
    public Long getAdminId() { return adminId; }
    public void setAdminId(Long v) { this.adminId = v; }
    public String getAction() { return action; }
    public void setAction(String v) { this.action = v; }
    public String getTargetType() { return targetType; }
    public void setTargetType(String v) { this.targetType = v; }
    public String getTargetId() { return targetId; }
    public void setTargetId(String v) { this.targetId = v; }
    public String getClientIp() { return clientIp; }
    public void setClientIp(String v) { this.clientIp = v; }
    public String getDetail() { return detail; }
    public void setDetail(String v) { this.detail = v; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime v) { this.createdAt = v; }
}

package com.foresight.entity;

import com.foresight.domain.*;
import jakarta.persistence.*;
import java.time.*;

@Entity
@Table(name = "users")
public class User {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String username;
    private String passwordHash;
    private String nickname;
    @Column(length = 20)
    private String phone;
    @Column(name = "register_device_id", length = 128)
    private String registerDeviceId;
    private boolean prefTrueSolar;
    private String prefBirthplaceCode;
    @Enumerated(EnumType.STRING)
    private ChildrenSchool prefChildrenSchool;
    private Long defaultProfileId;
    @Column(length = 16, nullable = false)
    private String role = "USER";
    @Column(length = 16, nullable = false)
    private String status = "ACTIVE";
    @Column(name = "token_version", nullable = false)
    private int tokenVersion = 0;
    @Column(nullable = false)
    private boolean cancelled = false;
    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;
    @Column(name = "cancel_reason", length = 255)
    private String cancelReason;
    @Column(name = "cancel_operator", length = 64)
    private String cancelOperator;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Long getId() { return id; }
    public void setId(Long v) { this.id = v; }
    public String getUsername() { return username; }
    public void setUsername(String v) { this.username = v; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String v) { this.passwordHash = v; }
    public String getNickname() { return nickname; }
    public void setNickname(String v) { this.nickname = v; }
    public String getPhone() { return phone; }
    public void setPhone(String v) { this.phone = v; }
    public String getRegisterDeviceId() { return registerDeviceId; }
    public void setRegisterDeviceId(String v) { this.registerDeviceId = v; }
    public boolean getPrefTrueSolar() { return prefTrueSolar; }
    public void setPrefTrueSolar(boolean v) { this.prefTrueSolar = v; }
    public String getPrefBirthplaceCode() { return prefBirthplaceCode; }
    public void setPrefBirthplaceCode(String v) { this.prefBirthplaceCode = v; }
    public ChildrenSchool getPrefChildrenSchool() { return prefChildrenSchool; }
    public void setPrefChildrenSchool(ChildrenSchool v) { this.prefChildrenSchool = v; }
    public Long getDefaultProfileId() { return defaultProfileId; }
    public void setDefaultProfileId(Long v) { this.defaultProfileId = v; }
    public String getRole() { return role == null ? "USER" : role; }
    public void setRole(String v) { this.role = v; }
    public String getStatus() { return status == null ? "ACTIVE" : status; }
    public void setStatus(String v) { this.status = v; }
    public int getTokenVersion() { return tokenVersion; }
    public void setTokenVersion(int v) { this.tokenVersion = v; }
    public void bumpTokenVersion() { this.tokenVersion++; }
    public boolean isDisabled() { return "DISABLED".equals(status); }
    public boolean isCancelled() { return cancelled; }
    public void setCancelled(boolean v) { this.cancelled = v; }
    public LocalDateTime getCancelledAt() { return cancelledAt; }
    public void setCancelledAt(LocalDateTime v) { this.cancelledAt = v; }
    public String getCancelReason() { return cancelReason; }
    public void setCancelReason(String v) { this.cancelReason = v; }
    public String getCancelOperator() { return cancelOperator; }
    public void setCancelOperator(String v) { this.cancelOperator = v; }
    public boolean isAdmin() { return "ADMIN".equals(role); }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime v) { this.createdAt = v; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime v) { this.updatedAt = v; }
}

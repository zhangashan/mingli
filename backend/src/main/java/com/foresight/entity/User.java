package com.foresight.entity;

import com.foresight.domain.*;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.math.BigDecimal;
import java.time.*;

@Entity
@Table(name = "users")
public class User {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String username;
    private String passwordHash;
    private String nickname;
    private boolean prefTrueSolar;
    private String prefBirthplaceCode;
    @Enumerated(EnumType.STRING)
    private ChildrenSchool prefChildrenSchool;
    private Long defaultProfileId;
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
    public boolean getPrefTrueSolar() { return prefTrueSolar; }
    public void setPrefTrueSolar(boolean v) { this.prefTrueSolar = v; }
    public String getPrefBirthplaceCode() { return prefBirthplaceCode; }
    public void setPrefBirthplaceCode(String v) { this.prefBirthplaceCode = v; }
    public ChildrenSchool getPrefChildrenSchool() { return prefChildrenSchool; }
    public void setPrefChildrenSchool(ChildrenSchool v) { this.prefChildrenSchool = v; }
    public Long getDefaultProfileId() { return defaultProfileId; }
    public void setDefaultProfileId(Long v) { this.defaultProfileId = v; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime v) { this.createdAt = v; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime v) { this.updatedAt = v; }
}

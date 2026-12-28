package com.foresight.entity;

import com.foresight.domain.*;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.math.BigDecimal;
import java.time.*;

@Entity
@Table(name = "guest_sessions")
public class GuestSession {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String guestToken;
    private Long claimedByUserId;
    private LocalDateTime claimedAt;
    private LocalDateTime expiresAt;
    private LocalDateTime createdAt;
    private LocalDateTime lastSeenAt;

    public Long getId() { return id; }
    public void setId(Long v) { this.id = v; }
    public String getGuestToken() { return guestToken; }
    public void setGuestToken(String v) { this.guestToken = v; }
    public Long getClaimedByUserId() { return claimedByUserId; }
    public void setClaimedByUserId(Long v) { this.claimedByUserId = v; }
    public LocalDateTime getClaimedAt() { return claimedAt; }
    public void setClaimedAt(LocalDateTime v) { this.claimedAt = v; }
    public LocalDateTime getExpiresAt() { return expiresAt; }
    public void setExpiresAt(LocalDateTime v) { this.expiresAt = v; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime v) { this.createdAt = v; }
    public LocalDateTime getLastSeenAt() { return lastSeenAt; }
    public void setLastSeenAt(LocalDateTime v) { this.lastSeenAt = v; }
}

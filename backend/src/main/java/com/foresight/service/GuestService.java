package com.foresight.service;

import com.foresight.config.ForesightProperties;
import com.foresight.domain.Times;
import com.foresight.dto.Responses;
import com.foresight.entity.*;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.repository.*;
import com.foresight.security.Tokens;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class GuestService {
    private final GuestSessionRepository guests;
    private final BaziProfileRepository profiles;
    private final FortuneRecordRepository records;
    private final Duration ttl;
    private final java.util.Map<Long, Responses.Claim> claimed = new java.util.concurrent.ConcurrentHashMap<>();

    public GuestService(GuestSessionRepository guests, BaziProfileRepository profiles, FortuneRecordRepository records, ForesightProperties props) {
        this.guests = guests; this.profiles = profiles; this.records = records; this.ttl = props.guest().ttl();
    }

    @Transactional
    public Responses.GuestSession create() {
        LocalDateTime now = Times.now();
        GuestSession g = new GuestSession();
        g.setGuestToken(Tokens.next("g_"));
        g.setCreatedAt(now);
        g.setLastSeenAt(now);
        g.setExpiresAt(now.plus(ttl));
        guests.save(g);
        return new Responses.GuestSession(g.getGuestToken(), Times.format(g.getExpiresAt()));
    }

    private static boolean active(GuestSession g, LocalDateTime now) {
        return g.getClaimedByUserId() == null && g.getExpiresAt().isAfter(now);
    }

    @Transactional
    public Long resolve(String token, boolean touch) {
        GuestSession g = guests.findByGuestToken(token).orElseThrow(() -> new ApiException(ErrorCode.INVALID_GUEST));
        LocalDateTime now = Times.now();
        if (!active(g, now)) throw new ApiException(ErrorCode.INVALID_GUEST);
        if (touch) {
            g.setLastSeenAt(now);
            g.setExpiresAt(now.plus(ttl));
        }
        return g.getId();
    }

    /** Explicit claim. A repeat by the same user succeeds without moving anything again. */
    @Transactional
    public Responses.Claim claim(Long userId, String token) {
        if (token == null || token.isBlank()) throw new ApiException(ErrorCode.INVALID_GUEST);
        GuestSession g = guests.lockByToken(token).orElseThrow(() -> new ApiException(ErrorCode.INVALID_GUEST));
        if (g.getClaimedByUserId() != null) {
            if (g.getClaimedByUserId().equals(userId)) return claimed.getOrDefault(g.getId(), new Responses.Claim(0, 0));
            throw new ApiException(ErrorCode.INVALID_GUEST);
        }
        LocalDateTime now = Times.now();
        if (!active(g, now)) throw new ApiException(ErrorCode.INVALID_GUEST);
        return transfer(g, userId, now);
    }

    /** Automatic claim during register/login; invalid or used tokens are ignored. */
    @Transactional
    public Responses.Claim autoClaim(Long userId, String token) {
        if (token == null || token.isBlank()) return null;
        GuestSession g = guests.lockByToken(token).orElse(null);
        LocalDateTime now = Times.now();
        if (g == null || !active(g, now)) return null;
        return transfer(g, userId, now);
    }

    private Responses.Claim transfer(GuestSession g, Long userId, LocalDateTime now) {
        List<BaziProfile> ps = profiles.findByGuestSessionId(g.getId());
        for (BaziProfile p : ps) { p.setGuestSessionId(null); p.setUserId(userId); p.setUpdatedAt(now); }
        List<FortuneRecord> rs = records.findByGuestSessionId(g.getId());
        for (FortuneRecord r : rs) { r.setGuestSessionId(null); r.setUserId(userId); }
        g.setClaimedByUserId(userId);
        g.setClaimedAt(now);
        Responses.Claim result = new Responses.Claim(ps.size(), rs.size());
        if (claimed.size() > 10000) claimed.clear();
        claimed.put(g.getId(), result);
        return result;
    }
}

package com.foresight.service;

import com.foresight.config.ForesightProperties;
import com.foresight.domain.Times;
import com.foresight.dto.Responses;
import com.foresight.entity.*;
import com.foresight.exception.ApiException;
import com.foresight.exception.ErrorCode;
import com.foresight.repository.*;
import com.foresight.security.Tokens;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class GuestService {
    private static final Logger log = LoggerFactory.getLogger(GuestService.class);

    public record CleanupResult(int deletedSessions, long deletedProfiles, long deletedRecords) {}

    private final GuestSessionRepository guests;
    private final BaziProfileRepository profiles;
    private final FortuneRecordRepository records;
    private final org.springframework.jdbc.core.JdbcTemplate db;
    private final Duration ttl;
    private final java.util.Map<Long, Responses.Claim> claimed = new java.util.concurrent.ConcurrentHashMap<>();

    public GuestService(GuestSessionRepository guests, BaziProfileRepository profiles, FortuneRecordRepository records, org.springframework.jdbc.core.JdbcTemplate db, ForesightProperties props) {
        this.guests = guests; this.profiles = profiles; this.records = records; this.db = db; this.ttl = props.guest().ttl();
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
    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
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
    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Responses.Claim autoClaim(Long userId, String token) {
        if (token == null || token.isBlank()) return null;
        GuestSession g = guests.lockByToken(token).orElse(null);
        LocalDateTime now = Times.now();
        if (g == null || !active(g, now)) return null;
        return transfer(g, userId, now);
    }

    /** 定时清理已过期且未被认领的游客会话及其关联的档案与解读记录，绝不影响已认领或注册用户数据。 */
    @Scheduled(cron = "${app.security.guest-cleanup-cron:0 0 3 * * ?}")
    @Transactional
    public CleanupResult cleanupExpiredUnclaimedSessions() {
        List<Long> ids = guests.findExpiredUnclaimedIds(Times.now());
        if (ids.isEmpty()) return new CleanupResult(0, 0, 0);
        long deletedRecords = records.deleteByGuestSessionIdIn(ids);
        long deletedProfiles = profiles.deleteByGuestSessionIdIn(ids);
        db.update("delete from user_notes where guest_session_id in (" + marks(ids) + ")", ids.toArray());
        db.update("delete from user_favorites where guest_session_id in (" + marks(ids) + ")", ids.toArray());
        db.update("delete from reading_history where guest_session_id in (" + marks(ids) + ")", ids.toArray());
        guests.deleteAllByIdInBatch(ids);
        log.info("Cleaned up expired unclaimed guest sessions: sessions={}, profiles={}, records={}",
                ids.size(), deletedProfiles, deletedRecords);
        return new CleanupResult(ids.size(), deletedProfiles, deletedRecords);
    }

    private static String marks(List<Long> ids) { return String.join(",", java.util.Collections.nCopies(ids.size(), "?")); }

    private RecordQuota recordQuota;

    @org.springframework.beans.factory.annotation.Autowired
    void setRecordQuota(RecordQuota q) { this.recordQuota = q; }

    private Responses.Claim transfer(GuestSession g, Long userId, LocalDateTime now) {
        List<BaziProfile> ps = profiles.findByGuestSessionId(g.getId());
        for (BaziProfile p : ps) { p.setGuestSessionId(null); p.setUserId(userId); p.setUpdatedAt(now); }
        recordQuota.trimForClaim(g.getId(), userId);
        List<FortuneRecord> rs = records.findByGuestSessionId(g.getId());
        for (FortuneRecord r : rs) { r.setGuestSessionId(null); r.setUserId(userId); }
        // 留存数据随游客归档转移到登录用户；账号里已有的相同收藏不再转移
        for (Long dup : db.queryForList("select f.id from user_favorites f join user_favorites o on o.content_hash = f.content_hash "
                + "where f.guest_session_id = ? and o.user_id = ?", Long.class, g.getId(), userId)) {
            db.update("delete from user_favorites where id = ?", dup);
        }
        for (String t : new String[]{"reading_history", "user_favorites", "user_notes"}) {
            db.update("update " + t + " set user_id = ?, guest_session_id = null where guest_session_id = ?", userId, g.getId());
        }
        g.setClaimedByUserId(userId);
        g.setClaimedAt(now);
        Responses.Claim result = new Responses.Claim(ps.size(), rs.size());
        if (claimed.size() > 10000) claimed.clear();
        claimed.put(g.getId(), result);
        return result;
    }
}

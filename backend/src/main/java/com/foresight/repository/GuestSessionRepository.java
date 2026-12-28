package com.foresight.repository;

import com.foresight.entity.GuestSession;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import java.util.*;

public interface GuestSessionRepository extends JpaRepository<GuestSession, Long> {
    Optional<GuestSession> findByGuestToken(String token);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from GuestSession g where g.guestToken = :token")
    Optional<GuestSession> lockByToken(@Param("token") String token);

    @Query("select g.id from GuestSession g where g.claimedByUserId is null and g.expiresAt < :now")
    List<Long> findExpiredUnclaimedIds(@Param("now") LocalDateTime now);
}

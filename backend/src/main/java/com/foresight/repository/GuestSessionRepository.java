package com.foresight.repository;

import com.foresight.entity.GuestSession;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.*;

public interface GuestSessionRepository extends JpaRepository<GuestSession, Long> {
    Optional<GuestSession> findByGuestToken(String token);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from GuestSession g where g.guestToken = :token")
    Optional<GuestSession> lockByToken(@Param("token") String token);
}

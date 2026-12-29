package com.foresight.repository;

import com.foresight.entity.BaziProfile;
import org.springframework.data.jpa.repository.*;
import java.util.*;

public interface BaziProfileRepository extends JpaRepository<BaziProfile, Long>, JpaSpecificationExecutor<BaziProfile> {
    List<BaziProfile> findByGuestSessionId(Long guestSessionId);
    List<BaziProfile> findByUserIdAndIsDefaultTrue(Long userId);
    long deleteByGuestSessionIdIn(Collection<Long> guestSessionIds);

    long countByUserId(Long userId);

    long countByGuestSessionId(Long guestSessionId);
}

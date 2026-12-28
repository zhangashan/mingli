package com.foresight.repository;

import com.foresight.entity.BaziProfile;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.*;

public interface BaziProfileRepository extends JpaRepository<BaziProfile, Long>, JpaSpecificationExecutor<BaziProfile> {
    List<BaziProfile> findByGuestSessionId(Long guestSessionId);
    List<BaziProfile> findByUserIdAndIsDefaultTrue(Long userId);
}

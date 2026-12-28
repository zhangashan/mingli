package com.foresight.repository;

import com.foresight.entity.FortuneRecord;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.*;

public interface FortuneRecordRepository extends JpaRepository<FortuneRecord, Long>, JpaSpecificationExecutor<FortuneRecord> {
    List<FortuneRecord> findByGuestSessionId(Long guestSessionId);
    Optional<FortuneRecord> findByShareToken(String shareToken);
}

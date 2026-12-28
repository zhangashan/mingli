package com.foresight.repository;

import com.foresight.entity.FortuneRecord;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface FortuneRecordRepository extends JpaRepository<FortuneRecord, Long>, JpaSpecificationExecutor<FortuneRecord> {
    List<FortuneRecord> findByGuestSessionId(Long guestSessionId);
    Optional<FortuneRecord> findByShareToken(String shareToken);
    long countByShareTokenIsNotNull();
    org.springframework.data.domain.Page<FortuneRecord> findByShareTokenIsNotNull(org.springframework.data.domain.Pageable pageable);
    long countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(java.time.LocalDateTime from, java.time.LocalDateTime to);

    @Query("select r.createdAt from FortuneRecord r where r.createdAt >= :from")
    List<java.time.LocalDateTime> createdSince(@Param("from") java.time.LocalDateTime from);

    @Query("select r.topic, count(r) from FortuneRecord r group by r.topic")
    List<Object[]> countByTopic();

    @Query("select r.userId, count(r) from FortuneRecord r where r.userId in :ids group by r.userId")
    List<Object[]> countByUserIds(@Param("ids") java.util.Collection<Long> ids);
}

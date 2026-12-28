package com.foresight.repository;

import com.foresight.entity.User;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.*;

public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {
    Optional<User> findByUsername(String username);
    boolean existsByUsername(String username);
    boolean existsByPhone(String phone);
    boolean existsByRegisterDeviceId(String registerDeviceId);
    boolean existsByRole(String role);
    long countByStatus(String status);
    long countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(java.time.LocalDateTime from, java.time.LocalDateTime to);

    @Query("select u.createdAt from User u where u.createdAt >= :from")
    List<java.time.LocalDateTime> createdSince(@Param("from") java.time.LocalDateTime from);
}

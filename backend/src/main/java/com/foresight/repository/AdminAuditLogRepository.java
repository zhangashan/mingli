package com.foresight.repository;

import com.foresight.entity.AdminAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AdminAuditLogRepository extends JpaRepository<AdminAuditLog, Long> {
    List<AdminAuditLog> findByAdminIdOrderByIdDesc(Long adminId);
    List<AdminAuditLog> findByActionOrderByIdDesc(String action);
}

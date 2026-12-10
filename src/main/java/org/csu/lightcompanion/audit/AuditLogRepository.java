package org.csu.lightcompanion.audit;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    List<AuditLog> findTop50ByUserIdOrderByCreatedAtDesc(Long userId);

    List<AuditLog> findTop100ByOrderByCreatedAtDesc();

    List<AuditLog> findByUserIdAndCreatedAtBetween(Long userId, LocalDateTime start, LocalDateTime end);
}

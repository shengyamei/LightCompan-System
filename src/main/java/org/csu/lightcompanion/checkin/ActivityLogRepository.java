package org.csu.lightcompanion.checkin;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface ActivityLogRepository extends JpaRepository<ActivityLog, Long> {

    List<ActivityLog> findByUserIdAndStartTimeBetweenOrderByStartTimeAsc(Long userId,
                                                                         LocalDateTime start, LocalDateTime end);

    List<ActivityLog> findTop50ByUserIdOrderByStartTimeDesc(Long userId);

    void deleteByUserId(Long userId);
}

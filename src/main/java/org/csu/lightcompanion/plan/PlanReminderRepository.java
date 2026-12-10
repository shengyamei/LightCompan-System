package org.csu.lightcompanion.plan;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PlanReminderRepository extends JpaRepository<PlanReminder, Long> {

    List<PlanReminder> findByUserIdOrderByIdDesc(Long userId);

    List<PlanReminder> findByUserIdAndEnabledTrue(Long userId);

    void deleteByUserId(Long userId);
}

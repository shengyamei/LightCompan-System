package org.csu.lightcompanion.checkin;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface StateCheckinRepository extends JpaRepository<StateCheckin, Long> {

    List<StateCheckin> findByUserIdAndCheckedAtBetweenOrderByCheckedAtAsc(Long userId,
                                                                         LocalDateTime start, LocalDateTime end);

    List<StateCheckin> findTop20ByUserIdOrderByCheckedAtDesc(Long userId);

    void deleteByUserId(Long userId);
}

package org.csu.lightcompanion.score;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface StateScoreRepository extends JpaRepository<StateScore, Long> {

    Optional<StateScore> findByUserIdAndScoreDate(Long userId, LocalDate date);

    List<StateScore> findByUserIdAndScoreDateBetweenOrderByScoreDateAsc(Long userId, LocalDate start, LocalDate end);

    List<StateScore> findByUserIdAndScoreDateBeforeOrderByScoreDateDesc(Long userId, LocalDate date);

    void deleteByUserId(Long userId);
}

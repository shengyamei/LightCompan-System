package org.csu.lightcompanion.suggestion;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface SuggestionEventRepository extends JpaRepository<SuggestionEvent, Long> {

    List<SuggestionEvent> findByUserIdAndShownAtAfter(Long userId, LocalDateTime after);

    List<SuggestionEvent> findTop100ByUserIdOrderByShownAtDesc(Long userId);

    List<SuggestionEvent> findByUserIdAndSuggestionIdAndActionOrderByShownAtDesc(Long userId, Long suggestionId, String action);

    void deleteByUserId(Long userId);
}

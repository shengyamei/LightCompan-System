package org.csu.lightcompanion.insight;

import org.csu.lightcompanion.checkin.ActivityLog;
import org.csu.lightcompanion.checkin.ActivityLogRepository;
import org.csu.lightcompanion.score.StateScore;
import org.csu.lightcompanion.score.StateScoreRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 关联分析测试（测试负责人，成员 C）：
 * 覆盖 n≥3 才提示"可能关联"、样本不足提示、睡眠-情绪分组比较、
 * 以及"不写因果结论"的文案约束。
 */
class AssociationServiceTest {

    private ActivityLogRepository activityRepository;
    private StateScoreRepository scoreRepository;
    private AssociationService service;

    @BeforeEach
    void setUp() {
        activityRepository = mock(ActivityLogRepository.class);
        scoreRepository = mock(StateScoreRepository.class);
        service = new AssociationService(activityRepository, scoreRepository);
    }

    @Test
    @DisplayName("同一活动 n≥3：提示可能关联，给出样本量与均值差")
    void 活动关联达到样本量() {
        when(activityRepository.findByUserIdAndStartTimeBetweenOrderByStartTimeAsc(eq(1L), any(), any()))
                .thenReturn(logs("午后散步", 4, 3, 4));
        when(scoreRepository.findByUserIdAndScoreDateBetweenOrderByScoreDateAsc(eq(1L), any(), any()))
                .thenReturn(List.of());

        AssociationService.Observation observation = activityObservation(service.analyze(1L, 14), "午后散步");
        assertNotNull(observation);
        assertTrue(observation.sufficient());
        assertEquals(4, observation.sampleSize());
        assertEquals(1.0, observation.avgChange(), 1e-9);
        assertEquals(AssociationService.CONCLUSION, observation.conclusion());
        assertFalse(observation.detail().isBlank());
    }

    @Test
    @DisplayName("同一活动 n<3：提示数据还少，不给出关联结论")
    void 活动样本不足() {
        when(activityRepository.findByUserIdAndStartTimeBetweenOrderByStartTimeAsc(eq(1L), any(), any()))
                .thenReturn(logs("午后散步", 2, 3, 4));
        when(scoreRepository.findByUserIdAndScoreDateBetweenOrderByScoreDateAsc(eq(1L), any(), any()))
                .thenReturn(List.of());

        AssociationService.Observation observation = activityObservation(service.analyze(1L, 14), "午后散步");
        assertNotNull(observation);
        assertFalse(observation.sufficient());
        assertEquals(AssociationService.INSUFFICIENT, observation.conclusion());
    }

    @Test
    @DisplayName("睡眠与情绪分组：两组各 n≥3 才比较")
    void 睡眠情绪关联() {
        when(activityRepository.findByUserIdAndStartTimeBetweenOrderByStartTimeAsc(eq(1L), any(), any()))
                .thenReturn(List.of());
        List<StateScore> scores = new ArrayList<>();
        scores.addAll(scores(1, 3, 40, 40));
        scores.addAll(scores(4, 3, 80, 70));
        when(scoreRepository.findByUserIdAndScoreDateBetweenOrderByScoreDateAsc(eq(1L), any(), any()))
                .thenReturn(scores);

        AssociationService.Observation observation = sleepObservation(service.analyze(1L, 14));
        assertNotNull(observation);
        assertTrue(observation.sufficient());
        assertEquals(30.0, observation.avgChange(), 1e-9);
        assertEquals(AssociationService.CONCLUSION, observation.conclusion());
    }

    @Test
    @DisplayName("无数据：全部返回数据不足提示，不编造观察")
    void 无数据() {
        when(activityRepository.findByUserIdAndStartTimeBetweenOrderByStartTimeAsc(eq(1L), any(), any()))
                .thenReturn(List.of());
        when(scoreRepository.findByUserIdAndScoreDateBetweenOrderByScoreDateAsc(eq(1L), any(), any()))
                .thenReturn(List.of());

        Map<String, Object> result = service.analyze(1L, 14);
        @SuppressWarnings("unchecked")
        List<AssociationService.Observation> observations =
                (List<AssociationService.Observation>) result.get("observations");
        assertEquals(1, observations.size());
        assertTrue(observations.get(0).conclusion().contains("数据还少"));
    }

    @Test
    @DisplayName("复查范围限制在 3-30 天")
    void 复查范围限制() {
        when(activityRepository.findByUserIdAndStartTimeBetweenOrderByStartTimeAsc(eq(1L), any(), any()))
                .thenReturn(List.of());
        when(scoreRepository.findByUserIdAndScoreDateBetweenOrderByScoreDateAsc(eq(1L), any(), any()))
                .thenReturn(List.of());
        assertEquals(3, service.analyze(1L, 1).get("days"));
        assertEquals(30, service.analyze(1L, 90).get("days"));
    }

    private List<ActivityLog> logs(String type, int count, int before, int after) {
        List<ActivityLog> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            ActivityLog log = new ActivityLog();
            log.setUserId(1L);
            log.setActivityType(type);
            log.setStartTime(LocalDateTime.now().minusDays(i).withHour(13).withMinute(0));
            log.setBeforeState(before);
            log.setAfterState(after);
            list.add(log);
        }
        return list;
    }

    private List<StateScore> scores(int startDay, int count, double sleepScore, double moodScore) {
        List<StateScore> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            StateScore score = new StateScore();
            score.setUserId(1L);
            score.setScoreDate(LocalDate.now().minusDays(startDay + i));
            score.setSleepScore(BigDecimal.valueOf(sleepScore));
            score.setMoodScore(BigDecimal.valueOf(moodScore));
            score.setTotalScore(BigDecimal.valueOf(55));
            list.add(score);
        }
        return list;
    }

    @SuppressWarnings("unchecked")
    private AssociationService.Observation activityObservation(Map<String, Object> result, String subject) {
        List<AssociationService.Observation> observations =
                (List<AssociationService.Observation>) result.get("observations");
        return observations.stream().filter(o -> subject.equals(o.subject())).findFirst().orElse(null);
    }

    @SuppressWarnings("unchecked")
    private AssociationService.Observation sleepObservation(Map<String, Object> result) {
        List<AssociationService.Observation> observations =
                (List<AssociationService.Observation>) result.get("observations");
        return observations.stream().filter(o -> "sleep_mood".equals(o.kind())).findFirst().orElse(null);
    }
}

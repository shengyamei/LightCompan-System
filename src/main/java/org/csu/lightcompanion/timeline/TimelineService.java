package org.csu.lightcompanion.timeline;

import lombok.RequiredArgsConstructor;
import org.csu.lightcompanion.checkin.ActivityLog;
import org.csu.lightcompanion.checkin.StateCheckin;
import org.csu.lightcompanion.checkin.StateCheckinRepository;
import org.csu.lightcompanion.checkin.ActivityLogRepository;
import org.csu.lightcompanion.device.DeviceData;
import org.csu.lightcompanion.device.DeviceDataRepository;
import org.csu.lightcompanion.score.StateScore;
import org.csu.lightcompanion.score.StateScoreRepository;
import org.csu.lightcompanion.suggestion.SuggestionEvent;
import org.csu.lightcompanion.suggestion.SuggestionEventRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 时间线与周回顾服务：
 * - 当日时间线：记录、活动、状态分、建议事件、数据来源摘要；
 * - 周回顾：7 天分数序列 + 关联观察（个体内前后对比，n≥3 才提示"可能关联"，
 *   同时给出样本量与均值差，统一表述"可能关联，值得继续观察"，不写因果）。
 */
@Service
@RequiredArgsConstructor
public class TimelineService {

    private final StateCheckinRepository checkinRepository;
    private final ActivityLogRepository activityLogRepository;
    private final DeviceDataRepository deviceDataRepository;
    private final StateScoreRepository scoreRepository;
    private final SuggestionEventRepository suggestionEventRepository;

    /** 当日时间线 */
    public Map<String, Object> day(Long userId, LocalDate date) {
        LocalDateTime start = date.atStartOfDay();
        LocalDateTime end = date.plusDays(1).atStartOfDay();

        List<StateCheckin> checkins = checkinRepository
                .findByUserIdAndCheckedAtBetweenOrderByCheckedAtAsc(userId, start, end);
        List<ActivityLog> activities = activityLogRepository
                .findByUserIdAndStartTimeBetweenOrderByStartTimeAsc(userId, start, end);
        List<DeviceData> device = deviceDataRepository
                .findByUserIdAndMeasuredAtBetweenOrderByMeasuredAtAsc(userId, start, end);
        StateScore score = scoreRepository.findByUserIdAndScoreDate(userId, date).orElse(null);
        List<SuggestionEvent> events = suggestionEventRepository
                .findByUserIdAndShownAtAfter(userId, start).stream()
                .filter(e -> e.getShownAt().isBefore(end))
                .toList();

        // 数据来源摘要（按指标聚合，标注来源）
        Map<String, Object> deviceSummary = device.stream()
                .collect(Collectors.groupingBy(DeviceData::getMetric))
                .entrySet().stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        e -> {
                            List<DeviceData> list = e.getValue();
                            String source = list.get(0).getSource() + "/" + list.get(0).getDeviceName();
                            double value = switch (e.getKey()) {
                                case "steps" -> list.stream().mapToDouble(DeviceData::getValue).sum();
                                case "sleep_hours" -> list.stream().mapToDouble(DeviceData::getValue).max().orElse(0);
                                default -> list.stream().mapToDouble(DeviceData::getValue).average().orElse(0);
                            };
                            return Map.of("value", Math.round(value * 10) / 10.0, "source", source,
                                    "count", list.size());
                        },
                        (a, b) -> a,
                        LinkedHashMap::new));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("date", date);
        result.put("checkins", checkins);
        result.put("activities", activities);
        result.put("score", score);
        result.put("suggestionEvents", events);
        result.put("deviceSummary", deviceSummary);
        result.put("insufficient", checkins.isEmpty() && device.isEmpty() && activities.isEmpty()
                ? "今天还没有任何记录。完成一次 10 秒记录或导入穿戴数据，就能看到你的时间线。" : null);
        return result;
    }

    /** 周回顾：7 天分数 + 关联观察（n≥3 才提示） */
    public Map<String, Object> week(Long userId, LocalDate end) {
        LocalDate start = end.minusDays(6);
        List<StateScore> scores = scoreRepository
                .findByUserIdAndScoreDateBetweenOrderByScoreDateAsc(userId, start, end);

        // 个体内前后对比：同一活动类型 n≥3 才提示"可能关联"
        List<ActivityLog> all = activityLogRepository
                .findByUserIdAndStartTimeBetweenOrderByStartTimeAsc(userId, start.atStartOfDay(), end.plusDays(1).atStartOfDay());
        List<Map<String, Object>> observations = new ArrayList<>();
        all.stream().collect(Collectors.groupingBy(ActivityLog::getActivityType))
                .forEach((type, logs) -> {
                    List<ActivityLog> withBoth = logs.stream()
                            .filter(l -> l.getBeforeState() != null && l.getAfterState() != null)
                            .toList();
                    if (withBoth.size() < 3) {
                        return; // n≥3 才提示
                    }
                    double diff = withBoth.stream()
                            .mapToDouble(l -> l.getAfterState() - l.getBeforeState())
                            .average().orElse(0);
                    observations.add(Map.of(
                            "activityType", type,
                            "sampleSize", withBoth.size(),
                            "avgEnergyChange", Math.round(diff * 10) / 10.0,
                            "conclusion", "可能关联，值得继续观察",
                            "confounders", "结果可能受睡眠、咖啡因、考试周、天气等影响，不构成因果结论"));
                });

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("start", start);
        result.put("end", end);
        result.put("scores", scores);
        result.put("observations", observations);
        result.put("insufficient", scores.isEmpty() ? "本周数据不足：连续记录几天后，这里会出现你的分数变化和关联观察。" : null);
        return result;
    }
}

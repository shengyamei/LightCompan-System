package org.csu.lightcompanion.insight;

import lombok.RequiredArgsConstructor;
import org.csu.lightcompanion.ai.LlmService;
import org.csu.lightcompanion.checkin.ActivityLogRepository;
import org.csu.lightcompanion.checkin.StateCheckinRepository;
import org.csu.lightcompanion.score.ScoreService;
import org.csu.lightcompanion.score.StateScore;
import org.csu.lightcompanion.suggestion.SuggestionEvent;
import org.csu.lightcompanion.suggestion.SuggestionEventRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 周回顾服务（统计 + LLM 总结，成员 C）：
 * 1. 统计：记录天数、平均总分、最好/最差一天、完整度、记录与建议完成情况；
 * 2. 关联观察复用 {@link AssociationService}（n≥3 才提示，不写因果）；
 * 3. LLM 只做语言组织，提示词禁止编造数据；离线/失败降级为规则模板；
 * 4. 数据不足时明确提示"先继续记录"，不静默补零。
 */
@Service
@RequiredArgsConstructor
public class WeeklyReviewService {

    private final ScoreService scoreService;
    private final AssociationService associationService;
    private final StateCheckinRepository checkinRepository;
    private final ActivityLogRepository activityLogRepository;
    private final SuggestionEventRepository suggestionEventRepository;
    private final LlmService llmService;

    /** 周回顾：默认统计到 end 当天为止的 7 天 */
    public Map<String, Object> review(Long userId, LocalDate end) {
        LocalDate lastDay = end == null ? LocalDate.now() : end;
        LocalDate start = lastDay.minusDays(6);
        List<StateScore> scores = scoreService.weekSeries(userId, lastDay);
        List<StateScore> scored = scores.stream().filter(s -> s.getTotalScore() != null).toList();

        LocalDateTime from = start.atStartOfDay();
        LocalDateTime to = lastDay.plusDays(1).atStartOfDay();
        long checkinCount = checkinRepository
                .findByUserIdAndCheckedAtBetweenOrderByCheckedAtAsc(userId, from, to).size();
        long activityCount = activityLogRepository
                .findByUserIdAndStartTimeBetweenOrderByStartTimeAsc(userId, from, to).size();
        List<SuggestionEvent> events = suggestionEventRepository
                .findByUserIdAndShownAtAfter(userId, from).stream()
                .filter(e -> e.getShownAt().isBefore(to))
                .toList();
        long shown = events.stream().filter(e -> "shown".equals(e.getAction())).count();
        long selected = events.stream().filter(e -> "selected".equals(e.getAction())).count();
        long completed = events.stream().filter(e -> "completed".equals(e.getAction())).count();

        StateScore best = scored.stream()
                .max((a, b) -> a.getTotalScore().compareTo(b.getTotalScore())).orElse(null);
        StateScore worst = scored.stream()
                .min((a, b) -> a.getTotalScore().compareTo(b.getTotalScore())).orElse(null);

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("days", 7);
        stats.put("recordedDays", scored.size());
        stats.put("avgScore", scored.isEmpty() ? null
                : round1(scored.stream().mapToDouble(s -> s.getTotalScore().doubleValue()).average().orElse(0)));
        stats.put("avgCompleteness", scored.isEmpty() ? null
                : round2(scored.stream().mapToDouble(s -> s.getCompleteness().doubleValue()).average().orElse(0)));
        stats.put("bestDay", best == null ? null
                : Map.of("date", best.getScoreDate(), "score", round1(best.getTotalScore().doubleValue())));
        stats.put("worstDay", worst == null ? null
                : Map.of("date", worst.getScoreDate(), "score", round1(worst.getTotalScore().doubleValue())));
        stats.put("checkinCount", checkinCount);
        stats.put("activityCount", activityCount);
        stats.put("suggestionShown", shown);
        stats.put("suggestionSelected", selected);
        stats.put("suggestionCompleted", completed);

        Map<String, Object> association = associationService.analyze(userId, 7);
        @SuppressWarnings("unchecked")
        List<AssociationService.Observation> observations =
                (List<AssociationService.Observation>) association.get("observations");

        // 规则模板（LLM 失败/离线时使用；只引用上面的真实统计）
        String template = buildTemplate(stats, observations);
        String summary = llmService.weeklySummary(template);
        boolean degraded = summary == null || summary.isBlank();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("start", start);
        result.put("end", lastDay);
        result.put("stats", stats);
        result.put("observations", observations);
        result.put("summary", degraded ? template : summary);
        result.put("degraded", degraded);
        result.put("insufficient", scored.isEmpty()
                ? "本周数据不足：先完成每天 1 次 10 秒记录，下周这里就会出现你的分数变化。" : null);
        return result;
    }

    private String buildTemplate(Map<String, Object> stats, List<AssociationService.Observation> observations) {
        int recordedDays = (int) stats.get("recordedDays");
        StringBuilder sb = new StringBuilder();
        if (recordedDays == 0) {
            sb.append("本周还没有记录到状态分。先完成每天 1 次 10 秒记录，不用追求全勤。");
            return sb.toString();
        }
        Object avg = stats.get("avgScore");
        sb.append("本周记录了 ").append(recordedDays).append(" 天");
        if (avg != null) {
            sb.append("，平均状态分 ").append(avg);
        }
        sb.append("；完成建议打卡 ").append(stats.get("suggestionCompleted")).append(" 次。");
        observations.stream()
                .filter(AssociationService.Observation::sufficient)
                .findFirst()
                .ifPresent(o -> sb.append(o.subject()).append("的观察：").append(o.detail())
                        .append("，").append(o.conclusion()).append("。"));
        if (recordedDays < 3) {
            sb.append("数据还少，先继续记录，不用急着下结论。");
        } else {
            sb.append("可以保持每天一次记录，也可以从 3 个微行动里挑一个试试，随时可以换或关闭。");
        }
        return sb.toString();
    }

    private double round1(double value) {
        return Math.round(value * 10) / 10.0;
    }

    private double round2(double value) {
        return Math.round(value * 100) / 100.0;
    }
}

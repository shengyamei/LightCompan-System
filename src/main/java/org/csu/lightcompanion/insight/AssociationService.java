package org.csu.lightcompanion.insight;

import lombok.RequiredArgsConstructor;
import org.csu.lightcompanion.checkin.ActivityLog;
import org.csu.lightcompanion.checkin.ActivityLogRepository;
import org.csu.lightcompanion.score.StateScore;
import org.csu.lightcompanion.score.StateScoreRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 关联分析服务（个体内前后对比，成员 C）：
 * 1. 活动前后精力对比：同一活动类型累计 n≥3 次才提示"可能关联"；
 * 2. 睡眠与情绪精力：按个人睡眠分高低分组，两组各 n≥3 才比较；
 * 3. 全部结论统一表述"可能关联，值得继续观察"，同时给出样本量、均值差与混杂因素，
 *    不写因果、不给"做什么一定能改善"的承诺；
 * 4. n 不足时返回"数据还少，先继续记录"，不做静默补数。
 */
@Service
@RequiredArgsConstructor
public class AssociationService {

    /** 提示"可能关联"的最小样本量 */
    public static final int MIN_SAMPLE = 3;

    public static final String CONCLUSION = "可能关联，值得继续观察";
    public static final String INSUFFICIENT = "数据还少，先继续记录";
    public static final String CONFOUNDERS = "可能受睡眠、咖啡因、考试周、天气、经期等影响，不构成因果结论";

    private final ActivityLogRepository activityLogRepository;
    private final StateScoreRepository scoreRepository;

    /**
     * 分析最近 days 天的关联观察（活动前后 + 睡眠情绪）。
     */
    public Map<String, Object> analyze(Long userId, int days) {
        int window = Math.max(MIN_SAMPLE, Math.min(days, 30));
        LocalDate end = LocalDate.now();
        LocalDate start = end.minusDays(window - 1L);
        List<ActivityLog> logs = activityLogRepository.findByUserIdAndStartTimeBetweenOrderByStartTimeAsc(
                userId, start.atStartOfDay(), end.plusDays(1).atStartOfDay());
        List<StateScore> scores = scoreRepository.findByUserIdAndScoreDateBetweenOrderByScoreDateAsc(
                userId, start, end);

        List<Observation> observations = new ArrayList<>();
        observations.addAll(activityObservations(logs));
        observations.add(sleepMoodObservation(scores));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("start", start);
        result.put("end", end);
        result.put("days", window);
        result.put("minSample", MIN_SAMPLE);
        result.put("observations", observations);
        result.put("disclaimer", "以上均为个体内前后对比的描述性观察，" + CONFOUNDERS + "。");
        return result;
    }

    /** 活动前后精力对比：同一活动类型 n≥3 才提示 */
    private List<Observation> activityObservations(List<ActivityLog> logs) {
        List<Observation> result = new ArrayList<>();
        Map<String, List<ActivityLog>> grouped = logs.stream()
                .collect(Collectors.groupingBy(ActivityLog::getActivityType, LinkedHashMap::new, Collectors.toList()));
        grouped.forEach((type, list) -> {
            List<ActivityLog> valid = list.stream()
                    .filter(l -> l.getBeforeState() != null && l.getAfterState() != null)
                    .toList();
            if (valid.isEmpty()) {
                return;
            }
            double avgChange = valid.stream()
                    .mapToDouble(l -> l.getAfterState() - l.getBeforeState())
                    .average().orElse(0);
            long positive = valid.stream()
                    .filter(l -> l.getAfterState() > l.getBeforeState())
                    .count();
            double positiveRate = (double) positive / valid.size();
            boolean sufficient = valid.size() >= MIN_SAMPLE;
            String detail = "n=" + valid.size()
                    + "，活动前后精力平均 " + signed(avgChange) + "（1-5 分）"
                    + "，" + positive + "/" + valid.size() + " 次为正向变化";
            if (!sufficient) {
                detail += "，累计 " + MIN_SAMPLE + " 次后给出关联观察";
            }
            result.add(new Observation("activity", type, valid.size(), round1(avgChange), "精力分",
                    round2(positiveRate), sufficient, sufficient ? CONCLUSION : INSUFFICIENT,
                    CONFOUNDERS, detail));
        });
        return result;
    }

    /** 睡眠与情绪精力：按睡眠分高低分组比较，两组各 n≥3 才提示 */
    private Observation sleepMoodObservation(List<StateScore> scores) {
        List<StateScore> valid = scores.stream()
                .filter(s -> s.getSleepScore() != null && s.getMoodScore() != null)
                .toList();
        List<StateScore> lowSleep = valid.stream()
                .filter(s -> s.getSleepScore().doubleValue() < 60)
                .toList();
        List<StateScore> goodSleep = valid.stream()
                .filter(s -> s.getSleepScore().doubleValue() >= 60)
                .toList();
        boolean sufficient = lowSleep.size() >= MIN_SAMPLE && goodSleep.size() >= MIN_SAMPLE;
        if (!sufficient) {
            String detail = "睡眠偏低的日子 n=" + lowSleep.size() + "，睡眠较好的日子 n=" + goodSleep.size()
                    + "，两组各累计 " + MIN_SAMPLE + " 天后给出关联观察";
            return new Observation("sleep_mood", "睡眠与情绪精力", valid.size(), null, "情绪精力分",
                    null, false, INSUFFICIENT, CONFOUNDERS, detail);
        }
        double lowAvg = lowSleep.stream().mapToDouble(s -> s.getMoodScore().doubleValue()).average().orElse(0);
        double goodAvg = goodSleep.stream().mapToDouble(s -> s.getMoodScore().doubleValue()).average().orElse(0);
        double diff = goodAvg - lowAvg;
        String detail = "睡眠偏低（<60）的 " + lowSleep.size() + " 天，情绪精力平均 " + round1(lowAvg)
                + "；睡眠较好（≥60）的 " + goodSleep.size() + " 天，情绪精力平均 " + round1(goodAvg);
        return new Observation("sleep_mood", "睡眠与情绪精力", valid.size(), round1(diff), "情绪精力分",
                null, true, CONCLUSION, CONFOUNDERS, detail);
    }

    private String signed(double value) {
        double rounded = round1(value);
        return rounded > 0 ? "+" + rounded : String.valueOf(rounded);
    }

    private double round1(double value) {
        return Math.round(value * 10) / 10.0;
    }

    private double round2(double value) {
        return Math.round(value * 100) / 100.0;
    }

    /**
     * 单条关联观察。
     *
     * @param kind        类型：activity（活动前后）/ sleep_mood（睡眠与情绪）
     * @param subject     观察对象（活动类型或维度名）
     * @param sampleSize  有效样本量
     * @param avgChange   均值差（null 表示无法计算）
     * @param unit        均值差单位
     * @param positiveRate 正向变化占比（0-1，可为 null）
     * @param sufficient  样本是否达到 n≥3
     * @param conclusion  结论文案（统一"可能关联，值得继续观察"或"数据还少"）
     * @param confounders 混杂因素说明
     * @param detail      样本量/均值差的可核对明细
     */
    public record Observation(String kind, String subject, int sampleSize, Double avgChange, String unit,
                              Double positiveRate, boolean sufficient, String conclusion,
                              String confounders, String detail) {
    }
}

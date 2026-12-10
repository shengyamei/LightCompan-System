package org.csu.lightcompanion.score;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.csu.lightcompanion.ai.LlmService;
import org.csu.lightcompanion.auth.UserProfile;
import org.csu.lightcompanion.auth.UserProfileRepository;
import org.csu.lightcompanion.checkin.StateCheckin;
import org.csu.lightcompanion.checkin.StateCheckinRepository;
import org.csu.lightcompanion.device.DeviceData;
import org.csu.lightcompanion.device.DeviceDataRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static org.csu.lightcompanion.score.ScoreCalculator.*;

/**
 * 状态评分服务（组长核心模块）：
 * 1. 聚合当天穿戴数据（步数求和、睡眠取最大值）与最新主动反馈；
 * 2. 按四维权重计算总分与完整度，缺失维度按剩余权重归一化；
 * 3. 个人 7 天滚动基线（不足 7 天用通用基线并标注）；
 * 4. 提取贡献最大的两个影响因素；
 * 5. 规则模板生成结论，LLM 组织语言（离线自动降级模板，不阻塞主流程）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ScoreService {

    private final DeviceDataRepository deviceDataRepository;
    private final StateCheckinRepository checkinRepository;
    private final StateScoreRepository scoreRepository;
    private final UserProfileRepository profileRepository;
    private final LlmService llmService;
    private final ObjectMapper objectMapper;

    /** 今日状态卡 */
    public TodayStatus today(Long userId) {
        return calculate(userId, LocalDate.now());
    }

    /** 计算并持久化某天的状态分 */
    @Transactional
    public TodayStatus calculate(Long userId, LocalDate date) {
        LocalDateTime start = date.atStartOfDay();
        LocalDateTime end = date.plusDays(1).atStartOfDay();

        // 1. 聚合穿戴数据
        List<DeviceData> device = deviceDataRepository
                .findByUserIdAndMeasuredAtBetweenOrderByMeasuredAtAsc(userId, start, end);
        int steps = device.stream().filter(d -> "steps".equals(d.getMetric()))
                .mapToInt(d -> d.getValue().intValue()).sum();
        Double sleepHours = device.stream().filter(d -> "sleep_hours".equals(d.getMetric()))
                .map(DeviceData::getValue).max(Comparator.naturalOrder()).orElse(null);

        // 2. 当天最新一次主动反馈
        StateCheckin checkin = checkinRepository
                .findByUserIdAndCheckedAtBetweenOrderByCheckedAtAsc(userId, start, end)
                .stream().reduce((a, b) -> b).orElse(null);

        // 3. 用户自定义维度权重（高级设置，可调、非诊断）
        double[] w = loadWeights(userId);

        // 4. 四维分
        Double sleep = sleepHours != null ? (double) sleepScore(sleepHours) : null;
        if (sleep == null && checkin != null) {
            int s = sleepFeelingScore(checkin.getSleepFeeling());
            sleep = s >= 0 ? (double) s : null;
        }
        Double activity = steps > 0 ? (double) activityScore(steps) : null;
        Double mood = checkin == null ? null
                : moodScore(checkin.getMood(), checkin.getEnergy(), checkin.getFatigue());
        Double body = (checkin == null || checkin.getBodySignals() == null || checkin.getBodySignals().isBlank())
                ? null : (double) bodySignalScore(checkin.getBodySignals());

        Double total = totalScore(sleep, activity, mood, body, w[0], w[1], w[2], w[3]);
        double completeness = completeness(
                sleep != null, activity != null, mood != null, body != null, w[0], w[1], w[2], w[3]);

        // 5. 基线：过去 7 天（不含当天）滚动均值；不足 7 天用通用基线
        List<StateScore> history = scoreRepository
                .findByUserIdAndScoreDateBeforeOrderByScoreDateDesc(userId, date);
        List<StateScore> recent7 = history.stream()
                .filter(s -> !s.getScoreDate().isBefore(date.minusDays(PERSONAL_BASELINE_DAYS)))
                .filter(s -> s.getTotalScore() != null)
                .limit(PERSONAL_BASELINE_DAYS)
                .toList();
        boolean personalBaseline = recent7.size() >= PERSONAL_BASELINE_DAYS;
        double baseline = personalBaseline
                ? recent7.stream().mapToDouble(s -> s.getTotalScore().doubleValue()).average().orElse(GENERAL_BASELINE)
                : GENERAL_BASELINE;

        // 6. 持久化（upsert）
        StateScore score = scoreRepository.findByUserIdAndScoreDate(userId, date)
                .orElseGet(() -> {
                    StateScore s = new StateScore();
                    s.setUserId(userId);
                    s.setScoreDate(date);
                    return s;
                });
        score.setSleepScore(bd(sleep));
        score.setActivityScore(bd(activity));
        score.setMoodScore(bd(mood));
        score.setBodyScore(bd(body));
        score.setTotalScore(bd(total));
        score.setCompleteness(BigDecimal.valueOf(completeness).setScale(4, RoundingMode.HALF_UP));
        score.setBaselineVersion(personalBaseline ? "personal_7d" : "general");
        scoreRepository.save(score);

        // 7. 主要影响因素（贡献 = 权重 × 拉低程度，取前 2）
        List<Factor> factors = buildFactors(sleep, activity, mood, body, w);

        // 8. 解释文案：规则模板 + LLM 组织语言（≤120 字）
        String explanation = buildExplanation(score, checkin, sleepHours, baseline, personalBaseline, factors);

        return new TodayStatus(date, total, total == null ? null : band(total),
                sleep, activity, mood, body, round2(completeness), score.getBaselineVersion(),
                round1(baseline), factors, explanation, total == null);
    }

    /** 一周分数序列（周回顾用） */
    public List<StateScore> weekSeries(Long userId, LocalDate end) {
        return scoreRepository.findByUserIdAndScoreDateBetweenOrderByScoreDateAsc(
                userId, end.minusDays(6), end);
    }

    private List<Factor> buildFactors(Double sleep, Double activity, Double mood, Double body, double[] w) {
        List<Factor> all = new ArrayList<>();
        if (sleep != null) {
            all.add(new Factor("睡眠恢复", round1(sleep), w[0], round2(w[0] * (100 - sleep))));
        }
        if (activity != null) {
            all.add(new Factor("日间活动", round1(activity), w[1], round2(w[1] * (100 - activity))));
        }
        if (mood != null) {
            all.add(new Factor("情绪精力", round1(mood), w[2], round2(w[2] * (100 - mood))));
        }
        if (body != null) {
            all.add(new Factor("身体信号", round1(body), w[3], round2(w[3] * (100 - body))));
        }
        return all.stream()
                .sorted(Comparator.comparingDouble(Factor::contribution).reversed())
                .limit(2)
                .toList();
    }

    /** 规则模板生成结论；LLM 组织语言增强，失败/离线自动降级模板 */
    private String buildExplanation(StateScore score, StateCheckin checkin, Double sleepHours,
                                    double baseline, boolean personalBaseline, List<Factor> factors) {
        if (score.getTotalScore() == null) {
            return "数据不足：今天还没有状态记录。完成一次 10 秒记录或导入穿戴数据，就能看到你的状态卡。"
                    + "这是自我觉察参考，不是医学评估。";
        }
        String template = buildTemplate(score, checkin, sleepHours, baseline, personalBaseline, factors);
        String llm = llmService.explainStatus(template);
        return llm != null && !llm.isBlank() ? llm : template;
    }

    private String buildTemplate(StateScore s, StateCheckin c, Double sleepHours,
                                 double baseline, boolean personalBaseline, List<Factor> factors) {
        int total = s.getTotalScore().setScale(0, RoundingMode.HALF_UP).intValue();
        StringBuilder sb = new StringBuilder();
        sb.append("今日状态 ").append(total).append("，").append(band(total)).append("档。");
        if (personalBaseline) {
            double diff = total - baseline;
            String cmp = diff > 3 ? "高于" : (diff < -3 ? "低于" : "接近");
            sb.append(cmp).append("你的 7 天基线（").append(Math.round(baseline)).append("）。");
        } else {
            sb.append("当前使用通用基线（").append(Math.round(baseline)).append("），连续记录 7 天后切换为个人基线。");
        }
        if (!factors.isEmpty()) {
            sb.append("主要影响因素：");
            for (int i = 0; i < factors.size(); i++) {
                Factor f = factors.get(i);
                if (i > 0) {
                    sb.append("、");
                }
                sb.append(f.dimension());
            }
            sb.append("。");
        }
        if (c != null && c.getMood() != null) {
            sb.append("你记录的情绪是“").append(c.getMood()).append("”。");
        }
        sb.append("数据完整度 ").append(Math.round(s.getCompleteness().doubleValue() * 100)).append("%。");
        sb.append("这是自我觉察参考，不是医学评估。可以试试一个小行动，也可以随时换一个或关闭。");
        String text = sb.toString();
        return text.length() <= 120 ? text : text.substring(0, 120);
    }

    /** 读取用户自定义维度权重（高级设置），默认 0.30/0.20/0.30/0.20 */
    private double[] loadWeights(Long userId) {
        double[] w = {W_SLEEP, W_ACTIVITY, W_MOOD, W_BODY};
        try {
            UserProfile p = profileRepository.findById(userId).orElse(null);
            if (p == null || p.getPreferenceWeights() == null || p.getPreferenceWeights().isBlank()) {
                return w;
            }
            Map<String, Object> json = objectMapper.readValue(p.getPreferenceWeights(),
                    new TypeReference<Map<String, Object>>() {
                    });
            Object dim = json.get("dimWeights");
            if (!(dim instanceof Map<?, ?> dw)) {
                return w;
            }
            w[0] = parseWeight(dw.get("sleep"), w[0]);
            w[1] = parseWeight(dw.get("activity"), w[1]);
            w[2] = parseWeight(dw.get("mood"), w[2]);
            w[3] = parseWeight(dw.get("body"), w[3]);
        } catch (Exception e) {
            log.warn("解析维度权重失败，使用默认权重", e);
        }
        return w;
    }

    private double parseWeight(Object o, double def) {
        if (o instanceof Number n) {
            double v = n.doubleValue();
            if (v >= 0 && v <= 1) {
                return v;
            }
        }
        return def;
    }

    private BigDecimal bd(Double v) {
        return v == null ? null : BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP);
    }

    private double round1(double v) {
        return Math.round(v * 10) / 10.0;
    }

    private double round2(double v) {
        return Math.round(v * 100) / 100.0;
    }

    /** 今日状态卡响应 */
    public record TodayStatus(
            LocalDate date,
            Double totalScore,
            String band,
            Double sleepScore,
            Double activityScore,
            Double moodScore,
            Double bodyScore,
            double completeness,
            String baselineVersion,
            Double baseline,
            List<Factor> factors,
            String explanation,
            boolean insufficient) {
    }

    /** 主要影响因素 */
    public record Factor(String dimension, double score, double weight, double contribution) {
    }
}

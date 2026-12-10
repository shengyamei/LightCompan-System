package org.csu.lightcompanion.score;

import java.util.Map;

/**
 * 四维状态评分计算器（规则引擎核心，确定性、可解释、离线可用）。
 * <p>
 * 四维与默认权重（产品假设，非医学标准，高级设置可调）：
 * <ul>
 *   <li>睡眠恢复 30%</li>
 *   <li>日间活动 20%</li>
 *   <li>情绪精力 30%</li>
 *   <li>身体信号 20%</li>
 * </ul>
 * 缺失维度按剩余权重归一化；完整度 = 可用维度权重之和。
 * 分数分档：&lt;55 偏低，55-74 平稳，≥75 较好（仅自我觉察，不作医学判断）。
 */
public final class ScoreCalculator {

    public static final double W_SLEEP = 0.30;
    public static final double W_ACTIVITY = 0.20;
    public static final double W_MOOD = 0.30;
    public static final double W_BODY = 0.20;

    /** 通用基线（冷启动，标注"通用基线"） */
    public static final double GENERAL_BASELINE = 65.0;

    /** 连续记录天数达到 7 天后切换为个人 7 天滚动基线 */
    public static final int PERSONAL_BASELINE_DAYS = 7;

    private ScoreCalculator() {
    }

    /** 睡眠恢复分：小时数 → 0-100（7-9 小时最佳区间） */
    public static int sleepScore(double hours) {
        if (hours <= 0) {
            return 0;
        }
        if (hours < 4) {
            return (int) Math.round(hours / 4.0 * 30);
        }
        if (hours < 7) {
            return (int) Math.round(30 + (hours - 4) / 3.0 * 50);
        }
        if (hours <= 9) {
            return (int) Math.round(80 + (hours - 7) / 2.0 * 20);
        }
        return (int) Math.max(60, 100 - (hours - 9) * 8);
    }

    /** 日间活动分：步数 → 0-100 */
    public static int activityScore(int steps) {
        if (steps <= 0) {
            return 0;
        }
        if (steps < 2000) {
            return (int) Math.round(steps / 2000.0 * 30);
        }
        if (steps < 6000) {
            return (int) Math.round(30 + (steps - 2000) / 4000.0 * 45);
        }
        if (steps < 12000) {
            return (int) Math.round(75 + (steps - 6000) / 6000.0 * 25);
        }
        return 100;
    }

    /** 情绪词 → 0-100 */
    public static int moodWordScore(String mood) {
        if (mood == null || mood.isBlank()) {
            return -1;
        }
        return MOOD_WORDS.entrySet().stream()
                .filter(e -> mood.contains(e.getKey()))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse(-1);
    }

    private static final Map<String, Integer> MOOD_WORDS = Map.ofEntries(
            Map.entry("很好", 95), Map.entry("很棒", 95), Map.entry("开心", 90),
            Map.entry("好", 80), Map.entry("不错", 78),
            Map.entry("一般", 60), Map.entry("还行", 62),
            Map.entry("有点累", 45), Map.entry("疲惫", 30), Map.entry("累", 40),
            Map.entry("烦闷", 40), Map.entry("低落", 35), Map.entry("焦虑", 35),
            Map.entry("很差", 25), Map.entry("糟糕", 20)
    );

    /** 精力 1-5 → 0-100 */
    public static int energyScore(int energy) {
        return clamp(energy, 1, 5) * 20;
    }

    /** 疲劳 1-5 → 0-100（反向） */
    public static int fatigueScore(int fatigue) {
        return (6 - clamp(fatigue, 1, 5)) * 20;
    }

    /** 睡眠感受词 → 0-100 */
    public static int sleepFeelingScore(String feeling) {
        if (feeling == null || feeling.isBlank()) {
            return -1;
        }
        if (feeling.contains("睡得好") || feeling.contains("很好") || feeling.contains("充足")) {
            return 90;
        }
        if (feeling.contains("没睡够") || feeling.contains("差") || feeling.contains("失眠")) {
            return 35;
        }
        if (feeling.contains("一般") || feeling.contains("还行")) {
            return 65;
        }
        return -1;
    }

    /** 身体信号 → 0-100（从自报身体感受词映射） */
    public static int bodySignalScore(String signals) {
        if (signals == null || signals.isBlank()) {
            return -1;
        }
        return BODY_WORDS.entrySet().stream()
                .filter(e -> signals.contains(e.getKey()))
                .map(Map.Entry::getValue)
                .findFirst()
                .orElse(70); // 未识别词按中性处理
    }

    private static final Map<String, Integer> BODY_WORDS = Map.ofEntries(
            Map.entry("很好", 95), Map.entry("无异常", 90), Map.entry("正常", 90),
            Map.entry("肩颈紧", 65), Map.entry("眼睛干", 60),
            Map.entry("头痛", 40), Map.entry("头晕", 35),
            Map.entry("胃不适", 45), Map.entry("痛经", 35),
            Map.entry("心慌", 30), Map.entry("胸闷", 30), Map.entry("胸痛", 20),
            Map.entry("没力气", 45), Map.entry("感冒", 40)
    );

    /** 情绪精力分 = 情绪词 40% + 精力 30% + 疲劳 30%，可用项归一化 */
    public static Double moodScore(String mood, Integer energy, Integer fatigue) {
        double sum = 0;
        double weight = 0;
        int m = moodWordScore(mood);
        if (m >= 0) {
            sum += 0.4 * m;
            weight += 0.4;
        }
        if (energy != null) {
            sum += 0.3 * energyScore(energy);
            weight += 0.3;
        }
        if (fatigue != null) {
            sum += 0.3 * fatigueScore(fatigue);
            weight += 0.3;
        }
        return weight == 0 ? null : sum / weight;
    }

    /** 总分：缺失维度按剩余权重归一化；无任何维度 → null（数据不足） */
    public static Double totalScore(Double sleep, Double activity, Double mood, Double body,
                                    double wSleep, double wActivity, double wMood, double wBody) {
        double sum = 0;
        double weight = 0;
        if (sleep != null) {
            sum += wSleep * sleep;
            weight += wSleep;
        }
        if (activity != null) {
            sum += wActivity * activity;
            weight += wActivity;
        }
        if (mood != null) {
            sum += wMood * mood;
            weight += wMood;
        }
        if (body != null) {
            sum += wBody * body;
            weight += wBody;
        }
        return weight == 0 ? null : sum / weight;
    }

    /** 完整度 = 可用维度权重之和 */
    public static double completeness(boolean hasSleep, boolean hasActivity, boolean hasMood, boolean hasBody,
                                     double wSleep, double wActivity, double wMood, double wBody) {
        double w = 0;
        w += hasSleep ? wSleep : 0;
        w += hasActivity ? wActivity : 0;
        w += hasMood ? wMood : 0;
        w += hasBody ? wBody : 0;
        return w;
    }

    /** 分档：偏低/平稳/较好 */
    public static String band(double total) {
        if (total < 55) {
            return "偏低";
        }
        if (total < 75) {
            return "平稳";
        }
        return "较好";
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}

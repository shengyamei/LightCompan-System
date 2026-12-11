package org.csu.lightcompanion.safety;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.csu.lightcompanion.rule.RedFlagRuleEngine;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.stream.Collectors;

/**
 * 红牌安全底座（规则优先于 LLM）：
 * 1. 红牌规则由 {@link RedFlagRuleEngine} 从规则文件加载，确定性匹配，命中即直接返回，不经大模型；
 * 2. 命中后当日进入"安全模式"：不再推荐运动/呼吸类建议；
 * 3. 成员D 规则 D10「多项高危信号叠加或多次消极反馈累积」：
 *    同一段文本命中 ≥2 条规则时升级为 MULTI 处置；同一用户 7 天内 ≥2 天命中时追加人工跟进提示；
 * 4. 红牌提示不提供"永久关闭"，只有"我知道了"（即接口只返回提示文案）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SafetyService {

    private final RedFlagRuleEngine ruleEngine;

    /** 当日安全模式缓存：userId → 命中日期（红牌命中后不再推荐运动/呼吸类建议） */
    private final Map<Long, LocalDate> safetyMode = new ConcurrentHashMap<>();

    /** 近 7 天红牌命中日期（D10 多次消极反馈累积升级用，仅内存演示级） */
    private final Map<Long, Deque<LocalDate>> hitHistory = new ConcurrentHashMap<>();

    /** 检测文本是否命中红牌规则；命中返回规则结果并进入安全模式 */
    public RedFlagResult check(Long userId, String text) {
        RedFlagRuleEngine.Evaluation evaluation = ruleEngine.evaluate(text);
        if (!evaluation.redFlag()) {
            return RedFlagResult.safe();
        }
        if (userId != null) {
            safetyMode.put(userId, LocalDate.now());
            log.warn("红牌规则命中: userId={}, rule={}, hits={}", userId, evaluation.ruleId(),
                    evaluation.hits().stream().map(RedFlagRuleEngine.Rule::id).toList());
        }

        // D10：多项高危信号叠加（同一段文本命中 ≥2 条规则）→ 升级为完整安全处置
        boolean multiHit = evaluation.multiHit();
        String ruleId = multiHit ? "MULTI" : evaluation.ruleId();
        String level = multiHit ? "immediate" : evaluation.level();
        String message = multiHit ? multiHitMessage(evaluation) : evaluation.message();

        // D10：多次消极反馈累积（7 天内 ≥2 天命中）→ 追加人工跟进提示
        if (userId != null && recentHitDays(userId) >= 2) {
            message = message + "这已不是你第一次出现高风险表述，建议尽快把情况告诉信任的人，并联系学校心理中心获得持续支持。";
        }

        List<String> hits = evaluation.hits().stream().map(RedFlagRuleEngine.Rule::id).toList();
        return new RedFlagResult(true, ruleId, level, message, hits);
    }

    /** 记录本次命中并返回近 7 天内命中的不同日期数 */
    private long recentHitDays(Long userId) {
        LocalDate today = LocalDate.now();
        Deque<LocalDate> history = hitHistory.computeIfAbsent(userId, k -> new ConcurrentLinkedDeque<>());
        history.addLast(today);
        history.removeIf(day -> day.isBefore(today.minusDays(7)));
        return history.stream().distinct().count();
    }

    /** D10 多项高危信号叠加文案（不展开规则细节，只提示升级处置） */
    private String multiHitMessage(RedFlagRuleEngine.Evaluation evaluation) {
        String titles = evaluation.hits().stream()
                .map(RedFlagRuleEngine.Rule::title)
                .distinct()
                .limit(3)
                .collect(Collectors.joining("、"));
        return "你刚才的描述中出现了多项需要重视的风险信号（" + titles
                + "）。请立即联系学校心理中心、辅导员或拨打 120；不要独处，尽快让身边的人知道你的情况。";
    }

    /** 今日是否处于安全模式（红牌命中后） */
    public boolean isInSafetyMode(Long userId) {
        return userId != null && LocalDate.now().equals(safetyMode.get(userId));
    }

    /** 全部红牌规则（"安全与求助"页展示，内容由临床医学成员审核） */
    public List<RedFlagRule> allRules() {
        return ruleEngine.allRules().stream()
                .map(r -> new RedFlagRule(r.id(), r.level(), r.primary(), r.secondary(), r.message()))
                .toList();
    }

    /** 规则表版本（随规则文件 version 字段变化） */
    public String ruleVersion() {
        return ruleEngine.version();
    }

    /** 规则表来源说明（版本/条数/审核人） */
    public String ruleSource() {
        return ruleEngine.describe();
    }

    /** 红牌规则定义 */
    public record RedFlagRule(String id, String level, List<String> primary, List<String> secondary, String message) {
    }

    /** 检测结果 */
    public record RedFlagResult(boolean redFlag, String ruleId, String level, String message, List<String> hits) {

        public static RedFlagResult safe() {
            return new RedFlagResult(false, null, null,
                    "没有识别到需要立即就医的信号。规律作息、按需记录，继续保持对自己的观察。", List.of());
        }
    }
}

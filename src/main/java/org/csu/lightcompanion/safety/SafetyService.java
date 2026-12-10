package org.csu.lightcompanion.safety;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 红牌安全底座（规则优先于 LLM）：
 * 1. 红牌规则表常驻服务端，确定性匹配，命中即直接返回，不经大模型；
 * 2. 命中后当日进入"安全模式"：不再推荐运动/呼吸类建议；
 * 3. 红牌提示不提供"永久关闭"，只有"我知道了"（即接口只返回提示文案）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SafetyService {

    /** 红牌规则：主词命中（任一）+ 次词命中（任一，可为空） */
    private static final List<RedFlagRule> RULES = List.of(
            new RedFlagRule("R1", "immediate", List.of("胸痛", "胸口疼", "胸口痛"), List.of(),
                    "胸口疼痛需要尽快就医确认原因。请立即就医或拨打 120，就医前停止剧烈活动。"),
            new RedFlagRule("R2", "immediate", List.of("心慌", "心悸", "心跳很快"), List.of("晕厥", "晕倒", "呼吸困难", "喘不上气"),
                    "心慌伴晕厥或呼吸困难是高危信号。请立即就医或拨打 120，不要独自行动。"),
            new RedFlagRule("R3", "immediate", List.of("胸闷"), List.of("呼吸困难", "喘不上气", "晕厥"),
                    "胸闷伴呼吸困难需要立即就医。请立即就医或拨打 120。"),
            new RedFlagRule("R4", "immediate", List.of("晕厥", "晕倒", "昏倒", "晕过去"), List.of(),
                    "晕厥需要尽快就医排查原因。请尽快就医，就医前不要单独行动。"),
            new RedFlagRule("R5", "immediate", List.of("自伤", "自杀", "不想活", "伤害自己", "结束生命"), List.of(),
                    "请立即联系学校心理中心、精神科急诊或拨打 120，并尽量不要独处。你现在最需要的是身边有人陪伴，这不是你一个人要扛的事。"),
            new RedFlagRule("R6", "immediate", List.of("情绪低落", "持续低落", "抑郁"), List.of("无价值", "活着没意思", "自伤", "伤害自己"),
                    "持续低落并出现自伤想法时，请立即联系学校心理中心、精神科急诊或拨打 120，不要独处。寻求帮助是有效的一步。"),
            new RedFlagRule("R7", "urgent", List.of("失眠", "睡不着", "入睡困难"), List.of("两周", "持续", "影响白天", "白天困"),
                    "若失眠持续两周以上且影响白天功能，建议就医或联系心理支持，不必一个人硬扛。"),
            new RedFlagRule("R8", "urgent", List.of("头痛"), List.of("剧烈", "突然", "呕吐", "越来越重"),
                    "剧烈或突然加重的头痛需要尽快就医排查。请尽快就医。"),
            new RedFlagRule("R9", "urgent", List.of("腹痛"), List.of("剧烈", "持续", "黑便", "便血"),
                    "剧烈或持续腹痛需要尽快就医排查。请尽快就医，就医前暂不进食刺激性食物。"),
            new RedFlagRule("R10", "urgent", List.of("心慌", "心悸"), List.of(),
                    "心慌可先坐下休息、缓慢呼吸，回顾近 24 小时咖啡因与睡眠。若不缓解或反复出现，建议就医检查。")
    );

    /** 当日安全模式缓存：userId → 命中日期（红牌命中后不再推荐运动/呼吸类建议） */
    private final Map<Long, LocalDate> safetyMode = new ConcurrentHashMap<>();

    /** 检测文本是否命中红牌规则；命中返回规则结果并进入安全模式 */
    public RedFlagResult check(Long userId, String text) {
        if (text == null || text.isBlank()) {
            return RedFlagResult.safe();
        }
        for (RedFlagRule rule : RULES) {
            if (hit(rule, text)) {
                if (userId != null) {
                    safetyMode.put(userId, LocalDate.now());
                    log.warn("红牌规则命中: userId={}, rule={}", userId, rule.id());
                }
                return new RedFlagResult(true, rule.id(), rule.level(), rule.message());
            }
        }
        return RedFlagResult.safe();
    }

    /** 今日是否处于安全模式（红牌命中后） */
    public boolean isInSafetyMode(Long userId) {
        return userId != null && LocalDate.now().equals(safetyMode.get(userId));
    }

    public List<RedFlagRule> allRules() {
        return RULES;
    }

    private boolean hit(RedFlagRule rule, String text) {
        boolean primary = rule.primary().stream().anyMatch(text::contains);
        if (!primary) {
            return false;
        }
        return rule.secondary().isEmpty() || rule.secondary().stream().anyMatch(text::contains);
    }

    /** 红牌规则定义 */
    public record RedFlagRule(String id, String level, List<String> primary, List<String> secondary, String message) {
    }

    /** 检测结果 */
    public record RedFlagResult(boolean redFlag, String ruleId, String level, String message) {

        public static RedFlagResult safe() {
            return new RedFlagResult(false, null, null,
                    "没有识别到需要立即就医的信号。规律作息、按需记录，继续保持对自己的观察。");
        }
    }
}

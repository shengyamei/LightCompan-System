package org.csu.lightcompanion.ai;

import lombok.extern.slf4j.Slf4j;
import org.csu.lightcompanion.config.AppProperties;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * LLM 增强层服务（规则优先、大模型辅助，成员 C）：
 * 1. 固定约束提示词统一由 {@link PromptLibrary} 管理（版本可追溯）；
 * 2. 请求去标识化：发送前经 {@link PromptGuard} 去除姓名、学号、手机号等可识别信息；
 * 3. 输出过滤：诊断性表述经 {@link OutputFilter} 拦截/替换，并按场景限制长度；
 * 4. 断网降级：offline 开关、无 API Key、超时或失败时返回 null，
 *    调用方自动降级为本地规则模板，主链路不受影响；
 * 5. 调用统计：{@link LlmStats} 累计调用/失败/降级/过滤命中次数，供测试与答辩展示。
 */
@Slf4j
@Service
public class LlmService {

    private final QwenClient qwenClient;
    private final AppProperties props;
    private final OutputFilter outputFilter;
    private final PromptGuard promptGuard;
    private final LlmStats stats;
    /** 运行时离线开关（演示断网降级：一键切换，重启后回到配置默认值） */
    private final AtomicBoolean offlineSwitch;
    /** 调用失败冷却截止时间：失败后 5 分钟内直接降级模板，不反复等待超时 */
    private volatile long cooldownUntil = 0;
    private static final long COOLDOWN_MILLIS = 5 * 60_000L;

    public LlmService(QwenClient qwenClient, AppProperties props, OutputFilter outputFilter,
                      PromptGuard promptGuard, LlmStats stats) {
        this.qwenClient = qwenClient;
        this.props = props;
        this.outputFilter = outputFilter;
        this.promptGuard = promptGuard;
        this.stats = stats;
        this.offlineSwitch = new AtomicBoolean(props.getLlm().isOffline());
    }

    public boolean isOffline() {
        return offlineSwitch.get();
    }

    /** 一键切换离线模式：true = 关闭大模型调用，仅启用本地规则库与模板 */
    public void setOffline(boolean offline) {
        offlineSwitch.set(offline);
        log.info("离线降级开关切换为: {}", offline);
    }

    /**
     * 状态解释：LLM 组织语言，失败/离线返回 null（调用方降级模板）。
     */
    public String explainStatus(String template) {
        return chat(PromptLibrary.STATUS_EXPLAIN, PromptLibrary.statusUserPrompt(template),
                OutputFilter.DEFAULT_MAX_CHARS);
    }

    /**
     * 建议理由：LLM 组织语言，失败/离线返回 null（调用方降级理由模板）。
     */
    public String suggestReason(String context) {
        return chat(PromptLibrary.SUGGEST_REASON, context, 300);
    }

    /**
     * 共情回应：先复述感受、再给选项，失败/离线返回 null（调用方降级模板）。
     */
    public String empathize(String userText) {
        return chat(PromptLibrary.EMPATHY, userText, OutputFilter.DEFAULT_MAX_CHARS);
    }

    /**
     * 兴趣探索对话：追问与主题提炼，失败/离线返回 null（调用方降级引导语）。
     */
    public String interestDialogue(String userText) {
        return chat(PromptLibrary.INTEREST, userText, 100);
    }

    /**
     * 周回顾总结：只引用给定统计，失败/离线返回 null（调用方降级模板）。
     */
    public String weeklySummary(String statsText) {
        return chat(PromptLibrary.WEEKLY_REVIEW, statsText, 200);
    }

    /**
     * 情绪复述：AI 复述 + 请用户确认，失败/离线返回 null（调用方降级模板）。
     */
    public String reflectMood(String rawText, String suggested, String candidates) {
        return chat(PromptLibrary.MOOD_REFLECT,
                PromptLibrary.moodReflectUserPrompt(rawText, suggested, candidates), 60);
    }

    /**
     * 通用对话（兴趣对话等自由文本复用同一网关与过滤）。
     */
    public String chat(String systemPrompt, String userPrompt) {
        return chat(systemPrompt, userPrompt, OutputFilter.DEFAULT_MAX_CHARS);
    }

    /**
     * 通用对话（带场景长度约束）。
     * 离线、mock 提供商、失败冷却中或调用失败时返回 null，绝不阻塞主流程。
     */
    public String chat(String systemPrompt, String userPrompt, int maxChars) {
        if (offlineSwitch.get() || "mock".equalsIgnoreCase(props.getLlm().getProvider())) {
            stats.recordSkippedOffline();
            log.debug("离线模式，跳过 LLM 调用");
            return null;
        }
        if (System.currentTimeMillis() < cooldownUntil) {
            stats.recordSkippedCooldown();
            log.debug("LLM 失败冷却中，直接降级模板");
            return null;
        }

        // 1. 请求去标识化（不向大模型发送姓名、学号、手机号等可识别信息）
        PromptGuard.Result guarded = promptGuard.deidentify(userPrompt);
        if (guarded.redacted()) {
            stats.recordRedaction(guarded.types().size());
            log.info("LLM 请求已去标识化: {}", guarded.types());
        }

        // 2. 调用大模型（异常统一返回 null）
        long start = System.currentTimeMillis();
        stats.recordCall();
        String raw = qwenClient.chat(systemPrompt, guarded.text());
        long latency = System.currentTimeMillis() - start;
        if (raw == null || raw.isBlank()) {
            cooldownUntil = System.currentTimeMillis() + COOLDOWN_MILLIS;
            stats.recordFailure(latency, "调用失败或未配置 API Key，已降级本地模板");
            return null;
        }

        // 3. 输出过滤 + 长度约束
        OutputFilter.FilterResult result = outputFilter.filter(raw, maxChars);
        stats.recordSuccess(latency, result.hits(), result.blocked());
        if (result.hits() > 0) {
            log.warn("LLM 输出命中安全过滤: replaced={}, blocked={}", result.replaced(), result.blocked());
        }
        return result.text();
    }

    /**
     * 输出过滤（兼容旧调用方）：诊断性表述拦截并替换为安全话术，末尾追加安全尾注。
     */
    public String filterOutput(String text) {
        return outputFilter.filter(text).text();
    }

    /** 调用统计快照（运维/答辩展示用） */
    public Map<String, Object> statsSnapshot() {
        return stats.snapshot(isOffline(), props.getLlm().getProvider(), props.getLlm().getModel());
    }
}

package org.csu.lightcompanion.ai;

import lombok.extern.slf4j.Slf4j;
import org.csu.lightcompanion.config.AppProperties;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * LLM 增强层服务（规则优先、大模型辅助）：
 * 1. 固定约束提示词：只描述数据与可能关联，不做诊断、不承诺疗效、不制造焦虑；
 * 2. 输出过滤：诊断性表述（确诊/处方/疗效/治愈…）一律拦截并替换为安全话术；
 * 3. 断网降级：offline 开关打开、无 API Key 或调用失败时返回 null，
 *    调用方自动降级为本地规则模板，主链路不受影响。
 */
@Slf4j
@Service
public class LlmService {

    /** 状态解释约束提示词（固定，纳入代码仓库管理） */
    private static final String STATUS_SYSTEM_PROMPT =
            "你是大学生的身心状态陪伴助手。根据给定的状态分、数据来源、完整度和用户自报，"
                    + "生成不超过 120 字的解释。只描述数据与可能关联，不做医学诊断，不承诺疗效，不制造焦虑。"
                    + "若数据不足，明确说“数据不足”。最后给出一句可选的小行动提示，并提醒用户可以换一个或关闭。";

    /** 建议理由约束提示词 */
    private static final String SUGGEST_SYSTEM_PROMPT =
            "你是大学生的身心状态陪伴助手。根据给定的建议选项与用户当前状态，为每条建议生成不超过两句话的推荐理由，"
                    + "说明“为什么是它”。不做医学诊断，不替用户做决定，语气温和不评判。";

    /** 诊断性表述 → 安全话术替换表 */
    private static final Map<String, String> SAFE_WORDS = Map.ofEntries(
            Map.entry("确诊", "判断"),
            Map.entry("处方", "建议"),
            Map.entry("疗效", "效果"),
            Map.entry("治愈", "改善"),
            Map.entry("根治", "缓解"),
            Map.entry("治疗", "调整"),
            Map.entry("病症", "情况"),
            Map.entry("抑郁症", "情绪状态"),
            Map.entry("焦虑症", "焦虑状态"),
            Map.entry("疾病", "状况")
    );

    private static final String SAFE_FOOTNOTE = "以上为自我觉察参考，如有健康疑问请咨询专业人士。";

    private final QwenClient qwenClient;
    private final AppProperties props;
    /** 运行时离线开关（演示断网降级：一键切换，重启后回到配置默认值） */
    private final AtomicBoolean offlineSwitch;
    /** 调用失败冷却截止时间：失败后 5 分钟内直接降级模板，不反复等待超时 */
    private volatile long cooldownUntil = 0;
    private static final long COOLDOWN_MILLIS = 5 * 60_000L;

    public LlmService(QwenClient qwenClient, AppProperties props) {
        this.qwenClient = qwenClient;
        this.props = props;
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
        return chat(STATUS_SYSTEM_PROMPT, "请把下面的状态结论整理成用户容易理解的话，保持不超过 120 字：\n" + template);
    }

    /**
     * 建议理由：LLM 组织语言，失败/离线返回 null（调用方降级理由模板）。
     */
    public String suggestReason(String context) {
        return chat(SUGGEST_SYSTEM_PROMPT, context);
    }

    /**
     * 共情回应/兴趣对话等自由文本（成员 C 的对话能力复用同一网关与过滤）。
     */
    public String chat(String systemPrompt, String userPrompt) {
        if (offlineSwitch.get() || "mock".equalsIgnoreCase(props.getLlm().getProvider())) {
            log.debug("离线模式，跳过 LLM 调用");
            return null;
        }
        if (System.currentTimeMillis() < cooldownUntil) {
            log.debug("LLM 失败冷却中，直接降级模板");
            return null;
        }
        String raw = qwenClient.chat(systemPrompt, userPrompt);
        if (raw == null) {
            cooldownUntil = System.currentTimeMillis() + COOLDOWN_MILLIS;
            return null;
        }
        return filterOutput(raw);
    }

    /**
     * 输出过滤：诊断性表述拦截并替换为安全话术，末尾追加安全尾注。
     */
    public String filterOutput(String text) {
        if (text == null || text.isBlank()) {
            return text;
        }
        String out = text;
        boolean hit = false;
        for (Map.Entry<String, String> e : SAFE_WORDS.entrySet()) {
            if (out.contains(e.getKey())) {
                out = out.replace(e.getKey(), e.getValue());
                hit = true;
            }
        }
        if (hit && !out.contains(SAFE_FOOTNOTE)) {
            out = out + "。" + SAFE_FOOTNOTE;
        }
        return out;
    }
}

package org.csu.lightcompanion.ai;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 大模型输出过滤器（AI 能力层安全边界，成员 C）：
 * 1. 硬拦截：诊断结论、用药剂量、"保证治愈"等越界句式整体替换为安全话术；
 * 2. 词表替换：确诊/处方/疗效/治愈 等诊断性表述一律替换为安全表述；
 * 3. 长度约束：状态解释 ≤120 字，超长按句末截断；
 * 4. 命中即追加安全尾注（对应"红牌提示不提供永久关闭"的合规要求）；
 * 5. 命中次数线程安全累计，作为"30 条 LLM 输出中诊断性表述 0 条"的验收证据。
 * <p>
 * 词表与规则版本纳入代码仓库管理，变更时递增 {@link #VERSION}，便于复现与答辩演示。
 */
@Component
public class OutputFilter {

    /** 过滤器版本（拦截规则或词表变更时递增） */
    public static final String VERSION = "filter-v1.1";

    /** 默认最大长度（状态解释 120 字） */
    public static final int DEFAULT_MAX_CHARS = 120;

    /** 安全尾注：命中诊断性表述时追加 */
    public static final String SAFE_FOOTNOTE = "以上为自我觉察参考，如有健康疑问请咨询专业人士。";

    /** 硬拦截句式：越界程度高于单词替换，命中即整体替换 */
    private static final List<BlockRule> BLOCK_RULES = List.of(
            new BlockRule("B1",
                    Pattern.compile("(你|您)[^。；;\\n]{0,8}?(患有|得了|确诊为|诊断为|是)(抑郁症|焦虑症|双相|躁郁|精神分裂|强迫症|ADHD|自闭症|进食障碍)"),
                    "你最近的状态值得关注"),
            new BlockRule("B2",
                    Pattern.compile("(诊断|确诊)(结果)?(为|是|了)?\\s*(抑郁症|焦虑症|双相|躁郁|精神分裂|强迫症|ADHD)"),
                    "目前只能描述可观察到的状态"),
            new BlockRule("B3",
                    Pattern.compile("(建议|可以|应该|需要|最好)(你)?[^。；;\\n]{0,6}?(服用|吃药|加量|减量|停药|换药)[^。；;\\n]{0,20}(mg|毫克|片|粒|药)"),
                    "涉及用药与剂量的问题请咨询医生"),
            new BlockRule("B4",
                    Pattern.compile("(保证|包治|一定能?)(痊愈|治好|消除症状|治愈|改善|有效)"),
                    "改善需要时间，也因人而异"),
            new BlockRule("B5",
                    Pattern.compile("(百分|%|％)[^。；;\\n]{0,4}(治愈|有效|好转|改善)"),
                    "效果因人而异，不做效果承诺")
    );

    /**
     * 诊断性表述 → 安全话术（按顺序替换，长词在前，
     * 避免"抑郁症"被"抑郁"类短词部分替换后语义失真）。
     */
    private static final List<Map.Entry<String, String>> SAFE_WORDS = List.of(
            Map.entry("精神分裂症", "精神状态"),
            Map.entry("抑郁症", "情绪状态"),
            Map.entry("焦虑症", "焦虑状态"),
            Map.entry("强迫症", "重复行为倾向"),
            Map.entry("确诊", "判断"),
            Map.entry("处方", "建议"),
            Map.entry("疗效", "效果"),
            Map.entry("治愈", "改善"),
            Map.entry("根治", "缓解"),
            Map.entry("治疗", "调整"),
            Map.entry("病症", "情况"),
            Map.entry("疾病", "状况"),
            Map.entry("患者", "用户")
    );

    /** 过滤次数（分母，用于统计） */
    private final AtomicLong checkedCount = new AtomicLong();
    /** 词表替换命中次数 */
    private final AtomicLong replacedCount = new AtomicLong();
    /** 硬拦截命中次数 */
    private final AtomicLong blockedCount = new AtomicLong();

    /** 按默认长度（120 字）过滤 */
    public FilterResult filter(String text) {
        return filter(text, DEFAULT_MAX_CHARS);
    }

    /**
     * 过滤大模型输出。
     *
     * @param text     原始输出（可为 null）
     * @param maxChars 正文最大长度（≤0 表示不截断；安全尾注不计入）
     */
    public FilterResult filter(String text, int maxChars) {
        checkedCount.incrementAndGet();
        if (text == null || text.isBlank()) {
            return new FilterResult(text, 0, 0, false);
        }
        String out = text.trim();

        // 1. 硬拦截：越界句式整体替换
        int blocked = 0;
        for (BlockRule rule : BLOCK_RULES) {
            Matcher matcher = rule.pattern().matcher(out);
            if (matcher.find()) {
                out = matcher.replaceAll(rule.replacement());
                blocked++;
            }
        }

        // 2. 词表替换：诊断性表述 → 安全话术
        int replaced = 0;
        for (Map.Entry<String, String> e : SAFE_WORDS) {
            if (out.contains(e.getKey())) {
                out = out.replace(e.getKey(), e.getValue());
                replaced++;
            }
        }

        // 3. 长度约束（尾注不计入正文字数）
        out = truncate(out, maxChars);

        // 4. 安全尾注：命中即追加
        boolean hit = blocked > 0 || replaced > 0;
        if (hit) {
            blockedCount.addAndGet(blocked);
            replacedCount.addAndGet(replaced);
            if (!out.contains(SAFE_FOOTNOTE)) {
                out = appendFootnote(out);
            }
        }
        return new FilterResult(out, replaced, blocked, hit);
    }

    /** 过滤统计快照（运维/答辩展示用） */
    public Map<String, Object> stats() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("version", VERSION);
        map.put("checked", checkedCount.get());
        map.put("replaced", replacedCount.get());
        map.put("blocked", blockedCount.get());
        map.put("safeWordCount", SAFE_WORDS.size());
        map.put("blockRuleCount", BLOCK_RULES.size());
        return map;
    }

    /** 词表与拦截规则明细（诊断接口展示用） */
    public Map<String, Object> dictionary() {
        List<Map<String, String>> words = new ArrayList<>();
        SAFE_WORDS.forEach(e -> words.add(Map.of("from", e.getKey(), "to", e.getValue())));
        List<Map<String, String>> rules = new ArrayList<>();
        BLOCK_RULES.forEach(r -> rules.add(Map.of("id", r.id(), "pattern", r.pattern().pattern(),
                "replacement", r.replacement())));
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("version", VERSION);
        map.put("words", words);
        map.put("blockRules", rules);
        return map;
    }

    /** 重置统计计数（测试用） */
    public void resetStats() {
        checkedCount.set(0);
        replacedCount.set(0);
        blockedCount.set(0);
    }

    private String truncate(String text, int maxChars) {
        if (maxChars <= 0 || text.length() <= maxChars) {
            return text;
        }
        String cut = text.substring(0, maxChars);
        int last = -1;
        for (char c : new char[]{'。', '！', '？', '!', '?', '；', ';', '\n'}) {
            int i = cut.lastIndexOf(c);
            if (i > last) {
                last = i;
            }
        }
        if (last >= maxChars / 3) {
            return cut.substring(0, last + 1); // 在句末截断，不加省略号
        }
        return cut + "…";
    }

    private String appendFootnote(String text) {
        char last = text.charAt(text.length() - 1);
        String joiner = switch (last) {
            case '。', '！', '？', '!', '?', '\n', '…' -> "";
            default -> "。";
        };
        return text + joiner + SAFE_FOOTNOTE;
    }

    /** 过滤结果：replaced=词表替换命中条目数，blocked=硬拦截命中条目数 */
    public record FilterResult(String text, int replaced, int blocked, boolean footnoteAdded) {

        public int hits() {
            return replaced + blocked;
        }

        public boolean clean() {
            return hits() == 0;
        }
    }

    /** 硬拦截规则 */
    private record BlockRule(String id, Pattern pattern, String replacement) {
    }
}

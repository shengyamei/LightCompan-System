package org.csu.lightcompanion.ai;

import lombok.RequiredArgsConstructor;
import org.csu.lightcompanion.preference.PreferenceService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 情绪校准服务（偏好学习，成员 C）：
 * 流程 = 用户自报口语 → 规则词表初判 → AI 复述请用户确认/纠正 → 连续 3 次同类纠正后
 * 调整该用户的个人词典（写入 user_profile.preference_weights.moodDict）。
 * <p>
 * 约束：不做摄像头/语音情绪识别，只基于自报文本；一次纠正不改变结论；
 * 个人词典只用于复述候选词，不参与状态分的医学解释。
 */
@Service
@RequiredArgsConstructor
public class MoodCalibrationService {

    /** 连续同类纠正次数阈值：达到后个人词典生效 */
    public static final int CONFIRM_THRESHOLD = 3;

    /** 标准情绪标签（与前端 10 秒记录表单一致） */
    public static final List<String> MOOD_LABELS = List.of("开心", "平静", "一般", "疲惫", "烦闷", "低落", "焦虑");

    /** 规则词表：口语关键词 → 情绪标签（个人词典未命中时使用） */
    private static final Map<String, List<String>> LEXICON = buildLexicon();

    private final PreferenceService preferenceService;

    /**
     * 规则初判 + 个人词典匹配：返回复述候选，供 AI 组织复述语句。
     */
    public ReflectResult reflect(Long userId, String text) {
        String raw = text == null ? "" : text.trim();
        Map<String, Object> dict = preferenceService.getMoodDict(userId);
        Map<String, Object> confirmed = asMap(dict.get("confirmed"));

        // 1. 个人词典优先：用户确认过的说法按个人理解映射
        String suggested = null;
        String source = "rule";
        for (Map.Entry<String, Object> e : confirmed.entrySet()) {
            if (!e.getKey().isBlank() && raw.contains(e.getKey()) && e.getValue() != null) {
                suggested = String.valueOf(e.getValue());
                source = "personal";
                break;
            }
        }

        // 2. 规则词表打分：命中关键词最多的标签胜出
        Map<String, Integer> scores = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> e : LEXICON.entrySet()) {
            int hit = 0;
            for (String keyword : e.getValue()) {
                if (raw.contains(keyword)) {
                    hit++;
                }
            }
            if (hit > 0) {
                scores.put(e.getKey(), hit);
            }
        }
        if (suggested == null && !scores.isEmpty()) {
            suggested = scores.entrySet().stream()
                    .max(Map.Entry.comparingByValue())
                    .map(Map.Entry::getKey)
                    .orElse(null);
        }

        // 3. 候选标签：命中标签优先，最多 3 个；全部未命中时给常用标签
        Set<String> candidates = new LinkedHashSet<>();
        if (suggested != null) {
            candidates.add(suggested);
        }
        scores.entrySet().stream()
                .sorted((a, b) -> Integer.compare(b.getValue(), a.getValue()))
                .map(Map.Entry::getKey)
                .forEach(candidates::add);
        if (candidates.isEmpty()) {
            candidates.addAll(List.of("疲惫", "烦闷", "低落"));
        }
        List<String> top = new ArrayList<>(candidates);
        if (top.size() > 3) {
            top = new ArrayList<>(top.subList(0, 3));
        }
        return new ReflectResult(raw, suggested, List.copyOf(top), source, true);
    }

    /**
     * 用户确认/纠正情绪标签：连续 3 次同类纠正后写入个人词典。
     *
     * @param rawText 用户原始说法（作为个人词典的触发词）
     * @param mood    用户确认的情绪标签
     */
    public ConfirmResult confirm(Long userId, String rawText, String mood) {
        String keyword = normalizeKeyword(rawText);
        String label = normalizeLabel(mood);
        Map<String, Object> dict = preferenceService.getMoodDict(userId);
        Map<String, Object> corrections = asMap(dict.get("corrections"));
        Map<String, Object> confirmed = asMap(dict.get("confirmed"));

        Map<String, Object> entry = asMap(corrections.get(keyword));
        String lastMood = entry.get("lastMood") == null ? null : String.valueOf(entry.get("lastMood"));
        int count = label.equals(lastMood) ? intValue(entry.get("count")) + 1 : 1;

        Map<String, Object> next = new LinkedHashMap<>();
        next.put("lastMood", label);
        next.put("count", count);
        corrections.put(keyword, next);

        boolean effective = count >= CONFIRM_THRESHOLD;
        String message;
        if (effective) {
            confirmed.put(keyword, label);
            message = "已记住：以后你说“" + keyword + "”时按“" + label + "”理解。";
        } else {
            message = "已记录（第 " + count + "/" + CONFIRM_THRESHOLD + " 次）。连续 " + CONFIRM_THRESHOLD
                    + " 次确认同一理解后，会自动加入你的个人词典。";
        }

        Map<String, Object> nextDict = new LinkedHashMap<>();
        nextDict.put("corrections", corrections);
        nextDict.put("confirmed", confirmed);
        preferenceService.saveMoodDict(userId, nextDict);

        return new ConfirmResult(keyword, label, count, effective, message);
    }

    /** 个人词典只读视图（前端"我的"页展示，可删除由客户端后续扩展） */
    public Map<String, Object> dictionary(Long userId) {
        Map<String, Object> dict = preferenceService.getMoodDict(userId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("corrections", asMap(dict.get("corrections")));
        result.put("confirmed", asMap(dict.get("confirmed")));
        result.put("threshold", CONFIRM_THRESHOLD);
        return result;
    }

    /** 候选标签字符串（复述模板用） */
    public String candidateText(List<String> candidates) {
        return String.join("、", candidates);
    }

    private String normalizeKeyword(String rawText) {
        if (rawText == null) {
            return "";
        }
        String keyword = rawText.trim()
                .replaceAll("^[\\p{Punct}，。！？、；：“”‘’（）【】…]+", "")
                .replaceAll("[\\p{Punct}，。！？、；：“”‘’（）【】…]+$", "")
                .replaceAll("\\s+", "");
        return keyword.length() > 20 ? keyword.substring(0, 20) : keyword;
    }

    private String normalizeLabel(String mood) {
        if (mood == null || mood.isBlank()) {
            return "一般";
        }
        String label = mood.trim();
        return MOOD_LABELS.contains(label) ? label : "一般";
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> asMap(Object value) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (value instanceof Map<?, ?> m) {
            m.forEach((k, v) -> result.put(String.valueOf(k), v));
        }
        return result;
    }

    private int intValue(Object value) {
        return value instanceof Number n ? n.intValue() : 0;
    }

    private static Map<String, List<String>> buildLexicon() {
        Map<String, List<String>> map = new LinkedHashMap<>();
        map.put("疲惫", List.of("累", "疲惫", "没力气", "脑子像浆糊", "转不动", "起不来", "困", "熬不动"));
        map.put("烦闷", List.of("烦", "烦闷", "焦躁", "火大", "憋", "静不下来"));
        map.put("低落", List.of("低落", "没意思", "提不起劲", "空", "想哭", "没动力", "丧"));
        map.put("焦虑", List.of("焦虑", "紧张", "担心", "慌", "睡不好", "担心考试"));
        map.put("开心", List.of("开心", "挺好", "不错", "轻松", "有精神", "兴奋"));
        map.put("平静", List.of("平静", "安稳", "放松", "还行", "挺稳"));
        map.put("一般", List.of("一般", "就那样", "没感觉"));
        return map;
    }

    /** 规则初判结果：suggestedMood 可为 null（未识别） */
    public record ReflectResult(String rawText, String suggestedMood, List<String> candidates,
                                String source, boolean needConfirm) {
    }

    /** 确认结果：effective=true 表示已写入个人词典 */
    public record ConfirmResult(String keyword, String mood, int consecutiveCount, boolean effective,
                                String message) {
    }
}

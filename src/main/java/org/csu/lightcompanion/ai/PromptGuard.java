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
 * 提示词守卫（LLM 请求去标识化，成员 C）：
 * 发送大模型前去除姓名、学号、手机号、邮箱、证件号等可识别信息，
 * 对应架构说明书"LLM 请求去标识化（不发送姓名、学号、手机号）"的合规要求。
 * 只替换请求文本，不改变本地存储；所有脱敏动作计数用于审计与答辩展示。
 */
@Component
public class PromptGuard {

    /** 守卫版本（脱敏规则变更时递增） */
    public static final String VERSION = "guard-v1.0";

    private static final Pattern PHONE = Pattern.compile("(?<!\\d)1[3-9]\\d{9}(?!\\d)");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+");
    private static final Pattern ID_CARD = Pattern.compile("(?<!\\d)\\d{17}[\\dXx](?!\\d)");
    private static final Pattern STUDENT_NO = Pattern.compile("(学号|工号|学籍号)\\s*[:：]?\\s*[A-Za-z0-9]{4,20}");
    private static final Pattern NAME = Pattern.compile("(我叫|我的名字是|姓名\\s*[:：])\\s*[\\u4e00-\\u9fa5]{2,4}");

    private final AtomicLong redactedCount = new AtomicLong();

    /**
     * 去标识化：返回脱敏后文本与命中类型列表。
     */
    public Result deidentify(String text) {
        if (text == null || text.isBlank()) {
            return new Result(text, List.of());
        }
        List<String> hits = new ArrayList<>();
        String out = text;
        out = replace(out, PHONE, "[手机号已隐藏]", "手机号", hits);
        out = replace(out, EMAIL, "[邮箱已隐藏]", "邮箱", hits);
        out = replace(out, ID_CARD, "[证件号已隐藏]", "证件号", hits);
        out = replace(out, STUDENT_NO, "学号[已隐藏]", "学号", hits);
        out = replace(out, NAME, "我叫[已隐藏]", "姓名", hits);
        if (!hits.isEmpty()) {
            redactedCount.incrementAndGet();
        }
        return new Result(out, List.copyOf(hits));
    }

    /** 脱敏统计（运维/答辩展示用） */
    public Map<String, Object> stats() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("version", VERSION);
        map.put("redactedRequests", redactedCount.get());
        return map;
    }

    private String replace(String text, Pattern pattern, String replacement, String type, List<String> hits) {
        Matcher matcher = pattern.matcher(text);
        if (matcher.find()) {
            hits.add(type);
            return matcher.replaceAll(replacement);
        }
        return text;
    }

    /** 脱敏结果：text=脱敏后文本，types=命中的可识别信息类型 */
    public record Result(String text, List<String> types) {

        public boolean redacted() {
            return !types.isEmpty();
        }
    }
}

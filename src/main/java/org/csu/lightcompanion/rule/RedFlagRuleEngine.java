package org.csu.lightcompanion.rule;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.InputStream;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 红牌规则引擎（规则优先于 LLM，成员 C）：
 * 1. 规则外部化：从 classpath:rules/redflag-rules.json 加载，规则版本与审核人随文件管理，
 *    临床医学成员可独立维护文案与证据，不需要改代码；
 * 2. 确定性匹配：主词命中（任一）且次词命中（任一）才触发，immediate 规则优先于 urgent；
 * 3. 归一化：去除空白、全角转半角，兼容"胸 痛"这类输入；
 * 4. 否定识别：命中词前 4 字内出现否定词（没有/不/未/否认…）时不触发，
 *    并排除"不错/不小心"等非否定用法，降低误报；
 * 5. 多信号叠加：evaluateAll 返回文本命中的全部规则（按优先级排序），
 *    供 SafetyService 实现成员D 规则 D10「多项高危信号叠加」聚合判定；
 * 6. 加载失败直接拒绝启动：规则是安全底座，不允许静默降级为"无规则"。
 */
@Slf4j
@Component
public class RedFlagRuleEngine {

    private static final String RESOURCE = "rules/redflag-rules.json";

    /** 规则表版本（随文件 version 字段变化） */
    private final String version;
    /** 规则表最近更新时间 */
    private final String updatedAt;
    /** 规则审核人（临床医学成员） */
    private final String reviewer;
    /** 触发后高优先级规则优先：immediate > urgent */
    private final List<Rule> rules;
    private final List<String> negationWords;
    private final List<String> falseNegations;

    public RedFlagRuleEngine(ObjectMapper objectMapper) {
        JsonNode root = load(objectMapper);
        this.version = root.path("version").asText("redflag-v1.0");
        this.updatedAt = root.path("updatedAt").asText(LocalDate.now().toString());
        this.reviewer = root.path("reviewer").asText("未标注");
        this.negationWords = textList(root.path("negationWords"));
        this.falseNegations = textList(root.path("falseNegations"));

        List<Rule> parsed = new ArrayList<>();
        for (JsonNode node : root.path("rules")) {
            List<String> primary = textList(node.path("primary"));
            if (primary.isEmpty()) {
                throw new IllegalStateException("红牌规则 " + node.path("id").asText() + " 缺少主词");
            }
            parsed.add(new Rule(
                    node.path("id").asText(),
                    node.path("level").asText("urgent"),
                    node.path("category").asText("general"),
                    node.path("title").asText(""),
                    primary,
                    textList(node.path("secondary")),
                    node.path("message").asText()));
        }
        if (parsed.isEmpty()) {
            throw new IllegalStateException("红牌规则表为空，拒绝启动: " + RESOURCE);
        }
        parsed.sort(Comparator.comparingInt(r -> "immediate".equals(r.level()) ? 0 : 1));
        this.rules = List.copyOf(parsed);
        log.info("红牌规则引擎已加载: version={}, rules={}", version, rules.size());
    }

    /**
     * 检测文本是否命中红牌规则（命中即返回规则，调用方直接返回安全提示，不再经过大模型）。
     * 多条命中时返回优先级最高（immediate 优先、文件顺序在前）的一条。
     */
    public Evaluation evaluate(String text) {
        List<Rule> hits = evaluateAll(text);
        return hits.isEmpty() ? Evaluation.safe() : new Evaluation(true, hits.get(0), hits);
    }

    /**
     * 返回文本命中的全部规则（按优先级排序，可能为空）。
     * 用于"多项高危信号叠加"判定：同一段文本命中 ≥2 条不同规则时由安全服务升级处置。
     */
    public List<Rule> evaluateAll(String text) {
        String normalized = normalize(text);
        if (normalized.isEmpty()) {
            return List.of();
        }
        List<Rule> hits = new ArrayList<>();
        for (Rule rule : rules) {
            if (matches(rule, normalized)) {
                hits.add(rule);
            }
        }
        return List.copyOf(hits);
    }

    public List<Rule> allRules() {
        return rules;
    }

    public String version() {
        return version;
    }

    public String updatedAt() {
        return updatedAt;
    }

    public String reviewer() {
        return reviewer;
    }

    /** 规则表元信息（诊断/答辩展示用） */
    public String describe() {
        return "version=" + version + ", rules=" + rules.size() + ", reviewer=" + reviewer;
    }

    private boolean matches(Rule rule, String text) {
        boolean primaryHit = rule.primary().stream().anyMatch(kw -> containsNonNegated(text, normalize(kw)));
        if (!primaryHit) {
            return false;
        }
        if (rule.secondary().isEmpty()) {
            return true;
        }
        return rule.secondary().stream().anyMatch(kw -> containsNonNegated(text, normalize(kw)));
    }

    /** 关键词存在且未被否定 */
    private boolean containsNonNegated(String text, String keyword) {
        int index = text.indexOf(keyword);
        while (index >= 0) {
            if (!negatedBefore(text, index)) {
                return true;
            }
            index = text.indexOf(keyword, index + keyword.length());
        }
        return false;
    }

    /** 命中词前 4 字内是否出现否定表述（排除"不错/不小心"等非否定用法） */
    private boolean negatedBefore(String text, int keywordIndex) {
        String before = text.substring(Math.max(0, keywordIndex - 4), keywordIndex);
        for (String falseNegation : falseNegations) {
            before = before.replace(falseNegation, "");
        }
        for (String negation : negationWords) {
            if (before.contains(negation)) {
                return true;
            }
        }
        return false;
    }

    /** 归一化：去空白 + 全角转半角 + 小写（只用于匹配，不改动原始输入） */
    static String normalize(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            if (Character.isWhitespace(c) || c == '\u3000') {
                continue;
            }
            if (c >= '\uFF01' && c <= '\uFF5E') {
                sb.append((char) (c - 0xFEE0));
            } else {
                sb.append(c);
            }
        }
        return sb.toString().toLowerCase(Locale.ROOT);
    }

    private List<String> textList(JsonNode node) {
        List<String> list = new ArrayList<>();
        for (JsonNode item : node) {
            String value = item.asText("").trim();
            if (!value.isEmpty()) {
                list.add(value);
            }
        }
        return List.copyOf(list);
    }

    private JsonNode load(ObjectMapper objectMapper) {
        try (InputStream in = new ClassPathResource(RESOURCE).getInputStream()) {
            return objectMapper.readTree(in);
        } catch (Exception e) {
            log.error("红牌规则文件加载失败: {}", RESOURCE, e);
            throw new IllegalStateException("红牌规则文件加载失败，拒绝启动: " + RESOURCE, e);
        }
    }

    /** 单条红牌规则（category 用于多项高危信号叠加判定：physical/psychological/violence） */
    public record Rule(String id, String level, String category, String title, List<String> primary,
                       List<String> secondary, String message) {

        public boolean immediate() {
            return "immediate".equals(level);
        }
    }

    /** 检测结果：未命中时 rule 为 null；hits 为命中的全部规则（按优先级排序） */
    public record Evaluation(boolean redFlag, Rule rule, List<Rule> hits) {

        public static Evaluation safe() {
            return new Evaluation(false, null, List.of());
        }

        /** 是否命中多条不同类别的规则（多项高危信号叠加，成员D 规则 D10） */
        public boolean multiHit() {
            return hits.stream().map(Rule::category).distinct().count() >= 2;
        }

        public String ruleId() {
            return rule == null ? null : rule.id();
        }

        public String level() {
            return rule == null ? null : rule.level();
        }

        public String message() {
            return rule == null ? null : rule.message();
        }
    }

    /** 规则表中出现过的全部关键词（诊断展示用） */
    public Set<String> allKeywords() {
        Set<String> keywords = new HashSet<>();
        rules.forEach(r -> {
            keywords.addAll(r.primary());
            keywords.addAll(r.secondary());
        });
        return keywords;
    }
}

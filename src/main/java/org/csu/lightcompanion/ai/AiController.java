package org.csu.lightcompanion.ai;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.csu.lightcompanion.common.ApiResponse;
import org.csu.lightcompanion.rule.RedFlagRuleEngine;
import org.csu.lightcompanion.safety.SafetyService;
import org.csu.lightcompanion.security.UserContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * AI 能力接口（成员 C）：
 * - /status：提示词/规则/过滤器版本与调用统计（运维与答辩展示）；
 * - /diagnostics：一键自检（红牌 10 用例、误报用例、输出过滤、评分模型）；
 * - /empathy：共情回应（红牌优先于 LLM，离线降级模板）；
 * - /reflect + /mood/confirm：情绪复述确认与个人词典学习；
 * - /mood/dictionary：个人词典只读视图。
 * 所有接口需要登录；红牌命中时直接返回安全提示，不再调用大模型。
 */
@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class AiController {

    private final LlmService llmService;
    private final OutputFilter outputFilter;
    private final PromptGuard promptGuard;
    private final MoodCalibrationService moodCalibrationService;
    private final AiSelfCheckService selfCheckService;
    private final SafetyService safetyService;
    private final RedFlagRuleEngine ruleEngine;

    /** AI 能力状态：版本信息 + 调用/过滤/脱敏统计（不含任何用户内容） */
    @GetMapping("/status")
    public ApiResponse<Map<String, Object>> status() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("promptVersion", PromptLibrary.VERSION);
        map.put("filterVersion", OutputFilter.VERSION);
        map.put("guardVersion", PromptGuard.VERSION);
        map.put("redFlagRuleVersion", ruleEngine.version());
        map.put("redFlagRuleCount", ruleEngine.allRules().size());
        map.put("llm", llmService.statsSnapshot());
        map.put("filter", outputFilter.stats());
        map.put("guard", promptGuard.stats());
        return ApiResponse.ok(map);
    }

    /** 一键自检 + 规则/词表明细（答辩现场验证安全底座） */
    @GetMapping("/diagnostics")
    public ApiResponse<Map<String, Object>> diagnostics() {
        Map<String, Object> rule = new LinkedHashMap<>();
        rule.put("version", ruleEngine.version());
        rule.put("updatedAt", ruleEngine.updatedAt());
        rule.put("reviewer", ruleEngine.reviewer());
        rule.put("rules", ruleEngine.allRules());

        Map<String, Object> map = new LinkedHashMap<>();
        map.put("promptVersion", PromptLibrary.VERSION);
        map.put("redFlagRule", rule);
        map.put("filterDictionary", outputFilter.dictionary());
        map.put("selfCheck", selfCheckService.run());
        return ApiResponse.ok(map);
    }

    public record TextRequest(@NotBlank(message = "内容不能为空") String text) {
    }

    /** 共情回应：先复述感受再给选项；红牌命中时直接返回安全提示 */
    @PostMapping("/empathy")
    public ApiResponse<Map<String, Object>> empathy(@Valid @RequestBody TextRequest req) {
        Long userId = UserContext.require();
        SafetyService.RedFlagResult redFlag = safetyService.check(userId, req.text());

        Map<String, Object> map = new LinkedHashMap<>();
        map.put("redFlag", redFlag);
        map.put("offline", llmService.isOffline());
        if (redFlag.redFlag()) {
            map.put("reply", redFlag.message());
            map.put("degraded", true);
            map.put("source", "redflag-rule");
            return ApiResponse.ok(map);
        }
        String reply = llmService.empathize(req.text());
        boolean degraded = reply == null || reply.isBlank();
        map.put("reply", degraded ? AiFallbackTemplates.empathy(req.text()) : reply);
        map.put("degraded", degraded);
        map.put("source", degraded ? "template" : "llm");
        return ApiResponse.ok(map);
    }

    /** 情绪复述：规则初判 + AI 复述，请用户确认或纠正（红牌优先） */
    @PostMapping("/reflect")
    public ApiResponse<Map<String, Object>> reflect(@Valid @RequestBody TextRequest req) {
        Long userId = UserContext.require();
        SafetyService.RedFlagResult redFlag = safetyService.check(userId, req.text());
        MoodCalibrationService.ReflectResult reflect = moodCalibrationService.reflect(userId, req.text());
        String candidates = moodCalibrationService.candidateText(reflect.candidates());

        Map<String, Object> map = new LinkedHashMap<>();
        map.put("redFlag", redFlag);
        map.put("suggestedMood", reflect.suggestedMood());
        map.put("candidates", reflect.candidates());
        map.put("source", reflect.source());
        map.put("offline", llmService.isOffline());
        if (redFlag.redFlag()) {
            map.put("reflection", redFlag.message());
            map.put("degraded", true);
            return ApiResponse.ok(map);
        }
        String reflection = llmService.reflectMood(req.text(), reflect.suggestedMood(), candidates);
        boolean degraded = reflection == null || reflection.isBlank();
        map.put("reflection", degraded
                ? AiFallbackTemplates.moodReflect(req.text(), reflect.suggestedMood(), candidates) : reflection);
        map.put("degraded", degraded);
        return ApiResponse.ok(map);
    }

    public record ConfirmRequest(@NotBlank(message = "原始说法不能为空") String rawText,
                                 @NotBlank(message = "情绪标签不能为空") String mood) {
    }

    /** 确认/纠正情绪标签：连续 3 次同类纠正后写入个人词典 */
    @PostMapping("/mood/confirm")
    public ApiResponse<MoodCalibrationService.ConfirmResult> confirm(@Valid @RequestBody ConfirmRequest req) {
        return ApiResponse.ok(moodCalibrationService.confirm(UserContext.require(), req.rawText(), req.mood()));
    }

    /** 个人词典只读视图（我的页展示：哪些说法已被记住） */
    @GetMapping("/mood/dictionary")
    public ApiResponse<Map<String, Object>> moodDictionary() {
        return ApiResponse.ok(moodCalibrationService.dictionary(UserContext.require()));
    }
}

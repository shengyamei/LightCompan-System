package org.csu.lightcompanion.suggestion;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.csu.lightcompanion.common.ApiResponse;
import org.csu.lightcompanion.security.UserContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 建议与小行动接口：3 个选项 + 理由 + 换一批/不适合我/关闭此类 + 完成打卡与反馈。
 */
@RestController
@RequestMapping("/api/suggestions")
@RequiredArgsConstructor
public class SuggestionController {

    private final SuggestionService suggestionService;

    /** 获取 3 个可选微行动（excludeIds = 换一批） */
    @GetMapping
    public ApiResponse<List<SuggestionService.SuggestionView>> recommend(
            @RequestParam(required = false) List<Long> excludeIds) {
        return ApiResponse.ok(suggestionService.recommend(UserContext.require(), excludeIds));
    }

    public record ActionRequest(@NotBlank(message = "动作不能为空") String action) {
    }

    /** 用户动作：selected（选择）/ skip（跳过）/ not_suitable（不适合我） */
    @PostMapping("/{id}/action")
    public ApiResponse<Void> action(@PathVariable Long id, @Valid @RequestBody ActionRequest req) {
        suggestionService.action(UserContext.require(), id, req.action());
        return ApiResponse.ok();
    }

    public record CompleteRequest(@Min(value = 1, message = "反馈取值 1-5") @Max(value = 5, message = "反馈取值 1-5") int feedback) {
    }

    /** 完成打卡 + 反馈（1-5）：EMA 更新偏好权重，次日排序随之变化 */
    @PostMapping("/{id}/complete")
    public ApiResponse<Void> complete(@PathVariable Long id, @Valid @RequestBody CompleteRequest req) {
        suggestionService.complete(UserContext.require(), id, req.feedback());
        return ApiResponse.ok();
    }

    /** 建议事件历史（时间线用） */
    @GetMapping("/events")
    public ApiResponse<List<SuggestionEvent>> events() {
        return ApiResponse.ok(suggestionService.history(UserContext.require()));
    }
}

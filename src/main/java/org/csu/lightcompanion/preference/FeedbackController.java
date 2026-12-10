package org.csu.lightcompanion.preference;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.csu.lightcompanion.common.ApiResponse;
import org.csu.lightcompanion.security.UserContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 反馈与偏好接口：查看权重、关闭/重开类别、维度权重高级设置。
 */
@RestController
@RequestMapping("/api/preferences")
@RequiredArgsConstructor
public class FeedbackController {

    private final PreferenceService preferenceService;

    /** 查看当前偏好：标签权重、已关闭类别、维度权重 */
    @GetMapping
    public ApiResponse<Map<String, Object>> view() {
        Long userId = UserContext.require();
        return ApiResponse.ok(Map.of(
                "weights", preferenceService.getWeights(userId),
                "closedTags", preferenceService.getClosedTags(userId),
                "dimWeights", preferenceService.getDimWeights(userId)));
    }

    public record TagRequest(@NotBlank(message = "标签不能为空") String tag) {
    }

    /** 关闭某一类建议（可随时重新打开） */
    @PostMapping("/close-tag")
    public ApiResponse<Void> closeTag(@Valid @RequestBody TagRequest req) {
        preferenceService.closeTag(UserContext.require(), req.tag());
        return ApiResponse.ok();
    }

    /** 重新打开某一类 */
    @PostMapping("/reopen-tag")
    public ApiResponse<Void> reopenTag(@Valid @RequestBody TagRequest req) {
        preferenceService.reopenTag(UserContext.require(), req.tag());
        return ApiResponse.ok();
    }

    /** 维度权重高级设置（可调、非诊断，答辩口径） */
    @PutMapping("/dim-weights")
    public ApiResponse<Void> saveDimWeights(@RequestBody Map<String, Double> weights) {
        preferenceService.saveDimWeights(UserContext.require(), weights);
        return ApiResponse.ok();
    }
}

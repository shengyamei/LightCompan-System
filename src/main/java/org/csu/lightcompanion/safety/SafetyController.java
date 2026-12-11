package org.csu.lightcompanion.safety;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.csu.lightcompanion.common.ApiResponse;
import org.csu.lightcompanion.security.UserContext;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 安全底座接口：红牌检测（匿名可用，白名单）、红牌规则说明与免责声明文案。
 * 红牌提示不提供"永久关闭"，只返回提示文案。
 */
@RestController
@RequestMapping("/api/safety")
@RequiredArgsConstructor
public class SafetyController {

    private final SafetyService safetyService;
    private final DisclaimerLibrary disclaimerLibrary;

    public record CheckRequest(@NotBlank(message = "请输入需要检测的内容") String text) {
    }

    /** 红牌检测：命中即返回安全提示（规则优先于 LLM，立即就医/联系专业支持） */
    @PostMapping("/check")
    public ApiResponse<SafetyService.RedFlagResult> check(@Valid @RequestBody CheckRequest req) {
        Long userId = UserContext.get(); // 未登录也可检测
        return ApiResponse.ok(safetyService.check(userId, req.text()));
    }

    /** 红牌规则说明（用于"安全与求助"页展示，内容由临床医学成员审核） */
    @GetMapping("/rules")
    public ApiResponse<java.util.List<SafetyService.RedFlagRule>> rules() {
        return ApiResponse.ok(safetyService.allRules());
    }

    /**
     * 免责声明与合规文案（成员D）：供首页固定展示与红牌弹窗使用，匿名可读。
     */
    @GetMapping("/disclaimer")
    public ApiResponse<Map<String, Object>> disclaimer() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("version", disclaimerLibrary.version());
        map.put("reviewer", disclaimerLibrary.reviewer());
        map.put("items", disclaimerLibrary.all());
        return ApiResponse.ok(map);
    }
}

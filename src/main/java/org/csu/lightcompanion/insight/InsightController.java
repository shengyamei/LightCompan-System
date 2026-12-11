package org.csu.lightcompanion.insight;

import lombok.RequiredArgsConstructor;
import org.csu.lightcompanion.common.ApiResponse;
import org.csu.lightcompanion.security.UserContext;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.Map;

/**
 * 关联观察与周回顾接口（成员 C）：
 * - /associations：个体内前后对比（活动 n≥3、睡眠-情绪分组），统一"可能关联"表述；
 * - /weekly-review：7 天分数与参与统计 + 关联观察 + LLM 总结（离线降级模板）。
 * 只呈现事实与可能关联，不做因果结论、不做医学判断。
 */
@RestController
@RequestMapping("/api/insights")
@RequiredArgsConstructor
public class InsightController {

    private final AssociationService associationService;
    private final WeeklyReviewService weeklyReviewService;

    /** 关联观察（days 默认 14，限制 3-30 天） */
    @GetMapping("/associations")
    public ApiResponse<Map<String, Object>> associations(@RequestParam(defaultValue = "14") int days) {
        return ApiResponse.ok(associationService.analyze(UserContext.require(), days));
    }

    /** 周回顾：统计 + 关联观察 + 总结（end 缺省为今天） */
    @GetMapping("/weekly-review")
    public ApiResponse<Map<String, Object>> weeklyReview(
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate end) {
        return ApiResponse.ok(weeklyReviewService.review(UserContext.require(), end));
    }
}

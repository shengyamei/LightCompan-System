package org.csu.lightcompanion.timeline;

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
 * 时间线与周回顾接口。
 */
@RestController
@RequestMapping("/api/timeline")
@RequiredArgsConstructor
public class TimelineController {

    private final TimelineService timelineService;

    /** 当日时间线：记录、活动、状态分、建议事件、数据来源摘要 */
    @GetMapping
    public ApiResponse<Map<String, Object>> day(
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate date) {
        return ApiResponse.ok(timelineService.day(UserContext.require(),
                date == null ? LocalDate.now() : date));
    }

    /** 周回顾：7 天分数序列 + 关联观察（n≥3）+ 数据不足提示 */
    @GetMapping("/week")
    public ApiResponse<Map<String, Object>> week(
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate end) {
        return ApiResponse.ok(timelineService.week(UserContext.require(),
                end == null ? LocalDate.now() : end));
    }
}

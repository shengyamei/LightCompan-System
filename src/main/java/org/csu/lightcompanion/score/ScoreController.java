package org.csu.lightcompanion.score;

import lombok.RequiredArgsConstructor;
import org.csu.lightcompanion.common.ApiResponse;
import org.csu.lightcompanion.security.UserContext;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * 状态评分接口：今日状态卡、指定日期、一周序列。
 */
@RestController
@RequestMapping("/api/score")
@RequiredArgsConstructor
public class ScoreController {

    private final ScoreService scoreService;

    /** 今日状态卡（四维拆解 + 总分 + 完整度 + 影响因素 + 可解释文案） */
    @GetMapping("/today")
    public ApiResponse<ScoreService.TodayStatus> today() {
        return ApiResponse.ok(scoreService.today(UserContext.require()));
    }

    /** 指定日期状态卡 */
    @GetMapping
    public ApiResponse<ScoreService.TodayStatus> byDate(
            @RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate date) {
        return ApiResponse.ok(scoreService.calculate(UserContext.require(), date));
    }

    /** 一周分数序列（周回顾） */
    @GetMapping("/week")
    public ApiResponse<List<StateScore>> week(
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate end) {
        return ApiResponse.ok(scoreService.weekSeries(UserContext.require(),
                end == null ? LocalDate.now() : end));
    }
}

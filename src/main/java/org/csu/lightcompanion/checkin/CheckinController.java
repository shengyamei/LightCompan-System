package org.csu.lightcompanion.checkin;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.csu.lightcompanion.common.ApiResponse;
import org.csu.lightcompanion.common.BizException;
import org.csu.lightcompanion.security.UserContext;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 状态记录：情绪/精力/疲劳/睡眠感受/身体信号（10 秒表单，可跳过）+ 活动记录。
 */
@RestController
@RequestMapping("/api/checkin")
@RequiredArgsConstructor
public class CheckinController {

    private final StateCheckinRepository checkinRepository;
    private final ActivityLogRepository activityRepository;

    // ---------- 主动反馈 ----------

    public record CheckinRequest(
            String mood,
            @Min(value = 1, message = "精力取值 1-5") @Max(value = 5, message = "精力取值 1-5") Integer energy,
            @Min(value = 1, message = "疲劳取值 1-5") @Max(value = 5, message = "疲劳取值 1-5") Integer fatigue,
            String sleepFeeling,
            String bodySignals,
            String note) {
    }

    @PostMapping
    public ApiResponse<StateCheckin> create(@Valid @RequestBody CheckinRequest req) {
        Long userId = UserContext.require();
        StateCheckin c = new StateCheckin();
        c.setUserId(userId);
        apply(c, req);
        return ApiResponse.ok(checkinRepository.save(c));
    }

    @PutMapping("/{id}")
    public ApiResponse<StateCheckin> update(@PathVariable Long id, @Valid @RequestBody CheckinRequest req) {
        Long userId = UserContext.require();
        StateCheckin c = checkinRepository.findById(id)
                .filter(x -> x.getUserId().equals(userId))
                .orElseThrow(() -> new BizException(404, "记录不存在"));
        apply(c, req);
        return ApiResponse.ok(checkinRepository.save(c));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        Long userId = UserContext.require();
        StateCheckin c = checkinRepository.findById(id)
                .filter(x -> x.getUserId().equals(userId))
                .orElseThrow(() -> new BizException(404, "记录不存在"));
        checkinRepository.delete(c);
        return ApiResponse.ok();
    }

    /** 最近记录（默认 20 条） */
    @GetMapping
    public ApiResponse<List<StateCheckin>> list() {
        return ApiResponse.ok(checkinRepository.findTop20ByUserIdOrderByCheckedAtDesc(UserContext.require()));
    }

    private void apply(StateCheckin c, CheckinRequest req) {
        c.setMood(req.mood());
        c.setEnergy(req.energy());
        c.setFatigue(req.fatigue());
        c.setSleepFeeling(req.sleepFeeling());
        c.setBodySignals(req.bodySignals());
        c.setNote(req.note());
    }

    // ---------- 活动记录 ----------

    public record ActivityRequest(
            @NotBlank(message = "活动类型不能为空") String activityType,
            @NotNull(message = "开始时间不能为空")
            @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime startTime,
            Integer durationMinutes,
            @Min(1) @Max(5) Integer beforeState,
            @Min(1) @Max(5) Integer afterState) {
    }

    @PostMapping("/activity")
    public ApiResponse<ActivityLog> createActivity(@Valid @RequestBody ActivityRequest req) {
        Long userId = UserContext.require();
        ActivityLog a = new ActivityLog();
        a.setUserId(userId);
        applyActivity(a, req);
        return ApiResponse.ok(activityRepository.save(a));
    }

    @PutMapping("/activity/{id}")
    public ApiResponse<ActivityLog> updateActivity(@PathVariable Long id, @Valid @RequestBody ActivityRequest req) {
        Long userId = UserContext.require();
        ActivityLog a = activityRepository.findById(id)
                .filter(x -> x.getUserId().equals(userId))
                .orElseThrow(() -> new BizException(404, "活动记录不存在"));
        applyActivity(a, req);
        return ApiResponse.ok(activityRepository.save(a));
    }

    @DeleteMapping("/activity/{id}")
    public ApiResponse<Void> deleteActivity(@PathVariable Long id) {
        Long userId = UserContext.require();
        ActivityLog a = activityRepository.findById(id)
                .filter(x -> x.getUserId().equals(userId))
                .orElseThrow(() -> new BizException(404, "活动记录不存在"));
        activityRepository.delete(a);
        return ApiResponse.ok();
    }

    @GetMapping("/activity")
    public ApiResponse<List<ActivityLog>> listActivity() {
        return ApiResponse.ok(activityRepository.findTop50ByUserIdOrderByStartTimeDesc(UserContext.require()));
    }

    private void applyActivity(ActivityLog a, ActivityRequest req) {
        a.setActivityType(req.activityType());
        a.setStartTime(req.startTime());
        a.setDurationMinutes(req.durationMinutes() == null ? 0 : req.durationMinutes());
        a.setBeforeState(req.beforeState());
        a.setAfterState(req.afterState());
    }
}

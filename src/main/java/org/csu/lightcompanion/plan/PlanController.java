package org.csu.lightcompanion.plan;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.csu.lightcompanion.audit.AuditService;
import org.csu.lightcompanion.common.ApiResponse;
import org.csu.lightcompanion.common.BizException;
import org.csu.lightcompanion.security.UserContext;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * 轻计划与提醒：创建/修改/开关/完成打卡/今日到期查询。
 */
@RestController
@RequestMapping("/api/plans")
@RequiredArgsConstructor
public class PlanController {

    private final PlanReminderRepository repository;
    private final AuditService auditService;

    public record PlanRequest(
            @NotBlank(message = "标题不能为空") String title,
            String type,
            String remindTime,
            String repeatRule,
            Boolean enabled) {
    }

    @GetMapping
    public ApiResponse<List<PlanReminder>> list() {
        return ApiResponse.ok(repository.findByUserIdOrderByIdDesc(UserContext.require()));
    }

    /** 今日已到提醒时间且未打卡的计划（客户端通知/手表镜像用） */
    @GetMapping("/due")
    public ApiResponse<List<PlanReminder>> due() {
        Long userId = UserContext.require();
        LocalTime now = LocalTime.now();
        LocalDateTime todayStart = LocalDateTime.now().withHour(0).withMinute(0).withSecond(0).withNano(0);
        return ApiResponse.ok(repository.findByUserIdAndEnabledTrue(userId).stream()
                .filter(p -> p.getRemindTime() != null && !p.getRemindTime().isBlank())
                .filter(p -> {
                    try {
                        return !LocalTime.parse(p.getRemindTime()).isAfter(now);
                    } catch (Exception e) {
                        return false;
                    }
                })
                .filter(p -> p.getLastDoneAt() == null || p.getLastDoneAt().isBefore(todayStart))
                .toList());
    }

    @PostMapping
    @Transactional
    public ApiResponse<PlanReminder> create(@Valid @RequestBody PlanRequest req) {
        Long userId = UserContext.require();
        PlanReminder p = new PlanReminder();
        p.setUserId(userId);
        apply(p, req);
        PlanReminder saved = repository.save(p);
        auditService.log(userId, "PLAN_CREATE", "plan=" + p.getId());
        return ApiResponse.ok(saved);
    }

    @PutMapping("/{id}")
    @Transactional
    public ApiResponse<PlanReminder> update(@PathVariable Long id, @Valid @RequestBody PlanRequest req) {
        Long userId = UserContext.require();
        PlanReminder p = repository.findById(id)
                .filter(x -> x.getUserId().equals(userId))
                .orElseThrow(() -> new BizException(404, "计划不存在"));
        apply(p, req);
        return ApiResponse.ok(repository.save(p));
    }

    /** 完成打卡 */
    @PostMapping("/{id}/done")
    @Transactional
    public ApiResponse<PlanReminder> done(@PathVariable Long id) {
        Long userId = UserContext.require();
        PlanReminder p = repository.findById(id)
                .filter(x -> x.getUserId().equals(userId))
                .orElseThrow(() -> new BizException(404, "计划不存在"));
        p.setLastDoneAt(LocalDateTime.now());
        auditService.log(userId, "PLAN_DONE", "plan=" + p.getId() + ", title=" + p.getTitle());
        return ApiResponse.ok(repository.save(p));
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ApiResponse<Void> delete(@PathVariable Long id) {
        Long userId = UserContext.require();
        PlanReminder p = repository.findById(id)
                .filter(x -> x.getUserId().equals(userId))
                .orElseThrow(() -> new BizException(404, "计划不存在"));
        repository.delete(p);
        return ApiResponse.ok();
    }

    private void apply(PlanReminder p, PlanRequest req) {
        p.setTitle(req.title());
        if (req.type() != null) {
            p.setType(req.type());
        }
        p.setRemindTime(req.remindTime());
        if (req.repeatRule() != null) {
            p.setRepeatRule(req.repeatRule());
        }
        if (req.enabled() != null) {
            p.setEnabled(req.enabled());
        }
    }
}

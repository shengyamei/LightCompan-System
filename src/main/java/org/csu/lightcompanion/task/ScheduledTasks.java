package org.csu.lightcompanion.task;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.csu.lightcompanion.audit.AuditService;
import org.csu.lightcompanion.auth.UserRepository;
import org.csu.lightcompanion.plan.PlanReminder;
import org.csu.lightcompanion.plan.PlanReminderRepository;
import org.csu.lightcompanion.score.ScoreService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/**
 * 定时任务：
 * 1. 每日 00:30 计算所有用户昨日状态分（为次日"今日状态"与 7 天基线准备数据）；
 * 2. 每 5 分钟扫描到期的轻计划提醒，写入审计留痕（客户端通过 /api/plans/due 拉取展示）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ScheduledTasks {

    private final UserRepository userRepository;
    private final ScoreService scoreService;
    private final PlanReminderRepository planRepository;
    private final AuditService auditService;

    /** 每日 00:30：全量计算昨日状态分 */
    @Scheduled(cron = "0 30 0 * * ?")
    public void dailyScoreJob() {
        LocalDate yesterday = LocalDate.now().minusDays(1);
        log.info("定时任务开始：计算 {} 状态分", yesterday);
        List<org.csu.lightcompanion.auth.User> users = userRepository.findAll();
        int done = 0;
        int failed = 0;
        for (org.csu.lightcompanion.auth.User user : users) {
            try {
                scoreService.calculate(user.getId(), yesterday);
                done++;
            } catch (Exception e) {
                failed++;
                log.warn("用户 {} 状态分计算失败", user.getId(), e);
            }
        }
        log.info("定时任务完成：成功 {}，失败 {}", done, failed);
    }

    /** 每 5 分钟：扫描到期提醒（提醒事件留痕，客户端按需拉取） */
    @Scheduled(cron = "0 */5 * * * ?")
    public void reminderScanJob() {
        List<org.csu.lightcompanion.auth.User> users = userRepository.findAll();
        LocalTime now = LocalTime.now();
        LocalDateTime todayStart = LocalDateTime.now().withHour(0).withMinute(0).withSecond(0).withNano(0);
        for (org.csu.lightcompanion.auth.User user : users) {
            try {
                for (PlanReminder p : planRepository.findByUserIdAndEnabledTrue(user.getId())) {
                    if (p.getRemindTime() == null || p.getRemindTime().isBlank()) {
                        continue;
                    }
                    boolean due = isDue(p, now, todayStart);
                    if (due) {
                        auditService.log(user.getId(), "REMIND",
                                "plan=" + p.getId() + ", title=" + p.getTitle());
                    }
                }
            } catch (Exception e) {
                log.warn("用户 {} 提醒扫描失败", user.getId(), e);
            }
        }
    }

    private boolean isDue(PlanReminder p, LocalTime now, LocalDateTime todayStart) {
        try {
            LocalTime t = LocalTime.parse(p.getRemindTime());
            // 只在提醒时间前后 5 分钟窗口内触发，避免每 5 分钟重复记录
            long diffMinutes = Math.abs(t.toSecondOfDay() / 60 - now.toSecondOfDay() / 60);
            if (diffMinutes > 5) {
                return false;
            }
            return p.getLastDoneAt() == null || p.getLastDoneAt().isBefore(todayStart);
        } catch (Exception e) {
            return false;
        }
    }
}

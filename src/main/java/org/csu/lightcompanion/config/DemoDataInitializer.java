package org.csu.lightcompanion.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.csu.lightcompanion.auth.DataSourceAuthRepository;
import org.csu.lightcompanion.auth.User;
import org.csu.lightcompanion.auth.UserProfile;
import org.csu.lightcompanion.auth.UserProfileRepository;
import org.csu.lightcompanion.auth.UserRepository;
import org.csu.lightcompanion.checkin.ActivityLog;
import org.csu.lightcompanion.checkin.ActivityLogRepository;
import org.csu.lightcompanion.checkin.StateCheckin;
import org.csu.lightcompanion.checkin.StateCheckinRepository;
import org.csu.lightcompanion.device.DeviceData;
import org.csu.lightcompanion.device.DeviceDataRepository;
import org.csu.lightcompanion.interest.InterestTry;
import org.csu.lightcompanion.interest.InterestTryRepository;
import org.csu.lightcompanion.plan.PlanReminder;
import org.csu.lightcompanion.plan.PlanReminderRepository;
import org.csu.lightcompanion.score.StateScoreRepository;
import org.csu.lightcompanion.suggestion.SuggestionEvent;
import org.csu.lightcompanion.suggestion.SuggestionEventRepository;
import org.mindrot.jbcrypt.BCrypt;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 演示数据初始化（可一键重置）：
 * - 演示账号 demo / 123456（is_demo=1，物理隔离，不进入真实统计）；
 * - 近 3 天穿戴数据、主动反馈、午后散步活动记录（n≥4，供关联观察演示）；
 * - 一条兴趣小尝试与一条轻计划。
 * 幂等：用户已存在则跳过。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DemoDataInitializer implements CommandLineRunner {

    public static final String DEMO_ACCOUNT = "demo";
    public static final String DEMO_PASSWORD = "123456";

    private final UserRepository userRepository;
    private final UserProfileRepository profileRepository;
    private final DeviceDataRepository deviceDataRepository;
    private final StateCheckinRepository checkinRepository;
    private final ActivityLogRepository activityLogRepository;
    private final SuggestionEventRepository suggestionEventRepository;
    private final PlanReminderRepository planReminderRepository;
    private final InterestTryRepository interestTryRepository;
    private final StateScoreRepository scoreRepository;
    private final DataSourceAuthRepository dataSourceAuthRepository;

    @Override
    public void run(String... args) {
        if (!userRepository.existsByAccount(DEMO_ACCOUNT)) {
            reset();
        } else {
            log.info("演示账号已存在，跳过初始化（可用 /api/admin/demo/reset 重置）");
        }
    }

    /** 一键重置演示数据：清空后重建（仅影响演示账号数据） */
    @Transactional
    public void reset() {
        // 删除顺序与 UserDataController.deleteAccount 保持一致：子表 → 用户
        userRepository.findByAccount(DEMO_ACCOUNT).ifPresent(u -> {
            deviceDataRepository.deleteByUserIdAndIsDemo(u.getId(), true);
            checkinRepository.deleteByUserId(u.getId());
            activityLogRepository.deleteByUserId(u.getId());
            scoreRepository.deleteByUserId(u.getId());
            suggestionEventRepository.deleteByUserId(u.getId());
            planReminderRepository.deleteByUserId(u.getId());
            interestTryRepository.deleteByUserId(u.getId());
            dataSourceAuthRepository.findByUserIdOrderByIdAsc(u.getId())
                    .forEach(dataSourceAuthRepository::delete);
            profileRepository.deleteById(u.getId());
            userRepository.delete(u);
            // Hibernate 同一事务内 flush 顺序为 insert 先于 delete，必须先落库删除再重建，
            // 否则重复点击重置会触发 uk_user_account 唯一键冲突（Duplicate entry 'demo'）
            userRepository.flush();
        });

        User demo = new User();
        demo.setAccount(DEMO_ACCOUNT);
        demo.setPassword(BCrypt.hashpw(DEMO_PASSWORD, BCrypt.gensalt()));
        demo.setNickname("演示同学");
        demo.setIsDemo(true);
        userRepository.save(demo);
        Long uid = demo.getId();

        UserProfile profile = new UserProfile();
        profile.setUserId(uid);
        profile.setAvailableMinutes(30);
        profile.setInterests("运动,自然,音乐");
        profileRepository.save(profile);

        // 近 3 天穿戴数据（睡眠 + 步数，来源标注齐全）
        for (int daysAgo = 2; daysAgo >= 0; daysAgo--) {
            LocalDate d = LocalDate.now().minusDays(daysAgo);
            saveDevice(uid, "watch_csv", "演示手环 A", "sleep_hours", 6.2 + daysAgo * 0.6,
                    d.atTime(7, 30));
            saveDevice(uid, "watch_csv", "演示手环 A", "steps", 3200 + daysAgo * 900,
                    d.atTime(21, 0));
        }

        // 今日主动反馈（10 秒表单）
        StateCheckin checkin = new StateCheckin();
        checkin.setUserId(uid);
        checkin.setCheckedAt(LocalDateTime.now().withHour(9).withMinute(20).withSecond(0));
        checkin.setMood("有点累");
        checkin.setEnergy(2);
        checkin.setFatigue(4);
        checkin.setSleepFeeling("没睡够");
        checkin.setBodySignals("肩颈紧");
        checkin.setNote("昨晚复习到一点");
        checkinRepository.save(checkin);

        // 午后散步活动记录（n=4，前后精力对比，供 n≥3 关联观察演示）
        for (int daysAgo = 3; daysAgo >= 0; daysAgo--) {
            ActivityLog walk = new ActivityLog();
            walk.setUserId(uid);
            walk.setActivityType("午后散步");
            walk.setStartTime(LocalDate.now().minusDays(daysAgo).atTime(13, 0));
            walk.setDurationMinutes(15);
            walk.setBeforeState(daysAgo == 0 ? 2 : 3);
            walk.setAfterState(daysAgo == 0 ? 3 : 4);
            activityLogRepository.save(walk);
        }

        // 一条兴趣小尝试（已完成，享受度与精力变化）
        InterestTry tryItem = new InterestTry();
        tryItem.setUserId(uid);
        tryItem.setTopic("自然");
        tryItem.setTryTitle("到窗边看五分钟树");
        tryItem.setPlannedAt(LocalDateTime.now().minusDays(1).withHour(17).withMinute(0));
        tryItem.setCompletedAt(LocalDateTime.now().minusDays(1).withHour(17).withMinute(10));
        tryItem.setEnjoyment(4);
        tryItem.setEnergyChange(new java.math.BigDecimal("1.0"));
        interestTryRepository.save(tryItem);

        // 一条轻计划（晚间提醒）
        PlanReminder plan = new PlanReminder();
        plan.setUserId(uid);
        plan.setTitle("晚饭后散步 15 分钟");
        plan.setType("suggestion");
        plan.setRemindTime("19:00");
        plan.setRepeatRule("daily");
        plan.setEnabled(true);
        planReminderRepository.save(plan);

        log.info("演示数据初始化完成：账号 {} / {}，可用一键重置接口 /api/admin/demo/reset",
                DEMO_ACCOUNT, DEMO_PASSWORD);
    }

    private void saveDevice(Long userId, String source, String deviceName, String metric,
                            double value, LocalDateTime measuredAt) {
        DeviceData d = new DeviceData();
        d.setUserId(userId);
        d.setSource(source);
        d.setDeviceName(deviceName);
        d.setMetric(metric);
        d.setValue(value);
        d.setMeasuredAt(measuredAt);
        d.setImportedAt(LocalDateTime.now().withSecond(0).withNano(0));
        d.setIsDemo(true);
        deviceDataRepository.save(d);
    }
}

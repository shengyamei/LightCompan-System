package org.csu.lightcompanion.auth;

import lombok.RequiredArgsConstructor;
import org.csu.lightcompanion.audit.AuditService;
import org.csu.lightcompanion.checkin.ActivityLogRepository;
import org.csu.lightcompanion.checkin.StateCheckinRepository;
import org.csu.lightcompanion.common.ApiResponse;
import org.csu.lightcompanion.device.DeviceDataRepository;
import org.csu.lightcompanion.interest.InterestTryRepository;
import org.csu.lightcompanion.plan.PlanReminderRepository;
import org.csu.lightcompanion.score.StateScoreRepository;
import org.csu.lightcompanion.security.UserContext;
import org.csu.lightcompanion.suggestion.SuggestionEventRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 隐私与合规：记录导出（可查看全部个人数据）与账号注销（删除关联数据）。
 */
@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserDataController {

    private final UserRepository userRepository;
    private final UserProfileRepository profileRepository;
    private final DeviceDataRepository deviceDataRepository;
    private final StateCheckinRepository checkinRepository;
    private final ActivityLogRepository activityLogRepository;
    private final StateScoreRepository scoreRepository;
    private final SuggestionEventRepository suggestionEventRepository;
    private final PlanReminderRepository planReminderRepository;
    private final InterestTryRepository interestTryRepository;
    private final DataSourceAuthRepository dataSourceAuthRepository;
    private final AuditService auditService;

    /** 导出个人全部数据（隐私合规：可查看、可带走） */
    @GetMapping("/export")
    public ApiResponse<Map<String, Object>> export() {
        Long userId = UserContext.require();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("user", userRepository.findById(userId).orElse(null));
        data.put("profile", profileRepository.findById(userId).orElse(null));
        data.put("dataSources", dataSourceAuthRepository.findByUserIdOrderByIdAsc(userId));
        data.put("deviceData", deviceDataRepository
                .findByUserIdAndMeasuredAtBetweenOrderByMeasuredAtAsc(userId,
                        java.time.LocalDateTime.now().minusYears(1), java.time.LocalDateTime.now()));
        data.put("checkins", checkinRepository.findTop20ByUserIdOrderByCheckedAtDesc(userId));
        data.put("activities", activityLogRepository.findTop50ByUserIdOrderByStartTimeDesc(userId));
        data.put("scores", scoreRepository.findByUserIdAndScoreDateBetweenOrderByScoreDateAsc(userId,
                java.time.LocalDate.now().minusMonths(3), java.time.LocalDate.now()));
        data.put("suggestionEvents", suggestionEventRepository.findTop100ByUserIdOrderByShownAtDesc(userId));
        data.put("plans", planReminderRepository.findByUserIdOrderByIdDesc(userId));
        data.put("interestTries", interestTryRepository.findTop50ByUserIdOrderByIdDesc(userId));
        auditService.log(userId, "EXPORT", "personal data");
        return ApiResponse.ok(data);
    }

    /** 注销账号：删除全部关联数据（隐私合规核心能力） */
    @DeleteMapping("/account")
    @Transactional
    public ApiResponse<Void> deleteAccount() {
        Long userId = UserContext.require();
        auditService.log(userId, "DELETE_ACCOUNT", "user=" + userId);
        deviceDataRepository.deleteByUserId(userId);
        checkinRepository.deleteByUserId(userId);
        activityLogRepository.deleteByUserId(userId);
        scoreRepository.deleteByUserId(userId);
        suggestionEventRepository.deleteByUserId(userId);
        planReminderRepository.deleteByUserId(userId);
        interestTryRepository.deleteByUserId(userId);
        dataSourceAuthRepository.findByUserIdOrderByIdAsc(userId)
                .forEach(dataSourceAuthRepository::delete);
        profileRepository.deleteById(userId);
        userRepository.deleteById(userId);
        return ApiResponse.ok();
    }
}

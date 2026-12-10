package org.csu.lightcompanion.device;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.csu.lightcompanion.audit.AuditService;
import org.csu.lightcompanion.auth.UserRepository;
import org.csu.lightcompanion.common.ApiResponse;
import org.csu.lightcompanion.common.BizException;
import org.csu.lightcompanion.security.UserContext;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 设备数据接入接口：导入（CSV/JSON）、查询、演示数据清除。
 */
@RestController
@RequestMapping("/api/device")
@RequiredArgsConstructor
public class DeviceDataController {

    private final DeviceDataService service;
    private final DeviceDataRepository repository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public record ImportRequest(
            @NotBlank(message = "format 不能为空（csv/json）") String format,
            String deviceName,
            @NotBlank(message = "content 不能为空") String content,
            boolean demo) {
    }

    /** 导入手表导出文件或手动数据（字段映射 → 时间对齐 → 来源标注 → 落库） */
    @PostMapping("/import")
    public ApiResponse<Integer> importData(@Valid @RequestBody ImportRequest req) {
        Long userId = UserContext.require();
        boolean userIsDemo = userRepository.findById(userId)
                .map(u -> Boolean.TRUE.equals(u.getIsDemo()))
                .orElse(false);
        int count = service.importData(userId, userIsDemo, req.format(), req.deviceName(), req.content(), req.demo());
        return ApiResponse.ok(count);
    }

    /** 按时间范围查询设备数据（默认近 7 天，自动过滤演示数据） */
    @GetMapping("/data")
    public ApiResponse<List<DeviceData>> query(
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime start,
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime end,
            @RequestParam(required = false) String metric) {
        Long userId = UserContext.require();
        LocalDateTime from = start == null ? LocalDateTime.now().minusDays(7).withHour(0).withMinute(0).withSecond(0) : start;
        LocalDateTime to = end == null ? LocalDateTime.now() : end;
        List<DeviceData> data = (metric == null || metric.isBlank())
                ? repository.findByUserIdAndMeasuredAtBetweenOrderByMeasuredAtAsc(userId, from, to)
                : repository.findByUserIdAndMetricAndMeasuredAtBetweenOrderByMeasuredAtAsc(userId, metric, from, to);
        return ApiResponse.ok(data);
    }

    /** 一键清除演示数据（仅演示账号可用，真实数据不受影响） */
    @DeleteMapping("/demo")
    @Transactional
    public ApiResponse<Void> clearDemo() {
        Long userId = UserContext.require();
        boolean isDemoUser = userRepository.findById(userId)
                .map(u -> Boolean.TRUE.equals(u.getIsDemo()))
                .orElse(false);
        if (!isDemoUser) {
            throw new BizException(403, "仅演示账号可清除演示数据");
        }
        repository.deleteByUserIdAndIsDemo(userId, true);
        auditService.log(userId, "DELETE", "demo device_data");
        return ApiResponse.ok();
    }
}

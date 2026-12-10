package org.csu.lightcompanion.admin;

import lombok.RequiredArgsConstructor;
import org.csu.lightcompanion.ai.LlmService;
import org.csu.lightcompanion.audit.AuditLog;
import org.csu.lightcompanion.audit.AuditLogRepository;
import org.csu.lightcompanion.common.ApiResponse;
import org.csu.lightcompanion.config.DemoDataInitializer;
import org.csu.lightcompanion.task.ScheduledTasks;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 演示/运维接口：
 * - 健康检查（白名单，客户端联调用）；
 * - 断网降级开关一键切换（离线状态卡、规则建议、记录、提醒全部可用）；
 * - 手动触发全量状态分计算（演示时无需等 00:30 定时任务）；
 * - 审计日志查看、演示数据一键重置。
 */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final LlmService llmService;
    private final ScheduledTasks scheduledTasks;
    private final AuditLogRepository auditLogRepository;
    private final DemoDataInitializer demoDataInitializer;

    /** 健康检查（免鉴权）：服务状态与离线开关状态 */
    @GetMapping("/health")
    public ApiResponse<Map<String, Object>> health() {
        return ApiResponse.ok(Map.of(
                "status", "UP",
                "time", LocalDate.now().toString(),
                "llmOffline", llmService.isOffline(),
                "llmProvider", "qwen"));
    }

    /** 断网降级开关：true = 关闭大模型调用，仅启用本地规则库与模板 */
    @PostMapping("/offline")
    public ApiResponse<Map<String, Object>> offline(@RequestParam boolean enabled) {
        llmService.setOffline(enabled);
        return ApiResponse.ok(Map.of("llmOffline", llmService.isOffline()));
    }

    /** 手动触发全量状态分计算（演示前预热） */
    @PostMapping("/jobs/score-all")
    public ApiResponse<String> scoreAll() {
        scheduledTasks.dailyScoreJob();
        return ApiResponse.ok("done");
    }

    /** 审计日志（最近 100 条，脱敏） */
    @GetMapping("/audit-logs")
    public ApiResponse<List<AuditLog>> auditLogs() {
        return ApiResponse.ok(auditLogRepository.findTop100ByOrderByCreatedAtDesc());
    }

    /** 一键重置演示数据（现场演示多轮走查用） */
    @PostMapping("/demo/reset")
    public ApiResponse<String> resetDemo() {
        demoDataInitializer.reset();
        return ApiResponse.ok("demo data reset");
    }
}

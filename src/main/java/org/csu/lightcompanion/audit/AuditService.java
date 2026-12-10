package org.csu.lightcompanion.audit;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * 审计日志服务：授权变更、导入导出、删除等敏感操作与接口访问统一留痕。
 * 只记录动作与对象（URI/表名），不记录请求体，满足日志脱敏要求。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditService {

    private final AuditLogRepository repository;

    public void log(Long userId, String action, String target) {
        try {
            AuditLog entry = new AuditLog();
            entry.setUserId(userId);
            entry.setAction(action);
            entry.setTarget(target == null ? "" : target);
            repository.save(entry);
        } catch (Exception e) {
            // 审计失败不影响主流程
            log.warn("审计日志写入失败: action={}, target={}", action, target, e);
        }
    }
}

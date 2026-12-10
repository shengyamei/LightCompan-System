package org.csu.lightcompanion.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * 授权与操作日志（脱敏：只记录动作与对象，不记录请求体与敏感内容）。
 */
@Getter
@Setter
@Entity
@Table(name = "audit_log")
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 用户 ID，匿名操作可为空 */
    private Long userId;

    /** 动作：LOGIN/REQUEST/IMPORT/EXPORT/DELETE/AUTHORIZE/REMIND 等 */
    @Column(nullable = false)
    private String action;

    /** 操作对象（URI 等，已脱敏） */
    @Column(nullable = false)
    private String target;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}

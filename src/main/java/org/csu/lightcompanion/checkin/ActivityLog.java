package org.csu.lightcompanion.checkin;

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
 * 活动记录表：活动前后精力对比用于 n≥3 关联观察（个体内前后对比）。
 */
@Getter
@Setter
@Entity
@Table(name = "activity_log")
public class ActivityLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    /** 活动类型：散步/跑步/读书… */
    @Column(nullable = false, length = 64)
    private String activityType;

    @Column(nullable = false)
    private LocalDateTime startTime;

    /** 时长（分钟） */
    @Column(nullable = false)
    private Integer durationMinutes = 0;

    /** 活动前精力 1-5 */
    private Integer beforeState;

    /** 活动后精力 1-5 */
    private Integer afterState;
}

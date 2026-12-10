package org.csu.lightcompanion.interest;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 兴趣小尝试表：15-40 分钟、校园内可执行、低成本；
 * 完成后记录享受度与精力变化，用于复盘"哪类活动更易带来投入感"。
 */
@Getter
@Setter
@Entity
@Table(name = "interest_try")
public class InterestTry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    /** 主题：运动/自然/创作/音乐/社交… */
    @Column(nullable = false, length = 64)
    private String topic;

    /** 小尝试标题 */
    @Column(nullable = false, length = 128)
    private String tryTitle;

    /** 计划时间 */
    private LocalDateTime plannedAt;

    /** 完成时间 */
    private LocalDateTime completedAt;

    /** 享受度 1-5 */
    private Integer enjoyment;

    /** 精力变化（完成前后差值） */
    private BigDecimal energyChange;
}

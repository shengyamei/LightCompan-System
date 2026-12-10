package org.csu.lightcompanion.score;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 状态分表：每日四维分与总分、完整度、基线版本。
 */
@Getter
@Setter
@Entity
@Table(name = "state_score")
public class StateScore {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    /** 评分日期 */
    @Column(nullable = false)
    private LocalDate scoreDate;

    private BigDecimal sleepScore;
    private BigDecimal activityScore;
    private BigDecimal moodScore;
    private BigDecimal bodyScore;

    /** 总分（缺失维度按剩余权重归一化） */
    private BigDecimal totalScore;

    /** 完整度 = 可用维度权重之和（0-1） */
    @Column(nullable = false)
    private BigDecimal completeness = BigDecimal.ZERO;

    /** 基线版本：general=通用基线 / personal_7d=个人 7 天滚动基线 */
    @Column(nullable = false)
    private String baselineVersion = "general";

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();
}

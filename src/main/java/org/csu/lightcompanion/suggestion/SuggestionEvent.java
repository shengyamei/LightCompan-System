package org.csu.lightcompanion.suggestion;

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
 * 建议事件表：展示/选择/换/不适合/关闭/完成打卡全链路留痕，支撑偏好学习与新鲜感计算。
 */
@Getter
@Setter
@Entity
@Table(name = "suggestion_event")
public class SuggestionEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private Long suggestionId;

    @Column(nullable = false)
    private LocalDateTime shownAt = LocalDateTime.now();

    /** 动作：shown/selected/skip/not_suitable/completed/closed_type */
    @Column(nullable = false, length = 32)
    private String action = "shown";

    /** 完成打卡时间 */
    private LocalDateTime completedAt;

    /** 完成反馈 1-5 */
    private Integer feedback;
}

package org.csu.lightcompanion.plan;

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
 * 轻计划表：用户选择的小行动与提醒，可单独开关、调时、暂停，不默认全开。
 */
@Getter
@Setter
@Entity
@Table(name = "plan_reminder")
public class PlanReminder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    /** 计划标题 */
    @Column(nullable = false, length = 128)
    private String title;

    /** 类型：suggestion（来自建议）/ interest（兴趣小尝试）/ custom（自定义） */
    @Column(nullable = false, length = 32)
    private String type = "custom";

    /** 提醒时间 HH:mm，空 = 不提醒 */
    @Column(length = 16)
    private String remindTime;

    /** 重复规则：none / daily / weekly */
    @Column(nullable = false, length = 32)
    private String repeatRule = "none";

    /** 开关（可暂停） */
    @Column(nullable = false)
    private Boolean enabled = true;

    /** 上次完成时间 */
    private LocalDateTime lastDoneAt;
}

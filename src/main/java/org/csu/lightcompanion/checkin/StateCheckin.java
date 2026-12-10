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
 * 主动反馈表：10 秒表单（情绪/精力/疲劳/睡眠感受/身体信号），全部可跳过。
 */
@Getter
@Setter
@Entity
@Table(name = "state_checkin")
public class StateCheckin {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false)
    private LocalDateTime checkedAt = LocalDateTime.now();

    /** 情绪词：很好/好/一般/有点累/很差… */
    private String mood;

    /** 精力 1-5 */
    private Integer energy;

    /** 疲劳 1-5 */
    private Integer fatigue;

    /** 睡眠感受：睡得好/一般/没睡够… */
    private String sleepFeeling;

    /** 身体信号：肩颈紧/头痛… */
    private String bodySignals;

    private String note;
}

package org.csu.lightcompanion.device;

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
 * 穿戴/手动数据表。
 * 规范要求五必填字段：source、device_name、measured_at、imported_at、is_demo。
 * 体重/体脂只在测量时间点存储，不做插值，也不进入每日状态分。
 */
@Getter
@Setter
@Entity
@Table(name = "device_data")
public class DeviceData {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    /** 来源：watch_csv / watch_json / manual / phone */
    @Column(nullable = false, length = 32)
    private String source;

    /** 设备名（来源标注） */
    @Column(nullable = false, length = 64)
    private String deviceName;

    /** 指标：steps / sleep_hours / heart_rate / weight / body_fat */
    @Column(nullable = false, length = 32)
    private String metric;

    @Column(nullable = false)
    private Double value;

    /** 测量时间（导入时统一对齐到分钟） */
    @Column(nullable = false)
    private LocalDateTime measuredAt;

    /** 导入时间 */
    @Column(nullable = false)
    private LocalDateTime importedAt = LocalDateTime.now();

    /** 演示数据隔离标记：演示数据与真实数据物理隔离，不进入真实统计 */
    @Column(nullable = false)
    private Boolean isDemo = false;
}

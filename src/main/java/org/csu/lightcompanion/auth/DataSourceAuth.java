package org.csu.lightcompanion.auth;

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
 * 数据源授权表：来源类型、设备名、授权状态、上次同步时间。
 */
@Getter
@Setter
@Entity
@Table(name = "data_source")
public class DataSourceAuth {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    /** 来源类型：watch_csv/watch_json/phone/manual/health_connect */
    @Column(nullable = false, length = 32)
    private String sourceType;

    @Column(nullable = false, length = 64)
    private String deviceName = "";

    @Column(nullable = false)
    private Boolean authorized = true;

    private LocalDateTime lastSyncAt;
}

package org.csu.lightcompanion;

import org.csu.lightcompanion.config.AppProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 轻伴（LightCompan）——大学生身心状态陪伴助手 后端服务入口。
 * 开启定时任务（每日状态分计算 + 提醒扫描）。
 */
@EnableScheduling
@EnableConfigurationProperties(AppProperties.class)
@SpringBootApplication
public class LightCompanSystemApplication {

    public static void main(String[] args) {
        SpringApplication.run(LightCompanSystemApplication.class, args);
    }

}

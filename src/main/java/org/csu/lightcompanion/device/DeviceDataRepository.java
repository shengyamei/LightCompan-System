package org.csu.lightcompanion.device;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface DeviceDataRepository extends JpaRepository<DeviceData, Long> {

    List<DeviceData> findByUserIdAndMeasuredAtBetweenOrderByMeasuredAtAsc(Long userId,
                                                                          LocalDateTime start, LocalDateTime end);

    List<DeviceData> findByUserIdAndMetricAndMeasuredAtBetweenOrderByMeasuredAtAsc(Long userId, String metric,
                                                                                   LocalDateTime start, LocalDateTime end);

    void deleteByUserId(Long userId);

    void deleteByUserIdAndIsDemo(Long userId, Boolean isDemo);
}

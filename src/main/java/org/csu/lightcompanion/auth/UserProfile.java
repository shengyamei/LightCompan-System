package org.csu.lightcompanion.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * 偏好与兴趣表：可用时间、兴趣、社交/音乐偏好、身体限制，
 * 以及偏好权重 JSON（建议排序 0.3 权重部分与"关闭此类"来源）。
 */
@Getter
@Setter
@Entity
@Table(name = "user_profile")
public class UserProfile {

    @Id
    private Long userId;

    /** 单次可用时间（分钟），建议过滤时要求 建议时长 <= 可用时间 */
    @Column(nullable = false)
    private Integer availableMinutes = 15;

    /** 兴趣主题，逗号分隔 */
    @Column(nullable = false, length = 255)
    private String interests = "";

    @Column(nullable = false, length = 64)
    private String socialPreference = "";

    @Column(nullable = false, length = 64)
    private String musicPreference = "";

    /** 身体限制，逗号分隔：膝伤,心慌… 与建议库禁忌匹配 */
    @Column(nullable = false, length = 255)
    private String bodyLimitations = "";

    /** 偏好权重 JSON：{"weights":{"运动":0.6}, "closedTags":["社交"]} */
    @Column(columnDefinition = "TEXT")
    private String preferenceWeights;
}

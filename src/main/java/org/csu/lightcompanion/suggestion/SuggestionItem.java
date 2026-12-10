package org.csu.lightcompanion.suggestion;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * 建议库表：文案与证据等级由临床医学成员编写审核。
 */
@Getter
@Setter
@Entity
@Table(name = "suggestion_item")
public class SuggestionItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 标题 */
    @Column(nullable = false, length = 128)
    private String title;

    /** 所需时长（分钟） */
    @Column(nullable = false)
    private Integer durationMinutes = 15;

    /** 标签，逗号分隔：运动/自然/安静/音乐/社交/创作… */
    @Column(nullable = false, length = 128)
    private String tags = "";

    /** 适合状态：偏低/平稳/较好/通用，逗号分隔 */
    @Column(nullable = false, length = 64)
    private String fitState = "通用";

    /** 禁忌（身体限制词），逗号分隔 */
    @Column(nullable = false, length = 128)
    private String contraindication = "";

    /** 证据等级：A 权威指南 / B 一般研究或专家共识 / C 团队经验 */
    @Column(nullable = false, length = 1)
    private String evidenceLevel = "C";

    /** 理由模板（离线降级时使用） */
    @Column(nullable = false, length = 255)
    private String reasonTemplate = "";
}

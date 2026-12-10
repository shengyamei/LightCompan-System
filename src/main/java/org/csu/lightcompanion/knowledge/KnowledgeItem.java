package org.csu.lightcompanion.knowledge;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

/**
 * 身体小百科表：可能因素、可尝试做法、红牌信号、证据等级与审核人
 * （内容由临床医学成员编写审核并标注来源）。
 */
@Getter
@Setter
@Entity
@Table(name = "knowledge_item")
public class KnowledgeItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 主题：熬夜/咖啡/痛经/肠胃… */
    @Column(nullable = false, length = 64)
    private String topic;

    /** 可能因素 */
    @Column(nullable = false, length = 512)
    private String possibleFactors = "";

    /** 可尝试做法 */
    @Column(nullable = false, length = 512)
    private String tryActions = "";

    /** 红牌信号（何时就医） */
    @Column(nullable = false, length = 255)
    private String redFlags = "";

    /** 证据等级：A 权威指南 / B 一般研究或专家共识 / C 团队经验 */
    @Column(nullable = false, length = 1)
    private String evidenceLevel = "C";

    /** 审核人（临床医学成员） */
    @Column(nullable = false, length = 64)
    private String reviewer = "";
}

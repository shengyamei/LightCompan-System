package org.csu.lightcompanion.knowledge;

import lombok.RequiredArgsConstructor;
import org.csu.lightcompanion.common.ApiResponse;
import org.csu.lightcompanion.common.BizException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 身体小百科与安全求助（只读、匿名可用，白名单）。
 * 内容由临床医学成员编写审核，红牌信号与就医建议见各条目。
 */
@RestController
@RequestMapping("/api/knowledge")
@RequiredArgsConstructor
public class KnowledgeController {

    private final KnowledgeItemRepository repository;

    /** 百科条目列表（可按主题关键词筛选） */
    @GetMapping
    public ApiResponse<List<KnowledgeItem>> list(@RequestParam(required = false) String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return ApiResponse.ok(repository.findAll());
        }
        return ApiResponse.ok(repository.findByTopicContainingOrderByIdAsc(keyword));
    }

    /** 条目详情 */
    @GetMapping("/{id}")
    public ApiResponse<KnowledgeItem> detail(@PathVariable Long id) {
        return ApiResponse.ok(repository.findById(id)
                .orElseThrow(() -> new BizException(404, "条目不存在")));
    }
}

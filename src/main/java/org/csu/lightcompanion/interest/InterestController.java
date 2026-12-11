package org.csu.lightcompanion.interest;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.csu.lightcompanion.ai.AiFallbackTemplates;
import org.csu.lightcompanion.ai.LlmService;
import org.csu.lightcompanion.common.ApiResponse;
import org.csu.lightcompanion.common.BizException;
import org.csu.lightcompanion.security.UserContext;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 兴趣探索接口：对话追问 + 主题提炼 + 3 张小尝试卡 + 参与反馈。
 * 只呈现"你在哪些活动后感觉更好"的事实，不贴"潜力"标签，决定权在用户。
 */
@RestController
@RequestMapping("/api/interests")
@RequiredArgsConstructor
public class InterestController {

    private final InterestTryRepository repository;
    private final InterestIdeaLibrary ideaLibrary;
    private final LlmService llmService;

    /** 主题列表（对话提炼的主题库） */
    private static final List<Map<String, Object>> TOPICS = List.of(
            Map.of("topic", "运动", "title", "操场慢走两圈",
                    "desc", "不带目标地走一走，感受身体动起来是什么感觉"),
            Map.of("topic", "自然", "title", "找一棵树看五分钟",
                    "desc", "在校园里选一棵树，观察它叶子的颜色和风吹过的样子"),
            Map.of("topic", "创作", "title", "写三行此刻的想法",
                    "desc", "不要求文笔，只把此刻脑子里飘过的三句话写下来"),
            Map.of("topic", "音乐", "title", "建一个‘今天想听’歌单",
                    "desc", "挑 5 首此刻想听的歌，放在同一个歌单里"),
            Map.of("topic", "社交", "title", "约同学一起吃饭",
                    "desc", "把‘随便吃个饭’变成一次有伴的午餐或晚餐")
    );

    /** 主题与小尝试卡（对话页使用） */
    @GetMapping("/topics")
    public ApiResponse<List<Map<String, Object>>> topics() {
        return ApiResponse.ok(TOPICS);
    }

    /**
     * 成员D 兴趣小尝试素材 20 条（内容安全审核版）：
     * 支持按主题筛选（如 topic=自然）；客户端用于"小尝试灵感"列表与换一批。
     */
    @GetMapping("/ideas")
    public ApiResponse<Map<String, Object>> ideas(@RequestParam(required = false) String topic) {
        List<InterestIdeaLibrary.Idea> list = ideaLibrary.all().stream()
                .filter(idea -> topic == null || topic.isBlank() || idea.topic().equals(topic))
                .toList();
        return ApiResponse.ok(Map.of(
                "version", ideaLibrary.version(),
                "source", ideaLibrary.source(),
                "total", list.size(),
                "ideas", list));
    }

    /** 兴趣对话：LLM 追问 + 提炼（提示词集中管理；离线/失败降级为固定引导语） */
    @PostMapping("/chat")
    public ApiResponse<Map<String, Object>> chat(@Valid @RequestBody ChatRequest req) {
        UserContext.require();
        String reply = llmService.interestDialogue(req.message());
        if (reply == null || reply.isBlank()) {
            reply = AiFallbackTemplates.interestWithEcho(req.message());
        }
        return ApiResponse.ok(Map.of("reply", reply, "offline", llmService.isOffline()));
    }

    public record ChatRequest(@NotBlank(message = "消息不能为空") String message) {
    }

    /** 用户的小尝试列表 */
    @GetMapping("/tries")
    public ApiResponse<List<InterestTry>> tries() {
        return ApiResponse.ok(repository.findTop50ByUserIdOrderByIdDesc(UserContext.require()));
    }

    public record TryRequest(
            @NotBlank(message = "主题不能为空") String topic,
            @NotBlank(message = "尝试标题不能为空") String tryTitle,
            @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime plannedAt) {
    }

    /** 选择小尝试（可同时加入轻计划，由客户端调用 /api/plans） */
    @PostMapping("/tries")
    @Transactional
    public ApiResponse<InterestTry> create(@Valid @RequestBody TryRequest req) {
        InterestTry t = new InterestTry();
        t.setUserId(UserContext.require());
        t.setTopic(req.topic());
        t.setTryTitle(req.tryTitle());
        t.setPlannedAt(req.plannedAt());
        return ApiResponse.ok(repository.save(t));
    }

    public record CompleteRequest(
            @Min(value = 1, message = "享受度取值 1-5") @Max(value = 5, message = "享受度取值 1-5") Integer enjoyment,
            BigDecimal energyChange) {
    }

    /** 完成小尝试并反馈享受度与精力变化（用于复盘哪类活动更易带来投入感） */
    @PostMapping("/tries/{id}/complete")
    @Transactional
    public ApiResponse<InterestTry> complete(@PathVariable Long id, @Valid @RequestBody CompleteRequest req) {
        Long userId = UserContext.require();
        InterestTry t = repository.findById(id)
                .filter(x -> x.getUserId().equals(userId))
                .orElseThrow(() -> new BizException(404, "小尝试不存在"));
        t.setCompletedAt(LocalDateTime.now());
        t.setEnjoyment(req.enjoyment());
        t.setEnergyChange(req.energyChange());
        return ApiResponse.ok(repository.save(t));
    }

    /** 复盘：按主题汇总享受度与精力变化（只呈现事实，n≥1 即展示样本量） */
    @GetMapping("/review")
    public ApiResponse<List<Map<String, Object>>> review() {
        Long userId = UserContext.require();
        List<InterestTry> all = repository.findTop50ByUserIdOrderByIdDesc(userId).stream()
                .filter(t -> t.getCompletedAt() != null)
                .toList();
        return ApiResponse.ok(all.stream()
                .collect(java.util.stream.Collectors.groupingBy(InterestTry::getTopic))
                .entrySet().stream()
                .map(e -> {
                    int n = e.getValue().size();
                    double enjoy = e.getValue().stream()
                            .filter(t -> t.getEnjoyment() != null)
                            .mapToDouble(InterestTry::getEnjoyment).average().orElse(0);
                    double energy = e.getValue().stream()
                            .filter(t -> t.getEnergyChange() != null)
                            .mapToDouble(t -> t.getEnergyChange().doubleValue()).average().orElse(0);
                    return Map.<String, Object>of("topic", e.getKey(), "count", n,
                            "avgEnjoyment", Math.round(enjoy * 10) / 10.0,
                            "avgEnergyChange", Math.round(energy * 10) / 10.0,
                            "note", n < 3 ? "样本较少，仅作观察" : "可能关联，值得继续观察");
                })
                .toList());
    }
}

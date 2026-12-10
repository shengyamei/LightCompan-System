package org.csu.lightcompanion.suggestion;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.csu.lightcompanion.ai.LlmService;
import org.csu.lightcompanion.auth.UserProfile;
import org.csu.lightcompanion.auth.UserProfileRepository;
import org.csu.lightcompanion.common.BizException;
import org.csu.lightcompanion.preference.PreferenceService;
import org.csu.lightcompanion.safety.SafetyService;
import org.csu.lightcompanion.score.ScoreService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 建议编排服务（组长核心模块）：
 * 流程 = 规则过滤（状态/可用时间/偏好/禁忌/红牌安全）→ 轻量打分
 * （匹配度 0.4 + 偏好 0.3 + 证据 0.2 + 新鲜感 0.1）→ 取前 3 →
 * LLM 生成理由（离线/失败降级理由模板）→ 用户选择/换/关闭全链路留痕。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SuggestionService {

    private final SuggestionItemRepository itemRepository;
    private final SuggestionEventRepository eventRepository;
    private final UserProfileRepository profileRepository;
    private final PreferenceService preferenceService;
    private final ScoreService scoreService;
    private final SafetyService safetyService;
    private final LlmService llmService;

    /**
     * 推荐 3 个可选微行动。
     *
     * @param excludeIds 换一批时排除的建议 ID（可空）
     */
    @Transactional
    public List<SuggestionView> recommend(Long userId, List<Long> excludeIds) {
        UserProfile profile = loadProfile(userId);
        Set<String> closedTags = preferenceService.getClosedTags(userId);
        Set<String> limitations = split(profile.getBodyLimitations());
        Map<String, Double> tagWeights = preferenceService.getWeights(userId);

        // 当前状态档位（无数据时按"平稳"处理，保证冷启动可用）
        ScoreService.TodayStatus status = scoreService.today(userId);
        String band = status.band() == null ? "平稳" : status.band();
        boolean safetyMode = safetyService.isInSafetyMode(userId);

        // 近 7 天展示事件（新鲜度 + 探索加成）
        LocalDateTime weekAgo = LocalDateTime.now().minusDays(7);
        List<SuggestionEvent> recent = eventRepository.findByUserIdAndShownAtAfter(userId, weekAgo);
        Map<Long, Long> shownCounts = recent.stream()
                .collect(Collectors.groupingBy(SuggestionEvent::getSuggestionId, Collectors.counting()));

        Set<Long> excludes = excludeIds == null ? Set.of() : new HashSet<>(excludeIds);

        // 1. 规则过滤
        List<SuggestionItem> candidates = itemRepository.findAll().stream()
                .filter(item -> {
                    if (excludes.contains(item.getId())) {
                        return false;
                    }
                    Set<String> tags = split(item.getTags());
                    // 用户关闭的类别
                    if (!closedTags.isEmpty() && tags.stream().anyMatch(closedTags::contains)) {
                        return false;
                    }
                    // 身体限制禁忌
                    Set<String> contra = split(item.getContraindication());
                    if (!contra.isEmpty() && limitations.stream().anyMatch(contra::contains)) {
                        return false;
                    }
                    // 可用时间
                    if (item.getDurationMinutes() > profile.getAvailableMinutes()) {
                        return false;
                    }
                    // 适合状态
                    if (!fitState(item.getFitState(), band)) {
                        return false;
                    }
                    // 红牌安全模式：不推荐运动类
                    if (safetyMode && tags.contains("运动")) {
                        return false;
                    }
                    return true;
                })
                .toList();

        // 2. 轻量打分并排序
        List<ScoredItem> scored = new ArrayList<>();
        for (SuggestionItem item : candidates) {
            Set<String> tags = split(item.getTags());
            double match = fitScore(item.getFitState(), band);
            double pref = tags.stream().mapToDouble(t -> tagWeights.getOrDefault(t, PreferenceService.DEFAULT_WEIGHT))
                    .average().orElse(PreferenceService.DEFAULT_WEIGHT);
            double evidence = switch (item.getEvidenceLevel()) {
                case "A" -> 1.0;
                case "B" -> 0.8;
                default -> 0.6;
            };
            long shown = shownCounts.getOrDefault(item.getId(), 0L);
            double fresh = Math.max(0.0, 1.0 - 0.25 * shown);
            double total = 0.4 * match + 0.3 * pref + 0.2 * evidence + 0.1 * fresh;
            scored.add(new ScoredItem(item, total));
        }
        scored.sort(Comparator.comparingDouble(ScoredItem::score).reversed());
        List<SuggestionItem> top3 = scored.stream().limit(3).map(ScoredItem::item).toList();

        // 3. 展示留痕 + 探索加成（防止信息茧房）
        for (SuggestionItem item : top3) {
            SuggestionEvent event = new SuggestionEvent();
            event.setUserId(userId);
            event.setSuggestionId(item.getId());
            event.setAction("shown");
            eventRepository.save(event);
        }
        List<String> topTags = top3.stream().flatMap(i -> split(i.getTags()).stream()).distinct().toList();
        Map<String, Long> tagShown = countTagShown(recent, topTags);
        preferenceService.applyExplorationBonus(userId, topTags, tagShown);

        // 4. 理由：LLM 组织语言（一次调用），失败/离线降级理由模板
        List<String> llmReasons = llmReasons(band, top3);
        List<SuggestionView> views = new ArrayList<>();
        for (int i = 0; i < top3.size(); i++) {
            SuggestionItem item = top3.get(i);
            String reason = (llmReasons != null && i < llmReasons.size() && !llmReasons.get(i).isBlank())
                    ? llmReasons.get(i)
                    : item.getReasonTemplate();
            views.add(new SuggestionView(item.getId(), item.getTitle(), item.getDurationMinutes(),
                    item.getTags(), item.getEvidenceLevel(), reason, safetyMode));
        }
        return views;
    }

    /** 用户动作：selected / skip / not_suitable（不适合我） */
    @Transactional
    public void action(Long userId, Long suggestionId, String action) {
        SuggestionItem item = itemRepository.findById(suggestionId)
                .orElseThrow(() -> new BizException(404, "建议不存在"));
        SuggestionEvent event = new SuggestionEvent();
        event.setUserId(userId);
        event.setSuggestionId(suggestionId);
        event.setAction(action);
        eventRepository.save(event);
        if ("not_suitable".equals(action)) {
            // 不适合我：按 0.1 反馈更新标签偏好（EMA）
            preferenceService.updateWeights(userId, new ArrayList<>(split(item.getTags())), 0.1);
        }
    }

    /** 完成打卡 + 反馈（1-5）：EMA 更新偏好权重，一次反馈不改变结论 */
    @Transactional
    public void complete(Long userId, Long suggestionId, int feedback) {
        if (feedback < 1 || feedback > 5) {
            throw new BizException("反馈取值 1-5");
        }
        SuggestionItem item = itemRepository.findById(suggestionId)
                .orElseThrow(() -> new BizException(404, "建议不存在"));
        SuggestionEvent event = new SuggestionEvent();
        event.setUserId(userId);
        event.setSuggestionId(suggestionId);
        event.setAction("completed");
        event.setCompletedAt(LocalDateTime.now());
        event.setFeedback(feedback);
        eventRepository.save(event);
        // 评分 1-5 → 0.15/0.3/0.5/0.75/0.95
        double normalized = 0.05 + feedback * 0.18;
        preferenceService.updateWeights(userId, new ArrayList<>(split(item.getTags())), normalized);
    }

    /** 建议历史（时间线用） */
    public List<SuggestionEvent> history(Long userId) {
        return eventRepository.findTop100ByUserIdOrderByShownAtDesc(userId);
    }

    /** 近 7 天各标签的展示次数（探索加成用） */
    private Map<String, Long> countTagShown(List<SuggestionEvent> recent, List<String> tags) {
        Map<Long, SuggestionItem> items = itemRepository.findAll().stream()
                .collect(Collectors.toMap(SuggestionItem::getId, i -> i));
        Map<String, Long> result = new HashMap<>();
        for (String tag : tags) {
            result.put(tag, 0L);
        }
        for (SuggestionEvent e : recent) {
            SuggestionItem item = items.get(e.getSuggestionId());
            if (item == null) {
                continue;
            }
            for (String tag : split(item.getTags())) {
                result.computeIfPresent(tag, (k, v) -> v + 1);
            }
        }
        return result;
    }

    /** LLM 为 3 条建议生成理由（每行一条）；失败/离线返回 null → 模板降级 */
    private List<String> llmReasons(String band, List<SuggestionItem> top3) {
        if (top3.isEmpty()) {
            return List.of();
        }
        StringBuilder ctx = new StringBuilder("用户当前状态档位：" + band + "。候选建议：");
        for (int i = 0; i < top3.size(); i++) {
            ctx.append(i + 1).append(".").append(top3.get(i).getTitle())
                    .append("（").append(top3.get(i).getDurationMinutes()).append(" 分钟）");
        }
        ctx.append("。请按编号每行输出一条不超过两句话的推荐理由，共 ").append(top3.size()).append(" 行。");
        String llm = llmService.suggestReason(ctx.toString());
        if (llm == null || llm.isBlank()) {
            return null;
        }
        List<String> lines = Arrays.stream(llm.split("\n"))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .toList();
        return lines.size() == top3.size() ? lines : null;
    }

    private boolean fitState(String fitState, String band) {
        if (fitState == null || fitState.isBlank() || fitState.contains("通用")) {
            return true;
        }
        return split(fitState).contains(band);
    }

    private double fitScore(String fitState, String band) {
        if (fitState == null || fitState.isBlank() || fitState.contains("通用")) {
            return 0.6;
        }
        return split(fitState).contains(band) ? 1.0 : 0.3;
    }

    private UserProfile loadProfile(Long userId) {
        return profileRepository.findById(userId).orElseGet(() -> {
            UserProfile p = new UserProfile();
            p.setUserId(userId);
            return profileRepository.save(p);
        });
    }

    private Set<String> split(String s) {
        if (s == null || s.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(s.split("[,，;；/]"))
                .map(String::trim)
                .filter(x -> !x.isEmpty())
                .collect(Collectors.toSet());
    }

    private record ScoredItem(SuggestionItem item, double score) {
    }

    /** 建议视图（含推荐理由） */
    public record SuggestionView(Long id, String title, Integer durationMinutes, String tags,
                                 String evidenceLevel, String reason, boolean safetyMode) {
    }
}

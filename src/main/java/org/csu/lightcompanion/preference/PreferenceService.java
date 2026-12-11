package org.csu.lightcompanion.preference;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.csu.lightcompanion.auth.UserProfile;
import org.csu.lightcompanion.auth.UserProfileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 反馈与偏好服务：
 * 1. 完成反馈后以指数移动平均（EMA，α=0.3）更新标签偏好权重，一次反馈不改变结论；
 * 2. 探索加成：对近期少展示的标签小幅加权，防止信息茧房；
 * 3. "关闭此类"：标签级关闭，可重新打开；
 * 4. 维度权重（高级设置）：睡眠/活动/情绪/身体，可调、非诊断。
 * <p>
 * 权重统一存 user_profile.preference_weights JSON：
 * {"weights":{"运动":0.62}, "closedTags":["社交"], "dimWeights":{"sleep":0.3,...}}
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PreferenceService {

    public static final double EMA_ALPHA = 0.3;
    public static final double DEFAULT_WEIGHT = 0.5;
    /** 探索加成幅度 */
    public static final double EXPLORATION_BONUS = 0.05;

    private final UserProfileRepository profileRepository;
    private final ObjectMapper objectMapper;

    /** 读取标签偏好权重（默认 0.5） */
    public Map<String, Double> getWeights(Long userId) {
        Map<String, Object> json = read(userId);
        Object weights = json.get("weights");
        if (!(weights instanceof Map<?, ?> m)) {
            return new HashMap<>();
        }
        Map<String, Double> result = new HashMap<>();
        m.forEach((k, v) -> result.put(String.valueOf(k), v instanceof Number n ? n.doubleValue() : DEFAULT_WEIGHT));
        return result;
    }

    /** 读取已关闭的标签集合 */
    public Set<String> getClosedTags(Long userId) {
        Map<String, Object> json = read(userId);
        Object closed = json.get("closedTags");
        Set<String> result = new HashSet<>();
        if (closed instanceof List<?> list) {
            list.forEach(x -> result.add(String.valueOf(x)));
        }
        return result;
    }

    /** 读取维度权重（高级设置） */
    public Map<String, Double> getDimWeights(Long userId) {
        Map<String, Object> json = read(userId);
        Object dim = json.get("dimWeights");
        Map<String, Double> result = new LinkedHashMap<>();
        if (dim instanceof Map<?, ?> m) {
            m.forEach((k, v) -> result.put(String.valueOf(k), v instanceof Number n ? n.doubleValue() : null));
        }
        return result;
    }

    /**
     * 读取情绪校准个人词典（key = moodDict）：
     * {"corrections":{"脑子像浆糊":{"lastMood":"疲惫","count":2}}, "confirmed":{"脑子像浆糊":"疲惫"}}
     */
    public Map<String, Object> getMoodDict(Long userId) {
        Map<String, Object> json = read(userId);
        Object dict = json.get("moodDict");
        Map<String, Object> result = new LinkedHashMap<>();
        if (dict instanceof Map<?, ?> m) {
            m.forEach((k, v) -> result.put(String.valueOf(k), v));
        }
        return result;
    }

    /** 保存情绪校准个人词典（连续 3 次同类纠正后由 MoodCalibrationService 写入） */
    @Transactional
    public void saveMoodDict(Long userId, Map<String, Object> moodDict) {
        UserProfile p = loadProfile(userId);
        Map<String, Object> json = read(userId);
        json.put("moodDict", moodDict);
        save(userId, p, json);
    }

    /**
     * 完成反馈后更新偏好权重：EMA new = α×feedback + (1-α)×old。
     * feedback ∈ [0,1]：不适合我=0.1、完成评分 5=0.95、1=0.15。
     */
    @Transactional
    public void updateWeights(Long userId, List<String> tags, double feedback) {
        UserProfile p = loadProfile(userId);
        Map<String, Object> json = read(userId);
        Map<String, Double> weights = new HashMap<>(getWeights(userId));
        for (String tag : tags) {
            double old = weights.getOrDefault(tag, DEFAULT_WEIGHT);
            double next = EMA_ALPHA * feedback + (1 - EMA_ALPHA) * old;
            weights.put(tag, Math.max(0.0, Math.min(1.0, next)));
        }
        json.put("weights", weights);
        save(userId, p, json);
    }

    /**
     * 探索加成：近 7 天展示次数 < 2 的标签 +0.05（上限 1.0），避免信息茧房。
     */
    @Transactional
    public void applyExplorationBonus(Long userId, List<String> tags, Map<String, Long> shownCounts) {
        if (tags.isEmpty()) {
            return;
        }
        UserProfile p = loadProfile(userId);
        Map<String, Object> json = read(userId);
        Map<String, Double> weights = new HashMap<>(getWeights(userId));
        boolean changed = false;
        for (String tag : tags) {
            long shown = shownCounts.getOrDefault(tag, 0L);
            if (shown < 2) {
                double old = weights.getOrDefault(tag, DEFAULT_WEIGHT);
                weights.put(tag, Math.min(1.0, old + EXPLORATION_BONUS));
                changed = true;
            }
        }
        if (changed) {
            json.put("weights", weights);
            save(userId, p, json);
        }
    }

    /** 关闭某一类建议（可重新打开） */
    @Transactional
    public void closeTag(Long userId, String tag) {
        UserProfile p = loadProfile(userId);
        Map<String, Object> json = read(userId);
        Set<String> closed = new HashSet<>(getClosedTags(userId));
        closed.add(tag);
        json.put("closedTags", new ArrayList<>(closed));
        save(userId, p, json);
    }

    /** 重新打开某一类 */
    @Transactional
    public void reopenTag(Long userId, String tag) {
        UserProfile p = loadProfile(userId);
        Map<String, Object> json = read(userId);
        Set<String> closed = new HashSet<>(getClosedTags(userId));
        closed.remove(tag);
        json.put("closedTags", new ArrayList<>(closed));
        save(userId, p, json);
    }

    /** 保存维度权重（高级设置，可调、非诊断） */
    @Transactional
    public void saveDimWeights(Long userId, Map<String, Double> weights) {
        UserProfile p = loadProfile(userId);
        Map<String, Object> json = read(userId);
        Map<String, Double> dim = new HashMap<>(getDimWeights(userId));
        weights.forEach((k, v) -> {
            if (v != null && v >= 0 && v <= 1) {
                dim.put(k, v);
            }
        });
        json.put("dimWeights", dim);
        save(userId, p, json);
    }

    private Map<String, Object> read(Long userId) {
        UserProfile p = profileRepository.findById(userId).orElse(null);
        if (p == null || p.getPreferenceWeights() == null || p.getPreferenceWeights().isBlank()) {
            return new LinkedHashMap<>();
        }
        try {
            Map<String, Object> json = objectMapper.readValue(p.getPreferenceWeights(),
                    new TypeReference<Map<String, Object>>() {
                    });
            return new LinkedHashMap<>(json);
        } catch (Exception e) {
            log.warn("偏好权重 JSON 解析失败，按空处理", e);
            return new LinkedHashMap<>();
        }
    }

    private UserProfile loadProfile(Long userId) {
        return profileRepository.findById(userId).orElseGet(() -> {
            UserProfile p = new UserProfile();
            p.setUserId(userId);
            return profileRepository.save(p);
        });
    }

    private void save(Long userId, UserProfile p, Map<String, Object> json) {
        try {
            p.setPreferenceWeights(objectMapper.writeValueAsString(json));
            profileRepository.save(p);
        } catch (Exception e) {
            log.error("保存偏好权重失败: userId={}", userId, e);
        }
    }
}

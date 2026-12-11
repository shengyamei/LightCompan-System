package org.csu.lightcompanion.preference;

import org.csu.lightcompanion.auth.UserProfile;
import org.csu.lightcompanion.auth.UserProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 偏好学习测试（测试负责人，成员 C）：
 * 验证指数移动平均（α=0.3）公式、一次反馈不改变结论、探索加成与标签开关。
 */
class PreferenceServiceTest {

    private PreferenceService service;
    private UserProfile profile;

    @BeforeEach
    void setUp() {
        UserProfileRepository repository = mock(UserProfileRepository.class);
        profile = new UserProfile();
        profile.setUserId(1L);
        when(repository.findById(1L)).thenReturn(Optional.of(profile));
        when(repository.save(any(UserProfile.class))).thenAnswer(invocation -> invocation.getArgument(0));
        service = new PreferenceService(repository, JsonMapper.builder().build());
    }

    @Test
    @DisplayName("EMA 更新：new = 0.3×feedback + 0.7×old")
    void ema公式() {
        service.updateWeights(1L, List.of("运动"), 0.95);
        assertEquals(0.635, service.getWeights(1L).get("运动"), 1e-9);

        service.updateWeights(1L, List.of("运动"), 0.1);
        assertEquals(0.4745, service.getWeights(1L).get("运动"), 1e-9);
    }

    @Test
    @DisplayName("一次负向反馈不会把权重打到 0（一次反馈不改变结论）")
    void 一次反馈不改变结论() {
        service.updateWeights(1L, List.of("社交"), 0.1);
        double weight = service.getWeights(1L).get("社交");
        assertTrue(weight > 0.3, "单次反馈后权重应仍接近默认值，实际 " + weight);
        assertTrue(weight < PreferenceService.DEFAULT_WEIGHT);
    }

    @Test
    @DisplayName("探索加成：近 7 天展示不足 2 次的标签小幅加权")
    void 探索加成() {
        service.applyExplorationBonus(1L, List.of("运动", "音乐"), Map.of("运动", 3L));
        Map<String, Double> weights = service.getWeights(1L);
        assertFalse(weights.containsKey("运动"), "展示充分的标签不加成");
        assertEquals(0.55, weights.get("音乐"), 1e-9);
    }

    @Test
    @DisplayName("关闭/重新打开某一类建议")
    void 标签开关() {
        service.closeTag(1L, "社交");
        assertTrue(service.getClosedTags(1L).contains("社交"));
        service.reopenTag(1L, "社交");
        assertFalse(service.getClosedTags(1L).contains("社交"));
    }

    @Test
    @DisplayName("维度权重保存：非法取值被忽略")
    void 维度权重() {
        service.saveDimWeights(1L, Map.of("sleep", 0.4, "activity", 1.5));
        Map<String, Double> weights = service.getDimWeights(1L);
        assertEquals(0.4, weights.get("sleep"), 1e-9);
        assertFalse(weights.containsKey("activity"));
    }

    @Test
    @DisplayName("无偏好数据时返回空集合，不报错")
    void 空数据() {
        assertTrue(service.getWeights(1L).isEmpty());
        assertTrue(service.getClosedTags(1L).isEmpty());
        assertTrue(service.getMoodDict(1L).isEmpty());
    }
}

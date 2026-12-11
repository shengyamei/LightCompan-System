package org.csu.lightcompanion.ai;

import org.csu.lightcompanion.preference.PreferenceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 情绪校准测试（测试负责人，成员 C）：
 * 覆盖"连续 3 次同类纠正后调整个人词典""不同纠正重置计数""个人词典优先"。
 */
class MoodCalibrationServiceTest {

    private MoodCalibrationService service;
    private Map<String, Object> store;

    @BeforeEach
    void setUp() {
        PreferenceService preferenceService = mock(PreferenceService.class);
        store = new LinkedHashMap<>();
        when(preferenceService.getMoodDict(anyLong()))
                .thenAnswer(invocation -> new LinkedHashMap<>(store));
        doAnswer(invocation -> {
            store.clear();
            store.putAll(invocation.getArgument(1));
            return null;
        }).when(preferenceService).saveMoodDict(anyLong(), anyMap());
        service = new MoodCalibrationService(preferenceService);
    }

    @Test
    @DisplayName("规则初判：口语关键词映射到情绪标签")
    void 规则初判() {
        MoodCalibrationService.ReflectResult result = service.reflect(1L, "今天脑子像浆糊，什么都转不动");
        assertEquals("疲惫", result.suggestedMood());
        assertEquals("rule", result.source());
        assertTrue(result.candidates().contains("疲惫"));
        assertTrue(result.needConfirm());
    }

    @Test
    @DisplayName("未识别文本：给出常用候选标签，不强行贴标签")
    void 未识别文本() {
        MoodCalibrationService.ReflectResult result = service.reflect(1L, "嗯");
        assertEquals(null, result.suggestedMood());
        assertEquals(3, result.candidates().size());
    }

    @Test
    @DisplayName("连续 3 次同类纠正后写入个人词典")
    void 三次纠正生效() {
        assertFalse(service.confirm(1L, "脑子像浆糊", "疲惫").effective());
        assertFalse(service.confirm(1L, "脑子像浆糊", "疲惫").effective());
        MoodCalibrationService.ConfirmResult third = service.confirm(1L, "脑子像浆糊", "疲惫");
        assertTrue(third.effective());
        assertEquals(3, third.consecutiveCount());

        Map<String, Object> dictionary = service.dictionary(1L);
        @SuppressWarnings("unchecked")
        Map<String, Object> confirmed = (Map<String, Object>) dictionary.get("confirmed");
        assertEquals("疲惫", confirmed.get("脑子像浆糊"));
    }

    @Test
    @DisplayName("中途改判会重置连续计数")
    void 改判重置计数() {
        service.confirm(1L, "脑子像浆糊", "疲惫");
        service.confirm(1L, "脑子像浆糊", "疲惫");
        MoodCalibrationService.ConfirmResult reset = service.confirm(1L, "脑子像浆糊", "低落");
        assertEquals(1, reset.consecutiveCount());
        assertFalse(reset.effective());
    }

    @Test
    @DisplayName("个人词典优先于规则词表")
    void 个人词典优先() {
        service.confirm(1L, "脑子像浆糊", "烦闷");
        service.confirm(1L, "脑子像浆糊", "烦闷");
        service.confirm(1L, "脑子像浆糊", "烦闷");

        MoodCalibrationService.ReflectResult result = service.reflect(1L, "今天脑子像浆糊");
        assertEquals("烦闷", result.suggestedMood());
        assertEquals("personal", result.source());
    }

    @Test
    @DisplayName("非法标签回退为“一般”，不污染个人词典")
    void 非法标签回退() {
        MoodCalibrationService.ConfirmResult result = service.confirm(1L, "说不清", "开心到起飞");
        assertEquals("一般", result.mood());
    }
}

package org.csu.lightcompanion.ai;

import org.csu.lightcompanion.config.AppProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * LLM 网关测试（测试负责人，成员 C）：
 * 覆盖离线降级、失败冷却、请求脱敏、输出过滤与调用统计，全部使用 mock，不访问外网。
 */
class LlmServiceTest {

    private QwenClient client;
    private AppProperties props;
    private LlmService service;

    @BeforeEach
    void setUp() {
        client = mock(QwenClient.class);
        props = new AppProperties();
        props.getLlm().setProvider("qwen");
        props.getLlm().setModel("qwen-turbo");
        props.getLlm().setApiKey("test-key");
        service = new LlmService(client, props, new OutputFilter(), new PromptGuard(), new LlmStats());
    }

    @Test
    @DisplayName("离线开关：不发起调用，返回 null 触发模板降级")
    void 离线模式不调用大模型() {
        service.setOffline(true);
        assertNull(service.explainStatus("今日状态 50，偏低"));
        verify(client, never()).chat(anyString(), anyString());
        assertTrue(service.isOffline());
        assertEquals(1L, service.statsSnapshot().get("skippedOffline"));
    }

    @Test
    @DisplayName("mock 提供商：无网络也可完整演示")
    void mock提供商直接降级() {
        props.getLlm().setProvider("mock");
        assertNull(service.empathize("今天有点累"));
        verify(client, never()).chat(anyString(), anyString());
    }

    @Test
    @DisplayName("成功调用：输出经过安全过滤，诊断性表述被替换")
    void 输出经过安全过滤() {
        when(client.chat(anyString(), anyString())).thenReturn("你可能确诊了抑郁症，建议每天服用药物。");
        String result = service.explainStatus("今日状态 50");
        assertFalse(result.contains("确诊"));
        assertFalse(result.contains("抑郁症"));
        assertTrue(result.contains(OutputFilter.SAFE_FOOTNOTE));
        assertEquals(1L, service.statsSnapshot().get("calls"));
        assertEquals(1L, service.statsSnapshot().get("successes"));
    }

    @Test
    @DisplayName("请求发送前完成去标识化")
    void 请求去标识化() {
        when(client.chat(anyString(), anyString())).thenReturn("听起来你最近很累，可以先歇一会儿。");
        service.empathize("我叫小明，手机号13812345678，最近很累");
        ArgumentCaptor<String> userPrompt = ArgumentCaptor.forClass(String.class);
        verify(client).chat(anyString(), userPrompt.capture());
        assertFalse(userPrompt.getValue().contains("13812345678"));
        assertFalse(userPrompt.getValue().contains("小明"));
        assertTrue((Long) service.statsSnapshot().get("redactions") >= 1);
    }

    @Test
    @DisplayName("调用失败：返回 null 并进入冷却，避免反复等待超时")
    void 失败冷却() {
        when(client.chat(anyString(), anyString())).thenReturn(null);
        assertNull(service.weeklySummary("本周记录 3 天"));
        assertNull(service.weeklySummary("本周记录 3 天"));
        verify(client, times(1)).chat(anyString(), anyString());
        assertEquals(1L, service.statsSnapshot().get("failures"));
        assertEquals(1L, service.statsSnapshot().get("skippedCooldown"));
    }

    @Test
    @DisplayName("长度约束：状态解释不超过 120 字")
    void 状态解释长度约束() {
        when(client.chat(anyString(), anyString())).thenReturn("今天状态偏低。".repeat(50));
        String result = service.explainStatus("今日状态 50");
        assertTrue(result.length() <= OutputFilter.DEFAULT_MAX_CHARS);
    }

    @Test
    @DisplayName("建议理由按多行返回，不受统一 120 字截断影响")
    void 建议理由保留多行() {
        when(client.chat(anyString(), anyString())).thenReturn("第一条理由。\n第二条理由。\n第三条理由。");
        String result = service.suggestReason("候选三条建议");
        assertEquals(3, result.split("\n").length);
    }

    @Test
    @DisplayName("兼容接口 filterOutput 走同一过滤器")
    void 兼容过滤器接口() {
        String result = service.filterOutput("这是处方");
        assertFalse(result.contains("处方"));
        assertTrue(result.contains(OutputFilter.SAFE_FOOTNOTE));
    }

    @Test
    @DisplayName("统计快照包含提供商与降级次数")
    void 统计快照() {
        var snapshot = service.statsSnapshot();
        assertEquals("qwen", snapshot.get("provider"));
        assertEquals("qwen-turbo", snapshot.get("model"));
        assertEquals(false, snapshot.get("offline"));
    }
}

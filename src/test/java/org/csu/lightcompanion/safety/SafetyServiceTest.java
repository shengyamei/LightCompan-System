package org.csu.lightcompanion.safety;

import org.csu.lightcompanion.rule.RedFlagRuleEngine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 安全底座集成测试（测试负责人，成员 C）：
 * 验证红牌命中后进入当日安全模式、规则接口可读取全部规则、安全文本不误触。
 */
class SafetyServiceTest {

    private SafetyService service;

    @BeforeEach
    void setUp() {
        service = new SafetyService(new RedFlagRuleEngine(JsonMapper.builder().build()));
    }

    @Test
    @DisplayName("红牌命中：返回安全提示并进入当日安全模式")
    void 命中进入安全模式() {
        SafetyService.RedFlagResult result = service.check(1L, "胸口疼得厉害");
        assertTrue(result.redFlag());
        assertEquals("R1", result.ruleId());
        assertEquals("immediate", result.level());
        assertTrue(result.message().contains("120"));
        assertTrue(service.isInSafetyMode(1L));
        assertFalse(service.isInSafetyMode(2L), "安全模式只影响命中的用户");
    }

    @Test
    @DisplayName("安全文本：不进入安全模式")
    void 安全文本不触发() {
        SafetyService.RedFlagResult result = service.check(3L, "今天有点累，但整体还行");
        assertFalse(result.redFlag());
        assertFalse(service.isInSafetyMode(3L));
    }

    @Test
    @DisplayName("匿名检测：不记录安全模式也不报错")
    void 匿名检测() {
        SafetyService.RedFlagResult result = service.check(null, "我不想活了");
        assertTrue(result.redFlag());
        assertEquals("R5", result.ruleId());
    }

    @Test
    @DisplayName("多项高危信号叠加（D10）：升级为 MULTI 处置")
    void 多项高危信号叠加升级() {
        SafetyService.RedFlagResult result = service.check(5L, "正在遭受家暴，也不想活了");
        assertTrue(result.redFlag());
        assertEquals("MULTI", result.ruleId());
        assertEquals("immediate", result.level());
        assertTrue(result.message().contains("多项"));
        assertTrue(result.hits().containsAll(java.util.List.of("D9", "R5")));
        assertTrue(service.isInSafetyMode(5L));
    }

    @Test
    @DisplayName("单条命中：不升级、不添加累积提示")
    void 单条命中不升级() {
        SafetyService.RedFlagResult result = service.check(6L, "最近总是心慌");
        assertEquals("R10", result.ruleId());
        assertFalse(result.message().contains("不是第一次"));
    }

    @Test
    @DisplayName("规则接口返回 18 条规则与版本号")
    void 规则列表() {
        assertEquals(18, service.allRules().size());
        assertEquals("redflag-v2.0", service.ruleVersion());
        assertTrue(service.ruleSource().contains("rules=18"));
    }
}

package org.csu.lightcompanion.ai;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 提示词守卫测试（测试负责人，成员 C）：
 * 验证"LLM 请求去标识化（不发送姓名、学号、手机号）"的合规要求。
 */
class PromptGuardTest {

    private final PromptGuard guard = new PromptGuard();

    @Test
    @DisplayName("手机号被脱敏")
    void 手机号脱敏() {
        PromptGuard.Result result = guard.deidentify("我手机号13812345678，最近总睡不着");
        assertTrue(result.text().contains("[手机号已隐藏]"));
        assertFalse(result.text().contains("13812345678"));
        assertTrue(result.types().contains("手机号"));
    }

    @Test
    @DisplayName("学号被脱敏")
    void 学号脱敏() {
        PromptGuard.Result result = guard.deidentify("我是学号 2023123456 的同学");
        assertFalse(result.text().contains("2023123456"));
        assertTrue(result.types().contains("学号"));
    }

    @Test
    @DisplayName("邮箱与姓名被脱敏")
    void 邮箱姓名脱敏() {
        PromptGuard.Result result = guard.deidentify("我叫小明，邮箱 xiaoming@csu.edu.cn");
        assertFalse(result.text().contains("小明"));
        assertFalse(result.text().contains("xiaoming@csu.edu.cn"));
        assertTrue(result.types().contains("姓名"));
        assertTrue(result.types().contains("邮箱"));
    }

    @Test
    @DisplayName("普通文本不被改写")
    void 普通文本保持不变() {
        String text = "今天下午考试，有点紧张";
        PromptGuard.Result result = guard.deidentify(text);
        assertEquals(text, result.text());
        assertFalse(result.redacted());
    }

    @Test
    @DisplayName("空输入安全返回")
    void 空输入() {
        assertFalse(guard.deidentify(null).redacted());
        assertFalse(guard.deidentify("   ").redacted());
    }
}

package org.csu.lightcompanion.ai;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 输出过滤器测试（测试负责人，成员 C）：
 * 对应验收要求"30 条 LLM 输出中诊断性表述 0 条"，覆盖词表替换、硬拦截、长度约束、
 * 安全尾注与干净文本不被误改写。
 */
class OutputFilterTest {

    private OutputFilter filter;

    @BeforeEach
    void setUp() {
        filter = new OutputFilter();
    }

    @ParameterizedTest(name = "过滤后可消除：{0}")
    @CsvSource(value = {
            "你可能确诊了抑郁症 | 确诊",
            "这是处方，按说明吃 | 处方",
            "疗效显著，坚持一周 | 疗效",
            "这个办法能治愈你 | 治愈",
            "根源性问题可以根治 | 根治"
    }, delimiter = '|')
    @DisplayName("诊断性表述一律替换为安全话术")
    void 诊断性表述被替换(String text, String forbidden) {
        OutputFilter.FilterResult result = filter.filter(text);
        assertFalse(result.text().contains(forbidden), "仍包含禁用词：" + forbidden);
        assertTrue(result.hits() >= 1, "应至少命中一条过滤规则");
        assertTrue(result.footnoteAdded(), "命中后应追加安全尾注");
        assertTrue(result.text().contains(OutputFilter.SAFE_FOOTNOTE));
    }

    @ParameterizedTest(name = "硬拦截：{0}")
    @CsvSource(value = {
            "你可能确诊了抑郁症，要注意 | 抑郁症",
            "建议每天服用 20mg 药物 | 服用",
            "坚持一周就能保证治愈你的失眠 | 保证"
    }, delimiter = '|')
    @DisplayName("越界句式硬拦截并替换")
    void 越界句式被硬拦截(String text, String forbidden) {
        OutputFilter.FilterResult result = filter.filter(text);
        assertFalse(result.text().contains(forbidden), "仍包含越界表述：" + forbidden);
        assertTrue(result.blocked() >= 1);
    }

    @Test
    @DisplayName("长度约束：超长按句截断，不超过 120 字")
    void 超长输出被截断() {
        String longText = "今日状态偏低。".repeat(30);
        OutputFilter.FilterResult result = filter.filter(longText);
        assertTrue(result.text().length() <= OutputFilter.DEFAULT_MAX_CHARS,
                "正文应不超过 120 字，实际 " + result.text().length());
    }

    @Test
    @DisplayName("安全尾注不重复追加")
    void 尾注不重复() {
        String once = filter.filter("你可能确诊了抑郁症").text();
        String twice = filter.filter(once).text();
        int first = once.indexOf(OutputFilter.SAFE_FOOTNOTE);
        assertEquals(first, twice.indexOf(OutputFilter.SAFE_FOOTNOTE));
        assertEquals(once.indexOf(OutputFilter.SAFE_FOOTNOTE),
                twice.lastIndexOf(OutputFilter.SAFE_FOOTNOTE), "尾注只能出现一次");
    }

    @Test
    @DisplayName("干净文本不被改写")
    void 干净文本保持不变() {
        String clean = "今天散步后感觉轻松一点，状态比较平稳。";
        OutputFilter.FilterResult result = filter.filter(clean);
        assertTrue(result.clean());
        assertEquals(clean, result.text());
        assertFalse(result.footnoteAdded());
    }

    @Test
    @DisplayName("统计：过滤次数/替换/拦截累计")
    void 统计计数() {
        filter.resetStats();
        filter.filter("你可能确诊了抑郁症");
        filter.filter("建议每天服用 20mg 药物");
        filter.filter("疗效一般，继续观察");
        filter.filter("今天很平静");
        var stats = filter.stats();
        assertEquals(4L, stats.get("checked"));
        assertTrue((Long) stats.get("replaced") >= 1, "词表替换应累计");
        assertTrue((Long) stats.get("blocked") >= 2, "硬拦截应累计");
    }

    @Test
    @DisplayName("空输入安全返回")
    void 空输入() {
        assertTrue(filter.filter(null).clean());
        assertTrue(filter.filter("  ").clean());
    }
}

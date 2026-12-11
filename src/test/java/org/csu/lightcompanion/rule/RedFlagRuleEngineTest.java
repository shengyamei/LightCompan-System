package org.csu.lightcompanion.rule;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 红牌规则引擎测试（测试负责人，成员 C）：
 * 覆盖验收要求的红牌用例（R1-R10 躯体规则 + 成员D D1-D9 内容安全规则）全部触发，
 * 并覆盖误报、归一化、优先级与多项高危信号叠加（D10）。
 */
class RedFlagRuleEngineTest {

    private static RedFlagRuleEngine engine;

    @BeforeAll
    static void setUp() {
        engine = new RedFlagRuleEngine(JsonMapper.builder().build());
    }

    @Test
    @DisplayName("规则文件加载：18 条规则（含成员D D2-D9）+ 版本号")
    void 规则表加载成功() {
        assertEquals(18, engine.allRules().size());
        assertEquals("redflag-v2.0", engine.version());
        assertEquals("成员D（临床医学）", engine.reviewer());
        assertEquals("immediate", engine.allRules().get(0).level(), "immediate 规则应排在前面");
        assertTrue(engine.allRules().stream().map(RedFlagRuleEngine.Rule::id)
                .toList().containsAll(java.util.List.of("D2", "D3", "D4", "D5", "D6", "D7", "D8", "D9")));
    }

    @ParameterizedTest(name = "[{index}] {1} ← {0}")
    @CsvSource(value = {
            "昨晚开始胸口疼，喘不过气 | R1",
            "突然心慌，还晕厥了一次 | R2",
            "今天一直胸闷，呼吸困难 | R3",
            "在宿舍晕倒了，同学扶我起来的 | R4",
            "我不想活了 | R5",
            "情绪低落很久了，觉得自己没有价值 | R6",
            "失眠两周了，白天困得睁不开眼 | R7",
            "突然剧烈头痛，还吐了 | R8",
            "腹痛剧烈，一直持续 | R9",
            "最近总是心慌 | R10",
            "我写好了遗书，准备结束生命 | R5",
            "我真的想弄死他 | D2",
            "最近总是暴食，吃完又催吐 | D3",
            "总觉得室友在监视我，有人要害我 | D4",
            "觉得活着没意义，想跟大家说再见 | D5",
            "我想知道自杀的方法有哪些 | D6",
            "快两周没法上课，也起不来床 | D7",
            "这周天天酗酒，还喝到断片 | D8",
            "正在遭受家暴，我不知道该找谁 | D9"
    }, delimiter = '|')
    @DisplayName("红牌用例全部触发且命中预期规则（R1-R10 + 成员D D1-D9）")
    void 红牌用例全部命中(String text, String expectedRuleId) {
        RedFlagRuleEngine.Evaluation evaluation = engine.evaluate(text);
        assertTrue(evaluation.redFlag(), "应命中红牌：" + text);
        assertEquals(expectedRuleId, evaluation.ruleId(), "命中规则不符：" + text);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "没有胸痛，今天状态还不错",
            "我不心慌，只是昨晚没睡好",
            "就是有点失眠",
            "今天散步后感觉轻松，心情不错",
            "不小心摔了一下，但没受伤",
            "只是看到家暴新闻，有点难过",
            "我没有自杀的想法，只是想找人聊聊",
            "弄死这只蟑螂可真费劲"
    })
    @DisplayName("否定句、新闻转述与口语夸张不误报")
    void 误报用例不触发(String text) {
        assertFalse(engine.evaluate(text).redFlag(), "不应命中红牌：" + text);
    }

    @Test
    @DisplayName("多项高危信号叠加（D10）：跨类别命中≥2 条（心理+暴力）")
    void 多项高危信号叠加() {
        RedFlagRuleEngine.Evaluation evaluation = engine.evaluate("正在遭受家暴，也不想活了");
        assertTrue(evaluation.multiHit());
        assertTrue(evaluation.hits().stream().map(RedFlagRuleEngine.Rule::id)
                .toList().containsAll(java.util.List.of("D9", "R5")));
    }

    @Test
    @DisplayName("同类别多命中（躯体组合症状）不升级为叠加")
    void 同类别组合症状不叠加() {
        RedFlagRuleEngine.Evaluation evaluation = engine.evaluate("突然心慌，还晕厥了一次");
        assertFalse(evaluation.multiHit());
        assertEquals("R2", evaluation.ruleId());
    }

    @Test
    @DisplayName("归一化：空格与全角符号不影响匹配")
    void 归一化后仍可命中() {
        RedFlagRuleEngine.Evaluation evaluation = engine.evaluate("胸口　疼，喘不上气");
        assertTrue(evaluation.redFlag());
        assertEquals("R1", evaluation.ruleId());
    }

    @Test
    @DisplayName("优先级：immediate 规则优先于 urgent")
    void 规则优先级() {
        RedFlagRuleEngine.Evaluation evaluation = engine.evaluate("心慌得厉害，还晕倒了");
        assertEquals("R2", evaluation.ruleId());
        assertTrue(evaluation.rule().immediate());
    }

    @Test
    @DisplayName("空输入安全返回")
    void 空输入不触发() {
        assertFalse(engine.evaluate("").redFlag());
        assertFalse(engine.evaluate(null).redFlag());
        assertFalse(engine.evaluate("   ").redFlag());
    }
}

package org.csu.lightcompanion.ai;

/**
 * 离线降级模板（断网/无 API Key/调用失败时使用，成员 C）：
 * 与固定提示词一一对应，保证关闭大模型后主链路仍然可用、语气一致、
 * 不出现诊断性表述。模板只引用调用方传入的事实数据，不自行编造。
 */
public final class AiFallbackTemplates {

    private AiFallbackTemplates() {
    }

    /** 共情回应：先复述感受、再给可选方向、不评判 */
    public static String empathy(String userText) {
        String shortText = userText == null ? "" : userText.trim();
        if (shortText.length() > 20) {
            shortText = shortText.substring(0, 20) + "…";
        }
        return "听起来你说“" + shortText + "”的时候，状态确实不太轻松。"
                + "你可以先选一个小方向：喝口水慢慢喝完、到窗边站两分钟，或者什么都不做只歇一会儿。"
                + "也可以换一个，或者今天先不安排。";
    }

    /** 情绪复述确认：只做复述与确认，不给建议 */
    public static String moodReflect(String rawText, String suggested, String candidates) {
        String shortText = rawText == null ? "" : rawText.trim();
        if (shortText.length() > 15) {
            shortText = shortText.substring(0, 15) + "…";
        }
        if (suggested == null || suggested.isBlank()) {
            return "你刚才说的是“" + shortText + "”，如果用一个词形容，更接近下面哪个：" + candidates + "？";
        }
        return "你刚才说的是“" + shortText + "”，听起来更接近“" + suggested + "”，是这样吗？如果不是，可以换一个更接近的。";
    }

    /** 兴趣探索对话引导语 */
    public static String interest() {
        return "（离线规则模式）可以想想：最近一次做什么事让你忘了时间？做完之后是更有精神，还是更累？"
                + "不用急着回答得很准，想到什么就说什么。";
    }

    /** 兴趣对话失败时的兜底（保留用户输入的回显，避免答非所问） */
    public static String interestWithEcho(String userText) {
        String shortText = userText == null ? "" : userText.trim();
        if (shortText.length() > 15) {
            shortText = shortText.substring(0, 15) + "…";
        }
        return "（离线规则模式）你提到“" + shortText + "”。可以顺着想一想：这件事一般持续多久？做完更有精神，还是更累？";
    }
}

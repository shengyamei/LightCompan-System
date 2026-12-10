package org.csu.lightcompanion.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 业务配置（application.yaml 中 app.* 段）：
 * - jwt：签名密钥与有效期
 * - llm：大模型接入与断网降级开关
 */
@Data
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private Jwt jwt = new Jwt();
    private Llm llm = new Llm();

    @Data
    public static class Jwt {
        /** HMAC-SHA256 签名密钥 */
        private String secret;
        /** 有效期（分钟），默认 7 天 */
        private int expireMinutes = 10080;
    }

    @Data
    public static class Llm {
        /** 提供商：qwen | mock */
        private String provider = "qwen";
        /** 大模型 API Key（免费额度），为空或 offline=true 时自动降级模板 */
        private String apiKey = "";
        /** OpenAI 兼容协议地址 */
        private String baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1";
        /** 模型名 */
        private String model = "qwen-turbo";
        /** 单次调用超时（秒） */
        private int timeoutSeconds = 10;
        /** 断网降级开关：true = 全部 LLM 调用走本地模板，主链路不阻塞 */
        private boolean offline = false;
    }
}

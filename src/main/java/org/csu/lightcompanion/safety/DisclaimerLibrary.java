package org.csu.lightcompanion.safety;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 免责声明与合规文案库（成员D 内容，成员C 工程化）：
 * 1. 产品免责声明、高危情形提示、数据与隐私、能力边界、就医建议、红牌弹窗共 6 条，
 *    从 content/disclaimers.json 加载，随文件版本与审核人管理；
 * 2. 供首页固定展示与红牌弹窗使用（GET /api/safety/disclaimer，白名单匿名可用）；
 * 3. 文案变更由临床医学成员复核后更新文件，不需要改代码；加载失败拒绝启动。
 */
@Slf4j
@Component
public class DisclaimerLibrary {

    private static final String RESOURCE = "content/disclaimers.json";

    private final String version;
    private final String reviewer;
    private final List<Item> items;

    public DisclaimerLibrary(ObjectMapper objectMapper) {
        JsonNode root = load(objectMapper);
        this.version = root.path("version").asText("disclaimer-v1.0");
        this.reviewer = root.path("reviewer").asText("成员D（临床医学）");
        List<Item> parsed = new ArrayList<>();
        for (JsonNode node : root.path("items")) {
            String content = node.path("content").asText("").trim();
            if (content.isEmpty()) {
                continue;
            }
            parsed.add(new Item(
                    node.path("key").asText(""),
                    node.path("title").asText(""),
                    content));
        }
        if (parsed.isEmpty()) {
            throw new IllegalStateException("免责声明文案库为空，拒绝启动: " + RESOURCE);
        }
        this.items = List.copyOf(parsed);
        log.info("免责声明文案库已加载: version={}, items={}", version, items.size());
    }

    public List<Item> all() {
        return items;
    }

    public String version() {
        return version;
    }

    public String reviewer() {
        return reviewer;
    }

    private JsonNode load(ObjectMapper objectMapper) {
        try (InputStream in = new ClassPathResource(RESOURCE).getInputStream()) {
            return objectMapper.readTree(in);
        } catch (Exception e) {
            log.error("免责声明文案文件加载失败: {}", RESOURCE, e);
            throw new IllegalStateException("免责声明文案文件加载失败，拒绝启动: " + RESOURCE, e);
        }
    }

    /** 单条合规文案（key 供客户端定位展示位置） */
    public record Item(String key, String title, String content) {
    }
}

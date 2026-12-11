package org.csu.lightcompanion.interest;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 兴趣小尝试素材库（成员D 内容，成员C 工程化）：
 * 1. 20 条 15 分钟以内的低成本校园小尝试，从 content/interest-ideas.json 加载；
 * 2. 主题沿用 运动/自然/创作/音乐/社交（成员D 原始主题 + 安静类）；
 * 3. 素材与审核人随文件管理，更新素材不需要改代码；加载失败拒绝启动，避免"空素材库"。
 */
@Slf4j
@Component
public class InterestIdeaLibrary {

    private static final String RESOURCE = "content/interest-ideas.json";

    private final String version;
    private final String source;
    private final List<Idea> ideas;

    public InterestIdeaLibrary(ObjectMapper objectMapper) {
        JsonNode root = load(objectMapper);
        this.version = root.path("version").asText("interest-ideas-v1.0");
        this.source = root.path("source").asText("成员D");
        List<Idea> parsed = new ArrayList<>();
        for (JsonNode node : root.path("ideas")) {
            String title = node.path("title").asText("").trim();
            if (title.isEmpty()) {
                continue;
            }
            parsed.add(new Idea(
                    node.path("id").asLong(),
                    node.path("topic").asText("安静"),
                    title,
                    node.path("minutes").asInt(5),
                    node.path("note").asText("")));
        }
        if (parsed.isEmpty()) {
            throw new IllegalStateException("兴趣小尝试素材库为空，拒绝启动: " + RESOURCE);
        }
        this.ideas = List.copyOf(parsed);
        log.info("兴趣小尝试素材库已加载: version={}, ideas={}", version, ideas.size());
    }

    public List<Idea> all() {
        return ideas;
    }

    public String version() {
        return version;
    }

    public String source() {
        return source;
    }

    private JsonNode load(ObjectMapper objectMapper) {
        try (InputStream in = new ClassPathResource(RESOURCE).getInputStream()) {
            return objectMapper.readTree(in);
        } catch (Exception e) {
            log.error("兴趣小尝试素材文件加载失败: {}", RESOURCE, e);
            throw new IllegalStateException("兴趣小尝试素材文件加载失败，拒绝启动: " + RESOURCE, e);
        }
    }

    /** 单条小尝试素材（minutes 为参考耗时） */
    public record Idea(long id, String topic, String title, int minutes, String note) {
    }
}

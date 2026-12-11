package org.csu.lightcompanion.ai;

import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * LLM 调用统计（可观测性，成员 C）：
 * 记录调用次数、成功/失败/降级次数、平均耗时、输出过滤命中与请求脱敏次数，
 * 支撑"接口测试 / 断网降级测试 / 30 条输出抽检"的验收证据与答辩展示。
 * 全部使用原子计数器，随进程重启归零，不做持久化。
 */
@Component
public class LlmStats {

    private final AtomicLong calls = new AtomicLong();
    private final AtomicLong successes = new AtomicLong();
    private final AtomicLong failures = new AtomicLong();
    private final AtomicLong skippedOffline = new AtomicLong();
    private final AtomicLong skippedCooldown = new AtomicLong();
    private final AtomicLong filterHits = new AtomicLong();
    private final AtomicLong blocked = new AtomicLong();
    private final AtomicLong redactions = new AtomicLong();
    private final AtomicLong totalLatencyMs = new AtomicLong();
    private final AtomicLong maxLatencyMs = new AtomicLong();
    private volatile String lastCallAt;
    private volatile String lastFailure;

    void recordCall() {
        calls.incrementAndGet();
        lastCallAt = LocalDateTime.now().toString();
    }

    void recordSuccess(long latencyMs, int hits, int blockedHits) {
        successes.incrementAndGet();
        recordLatency(latencyMs);
        if (hits > 0) {
            filterHits.addAndGet(hits);
        }
        if (blockedHits > 0) {
            blocked.addAndGet(blockedHits);
        }
    }

    void recordFailure(long latencyMs, String reason) {
        failures.incrementAndGet();
        recordLatency(latencyMs);
        lastFailure = reason;
    }

    void recordSkippedOffline() {
        skippedOffline.incrementAndGet();
    }

    void recordSkippedCooldown() {
        skippedCooldown.incrementAndGet();
    }

    void recordRedaction(int count) {
        redactions.addAndGet(count);
    }

    /** 统计快照（运维/答辩展示用），不暴露任何请求内容 */
    public Map<String, Object> snapshot(boolean offline, String provider, String model) {
        long callCount = calls.get();
        long successCount = successes.get();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("provider", provider);
        map.put("model", model);
        map.put("offline", offline);
        map.put("calls", callCount);
        map.put("successes", successCount);
        map.put("failures", failures.get());
        map.put("successRate", callCount == 0 ? null
                : Math.round(successCount * 1000.0 / callCount) / 1000.0);
        map.put("avgLatencyMs", callCount == 0 ? null : totalLatencyMs.get() / callCount);
        map.put("maxLatencyMs", maxLatencyMs.get());
        map.put("skippedOffline", skippedOffline.get());
        map.put("skippedCooldown", skippedCooldown.get());
        map.put("filterHits", filterHits.get());
        map.put("blocked", blocked.get());
        map.put("redactions", redactions.get());
        map.put("lastCallAt", lastCallAt);
        map.put("lastFailure", lastFailure);
        return map;
    }

    /** 测试用：清零 */
    public void reset() {
        calls.set(0);
        successes.set(0);
        failures.set(0);
        skippedOffline.set(0);
        skippedCooldown.set(0);
        filterHits.set(0);
        blocked.set(0);
        redactions.set(0);
        totalLatencyMs.set(0);
        maxLatencyMs.set(0);
        lastCallAt = null;
        lastFailure = null;
    }

    private void recordLatency(long latencyMs) {
        totalLatencyMs.addAndGet(latencyMs);
        long current;
        while (latencyMs > (current = maxLatencyMs.get())) {
            if (maxLatencyMs.compareAndSet(current, latencyMs)) {
                break;
            }
        }
    }
}

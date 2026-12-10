package org.csu.lightcompanion.device;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.csu.lightcompanion.audit.AuditService;
import org.csu.lightcompanion.auth.DataSourceAuthRepository;
import org.csu.lightcompanion.common.BizException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.StringReader;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 设备数据接入服务：
 * 1. 解析手表导出的 CSV/JSON 文件；
 * 2. 字段映射（中英文表头 → 统一指标名）；
 * 3. 时间对齐（统一解析为 LocalDateTime，截断到分钟）；
 * 4. 来源标注（source/device_name/measured_at/imported_at/is_demo 五必填字段）；
 * 5. 演示数据隔离（演示账号的数据全部标记 is_demo=1）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DeviceDataService {

    private static final List<DateTimeFormatter> TIME_FORMATS = List.of(
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd"),
            DateTimeFormatter.ofPattern("yyyy/MM/dd")
    );

    /** 表头映射：支持手表常见中英文列名（统一小写去空格后匹配） */
    private static final Map<String, String> COLUMN_MAP = Map.ofEntries(
            Map.entry("date", "time"), Map.entry("time", "time"), Map.entry("datetime", "time"),
            Map.entry("日期", "time"), Map.entry("时间", "time"),
            Map.entry("steps", "steps"), Map.entry("stepcount", "steps"), Map.entry("步数", "steps"),
            Map.entry("sleep_hours", "sleep_hours"), Map.entry("sleephours", "sleep_hours"),
            Map.entry("sleep", "sleep_hours"), Map.entry("睡眠时长", "sleep_hours"), Map.entry("睡眠", "sleep_hours"),
            Map.entry("heart_rate", "heart_rate"), Map.entry("heartrate", "heart_rate"),
            Map.entry("心率", "heart_rate"),
            Map.entry("weight", "weight"), Map.entry("体重", "weight"),
            Map.entry("body_fat", "body_fat"), Map.entry("bodyfat", "body_fat"), Map.entry("体脂", "body_fat")
    );

    private final DeviceDataRepository repository;
    private final DataSourceAuthRepository dataSourceAuthRepository;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    /**
     * 统一导入入口。
     *
     * @param format     csv | json
     * @param deviceName 设备名（来源标注）
     * @param content    文件内容
     * @param demo       是否强制标记演示数据（演示账号自动为 true）
     */
    @Transactional
    public int importData(Long userId, boolean userIsDemo, String format, String deviceName, String content, boolean demo) {
        if (content == null || content.isBlank()) {
            throw new BizException("导入内容为空");
        }
        boolean isDemo = demo || userIsDemo;
        List<RawPoint> points = "json".equalsIgnoreCase(format)
                ? parseJson(content)
                : parseCsv(content);
        if (points.isEmpty()) {
            throw new BizException("未解析到有效数据行，请检查文件格式");
        }

        String source = "json".equalsIgnoreCase(format) ? "watch_json" : "watch_csv";
        LocalDateTime importedAt = LocalDateTime.now().withSecond(0).withNano(0);
        int count = 0;
        for (RawPoint p : points) {
            DeviceData d = new DeviceData();
            d.setUserId(userId);
            d.setSource(source);
            d.setDeviceName(deviceName == null ? "" : deviceName);
            d.setMetric(p.metric());
            d.setValue(p.value());
            d.setMeasuredAt(p.time());
            d.setImportedAt(importedAt);
            d.setIsDemo(isDemo);
            repository.save(d);
            count++;
        }
        // 来源标注：更新数据源同步时间
        dataSourceAuthRepository.findByUserIdOrderByIdAsc(userId).stream()
                .filter(ds -> ds.getSourceType().equals(source))
                .findFirst()
                .ifPresent(ds -> {
                    ds.setLastSyncAt(importedAt);
                    dataSourceAuthRepository.save(ds);
                });
        auditService.log(userId, "IMPORT",
                "source=" + source + ", rows=" + count + ", demo=" + isDemo);
        return count;
    }

    /** 解析 CSV：表头映射 + 时间对齐 */
    List<RawPoint> parseCsv(String content) {
        List<RawPoint> points = new ArrayList<>();
        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreEmptyLines(true)
                .setTrim(true)
                .build();
        try (CSVParser parser = format.parse(new StringReader(content))) {
            Map<String, Integer> headerMap = parser.getHeaderMap();
            // 归一化表头：小写去空格
            Map<String, Integer> normalized = new LinkedHashMap<>();
            headerMap.forEach((k, v) -> normalized.put(normalize(k), v));
            int timeIdx = columnIndex(normalized, "time");
            if (timeIdx < 0) {
                throw new BizException("CSV 缺少时间列（date/time/日期/时间）");
            }

            for (CSVRecord record : parser) {
                LocalDateTime time = parseTime(record.get(timeIdx));
                if (time == null) {
                    continue; // 时间无法解析的行跳过
                }
                for (Map.Entry<String, Integer> e : normalized.entrySet()) {
                    String metric = COLUMN_MAP.get(e.getKey());
                    if (metric == null || "time".equals(metric)) {
                        continue;
                    }
                    String raw = record.get(e.getValue());
                    if (raw == null || raw.isBlank()) {
                        continue;
                    }
                    Double value = parseNumber(raw);
                    if (value != null) {
                        points.add(new RawPoint(metric, value, time));
                    }
                }
            }
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.warn("CSV 解析失败", e);
            throw new BizException("CSV 解析失败: " + e.getMessage());
        }
        return points;
    }

    /**
     * 解析 JSON，支持两种结构：
     * 1. 数组：[{"time":"2026-12-08 08:00","steps":1200,"sleep_hours":6.5}, ...]
     * 2. 对象：{"steps":[["2026-12-08 08:00",1200],...], "sleep_hours":[[...],...]}
     */
    List<RawPoint> parseJson(String content) {
        List<RawPoint> points = new ArrayList<>();
        try {
            Object root = objectMapper.readValue(content, Object.class);
            if (root instanceof List<?> list) {
                for (Object item : list) {
                    if (!(item instanceof Map<?, ?> m)) {
                        continue;
                    }
                    LocalDateTime time = extractTime(m);
                    for (Map.Entry<?, ?> e : m.entrySet()) {
                        String key = String.valueOf(e.getKey());
                        String metric = COLUMN_MAP.get(normalize(key));
                        if (metric == null || "time".equals(metric)) {
                            continue;
                        }
                        Double v = toDouble(e.getValue());
                        if (v != null && time != null) {
                            points.add(new RawPoint(metric, v, time));
                        }
                    }
                }
            } else if (root instanceof Map<?, ?> map) {
                for (Map.Entry<?, ?> e : map.entrySet()) {
                    String key = String.valueOf(e.getKey());
                    String metric = COLUMN_MAP.get(normalize(key));
                    if (metric == null || "time".equals(metric)) {
                        continue;
                    }
                    if (e.getValue() instanceof List<?> series) {
                        for (Object item : series) {
                            // 每个元素：[time, value] 或 {time:.., value:..}
                            LocalDateTime time = null;
                            Double value = null;
                            if (item instanceof List<?> pair && pair.size() >= 2) {
                                time = parseTime(String.valueOf(pair.get(0)));
                                value = toDouble(pair.get(1));
                            } else if (item instanceof Map<?, ?> pm) {
                                time = extractTime(pm);
                                value = toDouble(pm.get("value"));
                            }
                            if (time != null && value != null) {
                                points.add(new RawPoint(metric, value, time));
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.warn("JSON 解析失败", e);
            throw new BizException("JSON 解析失败: " + e.getMessage());
        }
        return points;
    }

    /** 从 Map 中提取时间字段（time/date/datetime/measured_at/measuredAt） */
    private LocalDateTime extractTime(Map<?, ?> m) {
        for (Object key : m.keySet()) {
            String k = normalize(String.valueOf(key));
            if ("time".equals(k) || "date".equals(k) || "datetime".equals(k)
                    || "measured_at".equals(k) || "measuredat".equals(k)) {
                return parseTime(String.valueOf(m.get(key)));
            }
        }
        return null;
    }

    /** 时间对齐：统一解析为 LocalDateTime，截断到分钟 */
    LocalDateTime parseTime(String raw) {
        if (raw == null) {
            return null;
        }
        String s = raw.trim();
        if (s.isEmpty()) {
            return null;
        }
        for (DateTimeFormatter f : TIME_FORMATS) {
            try {
                return LocalDateTime.parse(s, f).withSecond(0).withNano(0);
            } catch (DateTimeParseException ignored) {
                // 尝试下一个格式
            }
        }
        // 纯日期格式（yyyyMMdd 等）作为兜底
        try {
            return LocalDate.parse(s, DateTimeFormatter.ofPattern("yyyyMMdd")).atStartOfDay();
        } catch (DateTimeParseException ignored) {
            // 无法解析
        }
        return null;
    }

    private Double parseNumber(String raw) {
        try {
            return Double.parseDouble(raw.replace(",", "").trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Double toDouble(Object o) {
        if (o instanceof Number n) {
            return n.doubleValue();
        }
        return o == null ? null : parseNumber(String.valueOf(o));
    }

    private int columnIndex(Map<String, Integer> normalized, String metric) {
        return normalized.getOrDefault(metric, -1);
    }

    private String normalize(String s) {
        return s.trim().toLowerCase(Locale.ROOT).replace(" ", "").replace("_", "").replace("-", "");
    }

    /** 解析后的原始数据点 */
    record RawPoint(String metric, Double value, LocalDateTime time) {
    }
}

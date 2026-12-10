-- =====================================================================
-- 轻伴（LightCompan）数据库初始化脚本
-- 13 张核心表 · MySQL 8.0 · 字符集 utf8mb4
-- 全部使用 IF NOT EXISTS，可重复执行；幂等安全
-- =====================================================================

-- 1. 用户表
CREATE TABLE IF NOT EXISTS `user` (
    `id`         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `account`    VARCHAR(64)  NOT NULL COMMENT '账号（唯一）',
    `password`   VARCHAR(100) NOT NULL COMMENT '密码（BCrypt 哈希）',
    `nickname`   VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '昵称',
    `is_demo`    TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '演示账号标记：1=演示数据，物理隔离',
    `created_at` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_account` (`account`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '用户表';

-- 2. 偏好与兴趣表
CREATE TABLE IF NOT EXISTS `user_profile` (
    `user_id`            BIGINT       NOT NULL COMMENT '用户ID',
    `available_minutes`  INT          NOT NULL DEFAULT 15 COMMENT '单次可用时间（分钟）',
    `interests`          VARCHAR(255) NOT NULL DEFAULT '' COMMENT '兴趣主题，逗号分隔',
    `social_preference`  VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '社交偏好',
    `music_preference`   VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '音乐偏好',
    `body_limitations`   VARCHAR(255) NOT NULL DEFAULT '' COMMENT '身体限制，逗号分隔',
    `preference_weights` TEXT         NULL COMMENT '偏好权重 JSON：{weights:{标签:权重}, closedTags:[...]}',
    PRIMARY KEY (`user_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '偏好与兴趣表';

-- 3. 数据源授权表
CREATE TABLE IF NOT EXISTS `data_source` (
    `id`            BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id`       BIGINT      NOT NULL COMMENT '用户ID',
    `source_type`   VARCHAR(32) NOT NULL COMMENT '来源类型：watch_csv/watch_json/phone/manual/health_connect',
    `device_name`   VARCHAR(64) NOT NULL DEFAULT '' COMMENT '设备名',
    `authorized`    TINYINT(1)  NOT NULL DEFAULT 1 COMMENT '是否授权',
    `last_sync_at`  DATETIME    NULL COMMENT '上次同步时间',
    PRIMARY KEY (`id`),
    KEY `idx_ds_user` (`user_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '数据源授权表';

-- 4. 穿戴/手动数据表
CREATE TABLE IF NOT EXISTS `device_data` (
    `id`          BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id`     BIGINT        NOT NULL COMMENT '用户ID',
    `source`      VARCHAR(32)   NOT NULL COMMENT '来源：watch_csv/watch_json/manual',
    `device_name` VARCHAR(64)   NOT NULL DEFAULT '' COMMENT '设备名',
    `metric`      VARCHAR(32)   NOT NULL COMMENT '指标：steps/sleep_hours/heart_rate/weight/body_fat',
    `value`       DOUBLE        NOT NULL COMMENT '指标值',
    `measured_at` DATETIME      NOT NULL COMMENT '测量时间',
    `imported_at` DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '导入时间',
    `is_demo`     TINYINT(1)    NOT NULL DEFAULT 0 COMMENT '演示数据隔离标记',
    PRIMARY KEY (`id`),
    KEY `idx_dd_user_metric_time` (`user_id`, `metric`, `measured_at`),
    KEY `idx_dd_user_time` (`user_id`, `measured_at`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '穿戴/手动数据表（五必填字段：source/device_name/measured_at/imported_at/is_demo）';

-- 5. 主动反馈表
CREATE TABLE IF NOT EXISTS `state_checkin` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id`       BIGINT       NOT NULL COMMENT '用户ID',
    `checked_at`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '记录时间',
    `mood`          VARCHAR(32)  NULL COMMENT '情绪词：很好/好/一般/有点累/很差…',
    `energy`        TINYINT      NULL COMMENT '精力 1-5',
    `fatigue`       TINYINT      NULL COMMENT '疲劳 1-5',
    `sleep_feeling` VARCHAR(32)  NULL COMMENT '睡眠感受：睡得好/一般/没睡够…',
    `body_signals`  VARCHAR(128) NULL COMMENT '身体信号：肩颈紧/头痛…',
    `note`          VARCHAR(255) NULL COMMENT '备注',
    PRIMARY KEY (`id`),
    KEY `idx_ck_user_time` (`user_id`, `checked_at`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '主动反馈表';

-- 6. 活动记录表
CREATE TABLE IF NOT EXISTS `activity_log` (
    `id`               BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id`          BIGINT      NOT NULL COMMENT '用户ID',
    `activity_type`    VARCHAR(64) NOT NULL COMMENT '活动类型：散步/跑步/读书…',
    `start_time`       DATETIME    NOT NULL COMMENT '开始时间',
    `duration_minutes` INT         NOT NULL DEFAULT 0 COMMENT '时长（分钟）',
    `before_state`     TINYINT     NULL COMMENT '活动前精力 1-5',
    `after_state`      TINYINT     NULL COMMENT '活动后精力 1-5',
    PRIMARY KEY (`id`),
    KEY `idx_al_user_type_time` (`user_id`, `activity_type`, `start_time`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '活动记录表';

-- 7. 状态分表
CREATE TABLE IF NOT EXISTS `state_score` (
    `id`              BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id`         BIGINT        NOT NULL COMMENT '用户ID',
    `score_date`      DATE          NOT NULL COMMENT '评分日期',
    `sleep_score`     DECIMAL(5, 2) NULL COMMENT '睡眠恢复分',
    `activity_score`  DECIMAL(5, 2) NULL COMMENT '日间活动分',
    `mood_score`      DECIMAL(5, 2) NULL COMMENT '情绪精力分',
    `body_score`      DECIMAL(5, 2) NULL COMMENT '身体信号分',
    `total_score`     DECIMAL(5, 2) NULL COMMENT '总分（缺失维度按剩余权重归一化）',
    `completeness`    DECIMAL(5, 4) NOT NULL DEFAULT 0 COMMENT '完整度 = 可用维度权重之和',
    `baseline_version` VARCHAR(32)  NOT NULL DEFAULT 'general' COMMENT '基线版本：general=通用基线 / personal_7d=个人7天滚动基线',
    `created_at`      DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '计算时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_ss_user_date` (`user_id`, `score_date`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '状态分表';

-- 8. 建议库表
CREATE TABLE IF NOT EXISTS `suggestion_item` (
    `id`               BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `title`            VARCHAR(128) NOT NULL COMMENT '标题',
    `duration_minutes` INT          NOT NULL DEFAULT 15 COMMENT '所需时长（分钟）',
    `tags`             VARCHAR(128) NOT NULL DEFAULT '' COMMENT '标签：运动/自然/安静/音乐/社交/创作…',
    `fit_state`        VARCHAR(64)  NOT NULL DEFAULT '通用' COMMENT '适合状态：偏低/平稳/较好/通用',
    `contraindication` VARCHAR(128) NOT NULL DEFAULT '' COMMENT '禁忌：身体限制词，逗号分隔',
    `evidence_level`   CHAR(1)      NOT NULL DEFAULT 'C' COMMENT '证据等级：A权威指南/B一般研究/C团队经验',
    `reason_template`  VARCHAR(255) NOT NULL DEFAULT '' COMMENT '理由模板（离线降级用）',
    PRIMARY KEY (`id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '建议库表';

-- 9. 建议事件表
CREATE TABLE IF NOT EXISTS `suggestion_event` (
    `id`            BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id`       BIGINT      NOT NULL COMMENT '用户ID',
    `suggestion_id` BIGINT      NOT NULL COMMENT '建议库条目ID',
    `shown_at`      DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '展示时间',
    `action`        VARCHAR(32) NOT NULL DEFAULT 'shown' COMMENT '动作：shown/selected/skip/not_suitable/completed/closed_type',
    `completed_at`  DATETIME    NULL COMMENT '完成打卡时间',
    `feedback`      TINYINT     NULL COMMENT '完成反馈 1-5',
    PRIMARY KEY (`id`),
    KEY `idx_se_user_shown` (`user_id`, `shown_at`),
    KEY `idx_se_user_sug` (`user_id`, `suggestion_id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '建议事件表';

-- 10. 轻计划表
CREATE TABLE IF NOT EXISTS `plan_reminder` (
    `id`             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id`        BIGINT       NOT NULL COMMENT '用户ID',
    `title`          VARCHAR(128) NOT NULL COMMENT '计划标题',
    `type`           VARCHAR(32)  NOT NULL DEFAULT 'custom' COMMENT '类型：suggestion/interest/custom',
    `remind_time`    VARCHAR(16)  NULL COMMENT '提醒时间 HH:mm，空=不提醒',
    `repeat_rule`    VARCHAR(32)  NOT NULL DEFAULT 'none' COMMENT '重复规则：none/daily/weekly',
    `enabled`        TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '开关',
    `last_done_at`   DATETIME     NULL COMMENT '上次完成时间',
    PRIMARY KEY (`id`),
    KEY `idx_pr_user_enabled` (`user_id`, `enabled`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '轻计划表';

-- 11. 兴趣小尝试表
CREATE TABLE IF NOT EXISTS `interest_try` (
    `id`            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id`       BIGINT       NOT NULL COMMENT '用户ID',
    `topic`         VARCHAR(64)  NOT NULL COMMENT '主题：运动/自然/创作/音乐/社交…',
    `try_title`     VARCHAR(128) NOT NULL COMMENT '小尝试标题',
    `planned_at`    DATETIME     NULL COMMENT '计划时间',
    `completed_at`  DATETIME     NULL COMMENT '完成时间',
    `enjoyment`     TINYINT      NULL COMMENT '享受度 1-5',
    `energy_change` DECIMAL(4, 1) NULL COMMENT '精力变化（完成前后差值）',
    PRIMARY KEY (`id`),
    KEY `idx_it_user_topic` (`user_id`, `topic`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '兴趣小尝试表';

-- 12. 身体小百科表
CREATE TABLE IF NOT EXISTS `knowledge_item` (
    `id`               BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `topic`            VARCHAR(64)  NOT NULL COMMENT '主题：熬夜/咖啡/痛经/肠胃…',
    `possible_factors` VARCHAR(512) NOT NULL DEFAULT '' COMMENT '可能因素',
    `try_actions`      VARCHAR(512) NOT NULL DEFAULT '' COMMENT '可尝试做法',
    `red_flags`        VARCHAR(255) NOT NULL DEFAULT '' COMMENT '红牌信号（何时就医）',
    `evidence_level`   CHAR(1)      NOT NULL DEFAULT 'C' COMMENT '证据等级',
    `reviewer`         VARCHAR(64)  NOT NULL DEFAULT '' COMMENT '审核人（临床医学成员）',
    PRIMARY KEY (`id`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '身体小百科表';

-- 13. 授权与操作日志
CREATE TABLE IF NOT EXISTS `audit_log` (
    `id`         BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id`    BIGINT       NULL COMMENT '用户ID（匿名操作可为空）',
    `action`     VARCHAR(64)  NOT NULL COMMENT '动作：LOGIN/REQUEST/IMPORT/EXPORT/DELETE/AUTHORIZE/REMIND…',
    `target`     VARCHAR(255) NOT NULL DEFAULT '' COMMENT '操作对象（URI/表名等，已脱敏）',
    `created_at` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '时间',
    PRIMARY KEY (`id`),
    KEY `idx_al_user_time` (`user_id`, `created_at`)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '授权与操作日志（脱敏，不记录请求体）';

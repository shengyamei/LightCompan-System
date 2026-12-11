# 轻伴 LightCompan — 大学生身心状态陪伴助手（后端）

轻伴是一款面向大学生的身心状态陪伴助手：接入手环/手表数据与 10 秒主动反馈，计算四维状态分（睡眠恢复/日间活动/情绪精力/身体信号），推荐 3 个 15-30 分钟的小行动并记录前后精力变化，在 n≥3 次观察后以"不写因果"的方式呈现关联；内置红牌安全底座与断网降级，全程隐私可导出、可注销。

本仓库为 **成员A（组长）** 负责的后端部分：总体架构设计、状态评分/数据接入/建议编排/计划提醒核心模块、13 张表建模、定时任务、演示环境保障，以及用户授权、公共模块、状态记录、偏好反馈、时间线/周回顾、兴趣探索、安全底座、离线降级、初始化脚本与接口文档。

## 技术栈

- Java 17 + Spring Boot 4.2 + Spring Data JPA（MySQL 8.0）
- 自研 JWT（HMAC-SHA256，零第三方依赖）、BCrypt 密码哈希
- 通义千问 OpenAI 兼容 API（`java.net.http` 直连，无 SDK 依赖）+ 失败冷却 + 输出安全过滤
- CSV 解析：Apache Commons CSV；DDL 由 `schema.sql` 落库（`ddl-auto: none`）

## 快速开始

### 1. 环境要求

| 组件 | 版本 |
|------|------|
| JDK | 17 |
| MySQL | 8.0（本地或远程均可） |
| Maven | 使用仓库自带 `mvnw.cmd`，无需本机安装 |

### 2. 数据库

无需手工建库：连接串带 `createDatabaseIfNotExist=true`，启动时自动创建 `lightcompanion` 库，并自动执行 `schema.sql`（13 张表 `CREATE TABLE IF NOT EXISTS`）与 `data.sql`（50 条建议库 + 8 条百科，`INSERT IGNORE` 幂等）。其中 ID 21-50 为成员D 内容安全审核版 30 条建议。

按需通过环境变量覆盖默认连接：

| 环境变量 | 默认值 | 说明 |
|----------|--------|------|
| `MYSQL_HOST` | localhost | 数据库地址 |
| `MYSQL_PORT` | 3306 | 端口 |
| `MYSQL_DB` | lightcompanion | 库名（自动创建） |
| `MYSQL_USER` | root | 用户名 |
| `MYSQL_PASSWORD` | 123456 | 密码 |

### 3. 启动

```powershell
.\mvnw.cmd spring-boot:run
```

或使用启动脚本（密码仅注入当前进程环境，不落盘；支持 `-Offline` 断网模式与 `-Port` 改端口）：

```powershell
powershell -ExecutionPolicy Bypass -File scripts/start-backend.ps1 -Password <MySQL密码>
```

服务监听 `0.0.0.0:8080`（`SERVER_PORT` 可覆盖）。健康检查：

```
GET http://localhost:8080/api/admin/health
```

### 4. 演示账号

| 账号 | 密码 | 说明 |
|------|------|------|
| demo | 123456 | 预置近 3 天穿戴数据、主动反馈、午后散步记录（n=4）、兴趣小尝试与轻计划 |

- 演示数据全部标记 `is_demo=1`，物理隔离，不进入真实统计。
- 多轮走查前可一键重置：`POST /api/admin/demo/reset`。

## 环境变量总览

| 环境变量 | 默认值 | 说明 |
|----------|--------|------|
| `JWT_SECRET` | 内置演示密钥 | 生产环境必须覆盖 |
| `LLM_PROVIDER` | qwen | `qwen`（通义千问）或 `mock`（固定模板，无网络） |
| `LLM_API_KEY` | 空 | DashScope API Key（为空时自动走本地模板） |
| `LLM_MODEL` | qwen-turbo | 模型名 |
| `LLM_OFFLINE` | false | true = 断网降级，全部 LLM 调用走本地模板 |

## 断网降级演示（现场演示核心环节）

1. 一键切换离线：`POST /api/admin/offline?enabled=true`（无需重启）。
2. 此时状态卡解释文案、建议理由、兴趣对话全部降级为本地模板/固定引导语，评分、建议、记录、提醒等主链路完全可用。
3. 恢复：`POST /api/admin/offline?enabled=false`。

LLM 网关另有三重保护：无 API Key 自动跳过、失败后 5 分钟冷却不再等待、输出经诊断性表述过滤（确诊/处方/疗效/治愈 → 安全话术）。

## 定时任务

| 任务 | 周期 | 说明 |
|------|------|------|
| 全量状态分计算 | 每日 00:30 | 为所有用户计算昨日四维状态分 |
| 提醒扫描 | 每 5 分钟 | ±5 分钟窗口扫描到期计划，写入审计 REMIND 日志 |

演示前可手动触发：`POST /api/admin/jobs/score-all`。

## 模块结构

```
org.csu.lightcompanion
├── common/        统一响应、业务异常、全局异常处理
├── security/      自研 JWT、鉴权拦截器、用户上下文
├── audit/         审计日志（脱敏）
├── config/        应用配置、Web 配置、演示数据初始化
├── auth/          注册登录、资料、数据源授权、导出/注销
├── device/        设备数据接入（CSV/JSON 导入、字段映射、时间对齐、来源标注）
├── checkin/       状态记录（10 秒表单、活动记录）
├── score/         状态评分（四维算法、基线、完整度、影响因素）
├── suggestion/    建议编排（过滤、打分排序、LLM 理由、换/关、反馈）
├── plan/          轻计划与提醒
├── preference/    偏好与反馈（EMA α=0.3、关闭类别、维度权重）
├── timeline/      时间线与周回顾（n≥3 关联观察）
├── interest/      兴趣探索（对话、小尝试、复盘）
├── knowledge/     身体小百科
├── safety/        红牌安全底座（规则优先于 LLM）
├── ai/            LLM 网关（千问客户端、提示词约束、输出过滤、离线开关）
├── task/          定时任务
└── admin/         健康检查、离线开关、手动任务、演示重置
```

## 文档

- 接口文档 v1.1：[docs/API.md](docs/API.md)（49 个接口 + 演示剧本，含成员D 内容安全资产与成员C 自检）
- 数据库 DDL 与初始数据：`src/main/resources/schema.sql`、`data.sql`
- 成员D 内容安全归档（13 工作表→代码资产映射）：[docs/member-d-content-safety.md](docs/member-d-content-safety.md)
- 模块C 测试报告与缺陷清单：[docs/test-report.md](docs/test-report.md)
- 现场演示脚本 v1：[docs/demo-script.md](docs/demo-script.md)
- 技术答辩要点：[docs/defense-notes.md](docs/defense-notes.md)

## 答辩口径提示（成员A）

1. **安全优先**：红牌规则先于 LLM 执行（v2.0，18 条，含成员D 临床规则与跨类别叠加判定），命中后当日过滤运动类建议；LLM 输出统一安全过滤 + 免责脚注；红牌提示不可永久关闭。
2. **可解释**：状态分给出四维拆解、影响因素与 ≤120 字解释文案，完整度透明展示，基线分通用/个人两版。
3. **不贴标签**：n≥3 才呈现关联观察且不写因果；兴趣探索只呈现"做完感觉更好"的事实。
4. **隐私合规**：数据源授权可随时撤回、个人数据可导出、账号可注销、审计全留痕。
5. **鲁棒性**：LLM 失败 5 分钟冷却 + 断网一键降级，演示现场不依赖网络。

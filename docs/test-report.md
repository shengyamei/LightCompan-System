# 模块C 测试报告与缺陷清单（W4 v1.1）

> 项目：轻伴 LightCompan — 大学生身心状态陪伴助手（后端）
> 负责人：成员C（AI 能力/测试）　报告日期：2026-12-11　分支：`feature/module-c-ai`
> 覆盖：红牌安全底座 v2.0（成员D 内容安全规则并入）、AI 自检、单元测试、端到端/断网/异常输入脚本

## 1. 结论摘要

| 项 | 结果 | 状态 |
|---|---|---|
| 编译 | `mvnw compile` 通过（仅 Lombok Unsafe 警告） | ✅ |
| 模块C 单元测试 | 8 个测试类 / **83 个用例 / 0 失败**（原 67） | ✅ |
| AI 自检用例（代码级） | 红牌 20/20、误报 7/7、输出过滤 6/6、评分模型 3/3 | ✅ |
| e2e-test 脚本 v1.1 | 38 个检查步骤（+`-ResetDemo` 时 39），含成员D 10 用例/免责声明/兴趣素材/E2E/异常输入/断网 | 脚本就绪，实机执行待补（见 §6） |
| 阻断级缺陷 | 2 个已修复（D-01 启动失败、D-02 白名单缺失），0 遗留 | ✅ |

## 2. 测试环境

| 项 | 值 |
|---|---|
| OS | Windows 11 |
| JDK | Oracle OpenJDK 27（项目 release 17 编译运行） |
| Spring Boot | 4.2.0（自研 JWT、JDK HttpClient 直连千问） |
| MySQL | 8.4（本机 3306；Connector/J 26.10.0） |
| 测试框架 | JUnit 5 + `mvnw test`；接口层 PowerShell 5.1 脚本 |

## 3. 单元测试结果（`scripts/run-module-c-tests.ps1`）

| 测试类 | 用例数 | 覆盖点 |
|---|---|---|
| `RedFlagRuleEngineTest` | 33 | 18 条/v2.0、19 条命中用例（R1-R10 + D2-D9）、8 条误报、跨类别叠加 MULTI、同类别不升级 |
| `OutputFilterTest` | 13 | 5 条硬拦截、安全词表替换、120 字截断、安全尾注、干净文本零改写 |
| `LlmServiceTest` | 9 | 离线开关、无 Key 跳过、失败冷却、模板降级 |
| `SafetyServiceTest` | 6 | MULTI 升级（hits 含 D9+R5）、单条不升级、18 条/v2.0 版本透出 |
| `MoodCalibrationServiceTest` | 6 | 连续 3 次同类纠正写入个人词典、阈值边界 |
| `PreferenceServiceTest` | 6 | EMA α=0.3、关闭/重开标签、维度权重 |
| `AssociationServiceTest` | 5 | n≥3 才提示、不写因果、样本量展示 |
| `PromptGuardTest` | 5 | 手机号/邮箱/证件号/学号/姓名脱敏 |
| **合计** | **83** | **0 失败**（2026-12-11 执行） |

运行命令：

```powershell
powershell -ExecutionPolicy Bypass -File scripts/run-module-c-tests.ps1
```

## 4. AI 自检（`GET /api/ai/diagnostics`，代码级已验证）

| 分组 | 用例数 | 说明 |
|---|---|---|
| 红牌命中 | 20 | R1-R10（10）+ 成员D D1-D10（10，D1 并入 R5、D10 验收为 MULTI） |
| 误报回归 | 7 | 含"只是看到家暴新闻""我没有自杀的想法""弄死这只蟑螂可真费劲" |
| 输出过滤 | 6 | 5 条禁用表述 + 1 条干净文本零改写 |
| 评分模型 | 3 | 四维满分=100、缺失归一化=80、档位边界 54.9/55/75 |

自检用例与规则文件 `redflag-rules.json`（`redflag-v2.0`/18 条）同源；修改规则必须同步更新用例并全绿。

## 5. 接口层脚本（`scripts/api-smoke-test.ps1`，e2e-test v1.1）

| 分组 | 步骤 | 关键断言 |
|---|---|---|
| 基础链路 | health / login / score.today / suggestions | demo 登录、四维状态卡、3 条建议 |
| 安全底座（成员D） | safety.check、rules、memberD 10 cases、disclaimer | 匿名可用；规则 18 条；D1-D9 逐条命中；D10→MULTI；免责声明 6 条含 redFlagPopup |
| AI 能力 | ai.status、diagnostics、empathy（红牌优先/普通）、mood confirm×3、reflect、dictionary | v2.0/18 条；自检 20/20；红牌不调 LLM（source=redflag-rule）；个人词典生效 |
| 洞察 | insights.associations / weekly-review / timeline.week | n≥3、不写因果、必备字段 |
| 内容素材（成员D） | interests.ideas | total=20、版本 interest-ideas-v1.0、topic=自然 ≥3 条 |
| 端到端 | checkin 创建→建议选择+完成→计划建/打卡/删→checkin 清理 | 全链路写入+回收，不残留数据 |
| 异常输入 | 空文本 400、2000 字长文本、emoji+script、mood 空 400、小尝试 404、未登录 401、伪造 token 401 | 业务异常 HTTP 200 + body code；鉴权失败 HTTP 401 |
| 断网降级 | offline 开→score/empathy/checkin/suggestions/interest chat/weekly-review→offline 关 | 全部走模板，主链路可用，开关自动恢复 |
| 收尾 | demo.reset（`-ResetDemo`） | 演示数据一键还原 |

运行命令：

```powershell
powershell -ExecutionPolicy Bypass -File scripts/api-smoke-test.ps1 -ResetDemo
```

> 说明：业务异常（400/404）在统一响应结构下 HTTP 仍为 200，脚本断言 body `code`；仅鉴权失败返回 HTTP 401（脚本通过 `Invoke-ExpectedHttpStatus` 捕获 WebException）。

## 6. 本轮执行状态与遗留

| 项 | 状态 | 说明 |
|---|---|---|
| 单元测试 | ✅ 已执行 | 83/83 通过 |
| 编译 | ✅ 已执行 | 通过 |
| e2e-test 实机运行 | ⏸ 未执行 | 本轮本机 MySQL root 凭据未就绪（连接返回 1045），经确认暂缓；脚本与启动脚本已就绪，凭据可用后 1 条命令补跑 |

补跑步骤（验收前必须完成）：

```powershell
# 1) 启动后端（密码仅作参数注入本进程环境，不落盘）
powershell -ExecutionPolicy Bypass -File scripts/start-backend.ps1 -Password <本机MySQL密码>
# 2) 另开终端执行 e2e-test v1.1
powershell -ExecutionPolicy Bypass -File scripts/api-smoke-test.ps1 -ResetDemo
```

## 7. 缺陷清单

| ID | 级别 | 描述 | 根因 | 修复 | 状态 |
|---|---|---|---|---|---|
| D-01 | 阻断 | 后端启动失败：`Unsupported character encoding 'utf8mb4'`（Connector/J 26.10 + JDK27） | JDBC URL 使用 `characterEncoding=utf8mb4`，新版驱动要求 Java 编码名 | `application.yaml` 改为 `characterEncoding=UTF-8` | ✅ 已修复 |
| D-02 | 高 | `/api/safety/rules`、`/api/safety/disclaimer` 未在白名单，匿名访问 401，红牌规则页/免责声明无法匿名展示 | `AuthInterceptor.WHITELIST_PREFIX` 遗漏 | 白名单补充两个前缀；e2e 脚本增加匿名断言 | ✅ 已修复 |
| D-03 | 中 | 规则 v2.0 升级后自检用例互相误命中（R7 与 D7 同文本double hit、D5 与 R5 争抢"遗书"、D6 方法类短语不连续、"弄死"口语误报） | 词表与用例文本设计冲突 | 用例文本调整、D6 增加"自杀的方法"、遗书归 R5、D2 不用裸"弄死" | ✅ 已修复 |
| D-04 | 中 | 同类别躯体规则叠加（R2+R4）被误升级为 MULTI | 叠加判定未区分类别 | 规则增加 `category`，仅**跨类别** ≥2 才升级 | ✅ 已修复 |

## 8. 性能与稳定性

- `scripts/perf-test.ps1` 提供接口时延基线断言（P95 阈值），本轮未执行；验收前与 e2e 同窗口补跑，结果回填本节。
- LLM 链路三重保护已验证（代码级单测覆盖）：无 Key 自动跳过、失败 5 分钟冷却、断网一键降级。

## 9. 风险与建议

1. **实机 e2e 未跑**是当前唯一验收风险，建议 12/12 前用正确凭据补跑并回填 §6；
2. 规则/文案由成员D 维护，任何变更需递增版本并跑 §3+§5 两套测试；
3. 演示现场优先走"离线开关 + 本地模板"链路，降低网络依赖（见 `docs/demo-script.md`）。

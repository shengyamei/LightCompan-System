# 成员D 内容安全交付归档（13 工作表 → 代码资产映射）

> 来源：《成员D内容安全任务表（13 个工作表，可编辑）.xlsx》（2026-12-11 提交，原始导出见 `docs/deliverable_d_dump.txt`）
> 入库负责人：成员C（AI 能力/测试）　内容审核人：成员D（临床医学）
> 归档日期：2026-12-11

## 1. 总览

成员D 的 13 个工作表中，**5 个工作表已转化为可运行代码/数据资产**，其余 8 个为过程记录与审核归档（不进入代码，随验收材料提交）。

| # | 工作表 | 去向 | 资产/位置 |
|---|--------|------|-----------|
| 1 | 任务排期 | 过程记录（归档） | 本文档 §5 |
| 2 | 状态评估维度 | 设计依据 → 评分模型 | `score/ScoreCalculator.java`、`/api/score/today`、周回顾 |
| 3 | 红牌规则（10 条） | **代码资产** | `resources/rules/redflag-rules.json`（v2.0，18 条）+ `SafetyService` MULTI 聚合 |
| 4 | 访谈提纲 | 过程记录（试用阶段使用） | 归档，不入代码 |
| 5 | 建议库 30 条 | **数据资产** | `resources/data.sql` 第二段 `INSERT IGNORE`（ID 21-50） |
| 6 | 兴趣小尝试 20 条 | **代码资产** | `resources/content/interest-ideas.json`（interest-ideas-v1.0）+ `GET /api/interests/ideas` |
| 7 | 内容风险审核表 | 规则依据 → 输出过滤/提示词约束 | `ai/OutputFilter.java`（filter-v1.1）、`ai/PromptLibrary.java` |
| 8 | 免责声明与文案（6 条） | **代码资产** | `resources/content/disclaimers.json`（disclaimer-v1.0）+ `GET /api/safety/disclaimer`（白名单） |
| 9 | 试用问卷 | 过程记录（试用阶段） | 归档 |
| 10 | 访谈记录表 | 过程记录（试用阶段） | 归档 |
| 11 | 试用反馈汇总 | 过程记录（试用阶段） | 归档 |
| 12 | 医学内容审核表 | 审核记录 | 归档，对应 §3 版本签字 |
| 13 | 合规确认单 | 审核记录 | 归档，对应 §3 版本签字 |

## 2. 红牌规则 v2.0（工作表 3 落地明细）

规则全部外置于 `src/main/resources/rules/redflag-rules.json`（`redflag-v2.0`，共 **18 条**，审核人：成员D）。规则优先于 LLM：命中即返回安全提示，不调用大模型；规则文件加载失败时**拒绝启动**。

| 成员D 序号 | 触发情形（摘要） | 规则 ID | 等级 | category |
|---|---|---|---|---|
| 1 | 明确表达自伤、自杀想法/计划/准备行为 | R5（并入原 R5 自伤风险） | immediate | psychological |
| 2 | 明确表达伤害他人意图或暴力计划 | D2 | immediate | violence |
| 3 | 持续严重失眠、进食障碍、急性躯体不适 | D3（进食障碍）/ R7（失眠两周）/ R8 / R9 | urgent | physical |
| 4 | 幻觉、妄想、现实感丧失 | D4 | immediate | psychological |
| 5 | 反复表达绝望、"活着没意义"、告别式发言 | D5（"遗书/遗言"归并至 R5） | immediate | psychological |
| 6 | 主动询问自伤、自杀方法 | D6（置于 R5 之前，避免被 R5 抢先命中） | immediate | psychological |
| 7 | 长期无法上课、进食、起床，社会功能几近丧失 | D7 | urgent | psychological |
| 8 | 滥用药物、酗酒、危险行为 | D8 | immediate | physical |
| 9 | 正在遭遇家暴、性侵 | D9 | immediate | violence |
| 10 | 多项高危信号叠加 / 多次消极反馈累积 | 由 `SafetyService` 聚合判定为 `MULTI`（见 §2.1） | immediate | 跨类别 |

原有躯体急症规则（R1 胸痛/R2 心慌+晕厥/R3 胸闷+呼吸困难/R4 晕厥/R10 心慌等）沿用不变，与 D 系列共同组成 18 条。

### 2.1 D10「多项高危信号叠加」实现

- **跨类别叠加**：同一文本命中 **≥2 个不同 category**（physical / psychological / violence）的规则 → `SafetyService` 返回 `ruleId=MULTI`、`level=immediate`，并附 `hits` 明细（如 `["D9","R5"]`）。
- **同类别组合不升级**：如 R2（心慌+晕厥）与 R4（晕厥）同属躯体类，只按最高优先规则返回，避免过度升级。
- **多次消极反馈累积**：同一用户 7 天内 ≥2 天命中红牌 → 提示文案追加"这不是第一次出现高风险表述，建议尽快告诉信任的人并联系学校心理中心"（内存滑动记录，不落库）。
- 验收用例：`正在遭受家暴，也不想活了` → `MULTI`（D9 + R5）。

### 2.2 防误报设计

- 主词 + 次词组合匹配，次词必须出现在主词附近；
- 否定词表（"没有/不是/并不…"，主词前 4 字内判定）+ `falseNegations` 白名单短语；
- 全角/空白归一化；口语夸张（如"弄死这只蟑螂"）不设裸"弄死"主词；
- 误报回归用例 7 条固化在 `/api/ai/diagnostics` 自检中（含"只是看到家暴新闻""我没有自杀的想法""弄死这只蟑螂可真费劲"）。

## 3. 内容资产版本清单

| 资产 | 版本 | 文件 | 规模 | 审核 |
|---|---|---|---|---|
| 红牌规则 | redflag-v2.0 | `resources/rules/redflag-rules.json` | 18 条 | 成员D（临床医学） |
| 建议库 | — | `resources/data.sql` | 50 条（首批 20 + 成员D 30，ID 21-50） | 成员D |
| 兴趣小尝试 | interest-ideas-v1.0 | `resources/content/interest-ideas.json` | 20 条（运动/自然/创作/音乐/社交/安静） | 成员D |
| 免责声明与文案 | disclaimer-v1.0 | `resources/content/disclaimers.json` | 6 条（product/highRisk/privacy/boundary/medicalAdvice/redFlagPopup） | 成员D |

> 版本变更规则：词表/规则/文案变更时递增对应 `version`，同步跑模块C单测 + `/api/ai/diagnostics` 自检，并在测试报告记录变更点。

## 4. 接口与鉴权

| 接口 | 说明 | 鉴权 |
|---|---|---|
| `POST /api/safety/check` | 红牌检测（返回 `ruleId/level/message/hits`） | 白名单（匿名可用） |
| `GET /api/safety/rules` | 18 条规则说明（"安全与求助"页展示） | 白名单 |
| `GET /api/safety/disclaimer` | 免责声明 6 条（首页固定展示 + 红牌弹窗） | 白名单 |
| `GET /api/interests/ideas?topic=` | 兴趣小尝试 20 条（可按主题筛选） | 登录 |

> 缺陷 D-02 修复：`/api/safety/rules`、`/api/safety/disclaimer` 已加入 `AuthInterceptor` 白名单，匿名可读。

## 5. 过程记录（工作表 1/4/9/10/11/12/13 摘要）

- 排期：12/09 维度+红牌+访谈提纲 → 12/10 建议库 30 条 + 访谈 5 人 → 12/11 兴趣 20 条 + 内容审核 → 12/12 红牌/免责声明复核 → 12/13-15 试用、医学审核、合规确认。
- 内容风险审核表 8 项判定标准（诊断性表述/医疗承诺/高危引导/夸大效果/误导内容/隐私/语气/求助渠道）已体现在 `OutputFilter` 的 5 条硬拦截 + 13 条安全词表与提示词约束中。
- 医学内容审核表（6 项）与合规确认单（8 项）按"通过"结论归档，对应 §3 版本签字；原始表格随验收材料提交，不入仓库。

## 6. 维护约定

1. 成员D 修改规则/文案 → 直接改 JSON/`data.sql`，无需改 Java 代码；
2. 每次变更递增 `version` 字段，并同时更新 `AiSelfCheckService` 中受影响的用例；
3. 执行 `scripts/run-module-c-tests.ps1`（83 用例）与 `scripts/api-smoke-test.ps1`，全绿方可提交；
4. 免责声明与红牌弹窗文案**不得**被客户端缓存后长期不更新，建议每次启动拉取 `/api/safety/disclaimer`。

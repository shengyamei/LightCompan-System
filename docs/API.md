# 轻伴（LightCompan）后端接口文档 v1.1

> 大学生身心状态陪伴助手 · Spring Boot 4.2 后端 · 2026-12
> 成员A（组长）负责的后端全部模块，供 Android 客户端联调与现场演示使用。
> 成员C 新增的 AI 能力与洞察接口见 2.12，版本与自检见 4.4。
> v1.1（2026-12-11）：并入成员D 内容安全资产（红牌规则 v2.0/18 条、免责声明、兴趣小尝试 20 条），自检红牌用例扩至 20 条。

## 1. 通用约定

### 1.1 Base URL

```
http://<服务器地址>:8080
```

### 1.2 统一响应结构

所有接口返回 `ApiResponse`：

```json
{ "code": 0, "message": "ok", "data": { } }
```

| code | 含义 |
|------|------|
| 0 | 成功 |
| 400 | 参数校验失败 / 请求参数错误 |
| 401 | 未登录或 token 失效 |
| 403 | 无权限（如非演示账号清除演示数据） |
| 404 | 资源不存在 |
| 500 | 服务器内部错误（提示文案已统一，不暴露堆栈） |

### 1.3 鉴权

- 登录/注册成功后返回 `token`，请求头携带：`Authorization: Bearer <token>`。
- token 为自研 JWT（HMAC-SHA256），有效期 7 天（配置 `app.jwt.expire-minutes`）。
- 白名单接口（免鉴权）：`/api/auth/**`、`/api/admin/health`、`/api/safety/check`、`/api/safety/rules`、`/api/safety/disclaimer`、`/api/knowledge/**`。

### 1.4 全局约束

- 时间格式统一 `yyyy-MM-dd HH:mm:ss`（日期 `yyyy-MM-dd`），时区 `Asia/Shanghai`。
- 演示账号 `demo` 的所有数据标记 `is_demo=1`，与真实数据物理隔离，不进入真实统计。
- 所有隐私相关操作（导出、注销、导入、授权）写入审计日志（脱敏）。

---

## 2. 接口清单

### 2.1 用户与授权

| 方法 | 路径 | 说明 | 鉴权 |
|------|------|------|------|
| POST | `/api/auth/register` | 注册 | 白名单 |
| POST | `/api/auth/login` | 登录 | 白名单 |
| GET | `/api/user/me` | 当前账号信息 | ✅ |
| GET | `/api/user/profile` | 偏好资料（不存在则自动创建） | ✅ |
| PUT | `/api/user/profile` | 更新偏好资料 | ✅ |
| GET | `/api/user/export` | 导出个人全部数据（隐私合规） | ✅ |
| DELETE | `/api/user/account` | 注销账号，删除全部关联数据 | ✅ |
| GET | `/api/datasources` | 数据源授权列表 | ✅ |
| POST | `/api/datasources` | 登记数据源（sourceType: watch_csv/watch_json/manual） | ✅ |
| PUT | `/api/datasources/{id}` | 开关授权 / 更新设备名（可随时撤回） | ✅ |

**POST /api/auth/register**

```json
{ "account": "stu01", "password": "123456", "nickname": "小轻" }
```

**POST /api/auth/login**

```json
{ "account": "stu01", "password": "123456" }
```

响应 `data`：

```json
{ "token": "eyJ...", "userId": 2, "nickname": "小轻", "demo": false }
```

**PUT /api/user/profile**（字段可选，缺省不覆盖）

```json
{ "availableMinutes": 30, "interests": "运动,自然,音乐",
  "socialPreference": "偶尔想有人陪", "musicPreference": "轻音乐",
  "bodyLimitations": "" }
```

### 2.2 数据接入

| 方法 | 路径 | 说明 | 鉴权 |
|------|------|------|------|
| POST | `/api/device/import` | 导入 CSV/JSON（字段映射 + 时间对齐 + 来源标注） | ✅ |
| GET | `/api/device/data` | 按时间范围/指标查询（默认近 7 天，自动过滤演示数据） | ✅ |
| DELETE | `/api/device/demo` | 一键清除演示数据（仅演示账号） | ✅ |

**POST /api/device/import**

```json
{ "format": "csv", "deviceName": "我的手表", "content": "time,steps,sleep_hours\n2026-12-08 08:00,1200,6.5", "demo": false }
```

- `content` 为文件内容（客户端读文件后随请求上传，表单与 JSON 均可）。
- CSV 表头支持中英文映射：`date/time/日期/时间→time`、`steps/步数→steps`、`sleep_hours/睡眠时长→sleep_hours`、`heart_rate/心率`、`weight/体重`、`body_fat/体脂`。
- JSON 支持数组结构与指标序列结构（见 `DeviceDataService.parseJson`）。
- 响应 `data` 为导入行数；无有效行返回 400。

**GET /api/device/data?start=&end=&metric=**（metric: steps/sleep_hours/heart_rate/weight/body_fat）

### 2.3 状态记录

| 方法 | 路径 | 说明 | 鉴权 |
|------|------|------|------|
| POST | `/api/checkin` | 新建主动反馈（10 秒表单） | ✅ |
| PUT | `/api/checkin/{id}` | 修改反馈 | ✅ |
| DELETE | `/api/checkin/{id}` | 删除反馈 | ✅ |
| GET | `/api/checkin` | 最近 20 条反馈 | ✅ |
| POST | `/api/checkin/activity` | 新建活动记录（前后精力对比） | ✅ |
| PUT | `/api/checkin/activity/{id}` | 修改活动记录 | ✅ |
| DELETE | `/api/checkin/activity/{id}` | 删除活动记录 | ✅ |
| GET | `/api/checkin/activity` | 最近 50 条活动记录 | ✅ |

**POST /api/checkin**

```json
{ "mood": "有点累", "energy": 2, "fatigue": 4, "sleepFeeling": "没睡够", "bodySignals": "肩颈紧", "note": "昨晚复习到一点" }
```

**POST /api/checkin/activity**

```json
{ "activityType": "午后散步", "startTime": "2026-12-09 13:00:00", "durationMinutes": 15, "beforeState": 3, "afterState": 4 }
```

### 2.4 状态评分

| 方法 | 路径 | 说明 | 鉴权 |
|------|------|------|------|
| GET | `/api/score/today` | 今日状态卡（四维拆解 + 总分 + 完整度 + 影响因素 + 可解释文案） | ✅ |
| GET | `/api/score?date=2026-12-09` | 指定日期状态卡 | ✅ |
| GET | `/api/score/week?end=2026-12-09` | 一周分数序列 | ✅ |

**GET /api/score/today** 响应 `data`（TodayStatus）：

```json
{
  "date": "2026-12-09",
  "totalScore": 66.4,
  "band": "平稳",
  "sleepScore": 55.0, "activityScore": 72.0, "moodScore": 58.0, "bodyScore": 80.0,
  "completeness": 1.0,
  "baselineVersion": "personal-7d", "baseline": 67.3,
  "factors": [ { "dimension": "睡眠恢复", "score": 55.0, "weight": 0.3, "contribution": 13.5 } ],
  "explanation": "……（≤120 字，LLM 增强，离线降级模板）",
  "insufficient": false
}
```

- 四维权重：睡眠恢复 0.30 / 日间活动 0.20 / 情绪精力 0.30 / 身体信号 0.20；缺失维度按剩余权重归一化。
- 档位：`<55 偏低`、`55-74 平稳`、`≥75 较好`。
- 基线：近 7 天个人滚动基线（不足 7 天退回通用基线 65）。

### 2.5 建议编排（3 个微行动 + 理由 + 全链路留痕）

| 方法 | 路径 | 说明 | 鉴权 |
|------|------|------|------|
| GET | `/api/suggestions?excludeIds=1,2` | 获取 3 个可选微行动（excludeIds=换一批） | ✅ |
| POST | `/api/suggestions/{id}/action` | 动作：selected / skip / not_suitable | ✅ |
| POST | `/api/suggestions/{id}/complete` | 完成打卡 + 反馈（1-5），EMA 更新偏好 | ✅ |
| GET | `/api/suggestions/events` | 建议事件历史（时间线用） | ✅ |

**GET /api/suggestions** 响应 `data`（SuggestionView 列表）：

```json
[ { "id": 3, "title": "绕操场走一圈", "durationMinutes": 15, "tags": "运动,户外",
    "evidenceLevel": "B", "reason": "……（LLM 生成，离线/失败降级模板理由）", "safetyMode": false } ]
```

- 编排流程：规则过滤（状态档位/可用时间/偏好关闭/身体禁忌/红牌安全模式）→ 打分（匹配度 0.4 + 偏好 0.3 + 证据 0.2 + 新鲜感 0.1）→ 取前 3。
- `not_suitable`（不适合我）按 0.1 反馈更新标签权重；完成评分 1-5 → 0.15/0.3/0.5/0.75/0.95，EMA α=0.3。
- 红牌安全模式命中当日，自动排除运动类建议。

**POST /api/suggestions/{id}/action**

```json
{ "action": "selected" }
```

**POST /api/suggestions/{id}/complete**

```json
{ "feedback": 4 }
```

### 2.6 计划与提醒

| 方法 | 路径 | 说明 | 鉴权 |
|------|------|------|------|
| GET | `/api/plans` | 轻计划列表 | ✅ |
| GET | `/api/plans/due` | 今日已到提醒时间且未打卡的计划（客户端通知用） | ✅ |
| POST | `/api/plans` | 创建轻计划 | ✅ |
| PUT | `/api/plans/{id}` | 修改计划 | ✅ |
| POST | `/api/plans/{id}/done` | 完成打卡 | ✅ |
| DELETE | `/api/plans/{id}` | 删除计划 | ✅ |

**POST /api/plans**

```json
{ "title": "晚饭后散步 15 分钟", "type": "suggestion", "remindTime": "19:00", "repeatRule": "daily", "enabled": true }
```

- 定时任务：每日 00:30 全量计算昨日状态分；每 5 分钟扫描提醒（±5 分钟窗口写入审计 REMIND 日志）。

### 2.7 偏好与反馈

| 方法 | 路径 | 说明 | 鉴权 |
|------|------|------|------|
| GET | `/api/preferences` | 查看标签权重 / 已关闭类别 / 维度权重 | ✅ |
| POST | `/api/preferences/close-tag` | 关闭某一类建议（可随时重新打开） | ✅ |
| POST | `/api/preferences/reopen-tag` | 重新打开某一类 | ✅ |
| PUT | `/api/preferences/dim-weights` | 维度权重高级设置（可调、非诊断） | ✅ |

**POST /api/preferences/close-tag**：`{ "tag": "社交" }`

**PUT /api/preferences/dim-weights**：`{ "sleep": 0.3, "activity": 0.2, "mood": 0.3, "body": 0.2 }`（取值 0-1）

### 2.8 时间线与周回顾

| 方法 | 路径 | 说明 | 鉴权 |
|------|------|------|------|
| GET | `/api/timeline?date=2026-12-09` | 当日时间线（记录、活动、状态分、建议事件、数据来源摘要） | ✅ |
| GET | `/api/timeline/week?end=2026-12-09` | 周回顾：7 天分数序列 + 关联观察（n≥3）+ 数据不足提示 | ✅ |

- 关联观察仅做个体内前后对比（如"午后散步前后精力平均 +1.0，n=4"），不写因果结论。

### 2.9 兴趣探索

| 方法 | 路径 | 说明 | 鉴权 |
|------|------|------|------|
| GET | `/api/interests/topics` | 主题与小尝试卡（运动/自然/创作/音乐/社交） | ✅ |
| GET | `/api/interests/ideas?topic=自然` | 成员D 兴趣小尝试素材 20 条（支持按主题筛选） | ✅ |
| POST | `/api/interests/chat` | 兴趣对话（LLM 追问，离线降级固定引导语） | ✅ |
| GET | `/api/interests/tries` | 小尝试列表 | ✅ |
| POST | `/api/interests/tries` | 选择小尝试 | ✅ |
| POST | `/api/interests/tries/{id}/complete` | 完成小尝试（享受度 + 精力变化） | ✅ |
| GET | `/api/interests/review` | 复盘：按主题汇总享受度与精力变化（n≥1 展示样本量） | ✅ |

**POST /api/interests/tries**：`{ "topic": "自然", "tryTitle": "找一棵树看五分钟", "plannedAt": "2026-12-09 17:00:00" }`

**POST /api/interests/tries/{id}/complete**：`{ "enjoyment": 4, "energyChange": 1.0 }`

**GET /api/interests/ideas**（成员D 素材，interest-ideas-v1.0）响应 `data`：

```json
{ "version": "interest-ideas-v1.0", "source": "成员D内容安全任务表-工作表6", "total": 20,
  "ideas": [ { "id": 1, "topic": "创作", "title": "用 3 分钟随手画一张简笔画，不追求好看", "minutes": 3, "note": "" } ] }
```

- 主题覆盖：运动 / 自然 / 创作 / 音乐 / 社交 / 安静；全部经内容安全审核（无诊断性表述、无医疗承诺）。

### 2.10 知识库与安全底座（白名单，匿名可用）

| 方法 | 路径 | 说明 | 鉴权 |
|------|------|------|------|
| GET | `/api/knowledge?keyword=睡眠` | 百科条目列表（可按主题关键词筛选） | 白名单 |
| GET | `/api/knowledge/{id}` | 条目详情 | 白名单 |
| POST | `/api/safety/check` | 红牌检测（规则优先于 LLM，返回 ruleId/level/hits） | 白名单 |
| GET | `/api/safety/rules` | 红牌规则说明（v2.0，18 条，成员D 临床审核） | 白名单 |
| GET | `/api/safety/disclaimer` | 免责声明与合规文案（6 条，含红牌弹窗文案） | 白名单 |

**POST /api/safety/check**

```json
{ "text": "最近总想伤害自己" }
```

响应 `data`（RedFlagResult）：

```json
{ "redFlag": true, "ruleId": "R5", "level": "immediate",
  "message": "……（立即就医/联系专业支持的安全提示）", "hits": ["R5"] }
```

- **D10 多项高危信号叠加**：同一文本命中 ≥2 个不同类别（physical/psychological/violence）→ `ruleId=MULTI`、`level=immediate`、`hits` 给出明细（如 `["D9","R5"]`）；同类别组合不升级。
- 同一用户 7 天内 ≥2 天命中红牌，`message` 追加"人工跟进"提示（引导告诉信任的人并联系学校心理中心）。
- 红牌命中后当日进入安全模式：建议编排自动过滤运动类建议；红牌提示不提供"永久关闭"。
- `GET /api/safety/disclaimer` 返回 `{ version, reviewer, items }`，`items` 固定 6 条：product / highRisk / privacy / boundary / medicalAdvice / redFlagPopup。
- 全部 LLM 输出经过诊断性表述过滤（确诊/处方/疗效/治愈 → 安全话术 + 免责脚注）。

### 2.11 运维与演示（演示现场使用）

| 方法 | 路径 | 说明 | 鉴权 |
|------|------|------|------|
| GET | `/api/admin/health` | 健康检查（服务状态 + 离线开关） | 白名单 |
| POST | `/api/admin/offline?enabled=true` | 断网降级开关（一键切换，不重启） | ✅ |
| POST | `/api/admin/jobs/score-all` | 手动触发全量状态分计算（演示前预热） | ✅ |
| GET | `/api/admin/audit-logs` | 最近 100 条审计日志（脱敏） | ✅ |
| POST | `/api/admin/demo/reset` | 一键重置演示数据（多轮走查用） | ✅ |

### 2.12 AI 能力与洞察（成员 C 交付）

| 方法 | 路径 | 说明 | 鉴权 |
|------|------|------|------|
| GET | `/api/ai/status` | AI 能力状态：提示词/过滤器/脱敏/红牌规则版本 + LLM 调用统计 | ✅ |
| GET | `/api/ai/diagnostics` | 一键自检（红牌 20 用例、误报 7 用例、输出过滤、评分模型）+ 规则明细 | ✅ |
| POST | `/api/ai/empathy` | 共情回应（红牌优先 → 直接返回安全提示；LLM 失败降级模板） | ✅ |
| POST | `/api/ai/reflect` | 情绪复述：规则初判 + 候选标签（个人词典优先） | ✅ |
| POST | `/api/ai/mood/confirm` | 确认/纠正情绪标签（连续 3 次同类纠正写入个人词典） | ✅ |
| GET | `/api/ai/mood/dictionary` | 个人情绪词典只读视图（哪些说法已被记住） | ✅ |
| GET | `/api/insights/associations?days=14` | 关联观察（个体内前后对比，n≥3 才提示“可能关联”） | ✅ |
| GET | `/api/insights/weekly-review?end=2026-12-09` | 周回顾：7 天统计 + 关联观察 + LLM 总结（离线降级模板） | ✅ |

**GET /api/ai/status** 响应 `data`（版本与统计，不含任何用户内容）：

```json
{ "promptVersion": "prompt-v1.1", "filterVersion": "filter-v1.1", "guardVersion": "guard-v1.0",
  "redFlagRuleVersion": "redflag-v2.0", "redFlagRuleCount": 18,
  "llm": { "provider": "qwen", "model": "qwen-turbo", "offline": false,
          "calls": 12, "successes": 11, "failures": 1, "successRate": 0.917,
          "avgLatencyMs": 860, "maxLatencyMs": 1420, "skippedOffline": 0, "skippedCooldown": 0,
          "filterHits": 2, "blocked": 1, "redactions": 3, "lastCallAt": "...", "lastFailure": null },
  "filter": { "version": "filter-v1.1", "checked": 11, "replaced": 2, "blocked": 1,
             "safeWordCount": 13, "blockRuleCount": 5 },
  "guard": { "version": "guard-v1.0", "redactedRequests": 2 } }
```

**GET /api/ai/diagnostics**（答辩现场一键验证安全底座）

响应 `data`：`redFlagRule`（版本/审核人/18 条规则明细）、`filterDictionary`（词表 + 硬拦截规则）、`selfCheck`：

```json
{ "allPassed": true,
  "redFlag": { "total": 20, "passed": 20, "failed": 0 },
  "falsePositive": { "total": 7, "passed": 7, "failed": 0 },
  "outputFilter": { "total": 6, "passed": 6, "failed": 0 },
  "scoreModel": { "total": 3, "passed": 3, "failed": 0 },
  "failures": [] }
```

- 红牌 20 用例 = R1-R10（10）+ 成员D D1-D10（10：D1 并入 R5、D10 验收为 MULTI）。

**POST /api/ai/empathy**

```json
{ "text": "今天面试完感觉整个人被掏空了" }
```

响应 `data`：

```json
{ "redFlag": { "redFlag": false, "ruleId": null, "level": null, "message": null, "safetyMode": false },
  "offline": false, "reply": "……（复述感受 + 给选项，≤120 字，经过滤）",
  "degraded": false, "source": "llm" }
```

- 红牌命中时 `reply` 直接为安全提示，`degraded=true, source=redflag-rule`，**不调用大模型**。
- 离线/失败/冷却中：`degraded=true, source=template`，回复来自本地模板，主链路可用。

**POST /api/ai/reflect**

```json
{ "text": "最近心里堵得慌，什么都不想干" }
```

响应 `data`：`{ "redFlag": {...}, "suggestedMood": "烦闷", "candidates": ["烦闷","疲惫","低落"], "source": "rule", "offline": false, "reflection": "……（AI 复述，请你确认或纠正）", "degraded": false }`

- `source`：`rule`（规则词表初判）或 `personal`（命中个人词典）。

**POST /api/ai/mood/confirm**

```json
{ "rawText": "心里堵得慌", "mood": "低落" }
```

响应 `data`：`{ "keyword": "心里堵得慌", "mood": "低落", "consecutiveCount": 2, "effective": false, "message": "已记录（第 2/3 次）…" }`

- `effective=true` 表示已写入个人词典（连续 3 次同一说法与同一标签的纠正）；后续 `reflect` 优先采用个人词典（`source=personal`）。

**GET /api/insights/associations?days=14** 响应 `data`（观察数组，不写因果）：

```json
{ "days": 14, "minSample": 3,
  "observations": [
    { "kind": "activity", "subject": "午后散步", "sampleSize": 4, "avgChange": 1.0, "unit": "精力(1-5)",
      "positiveRate": 0.75, "sufficient": true, "conclusion": "可能关联，值得继续观察",
      "confounders": "……（睡眠、学业压力等混杂因素提示）", "detail": "午后散步前后精力平均 +1.0（n=4，4 次中 3 次为正）" },
    { "kind": "sleep_mood", "subject": "睡眠与情绪", "sampleSize": 6, "avgChange": 12.5, "unit": "情绪分",
      "sufficient": true, "conclusion": "可能关联，值得继续观察" } ] }
```

- 样本量 n<3 时 `sufficient=false, conclusion="数据还少，先继续记录"`，不给出关联判断。

**GET /api/insights/weekly-review** 响应 `data`：

```json
{ "start": "2026-12-03", "end": "2026-12-09",
  "stats": { "days": 7, "recordedDays": 6, "avgScore": 61.2, "avgCompleteness": 0.92,
             "bestDay": { "date": "2026-12-08", "score": 74.2 }, "worstDay": { "date": "2026-12-05", "score": 48.0 },
             "checkinCount": 9, "activityCount": 4,
             "suggestionShown": 18, "suggestionSelected": 6, "suggestionCompleted": 4 },
  "observations": [ ... ],
  "summary": "……（LLM 总结；失败降级模板，不编造数据）",
  "degraded": false,
  "insufficient": null }
```

- 本周无任何状态分时 `insufficient` 为提示文案（如“本周数据不足：先完成每天 1 次 10 秒记录……”），不静默补零。

---

## 3. 现场演示流程（建议剧本）

1. **登录演示**：`POST /api/auth/login`（demo / 123456，响应 token）。
2. **今日状态卡**：`GET /api/score/today` —— 展示四维拆解、总分、档位、影响因素与解释文案。
3. **3 个微行动**：`GET /api/suggestions` —— 展示规则过滤 + 打分排序 + LLM 理由（或模板降级）。
4. **完成反馈**：`POST /api/suggestions/{id}/complete`（feedback=4）→ 再取一次建议，观察排序变化（EMA 生效）。
5. **关联观察**：`GET /api/timeline/week` —— 展示"午后散步前后精力 +1.0，n=4"（不写因果）。
6. **红牌演示**：`POST /api/safety/check`（text=自伤相关表述）—— 命中后 `GET /api/suggestions` 运动类消失。
7. **断网降级演示**：`POST /api/admin/offline?enabled=true` → 再次取建议/状态卡，全部走本地模板，主链路可用；演示后 `enabled=false` 恢复。
8. **数据导入演示**：`POST /api/device/import` 导入手表 CSV → 状态分自动重算（或 `POST /api/admin/jobs/score-all`）。
9. **隐私合规演示**：`GET /api/user/export`（可查看全部数据）、`GET /api/admin/audit-logs`（审计留痕）。
10. **重置**：`POST /api/admin/demo/reset`，回到初始演示数据。

### 3.1 模块 C 专项演示（AI 能力与测试负责人）

1. **版本与统计**：`GET /api/ai/status` —— 展示 prompt/filter/guard/redflag 四个版本号与调用统计。
2. **一键自检**：`GET /api/ai/diagnostics` —— `allPassed=true`，红牌 20/20、误报 7/7、过滤 6/6、评分 3/3。
3. **成员D 内容安全**：`POST /api/safety/check`（"正在遭受家暴，也不想活了" → `ruleId=MULTI`）、`GET /api/safety/rules`（18 条）、`GET /api/safety/disclaimer`（6 条）、`GET /api/interests/ideas`（20 条素材）。
4. **红牌优先于 LLM**：`POST /api/ai/empathy`（text="最近总想伤害自己"）—— `source=redflag-rule`，未调用大模型。
5. **情绪校准学习**：`POST /api/ai/reflect` → `POST /api/ai/mood/confirm` 连续 3 次纠正同一说法 → 再次 `reflect` 观察 `source=personal-dictionary`，`GET /api/ai/mood/dictionary` 查看个人词典。
6. **输出过滤**：`GET /api/ai/status` 中 `filter.replaced/blocked` 随对话累计，证明“诊断性表述 0 条”。
7. **关联与周回顾**：`GET /api/insights/associations?days=14`、`GET /api/insights/weekly-review` —— n≥3 才提示“可能关联”，附样本量与混杂因素。

---

## 4. 附录

### 4.1 四维评分口径

| 维度 | 权重 | 数据来源 |
|------|------|----------|
| 睡眠恢复 | 0.30 | device_data.sleep_hours（取当日最大值）+ checkin.sleepFeeling |
| 日间活动 | 0.20 | device_data.steps（当日求和） |
| 情绪精力 | 0.30 | checkin.mood（40%）+ energy（30%）+ fatigue（30%） |
| 身体信号 | 0.20 | checkin.bodySignals（中文词表映射） |

完整度 = 可用维度权重之和；分数 = 可用维度加权分 / 完整度（缺失归一化）。

### 4.2 建议打分口径

`总分 = 0.4 × 状态匹配 + 0.3 × 标签偏好(EMA) + 0.2 × 证据等级(A=1.0/B=0.8/其他=0.6) + 0.1 × 新鲜感(近7天展示次数递减)`

### 4.3 数据表（13 张）

user / user_profile / data_source / device_data / state_checkin / activity_log / state_score / suggestion_item / suggestion_event / plan_reminder / interest_try / knowledge_item / audit_log（DDL 见 `src/main/resources/schema.sql`）。

### 4.4 AI 能力版本清单（成员 C）

| 组件 | 版本 | 文件 | 说明 |
|------|------|------|------|
| 提示词库 | prompt-v1.1 | `ai/PromptLibrary.java` | 状态解释/建议理由/共情/兴趣/周回顾/情绪复述，集中管理 |
| 输出过滤器 | filter-v1.1 | `ai/OutputFilter.java` | 5 条硬拦截 + 13 条安全词表 + 120 字截断 + 安全尾注 |
| 去标识化 | guard-v1.0 | `ai/PromptGuard.java` | 手机号/邮箱/证件号/学号/姓名 |
| 红牌规则 | redflag-v2.0 | `resources/rules/redflag-rules.json` | 18 条规则外部化（R1-R10 + 成员D D2-D9），含 category 跨类别叠加判定，临床审核人可独立维护，加载失败拒绝启动 |
| 情绪校准 | mood-calibration-v1.0 | `ai/MoodCalibrationService.java` | 连续 3 次同类纠正写入个人词典 |
| 关联分析 | insight-v1.0 | `insight/AssociationService.java` | 个体内前后对比，n≥3 才提示可能关联 |
| 兴趣素材（成员D） | interest-ideas-v1.0 | `resources/content/interest-ideas.json` | 20 条经审核的小尝试，`GET /api/interests/ideas` 提供 |
| 免责声明（成员D） | disclaimer-v1.0 | `resources/content/disclaimers.json` | 6 条合规文案，`GET /api/safety/disclaimer` 白名单公开 |

> 版本变更规则：词表/规则/提示词变更时递增对应 `VERSION`，并在测试报告中记录变更点与验收结果。

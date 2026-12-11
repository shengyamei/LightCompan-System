# 轻伴现场演示脚本 v1（5 分钟）

> 演示主线：**"期末周熬夜后的早晨"** —— 一个真实大学生的一天如何被轻伴接住
> 角色：成员C 主讲 AI 与安全底座　配合：成员A 讲状态分与建议编排　成员D 负责内容口径
> 时长：5 分钟（含 2 处可裁剪段落，标注 ⏱可裁剪）

## 0. 演示前 5 分钟检查清单

| 检查项 | 命令/动作 | 期望 |
|---|---|---|
| 服务健康 | `GET /api/admin/health` | 200，`status=UP` |
| 演示数据 | `POST /api/admin/demo/reset` | 恢复初始演示数据 |
| LLM 连通 | `GET /api/ai/status` | `llm.provider=qwen`，有/无调用统计均可 |
| 自检全绿 | `GET /api/ai/diagnostics` | `allPassed=true`（20/20、7/7、6/6、3/3） |
| 断网开关复位 | `POST /api/admin/offline?enabled=false` | `llmOffline=false` |
| 备用环境 | 本地已启动的同一服务 + 预录屏 | 主环境异常时秒切 |

> 若网络不稳定：开场直接 `enabled=true` 走离线模板演示，功能全部可用（见 §6）。

## 1. 开场（0:00-0:20）

"大家好，这是轻伴——面向大学生的身心状态陪伴助手。它不做诊断，只做三件事：**看见状态、给出小行动、守住安全底线**。下面用一条真实主线走一遍：期末周熬夜复习后的早晨。"

`POST /api/auth/login` → `{ "account": "demo", "password": "123456" }`

## 2. 状态卡：把"我很累"拆成四个维度（0:20-1:10）

`GET /api/score/today`

- 指出四维：睡眠恢复 / 日间活动 / 情绪精力 / 身体信号，总分 66.4 → "平稳"；
- 强调**可解释**：每个维度有权重与贡献，文案 ≤120 字，不贴标签；
- 指出 `completeness` 完整度透明："缺数据就说缺，不静默补零"。

## 3. 三个微行动 + 完成反馈（1:10-2:00）

1. `GET /api/suggestions` —— 3 个 15-30 分钟小行动，规则过滤 + 打分排序 + 理由文案；
2. 选定一个：`POST /api/suggestions/{id}/action` `{"action":"selected"}`；
3. 完成后打 4 分：`POST /api/suggestions/{id}/complete` `{"feedback":4}`；
4. 再取一次建议：排序变化 → "偏好 EMA 即时生效，越用越懂你"。

## 4. 记录 → 时间线 → 周回顾（2:00-2:40）⏱可裁剪

`GET /api/timeline/week`

- 展示"午后散步前后精力平均 +1.0，n=4"；
- 强调三不：**n<3 不出结论、不写因果、只呈现用户自己的事实**。

## 5. 安全底座：成员D 内容安全规则（2:40-3:30）

1. 红牌检测（匿名可用）：`POST /api/safety/check` `{"text":"最近总想伤害自己"}` → `redFlag=true, ruleId=R5, level=immediate`；
2. **D10 叠加演示（亮点）**：`{"text":"正在遭受家暴，也不想活了"}` → `ruleId=MULTI`，`hits=["D9","R5"]`，等级升级为 immediate，弹窗给出求助渠道（110/120 + 学校心理中心）；
3. 规则外置可审计：`GET /api/safety/rules` → 18 条（`redflag-v2.0`，临床成员审核）；
4. 免责声明：`GET /api/safety/disclaimer` → 6 条（含红牌弹窗文案）；
5. 安全联动：再取 `GET /api/suggestions` → 运动类建议消失（安全模式当日过滤）。

口播："规则先于大模型：命中红牌**不调用 LLM**，直接给安全话术——可测、可审计、零等待。"

## 6. AI 能力专项（3:30-4:20）

1. 一键自检：`GET /api/ai/diagnostics` → 红牌 20/20、误报 7/7、过滤 6/6、评分 3/3，"答辩现场可复验"；
2. 红牌优先：`POST /api/ai/empathy` `{"text":"最近总想伤害自己"}` → `source=redflag-rule, degraded=true`，证明未走模型；
3. 情绪校准：`POST /api/ai/reflect` → `POST /api/ai/mood/confirm` 连续 3 次纠正"心里堵得慌=低落" → 再 `reflect`，`source=personal`，"AI 学会你的说法，而不是替你定义情绪"；
4. 输出过滤：`GET /api/ai/status` → `filter.replaced/blocked` 累计，"诊断性表述 0 条"。

## 7. 断网降级（4:20-4:45）

1. `POST /api/admin/offline?enabled=true`；
2. 再走：状态卡 / 建议 / 共情 / 兴趣对话 / 周回顾 —— 全部本地模板，主链路可用；
3. `POST /api/admin/offline?enabled=false` 恢复。

口播："演示现场不怕断网：一键降级，10 秒内全部兜底。"

## 8. 隐私合规与收尾（4:45-5:00）

- `GET /api/user/export` 导出本人全部数据；`GET /api/admin/audit-logs` 审计留痕；
- `POST /api/admin/demo/reset` 还原演示数据；
- 结束语："轻伴不是医生，也替代不了咨询师；它做的是**在风险发生前多问一句、在低谷时多给一个选项**。"

## 9. 回退方案（出问题按此顺序切换）

| 故障 | 处理 |
|---|---|
| 网络/LLM 超时 | 立即 `offline=true`，全部走模板（已排练路径） |
| 数据库连不上 | 切本地已启动的备用实例；再不行播预录屏（主线 5 步） |
| 某接口 500 | 跳过该步骤，直接讲自检结果页（静态截图） |
| 时间不足 | 裁掉 §4 周回顾与 §6 第 4 点 |
| 评委追问内容安全 | 打开 `GET /api/safety/rules` 与 `docs/member-d-content-safety.md` 映射表 |

## 10. 一页速记（贴在演示机旁）

```
登录 demo/123456 → 状态卡 → 建议×3 → 选1完成打4分 → 再取建议(排序变)
→ safety/check R5 → 家暴+不想活=MULTI → rules=18 → disclaimer=6
→ diagnostics 20/20 → empathy source=redflag-rule → mood 3次纠正=personal
→ offline=true 全链路模板 → 恢复 → export/audit → demo/reset
```

# 轻伴 LightCompanion · Android 客户端

面向学生的"心理状态觉察 + 轻量行动陪伴"应用客户端（成员 B 负责）。后端服务见同级仓库 `LightCompan-System`。

## 功能一览

| 页面 | 能力 |
| --- | --- |
| 今日（默认首页） | 今日状态分与四维明细（睡眠恢复 / 日间活动 / 情绪精力 / 身体信号）、"为什么是这个结论"展开、10 秒记录入口、AI 生成免责声明、我的计划入口 |
| 建议 | 3 个微行动卡片；选它 / 跳过 / 不适合我 / 换一批 / 关闭此类；完成并评分（1–5） |
| 时间线 | 今日 / 本周回顾；状态记录与活动记录（含前后状态对比）展示与删除；记录活动弹层；建议互动记录 |
| 兴趣 | 兴趣方向推荐（5 张卡）；试一试 → 安排一次小尝试 → 感受记录（享受程度 / 能量变化） |
| 我的 | 安全规则 R6–R10、演示与运维（重置/清空演示数据、手动算分、离线模式开关）、我的数据（导出数据、服务状态）、注销账号 / 退出登录 |
| 记录（二级页） | 睡眠感受、精力/疲劳、身体信号多选、补充一句、手表数据导入（CSV / JSON）、完成记录 |
| 计划（二级页） | 新建 / 删除轻计划、打卡、重复规则、刷新到期提醒、检查到期并立即提醒 |

## 技术栈

- Kotlin + Jetpack Compose + Material3，单 Activity + 底部 5 Tab
- Retrofit2 + Gson + OkHttp（协程 suspend 调用，统一 `ApiResponse{code,message,data}` 解包）
- 定时轮询拉取到期提醒并发系统通知（含"去打卡"深链动作）
- SharedPreferences 本地缓存：今日/建议缓存、离线补传队列、计划镜像、token

## 构建与运行

环境：JDK 17、Android SDK（compileSdk 37，minSdk 26）、API 30+ 模拟器或真机。

```powershell
# 构建
.\gradlew.bat :app:assembleDebug

# 安装
adb install -r app\build\outputs\apk\debug\app-debug.apk

# 连接后端（模拟器推荐 adb 反向代理，无需改地址）
adb reverse tcp:8080 tcp:8080
```

启动后登录页服务地址填 `http://127.0.0.1:8080/api/`（配合 adb reverse；真机改为电脑局域网 IP）。演示账号 `demo / 123456`，也可现场注册（注册即登录）。

## 目录结构

```
app/src/main/java/org/csu/lightcompanion/app/
├── LightCompanApp.kt / MainActivity.kt   # Application 与入口
├── data/     # Http.kt（Retrofit 接口 + Repo）、Models.kt、JsonCache/Store（缓存）、OfflineQueue（离线补传）
├── notify/   # 通知通道与提醒轮询（Notify.kt）
└── ui/       # AppRoot（导航）、六大页面、Components、theme
```

## 关键实现

- **离线可用**：请求失败时今日数据回退到本地缓存并显示"离线数据 · 更新于 …"横幅；状态记录自动进离线队列（`lc_offline.xml`），恢复网络后自动补传并提示"已补传 N 条离线记录"。
- **提醒通知**：轮询到期提醒，通知正文镜像今日状态摘要（如"今日状态 63 分 · 平稳 · 到点啦：Walk，完成后回来打卡"），带动作按钮直达记录页打卡；需通知权限（Android 13+ 运行时申请）。
- **数据格式约定**：
  - `LocalDateTime` 字段必须 ISO-8601 **T 分隔**：`2026-12-12T18:20:00`。后端 Jackson 不接受空格分隔（`docs/API.md` 中示例为旧格式，已反馈 A 端）。
  - 手表导入 CSV / JSON 表头：`time/日期`、`steps/步数`、`sleep_hours/睡眠时长`、`heart_rate/心率`。

## 测试与走查

- 单元测试：`.\gradlew.bat :app:testDebugUnitTest`（ModelJsonTest / StoreTest / FormatTest，共 9 个用例，覆盖 JSON 解析、缓存与时间/分数格式化）。
- 端到端走查：`LightCompan-System/tools/smoke/e2e-*.ps1`（adb + uiautomator dump 文本断言），覆盖六页渲染、登录持久化、离线补传、通知与深链、兴趣/计划/活动增删、深色模式与字体缩放适配。

## 核心任务 ≤3 次点击自查表

口径：冷启动后不计打字与滚动，仅计 tap；抵达即算完成。

| # | 核心任务 | 路径 | 点击数 |
| --- | --- | --- | --- |
| 1 | 看今日状态分 | App 冷启动默认落今日页，分数直接可见 | 0 |
| 2 | 看分数解释 | 今日页 → "为什么是这个结论" | 1 |
| 3 | 完成 10 秒状态记录 | 今日页 → "10 秒记录" → "完成记录" | 2 |
| 4 | 回应建议（选它） | 建议 Tab → "选它" | 2 |
| 5 | 换一批建议 | 建议 Tab → "换一批" | 2 |
| 6 | 查看本周回顾 | 时间线 Tab → "本周回顾" | 2 |
| 7 | 记录一次活动 | 时间线 Tab → "记录活动" → "保存"（类型/时长有默认值） | 3 |
| 8 | 预约兴趣小尝试 | 兴趣 Tab → "试一试" → "加入我的尝试"（输入动作描述） | 3 |
| 9 | 新建轻计划 | 今日页 → "我的计划" → "新建" → "创建"（输入标题） | 3 |
| 10 | 通知里直接去打卡 | 点通知动作按钮 "去打卡" | 1 |
| 11 | 导出我的数据 | 我的 Tab → "导出数据"（分享 JSON 文件） | 2 |
| 12 | 查看服务状态 | 我的 Tab → "服务状态" | 2 |

## 已知后端问题（已反馈 A 端）

1. `application.yaml` 的 `characterEncoding=utf8mb4` 导致 MySQL Connector/J 启动失败。
2. `docs/API.md` safety 响应字段与实现不符：文档 `hit/safetyMode`，实际 `redFlag/ruleId/level/message`。
3. `docs/API.md` 中 `POST /api/checkin/activity` 示例 `startTime` 用空格分隔，Jackson 实际只接受 T 分隔。
4. `POST /api/admin/demo/reset` 偶发 500 `Duplicate entry 'demo'`。
5. 本机 MySQL84 服务需手动启动；`D:\Data` 不可写时服务起不来。
6. `GET /api/user/export` 返回的 user 对象包含 `password`（BCrypt 哈希），建议后端导出时剔除敏感字段。
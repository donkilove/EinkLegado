# WebDav 同步 v5：同步提示与结果判定

> 状态：done · 日期：2026-11-30

## 目标

修掉「点同步提示已是最新、但数据其实同步回来了」的错配，并让所有同步入口共用同一套结果判定。

- G1：有变化时必须提示已同步，不论变化来自进度还是用户数据。
- G2：未完成时必须给可操作的原因，绝不说「已是最新」。
- G3：三个同步入口（启动 / 下拉刷新 / 同步按钮）判定一致。
- G4：写库异常不再被静默吞掉。

## 背景

用户报告（原话）：

> 我在书架页点击同步它告诉我已是最新。。。

承接 v4 的修复（新设备能拿到数据了），但用户仍然看到「已是最新」。

根因在提示层：`syncNow()` 用 `downloadAllBookProgress` 的返回值判断，
而该返回值**只统计书籍阅读进度**的变化数；`syncUserData()` 的结果在
`AppWebDav.downloadAllBookProgress` 内部被直接丢弃。

```kotlin
if (withUserData) syncUserData()   // 返回值丢弃
```

于是书源、分组、书签、阅读记录同步回来再多，那个数字仍是 0。

## 范围与非目标

### 范围内

**A. 新增 `SyncOutcome`**

| 字段 | 含义 |
|---|---|
| `progressBooks` | 阅读进度变化的书籍数 |
| `userDataItems` | 用户数据变化条数（`UserDataSync.Result.total`） |
| `completed` | 是否真的完成了一次同步 |
| `reason` | 未完成的原因 |

`messageKind()` 是纯函数，把结果映射到 8 种提示。

**B. `downloadAllBookProgress` 返回类型 `Int` → `SyncOutcome`**

接住 `syncUserData()` 的结果并计入 `userDataItems`。

**C. 统一入口**

新增 `AppWebDav.formatMessage(context, outcome)`，三个入口共用：

| 入口 | 提示策略 |
|---|---|
| 启动 | 只在「完成且有变化」时提示 |
| 书架下拉刷新 | 有变化**或**未完成时提示 |
| 书架「同步」按钮 | 总是提示 |

**D. 静默异常补日志**

`replaceLocal` 的分组/书源 `runCatching` 补 `onFailure`，带上「云端 N 条 / 计划新增 M 条」。

### 非目标

- 不改同步决策与合并语义（v4 已完成）。
- 不改 `UserDataSync.Result` 的字段。
- 不引入「同步进度条」等 UI 改造。

## 关键设计

### 为什么「未完成」不能复用一句话

把失败说成「已是最新」是本轮问题的本质：用户以为数据已对齐，实际一次请求都没成功。因此 8 种提示互相独立：

| 情况 | 提示 |
|---|---|
| 有变化 | 已同步 N 项 / 已同步 N 本书的阅读进度 |
| 确实无变化 | 已是最新 |
| 未配置 | 未配置 WebDAV |
| 网络不可用 | 网络不可用 |
| 开关关闭 | 阅读进度同步已关闭 |
| 被节流 | 刚同步过，请一分钟后再试 |
| 云端读不出 | 云端数据读不出来，已跳过以保护云端 |
| 异常 | 同步失败 |

### 为什么默认偏向「未完成」

`SyncOutcome()` 的默认 `completed = false`。宁可多提示一次失败，
也不能因为某处忘记赋值而把「什么都没做」当成「已是最新」。
单一测钉住这个默认值。

### 为什么只有进度变化时用旧文案

`sync_progress_done`（已同步 N 本书的阅读进度）比「已同步 N 项」更具体。
当 `userDataItems == 0` 时沿用旧文案，避免把纯进度同步说成笼统的「项」。

## 验收标准

- AC-1：只有用户数据变化（书籍进度为 0）时，提示「已同步」而非「已是最新」。
- AC-2：只有阅读进度变化时，提示沿用「已同步 N 本书的阅读进度」。
- AC-3：两者都无变化且完成时，提示「已是最新」。
- AC-4：未完成时无论计数是否为 0，都不得提示「已是最新」。
- AC-5：未配置 / 网络不可用 / 开关关闭 / 被节流 / 云端读不出 / 异常，各自提示不同文案。
- AC-6：`SyncOutcome` 默认构造的 `messageKind()` 为 `Failed`（默认偏向未完成）。
- AC-7：真实云端载荷能被正确解析出书源、分组、阅读记录（防止把「解析丢字段」误当成「合并没生效」）。
- AC-8：`gradlew :app:testAppDebugUnitTest` 全绿，用例数不少于 229。
- AC-9：文档门禁 `tools/check-docs.ps1` 退出码 0。

## 验收标准 ↔ 测试用例映射

| 验收标准 | 测试用例 | 位置 |
|---|---|---|
| AC-1 | `SyncOutcomeTest.只有用户数据变化也算有变化` | `app/src/test/java/io/legado/app/help/sync/` |
| AC-2 | `SyncOutcomeTest.只有进度变化也算有变化` | 同上 |
| AC-3 | `SyncOutcomeTest.两者都无变化且完成才提示已是最新` | 同上 |
| AC-4 | `SyncOutcomeTest.未完成时绝不提示已是最新` | 同上 |
| AC-5 | `SyncOutcomeTest` 中 5 个 reason 用例 | 同上 |
| AC-6 | `SyncOutcomeTest.默认构造视为未完成` | 同上 |
| AC-7 | `SyncPayloadParseTest`（5 用例，用真实载荷） | 同上 |
| AC-8 | 用例数 244 | 证据 `webdav-sync-v5-check.txt` |
| AC-9 | `pwsh -File tools/check-docs.ps1` 退出码 0 | 同上 |

## 数据流与接口变化

- 新增 `SyncOutcome`（含 `Reason` 与 `MessageKind` 枚举）。
- `AppWebDav.downloadAllBookProgress` 返回 `SyncOutcome`（原 `Int`）。
- 新增 `AppWebDav.formatMessage(context, outcome): String`。
- 新增 7 个字符串（`sync_now_items` / `_failed` / `_network_unavailable` / `_disabled` / `_throttled` / `_remote_unreadable`），仅在 `values` 与 `values-zh`。

## 边界情况与失败处理

- **节流导致的「未完成」**：用户主动点击传 `force = true` 不触发节流；隐式触发才可能返回 `Throttled`。
- **启动时的噪声**：启动入口只在「完成且有变化」时提示，避免每次开 App 弹一句。
- **中文文案未渲染验证**：模拟器为英文环境，`values-zh` 键名一致但未截图确认。
- **写库异常**：补日志但不改变控制流（仍是尽力而为；单条失败不影响其它类目）。

## 测试方案

- 纯函数：`SyncOutcome.messageKind()` 全分支。
- 解析回归：`SyncPayloadParseTest` 用真实云端载荷（含负数分组 ID 等边界）。
- 真机：三场景（只有用户数据变化 / 确实无变化 / 首轮全量）。
- 命令：`gradlew :app:testAppDebugUnitTest`；`gradlew assembleAppDebug`；`pwsh -File tools/check-docs.ps1`。

## 假设与风险

- 假设：`UserDataSync.Result.total` 能代表「用户数据的全部变化」。它累加 15 个类目的计数；
  `books` 的计数包含「更新已有」与「新增重建」两种，都算变化是合理的。
- 风险 1：**提示文案变多**。8 种提示对墨水屏的低信息密度界面是负担，但准确优于含蓄——误报「已是最新」的代价更高。
- 风险 2：**节流期间点按钮仍会真跑**（`force = true`），极端情况下用户连点会连发请求。已有 `syncing` 标志防并发。
- 回滚方案：`git revert`；无数据库结构变更。

## 变更记录

- 2026-11-30：初版。用户报告「点同步提示已是最新」，定位为提示只看单一计数。

## 决策记录
- 决策日期：2026-12-05（补记；实现完成于 2026-11-30，提交 `bb6ddff7e`）
- 决策：同步结果判定以 `SyncOutcome` 显式返回，三个入口（启动 / 下拉刷新 / 同步按钮）共用同一判定；写库异常不再静默吞掉。
- 理由：原实现以「是否有变更」推断结果，导致数据错配时误报「已是最新」，且异常被 catch 后无痕。
- 被放弃的备选：在各入口分别判断——三处逻辑必然漂移。
- 未达成的 AC：中文界面文案未截图核对（模拟器语言为英文；`values-zh` 中「已同步 %d 项」等键名一致但未在中文环境渲染验证）。见 `docs/evidence/webdav-sync-v5-check.txt` 第 [7] 节。

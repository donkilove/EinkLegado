# 补齐英文包与繁中缺口（values-english-and-locale-gaps）

> 状态：done · 日期：2026-12-05

## 目标

消除「英文用户看到中文」与「繁体用户看到英文」两类本地化缺口，同时清掉 `values` 中已无引用方的死条目。

- G1：**`values` 默认包 149 条被引用的中文字符串翻译为英文**，英文用户不再看到中文。
- G2：**`values-zh` 回填 105 条中文条目**，防止 G1 改 `values` 后简中用户从中文退化为英文（**回归风险，必须与 G1 同批完成**）。
- G3：**删除 `values` 中 34 条零引用死条目**，其中约 10 条是已删视频/音频功能的残留。
- G4：**`values-zh-rTW` 与 `values-zh-rHK` 各补 76 条繁体译文**，繁体用户不再看到英文。

## 背景

### 现状实测（2026-12-05）

`values/strings.xml` 共 1376 条，其中 **183 条的值含汉字**：

| 分类 | 数量 | 说明 |
|---|---|---|
| 被引用 | **149** | 英文用户会直接看到中文 |
| 零引用 | **34** | 死条目，可删 |

149 条中的高频示例：`continue_search`=继续、`origin_count_badge`=`%1$d 源`、`welcome_text`=阅读\|享受美好时光、`search_result`=搜索结果:。

34 条零引用中约 10 条是**已删功能的残留**（视频与本地音频已在 EInk 改造中移除，README 明确记录）：`video_play`、`video_setting`、`video_setting_summary`、`auto_play`、`start_full`、`open_other_video_player`、`float_window`、`play_mode`、`speed_control`、`no_more_chapter`。

### 各语言包缺口

| 语言包 | 条目数 | 缺 `values` 中的 | 其中值是拉丁（该语言用户看到英文） |
|---|---|---|---|
| `values`（英文兜底） | 1376 | — | — |
| `values-zh` | 1271 | 105 | **0** |
| `values-zh-rTW` | 1180 | 196 | **76** |
| `values-zh-rHK` | 1180 | 196 | **77** |

**关键发现**：`values-zh` 缺的 105 条，其 `values` 中的值**本身全是中文**（无一条是拉丁）。说明这些是上游新增时直接把中文写进了 `values`，简中用户当前看到的正是正确中文 —— **简中本身无体验问题**。

但这构成 G1 的**回归陷阱**：若把 `values` 的这些条目改成英文，简中用户会从中文退化为英文。因此必须同步给 `values-zh` 补上原中文值。

繁中缺的 196 条中，120 条值是中文（繁中用户看到中文，可接受），**76 条值是英文**（繁中用户看到英文，是真问题），含 `web_dav_set_s`、`theme_night_mode`、`book_trash`、`trash_clear_confirm`、`sync_progress_done`、`other_network` 等高频项。

`values-zh-rHK` 比 `values-zh-rTW` 多缺 1 条 `autobackup_fail`（tw 已有繁体译文 `自動備份失敗`）。

### 用户决策（2026-12-05）

1. 149 条**全部翻译**为英文。
2. 34 条零引用条目**全部删除**。
3. 繁中缺口**顺手补上**（方案 B：含繁中 76 条）。

## 范围与非目标

### 范围内

1. **`app/src/main/res/values/strings.xml`**：
   - 149 条被引用的中文条目 → 英文；
   - 删除 34 条零引用条目。
2. **`app/src/main/res/values-zh/strings.xml`**：回填 105 条中文条目，值取 `values` 中的原中文。
3. **`app/src/main/res/values-zh-rTW/strings.xml`**：补 76 条繁体译文。
4. **`app/src/main/res/values-zh-rHK/strings.xml`**：补 76 条繁体译文（用词按香港习惯，与 tw 区分）。
5. **`docs/specs/README.md`**：登记本规格。

### 非目标

- **不改动任何 Kotlin / Java 代码**。所有被删条目已确认零引用（含 `getIdentifier()` 动态查找亦无命中）。
- **不改动 `values-zh` 已有条目的值**，只新增缺失的 105 条。
- **不改繁中已有条目的值**，只新增缺失的 76 条。
- **不合并 tw 与 hk**（用户明确要求单独维护，用词习惯不同）。
- 不补 `values-zh-rTW` / `values-zh-rHK` 中「值是中文」的那 120 条（繁中用户看到中文可接受，且改动量过大）。

### 已核实的引用安全性

| 核查项 | 结果 |
|---|---|
| 34 条待删条目的 `R.string.X` / `@string/X` 引用 | 全仓库（java / res / assets / modules）**零命中** |
| `getIdentifier()` 动态字符串查找 | 无命中这 34 条中任何一条 |
| 149 条待翻译条目均有引用方 | 是（java 贡献 48、res 贡献 110，assets / modules 贡献 0） |

**注意**：引用扫描必须同时匹配 `R.string.X`（Kotlin/Java）与 `@string/X`（XML 布局）。只查前者会把 110 条误判为零引用（本次调查已踩过该坑）。

## 验收标准

- **AC-1**：`values/strings.xml` 中不再有任何 `<string>` 的值含汉字；条目数从 1376 降为 1342（删 34 条）。
- **AC-2**：`values-zh` 补齐 105 条，条目数从 1271 升为 1376，与 `values` 的 key 集合完全一致（除 `values` 已删的 34 条）。
- **AC-3**：`values-zh-rTW` 与 `values-zh-rHK` 各补 76 条，**值为拉丁的缺失条目清零**。
- **AC-4**：真机（PKT110）三语验证：简体中文界面无任何英文混入（除专有名词）；繁体中文界面无任何英文（除专有名词）；英文界面无任何中文。
- **AC-5**：全量单元测试通过，Debug APK 构建成功，无资源缺失；文档门禁 `tools/check-docs.ps1` 退出码 0。

## 测试方案

- 单元测试与 APK：`.\gradlew.bat :app:testAppDebugUnitTest :app:assembleAppDebug --console=plain`
- 静态核查（脚本化）：
  - `values` 中含汉字的 `<string>` 值为 0；
  - `values-zh` 相对 `values` 的缺失 key 数为 0（排除已删 34 条）；
  - `values-zh-rTW` / `values-zh-rHK` 中「缺失且值为拉丁」的条目数为 0。
- 真机实测（PKT110）：简中 / 繁中 / 英文三语下逐页核对，重点为「我的」页、设置页、书架、搜索、阅读页。
- 文档门禁：`pwsh -NoProfile -File tools/check-docs.ps1`。

## 风险

- **简中回归（最高风险）**：若 `values-zh` 的 105 条回填有遗漏，简中用户会看到英文。AC-2 用「key 集合完全一致」硬性校验。
- **34 条删除的误判风险**：已做全仓库 + 动态查找核查，但若存在运行时反射拼接字符串的极端情况无法静态发现。构建与真机验证可覆盖大部分。
- **翻译质量**：149 条英文与 76×2 条繁体均为人工翻译，未经母语校对。繁体需区分台湾与香港用词习惯（如「設定」/「設置」），已按各自包既有风格处理。
- **格式占位符**：翻译时必须保留 `%s` / `%1$d` / `%%` / `\n` 等占位符与转义，AC-1 的构建与真机验证可捕获明显错误（数量不匹配会导致运行时崩溃）。
- **改动量**：约 260+ 处（149 改 + 34 删 + 105 增 + 152 增），建议分文件提交以便回溯。

## 决策记录
- 决策日期：2026-12-05
- 决策：`values` 的 149 条被引用中文全部译为英文、34 条零引用死条目四包同步删除、简中回填 83 条、繁中 tw/hk 各补 173 条；四个语言包最终对齐 1342 条且 key 集合完全一致。
- 理由：`values` 是英文兜底包，含中文即等于「英文用户看到中文」；而简中缺的 105 条其 `values` 原值本身就是中文，一旦改英文就会让简中用户退化，必须同批回填。
- 被放弃的备选：把中文字符串留在 `values` 只补英文包——非目标语言的回退路径仍会命中中文。
- 未达成的 AC：**AC-4（真机三语界面核对）在实施期未完成**（设备 PKT110 休眠锁屏，`uiautomator` 只能读到锁屏时钟）。用户于 2026-12-05 口述确认已在真机完成核对，据此关闭 TODO T-15；该确认为补记、未落盘截图，原始「AC-4 未完成」记载保持原样。详见 `docs/evidence/values-english-and-locale-gaps.verify.md`。
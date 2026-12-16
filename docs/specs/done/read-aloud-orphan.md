# 清理朗读高亮渲染链孤儿代码（read-aloud-orphan）

> 状态：done · 日期：2026-12-15（归档 2026-12-16）

## 目标

清掉 `f1c6d7383` 移除朗读服务后残留的**朗读高亮渲染链**孤儿代码（T-18），同时**保住搜索高亮链路**。

2026-12-14 第 2 批移除朗读与在线 TTS 后核实：

- 唯一开启朗读高亮的入口 `TextPage.upPageAloudSpan()` **零调用**；
- `TextLine.isReadAloud` 恒为 `false`（只被 `upPageAloudSpan()` 与 `removePageAloudSpan()` 改写）；
- `TextPage.hasReadAloudSpan` 恒为 `false`；
- `TextPage.removePageAloudSpan()` 因 `!hasReadAloudSpan` 恒提前返回（空跑），但它有 8 处调用点（`TextPageFactory` 7 处 + `ReadBook.kt:333` 1 处）；
- `TextChapter.getNeedReadAloud()` 零调用；
- `TextLine.draw`（第 175 行）的下划线条件、`fastDrawTextLine` 的 `textAccentColor` 条件里 `isReadAloud` 恒假；
- `TextColumn.kt:51` / `TextHtmlColumn.kt:68` 的 `textLine.isReadAloud || isSearchResult` 中 `isReadAloud` 恒假。

**结论：朗读高亮整条链不可达，删除不影响任何现行能力。** 搜索高亮（`isSearchResult` / `searchResultColumnCount` / `textAccentColor` / `TextLine.invalidate`）必须原样保留。

## 范围与非目标

### 范围内（删除）

| 文件 | 删除内容 |
|---|---|
| `app/src/main/java/io/legado/app/ui/book/read/page/entities/TextPage.kt` | `var hasReadAloudSpan`（60）、`fun removePageAloudSpan()`（194-203）、`fun upPageAloudSpan(aloudSpanStart: Int)`（207-234） |
| `app/src/main/java/io/legado/app/ui/book/read/page/entities/TextLine.kt` | `var isReadAloud: Boolean` 及其 setter（60-69）；第 175 行条件里去掉 `isReadAloud \|\|`；第 198 行 `fastDrawTextLine` 的 `textColor` 三元改为只取 `ReadBookConfig.textColor` |
| `app/src/main/java/io/legado/app/ui/book/read/page/entities/TextChapter.kt` | `fun getNeedReadAloud(...)`（180-196）及其 kdoc（约 170-179） |
| `app/src/main/java/io/legado/app/ui/book/read/page/entities/column/TextColumn.kt` | 第 51 行条件去掉 `textLine.isReadAloud \|\|` |
| `app/src/main/java/io/legado/app/ui/book/read/page/entities/column/TextHtmlColumn.kt` | 第 68 行条件去掉 `textLine.isReadAloud \|\|` |
| `app/src/main/java/io/legado/app/ui/book/read/page/provider/TextPageFactory.kt` | 7 处 `?.removePageAloudSpan()`（102、110、124、132、143、151、154）去掉调用 |
| `app/src/main/java/io/legado/app/model/ReadBook.kt` | 333 行 `it.getPage(durPageIndex)?.removePageAloudSpan()` 去掉调用 |

### 非目标（保留，不动）

- **搜索高亮整条链**：`TextColumn.isSearchResult` / `TextHtmlColumn.isSearchResult` 的 setter（含其中的 `textLine.invalidate()`、`searchResultColumnCount++/--`）、`TextLine.searchResultColumnCount`、`TextLine.isSearchResult` 显示分支、`TextLine.draw` 的 `searchResultColumnCount > 0` 下划线、`TextLine.checkFastDraw()` 的 `searchResultColumnCount == 0`、`TextLine.invalidate()` / `invalidateSelf()` / `recycleRecorder()`、`TextPage.invalidate()` / `invalidateAll()` / `recycleRecorders()`。
- `ReadBookConfig.textAccentColor`（搜索高亮还在用；`fastDrawTextLine` 改用 `textColor` 后，它仍有 `TextColumn`/`TextHtmlColumn` 的 `isSearchResult` 分支使用）。
- 任何 `ReadBookConfig` 配置项（`textAccentColor` / `textAccentColorNight` / `textAccentColorEInk` 留在 `ReadBookConfig.kt`，它们属于搜索高亮/主题配置，且被同步域引用）。
- 不清理 `SyncPrefKeysTest.kt:95` 里的字符串字面量（`"readAloudByPage"` 等是同步域键表的历史项，属 `sync` 域，不在本任务范围）。
- 不改 `TextLine` 的 `invalidate()` 本身（搜索高亮 setter 仍调用它）。

## 验收标准

- **AC-1**：全仓（`app/src/main` + `app/src/test`）`git grep -n "isReadAloud\|hasReadAloudSpan\|upPageAloudSpan\|removePageAloudSpan\|getNeedReadAloud"` **无结果**（编译产物与文档除外）。
- **AC-2**：全仓不再有 `textLine.isReadAloud` / `textLine.textAccentColor` 三元表达式；`TextLine.draw` 第 175 行的下划线条件变为 `AppConfig.isEInkMode && searchResultColumnCount > 0`；`fastDrawTextLine` 的 `textColor` 恒为 `ReadBookConfig.textColor`。
- **AC-3**：搜索高亮链路完整无损——`git grep -n "isSearchResult\|searchResultColumnCount"` 仍有结果，且 `TextColumn`/`TextHtmlColumn` 的 `isSearchResult` setter 仍调用 `textLine.invalidate()`、维护 `searchResultColumnCount`；`TextLine.invalidate()` 仍存在并被调用。
- **AC-4**：全量单测通过（`.\gradlew.bat :app:testAppDebugUnitTest`，基线 385 用例 0 失败）。
- **AC-5**：程序编译通过（`.\gradlew.bat :app:compileAppDebugKotlin`）。
- **AC-6**：文档门禁通过（`pwsh -NoProfile -File tools/check-docs.ps1`）。
- **AC-7**：模拟器/真机阅读页**搜索高亮**仍正常显示（手动验证：搜索关键词跳转后命中文字高亮）。

## 验收标准 ↔ 测试用例映射

| 验收标准 | 验证方式 | 位置 |
|---|---|---|
| AC-1 | `git grep` 残留核查 | `docs/evidence/read-aloud-orphan-check.txt` |
| AC-2 | `git grep` + 代码 review | 同上 |
| AC-3 | `git grep` 搜索高亮链路存活核查 | 同上 |
| AC-4 | `.\gradlew.bat :app:testAppDebugUnitTest` | 同上 |
| AC-5 | `.\gradlew.bat :app:compileAppDebugKotlin` | 同上 |
| AC-6 | `pwsh -NoProfile -File tools/check-docs.ps1` | 同上 |
| AC-7 | 模拟器手动验证（搜索高亮）+ 截图 | `docs/evidence/read-aloud-orphan.verify.md` |

> 本任务**无新增可测逻辑**（纯删死代码），**不走 TDD 的 Red→Green**，改用既有测试回归 + 结构校验。与 T-19（`ruleReview` 移除）同样的处理方式。

## 数据流与接口变化

- **删除的公开成员**：`TextPage.hasReadAloudSpan`、`TextPage.removePageAloudSpan()`、`TextPage.upPageAloudSpan(Int)`、`TextLine.isReadAloud`、`TextChapter.getNeedReadAloud(...)`。
- **调用点调整**：`TextPageFactory` 7 处、`ReadBook.kt:333` 1 处调用去掉 `.removePageAloudSpan()`；`TextColumn`/`TextHtmlColumn`/`TextLine` 三处条件去掉 `isReadAloud` 项。
- **不改**任何对外接口、数据库 schema、序列化格式、配置键。
- 无数据迁移（朗读相关数据表已在 `f1c6d7383` 删除）。

## 边界情况与失败处理

1. **`TextLine.isReadAloud` 的 setter 副作用**：setter 里 `if (value) textPage.hasReadAloudSpan = true` 与 `invalidate()`——删除字段后该副作用一并消失，但 `isReadAloud` 恒为 `false`，不会触发 `invalidate()`，行为无变化。
2. **`TextLine.draw` 的下划线条件**：删除 `isReadAloud ||` 后为 `AppConfig.isEInkMode && searchResultColumnCount > 0` —— 与原先等价（`isReadAloud` 恒 false）。
3. **`TextLine.fastDrawTextLine` 的 `textColor`**：原为 `if (isReadAloud) textAccentColor else textColor`，恒走 `else`，改为直接 `ReadBookConfig.textColor`，行为等价。
4. **`TextPageFactory` 的 7 处调用**：原为 `it.getPage(x)?.removePageAloudSpan() ?: TextPage(...)`，`removePageAloudSpan()` 恒返回 `this` 且不改状态，去掉后 `it.getPage(x) ?: ...` 等价。
5. **`ReadBook.kt:333`**：`it.getPage(durPageIndex)?.removePageAloudSpan()` 是空操作（无副作用），直接删除该行；其余 `durChapterPos = ...` 等逻辑不动。

## 测试方案

- 框架：JUnit4（既有），运行命令 `.\gradlew.bat :app:testAppDebugUnitTest`。
- 无新增测试：纯删死代码，靠既有 385 用例回归 + 结构校验（`git grep`）。
- **搜索高亮回归**是重点：在模拟器上做一次「搜索 → 跳转 → 命中高亮」的手动验证（AC-7）并截图，确认删 `isReadAloud` 后搜索高亮的 `|| isSearchResult` 分支仍正常。

## 假设与风险

**假设**：
1. `isReadAloud` / `hasReadAloudSpan` 恒 `false`（唯一赋值方 `upPageAloudSpan()` 零调用）——2026-12-15 调查已确认。
2. `removePageAloudSpan()` 因 `!hasReadAloudSpan` 恒提前 return，去掉 8 处调用行为等价。
3. `TextLine.invalidate()` 仍被搜索高亮 setter 调用（不可删）——已确认。

**风险与回滚**：

| 风险 | 等级 | 说明 | 回滚 |
|---|---|---|---|
| 删除 `isReadAloud` 影响搜索高亮 | 低 | 搜索高亮走 `isSearchResult` 分支，与 `isReadAloud` 是 `\|\|` 并列，删除 `isReadAloud` 不动 `isSearchResult` | `git revert` 单提交 |
| `TextLine.invalidate()` 删错 | 低 | 已确认搜索高亮 setter 仍调用它，规格明确保留 | `git revert` |
| `fastDrawTextLine` 颜色改为恒 `textColor` 影响搜索高亮 | 低 | 搜索高亮的 `textAccentColor` 在 `TextColumn`/`TextHtmlColumn` 的 draw 里设置，不依赖 `fastDrawTextLine`（`fastDrawTextLine` 只在 `searchResultColumnCount == 0` 时走） | `git revert` |
| 其它位置仍引用被删成员导致编译失败 | 低 | 编译验证兜底 | `git revert` |

**回滚方案**：纯删代码变更，一次性提交，`git revert <commit>` 即可完整回滚。无数据库迁移、无不可逆操作。

## 变更记录

- 2026-12-15：初稿（M 档，纯删死代码）。

## 决策记录（完成后追加）

- 决策日期：2026-12-16
- 决策：删除朗读高亮渲染链（`hasReadAloudSpan` / `removePageAloudSpan` / `upPageAloudSpan` / `isReadAloud` / `getNeedReadAloud` + 3 处条件里的 `isReadAloud` + 9 处空操作调用），**完整保留搜索高亮链路**
- 理由：2026-12-14 第 2 批移除朗读服务后，`upPageAloudSpan()` 零调用使 `isReadAloud` 恒 `false`、`hasReadAloudSpan` 恒 `false`、`removePageAloudSpan()` 恒空跑；搜索高亮走 `isSearchResult` 分支，与 `isReadAloud` 是 `||` 并列，删 `isReadAloud` 不动 `isSearchResult`
- 被放弃的备选：保留 `isReadAloud` 字段让条件自然短路（行为等价但留死代码痕迹，`isReadAloud` 恒 false 会误导后人；用户决定删除）
- 未达成的 AC：无
- 与规格偏差：`TextPageFactory.kt` 的 `removePageAloudSpan` 实际 7 处（初稿写 8 处），已按实际删除
- 验证：编译通过、全量 385 用例 0 失败、残留 grep 为空、搜索高亮链路在 `git grep` 中存活、模拟器《序列：吃神者》搜索"2000"命中 1 条并显示红色高亮 + 下划线（截图 `read-aloud-orphan-1-search-highlight.png`）

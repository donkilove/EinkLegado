# 清理朗读高亮渲染链孤儿代码验证证据（read-aloud-orphan）

> 生成：2026-12-16 · 规格：docs/specs/done/read-aloud-orphan.md · 状态：完成
> 原始输出：`read-aloud-orphan-check.txt`

## AC ↔ 验证映射

| 验收标准 | 做法 | 结果 |
|---|---|---|
| AC-1 残留清零 | `git grep`（5 个符号） | ✅ 无结果 |
| AC-2 条件已简化 | `git grep` + 代码核查 | ✅ `isEInkMode && searchResultColumnCount > 0`；`textColor = ReadBookConfig.textColor` |
| AC-3 搜索高亮链路存活 | `git grep` 计数 + 路径核查 | ✅ `searchResultColumnCount` 7 处、`isSearchResult` 仍在、`TextLine.invalidate()` 仍在 |
| AC-4 全量单测 | `:app:testAppDebugUnitTest` | ✅ 385 用例 0 失败（与基线一致） |
| AC-5 编译 | `:app:compileAppDebugKotlin` | ✅ BUILD SUCCESSFUL |
| AC-6 文档门禁 | `check-docs.ps1` | ✅（见文末） |
| AC-7 模拟器搜索高亮 | 搜索"2000"→跳转→高亮 + 截图 | ✅ 红色高亮 + 下划线 |

## 无 TDD 的理由

本任务**无新增可测逻辑**（纯删死代码），按 persona「SDD→TDD」改用既有 385 用例回归 + 结构校验（`git grep`），与 T-19 同处理方式。

## 删除清单

| 文件 | 删除内容 |
|---|---|
| `TextPage.kt` | `hasReadAloudSpan`、`removePageAloudSpan()`、`upPageAloudSpan(Int)` |
| `TextLine.kt` | `isReadAloud` 字段与 setter；`draw` 下划线条件去 `isReadAloud \|\|`；`fastDrawTextLine` 的 `textColor` 三元改为 `ReadBookConfig.textColor` |
| `TextChapter.kt` | `getNeedReadAloud(...)` 及 kdoc |
| `TextColumn.kt` | 第 51 行条件去 `textLine.isReadAloud \|\|` |
| `TextHtmlColumn.kt` | 第 68 行条件去 `textLine.isReadAloud \|\|` |
| `TextPageFactory.kt` | 7 处 `?.removePageAloudSpan()`（原记载 8 处，实际 7 处） |
| `ReadBook.kt` | 333 行 `it.getPage(durPageIndex)?.removePageAloudSpan()`（空操作） |

## 保留（搜索高亮，未动）

- `TextLine.searchResultColumnCount`、`TextLine.isSearchResult` 分支、`TextLine.draw` 的 `searchResultColumnCount > 0` 下划线、`checkFastDraw()` 的 `searchResultColumnCount == 0`
- `TextColumn.isSearchResult` / `TextHtmlColumn.isSearchResult` 的 setter（含 `textLine.invalidate()` 与计数增减）
- `TextLine.invalidate()` / `invalidateSelf()` / `recycleRecorder()`、`TextPage.invalidate()` / `invalidateAll()` / `recycleRecorders()`
- `ReadBookConfig.textAccentColor` 及三个 accent 配置项

## 模拟器验证记录

AVD `eink_test`，`io.legado.app.debug` 3.26.121609（含 T-18 改动）。

1. 书架 →「全部」分组 →《序列：吃神者》→ 阅读页
2. 点中央开菜单 →「全文搜索」→ 输 `2000` → 命中 1 条（`第1章 暗世纪元，觉醒吃神者序列`）
3. 点结果跳转 → 正文中「2000」**红色高亮**，该行下方有**下划线**；底部显示「搜索结果: 1 / 当前章节 …」

截图：`read-aloud-orphan-1-search-highlight.png`

## 残余风险与后续

- 只验证了搜索高亮的「搜索结果」路径；「搜索菜单」的导航与 `TextColumn` / `TextHtmlColumn` 的 `isSearchResult` draw 分支走的是同一条链路（`searchResultColumnCount` + `isSearchResult`），已由代码核查覆盖。
- 真机（墨水屏 PKT110）未验证，仅模拟器。
- 无数据库迁移、无不可逆操作，`git revert` 可完整回滚。

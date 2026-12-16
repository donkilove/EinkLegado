# 翻页栏去掉「上一页 / 下一页」按钮验证证据（no-pager-buttons）

> 生成：2026-12-16 · 规格：docs/specs/done/no-pager-buttons.md · 状态：完成（1 项待真机线索）
> 原始输出：`no-pager-buttons-check.txt`
> 截图：`no-pager-buttons-1-shelf.png`、`-2-readconfig-page1.png`、`-3-readconfig-page2.png`

## AC ↔ 验证映射

| 验收标准 | 做法 | 结果 |
|---|---|---|
| AC-1 全应用翻页栏无按钮 | `showButtons` 默认 `false` + `init` 应用可见性 + 删 2 处 `= true` | ✅ |
| AC-2 无 `showButtons = true` | `git grep` | ✅ 无结果 |
| AC-3 换源弹窗可滑动翻页 | `attachHorizontalSwipe` 接线 + 代码复核 | ⚠️ 代码已接线，**模拟器未能实测**（单页） |
| AC-4 阅读设置弹窗可滑动翻页 | `attachHorizontalSwipe` 接线 + 模拟器实测 | ✅ `1 / 2` → `2 / 2 · 共 6 项` |
| AC-5 既有滑动翻页不回归 | 模拟器：书架 `1 / 2` → `2 / 2`；搜索 `1 / 94` → `2 / 94` | ✅ |
| AC-6 `showButtons` 默认 false 且断言通过 | `AboutPagerTest` | ✅ |
| AC-7 全量单测 | `:app:testAppDebugUnitTest` | ✅ 385 用例 0 失败 |
| AC-8 编译 + 文档门禁 | `compileAppDebugKotlin` + `check-docs.ps1` | ✅ |
| AC-9 模拟器验证 | 上述截图与界面文本 | ✅ |

## 无 TDD 的理由

本任务无新增可测逻辑（改默认值、删 2 行赋值、给 RecyclerView 挂一个不消费事件的手势监听），
按 persona「SDD→TDD」改用结构校验 + 既有 385 用例回归 + 模拟器实测。

## 调查纠正的 T-12 原描述

T-12 原文写「`EinkPager.init()` 统一 `showButtons = false`，实际只显示页码」。实际是：

- `PageBar.showButtons` 默认值 `true`（不是 false）；
- `SearchFragment.kt:333`、`ChangeBookSourceDialog.kt:159` 两处**显式** `showButtons = true`（来自 `68d9538c6`）；
- `PreferencePager`（设置页 / 阅读设置弹窗）**从未设** `showButtons` → 设置页一直显示按钮。

并且 `ChangeBookSourceDialog`、`MoreConfigDialog` 此前**没有任何滑动手势**——只去按钮会让它们无法翻页。已补上。

## 实现清单

| 文件 | 改动 |
|---|---|
| `ui/widget/PageBar.kt` | `showButtons` 默认 `true` → `false`；`init` 里按默认值应用 `tvPrev/tvNext.isVisible`（属性初始化不过 setter） |
| `ui/widget/HorizontalSwipe.kt`（新增） | `RecyclerView.attachHorizontalSwipe(onSwipe)`：判定同 `BaseActivity`（>屏宽 15% 且 \|dx\|>\|dy\|×1.5），只识别不消费事件 |
| `ui/book/search/SearchFragment.kt` | 删 `binding.pageBar.showButtons = true` |
| `ui/book/changesource/ChangeBookSourceDialog.kt` | 删 `binding.pageBar.showButtons = true`；加 `binding.recyclerView.attachHorizontalSwipe { pager?.onSwipe(it) }` |
| `ui/book/read/config/MoreConfigDialog.kt` | 加 `listView.attachHorizontalSwipe { pager?.moveBy(it) }` |

**保留**（非目标）：`PageBar.showButtons` 属性本身、`onPageChange`、`tvPrev/tvNext` 创建代码、`EinkPager:121` / `ChapterListFragment:90` 的 `showButtons = false`（现为冗余但表达意图）、所有既有滑动链路。

## 未达成 / 未覆盖

- **AC-3 换源弹窗的滑动未在模拟器实测**：该环境只有 1 个书源，换源搜索只出 1 条结果 → 单页 → 翻页栏自动隐藏（`PageBar.update` 当 `pageCount <= 1` 置 GONE）。代码与阅读设置弹窗用的是**同一个 `attachHorizontalSwipe` 助手**（后者已实测通过），且接线与 `EinkPager.onSwipe` 与其它已验证页面一致。建议下次在有多书源的环境补一次实测。

## 残余风险与后续

- 换源弹窗滑动的实机验证待补（见上）。
- 真机（墨水屏 PKT110）未验证，仅模拟器。
- 无数据库迁移、无不可逆操作，`git revert` 可完整回滚。

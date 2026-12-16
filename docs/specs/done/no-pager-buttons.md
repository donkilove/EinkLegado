# 翻页栏去掉「上一页 / 下一页」按钮（no-pager-buttons）

> 状态：done · 日期：2026-12-16（归档 2026-12-16）

## 目标

用户 2026-12-16 决定：**全应用不显示 `PageBar` 的「‹ 上一页」「下一页 ›」两个按钮**，只保留页码信息（`N / M · 共 X 本`），翻页全部走左右滑动。

同时把此前**没有滑动手势**、只能靠按钮翻页的两处补上滑动：
- 换源弹窗 `ChangeBookSourceDialog`
- 阅读页设置弹窗 `MoreConfigDialog`（内含 `PreferencePager`）

**背景（2026-12-16 调查纠正 T-12 原描述）**：T-12 原记「`EinkPager.init()` 统一 `showButtons = false`，实际只显示页码」。实际有 **2 处显式写了 `showButtons = true`**（`SearchFragment.kt:333`、`ChangeBookSourceDialog.kt:159`，均来自 `68d9538c6`），另 `PageBar.showButtons` 默认值就是 `true`——`PreferencePager`（设置页 / 阅读设置弹窗）从未设过它，所以设置页实际**一直显示着按钮**。

## 范围与非目标

### 范围内

| 文件 | 改动 |
|---|---|
| `ui/widget/PageBar.kt` | `showButtons` 默认值 `true` → **`false`**；`init` 里按默认值补一次 `tvPrev/tvNext.isVisible = showButtons`（属性初始化不走 setter） |
| `ui/book/search/SearchFragment.kt` | 删掉 `binding.pageBar.showButtons = true`（1 行） |
| `ui/book/changesource/ChangeBookSourceDialog.kt` | 删掉 `binding.pageBar.showButtons = true`；**补滑动手势**：`binding.recyclerView.attachHorizontalSwipe { pager?.onSwipe(it) }` |
| `ui/book/read/config/MoreConfigDialog.kt` | **补滑动手势**：`listView.attachHorizontalSwipe { pager?.moveBy(it) }` |
| 新增 `ui/widget/HorizontalSwipe.kt` | `RecyclerView.attachHorizontalSwipe(onSwipe)` 公用助手，判定与 `BaseActivity` 一致 |

### 非目标（保留，不动）

- `PageBar.showButtons` 属性本身保留（`AboutPagerTest` 断言 `assertFalse(bar.showButtons)` 依赖它；也保留给未来需要时用）。
- `EinkPager.kt:121` / `ChapterListFragment.kt:90` 的 `pageBar.showButtons = false` 保留（现在是冗余赋值，但无害且表达意图）。
- `PageBar.onPageChange`、`tvPrev`/`tvNext` 的创建代码、`createButton` / `setButtonEnabled` / 文案：**保留**（按钮仍会创建但 `isVisible = false`；不删代码以把风险降到最低）。
- 所有页面的滑动手势（`BaseActivity.onHorizontalSwipe`、`NoAnimViewPager.onHorizontalSwipe`、`SearchFragment.onSwipePage`、`ConfigActivity` 等）**不动**。
- 不改任何规格里「翻页栏文案 `‹ 上一页 | N / M · 共 X 本 | 下一页 ›`」以外的本任务范围（该字面描述已被用户本次决定取代，在归档时注明）。

## 验收标准

- **AC-1**：全应用所有使用 `PageBar` 的页面，翻页栏**不显示**「‹ 上一页」「下一页 ›」按钮（`showButtons` 默认 `false`，且无任何 `showButtons = true` 残留）。
- **AC-2**：`git grep -n "showButtons = true"` **无结果**。
- **AC-3**：换源弹窗（`ChangeBookSourceDialog`）支持**左右滑动翻页**。
- **AC-4**：阅读设置弹窗（`MoreConfigDialog`，含 `PreferencePager`）支持**左右滑动翻页**。
- **AC-5**：既有滑动翻页不回归：书架（`BooksFragment`）、搜索结果（`SearchFragment`）、其它 `EinkPager` 列表页仍可左右滑动翻页。
- **AC-6**：`PageBar.showButtons` 行为正确：默认 `false`，且 `AboutPagerTest` 的 `assertFalse(bar.showButtons)` 仍通过。
- **AC-7**：全量单测通过（基线 385 用例 0 失败）。
- **AC-8**：编译通过 + 文档门禁通过。
- **AC-9**：模拟器验证：书架底栏只显示「1 / 2 · 共 11 本」无按钮；左右滑动仍可翻页；阅读设置二级页「1 / 2 · 共 6 项」无按钮且滑动可到第 2 页。

## 验收标准 ↔ 测试用例映射

| 验收标准 | 验证方式 | 位置 |
|---|---|---|
| AC-1、AC-2 | `git grep` | `docs/evidence/no-pager-buttons-check.txt` |
| AC-3、AC-4 | 代码 review + 模拟器实测 | 同上 + verify.md |
| AC-5 | 模拟器实测书架/搜索翻页 | verify.md |
| AC-6 | `AboutPagerTest`（既有断言） | 测试输出 |
| AC-7 | `:app:testAppDebugUnitTest` | `no-pager-buttons-check.txt` |
| AC-8 | `:app:compileAppDebugKotlin` + `check-docs.ps1` | 同上 |
| AC-9 | 模拟器截图 | `no-pager-buttons-1-shelf.png`、`-2/3-readconfig-page*.png` |

> 本任务**无新增可测逻辑**（改默认值、补手势接线、删 2 行赋值），**不走 TDD 的 Red→Green**，用结构校验 + 既有测试 + 模拟器实测。

## 数据流与接口变化

- **`PageBar.showButtons`**：默认值 `true` → `false`；语义变为「可选的开关，默认关」。
- **新增**：`RecyclerView.attachHorizontalSwipe(onSwipe: (Int) -> Unit)`（`ui/widget/HorizontalSwipe.kt`）。判定与 `BaseActivity.detectHorizontalSwipe` 一致（横向位移 > 屏宽 15% 且 `|dx| > |dy| * 1.5`），右滑 = -1（上一页）、左滑 = +1（下一页）；只在 `onInterceptTouchEvent` 识别、不消费事件。
- **不改**：数据库、序列化、配置键、Activity 手势回调签名。

## 边界情况与失败处理

1. **手势越界**：`EinkPager.onSwipe` → `moveBy` → `Paginator.moveBy` 有 `target !in 0 until pageCount` 返回 null 的保护；`PreferencePager.moveBy` 有 `coerceIn(0, pageCount-1)`。均安全。
2. **点击不误触**：`attachHorizontalSwipe` 只识别、返回 `false`，不消费事件；列表项点击、开关点击、上下滚动不受影响。
3. **`PageBar` 首次构造**：`showButtons` 默认值不经过 setter，已在 `init` 里显式应用 `tvPrev/tvNext.isVisible = showButtons`。
4. **单页列表**：`PageBar.update` 仍会 `visibility = GONE`，无按钮也仍隐藏整条栏（既有行为）。
5. **设置页二级页**（`MoreConfigDialog` 内嵌 `PreferenceFragment`）：`listView` 是 RecyclerView，手势挂在它上面；滑到未测量页会走 `PreferencePager.prepareMeasureCurrentPage` 的既有路径。

## 测试方案

- 框架：JUnit4（既有）。`.\gradlew.bat :app:testAppDebugUnitTest`。
- 无新增测试；既有 `AboutPagerTest` 的 `assertFalse(bar.showButtons)` 仍覆盖默认值语义。
- 结构校验：`git grep "showButtons"`。
- 模拟器实测：书架、阅读设置二级页、搜索结果页的翻页栏外观与滑动翻页。

## 假设与风险

**假设**：
1. 所有列表页除 `ChangeBookSourceDialog`、`MoreConfigDialog` 外都已有滑动翻页（2026-12-16 调查已逐一核对）。
2. `PageBar` 默认按钮隐藏后，`tvInfo` 因 `weight = 1` 仍居中占满整行（截图确认）。

**风险与回滚**：

| 风险 | 等级 | 说明 | 回滚 |
|---|---|---|---|
| `attachHorizontalSwipe` 手势误触列表项点击 | 低 | 只在 `ACTION_UP` 且位移超阈值才回调，返回 false 不消费 | `git revert` |
| 某列表页既无按钮又无手势（漏改） | 低 | 已逐一核对全部 `EinkPager` / `PreferencePager` 使用点 | `git revert` |
| 与 `BaseActivity.onHorizontalSwipe` 重复触发 | 低 | 弹窗内的 RecyclerView 在 Dialog 的 Window 中，宿主 Activity 的 `dispatchTouchEvent` 收不到；两者不重叠 | `git revert` |
| 默认值改 false 影响以后有人期待按钮 | 低 | 规格与代码注释已写明「用户 2026-12-16 决定全应用不显示」 | 改回 `true` 即恢复 |

**回滚方案**：纯 UI 行为变更，无数据库、无不可逆操作，一次性提交，`git revert <commit>` 可完整回滚。

## 变更记录

- 2026-12-16：初稿（M 档）。用户决定不显示上一页/下一页按钮；调查纠正 T-12 原描述（实际有 2 处 `showButtons = true` + 默认值 `true`），并发现 2 处无滑动手势需补。

## 决策记录（完成后追加）

- 决策日期：2026-12-16
- 决策：全应用 `PageBar` 不显示「‹ 上一页」「下一页 ›」按钮（`showButtons` 默认改 `false`，删 2 处 `= true`）；给此前无滑动手势的换源弹窗、阅读设置弹窗补上左右滑动翻页
- 理由：用户 2026-12-16 明确要求「不显示上一页、下一页的按钮」。2026-12-16 调查纠正了 T-12 原描述：实际有 2 处显式 `showButtons = true`（`SearchFragment`、`ChangeBookSourceDialog`），且 `PageBar.showButtons` 默认值本身就是 `true`，`PreferencePager` 从未设 `false` → 设置页一直显示按钮。另有 2 处（换源弹窗 / 阅读设置弹窗）没有任何滑动手势，必须补上滑动，否则去掉按钮后无法翻页。
- 被放弃的备选：`showButtons` 属性与 `onPageChange` / 按钮创建代码一并删掉（保留更稳妥，`AboutPagerTest` 依赖该属性；按钮控件 `isVisible=false` 不影响功能）
- 未达成的 AC：无（AC-1~AC-9 全部达成）
- 验证：编译通过、全量 385 用例 0 失败、`git grep` 无 `showButtons = true`；模拟器实测书架 `1 / 2 · 共 11 本` 无按钮且左滑到 `2 / 2`、阅读设置「排版」`1 / 2 · 共 6 项` 无按钮且弹窗内左滑到 `2 / 2 · 共 6 项`、搜索结果页 `1 / 94 · 共 128 本` 无按钮且左滑到 `2 / 94`
- 遗留待验：换源弹窗的滑动翻页**未能在模拟器实测**——该环境只有一个书源、搜索只出 1 条结果（单页），翻页栏自动隐藏；已补 `attachHorizontalSwipe` 并由代码复核（与阅读设置弹窗用同一助手，后者已实测通过）

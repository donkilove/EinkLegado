# 剩余高频列表分页补齐与墨水屏视觉收尾（eink-paging-and-polish）

> 状态：done · 日期：2026-12-02

## 目标

补齐应用内剩余高频滚动列表的 `EinkPager` v2 翻页能力，统一 4 个既有管理页的等高缓存加速，并统一全应用弹窗边框风格与清理尾部残留的原生 `PopupMenu`。

- G1：**搜索结果、换源弹窗、阅读记录全面接入 `EinkPager` v2**：消除最后三处高频列表的上下滚动残影；换源弹窗支持点击翻页按钮与直达当前源；搜索结果流式增量返回时保住当前页码不跳回第 1 页。
- G2：**4 个管理页开启等高容量缓存**：书源管理、替换净化、TXT 目录规则、字典规则接入 `uniformItemHeight = true` 与独立 `cacheKey`，翻页与筛选后首帧直出。
- G3：**全应用弹窗边框统一为纯黑/纯白高对比实线**：将 `bg_eink_border_dialog`、`bg_eink_border_top`、`bg_eink_border_bottom` 边框色由淡灰 `@color/divider` 升级为 `@color/primaryText`，与 `EinkPopupMenu` 保持一致的墨水屏纸感美学。
- G4：**清零剩余 `PopupMenu` 与死代码**：发现/订阅模块 4 处适配器改用 `EinkPopupMenu`，删除 `ReadMenu` 已废弃的 `sourceMenu` 字段。

## 范围与非目标

### 范围内

1. **新增 `EinkPager` v2 接入（3 处）**：
   - 搜索结果页：`fragment_book_search.xml`、`SearchFragment.kt`、`MainActivity.kt`（转发搜索 Tab 左右滑动）、`SearchActivity.kt`（转发左右滑动）。
   - 换源弹窗：`dialog_book_change_source.xml`、`ChangeBookSourceDialog.kt`（接入 `EinkPager` + 启用 `pageBar.showButtons = true` + 顶/底/当前源定位适配分页）。
   - 阅读记录页：`activity_read_record.xml`、`ReadRecordActivity.kt`（接入 `EinkPager` 等高缓存 + `onHorizontalSwipe`）。
2. **既有管理页补开等高缓存（4 处）**：
   - `BookSourceActivity.kt`（`cacheKey = "book_source"`）
   - `ReplaceRuleActivity.kt`（`cacheKey = "replace_rule"`）
   - `TxtTocRuleActivity.kt`（`cacheKey = "txt_toc_rule"`）
   - `DictRuleActivity.kt`（`cacheKey = "dict_rule"`）
3. **弹窗边框视觉统一与尾部菜单收尾**：
   - `bg_eink_border_dialog.xml`、`bg_eink_border_top.xml`、`bg_eink_border_bottom.xml`
   - `MaterialValueHelper.kt`（`filletBackground` 在墨水屏模式下叠加 1dp `primaryTextColor` 实线边框与 4dp 圆角）、`AndroidAlertBuilder.kt`、`DialogExtensions.kt`、`BaseDialogFragment.kt`、`styles.xml`（彻底清除全应用弹窗的 `FLAG_DIM_BEHIND` / `backgroundDimEnabled` 灰暗遮罩，与 `EinkPopupMenu` 视觉完全一致）
   - `ExploreAdapter.kt`、`RssAdapter.kt`、`RssSourceAdapter.kt`、`RuleSubAdapter.kt`、`ReadMenu.kt`

### 非目标

- 不改动 `EinkPager` / `PageFitCalculator` 核心算法与 WebDAV 同步逻辑。

## 验收标准

- **AC-1**：搜索结果页、换源弹窗、阅读记录均绑定 `EinkPager` 与 `PageBar`，禁止垂直滚动，支持翻页浏览；搜索结果在增量到达时保住当前页码。
- **AC-2**：书源管理、替换净化、TXT 目录规则、字典规则 4 页均开启 `uniformItemHeight = true` 与独立 `cacheKey`。
- **AC-3**：`bg_eink_border_dialog/top/bottom.xml` 统一采用 `@color/primaryText` 1dp 实线边框；业务代码中除 `EinkPopupMenu` 与 `SelectActionBar` 容器外 `PopupMenu(` 彻底清零；`ReadMenu.sourceMenu` 已删除。
- **AC-4**：全量单元测试（208+ 用例）通过，Debug APK 构建成功，PKT110 真机实测搜索翻页、阅读记录与书源页正常无崩溃，文档门禁 `tools/check-docs.ps1` 退出码 0。

## 测试方案

- 单元测试与 APK：`.\gradlew.bat :app:testAppDebugUnitTest :app:assembleAppDebug --console=plain`
- 静态核查：验证业务侧无遗漏 `PopupMenu(` 与 3 个边框 XML 均使用 `@color/primaryText`。
- 真机实测（PKT110）与文档门禁 `pwsh -NoProfile -File tools/check-docs.ps1`。

## 决策记录
- 决策日期：2026-12-05（补记；实现完成于 2026-12-02，提交 `68d9538c6`）
- 决策：搜索结果、换源弹窗、阅读记录三处最后的滚动列表接入 `EinkPager` v2；4 个管理页开启等高容量缓存；弹窗边框由淡灰统一升级为 `@color/primaryText` 纯黑实线。
- 理由：这三处是剩余的高频滚动场景；边框色不统一在墨水屏上表现为「灰框 vs 黑框」两种视觉层级，与纸感美学冲突。
- 被放弃的备选：只改列表不改边框——视觉不统一仍会被感知。
- 未达成的 AC：无。实测 229 本搜索结果分页 1/58 → 2/58 瞬时翻页且悬浮钮零遮挡。见 `docs/evidence/eink-paging-and-polish.verify.md`。

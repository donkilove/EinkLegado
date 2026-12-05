# 墨水屏公共分页引擎 v2：零闪屏、零定时器、瞬时翻页

> 状态：done · 日期：2026-12-01

## 目标

彻底重构公共分页组件（`EinkPager` / `PreferencePager` / `Paginator`），消除「能明显感觉到软件还在分页」的延迟与「第二页的书一闪而过在墨水屏留残影」的缺陷，并一次性修复现行分页器中的 5 个已知 BUG。

- G1：**零闪屏、零残影**：在绘制到屏幕之前（`OnPreDrawListener`）完成精准裁切并拦截溢出帧，本该在下一页的条目与多余的翻页栏 **0 像素触达墨水屏**。
- G2：**极速响应，消除定时器空等**：彻底移除 `120ms + 3 × 180ms` 的 `postDelayed` 轮询，改由 `OnPreDrawListener` + 同步 Adapter 提交精确驱动，首次测量耗时从 ~960ms 降至 1 帧（~16ms）；缓存命中后 **0 帧拦截、瞬时渲染**。
- G3：**等高列表一次校准、跨切页复用**：书架、目录、缓存、回收站全部启用等高模式并按 `(cacheKey, width, availHeight)` 缓存每页条数；切换书架分组、刷新列表、翻页均无需重测。
- G4：**不丢页码、无并发串台**：后台数据刷新默认保住当前页码（仅超界时钳回末页）；所有测量状态受单调递增 `generation` 保护且在视图销毁时自动摘除，彻底消除过期回调串台。
- G5：**全量修复既有缺陷**：修复 `paddingTop` 双扣、`PreferencePager` `childCount == 0` 误判每页 1 条、`recalibrate()` 漏恢复分组、最小每页条数写死 3 条导致的屏幕外裁切。

## 背景

用户真机反馈与代码审计定位出旧分页的三大根因：

| 现象 | 代码位置 | 根因 |
|---|---|---|
| 运行慢，明显感到「还在分页」 | `EinkPager.kt:47-58, 216-304` | 每次加载与翻页强制走 `120ms + 3×180ms`（必要时两轮共 ~960ms）的 `postDelayed` 空等；`DiffRecyclerAdapter` 走后台线程 `AsyncListDiffer` 放大异步窗口 |
| 第二页的书一闪而过、墨水屏留印记 | `EinkPager.kt:47, 215`、`PreferencePager.kt:45-56` | 先把 40 条（或全部设置项）直接渲染到可见屏幕并强制显示 `PageBar`，等半秒后再把超出的条目和 `PageBar` 擦掉 |
| 并发串台 / 跳回第 1 页 / 偶发每页 1 条 / 底部裁切 | `EinkPager.kt:219, 230`、`Paginator.kt:24, 68`、`PreferencePager.kt:89, 125` | 定时回调不取消、`setAll` 强制归零页码、`child.bottom` 与双扣 `paddingTop` 比较、`childCount == 0` 落入 `fit = 1`、`MIN_PAGE_SIZE = 3` 强塞溢出项 |

## 范围与非目标

### 范围内

1. **分页切片内核**：`app/src/main/java/io/legado/app/utils/Paginator.kt`
   - `MIN_PAGE_SIZE` 从 `3` 修正为 `1`（避免大字号/横屏只放得下 1~2 项时强塞溢出）。
   - `setAll(items, resetPage: Boolean = false)`：默认**保留当前页码**（数据缩短时安全钳制到末页），并支持区分「保留既有均匀容量」与「重置变高页边界」；新增 `isPageMeasured(pageIndex)` 与 `replaceAllKeepingUniform(items, resetPage)`。
   - 抽出纯函数容量计算器 `PageFitCalculator`（根据 `childBottoms`、`availBottom`、`fullBottom`、`totalItems`、`pageStart`、`pageBarHeight`、`columns` 一次性算出精准 `perPage` 与是否需要 `PageBar`），不依赖 Android View 即可全分支单测。
2. **同步提交能力**：`app/src/main/java/io/legado/app/base/adapter/DiffRecyclerAdapter.kt`
   - 新增 `setItemsSync(items: List<ITEM>?)`：供分页场景主线程同步提交单页数据（6~20 条耗时 `< 0.3ms`），彻底消除 `AsyncListDiffer` 后台线程异步回流导致的闪烁窗口；不改变非分页页面既有 `setItems()` 行为。
3. **公共列表分页器**：`app/src/main/java/io/legado/app/ui/widget/EinkPager.kt`
   - 彻底删除全部 `postDelayed` 轮询常量与递归定时器（`INITIAL_PAGE_SIZE=40` 探针、`MEASURE_ROUNDS=3`、`180ms`、`120ms`）。
   - 引入 **`OnPreDrawListener` 绘制前拦截**：
     - 排版完成、像素上屏前检查 `child.bottom` 与是否需要 `PageBar`（离线 `pageBar.measure()` 预扣高度，绝不把 `PageBar` 强行闪显）；
     - 若需裁切，当场提交精准切片与 `PageBar` 状态并 **`return false` 取消本次绘制**（最多连续拦截 2 帧防死锁）；下一帧直接画出最终页面。
   - 引入 **`PageCapacityCache`**（按 `(cacheKey, width, availHeight)` 缓存等高列表的实测 `perPage`）：
     - 书架分组切换、页面重建、返回书架时命中缓存直接以精准条数首帧出图，**0 拦截、0 重测**。
   - 翻页（`moveBy` / `moveTo`）：
     - 等高模式（`uniformItemHeight = true`）或已测量过的页直接同步切片，**0 测量、1 帧翻页**；
     - 仅变高模式首次访问未测过的页时挂载一次 `OnPreDrawListener` 零闪屏测量。
   - 生命周期安全：视图 `onViewDetachedFromWindow` 时自动移除 `OnPreDrawListener` 与 `OnLayoutChangeListener`，防止泄漏与僵尸回调。
4. **公共设置分页器**：`app/src/main/java/io/legado/app/ui/widget/PreferencePager.kt`
   - 同样接入 `OnPreDrawListener` 零闪屏拦截（不再先画一帧全部设置项再隐藏）。
   - 修复 `childCount == 0` 误判 `fit = 1` 的 BUG（子项未就绪时不提交、等待布局就绪）。
   - 修复 `recalibrate()` 漏恢复 `groups.isVisible = true` 的 BUG。
   - 修复重复 `bind()` 叠加注册 `OnLayoutChangeListener` 及视图 detach 后泄漏。
   - 按 `(prefCount, width, availHeight)` 或页面逐页边界避免「含分类标题的页」与「无分类标题的页」溢出：每页单独按实际可见项高度切分（真正支持不同页含不同数量分类标题）。
5. **调用方对齐**（小改动，仅切同步提交与启用等高缓存）：
   - `BooksFragment.kt`：启用 `uniformItemHeight = true`、`cacheKey = "bookshelf"`，改用 `booksAdapter.setItemsSync(items)`，后台刷目录时不再把用户踢回第 1 页。
   - `ChapterListFragment.kt`：启用 `cacheKey = "chapter_list"`，改用 `adapter.setItemsSync(items)`。
   - `CacheActivity.kt`：启用 `cacheKey = "cache_list"`，改用 `adapter.setItemsSync(items)`。
   - `BookTrashActivity.kt`：启用 `uniformItemHeight = true`、`cacheKey = "book_trash"`。
   - `BookSourceActivity.kt` / `ReplaceRuleActivity.kt` / `DictRuleActivity.kt` / `TxtTocRuleActivity.kt`：自动享受零闪屏、零定时器重构，无需改业务逻辑。

### 非目标

- 不改阅读正文翻页引擎（`ReadView` / `PageView` / `TextChapterLayout`）。
- 不改 `PageBar` 的交互形态与左右滑动手势判定阈值。
- 不改变任何业务数据排序、筛选或分组逻辑。

## 关键设计

### 1. 为什么 `OnPreDrawListener` 能彻底消灭墨水屏残影

```text
旧方案（闪屏 + 960ms 卡顿）：
  setAll(40条) → [画到墨水屏：第8本书半截露出 + 翻页栏闪现]
               → postDelayed(120ms) → 测3轮(360ms) → 裁成7条
               → [再画一次：擦掉第8本书，底部留下残影]

新方案（0像素闪屏 + 1帧完成）：
  setAll(数据)
    ├─ 命中容量缓存(如书架切分组) → 直接切7条 → [首帧直接画干净的7条，0ms]
    └─ 首次未命中 → 挂 OnPreDrawListener → Layout排版完成、尚未画任何像素
                  → 发现第8本超界(离线预扣PageBar高度) → 当场同步切7条 + 更新PageBar
                  → return false（取消这一帧绘制，第8本0像素上屏！）
                  → 下一帧(~16ms)直接画出最终7条 + PageBar，移除监听
```

### 2. 离线预扣 `PageBar` 高度，彻底消除单页列表「翻页栏闪现」

- 测量时绝不强行把 `pageBar.visibility = View.VISIBLE`。
- 若当前 `pageBar` 隐藏，通过 `pageBar.measure(AT_MOST width, UNSPECIFIED)` 离线量出它的真实高度 `barH`（通常约 48dp）：
  - 先用完整高度 `fullBottom = recyclerView.height - recyclerView.paddingBottom` 检查本页剩余全部条目是否都能放下：
    - **全放得下**：总页数 = 1，`pageBar` 保持 `GONE`（从未闪现），直接 `return true` 当帧出图！
    - **放不下**：扣除 `barH` 得到 `bottomWithBar = fullBottom - barH`，精确统计 `child.bottom <= bottomWithBar` 的条数，一步给出最终 `perPage` 并显示 `pageBar`，`return false` 下一帧干净出图。

### 3. `BooksFragment` 保留当前页码 vs 主动切分组/搜索重置页码

- `setAll(items)` 默认 `resetPage = false`：当用户在书架第 2 页停留时，后台目录刷新或 WebDAV 同步更新某本书的状态，列表刷新后**依然稳稳停在第 2 页**（若书被删导致总页数减少，自动钳到最后一页）。
- `setAllAndRecalibrate(items)`（搜索关键词变化、切换排序、切换书源筛选等语义）显式传 `resetPage = true`，回到第 1 页。

### 4. 安全防死锁保护

- `OnPreDrawListener` 每次测量周期最多连续拦截 **2 帧**（`MAX_SUPPRESSED_FRAMES = 2`）；达到上限立即放行绘制（`return true`）并摘除监听，保证任何极端布局下绝不会出现白屏卡死。

## 验收标准

- AC-1：**零定时器**：`EinkPager.kt` 与 `PreferencePager.kt` 中不存在任何 `postDelayed`、`MEASURE_ROUNDS`、`180L`、`120L` 延时轮询代码。
- AC-2：**纯函数容量计算准确**：`PageFitCalculator` 正确处理以下全部场景——全放得下（不扣 `PageBar` 且无需分页）、超出需分页（精确预扣 `PageBar` 高度）、`paddingTop > 0` 不双扣、单页仅容 1~2 条不强塞 3 条、多列向下取整。
- AC-3：**不把用户踢回第 1 页**：`Paginator.setAll(items)` 默认保留当前页码，数据量变小时安全钳回末页；`setAll(items, resetPage = true)` 回到第 0 页；`MIN_PAGE_SIZE = 1`。
- AC-4：**零闪屏绘制前拦截**：Robolectric 测试验证在 `EinkPager` 与 `PreferencePager` 首次布局溢出时，`OnPreDrawListener` 首次返回 `false` 并立即完成切片，`PageBar` 无需提前闪显，最多拦截 2 帧后放行；视图 detach 时自动清理监听器。
- AC-5：**容量缓存复用**：等高列表首次校准后写入 `PageCapacityCache`，同 `(cacheKey, width, availHeight)` 下新实例（如切换书架分组）直接以精准条数首帧渲染，无需二次拦截。
- AC-6：**设置页 BUG 清零**：`PreferencePager` 在 `childCount == 0` 时不提交 `fit = 1`；`recalibrate()` 正确恢复分类容器可见性；含多个分类标题的设置页翻页不溢出。
- AC-7：**同步提交不破既有行为**：`DiffRecyclerAdapter.setItemsSync` 同步更新 `getItems()` / `itemCount` 且不破坏原有 `setItems()` 异步路径。
- AC-8：**真机实测通过**：手机（PKT110）安装实测书架翻页、切换分组、目录定位当前章、设置页翻页——肉眼无「第二页条目一闪而过」、无翻页卡顿、无崩溃。
- AC-9：`./gradlew.bat :app:testAppDebugUnitTest`、`./gradlew.bat :app:assembleAppDebug` 全绿，`pwsh -NoProfile -File tools/check-docs.ps1` 退出码 0。

## 验收标准 ↔ 测试用例映射

| 验收标准 | 测试用例 | 位置 |
|---|---|---|
| AC-1 | 源码检索确认 `EinkPager.kt` / `PreferencePager.kt` 零 `postDelayed` | `docs/evidence/eink-paging-v2-check.txt` |
| AC-2 | `PageFitCalculatorTest`（全场景纯函数单测） | `app/src/test/java/io/legado/app/utils/` |
| AC-3 | `PaginatorTest`（更新下限 1 条 + 保留/重置页码 + `isPageMeasured`） | `app/src/test/java/io/legado/app/utils/` |
| AC-4 | `EinkPagerRobolectricTest` + `PreferencePagerRobolectricTest` | `app/src/test/java/io/legado/app/ui/widget/` |
| AC-5 | `PageCapacityCacheTest` + `EinkPagerRobolectricTest.缓存命中首帧零拦截` | `app/src/test/java/io/legado/app/ui/widget/` |
| AC-6 | `PreferencePagerRobolectricTest`（childCount=0 / recalibrate 分类 / 多分类不溢出） | `app/src/test/java/io/legado/app/ui/widget/` |
| AC-7 | `DiffRecyclerAdapterSyncTest`（Robolectric） | `app/src/test/java/io/legado/app/base/adapter/` |
| AC-8 | 真机实测与截图 | `docs/evidence/eink-paging-v2-*.png` |
| AC-9 | `./gradlew.bat :app:testAppDebugUnitTest :app:assembleAppDebug` + `check-docs.ps1` | `docs/evidence/eink-paging-v2-check.txt` |

## 数据流与接口变化

- `Paginator`：
  - `MIN_PAGE_SIZE`: `3` → `1`
  - `setAll(items: List<T>, resetPage: Boolean = false): List<T>`（新增默认参数，兼容旧调用）
  - 新增 `isPageMeasured(pageIndex: Int): Boolean`、`hasMeasuredUniform(): Boolean`
- `PageFitCalculator`（新增纯函数对象）与 `PageCapacityCache`（新增内存容量缓存对象）
- `DiffRecyclerAdapter`：新增 `fun setItemsSync(items: List<ITEM>?)`
- `EinkPager`：构造函数新增可选参数 `cacheKey: String? = null`（有默认值，全部旧调用点完全兼容）
- `PreferencePager`：外部 API（`bind` / `recalibrate` / `moveBy` / `bindPageBar` / `setupPreferencePaging*`）保持 100% 兼容

## 边界情况与失败处理

- **空列表**：`setAll(emptyList())` 立即清空并隐藏 `PageBar`，不挂 `OnPreDrawListener`。
- **视图宽高尚未就绪（`width == 0 || height == 0`）**：`OnPreDraw` 尚未拿到有效尺寸时不提交容量，等 `OnLayoutChangeListener` 在尺寸首次 > 0 时触发精准测量。
- **屏幕旋转 / 夜间模式切换 / 字号调整**：`(width, availHeight)` 变化时自然绕过旧缓存重新测量一次。
- **拦截帧上限**：单次测量周期最多返回 `false` 2 次，防止异常 View 层级导致永不绘制。
- **异步 Adapter 兜底**：即便某个调用方仍传异步 `setItems()`，`EinkPager` 监听 `RecyclerView.AdapterDataObserver`，数据真正落盘后立刻在下一帧 `OnPreDraw` 前完成裁切。

## 测试方案

- 纯 JVM 单测：`PageFitCalculatorTest`、`PageCapacityCacheTest`、`PaginatorTest`。
- Robolectric UI 行为测试：`EinkPagerRobolectricTest`、`PreferencePagerRobolectricTest`。
- 真机验证：在已连接的 PKT110 上实测书架多页/切分组/后台刷新、章节目录定位当前章、设置页多分类翻页。
- 命令：`.\gradlew.bat :app:testAppDebugUnitTest :app:assembleAppDebug`、`pwsh -NoProfile -File tools/check-docs.ps1`。

## 假设与风险

- 假设：书架单列、目录、缓存、回收站同一屏幕内行高一致，适合等高模式（`uniformItemHeight = true`）。
- 风险 1：**单页内含极长两行标题导致等高估算偏差**。缓解：书架与目录标题均设 `maxLines` 固定行高；若某列表实际行高明显不一（如书源、替换规则、字典规则），保持 `uniformItemHeight = false` 走逐页精确测量。
- 风险 2：**`OnPreDrawListener` 在低端设备上多出 1 帧布局开销**。缓解：仅首次未缓存时触发 1 次（~16ms），之后命中缓存 0 开销，远快于旧方案 ~960ms。
- 回滚方案：纯客户端 UI 分页逻辑，无任何数据库或云端格式变更，可随时 `git revert`。

## 变更记录

- 2026-12-01：初版草稿（`draft`），待用户确认后进入实施。

## 决策记录
- 决策日期：2026-12-05（补记；实现完成于 2026-12-01，提交 `93a6f7720`）
- 决策：以 `OnPreDrawListener` 替代 `postDelayed` 轮询做精准裁切与溢出拦截；每页条数按 `(cacheKey, width, availHeight)` 缓存，且单行测量结果绝不写入缓存。
- 理由：定时器轮询在墨水屏上意味着残影与空等；单行测量无法反映相邻行间距，会算出错误的每页条数并污染全局缓存。
- 被放弃的备选：加大延迟等到布局稳定——只是把缺陷概率降低，未消除。
- 未达成的 AC：无。过程中发现并修复「已经读完」单书分组污染共享缓存导致第 6 本底部裁切 90px 的缺陷，修复后真机复测精准显示 5+5 本无裁切。见 `docs/evidence/eink-paging-v2-check.txt` 第 4 节。

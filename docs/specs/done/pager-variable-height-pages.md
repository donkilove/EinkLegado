# 修复 EinkPager 变高模式总页数抖动

> 状态：done · 日期：2026-12-09

## 目标

修复变高模式（`uniformItemHeight = false`）下翻页栏总页数随翻页变化的缺陷。

真机复现（关于页，PKT110 同尺寸模拟器）：

| 页 | 翻页栏显示 |
|---|---|
| 第 1 页 | `1 / 3 · 共 5 项` |
| 第 2 页（末页） | `2 / 2 · 共 5 项` |

同一批数据的总页数在用户翻页过程中从 3 变成 2，页码自相矛盾。

## 根因

`EinkPager` 变高模式每页测量后，把**当前页实测条数**当作所有**未测页**的估算值
（`EinkPager.kt:424-425`）：

```kotlin
val changed = paginator.commitPageSize(fit.perPage)
paginator.setDefaultPageSize(fit.perPage)   // 当前页条数 → 未测页估算
```

`Paginator.pageCount` 对未测页用 `defaultPageSize` 估算。各页实际条数不同时，估算值随之改变：

```
第1页实测 2 条 → 未测页按 2 估 → 5 条需 3 页 → 1/3
第2页实测 3 条 → 未测页按 3 估 → 2+3=5 需 2 页 → 2/2
```

### 为什么"改估算策略"解决不了

已推演三种估算方案，全部失败：

| 方案 | 结果 |
|---|---|
| 未测页取已测**最大值** | 破坏既有用例 `回填当前页条数后页边界随之变化`（页数 5→6） |
| 未测页取已测**最小值** | 页数稳定，但翻到第 3 页是**空页** |
| 页数只减不增 | 同样产生空页 |

本质矛盾：第 1 页时无法得知第 2 页真实能放几条。只要存在未测页，页数就无法保证准确。

### 可行方案：一次性测量全部条目

探测帧本就把 `PROBE_LIMIT = 40` 个条目交给 RecyclerView，但 `RecyclerView` 只为**可见区域**
创建 child。实测（`VariableHeightProbeTest`）：

```
正常布局：childCount=2 / total=5      ← 只测到可见的 2 条
UNSPECIFIED 测量：childCount=5        ← 全部 5 条
  bottoms=[700, 1600, 2200, 2700, 2780]
```

用 `MeasureSpec.UNSPECIFIED` 强制测量即可拿到**全部条目的真实高度**，一次算出每页放哪几条、
共几页。页码从第一帧就准确，彻底消除抖动。

## 范围与非目标

**范围内**

- `app/src/main/java/io/legado/app/utils/Paginator.kt`：新增一次性设置全部页边界的能力
- `app/src/main/java/io/legado/app/ui/widget/EinkPager.kt`：变高模式改为首帧全量测量
- `app/src/test/java/io/legado/app/utils/PaginatorTest.kt`：补充用例
- `app/src/test/java/io/legado/app/utils/PaginatorPageCountProbeTest.kt`：Red 证据（转正为正式用例）

**非目标**

- 不改等高模式（`uniformItemHeight = true`）的任何行为
- 不改 `PageFitCalculator` 的测量算法
- 不改 `PageBar` 视觉
- 不改关于页的条目划分

**影响面**（变高模式共 3 处）

| 调用点 | 条目高度差异 |
|---|---|
| `AboutActivity` | 极大（Hero ~700px vs 脚注 ~80px） |
| `SearchFragment` | 小（简介 1–2 行） |
| `ChangeBookSourceDialog` | 小 |

等高模式 9 处（书架、目录、阅读记录、书源、替换规则、字典、缓存、回收站、TTS 规则）**不受影响**。

## 验收标准

| 编号 | 标准 |
|---|---|
| AC-1 | 变高模式下，同一批数据的总页数在翻页全过程中**恒定** |
| AC-2 | 关于页第 1 页与末页的「N / M」中 M 相同 |
| AC-3 | 末页是真正的末页：不能再往后翻，且不存在空页 |
| AC-4 | 每页内容不溢出屏幕（不裁切半张卡片） |
| AC-5 | 既有 23 个 `PaginatorTest` 用例全部通过 |
| AC-6 | 等高模式 9 个页面行为完全不变（书架、目录、阅读记录等） |
| AC-7 | `SearchFragment` / `ChangeBookSourceDialog` 翻页正常，无越界或空页 |

## 验收标准 ↔ 测试用例映射

| 验收标准 | 测试用例 | 位置 |
|---|---|---|
| AC-1 | `变高模式翻页时总页数恒定` | `PaginatorTest.kt` |
| AC-1/AC-3 | `全量边界设置后无空页且末页正确` | `PaginatorTest.kt` |
| AC-2/AC-3 | 真机/模拟器逐页截图核对 | 证据 |
| AC-4 | 真机/模拟器目视核对 | 证据 |
| AC-5 | 全量回归 | 证据 |
| AC-6 | `EinkPagerRobolectricTest` 等高用例 | 既有 |
| AC-7 | 模拟器实测 | 证据 |

## 数据流与接口变化

**新增内部 API**（`Paginator`，非公共契约）：

```kotlin
/**
 * 一次性设置全部分页边界。
 * @param pageSizes 每页条数，按页序；末尾不足一页时给实际条数
 */
fun setPageSizes(pageSizes: List<Int>)
```

**行为变化**：`EinkPager` 变高模式在首个探测帧改用 `UNSPECIFIED` 强制测量全部条目，
一次性算出 `pageSizes` 后调用 `setPageSizes`，此后不再逐页重算。

**兼容性**：等高模式路径完全不进入新代码；`setDefaultPageSize` / `commitPageSize` 保留，
`PaginatorTest` 既有 23 个用例的语义不变。

## 边界情况与失败处理

| 情形 | 处理 |
|---|---|
| 条目数超过 `PROBE_LIMIT`(40) | 只测前 40 条定边界，其余沿用最后一页条数（与现状一致） |
| 强制测量失败（异常/高度为 0） | 回退到现有逐页测量逻辑，行为等同修复前，不崩溃 |
| 字体/边距变化导致重排 | 沿用既有 `onContainerSizeChanged` 重算路径 |
| 横竖屏切换 | 同上 |
| 条目全部放得下一页 | `pageSizes=[n]`，翻页栏隐藏 |
| 空列表 | 维持现状（`pageCount=1`，翻页栏隐藏） |
| 夜间模式 | 不涉及（纯布局测量） |

## 测试方案

- 框架：JUnit4；`Paginator` 为纯 JVM，`EinkPager` 用 Robolectric
- 目录：`app/src/test/java/io/legado/app/utils/`、`.../ui/widget/`
- 命令：`./gradlew.bat :app:testAppDebugUnitTest`
- 真机/模拟器：模拟器 `eink_test`（1080×2340），逐页截图核对页码

## 假设与风险

**假设**

- `MeasureSpec.UNSPECIFIED` 强制测量不会触发副作用（已验证：`childCount=5`，坐标正确）
- 关于页 5 个条目远小于 `PROBE_LIMIT=40`

**风险**

- **公共组件**：`Paginator` 被 12 个调用点使用，9 个是等高模式。修复必须保证等高路径零变化。
- **强制测量的性能**：一次性布局全部条目（上限 40）比逐页测量略重，但只发生在首帧一次。
- **`SearchFragment` 回归**：搜索结果条目数可能很多（上百条），需确认强制测量 40 条不卡顿。
- **回滚方案**：`git revert`，无数据迁移、无不可逆副作用。

## 变更记录

| 时间 | 变化点 | 重新确认结果 |
|---|---|---|
| 2026-12-09 | 初始规格 | 用户确认走「一次性测量全部条目」治本方案；档位 L |

## 决策记录（完成后追加）

- **决策日期**：2026-12-09
- **决策**：`Paginator` 新增 `setPageSizes(sizes)`；`EinkPager` 变高模式改用
  `MeasureSpec.UNSPECIFIED` 在首帧一次性测出全部条目高度、算出全部分页边界。
- **理由**：已推演证明，只要存在未测页，任何估算策略都无法同时满足「页数稳定」
  与「无空页」。唯一能真正解决的是让页数从一开始就准确。
- **被放弃的备选**：
  - *未测页取已测最大值*：破坏既有用例 `回填当前页条数后页边界随之变化`（页数 5→6）。
  - *未测页取已测最小值*：页数稳定但产生空页。
  - *页数只减不增*：同样产生空页。
  - *关于页改等高模式*：回避而非修复，且牺牲视觉。
- **未达成的 AC**：AC-7（`SearchFragment` / `ChangeBookSourceDialog` 界面级实测）
  未做，仅由 `PaginatorTest` 既有用例覆盖代码路径。如实记录。

## 交付记录

- 修改：`Paginator.kt` — 新增 `pageSizes` 字段与 `setPageSizes(sizes)`；
  `sizeOf` / `startOf` / `pageCount` / `isPageMeasured` 优先使用全量边界；
  `setAll` 重置边界
- 修改：`EinkPager.kt` — 新增 `computeAllPageSizes()` 与 `measureItemHeights()`；
  变高模式改为首帧全量测量，失败时回退原逐页逻辑
- 新增：`PaginatorPageCountStabilityTest.kt`（12 用例）
- 验证：全量 364 用例 0 失败；模拟器关于页 `1/2` → `2/2` 稳定；书架等高模式回归正常
- 证据：`docs/evidence/pager-variable-height-pages*`

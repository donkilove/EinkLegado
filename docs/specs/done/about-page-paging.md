# 关于页改为翻页（复用 EinkPager）

> 状态：done · 日期：2026-12-09

## 目标

把「关于」页从上下拖动改为左右翻页，与书架、目录、阅读记录等页面保持一致。

当前该页用 `NestedScrollView` 承载内容（`app/src/main/res/layout/activity_about.xml:17`），
是仓库中少数仍保留滚动的页面之一。墨水屏上滚动会累积残影、反复闪烁，
项目既定设计理念是「去除滚动、按页切换」。

## 范围与非目标

**范围内**

- `app/src/main/res/layout/activity_about.xml`：`NestedScrollView` → `RecyclerView` + `PageBar`
- `app/src/main/res/layout/item_about_hero.xml`（新增）
- `app/src/main/res/layout/item_about_card.xml`（新增）
- `app/src/main/res/layout/item_about_footer.xml`（新增）
- `app/src/main/java/io/legado/app/ui/about/AboutActivity.kt`：接入 `EinkPager` + 条目适配器
- `app/src/test/java/io/legado/app/ui/about/AboutPagerTest.kt`（新增）

**非目标**

- 不改任何文案（`strings.xml` 不动）
- 不改视觉样式（字号、颜色、间距、圆角、分隔线维持现状）
- 不改点击跳转与菜单逻辑
- 不修改 `EinkPager` / `PageBar` / `PageFitCalculator` 本身

## 验收标准

| 编号 | 标准 |
|---|---|
| AC-1 | 关于页不再上下滚动，改为左右翻页 |
| AC-2 | 卡片不被拆分到两页：Hero 区、设计理念卡片、项目卡片、合规卡片各为一个完整条目；分组标题与其卡片合并为同一条目，避免标题孤立在页尾 |
| AC-3 | 内容一页放得下时隐藏翻页栏；放不下时显示「N / M」 |
| AC-4 | 翻页栏无「上一页 / 下一页」按钮（`EinkPager.init` 统一 `showButtons = false`） |
| AC-5 | 所有原有入口点击行为不变：开源仓库、检查更新、更新日志、致谢与维护、崩溃日志、开源协议、隐私政策、免责声明 |
| AC-6 | 品牌名宋体加粗、版本号点击复制、右上角分享菜单均保持 |

## 验收标准 ↔ 测试用例映射

| 验收标准 | 测试用例 | 位置 |
|---|---|---|
| AC-1 | `关于页使用 RecyclerView 且不可滚动` | `AboutPagerTest.kt` |
| AC-2 | `条目数与类型符合预期` | 同上 |
| AC-3 | `一页放得下时隐藏翻页栏` | 同上 |
| AC-4 | `翻页栏不显示按钮` | 同上 |
| AC-5 | `所有入口条目均可点击` | 同上 |
| AC-6 | `品牌名与版本号区域存在` | 同上 |

## 数据流与接口变化

**无公共契约变化**：不新增公开 API、不改配置格式、不改 DB schema、不改同步载荷。

内部结构变化：

- 页面内容从静态 XML 视图树改为 `RecyclerView` 条目列表。
- 条目以 `sealed class AboutItem` 描述（Hero / 分组标题 + 卡片 / 脚注），由单一 Adapter 按类型 inflate。
- 分页交由 `EinkPager<AboutItem>`，参数 `uniformItemHeight = false`（变高模式）。

### 条目划分

| 序号 | 类型 | 内容 |
|---|---|---|
| 1 | Hero | 图标 + 品牌名 + 版本号 pill + tagline |
| 2 | 卡片 | 设计理念（3 条，含分隔线） |
| 3 | 标题 + 卡片 | 「项目与版本」+ 4 行入口 |
| 4 | 标题 + 卡片 | 「诊断与合规」+ 4 行入口 |
| 5 | 脚注 | EinkLegado · Open Source under GPL-3.0 |

共 5 个条目。

## 边界情况与失败处理

| 情形 | 处理 |
|---|---|
| 夜间模式 | 条目布局全部引用既有主题色（`@color/primaryText` 等），不写死颜色 |
| 小屏设备（内容 2–3 页） | 变高模式按真实底边逐项统计，绝不裁切半行 |
| 大屏 / 平板（一页放得下） | `PageFitCalculator` 返回 `needsPageBar = false`，翻页栏隐藏 |
| 字体放大 | 变高模式实测真实底边，自动减少每页条目数 |
| 横竖屏切换 | `EinkPager.onContainerSizeChanged` 重算（保页码） |
| 卡片间距 | 原 XML 中卡片间 20dp 间距改为条目 `layout_marginBottom`，保证翻页后不丢 |

## 测试方案

- 框架：JUnit4 + Robolectric 4.14.1，沿用 `EinkPagerRobolectricTest` 既有设施
  （`injectAsAppCtx()`、`AppDatabase.dbCallback.skipSeedData`、`DbProvider.override`）
- 目录：`app/src/test/java/io/legado/app/ui/about/`
- 命令：`./gradlew.bat :app:testAppDebugUnitTest`

## 假设与风险

**假设**

- `EinkPager` 变高模式（`uniformItemHeight = false`）虽已实现且 `PageFitCalculator` 有完整支持，
  但仓库现有调用点（书架、目录、回收站、缓存、阅读记录等）**全部使用等高模式**。
  关于页将是变高模式的首个实际使用方，需重点验证。
- `PROBE_LIMIT = 40` 足以覆盖关于页 5 个条目，探测切片不会因条目数不足而失败。

**风险**

- **变高模式首次实用**：若变高模式存在未被发现的缺陷，关于页会暴露它。
  降级措施：若变高模式不可用，改为把 5 个条目用等高模式承载（每个条目等高会破坏卡片自然高度，
  届时需重新与你确认取舍）。
- **卡片间距丢失**：拆分后原卡片间 20dp 间距若未迁移到条目边距，翻页后间距会消失。
  实施时逐项核对原 XML 的 margin。
- **回滚方案**：仅涉及 1 个 Activity + 3 个新布局 + 1 个改布局，`git revert` 即可，
  无数据迁移、无不可逆副作用。

## 变更记录

| 时间 | 变化点 | 重新确认结果 |
|---|---|---|
| 2026-12-09 | 初始规格 | 用户确认：卡片整体成条目、用公用组件且不要按钮、单页隐藏翻页栏 |

## 决策记录（完成后追加）

- **决策日期**：2026-12-09
- **决策**：
  1. 关于页改为 `RecyclerView` + `PageBar`，由 `EinkPager` 以**变高模式**分页。
  2. 内容拆为 5 个条目：Hero / 设计理念 / 项目与版本（标题+卡片）/ 诊断与合规（标题+卡片）/ 脚注。
  3. 分组标题与其卡片合并为同一条目，避免标题孤立在页尾。
  4. 翻页栏不显示按钮（`EinkPager.init` 统一 `showButtons = false`，符合用户"用公用组件、不要按钮"的要求）。
- **理由**：复用既有分页引擎而非新造轮子；零闪屏、零定时器、绘制前拦截等特性自动继承。
- **被放弃的备选**：
  - *新建专用分页器*：重复实现已有能力。
  - *等高模式*：卡片高度差异极大（Hero ~700px vs 脚注 ~80px），等高会把矮条目撑高、浪费空间。
  - *拆到单行级别*：卡片会被拆到两页，破坏视觉完整。
- **未达成的 AC**：无。六条 AC 全部达成。
- **过程中发现并修复的缺陷**：
  1. `itemName` 误传「页」，显示「共 5 页」与「1 / 3」矛盾。已改为「项 / 項 / items」。
  2. 总页数抖动（`1/3` → `2/2`）——`EinkPager` 变高模式既有缺陷，已单独开规格
     `pager-variable-height-pages` 修复。

## 交付记录

- 新增：`item_about_hero.xml`、`item_about_principles.xml`、`item_about_project.xml`、
  `item_about_legal.xml`、`item_about_footer.xml`
- 改写：`activity_about.xml`（`NestedScrollView` → `RecyclerView` + `PageBar`）
- 改写：`AboutActivity.kt`（`EinkPager` 接入 + 多类型适配器）
- 新增：`AboutPagerTest.kt`（7 用例）
- 新增字符串：`about_page_item_unit`（四语言）
- 验证：全量 364 用例 0 失败；模拟器逐页截图核对
- 证据：`docs/evidence/about-page-paging*`

# 底栏搜索页常驻底栏与系统返回键修复

> 状态：done · 日期：2026-12-02

## 目标

将底栏「搜索」入口从独立跳出的 `SearchActivity` 重构为 `MainActivity` 主界面内的真正标签页（`SearchFragment`），并彻底根治 `SearchActivity` 重写 `finish()` 导致的系统返回键死循环。

- G1：**底栏常驻且状态准确**：从底栏点击「搜索」后留在 `MainActivity` 的 `ViewPager` 内，底栏保持可见且「搜索」图标高亮，随时可一键切回「书架」或「我的」。
- G2：**系统返回键全路径可用**：在底栏「搜索」Tab 按系统返回键，有搜索结果时先退回搜索历史视图，否则直接切回「书架」Tab；在独立 `SearchActivity` 按系统返回键直接关闭页面，永不陷入焦点拦截死循环。
- G3：**切入不抢焦点遮底栏，切走自动收键盘停搜索**：底栏切到「搜索」Tab 时不强行弹出软键盘；切离「搜索」Tab 时自动清除搜索框焦点、收起键盘并暂停正在进行的搜索。
- G4：**零代码重复**：独立 `SearchActivity`（供书籍详情、书源管理等外部带参数跳转）改为薄外壳复用同一套 `SearchFragment`，保留全部既有搜索功能与菜单。

## 范围与非目标

### 范围内

1. **新增搜索公共组件**：
   - `app/src/main/java/io/legado/app/ui/book/search/SearchFragment.kt`：承载完整搜索界面、历史记录、书架联想、搜索范围菜单与返回逻辑，支持「主界面 Tab 模式」与「独立 Activity 模式」两种运行形态，实现 `MainFragmentInterface`。
   - `app/src/main/res/layout/fragment_book_search.xml`：搜索内容布局（`TitleBar` 配置 `app:attachToActivity="false"`，按运行模式控制是否显示左上角返回箭头）。
2. **主界面底栏集成**：
   - `app/src/main/java/io/legado/app/ui/main/MainActivity.kt`：新增逻辑页 `idSearch`，在 `upBottomMenu()`、`realPositions`、`menuItemIdOf()`、`TabFragmentPageAdapter`、`onNavigationItemSelected()`、`PageChangeCallback` 与 `onBackPressedDispatcher` 中完整纳入「搜索」Tab（尊重 `AppConfig.showSearchPage` 开关）。
   - `app/src/main/java/io/legado/app/ui/main/MainTabRouter.kt`（纯逻辑辅助或静态路由计算）：将底栏开关组合（`showSearch` / `showDiscovery` / `showRss`）到 `realPositions` 与 `menuItemId` 的映射抽出为可单测纯函数，防止开关切换时发生页码错位或越界。
3. **独立搜索页薄外壳与返回修复**：
   - `app/src/main/java/io/legado/app/ui/book/search/SearchActivity.kt`：改为托管 `SearchFragment`（`standalone = true`），保留所有 `companion object` 的 `start(...)` 重载与 `onNewIntent`，**彻底删除 `override fun finish()` 的 `searchView.hasFocus()` 拦截死循环**，改用标准 `onBackPressedDispatcher`。
   - `app/src/main/res/layout/activity_book_search.xml`：精简为托管 `SearchFragment` 的 `FragmentContainerView`。

### 非目标

- 本次不改造搜索结果列表的墨水屏分页器（留待后续独立规格，避免变更面过大）。
- 不改动搜索核心引擎 `SearchModel` 与书源解析逻辑。

## 验收标准

- **AC-1（底栏开关路由无错位）**：`AppConfig.showSearchPage`、`showDiscovery`、`showRSS` 任意 8 种布尔组合下，`MainTabRouter` 生成的 `realPositions` 长度、顺序（书架 → 搜索 → 发现 → 订阅 → 我的）与 `menuItemIdOf` 映射 100% 一致，无重复、无越界、无错位。
- **AC-2（底栏常驻）**：`showSearchPage = true` 时，从底栏点「搜索」切入 `SearchFragment`，`MainActivity` 底栏保持可见且 `menu_search_page` 处于选中态，顶部栏不显示多余的左上角返回箭头。
- **AC-3（Tab 内系统返回键）**：在底栏「搜索」Tab 内：
  - 若当前显示搜索结果（`!llInputHelp.isVisible`），按系统返回键退回历史/输入视图并留在搜索 Tab；
  - 若当前已在历史/输入视图，按系统返回键直接切回「书架」Tab（`pagePosition == 0`），绝不卡死。
- **AC-4（独立 SearchActivity 返回修复）**：`SearchActivity` 中不再存在拦截退出的 `override fun finish()`；通过 `SearchActivity.start(...)` 打开搜索页后，无论搜索框是否持有焦点，按系统返回键或点左上角返回箭头均可直接关闭页面返回上页。
- **AC-5（切离清理）**：在底栏从「搜索」Tab 切换到「书架」或「我的」时，自动清除搜索框焦点、隐藏软键盘并暂停后台搜索任务；切入「搜索」Tab 时不强行请求焦点弹出键盘。
- **AC-6（全量回归与门禁）**：全量单元测试（含新增 `MainTabRouterTest` 与 `SearchActivityBackRobolectricTest`）全部通过，Debug APK 构建成功，文档门禁 `tools/check-docs.ps1` 退出码 0。

## 验收标准 ↔ 测试用例映射

| 验收标准 | 测试用例 | 位置 |
|---|---|---|
| AC-1 | `MainTabRouterTest`（8 种底栏开关组合全覆盖：顺序、计数、反向查找） | `app/src/test/java/io/legado/app/ui/main/MainTabRouterTest.kt` |
| AC-2 / AC-3 / AC-5 | `SearchTabBackRobolectricTest`（验证 `SearchFragment.handleBack()` 结果态→历史态→交回宿主切书架、`onTabUnselected()` 清焦点停搜索、Tab 模式不自动抢焦点） | `app/src/test/java/io/legado/app/ui/book/search/SearchBackRobolectricTest.kt` |
| AC-4 | `SearchBackRobolectricTest`（验证独立 `SearchActivity` 在搜索框聚焦状态下调用 `onBackPressedDispatcher.onBackPressed()` 直接 `isFinishing == true`，零死循环） | `app/src/test/java/io/legado/app/ui/book/search/SearchBackRobolectricTest.kt` |
| AC-6 | `:app:testAppDebugUnitTest :app:assembleAppDebug` + `tools/check-docs.ps1` | `docs/evidence/search-tab-and-back-check.txt` |

## 数据流与接口变化

- 新增 `MainTabRouter`：
  - 逻辑页常量：`ID_BOOKSHELF = 0`、`ID_EXPLORE = 1`、`ID_RSS = 2`、`ID_MY = 3`、`ID_SEARCH = 4`、`ID_BOOKSHELF_1 = 11`。
  - `buildPositions(showSearch: Boolean, showDiscovery: Boolean, showRss: Boolean): List<Int>`：严格按 `main_bnv.xml` 菜单顺序 `[书架, (搜索), (发现), (订阅), 我的]` 生成页面序列。
- `SearchFragment`：
  - 构造函数 `SearchFragment(position: Int)`（供 `MainActivity` `TabFragmentPageAdapter` 使用）与 `SearchFragment.newStandalone(key, searchScope)`（供 `SearchActivity` 使用）。
  - 公开方法：`handleBack(): Boolean`、`onTabUnselected()`、`applySearchIntent(key: String?, searchScope: String?)`。
- `SearchActivity.Companion.start(...)` 签名全部保持不变，外部调用方零改动。

## 边界情况与失败处理

1. **动态关闭「显示搜索入口」开关**：`MainActivity.upBottomMenu()` 重新计算 `realPositions` 并调用 `adapter.notifyDataSetChanged()`；若当前正停在「搜索」Tab，先安全切回书架（`0`）再刷新适配器，防止 `ViewPager` 索引越界。
2. **Activity 重建（切夜间模式 / 同步触发 recreate）**：`SearchFragment` 的 `position`、`standalone`、`key`、`searchScope` 全部保存在 `arguments` 中，系统自动恢复无空指针；`TabFragmentPageAdapter.getItemPosition` 补充 `idSearch && any is SearchFragment` 判定。
3. **屏幕旋转 / 配置变更与 ViewPager 预加载**：`ViewPager.offscreenPageLimit` 设为 `4`（或维持合理值），`SearchFragment` 仅在处于 `RESUMED` 态时通过 `repeatOnLifecycle(Lifecycle.State.RESUMED)` 恢复搜索并在离开时自动 `pause()`，不会在后台空跑书源请求。
4. **`SearchScopeDialog` 回调**：`SearchScopeDialog.callback` 已支持 `parentFragment as? Callback ?: activity as Callback`，由 `SearchFragment.showDialogFragment<SearchScopeDialog>()`（使用 `childFragmentManager`）拉起时直接回传给 `SearchFragment`。

## 测试方案

- 单元测试与 Robolectric 测试：`.\gradlew.bat :app:testAppDebugUnitTest :app:assembleAppDebug --console=plain`（JDK 17、`GRADLE_USER_HOME=D:\gradle-home`）。
- 文档门禁：`pwsh -NoProfile -File tools/check-docs.ps1`。
- 证据落盘：`docs/evidence/search-tab-and-back-check.txt` 与 `docs/evidence/search-tab-and-back.verify.md`。

## 假设与风险

- **软键盘顶起底栏**：`MainActivity` 内切到「搜索」Tab 后用户主动点搜索框输入时，系统默认软键盘弹出行为与「发现」Tab（`ExploreFragment` 同样含顶栏 `SearchView`）完全一致，属于原生标准体验；且未点击搜索框时不会自动弹键盘，不影响浏览历史记录与底栏切换。
- **动态搜索范围分组菜单**：在 `SearchFragment` 中需在 `groups` 或 `searchScope` 变化时实时更新 `titleBar.menu` 并调用 `titleBar.refreshEInkOverflow()`，确保墨水屏自定义菜单能看到最新分组项。

## 变更记录

- 2026-12-02：初版起草并经用户确认开始实施。

## 决策记录
- 决策日期：2026-12-05（补记；实现完成于 2026-12-02，提交 `299255824`）
- 决策：搜索作为常驻 Tab 留在 `MainActivity` 的 `ViewPager` 内；独立 `SearchActivity` 改为薄外壳复用同一套 `SearchFragment`。
- 理由：外部带参跳转（书籍详情、书源管理）仍需要独立入口，但不应复制一份搜索实现。
- 被放弃的备选：保留两套搜索实现——必然漂移。
- 未达成的 AC：无。见 `docs/evidence/search-tab-and-back.verify.md`。

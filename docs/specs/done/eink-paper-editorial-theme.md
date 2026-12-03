# 墨水屏「现代文库」视觉体系改造（eink-paper-editorial-theme）

> 状态：approved · 日期：2026-12-03

## 目标

将全应用视觉语言从原版 Legado 的混合 Material 2/3 风格，统一升级为面向电子纸设计的**「现代文库风（Paper Editorial = A 极简纸书骨架 + D 宋体书名）」**，并在用户拍板的细节选项下做到日间/夜间双主题高对比、零动画、零视觉噪音。

用户已拍板的核心风格定稿（对应预览图最终选中项）：
- **整体骨架**：A 极简纸书 / 瑞士排版风（纯白底 + 纯黑字 + 极细 1px/1dp 线条定界，消灭灰底色块与黑疙瘩标签）。
- **字体分工**：书名与一级页面标题用 **宋体（衬线体）**；作者、章节、按钮、页码、导航文字用清晰无衬线体。
- **书架封面**：**细框封面**（`1dp` 高对比实线细边框 + `2dp` 微圆角，防止浅色封面融进白底）。
- **底栏样式**：**纯文字底栏**（`书架 | 搜索 | 我的`，顶部 `1dp` 通栏黑线分隔，取消底栏图标）。
- **选中高亮**：**极简下划线**（当前顶栏 Tab、当前底栏 Tab 均为加粗文字 + `2dp` 纯黑下划线，不做反色黑块）。

可验证目标：
- G1：**建立统一设计 Token 与宋体排版体系**：新增 `EinkTypography` 与公共边框/按钮 Drawable，确保全应用圆角收敛至 `2dp–4dp`、线框统一为 `1dp`（次级分隔线 `0.5dp`/1px），所有书名与一级标题稳定渲染宋体。
- G2：**重构首页骨架（顶栏、纯文字底栏、翻页栏）**：底栏改为纯文字 + 极简 2dp 下划线；书架顶栏右侧「同步」改为白底 1dp 黑框扁平按钮；`PageBar` 精简为 `‹ 上一页 | 1 / 2 · 共 10 本 | 下一页 ›` 并补齐顶部分隔细线。
- G3：**书架与搜索结果视觉去噪**：
  - 书架列表移除 `iv_author` / `iv_read` / `iv_last` 三个碎小图标，封面统一 `1dp` 细黑描边，书名使用宋体加粗，未读数改为纯文字 `N章未读`，正文精简为「作者 · 读至 当前章」与「最新 · 最新章」两行。
  - 搜索页将灰底圆角胶囊搜索框改为白底 `1dp` 黑框（`3dp` 圆角）；移除右下角圆形黑色 FAB，改为顶栏白底黑框「停止/继续」按钮；搜索结果消除实心黑块标签，改为 `·` 中点串联元信息 + 白底黑框「N 源」描边徽章。
- G4：**「我的」页与全应用弹窗视觉统一**：「我的」页采用宋体大标题 + 极简线性目录列表；弹窗（`AlertDialog` / `BaseDialogFragment`）标题使用宋体，确认/取消按钮明确区分主次（主按钮黑底白字实心框、次按钮白底 1dp 黑框）。
- G5：**零回归与零动画守恒**：严格保持既有 `EinkPager` v2 零闪屏分页、全链路零动画、WebDAV v6 同步与底栏搜索 Tab 返回键行为不退化，全量单测与文档门禁通过。

## 范围与非目标

### 范围内（建议按以下 4 个阶段分批落地与验证）

1. **阶段 1：设计 Token、宋体资源与通用组件**
   - 字体工具与资源：
     - 新增 `app/src/main/java/io/legado/app/ui/theme/EinkTypography.kt`（提供 `editorialSerif(context)`，优先加载内嵌开源宋体子集，缺字在 API 29+ 通过 `Typeface.CustomFallbackBuilder` 回落系统字体，低版本回落 `Typeface.SERIF`）。
     - 开源宋体子集文件：`app/src/main/res/font/font_editorial_serif.ttf`（或 `.otf`，建议用 Noto Serif CJK SC / Source Han Serif SC Medium/SemiBold 按常用汉字 + ASCII + 中文标点裁剪，控制增量在 2–3 MB 内；若当前环境暂缺 `fonttools`，允许阶段 1 先走 `Typeface.SERIF` 兜底并在 AC/验证中标注，后续单补字体文件即可零改动生效）。
   - 通用 Drawable 与样式：
     - 新增 `bg_eink_button_primary.xml`（`primaryText` 实心底 + `2dp` 圆角，配 `background` 反色文字）
     - 新增 `bg_eink_button_outline.xml`（`background` 底 + `1dp` `primaryText` 实线边框 + `2dp` 圆角）
     - 新增 `bg_eink_badge_outline.xml`（搜索结果 `N 源` 描边标签：`1dp` `primaryText` 边框 + `2dp` 圆角）
     - 更新 `app/src/main/res/drawable/bg_searchview.xml`（去掉 `35dp` 灰底胶囊，改为 `3dp` 圆角 + `@color/background` 实底 + `1dp` `@color/primaryText` 边框）
   - 封面细框：`app/src/main/java/io/legado/app/ui/widget/image/CoverImageView.kt`（在墨水屏模式下于 `onDraw` 末绘制 `1dp` `primaryTextColor` 描边、`2dp` 圆角，所有书架/搜索封面自动生效且不破坏 `4:3` 比例）。
   - 翻页栏：`app/src/main/java/io/legado/app/ui/widget/PageBar.kt`（顶部加 `0.5dp` 细分隔线，文案改为 `‹ 上一页` / `${page + 1} / $pageCount · 共 $total $itemName` / `下一页 ›`，开启 `fontFeatureSettings = "tnum"` 等宽数字对齐）。

2. **阶段 2：首页骨架（纯文字底栏 + 书架顶栏）**
   - 纯文字底栏：
     - `app/src/main/res/layout/activity_main.xml`
     - `app/src/main/java/io/legado/app/lib/theme/view/ThemeBottomNavigationVIew.kt`（或新增轻量 `EinkBottomTabBar` 替代 Material `BottomNavigationView`，避免 Material 强行预留图标区；必须兼容 `MainActivity.kt` 中 `menu_bookshelf` / `menu_search_page` / `menu_my_config` 切换、动态显隐搜索开关及 `MainTabRouter` 路由逻辑）。
     - 视觉要求：高度 `44dp–48dp`，顶部 `1dp` `@color/primaryText` 通栏实线；3 项纯文字 `书架` / `搜索` / `我的` 均分居中；选中项加粗并在文字下方绘制 `2dp` `@color/primaryText` 下划线，未选中项使用次级文字色，零点击水波纹、零切换动画。
   - 书架顶栏：
     - `app/src/main/res/layout/fragment_bookshelf1.xml`、`app/src/main/res/layout/view_tab_layout_min.xml`、`app/src/main/java/io/legado/app/ui/main/bookshelf/style1/BookshelfFragment1.kt`
     - Tab 选中态保持 `2dp` 纯黑下划线（`NoAnimTabLayout`）；底边 `1dp` 通栏实线分隔；右侧「同步」按钮渲染为白底 `1dp` 黑框微圆角（`2dp`）紧凑按钮（通过自定义 `actionLayout` 或 `TextView` 样式，不破坏菜单点击回调）。

3. **阶段 3：书架列表与搜索页去噪**
   - 书架列表：
     - `app/src/main/res/layout/item_bookshelf_list.xml`
     - `app/src/main/java/io/legado/app/ui/main/bookshelf/style1/books/BooksAdapterList.kt`
     - 改动要点：
       - 移除 `iv_author`、`iv_read`、`iv_last` 三个小图标；
       - 封面 `iv_cover` 适当精干（如 `48dp × 64dp` 或 `50dp × 67dp`，保持 `CoverImageView` 的 3:4 比例与 `1dp` 细框）；
       - `tv_name` 应用宋体加粗（`16sp–17sp`，`primaryText`）；
       - 右上角未读数由实心圆点 `BadgeView` 改为纯文字（如 `65章未读`，无未读时隐藏；刷新中显示 `更新中` 轻量文字）；
       - 合并作者与当前阅读进度为一行清晰无衬线元信息（`作者 · 读至 当前章`），下一行展示 `最新 · 最新章`（次级灰）；
       - 条目底部添加 `0.5dp` 极细分隔线（避免卡片阴影与多余留白）。
     - **分页缓存联动（极其重要）**：因书架行高发生变化，必须升级 `PageCapacityCache` 的版本号（或 `cacheKey` 后缀，例如 `v2`），防止老用户升级后沿用旧行高缓存导致首帧裁切或少显示。
   - 搜索页：
     - `app/src/main/res/layout/fragment_book_search.xml`、`app/src/main/res/layout/view_search.xml`、`app/src/main/java/io/legado/app/ui/book/search/SearchFragment.kt`
     - `app/src/main/res/layout/item_search.xml`、`app/src/main/java/io/legado/app/ui/book/search/SearchAdapter.kt`
     - 改动要点：
       - 搜索栏采用更新后的 `bg_searchview.xml`（白底 `1dp` 黑框 `3dp` 圆角）；
       - 移除右下角黑色圆形 `FloatingActionButton`（`fb_start_stop`），在搜索栏右侧放置白底 `1dp` 黑框扁平按钮「停止 / 继续」（仅在搜索进行或暂停可继续时显示，彻底消灭安卓大圆球）；
       - 搜索结果项 `tv_name` 用宋体加粗（`16sp`）；`bv_originCount` 改为白底 `1dp` 黑框描边徽章（`N 源`）；取消 `LabelsBar` 的实心纯黑标签块，改为单行 `·` 中点串联元信息（`作者 · 字数 · 状态 · 评分`）；简介保持 2 行省略号；条目间加 `0.5dp` 极细分隔线。

4. **阶段 4：「我的」页与全应用弹窗精修**
   - 「我的」页：
     - `app/src/main/res/layout/fragment_my_config.xml`、`app/src/main/java/io/legado/app/ui/main/my/MyFragment.kt`（及对应 Preference 项布局）
     - 顶部标题 `我的` 使用宋体加粗（`22sp`），下方可选配一行简洁副标题（如累计阅读时长与书架总本数，数据取自既有 `appDb.readRecordDao` 与 `appDb.bookDao`），底部 `1dp` 通栏实线分隔；列表项去掉笨重安卓风格，采用干净的标题/副标题 + `0.5dp` 极细分隔线 + 右侧轻箭头 `›`。
   - 全应用弹窗按钮主次分层与宋体标题：
     - `app/src/main/java/io/legado/app/utils/DialogExtensions.kt`（`AlertDialog.applyTint()`）：
       - 保留现有零灰底（`clearFlags(FLAG_DIM_BEHIND)` + `dimAmount = 0f`）与 `1dp` 黑框（`filletBackground`）；
       - 将弹窗标题 `TextView`（`androidx.appcompat.R.id.alertTitle`）切换为宋体加粗；
       - 在墨水屏模式下：`BUTTON_POSITIVE` 应用 `bg_eink_button_primary`（实心黑底 + 反色白字）；`BUTTON_NEGATIVE` / `BUTTON_NEUTRAL` 应用 `bg_eink_button_outline`（白底 + `1dp` 黑框 + 黑字），并给按钮留出 `8dp` 间距与合理内边距。
     - `app/src/main/java/io/legado/app/ui/widget/EinkPopupMenu.kt`：保持现有零灰底 + `1dp` 黑框风格，圆角收敛到 `3dp`，与弹窗完全一致。

### 非目标

- **不改动阅读器正文排版引擎**（`ReadBookActivity` / `TextPage` / `ContentTextView` 的阅读字体、页边距、翻页手势由用户自定义，本次只改 App 外壳与列表/弹窗 UI）。
- **不改动 WebDAV v6 同步协议、Room 数据库表结构、`EinkPager` 核心分页算法**。
- **不做书架「纯文字无封面目录」模式切换**（用户本次明确选定「细框封面」）。
- **不引入任何动画或水波纹**（全链路零动画约束继续作为硬门禁）。

## 验收标准

- **AC-1（宋体与设计 Token 生效）**：`EinkTypography` 统一管理衬线体；书架书名、搜索结果书名、「我的」大标题、确认弹窗标题均以宋体加粗呈现；全应用圆角收敛至 `2dp–4dp`，无新增灰底胶囊或实心黑块标签。
- **AC-2（纯文字底栏 + 极简下划线）**：首页底栏为纯文字 `书架 / 搜索 / 我的`，顶部 `1dp` 实线分隔，当前 Tab 加粗 + `2dp` 纯黑下划线；点击切换、开关隐藏搜索入口、系统返回键行为均正常（`MainTabRouterTest` 等全绿）。
- **AC-3（书架去噪与分页缓存自愈）**：书架列表无 `iv_author`/`iv_read`/`iv_last` 小图标；每本封面带清晰 `1dp` 细边框；未读数为纯文字 `N章未读`；`PageCapacityCache` 版本已递增，升级安装后第 1 页与第 2 页无裁切、无闪屏。
- **AC-4（搜索页去安卓味）**：搜索输入框为白底 `1dp` 黑框（`3dp` 圆角）；右下角圆形黑色 FAB 已移除，停止/继续控制位于搜索栏区域且不遮挡 `PageBar`；搜索结果无实心黑块标签，元信息用 `·` 串联，源数为白底黑框 `N 源`。
- **AC-5（弹窗主次按钮 + 日夜间双主题一致）**：`AlertDialog` 在日间白纸与夜间反白两种主题下均无灰暗背景遮罩，外框 `1dp` 高对比实线，主按钮实心反色、次按钮白底细框；`PageBar` 显示简洁页码与顶部分隔线。
- **AC-6（构建、测试、真机与文档门禁）**：
  - `.\gradlew.bat :app:testAppDebugUnitTest :app:assembleAppDebug --console=plain` 全绿（208+ 用例 0 失败）；
  - PKT110 真机逐页截图验收（书架日间、书架夜间、搜索结果、我的页、删除确认弹窗），`logcat AndroidRuntime:E` 0 崩溃；
  - `pwsh -NoProfile -File tools/check-docs.ps1` 退出码 0，所有截图与检验报告均登记在 `docs/evidence/README.md`。

## 验收标准 ↔ 测试用例映射

> 实施阶段已把每条 AC 落到具体单测。真机截图（`*-1-bookshelf.png` 等）因设备持续锁屏尚未产出，
> 已在证据文件中显著标注为未验证项。

| 验收标准 | 测试用例 / 验证方式 | 位置 |
|---|---|---|
| AC-1 | `EinkTypographyTest`（3 用例 × SDK 28/29/34：非空返回、缓存复用、双字体可用）+ `EinkDialogTintTest`（4 个 drawable 可解析且不硬编码黑白） | `app/src/test/java/io/legado/app/ui/theme/EinkTypographyTest.kt`、`app/src/test/java/io/legado/app/utils/EinkDialogTintTest.kt` |
| AC-2 | `EinkBottomTabBarTest`（5 用例 × SDK 28/34：5 种开关组合路由一致、隐藏搜索后均分、选中态无图标无水波纹、点击回调、空列表不崩）+ `ActivityMainLayoutTest`（布局可 inflate）+ 既有 `MainTabRouterTest` 回归 | `app/src/test/java/io/legado/app/ui/widget/EinkBottomTabBarTest.kt`、`app/src/test/java/io/legado/app/ui/main/ActivityMainLayoutTest.kt` |
| AC-3 | `PageCapacityCacheTest` 新增「新旧缓存键互不命中」用例 + `BookListItemLayoutTest`（三图标已移除、未读改纯文字且默认 GONE、书名单行加粗）+ `EinkPagerRobolectricTest` 回归 | `app/src/test/java/io/legado/app/utils/PageCapacityCacheTest.kt`、`app/src/test/java/io/legado/app/ui/main/bookshelf/BookListItemLayoutTest.kt` |
| AC-4 | `BookListItemLayoutTest`（搜索结果可 inflate、源数改描边徽章、`ll_kind` 保留防发现页 NPE） | `app/src/test/java/io/legado/app/ui/main/bookshelf/BookListItemLayoutTest.kt` |
| AC-5 | `EinkDialogTintTest`（主按钮实心反色、次按钮白底细框、徽章同构、搜索框去 35dp 灰胶囊、四者均不硬编码黑白）+ 既有 `EinkZeroAnimationRobolectricTest` 回归 | `app/src/test/java/io/legado/app/utils/EinkDialogTintTest.kt` |
| AC-6 | Gradle 全量单测 250 用例 0 失败 + Debug APK + `tools/check-docs.ps1` 退出码 0 + 真机三轮冷启动零崩溃 | `docs/evidence/eink-paper-editorial-theme.verify.md` |

### 真机验证缺口（如实记录）

以下 AC 的**视觉观感**部分未验证，原因是 PKT110 全程锁屏，adb 无法取到应用界面：

| AC | 缺什么 | 原因 |
|---|---|---|
| AC-1 | 宋体实际渲染够不够「文库感」、16sp 字号是否合适 | 需人眼看截图 |
| AC-2 | 底栏点击、开关隐藏搜索、返回键的真机行为 | 需人眼操作 |
| AC-3 | 升级后书架第 1/2 页无底部裁切 | 需真机翻页观察 |
| AC-4 | 搜索结果分页时「停止/继续」不遮挡 `PageBar` | 需真机观察 |
| AC-5 | 日间/夜间双主题下弹窗主次按钮与零灰底观感 | 需真机切主题观察 |

已通过哪些替代手段：布局/控件级 inflate 测试、drawable XML 断言、
三轮真机冷启动零崩溃验证、`logcat -b crash` 为空。这些能保证「不崩、结构对」，
但**不能替代人眼对排版与留白的判断**。

## 数据流与接口变化

| 项 | 变化 | 是否影响外部契约 |
|---|---|---|
| `PageCapacityCache` 缓存键 | 书架由 `"bookshelf"` 改为 `"bookshelf_v2"` | 否。纯内存 LRU，无磁盘持久化，无需迁移；旧键自然失效，升级首帧重新实测 |
| `ActivityMainBinding.bottomNavigationView` | 类型 `ThemeBottomNavigationVIew`（Material）→ `EinkBottomTabBar`（自绘 LinearLayout） | 否。仅 `MainActivity` 内部使用，`MainTabRouter` 的 `ID_*` 常量与 4 个映射函数签名完全不变 |
| `EinkBottomTabBar` 对外 API | 新增 `setItems(List<Item>)`、`setSelected(Int)`、`visibleItemIds()`、`onItemSelected`、`onItemReselected`、`addBadgeView(Int)` | 新增类，无历史契约负担 |
| `EinkTypography` | 新增 `object`，提供 `editorialSerif(Context)` / `editorialSans(Context)` | 新增，全部调用点返回非空 `Typeface`，不抛异常 |
| 新增资源 | `font/font_editorial_serif.ttf`（2.78MB）、`bg_eink_button_primary`、`bg_eink_button_outline`、`bg_eink_badge_outline`、`layout/view_bookshelf_sync_action` | 新增，无冲突 |
| 修改资源 | `bg_searchview.xml`（35dp 灰胶囊 → 3dp 薄框）、`strings.xml`（新增 `continue_search`、`origin_count_badge`） | 否。既有引用方语义不变 |
| 布局控件 | 书架条目删 `iv_author`/`iv_read`/`iv_last`；搜索结果 `bv_originCount` → `tv_origin_count`、`fb_start_stop` → `tv_start_stop` | 是。但调用方（`BooksAdapterList`、`SearchAdapter`、`SearchFragment`）已同步适配，无遗留引用 |
| Room 表结构 / WebDAV 协议 / `EinkPager` 算法 | **零变化** | 否 |

## 边界情况与失败处理

1. **老版本升级后分页行高变化**：书架单行高度因去图标与紧凑排版而改变，若不刷新 `PageCapacityCache` 版本号，升级首帧可能按旧高度分页导致底部裁切。必须递增缓存版本键，并确认 `EinkPager` `awaitingVerify` 正常工作。
2. **自定义宋体缺生僻字 / 字体文件缺失**：使用 `Typeface.CustomFallbackBuilder`（API 29+）将系统默认无衬线/衬线字体设为 fallback，生僻书名绝不出现豆腐块（`□`）；低版本或未打包字体时平稳退化为 `Typeface.SERIF`，不崩溃。
3. **夜间模式颜色反演**：**严禁硬编码 `#000000` / `#FFFFFF`**！所有线条、文字、底色必须使用 `@color/primaryText` / `@color/background` / `@color/tv_text_summary` / `@color/divider` 或 `context.primaryTextColor` / `context.backgroundColor`，确保切到夜间模式自动反白。
4. **书架长书名与「更新中」状态并发**：`tv_name` 保持 `maxLines="1"` + `ellipsize="end"`，右侧未读文字/更新中容器设 `wrap_content` 且不挤压消失；未读数为 `0` 或关闭 `showUnread` 时彻底 `GONE`，让书名占满宽度。
5. **搜索页「停止/继续」按钮**：保留 `SearchFragment` 原有启停状态机（`isSearchLive` / `startOrStopSearch`），仅替换触发按钮控件形态与位置，避免破坏搜索协程生命周期。
6. **底栏替换与隐藏搜索开关兼容**：用户在「界面设置」关闭「底栏显示搜索」时，纯文字底栏必须同步隐藏「搜索」项且保持剩余两项均分居中，`MainTabRouter` 的 tab 索引映射不可错位。

## 测试方案

- **构建与单测环境（Windows 必填环境变量）**：
  ```powershell
  $env:JAVA_HOME = 'C:\Program Files\Microsoft\jdk-17.0.21.102-hotspot'
  $env:GRADLE_USER_HOME = 'D:\gradle-home'
  .\gradlew.bat :app:testAppDebugUnitTest :app:assembleAppDebug --console=plain
  ```
- **真机截图注意（PowerShell 5.1 坑）**：
  - 严禁使用 `adb exec-out screencap -p > xxx.png`（PowerShell 5.1 会转码损坏 PNG）。
  - 必须使用：`adb shell screencap -p /sdcard/tmp.png; adb pull /sdcard/tmp.png docs/evidence/<name>.png`。
- **文档门禁（每次提交前必跑）**：
  ```powershell
  pwsh -NoProfile -File tools/check-docs.ps1
  ```

## 假设与风险

- **体积风险**：若内嵌完整 Noto Serif CJK SC（~20MB）会显著增大 APK；必须裁剪为常用汉字子集（目标增量 ≤ 3MB）并确认开源协议（SIL OFL 1.1）合规。
- **视觉主观看法风险**：每完成 1–2 个阶段建议先装真机截一张图给用户确认字体大小与留白密度，再推进下一阶段，避免全部改完返工。

## 变更记录

- 2026-12-03：初稿定稿。依据用户在交互预览中选定的「现代文库风（A 极简骨架 + D 宋体书名）+ 细框封面 + 纯文字底栏 + 极简下划线」固化为 `approved` 规格，供后续开发接力执行。
- 2026-12-03（实施期修订）：用户在实施前确认了 4 项决策——① 底栏保留全部 5 项可显隐（书架/搜索/发现/订阅/我的）全部纯文字渲染，不砍功能；② 宋体内嵌子集化（实际产出 2.78MB / GB2312 一二级 6890 字）；③ 子集外生僻字回落 `Typeface.SERIF`，接受观感差异；④ 每阶段真机点头后各提交一次；⑤「我的」页只改标题区与分隔线，列表项保持 Preference 原生渲染。
- 2026-12-03（实施期修订）：实施中发现并修复两个规格未预见的缺陷——
  ① `EinkBottomTabBar` 在 `View` 构造期回调 `setBackground()` 时 `items` 尚未初始化，
     导致 inflate NPE（真机表现为启动即闪退），已用 `by lazy` + `constructionDone` 标志修复；
  ② 底栏墨色原依赖全局 `isDarkTheme`，与底栏自身背景明暗不一致时会出现白底白线、
     整条底栏视觉消失，已改为按自身背景明暗取色。
- 2026-12-03（实施期修订）：补充「数据流与接口变化」章节与 AC ↔ 测试用例映射的实际落点；
  真机视觉验收因 PKT110 全程锁屏尚未完成，已在映射表下方单列缺口说明。

## 决策记录（完成后追加）

- **决策日期**：2026-12-03
- **决策**：按 4 阶段完成「现代文库风」改造并归档；真机视觉验收顺延至用户次日试机。
- **理由与关键取舍**：
  1. **宋体子集化而非整体打包**：Noto Serif CJK SC 完整版约 25MB，裁剪为
     GB2312 一二级 6890 字的 wght=600 静态字重后为 2.78MB，落在规格预算内且覆盖绝大多数中文书名。
  2. **底栏自绘而非改造 Material**：`BottomNavigationView` 强制预留 24dp 图标区，
     且选中态是反色胶囊 + 水波纹，与「极简纸书」的 1dp 定界语言冲突；
     自绘 `LinearLayout` 后项数/均分/下划线全部可控。
  3. **保留全部 5 个底栏项**（书架/搜索/发现/订阅/我的）而非规格字面的 3 项：
     用户明确要求不砍功能，仅换渲染层。
  4. **「我的」页只改标题区与分隔线**：列表项由 `PreferenceFragmentCompat` 动态生成，
     改造需重写 Preference 渲染路径，与其它设置页不一致且超出规格预估；用户确认此取舍。
  5. **缓存键升级而非清空缓存**：`PageCapacityCache` 是纯内存 LRU，
     把 `bookshelf` 改为 `bookshelf_v2` 即可让旧行高缓存自然失效，无需迁移逻辑。

- **被放弃的备选**：
  - Material `BottomNavigationView` + 反射覆盖测量绘制（维护成本高，且难画 2dp 细线）
  - 书架「纯文字无封面目录」模式（用户本次明确选定「细框封面」）
  - 内嵌完整字体后按需裁剪（体积不可控，且 APK 需重新签名发版）

- **实施中发现并修复的 17 项问题**（详细记录见
  `docs/evidence/eink-paper-editorial-theme.verify.md` 的「过程中发现并修复的真实缺陷」）：
  其中 3 项会导致启动闪退或视觉完全失效
  （构造期 NPE、`willNotDraw` 未关导致线条不画、`getPrimaryTextColor` 参数传反导致白底白线），
  2 项属规格要求实际未达成（书名没用上宋体、缓存键），
  其余为组合回归与性能优化。

- **未达成的 AC**：
  - **AC-1 至 AC-5 的「视觉观感」部分未验证**：设备在整个实施期断开/锁屏，
    用户于收尾时取走设备并授权先提交。已用单测、字节码核查、R8 映射核查、
    规格逐条静态对照作为替代验证，但**人眼观感（宋体质感、字号留白、线条粗细、夜间反白）
    只能靠真机确认**。已在 `TODO.md` 登记 T-12 待补。
  - AC-6 中的真机截图一项同上；构建、单测（268 用例 0 失败）、文档门禁三项均已满足。

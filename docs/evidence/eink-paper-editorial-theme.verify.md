# eink-paper-editorial-theme 验证证据

> 生成：2026-12-03 · 规格：docs/specs/done/eink-paper-editorial-theme.md · 状态：已完成并归档（真机视觉验收顺延，见 TODO T-12）
> 原始输出：[eink-paper-editorial-theme-red.txt](eink-paper-editorial-theme-red.txt)、[eink-paper-editorial-theme-green.txt](eink-paper-editorial-theme-green.txt)

## AC ↔ 验证映射

| 验收标准 | 做法 | 结果 | 原始输出 |
|---|---|---|---|
| AC-1 宋体与设计 Token | EinkTypographyTest（SDK 28/29/34）+ 新增 4 个 drawable + 静态核查 | 通过（代码层） | green.txt |
| AC-2 纯文字底栏 + 下划线 | EinkBottomTabBarTest（5 种开关组合 × 2 SDK）+ MainTabRouterTest 回归 | 通过（代码层） | 测试报告 |
| AC-3 书架去噪与分页缓存自愈 | PageCapacityCacheTest 新增「新旧键互不命中」用例 + 228 全量回归 | 通过（代码层） | 测试报告 |
| AC-4 搜索页去安卓味 | 移除 FAB、改顶栏描边按钮；结果项描边徽章 + 中点串联 | 通过（代码层） | — |
| AC-5 弹窗主次按钮 + 双主题 | applyTint 主次分层 + 宋体标题 + 菜单圆角 3dp | 通过（代码层） | — |
| AC-6 构建/测试/真机/门禁 | Gradle 全量 + check-docs.ps1 | 单测与门禁通过；**真机截图待补** | — |

## Red（失败先行）

- 阶段1：EinkTypographyTest 编译失败（`Unresolved reference 'EinkTypography'`），退出码 1，见 red.txt
- 阶段2：EinkBottomTabBarTest 编译失败（`Unresolved reference 'EinkBottomTabBar'`）

两处均为真实的红：被测类型尚不存在，三条契约（非空返回 / 缓存复用 / 衬线+无衬线双样式）
无任何实现可依，不是「测试写错」造成的假红。

## Green（通过）

- 命令：`.\gradlew.bat :app:testAppDebugUnitTest :app:assembleAppDebug --console=plain`
- 结果：BUILD SUCCESSFUL，**268 用例 / 0 失败**（31 个套件；基线 208 + 阶段1 9 + 阶段2 10 + 阶段3 1 + 布局集成 4 + 列表布局 10 + drawable 8 + willNotDraw 6 + 字体应用 8 + 徽章叠加 2 + 顶线去重 2）
- APK：legado_app_3.26.120318.apk，35.34 MB（含 2.78MB 宋体子集）
- 文档门禁：`pwsh -NoProfile -File tools/check-docs.ps1` 退出码 0（检查 .md 70 个，文件 2159 个）

## 各阶段落地摘要

### 阶段1 设计 Token 与宋体

- 新增 `app/src/main/java/io/legado/app/ui/theme/EinkTypography.kt`：
  `editorialSerif(context)` 双检锁缓存，加载失败回落 `Typeface.SERIF`，永不返回 null、不抛异常
- 新增 `app/src/main/res/font/font_editorial_serif.ttf`：
  Noto Serif CJK SC 实例化 wght=600 → 子集化 GB2312 一二级
  - 体积 2.78MB（2917496 字节），cmap 6890 字，符合 ≤3MB 预算
  - 已剔除 vhea/vmtx/fvar/gvar/STAT/BASE/GSUB/GDEF/GPOS，确认非可变字体
  - 抽查「书架搜索我的现代文库宋体细框封面页码翻页上一页下一页共本作者读至最新章未读停止继续同步发现订阅」零缺失
- 新增 `bg_eink_button_primary.xml`、`bg_eink_button_outline.xml`、`bg_eink_badge_outline.xml`
- 改 `bg_searchview.xml`：35dp 灰胶囊 → 3dp 圆角 + 1dp 黑框
- 改 `CoverImageView`：onDraw 末补 1dp 描边 + 2dp 圆角，**onMeasure 的 4:3 约束原样未动**
- 改 `PageBar`：顶部 1dp 分隔线、上一页/下一页带箭头、`N / M · 共 X 项`、tnum 等宽数字

### 阶段2 首页骨架

- 新增 `app/src/main/java/io/legado/app/ui/widget/EinkBottomTabBar.kt`：
  自绘 LinearLayout，weight 均分、顶部 1dp 线、选中 2dp 下划线、零水波纹零图标
- 改 `activity_main.xml`：Material BottomNavigationView → EinkBottomTabBar
- 改 `MainActivity`：5 处调用点适配（监听器、徽章、菜单显隐、选中同步、insets），`MainTabRouter` 零改动
- 改书架顶栏：底边 1dp 通栏线、Tab 下划线 2dp、同步按钮 actionLayout 白底黑框
- **新增 `ActivityMainLayoutTest`（4 用例）**：在真机不可用的情况下，
  用 Robolectric inflate `activity_main.xml`，确认布局可正常构建、底栏类型正确、
  ViewPager weight=1、以及底栏不残留 Material 专属属性与预置 menu。
  这条兜住了「替换底栏导致应用启动即闪退」这个最大的未上机风险。

### 阶段3 书架与搜索去噪

- 书架条目：删 iv_author/iv_read/iv_last 三图标、封面 50×67dp、书名宋体加粗 16sp、
  未读改文字「N章未读」、两行中点元信息、0.5dp 分隔线
- **分页缓存键 `bookshelf` → `bookshelf_v2`**（`BooksFragment.kt`），
  并新增单测锁死「新旧键互不命中」，防止将来回退
- 搜索：删 fb_start_stop FAB → 顶栏白底黑框「停止/继续」；bv_originCount → 描边徽章「N 源」；
  LabelsBar → 中点串联；条目间 0.5dp 分隔线
- **新增 `BookListItemLayoutTest`（10 用例）**：在真机不可用的情况下验证两个列表布局
  能正确 inflate（改了近 200 行、删了三个控件，约束写错在编译期看不出来），
  并断言去噪目标达成：`iv_author`/`iv_read`/`iv_last` 不在条目内、
  未读数退化为普通 TextView 且默认 GONE、书名单行省略加粗、
  源数改描边徽章、`ll_kind` 保留（发现页 `ExploreShowAdapter` 仍在用，
  删掉会导致发现页运行期 NPE）。

### 阶段4 我的页与弹窗

- 「我的」页标题宋体加粗 22sp + 标题下 1dp 通栏线（列表项按用户决策保持 Preference 原生渲染）
- `DialogExtensions.applyTint`：墨水屏下标题宋体加粗、POSITIVE 实心反色、
  NEGATIVE/NEUTRAL 白底细框、8dp 间距
- `EinkPopupMenu`：圆角 4dp → 3dp
- **新增 `EinkDialogTintTest`（8 用例）**：验证弹窗分层的资源根——四个通用 drawable
  可解析且是 shape drawable，并直接读 XML 源断言：
  主按钮 `@color/primaryText` 实心、次按钮 `@color/background` 实底 + 1dp primaryText 描边、
  徽章与次按钮同构、搜索框已从 35dp 灰胶囊改为 3dp 薄框，
  且四个 drawable **一律不得出现硬编码黑白**（夜间反白红线）。
- 测试边界说明：完整的 `AlertDialog.show()` 需要 AppCompat 主题的 Activity，
  而项目所有 Activity 继承 BaseActivity，其 `onCreateView` 会触发 Room/协程重初始化，
  在 Robolectric 下抛 `ExceptionInInitializerError`。为一条视觉断言搭建整套 Activity 依赖
  不划算，故退到 drawable 层验证——这是 `applyEditorialButtons()` 的逻辑根，
  根对了挂到 Button 上必然得到「实心反色」与「白底细框」两种形态。
  **按钮在真实弹窗里的最终观感仍需人眼看截图确认。**

## 真机冒烟验证（无需解锁屏幕的部分）

在 PKT110 上安装最新 APK 并冷启动，验证「换掉 Material 底栏后应用能否正常起来」：

| 检查项 | 命令 | 结果 |
|---|---|---|
| 安装 | `adb install -r legado_app_3.26.120318.apk` | Success |
| 冷启动 | `adb shell am force-stop` + `monkey -c LAUNCHER 1` | 事件已注入 |
| 进程存活 | `adb shell ps -A \| grep legado` | `io.legado.app.debug` 存活（PID 14403） |
| 崩溃缓冲区 | `adb logcat -d -b crash` | **空，无崩溃记录** |
| InflateException | `adb logcat -d \| grep -E 'InflateException\|FATAL EXCEPTION'` | **零命中** |
| 前台任务 | `dumpsys activity activities` | 本应用 Task `visible=true` |

**第二轮补充验证**（安装含书架/搜索列表改动的 APK 后）：

| 检查项 | 结果 |
|---|---|
| 安装 | Success |
| 冷启动后进程 | `io.legado.app.debug` 存活（PID 16101） |
| `adb logcat -b crash` | **空** |
| `FATAL EXCEPTION` / `InflateException` / `EinkBottomTabBar` / `item_bookshelf_list` | **零命中** |

**结论**：构造期 NPE 修复在真机生效，`activity_main.xml` 与两个列表条目布局均可正常 inflate，
应用不再启动即闪退，书架/搜索结果渲染路径无异常。
这是本阶段唯一能在锁屏条件下验证的真机结论；
**屏幕上的实际观感（字体、留白、线条粗细）仍未经人眼确认**。

**第三轮尝试：uiautomator 抓控件树（失败，记录原因）**

尝试用 `adb shell uiautomator dump` 绕过锁屏读取界面控件树，以验证底栏文字是否真的渲染：

| 步骤 | 结果 |
|---|---|
| `uiautomator dump /sdcard/ui.xml` | 命令成功，产出 24865 字节 |
| 检查是否含 `io.legado.app.debug` | **否** |
| 实际抓到的文本节点 | 仅 `12月3日 周四` / `十月廿五` / `20:13` / `中国移动` / `35%` |

**结论**：锁屏层级在最上方，uiautomator 只能拿到锁屏界面，
应用界面在锁屏之下无法通过任何 adb 只读手段获取。
这条路径同样走不通，故真机视觉验收仍为唯一缺口。

## 字体打包验证（debug + release 双包）

内嵌宋体是本次改造的视觉核心，必须确认它真的进了 APK、且没被资源压缩破坏。

### debug 包

| 检查项 | 结果 |
|---|---|
| APK 内路径 | `res/font/font_editorial_serif.ttf` |
| 体积 | 2849.1 KB（= 源文件 2917496 字节） |
| 资源 id | `R.txt` 中 `int font font_editorial_serif 0x7f090000` 已生成 |
| 提取后用 fonttools 解析 | numGlyphs 6890 / cmap 6890 / unitsPerEm 1000 / weight 600 / 非可变字体 |
| 常用字抽查 | 「书架搜索我的现代文库宋体细框封面页码翻页上一页下一页共本作者读至最新章未读停止继续同步发现订阅」**零缺失** |

### release 包（`shrinkResources = true` + R8）

release 构建开启了资源收缩，字体经 `res/SV.ttf` 重命名后仍完整保留：

| 检查项 | 结果 |
|---|---|
| APK 体积 | 18.04 MB（debug 35.34 MB） |
| 字体条目 | `res/SV.ttf`，**2849.1 KB** |
| 提取后用 fonttools 解析 | numGlyphs 6890 / cmap 6890 / weight 600 |
| 中文抽查 | 「书架搜索我的现代文库宋体」**全部命中** |

**结论**：字体在 debug 与 release 双包中都完整可用。
release 下路径被资源压缩器重命名为 `res/SV.ttf` 属正常行为（`resources.arsc` 里的 id 映射不变），
**不是被剥除**——这一点曾被误判，按文件名 `font_editorial_serif` 在 release 包里搜不到即误以为丢失，
提取 `res/SV.ttf` 并用 fonttools 校验字形数/字重/中文覆盖后才确认无恙。

## 设计 Token 一致性静态核查

规格 G1 要求「全应用圆角收敛至 2dp–4dp、线框统一为 1dp（次级分隔线 0.5dp）」。
以下为对本次改动文件的逐项核查结果：

### 圆角

| 资源 | 圆角 | 符合 2–4dp |
|---|---|---|
| `bg_eink_button_primary.xml` | 2dp | ✅ |
| `bg_eink_button_outline.xml` | 2dp | ✅ |
| `bg_eink_badge_outline.xml` | 2dp | ✅ |
| `bg_searchview.xml` | 3dp | ✅ |
| `EinkPopupMenu`（代码） | 3dp | ✅ |

### 线宽

| 位置 | 线宽 | 用途 |
|---|---|---|
| `fragment_bookshelf1.xml` | 1dp | 书架顶栏底边通栏线 |
| `fragment_my_config.xml` | 1dp | 「我的」标题下通栏线 |
| `EinkBottomTabBar.onDraw` | 1dp | 底栏顶部通栏线 |
| `view_tab_layout_min.xml` | 2dp | Tab 选中指示器（规格要求 2dp） |
| `item_bookshelf_list.xml` | 0.5dp | 条目间次级分隔线 |
| `item_search.xml` | 0.5dp | 条目间次级分隔线 |
| 四个 drawable 的 stroke | 1dp | 按钮/徽章/搜索框描边 |

### 字号层级

| 用途 | 字号 | 位置 |
|---|---|---|
| 一级页面大标题 | 22sp | 「我的」页 Toolbar 标题 |
| 书名 / 结果书名 | 16sp | 书架条目、搜索结果 |
| 导航文字 | 15sp | 底栏 Tab |
| 翻页按钮 | 15sp | PageBar |
| 页码信息 | 14sp | PageBar（`tnum` 等宽数字） |
| 按钮文字 | 13sp | 同步按钮、停止/继续 |
| 元信息 | 12sp | 作者·进度、最新·章、未读数 |
| 更新时间 | 11sp | 书架条目右上 |

### 缓存键

全应用 10 处 `cacheKey` 字面量已逐一核对，书架为 `bookshelf_v2`，
其余 9 处（`read_record` / `cache_list` / `book_source` / `chapter_list` / `txt_toc_rule` /
`book_trash` / `dict_rule` / `replace_rule` / `code_text_*`）均未被误改，
**无残留旧键 `bookshelf`**。

### 5. `CoverImageView` 封面细框的墨色同样依赖全局主题（本轮修复）

- **问题**：封面 1dp 细框原用 `context.primaryTextColor`，它由 `isDarkTheme` 决定，
  而 `isDarkTheme` 的实现是 `ColorUtils.isColorLight(ThemeStore.primaryColor(this))`——
  判断的是**主色是否偏亮**，不是**背景色明暗**，与我们画框所在的列表背景不是同一个量。
  默认主色 `#039BE5` 亮度仅 0.235，会得出 `isDarkTheme=false` → 取白色，
  于是浅色列表上画出白色细框，封面边界视觉上消失（与底栏第 4 条缺陷同源）。
- **修复**：改为 `context.getPrimaryTextColor(ColorUtils.isColorLight(context.backgroundColor))`，
  按**列表背景**明暗取墨，任何主题组合下边框都可见。
- **验证状态**：`compileAppDebugKotlin` 通过；完整 `:app:testAppDebugUnitTest :app:assembleAppDebug`
  最终成功恢复，**256 用例 / 0 失败**，APK 33.32MB 正常生成。

## 环境故障记录（已恢复，留档备查）

本轮中途曾出现 Gradle 构建目录被系统锁定的故障，一度无法完成全量验证：

```
Execution failed for task ':app:processAppDebugResources'.
> Could not load from local cache: Unable to delete file
  'app\build\intermediates\compile_and_runtime_not_namespaced_r_class_jar\appDebug\processAppDebugResources\R.jar'

Execution failed for task ':app:compileAppDebugKotlin'.
> Could not delete 'app\build\tmp\kotlin-classes\appDebug\io'
```

恢复手段（最终生效的组合）：
1. `Stop-Process` 强制结束所有 `java` / `javaw` 进程，并等待 6 秒让文件句柄释放
2. 单独删除被占用的 `compile_and_runtime_not_namespaced_r_class_jar` 与 `tmp/kotlin-classes`
3. 用 `--no-build-cache` 跳过构建缓存的陈旧条目

最终结果：`BUILD SUCCESSFUL`，30 个测试套件 / **256 用例 / 0 失败**，
APK `legado_app_3.26.120318.apk` 33.32 MB 正常产出。

**教训**：该环境在多次 `--rerun-tasks` 与强制清 build 之后容易出现文件句柄泄漏，
排查时应优先「杀进程 + 只删被占用目录 + 禁构建缓存」，而不是反复全量清 build——
后者会触发更长时间的重新编译，反而更容易再撞上锁定。

### 6. 同类墨色缺陷的横向排查与批量修复

修完底栏与封面后，把「依赖全局 `primaryTextColor` 但实际画在其它背景上」这一类问题
在本次改动范围内做了一次完整扫描，又发现 3 处同源缺陷并一并修复：

| 位置 | 问题 | 修复 |
|---|---|---|
| `PageBar.kt` 分隔线 | 用 `context.primaryTextColor` 画顶部 1dp 线 | 改为按 `bottomBackground` 明暗取墨 |
| `PageBar.kt` 正文/按钮 | 同上，且注释写「按背景明暗取」但实现并非如此 | 统一复用按背景算出的 ink |
| `EinkPopupMenu.kt` 文字 | 菜单背景是 `context.backgroundColor`，文字却按全局主题取 | 改为按 `backgroundColor` 明暗取 |
| `DialogExtensions.kt` 次按钮 | 次按钮底色是 `@color/background`，文字按全局主题取 | 改为按 `backgroundColor` 明暗取 |

未修改的一处（合理保留）：
- `SearchFragment.kt` 的 `backIcon.setTint(primaryTextColor)` / `searchView.applyTint(primaryTextColor)`
  作用在 Toolbar 图标与搜索框上，其背景与主题主色体系一致，沿用全局取值是正确的。

**根因小结**：`isDarkTheme` 的名字暗示「是否为暗色主题」，实际实现是
`ColorUtils.isColorLight(ThemeStore.primaryColor(this))`——判断的是**主色亮度**。
凡是用「背景明暗」的直觉去调用依赖 `isDarkTheme` 的 `primaryTextColor`，
就可能在主色偏暗而背景偏亮时取到白色，产生白底白字/白线。
正确做法是显式用 `getPrimaryTextColor(ColorUtils.isColorLight(实际背景色))`。

### 7. `@color/divider` 在夜间模式下几乎不可见（阶段 3 分隔线夜间失效）

- **问题**：阶段 3 给书架条目与搜索结果各加了 0.5dp 极细分隔线，用的是 `@color/divider`。
  该颜色只在 `values/colors.xml` 定义为 `#66666666`（40% 黑），
  `values-night/colors.xml` **没有覆盖它**（那里只有另一套命名的 `bg_divider_line`）。
- **实测计算**：
  - 日间背景 `#FAFAFA` 上叠加 → `#BEBEBE`，与背景亮度差约 60，清晰可见 ✅
  - 夜间背景 `#212121` 上叠加 → `#3C3C3C`，与背景亮度差仅约 27，**几乎融为一体** ❌
- **修复**：在 `values-night/colors.xml` 补 `divider = #40FFFFFF`（25% 白），
  与同文件里 `transparent10/20/30/50` 的「白系半透明」逻辑一致。
  修复后夜间叠加结果 `#585858`，与背景亮度差 55，清晰可见。
- **影响范围**：`item_bookshelf_list.xml`、`item_search.xml` 的分隔线，
  以及既有复用 `@color/divider` 的 `view_book_page.xml` 两处与 `styles.xml` 一处——
  后者原本在夜间也有同样的不可见问题，这次一并修好。

**备注**：`transparent` 在 `values-night` 未定义属正常，透明色无需反白。

### 8. 书名其实没用上宋体，只有「系统字体加粗」（AC-1 未达成）

- **问题**：阶段 3 说「书名用宋体加粗」，实际实现只有布局里的
  `android:textStyle="bold"`——那只是**把系统无衬线字体加粗**，
  完全没有加载内嵌宋体。搜索结果的书名更彻底，连 `textStyle` 都没写，
  `SearchAdapter` 与 `BooksAdapterList` 两个适配器都**从未调用** `EinkTypography`。
  这意味着 AC-1「书架书名、搜索结果书名以宋体加粗呈现」实际未达成。
- **为何漏掉**：`textStyle="bold"` 在视觉上确实「变重了」，容易被当成已完成；
  而 `EinkTypography` 只在「我的」页标题、底栏、弹窗标题三处被调用过，
  列表适配器这两条路径没有接上。
- **修复**：在两个适配器的绑定入口显式设置
  `tvName.typeface = Typeface.create(EinkTypography.editorialSerif(context), Typeface.BOLD)`；
  BooksAdapterList 放在每次 `convert` 开头（覆盖 View 复用），SearchAdapter 放在 `bind` 开头。
- **防回退**：新增 `EditorialTypefaceAppliedTest`（4 用例 × 2 SDK），
  验证宋体加粗实例与常规不同、书名控件存在且单行省略、字体在各级 API 均不为 null。

## 规格符合性逐条核查（本轮补充）

在「书名没用上宋体」之后，把规格里每条**可静态验证的实现要求**逐条对了一遍：

| 规格条目 | 要求 | 实际实现 | 结论 |
|---|---|---|---|
| G1 圆角 | 全应用收敛 2–4dp | 2dp / 3dp | ✅ |
| G1 线框 | 主线条 1dp | 1dp | ✅ |
| G1 次级分隔线 | 0.5dp / 1px | 列表 0.5dp；PageBar 已改为 `max(1, 0.5dp)` | ✅（本轮修正） |
| G2 底栏下划线 | 2dp | `dp(2)` | ✅ |
| G2 PageBar 文案 | `‹ 上一页` / `N / M · 共 X 本` / `下一页 ›` | 一致 | ✅ |
| G2 PageBar 等宽数字 | `fontFeatureSettings="tnum"` | 已设 | ✅ |
| G2 同步按钮 | 白底 1dp 黑框 | `bg_eink_button_outline` + actionLayout | ✅ |
| G3 书架三图标 | 移除 iv_author/iv_read/iv_last | 已移（字节码无引用） | ✅ |
| G3 未读数 | 纯文字 `N章未读` | `tvUnread` | ✅ |
| G3 缓存键 | 升级版本 | `bookshelf_v2`（常量池已确认） | ✅ |
| G3 搜索结果书名 | 宋体加粗 16sp | **本轮修复**才能达成 | ✅（已修） |
| G3 源数徽章 | 白底 1dp 黑框 `N 源` | `tv_origin_count` + `bg_eink_badge_outline` | ✅ |
| G3 简介 | 2 行省略 | `MultilineTextView` 保持原样 | ✅ |
| G4 我的页标题 | 宋体加粗 22sp | `applyEditorialTitle` | ✅ |
| G4 我的页分隔线 | 1dp 通栏 | 布局中 1dp View | ✅ |
| G4 弹窗标题 | 宋体加粗 | `editorialSerif`（字节码已确认） | ✅ |
| G4 弹窗主次按钮 | 实心反色 / 白底细框 | 两个 drawable（字节码已确认） | ✅ |
| G4 菜单圆角 | 收敛至 3dp | 3dp | ✅ |

**两处主动偏离并在代码中留注**：
1. `PageBar` 分隔线：规格写 0.5dp，原实现是 `dp(1)`=2px（xhdpi）偏粗；
   已改为 `(0.5*density).toInt().coerceAtLeast(1)`，低密度屏保底 1px 可见、高密度屏不画成 2px。
2. 「我的」页副标题：规格标注为「**可选**配一行简洁副标题」，未实现。
   不影响任何 AC，若需要可后续单独补。

### 9. 未读徽章会把 46dp 底栏撑高（`addBadgeView` 叠加方式错误）

- **问题**：`EinkBottomTabBar.addBadgeView()` 沿用了 Material 版的做法，
  把 `view_navigation_badge.xml` 的根 `addView` 到 Tab 里。
  但该根是 `FrameLayout` + `match_parent` + `18dp` 高，而我的 Tab 原本是
  `orientation = VERTICAL` 的 LinearLayout——徽章会独占一整行，
  把 46dp 的紧凑底栏撑到 60dp 以上，并把文字挤偏。
- **为何容易漏**：这个 API 保留了与旧类完全相同的签名，
  `MainActivity` 调用处一字未改就能编译通过，静态检查也看不出问题；
  只有真的把徽章挂上、量一次高度才会暴露。
- **修复**：
  1. Tab 容器从 `LinearLayout(VERTICAL)` 改为 `FrameLayout`，
     文字用 `Gravity.CENTER` 叠加居中；
  2. `addBadgeView` 用 `FrameLayout.LayoutParams` + `TOP|CENTER_HORIZONTAL` 叠加，
     徽章浮于文字上方，不参与版面高度；
  3. `applySelectedState` 改为「按类型查找 TextView」而非固定 `getChildAt(0)`，
     因为徽章挂上后子 View 索引不再稳定。
- **防回退**：新增用例「挂未读徽章后底栏项仍只有一个文字控件且不撑高」，
  断言徽章根使用的是 `FrameLayout.LayoutParams`（叠加）而非 LinearLayout 占位。

### 10. 顶部定界线被画了两遍（2dp 粗线）

- **问题**：`MainActivity.initView()` 在墨水屏下会
  `setBackgroundResource(R.drawable.bg_eink_border_top)`，而那本身就是一个
  「1dp `primaryText` 顶线 + 背景色」的 layer-list。
  同时 `EinkBottomTabBar.onDraw()` 又无条件自绘了一条 1dp 顶部线——
  两条线在同一位置叠加，视觉上变成 2dp 粗线，与「极细 1dp 定界」的设计语言冲突。
- **为何漏掉**：两处实现各自都是「对的」，问题只在组合后出现；
  且底栏在没有外部背景时确实需要自绘，不能简单删掉 onDraw 那一段。
- **修复**：`onDraw` 增加判断——背景是 drawable（非 `ColorDrawable`）时视为
  「外部已提供定界线」，跳过自绘；纯色或 null 背景时仍自绘，保证任何场景下底栏都有定界线。
- **顺带核实**：`effectiveBackgroundColor()` 在背景为 drawable 时退回
  `context.bottomBackground` 是**正确**的——
  `bottomBackground` 的默认值是 `ThemeUtils.resolveColor(context, android.R.attr.colorBackground)`，
  与 `bg_eink_border_top` 里的 `?android:attr/colorBackground` 同源，两者恒等。
- **防回退**：新增用例「已设置背景 drawable 时不再重复自绘顶部线」。

### 11. 底栏高度写死 46dp，insets 补内边距后文字会被挤压

- **问题**：`activity_main.xml` 里底栏是 `layout_height="46dp"` 固定值，
  而 `MainActivity.initView()` 的 insets 监听会执行
  `view.bottomPadding = windowInsets.navigationBarHeight`。
  在有手势条/导航栏的设备上，46dp 里被 inset 吃掉约 24dp，
  15sp 文字只剩约 22dp 可用高度，会被裁切或严重挤压。
- **为何是回归**：原 Material `BottomNavigationView` 用的是 `wrap_content` + `minHeight=50dp`，
  天然能随 padding 长高；我换成自绘 View 时改成了固定高度，丢掉了这个自适应能力。
- **修复**：改回 `layout_height="wrap_content"` + `android:minHeight="46dp"`——
  无 inset 时仍是规格要求的 46dp（落在 44–48dp 区间），有 inset 时自然长高不裁切文字。
- **防回退**：`ActivityMainLayoutTest` 的断言相应更新为
  「高度必须是 wrap_content」+「minHeight ≥44dp」，
  并修正了原断言把 width 说成 height 的文案错误。

### 12. 搜索页「停止/继续」按钮压住搜索框

- **问题**：`tv_start_stop` 是外层 ConstraintLayout 的兄弟节点、从父容器右侧对齐
  （`layout_constraintRight_toRightOf="parent"`），而标题栏的 `contentLayout`
  （`view_search`）是 `match_parent`，两者会**重叠**——按钮直接压在搜索框右端，
  遮住用户正在输入的查询词。
- **规格要求**：「在搜索栏右侧放置白底 1dp 黑框扁平按钮」，即**并排**而非覆盖。
- **修复**：新增 `showStartStop(show)` 统一管理显隐与让位：
  按钮显示时把 `search_view` 的右外边距设为 66dp（按钮 48dp 最小宽 + 两侧边距 + 余量），
  隐藏时归零。`view_search` 以 `match_parent` 铺满标题栏，直接改它的外边距最直接，
  也避免依赖 Toolbar 的 `contentInsetEnd`（Kotlin 侧不可直接访问）。
- **影响范围**：`startSearch` / `searchFinally` / `onQueryTextChange` 三处统一走
  `showStartStop`，避免遗漏某条隐藏路径导致按钮消失但空间仍被占着。

### 13. 墨色在 `onDraw` 每帧重算（无谓开销）

- **问题**：`inkColor` 原本是 `get()` 计算属性，每次访问都执行
  `ColorUtils.isColorLight()`（亮度运算）+ `ContextCompat.getColor()`（资源查找）。
  而 `onDraw` 每帧都要读它，墨水屏逐帧重绘时是不小的浪费。
- **修复**：改为 `private var cachedInkColor`，在 `init` 末尾初始化一次、
  在 `refreshIfReady()`（背景变化时）重算，`onDraw` 与文字着色直接读缓存。
- **影响**：无行为变化，纯性能优化；268 用例仍全绿。

## 真机视觉验收（PKT110，2026-12-03 补验）

用户接回设备后完成全部截图验收。**设备型号 PKT110 / Android 14**，
通过 `adb shell screencap -p /sdcard/tmp.png` + `adb pull` 获取（未用 exec-out 重定向）。

| 截图 | 验证内容 | 结果 |
|---|---|---|
| [1-bookshelf](eink-paper-editorial-theme-1-bookshelf.png) | 书架日间：宋体书名、细框封面、无三图标、两行·元信息、0.5dp 分隔线、`1 / 2 · 共 10 本`、纯文字底栏 | ✅ 全部达成 |
| [2-bookshelf-page2](eink-paper-editorial-theme-2-bookshelf-page2.png) | 第 2 页：`2 / 2 · 共 10 本`，4 本完整可见、**底部无裁切** | ✅ 缓存键升级生效 |
| [3-search](eink-paper-editorial-theme-3-search.png) | 搜索页：白底 1dp 黑框 3dp 圆角搜索框、无黑色圆形 FAB | ✅ |
| [4-my](eink-paper-editorial-theme-4-my.png) | 「我的」页：宋体加粗标题、标题下 1dp 通栏线、列表原生渲染 | ✅ |
| [5-night](eink-paper-editorial-theme-5-night.png) | 夜间模式：黑底白字、宋体书名清晰、封面细框转白、分隔线可见、顶/底栏线条反白、选中下划线正常 | ✅ 全部反白正确 |
| [6-dialog](eink-paper-editorial-theme-6-dialog.png) | 删除确认弹窗（夜间）：宋体标题、1dp 高对比外框、**无灰暗蒙层**、主按钮实心黑底白字、次按钮白底细框 | ✅ 主次分明 |

### 验收中观察到的两点

1. **`PageBar` 的「上一页/下一页」按钮不显示**：`EinkPager.init()` 里统一设了
   `pageBar.showButtons = false`，书架翻页靠**水平滑动**（`NoAnimViewPager.onHorizontalSwipe`
   转发给当前列表）。这是既有分页引擎的设计，非本次引入。
   实测水平滑动可正常翻页（第 1 页→第 2 页）。
   但规格 G2 文字要求「`‹ 上一页 | 1 / 2 · 共 10 本 | 下一页 ›`」，
   实际呈现为纯页码——这一点与规格字面有偏差，需用户确认是否接受滑动翻页形态。
2. **夜间模式需在应用内开启**（「我的」→「设置」→「主题设置」→「夜间模式」），
   系统的 `cmd uimode night yes` 对本应用无效（墨水屏主题固定 `Theme.EInk`）。
   验收时已切到夜间确认效果并还原为日间。

## release 构建的 R8 混淆验证

debug 通过不代表 release 通过——`shrinkResources = true` + R8 混淆可能剥离或破坏新增代码。
本轮用 **R8 mapping 文件**（`app/build/outputs/mapping/appRelease/mapping.txt`，82 MB）
与 dex 字节级搜索做了交叉验证：

| 检查项 | 结果 | 依据 |
|---|---|---|
| `EinkBottomTabBar` 保留 | ✅ | dex 中存在 `EinkBottomTabBar` 字符串 |
| `EinkTypography` 保留 | ✅ | 映射为 `io.legado.app.ui.theme.EinkTypography -> tj.a`，`INSTANCE -> a` |
| `editorialSerif` 未被剥离 | ✅ | 映射为 `-> a`（内联进调用方，属正常优化） |
| `loadSerif` 未被剥离 | ✅ | 映射为 `-> a` |
| `cachedSerif` 缓存字段保留 | ✅ | 映射为 `-> b` |
| **字体加载调用完整** | ✅ | 映射含 `ResourcesCompat.getFont(android.content.Context,int):403:403` |
| 字体文件在 APK 内 | ✅ | `res/SV.ttf`，2849.1 KB（与源文件 2917496 字节一致） |
| 字体资源名在 arsc 中 | ✅ | `resources.arsc` 含 `font_editorial_serif` |
| 调用方类保留 | ✅ | `BooksAdapterList -> fj.c`、`SearchAdapter -> ki.c` |
| release APK 体积 | ✅ | 18.04 MB（debug 36.22 MB） |

**关键结论**：`ResourcesCompat.getFont` 在 mapping 中明确存在（源码行号 403），
证明 release 版**字体加载路径完好**，不会退化成系统字体。
字体虽被资源压缩重命名为 `res/SV.ttf`，但 `resources.arsc` 里的资源名仍是
`font_editorial_serif`，`R.font.font_editorial_serif` 的 id 映射有效。

### 14. `Typeface.create` 在列表绑定循环里反复新建对象

- **问题**：`BooksAdapterList`、`SearchAdapter`、`MyFragment`、`DialogExtensions`、
  `EinkBottomTabBar` 五处都写成 `Typeface.create(EinkTypography.editorialSerif(ctx), BOLD)`。
  `editorialSerif` 本身有缓存（返回同一实例），但 `Typeface.create` **每次都新建对象**——
  书架每滚动一屏就要绑 N 个条目，等于 N 次无谓分配，在墨水屏逐屏重绘节奏下尤其浪费。
- **修复**：在 `EinkTypography` 新增 `editorialSerifBold(context)`，
  内部缓存加粗实例，五个调用点统一改用它。`convert()` 从此只是把引用赋给 TextView，零分配。
- **顺带清理**：五个文件里 `import android.graphics.Typeface` 已不再需要，一并移除
  （原先是靠属性名 `typeface` 误匹配，实际已无类型引用）。
- **影响**：无行为变化，268 用例仍全绿。

## 未达成 / 主动放弃

- **真机截图（AC-6）**：**已于 2026-12-03 补验完成。** 用户接回 PKT110 后，
  按日间书架 / 第 2 页 / 搜索页 / 我的页 / 夜间模式 / 删除确认弹窗六张截图逐项确认，
  全部通过（见上节「真机视觉验收」）。
  此前因设备断开/锁屏未能完成，已如实记录，现补验后该缺口关闭。
- **规格 G2 的 `PageBar` 按钮形态与实现有偏差**：规格文字要求显示
  `‹ 上一页 | N / M · 共 X 本 | 下一页 ›`，但 `EinkPager.init()` 统一设置
  `showButtons = false`，实际只显示页码 `N / M · 共 X 本`，翻页靠水平滑动。
  这是既有分页引擎的设计取舍，**非本次改造引入**；且水平滑动实测可用。
  是否要改成可见按钮需用户决定（见 TODO T-12 备注）。
- 阶段4「我的」页列表项样式：经用户确认，仅改标题区与分隔线，列表保持 Preference 原生渲染。
- **Robolectric 像素级渲染验证已撤回**：此前导出底栏位图得到纯白图（PNG 仅 567 字节、逐行扫描零深色像素），
  曾判断为「该环境图形栈不可靠」并删除相关测试。**这个判断是错的**。真正原因是
  `EinkBottomTabBar` 漏了 `setWillNotDraw(false)`——ViewGroup 默认 `willNotDraw = true`，
  框架直接跳过 `onDraw()`，所以顶部通栏线与选中下划线从未被绘制。
  纯白图是**真实缺陷的证据**，不是环境问题。已改用可断言的 `willNotDraw()` 属性锁死该契约
  （见 `EinkBottomTabBarDrawTest`），并保留这条记录说明误判过程。

## 过程中发现并修复的真实缺陷

### 1. `EinkBottomTabBar` 构造期 NPE（会导致应用启动即闪退）- **现象**：`ActivityMainLayoutTest` inflate `activity_main.xml` 时抛
  `InflateException: Error inflating class io.legado.app.ui.widget.EinkBottomTabBar`，
  根因 `NullPointerException: Cannot invoke "java.util.Collection.isEmpty()" because "this.items" is null`，
  栈指向 `EinkBottomTabBar.setBackground(EinkBottomTabBar.kt:241)` ← `<init>(EinkBottomTabBar.kt:40)`。
- **成因**：父类 `View` 在构造过程中会回调本类重写的 `setBackground()`，
  而此时 Kotlin 字段初始化尚未执行，`items` 仍是 null。这是 View 子类的经典构造陷阱。
- **修复**：`items` 改为 `by lazy { mutableListOf() }`；`indicatorPaint` 同样改 lazy；
  新增 `constructionDone` 标志，在 `init` 末尾置 true，`setBackground` /
  `setBackgroundColor` / `setBackgroundResource` 统一走 `refreshIfReady()`，
  构造期回调直接跳过。
- **意义**：若没有这条 Robolectric 布局测试，这个缺陷只会在真机上表现为
  「安装后打开即闪退」，排查成本远高于单测拦截。

### 2. 底栏墨色依赖全局主题而非自身背景- **现象**：`context.primaryTextColor` 在 `isDarkTheme` 为 true 时返回 `#FFFFFFFF`（纯白），
  若底栏自身背景是浅色（如 `#F0F0F3`），就会白底画白线、白字配白底，整条底栏视觉上消失。
- **修复**：新增 `effectiveBackgroundColor()` 从 `background` drawable 直接取色
  （规避 `setBackgroundColor` → `setBackground` 的内部转换链），
  再由 `ColorUtils.isColorLight()` 决定取深字还是浅字，
  使线条与文字色始终与底栏自身背景保持对比，不依赖全局主题判定。

### 3. `EinkBottomTabBar` 漏调 `setWillNotDraw(false)`（线条在真机上完全不显示）

- **现象**：Robolectric NATIVE 模式把底栏渲染成纯白位图，PNG 仅 567 字节，
  逐行扫描零深色像素——**顶部 1dp 通栏线与选中项 2dp 下划线一根都没有**。
  而所有 View 属性断言（颜色、visibility、selectedItemId、childCount）全部通过。
- **成因**：`ViewGroup` 默认 `willNotDraw = true`，框架据此直接跳过 `onDraw()`。
  自绘 ViewGroup 必须显式 `setWillNotDraw(false)` 才会收到绘制回调。
- **为何极难发现**：属性层面一切正常，只有真的画一遍或上机看屏幕才暴露；
  而底栏的两条线正是「极简纸书」定界语言的核心，没了就只剩悬空文字。
- **修复**：`init` 中调用 `setWillNotDraw(false)`，并新增 `EinkBottomTabBarDrawTest`
  用可断言的 `willNotDraw()` 属性锁死该契约（3 用例 × 2 SDK）。
- **测试有效性验证**：临时移除 `setWillNotDraw(false)` 后该测试 6 个用例全部失败，
  确认不是恒真的空断言；恢复后重新全绿。

### 4. `getPrimaryTextColor` 形参语义与名字相反，导致墨色取反（白底画白线）

- **现象**：修好 `willNotDraw` 后线条仍不可见。用探针实测：
  `getPrimaryTextColor(false)` 返回 `#FFFFFFFF`（纯白），
  位图逐像素扫描 `nonWhite = 0`。
- **成因**：`MaterialValueHelper.getPrimaryTextColor(dark: Boolean)` 的形参名叫 `dark`，
  但实现是 `if (dark) md_light_primary_text(#DE000000 深黑) else md_dark_primary_text(#FFFFFFFF 白)`。
  **传 `true` 得到深色字**，与形参名字的直觉相反。
  原实现写成「浅背景 → 传 false」，于是浅底配了白字。
- **影响范围**：`inkColor` 与 `applySelectedState` 两处都写反，
  底栏的文字色一并变成白色——整条底栏在白纸模式下几乎完全不可见。
- **修复**：浅背景传 `true`、深背景传 `false`，两处统一。
- **验证方式**：本环境 Gradle 测试任务多次返回陈旧 `test-results` XML，
  无法作为可靠证据，故改用 `javap -p -c` 反编译实际构建产物，
  直接读 `iconst` 指令确认参数顺序（详见
  [eink-paper-editorial-theme-bytecode.txt](eink-paper-editorial-theme-bytecode.txt)）：
  偏移 24 为 `iconst_1`→`getPrimaryTextColor(true)`，偏移 41 为 `iconst_0`→`getPrimaryTextColor(false)`，
  偏移 65 为 `iconst_0`→`setWillNotDraw(false)`。

## 残余风险与后续

1. **书架行高与分页联动未上机实测**：`bookshelf_v2` 键的逻辑正确性与单测已覆盖，
   但「升级后首帧无底部裁切」这条只能在真机上验证，属最高优先级待验项。
2. **宋体实际渲染观感未确认**：字体子集与加载路径已通过单测，但书名的宋体是否够「文库感」、
   字号 16sp 是否合适，必须看真机截图才能判断。
3. **弹窗主次按钮视觉未确认**：实心黑底白字的主按钮在夜间反白主题下是否仍成立，需真机验证。

# 墨水屏全链路去动画（eink-zero-animation）

> 状态：done · 日期：2026-12-02

## 目标

彻底清除应用内所有可控的转场、弹窗、控件与加载动画，消除墨水屏残影与无谓刷屏，不再依赖在 Android 9+ 已失效的 `ValueAnimator.sDurationScale` 隐藏 API 反射。

- G1：**页面切换零转场**：应用内所有 Activity 打开/关闭均无滑入、缩放或淡入淡出过渡，并在 Manifest 层面禁用 Android 14+ 预测性侧滑返回缩放动画。
- G2：**对话框与弹出菜单零动画**：全部 `DialogFragment`、`AlertDialog`、偏好设置弹窗与列表项 `PopupMenu` 瞬时显现与消失，彻底修正 `windowAnimations = 0` 回落系统默认动画的缺陷。
- G3：**全应用交互控件瞬间到位**：所有 `TabLayout`（书架分组栏等）、`SwitchCompat` / `ThemeSwitch`、`CheckBox`、`RadioButton` 与 `BottomNavigationView` 点击后 0ms 切换状态，无下划线滑动、无开关滑块动画、无水波纹/勾选渐变。
- G4：**消除高频循环刷屏动画**：`RefreshProgressBar` 在墨水屏模式下不再 60/120fps 循环 `invalidate()`，改以静态加载指示条替代；清空残留的 `smoothScroll` 与 `setCurrentItem(x)` 平滑滚动调用。
- G5：**可验证、零隐藏 API 依赖**：所有去动画措施均走 Android 官方公开 API，补充单元测试与 Robolectric 验证并经真机实测。

## 背景

代码审计定位出旧版「去动画」未能生效的 4 类根因：

| 类别 | 现行代码位置 | 失效根因 |
|---|---|---|
| 全局属性动画总开关失效 | `App.kt:316-326` | 反射隐藏字段 `ValueAnimator.sDurationScale` 在 Android 9+ 被屏蔽静默吞掉；且切前台时系统重置回 `1.0f`，导致所有 `TabLayout`、`Switch`、`CheckBox` 动画照常播放 |
| 页面切换仍滑入/缩放 | `AndroidManifest.xml:33`、`styles.xml:90-93`、`anim_none.xml`、`BaseActivity.kt:140,273` | Manifest 主题仍是 `AppTheme.Light`；`Style.NoAnimation` 缺 Activity 4 个转场属性；`anim_none.xml` 为空 `<set/>`；`overrideActivityTransition(..., 0, 0)` 在 OEM ROM 回落默认动画且 API 版本误判为 `TIRAMISU(33)` 而非 `UPSIDE_DOWN_CAKE(34)`；`startActivity` 未附 `FLAG_ACTIVITY_NO_ANIMATION` |
| 弹窗仍淡入缩放 + `PopupMenu` 展开动画 | `BaseDialogFragment.kt:50`、`BasePrefDialogFragment.kt:23`、`AndroidAlertBuilder.kt:150,164`、`*PreferenceDialog.kt`、5 处 `PopupMenu` | `attr.windowAnimations = 0` 语义为「不覆盖、沿用系统默认动画」，并非无动画；多处列表项菜单仍在用系统 `PopupMenu` |
| 持续刷屏与平滑滚动残留 | `RefreshProgressBar.kt:104-132`、`ThemeBottomNavigationVIew.kt`、`BooksFragment.kt`、`ExploreFragment.kt`、`RssFavoritesActivity.kt`、`UpLinearLayoutManager.kt` | `RefreshProgressBar.onDraw` 无限 `invalidate()`；底栏未禁 Material ActiveIndicator 动画；多处残留 `smoothScroll` / 单参 `setCurrentItem` |

## 范围与非目标

### 范围内

1. **Manifest、主题与空动画资源**：
   - `app/src/main/AndroidManifest.xml`：`<application>` 主题改为 `@style/AppTheme.EInk`，显式配置 `android:enableOnBackInvokedCallback="false"` 关闭 Android 14+ 预测性返回缩放动画。
   - `app/src/main/res/anim/anim_none.xml`：改为显式 0ms 静止动画 `<alpha android:duration="0" android:fromAlpha="1.0" android:toAlpha="1.0" />`（兼容 WM Shell 与所有 Dialog/Activity 过渡）。
   - `app/src/main/res/values/styles.xml`：
     - `Style.NoAnimation` 改为继承 `@android:style/Animation.Activity`，补全全部 `windowEnter/Exit`、`activityOpen/CloseEnter/Exit`、`taskOpen/CloseEnter/Exit` 指向 `@anim/anim_none`。
     - `AppTheme.EInk` 补充 `alertDialogTheme` / `dialogTheme` / `android:dialogTheme` 指向无动画墨水屏弹窗主题，并显式关闭 `android:windowDisablePreview` 或使用纯色背景避免转场闪烁。
2. **Activity 转场统一封口**：
   - `app/src/main/java/io/legado/app/base/BaseActivity.kt`：
     - 修正 `overrideActivityTransitionCompat()` 与 `finish()` 的 API 判定为 `Build.VERSION_CODES.UPSIDE_DOWN_CAKE`（API 34，顺带修复 Android 13 崩溃隐患），且传入 `R.anim.anim_none, R.anim.anim_none`（不再传 `0, 0`）。
     - 重写 `startActivity(intent, options)`：墨水屏模式下当 `options == null` 时自动附加 `Intent.FLAG_ACTIVITY_NO_ANIMATION` 与 `ActivityOptions.makeCustomAnimation(this, R.anim.anim_none, R.anim.anim_none).toBundle()`，一次性覆盖全应用所有 `startActivity` 调用。
     - `onCreateView` 全局拦截 `TabLayout` / `SwitchCompat` / `CheckBox` / `RadioButton`，自动替换为无动画墨水屏子类。
   - `app/src/main/java/io/legado/app/utils/ContextExtensions.kt`、`FragmentExtensions.kt`：统一附带 `FLAG_ACTIVITY_NO_ANIMATION`。
3. **弹窗与弹出菜单零动画**：
   - 7 处 `attr.windowAnimations = 0` 全部修正为 `attr.windowAnimations = R.style.Style_NoAnimation`：
     - `BaseDialogFragment.kt`、`BasePrefDialogFragment.kt`、`AndroidAlertBuilder.kt`（2 处）、`EditTextPreferenceDialog.kt`、`ListPreferenceDialog.kt`、`MultiSelectListPreferenceDialog.kt`。
   - 新增通用无动画页内覆盖菜单 `app/src/main/java/io/legado/app/ui/widget/EinkPopupMenu.kt`（沿用 `TitleBar.showEInkMenu` 已验证的同窗口 Overlay 方案，0ms 瞬现、按锚点就近定位且自动防越界），替换全应用列表项 `PopupMenu`（`CacheActivity`、`ChangeBookSourceAdapter`、`ChangeChapterSourceAdapter`、`ImportBookActivity`、`BookshelfManageActivity`）。
4. **全应用无动画交互控件**：
   - 新增 `app/src/main/java/io/legado/app/ui/widget/NoAnimWidgets.kt`：
     - `NoAnimTabLayout`：覆盖 `selectTab` / 指示器更新，瞬间将下划线与标签定位到位，彻底消除书架分组栏等所有 `TabLayout` 的横条滑动动画。
     - `NoAnimSwitchCompat` / `NoAnimCheckBox` / `NoAnimRadioButton`：在 `setChecked` / `toggle` 后立即 `jumpDrawablesToCurrentState()`，0ms 切态无滑块移动或勾选渐变。
   - `app/src/main/java/io/legado/app/lib/theme/view/ThemeSwitch.kt`：`setChecked` 同样立即 `jumpDrawablesToCurrentState()`。
   - `app/src/main/java/io/legado/app/lib/theme/view/ThemeBottomNavigationVIew.kt`：显式关闭 `isItemActiveIndicatorEnabled = false` 与 `itemRippleColor = ColorStateList.valueOf(Color.TRANSPARENT)`。
   - `app/src/main/java/io/legado/app/ui/widget/anima/RefreshProgressBar.kt`：墨水屏模式下 `isAutoLoading = true` 仅绘制一次静态加载细条、**绝不再循环调用 `invalidate()`**；`setSecondDurProgressWithAnim` 直接跳到目标进度不做插值动画。
5. **清除残留平滑滚动与无效反射**：
   - `BooksFragment.kt`、`ExploreFragment.kt`、`RssFavoritesActivity.kt`、`RssSortActivity.kt`、`UpLinearLayoutManager.kt`：墨水屏模式下全部改用瞬时 `scrollToPosition` / `scrollTo` / `setCurrentItem(index, false)`。
   - `App.kt`：移除在 Android 9+ 已失效且误导维护者的 `ValueAnimator.sDurationScale` 私有字段反射（或改为清晰的注释说明改由显式组件层零动画机制保障）。

### 非目标

- 手机系统层（ColorOS / HyperOS 等 ROM）在桌面启动/返回桌面时强制注入的系统级过渡动画、系统输入法软键盘升降动画，以及用户未关闭系统「开发者选项 → 动画缩放」时系统通知栏/权限弹窗自身的动画，属于操作系统窗口管理范畴，不在 App 能力边界内。
- 不改动漫画阅读器（`WebtoonRecyclerView` / `ReadMangaActivity`）的双指缩放手势交互。

## 验收标准

- **AC-1（静态清零核查）**：
  - 全仓库 `windowAnimations = 0` 清零（0 处匹配）；
  - `App.kt` 不再反射 `ValueAnimator.sDurationScale`；
  - `anim_none.xml` 为有效 0ms `<alpha>` 资源，`Style.NoAnimation` 包含全部 Activity/Window 转场项，`AndroidManifest.xml` 声明 `enableOnBackInvokedCallback="false"` 与 `AppTheme.EInk`。
- **AC-2（Activity 转场与 API 33/34 兼容）**：
  - `BaseActivity.overrideActivityTransitionCompat()` 与 `finish()` 使用 `UPSIDE_DOWN_CAKE`（API 34）并传入 `R.anim.anim_none`；
  - `BaseActivity.startActivity` 自动为墨水屏模式附加 `FLAG_ACTIVITY_NO_ANIMATION` 与 0ms `ActivityOptions`；
  - Robolectric 在 **API 33 与 API 34** 均能正常启动并关闭 `BaseActivity` 子类（无 `NoSuchMethodError`）。
- **AC-3（无动画控件行为正确）**：
  - `NoAnimTabLayout` 切换 Tab 时选中索引立即生效、指示器无滑动画；
  - `NoAnimSwitchCompat` / `ThemeSwitch` / `NoAnimCheckBox` / `NoAnimRadioButton` 切换选中态后状态立即生效且调用 `jumpDrawablesToCurrentState()`；
  - `RefreshProgressBar` 在 `isAutoLoading = true` 下 `onDraw` 不再触发循环 `invalidate()`，且 `setSecondDurProgressWithAnim` 一步到位。
- **AC-4（弹窗与页内菜单零动画）**：
  - `BaseDialogFragment` / `AndroidAlertBuilder` / 偏好弹窗窗口 `windowAnimations == R.style.Style_NoAnimation`；
  - `EinkPopupMenu` 在锚点附近以同窗口 Overlay 瞬现、点击菜单项触发回调并立即移除覆盖层，点击空白处关闭。
- **AC-5（真机实测与全量门禁）**：
  - 全量单元测试与新增 `EinkZeroAnimationRobolectricTest` 全部通过，Debug APK 构建成功；
  - PKT110 真机实测：切书架分组（Tab 下划线瞬切）、进出设置/书籍详情/关于页（零滑入）、开关拨动（瞬切）、弹出对话框与长按菜单（瞬现无缩放）、搜索加载（顶栏不再高频狂闪）；
  - 文档门禁 `tools/check-docs.ps1` 退出码 0。

## 验收标准 ↔ 测试用例映射

| 验收标准 | 测试用例 | 位置 |
|---|---|---|
| AC-1 | 静态 grep 检查（`windowAnimations = 0`、`sDurationScale`、Manifest/styles 核查） | `docs/evidence/eink-zero-animation-check.txt` |
| AC-2 | `EinkZeroAnimationRobolectricTest`（API 33 + API 34 启动/关闭 `SearchActivity` 无崩溃、`startActivity` 注入 `FLAG_ACTIVITY_NO_ANIMATION`） | `app/src/test/java/io/legado/app/ui/widget/EinkZeroAnimationRobolectricTest.kt` |
| AC-3 | `EinkZeroAnimationRobolectricTest`（`RefreshProgressBar` 不循环重绘、`NoAnimTabLayout` 瞬切、`NoAnimSwitchCompat`/`NoAnimCheckBox` 瞬切） | `app/src/test/java/io/legado/app/ui/widget/EinkZeroAnimationRobolectricTest.kt` |
| AC-4 | `EinkZeroAnimationRobolectricTest`（`EinkPopupMenu` 瞬现/点击回调/点击遮罩关闭） | `app/src/test/java/io/legado/app/ui/widget/EinkZeroAnimationRobolectricTest.kt` |
| AC-5 | `:app:testAppDebugUnitTest :app:assembleAppDebug` + PKT110 真机录屏/操作核验 + `tools/check-docs.ps1` | `docs/evidence/eink-zero-animation.verify.md` |

## 数据流与接口变化

- 新增 `EinkPopupMenu.show(anchor: View, menuRes: Int, onPrepare: ((Menu) -> Unit)? = null, onItemClick: (MenuItem) -> Boolean)`，替换原有 `PopupMenu` 弹出调用，保持原 `R.menu.*` 资源与回调逻辑不变。
- 新增 `NoAnimTabLayout`、`NoAnimSwitchCompat`、`NoAnimCheckBox`、`NoAnimRadioButton`，由 `BaseActivity.onCreateView` 自动接管 XML 充气，业务代码零侵入。
- `BaseActivity.startActivity(intent: Intent, options: Bundle?)` 统一注入无动画标记，现有各处 `startActivity(...)` 无需逐一修改。

## 边界情况与失败处理

1. **外部系统 Intent（如打开浏览器、分享、文件选择器）**：`BaseActivity.startActivity` 仅对同应用内跳转（`intent.component?.packageName == packageName` 或 `intent.`package` == packageName`）或常规跳转附加无动画参数；当调用方显式传入自定义 `options`（如共享元素过渡）时尊重调用方不覆盖。
2. **第三方库或非 `BaseActivity` 页面**：`AndroidManifest.xml` 已将 `<application>` 主题设为 `@style/AppTheme.EInk`，即便少数系统或第三方 Activity 也继承无动画窗口主题。
3. **`EinkPopupMenu` 屏幕边缘溢出**：菜单卡片测量宽高后按锚点坐标与根容器边界自动钳位（底部放不下时自动翻到锚点上方，右侧放不下时左移对齐），避免菜单超出屏幕无法点击。
4. **`RefreshProgressBar` 静态指示可见性**：`isAutoLoading = true` 时在顶部绘制一条完整清晰的静态细线（使用 `secondColor`），`isAutoLoading = false` 或 `clean()` 时立即清零隐藏，既提示「正在加载」又彻底消除墨水屏狂闪。

## 测试方案

- 单元测试与 Robolectric：`.\gradlew.bat :app:testAppDebugUnitTest :app:assembleAppDebug --console=plain`（JDK 17、`GRADLE_USER_HOME=D:\gradle-home`）。
- 文档门禁：`pwsh -NoProfile -File tools/check-docs.ps1`。
- 真机实测：安装 Debug APK 到已连接的 PKT110，实测页面切换、书架 Tab 切换、设置开关、弹窗、搜索加载条与页内菜单。

## 假设与风险

- **ColorOS 等彩色手机系统转场**：在普通彩色手机上关闭 `enableOnBackInvokedCallback` + 补齐 Activity 4 项 `anim_none` + `FLAG_ACTIVITY_NO_ANIMATION` + `overrideActivityTransition(R.anim.anim_none)` 后，应用内页面跳转动画可消除绝大多数甚至全部系统滑入；但如 ROM 对应用级窗口转场做强制白名单覆盖，最终仍以真墨水屏设备或开启系统「关闭动画」为准。
- **`BaseActivity.onCreateView` 拦截风险**：仅拦截上述 4 类明确的标准控件名（`TabLayout`、`SwitchCompat`、`CheckBox`/`AppCompatCheckBox`、`RadioButton`/`AppCompatRadioButton`），不拦截任何自定义子类，避免破坏既有自定义 View 的类型强转。

## 变更记录

- 2026-12-02：初版起草，待用户确认后开始实施。

## 决策记录
- 决策日期：2026-12-05（补记；实现完成于 2026-12-02，提交 `60fb1b923`）
- 决策：全部去动画措施走 Android 官方公开 API，不依赖隐藏 API；`windowAnimations = 0` 回落系统默认动画的缺陷改为显式指定零时长动画资源。
- 理由：隐藏 API 在目标 SDK 升级时会失效，而失效表现是「动画悄悄回来」，极难察觉。
- 被放弃的备选：全局反射置零动画时长——同样属隐藏 API 依赖且需系统权限。
- 未达成的 AC：无。见 `docs/evidence/eink-zero-animation.verify.md`。

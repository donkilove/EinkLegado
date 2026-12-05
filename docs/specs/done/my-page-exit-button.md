# 「退出」移至「我的」页右上角文字按钮（my-page-exit-button）

> 状态：done · 日期：2026-12-05

## 目标

把「退出」从「阅读与关于」二级页的列表项，改为「我的」页右上角的常驻文字按钮，并加确认对话框防误触。

- G1：**「退出」上移为一级入口**：从三级页（我的 → 阅读与关于 → 退出，2 次点击）变为「我的」页右上角常驻按钮，1 次点击可达。
- G2：**与书架「同步」视觉统一**：复用 `bg_eink_button_outline`（白底 1dp 黑框 2dp 圆角）的文字按钮，不用图标 —— 墨水屏上文字比图标更易识别。
- G3：**加退出确认对话框**：右上角是高频误触区域，且退出后需重新冷启动（墨水屏上代价不低），必须二次确认。
- G4：**二级页不再残留「退出」**：「阅读与关于」只保留书签、阅读记录、关于三项，名称与内容语义一致。

## 背景

### 现状

2026-12-05「我的」页重排（规格 `docs/specs/my-page-reorder.md`）后，「退出」仍留在 `myOtherScreen`（「阅读与关于」）内：

| 次序 | 入口 | 性质 |
|---|---|---|
| 1 | 内容管理 | 二级页 |
| 2 | WebDAV 设置 | 直接跳转 |
| 3 | 主题设置 | 直接跳转 |
| 4 | 其它设置 | 直接跳转 |
| 5 | 阅读与关于 | 二级页（含书签、阅读记录、关于、**退出**） |

用户当时明确要求「退出先归在里面，后面退出会做成按钮放到我的页面的右上角」，该事项登记为 TODO T-13。

### 问题

1. 「退出」是全局动作，却藏在三级页里，需 2 次点击。
2. 「阅读与关于」这个名称与「退出」语义不搭 —— 前三项都与阅读相关，只有「退出」不是。
3. 当前点击「退出」直接 `activity?.finish()`，无任何确认。

### 用户决策（2026-12-05）

1. 采用**文字按钮**（与书架「同步」一致的 `actionLayout` 方式），不用 menu 图标。
2. **要**退出确认对话框。

## 范围与非目标

### 范围内

1. **新增 `app/src/main/res/layout/view_my_exit_action.xml`**：
   - 样式对齐 `view_bookshelf_sync_action.xml`（`bg_eink_button_outline`、`minWidth 48dp`、`height 28dp`、`textSize 13sp`）；
   - 文字为 `@string/exit`。
2. **`app/src/main/res/menu/main_my.xml`**：新增 `menu_exit` 项，`app:actionLayout` 指向上述 layout，`app:showAsAction="always"`。
3. **`app/src/main/java/io/legado/app/ui/main/my/MyFragment.kt`**：
   - `onCompatCreateOptionsMenu` 中给 `menu.findItem(R.id.menu_exit)?.actionView` 挂点击回调（`actionLayout` 是自定义 View，Toolbar 不会把点击转成 `onOptionsItemSelected`）；
   - 新增 `confirmExit()`：弹出确认框，确认后 `activity?.finish()`；
   - `MyPreferenceFragment.onPreferenceTreeClick` 中移除 `"exit"` 分支。
4. **`app/src/main/res/xml/pref_main.xml`**：从 `myOtherScreen` 中删除 `exit` 那个 `Preference`。
5. **新增字符串 `exit_confirm`**（4 个语言包：`values`、`values-zh`、`values-zh-rTW`、`values-zh-rHK`）。
6. **`TODO.md`**：关闭 T-13。

### 非目标

- **不删除 `@string/exit`**：它仍被 6 个编辑页复用（`TxtTocRuleEditDialog`、`BookSourceEditActivity`、`RssSourceEditActivity`、`HttpTtsEditDialog`、`DictRuleEditDialog`、`CodeEditActivity`），作为「退出编辑」的标题。
- **不删除 `@drawable/ic_exit`**：删除 `exit` 的 `Preference` 后该图标在本页不再使用，但属共享资源，保留以免误伤。
- 不改动「阅读与关于」其余三项（书签、阅读记录、关于）的次序与 key。
- 不改动 `TitleBar` 组件本身（`main_my.xml` 本就是空菜单，直接加项即可）。
- 不改动其他页面的菜单。

### 已核实的引用安全性

| 核查项 | 结果 |
|---|---|
| `pref_main.xml` 中 `exit` 的 `Preference` | 唯一一处，删除后无连带引用 |
| `MyFragment.onPreferenceTreeClick` 的 `"exit"` 分支 | 唯一一处，随 Preference 一并移除 |
| `@string/exit` 的其他引用方 | 6 个编辑页（`alert(R.string.exit)` 作标题），**必须保留字符串** |
| `main_my.xml` 现状 | 空 `<menu>`，新增项无冲突 |
| `MyFragment.onCompatOptionsItemSelected` | 空 `when {}`，可直接扩展 |

## 验收标准

- **AC-1**：「我的」页右上角出现「退出」文字按钮，样式与书架「同步」一致（白底 1dp 黑框）；根页 5 项列表不变、仍一屏无翻页条。
- **AC-2**：点击「退出」弹出确认对话框，点「取消」不退出、点确认后应用关闭。
- **AC-3**：「阅读与关于」二级页只剩书签、阅读记录、关于三项；`pref_main.xml` 中 `exit` 的 `Preference` 已删除；`MyFragment` 中 `"exit"` 分支已移除。
- **AC-4**：`exit_confirm` 在 4 个语言包中均存在且文案正确；`@string/exit` 仍存在（6 个编辑页依赖）。
- **AC-5**：全量单元测试通过，Debug APK 构建成功；真机（PKT110）验证 AC-1~AC-3；文档门禁退出码 0。

## 测试方案

- 单元测试与 APK：`.\gradlew.bat :app:testAppDebugUnitTest :app:assembleAppDebug --console=plain`
- 静态核查：
  - `git grep -n '"exit"' -- app/src/main/java` 应只剩 `MyFragment` 之外零命中（即已移除）；
  - `pref_main.xml` 中 `android:key="exit"` 零命中；
  - 4 个语言包含 `exit_confirm`。
- 真机实测（PKT110）：
  - 「我的」页右上角出现「退出」按钮，样式正确；
  - 点击 → 确认框 → 取消（不退出）→ 再次点击 → 确认（应用关闭）；
  - 进入「阅读与关于」确认只剩 3 项。
- 文档门禁：`pwsh -NoProfile -File tools/check-docs.ps1`。

## 风险

- **确认对话框文案**：新增 `exit_confirm` 需在 4 个语言包中翻译，繁中按 tw/hk 用词区分，未经母语校对。
- **误触概率变化**：按钮移到右上角后更易触达，但已加确认框兜底。
- **夜间模式**：按钮背景 `bg_eink_button_outline` 需确认在夜间模式下反白正确（书架「同步」按钮已验证过同一 drawable，风险低）。
- **二级页导航**：`upTitleBarForSubScreen` 依赖 `myOtherScreen` 的 title，删除其子项不影响该逻辑。

## 决策记录
- 决策日期：2026-12-05
- 决策：「退出」改为「我的」页右上角常驻文字按钮，复用书架「同步」的 `bg_eink_button_outline` 样式，并加二次确认对话框。
- 理由：右上角是高频误触区，且退出后需重新冷启动，在墨水屏上代价不低；文字按钮比图标更易识别。
- 被放弃的备选：保留列表项只加确认框——2 次点击与语义不搭的问题未解决。
- 未达成的 AC：无。真机 PKT110 验证通过。**过程中发现并修复一个缺陷**：首版照搬书架按钮的 `layout_marginEnd` 不生效（书架右侧有 ⋮ 菜单占位、本页无），导致右侧 1dp 边框被屏幕边缘裁掉；改为外包 `FrameLayout` 提供 `paddingEnd="16dp"` 后右边距 56px、边框完整。
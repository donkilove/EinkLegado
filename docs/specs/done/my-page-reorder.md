# 「我的」页入口重排：拆掉设置二级页（my-page-reorder）

> 状态：done · 日期：2026-12-05

## 目标

把「我的」根页从「3 个二级页 + 1 个直接跳转」重排为「2 个二级页 + 3 个直接跳转」，让高频的 WebDAV 同步更靠前，并去掉一层多余的二级页跳转。

- G1：**拆掉「设置」二级页**：「主题设置」与「其它设置」原本都藏在「设置」二级页里，各需要 2 次点击才能到达。拆掉后两者直接成为根页入口，各只需 1 次点击。
- G2：**WebDAV 设置提升到第 2 位**：同步是本分支的核心能力（书架右上角有常驻「同步」按钮），却排在根页最后一位。提升到第 2 位，与使用频率匹配。
- G3：**「其它」改名「阅读与关于」**：该二级页内容为书签、阅读记录、关于、退出，前三项都与阅读相关，原名「其它」过于笼统。
- G4：**根页一屏可见**：重排后根页 5 项，必须仍能一屏放下、不出现翻页条（墨水屏上多一次翻页就是多一次全屏刷新）。

## 背景

### 现状

`app/src/main/res/xml/pref_main.xml` 定义根页 4 项：

| 次序 | 入口 | 性质 | 子项 |
|---|---|---|---|
| 1 | 内容管理 | 二级页（`myContentScreen`） | 书源管理、TXT 目录规则、替换净化、字典规则、回收站 |
| 2 | 设置 | 二级页（`mySettingScreen`） | 主题设置、其它设置 |
| 3 | 其它 | 二级页（`myOtherScreen`） | 书签、阅读记录、关于、退出 |
| 4 | WebDAV 设置 | 直接跳转（`web_dav_setting`） | — |

### 问题

1. 「主题设置」与「其它设置」各需 2 次点击，藏在「设置」二级页里；而「设置」这一层本身只含这 2 项，属于纯多余层级。
2. WebDAV 同步是核心能力，却排在最后一位。
3. 「其它」这个名字与其内容（书签、阅读记录、关于）不匹配。

### 用户决策（2026-12-05）

- 拆掉「设置」，主题/其它两项提到根页（根页 5 项）。
- 「退出」暂留在「阅读与关于」内；后续会改成按钮放到「我的」页右上角（不在本规格范围内）。
- WebDAV 设置提升到第 2 位。

## 范围与非目标

### 范围内

1. **`app/src/main/res/xml/pref_main.xml`**：
   - 删除 `mySettingScreen` 整个 `PreferenceScreen` 节点；
   - 将 `theme_setting` 与 `setting`（其它设置）两个 `Preference` 提升为根页直接条目，保留原 `key`；
   - 将 `web_dav_setting` 移至第 2 位；
   - `myOtherScreen` 的 `title` 由 `@string/other` 改为新字符串 `my_read_about`，`summary` 由 `@string/other_s` 改为新字符串 `my_read_about_s`。

   目标次序：

   | 次序 | 入口 | 性质 |
   |---|---|---|
   | 1 | 内容管理 | 二级页 |
   | 2 | WebDAV 设置 | 直接跳转 |
   | 3 | 主题设置 | 直接跳转 |
   | 4 | 其它设置 | 直接跳转 |
   | 5 | 阅读与关于 | 二级页 |

2. **字符串**（8 个语言目录：`values`、`values-zh`、`values-zh-rTW`、`values-zh-rHK`、`values-ja-rJP`、`values-es-rES`、`values-pt-rBR`、`values-vi`）：
   - 新增 `my_read_about`（阅读与关于）与 `my_read_about_s`（书签、阅读记录、关于、退出）；
   - 补齐 `values-zh-rTW` / `values-zh-rHK` 缺失的 `my_content_s`（现有缺口，会回落到英文）。

3. **`docs/specs/README.md`**：登记本规格。

### 非目标

- **不改动任何 Kotlin 代码**。`MyFragment.onPreferenceTreeClick` 已按 `key` 处理 `theme_setting` / `setting` / `web_dav_setting` / `bookmark` / `readRecord` / `about` / `exit`，条目提升到根页后 key 不变即可正常工作。
- **不删除 `@string/setting` 与 `@string/other`**。`setting` 仍被 `dialog_auto_read.xml`、`view_read_menu.xml`、`dialog_read_aloud.xml`、`main_rss.xml` 引用；`other` 保留以免误伤其他潜在引用。
- **不动「退出」的位置**，也不实现右上角退出按钮（用户明确留到后续）。
- 不改动 `MyFragment` 的二级页导航、`upTitleBarForSubScreen`、`setupPreferencePaging` 逻辑。
- 不改动「内容管理」与「阅读与关于」两个二级页的内部子项与次序。

### 已核实的引用安全性

| 字符串 | 引用方 | 处置 |
|---|---|---|
| `@string/setting` | `pref_main.xml` + 4 个布局/菜单 | 拆掉设置页后 `pref_main.xml` 不再用，但**保留字符串本身** |
| `@string/setting_s` | 仅 `pref_main.xml` | 不再引用，保留不删（避免误伤） |
| `@string/other` | 仅 `pref_main.xml` | 不再引用，保留不删 |
| `@string/other_s` | 仅 `pref_main.xml` | 不再引用，保留不删 |
| `myContentScreen` / `mySettingScreen` / `myOtherScreen` | 仅 `pref_main.xml` | `mySettingScreen` 节点整体删除，无其他引用方 |

## 验收标准

- **AC-1**：`pref_main.xml` 中 `mySettingScreen` 节点已删除；根页直接条目为 `web_dav_setting`、`theme_setting`、`setting` 三项，次序符合上表；`myContentScreen` 与 `myOtherScreen` 两个二级页保留且子项未变。
- **AC-2**：根页 5 项按「内容管理 → WebDAV 设置 → 主题设置 → 其它设置 → 阅读与关于」排列，标题显示为「阅读与关于」而非「其它」。
- **AC-3**：点击「主题设置」「其它设置」「WebDAV 设置」均能正确进入对应 `ConfigActivity`（`THEME_CONFIG` / `OTHER_CONFIG` / `WEB_DAV_CONFIG`），点击「阅读与关于」能进入二级页且子页标题为「阅读与关于」、返回箭头正常。
- **AC-4**：根页 5 项一屏可见，不出现翻页条（`page_bar` 隐藏）。
- **AC-5**：全量单元测试通过，Debug APK 构建成功，PKT110 真机实测上述 AC-1~AC-4，文档门禁 `tools/check-docs.ps1` 退出码 0。

## 测试方案

- 单元测试与 APK：`.\gradlew.bat :app:testAppDebugUnitTest :app:assembleAppDebug --console=plain`
- 静态核查：
  - `pref_main.xml` 中 `mySettingScreen` 已清零；
  - `git grep -n "mySettingScreen"` 无命中；
  - 8 个语言目录均含 `my_read_about` 与 `my_read_about_s`。
- 真机实测（PKT110）：根页次序、5 项一屏无翻页条、三项直接跳转可用、「阅读与关于」二级页标题与返回正常。
- 文档门禁：`pwsh -NoProfile -File tools/check-docs.ps1`。

## 风险

- **根页 5 项可能超出单页容量**导致出现翻页条，违反 AC-4。`setupPreferencePaging` 会自动分页，需真机确认；若确实溢出，需与用户确认是压缩条目高度还是接受翻页。
- **「阅读与关于」内含「退出」**，与该名称语义不完全吻合。用户已确认暂留，后续会改为右上角按钮。
- **多语言字符串**为人工翻译，8 个目录中非中文译文质量无法逐一验证。

## 决策记录
- 决策日期：2026-12-05
- 决策：拆掉只含 2 项的「设置」二级页，主题设置与其它设置提升为根页直接条目；WebDAV 设置由第 4 位移至第 2 位；「其它」改名「阅读与关于」。
- 理由：「设置」这一层是纯多余层级（每项都要 2 次点击）；WebDAV 同步是本分支核心能力却排最后；「其它」与其内容（书签、阅读记录、关于）语义不匹配。
- 被放弃的备选：保留「设置」二级页只调整内部次序——多余层级仍存在。
- 未达成的 AC：无。未改动任何 Kotlin：`onPreferenceTreeClick` 按 key 分发，条目提升后 key 不变即可工作。真机 PKT110 验证根页 5 项一屏无翻页条。
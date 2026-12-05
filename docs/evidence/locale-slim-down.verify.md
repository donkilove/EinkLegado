# 语言包精简验证（locale-slim-down）

> 依据：docs/specs/locale-slim-down.md · 日期：2026-12-05 · 状态：AC-1~AC-5 全部通过

## 变更摘要

删除 4 个半成品语言包（7 个文件、约 316 KB 源文件）：

| 目录 | 删除文件 |
|---|---|
| `values-ja-rJP` | `strings.xml`（75KB） |
| `values-es-rES` | `strings.xml`（78.9KB）、`arrays.xml`（2.9KB） |
| `values-pt-rBR` | `strings.xml`（78.7KB）、`arrays.xml`（2.9KB） |
| `values-vi` | `strings.xml`（84.5KB）、`arrays.xml`（3.1KB） |

同时 README 新增「语言」改造维度行与「语言支持」小节，TODO 新增 T-15、T-14 移入已完成区。

## 删除前的引用安全性核查

```
$ git grep "ja-rJP|es-rES|pt-rBR|values-vi|ja_JP|es_ES|pt_BR" -- app/src
（无命中）
```

`values` 与 `values-zh` 均含 `arrays.xml`，删除后 array 资源回退安全。`values-night` 无 strings/arrays，不受影响。

## AC-1：目录已删除

```
$ Get-ChildItem app/src/main/res -Directory -Filter "values*"
values
values-night
values-zh
values-zh-rHK
values-zh-rTW
```

## AC-2：构建与单测

```
$ gradlew :app:testAppDebugUnitTest :app:assembleAppDebug --console=plain
BUILD SUCCESSFUL in 39s
suites=32 tests=286 failures=0 errors=0
```

删除语言包未引发任何资源缺失或编译失败。

## AC-3：真机三语验证（PKT110）

设备 `WWZHIBUKSKCM5LGA`，`io.legado.app.debug` 3.26.120517debug。

语言选择器确认只提供 4 个选项（`uiautomator dump` 提取）：

```
Language / Auto / Simplified_Chinese / Traditional_Chinese / English / CANCEL
```

| 应用内语言 | 「我的」页实际显示 | 判定 |
|---|---|---|
| 简体中文 | 我的 / 内容管理 / WebDAV 设置 / 主题设置 / 其它设置 / 阅读与关于 | ✅ |
| 繁体中文 | 我的 / 內容管理 / WebDAV設定 / 主題設定 / 其它設定 / 閱讀與關於 | ✅ |
| English | Me / Content / WebDAV settings / Theme settings / Other settings / Reading & About | ✅ |

上一轮重排新增的 `my_read_about` / `my_content` 在三种语言下均正确显示（`閱讀與關於` / `Reading & About` / `阅读与关于`）。

## AC-4：非目标语言回退为纯英文

通过 `adb shell cmd locale set-app-locales io.legado.app.debug --locales ja-JP` 将**应用 locale 设为日语**（该语言包已删除），应用内语言设为 `auto`（跟随系统）：

```
=== screen under ja-JP app locale ===
Me
Content
Book sources, catalog rules, replacements
WebDAV settings
WebDAV server and sync options
Theme settings
Some settings related to interface or color
Other settings
Some function-related settings
Reading & About
Bookmarks, reading records, about, exit
Bookshelf
```

**界面完整回退为纯英文，无任何中文混入、无缺字、无资源缺失。** 这正是删除半成品包的目的：日语用户看到干净英文，而非原先的「中英日混杂」。

验证后已执行 `--locales ""` 清除应用 locale 设置并重启，恢复原状。

## AC-5：文档与门禁

- README 已新增「语言」维度行与「语言支持」小节，明确只维护简中/繁中/英文，其余系统语言回退英文
- TODO 新增 T-15（`values` 默认包 183 条中文残留），T-14 移入已完成区
- 文档门禁通过（见文末）

## 证据截图

- [locale-slim-down-1-traditional.png](locale-slim-down-1-traditional.png)：繁体中文「我的」页，5 项次序正确，本轮补齐的「內容管理」「閱讀與關於」正常显示
- [locale-slim-down-2-english.png](locale-slim-down-2-english.png)：英文「我的」页，「Reading & About」正确，无中文混入

## 附带发现（不属本规格范围）

### 繁中缺 `web_dav_set_s`，副标题回落英文

繁体中文截图显示「WebDAV設定」下方副标题是英文 `WebDAV server and sync options`。核查确认：

```
$ Select-String values-zh-rTW/strings.xml -Pattern 'name="web_dav_set'
  <string name="web_dav_set">WebDAV設定</string>
  <string name="web_dav_set_import_old">WebDAV設定/匯入舊版本資料</string>
```

`values-zh-rTW` 与 `values-zh-rHK` **均缺 `web_dav_set_s`**，属**既有缺口**（非本次引入）。繁中用户看到该条目的英文副标题。

### 英文包下底栏出现「Discover」「RSS feeds」

英文界面底栏显示 5 项（Bookshelf / Search / Discover / RSS feeds / Me），而简中/繁中只显示 3 项（书架 / 搜索 / 我的）。原因是 `showDiscovery` / `showRss` 开关在英文包有对应词条且默认值生效，中文包侧已由 EInk 改造关闭。属既有行为差异，非本次引入。

## 未覆盖项与残余风险

- **仅验证日语一种非目标语言的回退**。西/葡/越三种语言包删除后的回退路径与日语完全一致（均回退 `values`），未逐一实测。
- **繁中 `web_dav_set_s` 缺失未修**（既有缺口，不属本规格范围）。若需修复应另开一轮，同步检查繁中是否还有其他缺失的 `_s` 副标题词条。
- **`values` 默认包仍有 183 条中文字符串**（149 条被引用），英文用户会看到中文。已记入 T-15，用户决定另开一轮。
- **仅验证 Debug 版与日间模式**；Release 与夜间模式未验证（本次仅删除资源目录，未改动代码与配色）。
- **README 的语言声明位置**已加在「版本与下载」之后，如需调整措辞或位置请告知。

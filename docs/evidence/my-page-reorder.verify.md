# 「我的」页入口重排验证（my-page-reorder）

> 依据：docs/specs/my-page-reorder.md · 日期：2026-12-05 · 状态：AC-1~AC-5 全部通过

## 变更摘要

`app/src/main/res/xml/pref_main.xml` 删除 `mySettingScreen` 二级页，「主题设置」「其它设置」提升为根页直接条目；`web_dav_setting` 由第 4 位移至第 2 位；`myOtherScreen` 标题由「其它」改为「阅读与关于」。8 个语言目录新增 `my_read_about` / `my_read_about_s`，并补齐 `values-zh-rTW` / `values-zh-rHK` 缺失的 `my_content` / `my_content_s`。

**未改动任何 Kotlin 代码** —— `MyFragment.onPreferenceTreeClick` 按 key 分发，条目提升后 key 不变即可工作。

## 静态核查

```
$ git grep -c "mySettingScreen" -- app/src
app/src/main/res/xml/pref_main.xml:1     ← 仅注释中的说明文字，节点已删
```

8 语言目录字符串覆盖（`my_read_about` / `my_read_about_s` / `my_content` / `my_content_s`）：

| 目录 | read_about | read_about_s | my_content | my_content_s |
|---|---|---|---|---|
| values | 1 | 1 | 1 | 1 |
| values-zh | 1 | 1 | 1 | 1 |
| values-zh-rTW | 1 | 1 | 1（本次补） | 1（本次补） |
| values-zh-rHK | 1 | 1 | 1（本次补） | 1（本次补） |
| values-ja-rJP | 1 | 1 | 0（原本缺） | 0（原本缺） |
| values-es-rES | 1 | 1 | 0（原本缺） | 0（原本缺） |
| values-pt-rBR | 1 | 1 | 0（原本缺） | 0（原本缺） |
| values-vi | 1 | 1 | 0（原本缺） | 0（原本缺） |

8 个文件均无重复 `name`。4 个非中文目录的 `my_content` 缺失为**改动前既有状态**（会回落英文），不在本规格范围内。

## 构建与单测

```
$ gradlew :app:testAppDebugUnitTest :app:assembleAppDebug --console=plain
BUILD SUCCESSFUL in 1m 13s
suites=32 tests=286 failures=0 errors=0
```

## 真机验证（PKT110，1216×2640）

设备 `WWZHIBUKSKCM5LGA`，`io.legado.app.debug` 3.26.120516debug（versionCode 17365）。

### AC-1 / AC-2：根页 5 项次序

`uiautomator dump` 提取的根页条目 bounds（次序自上而下）：

| 次序 | 入口 | bounds | 性质 |
|---|---|---|---|
| 1 | 内容管理 | `[196,370][1160,452]` | 二级页 |
| 2 | WebDAV 设置 | `[196,622][1160,704]` | 直接跳转 |
| 3 | 主题设置 | `[196,874][1160,956]` | 直接跳转 |
| 4 | 其它设置 | `[196,1126][1160,1208]` | 直接跳转 |
| 5 | 阅读与关于 | `[196,1378][1160,1460]` | 二级页 |

「设置」二级页已消失；第 5 项标题显示为「阅读与关于」，副标题「书签、阅读记录、关于、退出」。

### AC-3：跳转正确性

逐项点击并核对目标页内容：

| 点击项 | 目标 Activity | 页面首屏内容 | 判定 |
|---|---|---|---|
| 主题设置 | `ConfigActivity` | 主题设置 / 夜间模式 / 软件设置 | ✅ |
| 其它设置 | `ConfigActivity` | 其它设置 / 语言与界面 / 阅读与更新 / 网络 / 存储与缓存 / 书源与安全 / 调试 | ✅ |
| WebDAV 设置 | `ConfigActivity` | WebDAV 设置 / 服务器地址 `https://dav.jianguoyun.com/dav/` / 账号 / 密码 / 子文件夹 `legado` / 同步设置 | ✅ |
| 阅读与关于 | 二级页（Fragment 返回栈） | 标题「阅读与关于」+ 返回箭头 / 书签 / 阅读记录 / 关于 / 退出 | ✅ |
| 内容管理 | 二级页 | 内容管理 / 书源管理 / TXT 目录规则 / 替换净化 / 字典规则 / 回收站 | ✅ |

「阅读与关于」二级页标题栏正确显示返回箭头；按系统返回键可退回「我的」根页且根页 5 项完整恢复。

### AC-4：一屏可见无翻页条

根页 5 项全部位于 y=370~1460 区间内，屏幕可视区域到 y=2479（底栏上沿）。截图确认底部**无 `page_bar` 翻页条**，无需翻页。

### AC-5：回归与稳定性

- 全量单测 286 用例 / 32 套件，0 失败
- 真机整个验证过程 `FATAL EXCEPTION` 无命中，进程存活（PID 19101）
- 真实坚果云 WebDAV 配置（账号、子文件夹 `legado`）完好可见，未受重排影响

## 证据截图

- [my-page-reorder-1-root.png](my-page-reorder-1-root.png)：根页 5 项新次序，一屏无翻页条，第 5 项已改名「阅读与关于」
- [my-page-reorder-2-read-about.png](my-page-reorder-2-read-about.png)：「阅读与关于」二级页，标题与返回箭头正常，4 个子项齐全

## 未覆盖项与残余风险

- **「退出」仍留在「阅读与关于」内**，与该名称语义不完全吻合。用户已确认暂留，后续会改为「我的」页右上角按钮（另开规格）。
- **4 个非中文目录缺 `my_content` / `my_content_s`**，为改动前既有缺口，未在本轮补齐（会回落英文）。若需完整本地化应另开一轮。
- **非中文译文未经母语校对**：`my_read_about` 的西语 / 葡语 / 越南语译名为人工翻译，ja-rJP 沿用英文（与该目录既有风格一致 —— 其 `theme_setting` 等也未翻译）。
- **仅验证 Debug 版**；Release 未验证（本次未改动 Kotlin 代码，仅 XML 与字符串，R8 混淆风险极低）。
- **仅在日间模式验证**，未切换夜间模式复核配色（条目布局与配色无关，风险低）。
- **未验证长文案溢出**：`my_read_about_s` 在西语等较长译文下是否会在小屏折行未实测。

# search-tab-and-back 验证证据

> 生成：2026-12-02 · 规格：docs/specs/search-tab-and-back.md · 状态：完成
> 原始输出：search-tab-and-back-check.txt

## AC ↔ 验证映射

| 验收标准 | 做法 | 结果 | 原始输出 |
|---|---|---|---|
| AC-1（8 种底栏开关路由无错位） | `MainTabRouterTest` 穷举 8 种组合与双向映射 | 通过 | `search-tab-and-back-check.txt` |
| AC-2（底栏常驻且高亮） | `SearchBackRobolectricTest` + PKT110 真机点底栏搜索截屏核验 | 通过 | `search-tab-and-back-1-tab.png` |
| AC-3（Tab 内系统返回键） | `SearchBackRobolectricTest` 两段式返回 + 真机 `keyevent 4` 实测 | 通过 | `search-tab-and-back-2-back-to-shelf.png` |
| AC-4（独立 SearchActivity 返回修复） | `SearchBackRobolectricTest` 聚焦态返回 + 真机从书籍详情进独立搜索页按返回实测 | 通过 | `search-tab-and-back-check.txt` |
| AC-5（切离清理与不强抢焦点） | `SearchBackRobolectricTest` + 真机切入搜索 Tab 未强弹键盘核验 | 通过 | `search-tab-and-back-1-tab.png` |
| AC-6（全量回归与门禁） | `:app:testAppDebugUnitTest`（198 passed）+ `tools/check-docs.ps1` | 通过 | `search-tab-and-back-check.txt` |

## Red（失败先行）

- 缺陷根因由代码与真机直接复现：`MainActivity` 点 `menu_search_page` 走 `startActivity<SearchActivity>()` 跳离主界面；`SearchActivity.finish()` 在 `searchView.hasFocus()` 时中止退出导致高版本 Android 焦点回弹死循环。

## Green（通过）

- 命令：`.\gradlew.bat :app:testAppDebugUnitTest :app:assembleAppDebug --console=plain`（通过 198 / 失败 0 / 共 198）
- 命令：`pwsh -NoProfile -File tools/check-docs.ps1`（退出码 0）

## 未达成 / 主动放弃

无。

## 残余风险与后续

- 排查 Robolectric SDK 33 时顺带发现既有代码 `BaseActivity.kt:140, 273` 对 `overrideActivityTransition` 判的是 `TIRAMISU`（API 33）而非 `UPSIDE_DOWN_CAKE`（API 34），属历史遗留未在本规格范围内改动，后续如适配 Android 13 机器可一并修正。

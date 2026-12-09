# about-page-paging 验证证据

> 生成：2026-12-09 · 规格：docs/specs/about-page-paging.md · 状态：完成
> 原始输出：about-page-paging-*.png、pager-variable-height-pages-red.txt / green.txt

## 需求

「关于」页原为 `NestedScrollView` 上下拖动，与书架、目录、阅读记录等页面的「按页切换」
不一致；墨水屏上滚动会累积残影。改为左右翻页。

用户明确的三条要求：
1. 卡片整体作为条目（不拆分到两页）
2. 用公用组件，**不要按钮**（纯滑动）
3. 内容一页放得下时隐藏翻页栏

## AC ↔ 验证映射

| 验收标准 | 做法 | 结果 | 证据 |
|---|---|---|---|
| AC-1 不再滚动，改为左右翻页 | 模拟器实测滑动翻页 | 通过 | 1-page1 / 2-page2 |
| AC-2 卡片不被拆分 | 5 条目划分，逐页目视 | 通过 | 1-page1 / 2-page2 |
| AC-3 一页放得下时隐藏翻页栏 | `PageFitCalculator` 的 `needsPageBar` | 通过（关于页 2 页，正常显示） | 1-page1 |
| AC-4 翻页栏无按钮 | `EinkPager.init` 统一 `showButtons = false` | 通过（截图无按钮） | 1-page1 |
| AC-5 原有入口行为不变 | `AboutPagerTest` 逐页收集 8 个入口 | 通过 | green |
| AC-6 品牌名宋体、版本复制、分享菜单 | `AboutPagerTest` + 目视 | 通过 | 1-page1 |

## Red（失败先行）

`AboutPagerTest` 7 个用例，实现前全部失败（编译期与运行期）：

- 首次运行：7 失败，根因 `AppConst.appInfo` 在 Robolectric 下 NPE（`versionName!!` 为 null）
- 补 `versionName` 后：5 通过 / 2 失败
  - `条目按卡片整体划分 expected:<5> but was:<1>` —— 发现 `EinkPager` 只把**当前页切片**交给 adapter
  - `所有入口条目均存在 expected:<8> but was:<0>` —— 需逐页翻过去才能见到全部入口

修正测试接触面后全绿。另做反证：把 `buildItems()` 减为 2 个条目，测试如期失败，
证明断言非空转。

## Green（通过）

- `.\gradlew.bat :app:testAppDebugUnitTest --rerun-tasks`：测试类 42 / 用例 364 / 失败 0
- 文档门禁：I1/I2/I3 通过

## 过程中发现并修复的两个缺陷

### 1. 翻页栏语义错误（本次引入）

`itemName` 传了「页」，导致显示「共 5 页」——但 5 是**条目数**，与「1 / 3」自相矛盾。
`itemName` 是条目单位（其他页传「本」「条记录」）。已改为「项 / 項 / items」。

### 2. 总页数抖动（EinkPager 变高模式既有缺陷）

真机复现：第 1 页 `1 / 3`，第 2 页 `2 / 2`。根因在 `EinkPager` 变高模式把「当前页条数」
当作所有未测页的估算值，各页条数不同时 `pageCount` 随之变化。

关于页是首个条目高度差异极大的变高模式使用者（Hero ~700px vs 脚注 ~80px），
把该缺陷暴露了出来。已单独开规格修复，详见 `pager-variable-height-pages.verify.md`。

## 未达成 / 主动放弃

无。

## 残余风险与后续

1. **真机未复验**：本次验证在模拟器 `eink_test`（1080×2340）完成，未在 PKT110 真机上验证。
   墨水屏的实际残影表现需真机确认。
2. **`SearchFragment` / `ChangeBookSourceDialog` 未逐一实测**：两者同为变高模式，
   受 `Paginator.setPageSizes` 改动影响。代码路径已由 `PaginatorTest` 23 个既有用例覆盖，
   但未做界面级回归。
3. **大屏设备**：关于页在平板上若一页放得下，翻页栏应隐藏（AC-3）。逻辑由
   `PageFitCalculator` 保证，未在大屏设备实测。

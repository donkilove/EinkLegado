# eink-paging-and-polish 验证对照表

| 验收标准 | 结果 | 证据 |
|---|---|---|
| AC-1：搜索结果、换源弹窗、阅读记录接入 `EinkPager` v2 与 `PageBar` | 通过 | `eink-paging-and-polish-1-readrecord.png`、`eink-paging-and-polish-3-search-paged.png`、`eink-paging-and-polish-check.txt`（实测 229 本结果分页 1/58→2/58 瞬时翻页且悬浮钮零遮挡） |
| AC-2：4 个管理页开启 `uniformItemHeight = true` 与独立 `cacheKey` | 通过 | `BookSourceActivity` / `ReplaceRuleActivity` / `TxtTocRuleActivity` / `DictRuleActivity` 代码核查与 `eink-paging-and-polish-check.txt` |
| AC-3：全应用弹窗统一 1dp 高对比边框且无灰暗蒙层；剩余 `PopupMenu(` 清零；`ReadMenu.sourceMenu` 删除 | 通过 | `eink-paging-and-polish-2-dialog-border.png`（确认纯白背景无灰暗遮罩 + 锐利 1dp 纯黑实线边框）、`git grep` 静态核查 |
| AC-4：全量单测通过、Debug APK 构建与 PKT110 真机零崩溃、文档门禁退出码 0 | 通过 | 208 单测全绿、`BUILD SUCCESSFUL`、PKT110 真机 0 `AndroidRuntime:E`、`tools/check-docs.ps1` 退出码 0 |

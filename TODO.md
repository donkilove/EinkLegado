# TODO

只装**未闭环**事项。完成即时移出（规格完成则迁入 `docs/specs/done/`）。

| 编号 | 事项 | 背景 | 下一步 |
|---|---|---|---|
| T-3 | 单元测试覆盖面仍然很窄 | 已有 286 个用例（本轮新增 `LegacySyncFilesCleanupTest` 10 个），但仓库 849 个主源文件里多数逻辑仍无测试。已确认 `innerRule` 为零调用点的死 API 未再投入；`ContentHelp.reSegment`（630 行启发式正文重排）因缺乏「何为正确分段」的判定标准而未测 | 优先补有明确对错标准、且有真实调用点的类；`reSegment` 若要测需先与用户定义验收标准 |
| T-12 | 「现代文库风」改造：`PageBar` 按钮形态与规格字面有偏差 | 规则 G2 要求显示 `‹ 上一页 \| N / M · 共 X 本 \| 下一页 ›`，但 `EinkPager.init()` 统一设 `pageBar.showButtons = false`，实际只显示页码，翻页靠水平滑动。**这是既有分页引擎的取舍，非本次引入**，且水平滑动实测可用（第 1 页→第 2 页验证通过） | 若希望列表底部出现可见的翻页按钮，需改动 `EinkPager` 并重新评估与手势翻页的冲突；当前形态已能满足「看页码 + 滑动翻页」的实际使用 |
| T-16 | 段评（章节评论）功能是完整死链，用户需要修复 | 2026-12-14 调查确认整条链路从未接通：`BookSource.stringToReviewRule()` 恒返回 `null`（`BookSource.kt:309`）、书源编辑页的段评配置区整段被注释（`BookSourceEditActivity.kt:403-413`）、`ReviewColumn` 的唯一构造点被注释（`TextChapterLayout.kt:1220`）、`ChapterProvider.reviewPaint` 初始化被注释（181-183 行）、`BookChapterReview` 实体零 DAO 零查询、8 条段评字符串仅被注释代码引用。即书源里的段评规则**存不进、编辑页看不到、渲染列不画、数据表不查**。上游 Legado 有此功能，本分支从一开始未接完。**用户于 2026-12-14 明确表示段评有用、需要修好**，故不清理，转为待实现事项 | 需先与用户确认验收标准（段评要支持哪些能力：仅展示？还是含点赞/回复/发布？`ReviewRule` 里 `voteUpUrl` / `postReviewUrl` / `deleteUrl` 等字段注释写着「这些功能将在以上功能完成以后实现」）。实现顺序建议：① 打通规则存取（`stringToReviewRule` / `reviewRuleToString` 与 `getReviewRule`）② 恢复书源编辑页的段评配置区 ③ 恢复 `TextChapterLayout` 的 `ReviewColumn` 构造与 `reviewPaint` 初始化 ④ 补 `BookChapterReview` 的 DAO 与查询 ⑤ 恢复 8 条段评字符串的引用。**注意**：`ContentTextView.kt:192` 的 `is ReviewColumn` 分支目前只 toast「Button Pressed!」，需一并实现真实交互 |

## 已知约定（不是待办，改动这些代码前先读）

| 编号 | 约定 | 现状与理由 |
|---|---|---|
| T-9 | `AppConfig.bookGroupStyle` / `bookshelfLayout` 两个 getter 恒返回 `0` | 2026-11-23 调查确认：两者**无任何读取方**，其 setter 也无人调用，属事实上的只读约定。`BackupConfig` 引用的是 `PreferKey` 常量，与这两个属性无关，因此删除**不会**影响旧备份恢复——此前 TODO 中的该说法有误，已纠正。**仍建议保留**：getter 固定返回 0 是「墨水屏专属，书架布局固定」这一设计决策在代码中的显式痕迹，删除会让后续改书架的人无从得知该约定。若将来真要清理，正确做法是补足注释或改写为常量，而非直接删除。详见 `docs/evidence/backlog-cleanup-2-verify.md` |
| T-11 | `Theme.Light` / `Theme.Dark` 主题样式分支永不返回 | `ThemeConfig.getTheme()` 因 `isEInkMode` 恒为 true 而固定返回 `Theme.EInk`。**但这是规格明确保留的回退退路**，且 `BookInfoActivity:116` 显式传 `toolBarTheme = Theme.Dark` 绕过了 `getTheme()`，删分支会破坏它。注意：78 处 `isEInkMode` 引用绝大多数是**当前生效的 EInk 实现**不是死代码；`isNightTheme`（深色渲染）完全活跃，阅读菜单日夜按钮仍在用。详见 `docs/evidence/p3-deadcode-verify.md` | 若要清理须按顺序：①先把 `isEInkMode` 改成真实可配置开关 ②确认产品不再需要浅色/深色主题 ③再统一删除并更新 eink-only 决策记录。跳过①直接删会得到「既不能切主题、代码里又没痕迹」的半成品 |

## 已完成但曾登记于此的事项

| 编号 | 事项 | 完成日期 | 处理 |
|---|---|---|---|
| T-1 | `kotlin.build.report.dir` 写死绝对路径 | 2026-11-23 | 调查发现该属性已被 Kotlin 2.3.10 **废弃**，设置它只产生警告且不生效（报告固定落 `build/reports/kotlin-build`）。已删除该行，警告消失 |
| T-2 | 构建环境前置条件未固化 | 2026-11-23 | 写入 `README.md` 新增的「Build-构建环境」一节：JDK 17、`GRADLE_USER_HOME` 同盘符，含报错原文与命令 |
| T-5 | `fingerprint` 用 32 位 `hashCode()` | 2026-11-23 | 新增 `SyncFingerprint`，改用 SHA-256 并加 `v2:` 前缀；旧值可被 `isLegacy` 识别，升级当次走「本地为准」保守分支 |
| T-6 | 书架网格视图与 style2 为死代码 | 2026-11-23 | 已清理。删除 13 个文件（6 源码 + 7 布局），详见 `docs/specs/done/bookshelf-deadcode.md`；真机验证通过 |
| T-7 | 文档门禁未在 CI 中运行 | 2026-11-23 | 用户决定不使用 CI。本地钩子已启用，并在 README 门禁一节补充「新克隆必须手动跑 install-hooks.ps1」 |
| T-10 | 书架删书后页码收敛未真机验证 | 2026-11-23 | 真机验证通过：24 本 5 页 → 在第 5 页用应用自带功能删书 → 自动跳回第 1 页并显示「第 1 / 3 页（共 14 本）」，无越界空页；末页 4 本完整可见。详见 `docs/evidence/backlog-cleanup-2-verify.md` |
| T-4 | 同步的 DAO 写入层无测试 | 2026-11-23 | 已闭环。抽出 `DbProvider` 让 `appDb` 可注入（827 处调用点零改动），给 `dbCallback` 加 `skipSeedData` 开关，引入 Robolectric 4.14.1 与内存库，新增 14 个 DAO 用例覆盖增删、去重、书源保护、计数与无副作用。全量 120 用例通过。详见 `docs/evidence/dao-testable-verify.md` |
| T-8 | 旧版同步指纹升级后无自动清理 | 2026-12-05 | **前提已消失，无需观察**：v6 重构（`3378a3860`）删除了 `SyncState` 与「检测到旧版指纹」日志，该日志在 v6 之后的任何提交中都不存在（`git log 3378a3860..HEAD -S` 为空），观察对象本身没了；v6 重构后已发布 4 个版本，远超「一个版本」。**顺带清掉两个孤儿文件**：v6 的本机状态改落 `filesDir/sync_v6/`，而旧版 `filesDir/sync_state.json` 与 `filesDir/pending_progress.json` 既无读取方也无写入方，升级用户手机上一直留着。新增 `LegacySyncFilesCleanup` 在 `App.onCreate` 一次性删除二者（只删精确文件名、不递归、不碰 `sync_v6/`），10 个用例钉住安全边界，全量 286 用例 0 失败。**真机（PKT110）已验证**：`sync_state.json`（真实内容为 `v2:<sha256>`，非本条原记述的 32 位 hashCode）被删除、`sync_v6/` 五个文件完好、二次启动幂等、10 本书进度逐行未变、手动同步 `lastSuccessAt` 正常推进、无崩溃。本机无 `pending_progress.json`，故「删该文件不丢 v5 离线进度」仍只有代码推理（v6 的 `exportDevicePayload` 从 `db.bookDao.all` 重新导出）。详见 `docs/evidence/legacy-sync-files-cleanup.verify.md` |
| T-14 | 4 个非中文语言包缺「内容管理」词条，显示成英文 | 2026-12-05 | **事项本身已作废**。登记时记录 `values-ja-rJP` / `values-es-rES` / `values-pt-rBR` / `values-vi` 四个目录从来就没有 `my_content` / `my_content_s`（`git show HEAD:` 可证，属既有缺口），且 `values-ja-rJP` 本身基本未翻译（1182 条字符串仅 110 个假名字符）。用户决定**只支持简体中文、繁体中文、英文**，这 4 个半成品语言包已整体删除（共 7 个文件、约 316 KB），缺失词条的问题随之消失。详见 `docs/specs/locale-slim-down.md` 与 `docs/evidence/locale-slim-down.verify.md` |
| T-13 | 「退出」仍藏在「阅读与关于」二级页内，与该名称语义不搭 | 2026-12-05 | 已闭环。按用户决策实现为右上角文字按钮（复用书架「同步」的 `bg_eink_button_outline` 样式）+ 退出确认对话框；`pref_main.xml` 的 `exit` 项与 `MyFragment` 的 `"exit"` 分支均已移除；新增 `exit_confirm` 四语言，`my_read_about_s` 同步去掉「退出」。**真机（PKT110）验证通过**：确认框弹出、点「否」不退出、点「是」Activity 关闭、二级页只剩 3 项、全程无崩溃。**过程中发现并修复一个缺陷**：首版照搬书架按钮的 `layout_marginEnd` 不生效（书架右侧有 ⋮ 菜单占位、本页无），导致右侧 1dp 边框被屏幕边缘裁掉；改为外包 `FrameLayout` 提供 `paddingEnd="16dp"` 后右边距 56px、边框完整。详见 `docs/specs/my-page-exit-button.md` 与 `docs/evidence/my-page-exit-button.verify.md` |
| T-15 | `values` 默认包（英文兜底）有 183 条中文字符串，英文用户看到中英混杂 | 2026-12-05 | 已闭环。149 条全译为英文、34 条死条目四包同步删除、简中回填 83 条防退化、繁中 tw/hk 各补 173 条；四个语言包对齐 1342 条且 key 集合完全一致。静态验证全部通过（values 含汉字 0、简繁缺失 0、占位符不匹配 0）。**真机三语界面核对由用户于 2026-12-05 确认完成**（该确认为口述补记，未落盘截图，见证据文件「用户确认补记」一节；原有「AC-4 未完成」记载保留不改写）。详见 `docs/specs/done/values-english-and-locale-gaps.md` 与 `docs/evidence/values-english-and-locale-gaps.verify.md` |

编号取「已用最大号 + 1」，扫描来源：本文件、`docs/specs/done/README.md`。

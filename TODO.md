# TODO

只装**未闭环**事项。完成即时移出（规格完成则迁入 `docs/specs/done/`）。

| 编号 | 事项 | 背景 | 下一步 |
|---|---|---|---|
| T-3 | 单元测试覆盖面仍然很窄 | 已有 286 个用例（本轮新增 `LegacySyncFilesCleanupTest` 10 个），但仓库 849 个主源文件里多数逻辑仍无测试。已确认 `innerRule` 为零调用点的死 API 未再投入；`ContentHelp.reSegment`（630 行启发式正文重排）因缺乏「何为正确分段」的判定标准而未测 | 优先补有明确对错标准、且有真实调用点的类；`reSegment` 若要测需先与用户定义验收标准 |
| T-12 | 「现代文库风」改造：`PageBar` 按钮形态与规格字面有偏差 | 规则 G2 要求显示 `‹ 上一页 \| N / M · 共 X 本 \| 下一页 ›`，但 `EinkPager.init()` 统一设 `pageBar.showButtons = false`，实际只显示页码，翻页靠水平滑动。**这是既有分页引擎的取舍，非本次引入**，且水平滑动实测可用（第 1 页→第 2 页验证通过） | 若希望列表底部出现可见的翻页按钮，需改动 `EinkPager` 并重新评估与手势翻页的冲突；当前形态已能满足「看页码 + 滑动翻页」的实际使用 |
| T-17 | Cronet 开关打开后静默下载 20 MB so 库，无任何进度反馈 | 2026-12-14 用户反馈「现在打开就是打开了，我觉得还是整个窗口弄个进度条比较好」。调查确认：`App.kt:103` 打开开关即 `Cronet.preDownload()` 后台静默下载；`CronetLoader.downloadFileIfNotExist`（`CronetLoader.kt:214-254`）用 `HttpURLConnection` 循环读写，**没有任何进度回调**，也未读取 `connection.contentLength`，拿不到百分比。失败时只 `printOnDebug()`（仅 Debug 可见），用户完全不知道。墨水屏上表现为「点了没反应」 | 需改下载函数：先取 `contentLength` 再逐块回调进度；打开开关时弹出带进度条的对话框；失败要给 toast 或对话框反馈。**墨水屏注意**：进度条刷新会累积残影，建议低频更新（每 5% 或每 2 秒）而非每帧。属**新增功能**（有可测逻辑：进度计算），需出规格并 TDD。依赖核查已完成：`androidx.media3` 仅 2 个使用点且均已在 `f1c6d7383` 随朗读删除，本项不涉及 |
| T-18 | 朗读高亮渲染链成为新孤儿代码（`f1c6d7383` 删朗读服务后产生） | 2026-12-14 第 2 批彻底移除朗读后，`TextPage.upPageAloudSpan()`（唯一开启高亮的入口）已**零调用**，导致 `TextLine.isReadAloud` 恒为 `false`、`TextPage.hasReadAloudSpan` 恒为 `false`、`removePageAloudSpan()` 恒提前 return（空跑）、`TextChapter.getNeedReadAloud()` 零调用。涉及 `TextPage.kt`（7 处）、`TextLine.kt`（4 处）、`TextChapter.kt`（1 处），以及 `TextColumn.kt:51` / `TextHtmlColumn.kt:68` 的 `isReadAloud || isSearchResult` 条件、`TextPageFactory.kt` 8 处 `removePageAloudSpan()` 调用 | **未清理的原因**：涉及渲染核心且与搜索高亮共用判定条件（`isReadAloud || isSearchResult`），改动需评估对搜索高亮的影响，超出第 2 批范围。清理时要保留 `isSearchResult` 分支，只删 `isReadAloud` 相关部分。建议与其它孤儿代码一并处理 |
| T-19 | `ruleReview` 段评死链待移除 | 2026-12-15 调查确认整条链路不可达：`stringToReviewRule()` 恒返回 `null`、`reviewRuleToString()` 恒返回 `"null"`（桩）；`ReviewRule` / `BookChapterReview` / `ReviewColumn` 三个类零引用（`ReviewColumn` 唯一构造点被注释）；`BookSource` 的 `ruleReview` 字段有对应数据库列但书源不用（用户书源的该字段是 `"null"`）；`BookSourceEditActivity` 的段评配置区整段被注释；11 条段评字符串仅被注释代码引用。**公开书源无人使用 `ruleReview`**（起点、番茄、pocketbase 均为空对象或无该字段）。用户 2026-12-15 决定直接删除 | 已出规格 `docs/specs/review-rule-removal.md`（L 档），待用户批准后执行。要点：删 3 个文件 + `BookSource` 字段 + `GsonExtensions` 的 adapter + 渲染死代码 + 编辑页注释区 + 11 条字符串；数据库 schema 升到 v92（`@DeleteColumn` 删 `book_sources.ruleReview` 列）。**不可逆但无损失**：该列内容全是 `"null"` |

## 已知约定（不是待办，改动这些代码前先读）

| 编号 | 约定 | 现状与理由 |
|---|---|---|
| T-9 | `AppConfig.bookGroupStyle` / `bookshelfLayout` 两个 getter 恒返回 `0` | 2026-11-23 调查确认：两者**无任何读取方**，其 setter 也无人调用，属事实上的只读约定。`BackupConfig` 引用的是 `PreferKey` 常量，与这两个属性无关，因此删除**不会**影响旧备份恢复——此前 TODO 中的该说法有误，已纠正。**仍建议保留**：getter 固定返回 0 是「墨水屏专属，书架布局固定」这一设计决策在代码中的显式痕迹，删除会让后续改书架的人无从得知该约定。若将来真要清理，正确做法是补足注释或改写为常量，而非直接删除。详见 `docs/evidence/backlog-cleanup-2-verify.md` |
| T-11 | `Theme.Light` / `Theme.Dark` 主题样式分支永不返回 | `ThemeConfig.getTheme()` 因 `isEInkMode` 恒为 true 而固定返回 `Theme.EInk`。**但这是规格明确保留的回退退路**，且 `BookInfoActivity:116` 显式传 `toolBarTheme = Theme.Dark` 绕过了 `getTheme()`，删分支会破坏它。注意：78 处 `isEInkMode` 引用绝大多数是**当前生效的 EInk 实现**不是死代码；`isNightTheme`（深色渲染）完全活跃，阅读菜单日夜按钮仍在用。详见 `docs/evidence/p3-deadcode-verify.md` | 若要清理须按顺序：①先把 `isEInkMode` 改成真实可配置开关 ②确认产品不再需要浅色/深色主题 ③再统一删除并更新 eink-only 决策记录。跳过①直接删会得到「既不能切主题、代码里又没痕迹」的半成品 |

## 已完成但曾登记于此的事项

| 编号 | 事项 | 完成日期 | 处理 |
|---|---|---|---|
| T-1 | `kotlin.build.report.dir` 写死绝对路径 | 2026-11-23 | 调查发现该属性已被 Kotlin 2.3.10 **废弃**，设置它只产生警告且不生效（报告固定落 `build/reports/kotlin-build`）。已删除该行，警告消失 |
| T-16 | 段评 / 本章说在用户书源上打不开 | 2026-12-15 | **最新版（debug HEAD）验证通过，不是缺陷**。用户书源「🍅大灰狼聚合5.9.30」不用 `ruleReview`（该字段是 `"null"`），它把段评做成正文内 SVG 图片 + 点击回调（`showCmt` / `showFanqieComment`，书源 `jsLib` 自定义）。在模拟器上登录书源后：每段末尾显示「99+」小气泡、点击打开 WebView 评论列表（`get_para_review` 加载 20 条）、章节「本章说」大卡片同样可点。**之前点不开的原因**：手机装的是旧版 3.26.120916（12-09），且换设备后登录态（用 androidId 加密）解不开导致段评图不生成。排查中排除：缺 11 个 API（实缺 4 个且不在该分支用）、`clickImgWay`（用户确认 release 是默认行为）、R8 混淆（release dex 里 `showBrowser` 方法名完整）、缓存内容差异（两边只差 cache 时间戳）。**遗留**：`ruleReview` 链路本身仍是死链（编辑页段评区被注释、`ReviewColumn` 构造点被注释、`BookChapterReview` 零 DAO），但公开书源无人使用 `ruleReview`，属将来事项。详见 `docs/evidence/review-svg-click.verify.md` |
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

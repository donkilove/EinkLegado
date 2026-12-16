# 功能精简：移除朗读、书源调试与音视频类型（feature-trim）

> 状态：done · 日期：2026-12-14（归档 2026-12-16）

## 目标

按用户决策移除三组在墨水屏上无实际价值的功能，让「代码里有什么」与「墨水屏实际能做什么」一致。

- G1：**移除 Web 端编辑的文档残留**——Web 服务已于 `557263d65` 整体删除，README 仍声称保留。
- G2：**移除书源调试与订阅源调试**的 UI 与实现（保留共享的 `Debug.kt` 日志基础设施）。
- G3：**彻底移除朗读 / TTS**，包括本机实现、数据表与 WebDAV 同步域字段。
- G4：**彻底移除音频 / 视频书籍类型常量**与相关分组、UI、空壳对象。
- G5：**不破坏**仍活跃的功能：RSS 订阅、字典、导出、代码编辑器、`Debug.kt` 日志、「调试」设置页、书源 JS 签名兼容。

## 背景

四轮功能移除（视频/弹幕/音频播放、Firebase、Web 服务、旧版备份）各自只删到「入口与主实现」，
留下了类型常量、数据表、同步域字段与空壳对象。本次按用户决策做彻底清理。

### 关键调查结论

| 发现 | 证据 |
|---|---|
| `HttpTTS` 是 `rules.json` 同步域的**正式字段** | [SyncDomains.kt:120](app/src/main/java/io/legado/app/help/sync/SyncDomains.kt#L120)；三方合并独立逻辑 [SyncV6Engine.kt:579-628](app/src/main/java/io/legado/app/help/sync/SyncV6Engine.kt#L579-L628)；本机读写 [RoomLocalSyncAdapter.kt:359-380](app/src/main/java/io/legado/app/help/sync/RoomLocalSyncAdapter.kt#L359-L380)；legacy 迁移 [SyncV6Engine.kt:907-918](app/src/main/java/io/legado/app/help/sync/SyncV6Engine.kt#L907-L918) |
| `BookType` 是**位标志**，值写死在 `books.type` 字段 | `video = 0b100`(4)、`audio = 0b100000`(32)，见 [BookType.kt:14,29](app/src/main/java/io/legado/app/constant/BookType.kt#L14) |
| `Debug.kt`（353 行）是**共享日志基础设施**，不可删 | 被 `JsExtensions`、`AnalyzeRule`、`AnalyzeUrl`、`Rss`、`CrashHandler`、`BackstageWebView` 广泛调用 `Debug.log(...)` |
| 「调试」设置页与书源调试**无关** | `otherDebugScreen` 内容是 `process_text`、`antiAlias`、`recordLog`、`recordHeapDump` 等日志/堆栈开关 |
| 用户确认**没有音视频书存量** | 2026-12-14 用户确认真机与云端均无音频/视频类型书籍，故无需数据迁移 |
| 段评是**完整死链**但用户需要保留修复 | `stringToReviewRule()` 恒返回 null、编辑页整段注释、`ReviewColumn` 唯一构造点被注释 → 只记录进 TODO.md，不在本次范围 |

## 范围与非目标

### 第 1 批：Web 端编辑清理 + 书源调试移除

#### 1.1 README 第 35 行

删除「段评」与「Web 端编辑」两个不存在的功能表述（段评按用户决策保留为待修复项，README 不应声称「保留」）。

#### 1.2 书源调试与订阅源调试

| 删除项 | 路径 |
|---|---|
| 书源调试 Activity | `ui/book/source/debug/BookSourceDebugActivity.kt` |
| 书源调试 Adapter | `ui/book/source/debug/BookSourceDebugAdapter.kt` |
| 书源调试 Model | `ui/book/source/debug/BookSourceDebugModel.kt` |
| 订阅源调试 Activity | `ui/rss/source/debug/RssSourceDebugActivity.kt` |
| 订阅源调试 Adapter | `ui/rss/source/debug/RssSourceDebugAdapter.kt` |
| 订阅源调试 Model | `ui/rss/source/debug/RssSourceDebugModel.kt` |
| 布局 | `layout/activity_source_debug.xml`、`layout/activity_rss_source_debug.xml` |
| 菜单项 | `menu/book_source_item.xml` 的 `menu_debug_source`、`menu/source_edit.xml` 的 `menu_debug_source` |
| manifest 注册 | `AndroidManifest.xml` 的 `.ui.book.source.debug.BookSourceDebugActivity`、`.ui.rss.source.debug.RssSourceDebugActivity` |
| 入口 | `BookSourceEditActivity:168-169`、`BookSourceActivity:800`、`BookSourceAdapter:194`、`RssSourceEditActivity:178-179` |

**保留**：`model/Debug.kt`（共享日志基础设施）、`pref_config_other.xml` 的 `otherDebugScreen`（「调试」设置页）、
`AppPattern.debugMessageSymbolRegex`、`AppLogDialog`。

### 第 2 批：朗读 / TTS 彻底移除

#### 2.1 整文件删除（13 个）

| 路径 | 说明 |
|---|---|
| `service/BaseReadAloudService.kt` | 朗读服务基类（含 MediaSession、唤醒锁、音频焦点） |
| `service/TTSReadAloudService.kt` | 系统 TTS 朗读 |
| `service/HttpReadAloudService.kt` | 在线 TTS 朗读（含 ExoPlayer 缓存） |
| `model/ReadAloud.kt` | 朗读调度入口 |
| `receiver/MediaButtonReceiver.kt` | 媒体键广播（唯一消费者是朗读服务） |
| `help/TTS.kt` | TTS 引擎辅助 |
| `data/entities/HttpTTS.kt` | 在线 TTS 实体 |
| `data/dao/HttpTTSDao.kt` | 在线 TTS DAO |
| `ui/book/read/config/ReadAloudDialog.kt` | 朗读弹窗 |
| `ui/book/read/config/ReadAloudConfigDialog.kt` | 朗读设置（`pref_config_aloud.xml` 宿主） |
| `ui/book/read/config/HttpTtsEditDialog.kt` | 在线 TTS 编辑 |
| `ui/book/read/config/HttpTtsEditViewModel.kt` | 同上 |
| `ui/association/ImportHttpTtsDialog.kt` + `ImportHttpTtsViewModel.kt` | 在线 TTS 导入 |
| `help/exoplayer/InputStreamDataSource.kt` | ExoPlayer DataSource，专为 HttpReadAloudService 而写 |

#### 2.2 数据表与同步域（破坏性变更）

| 改动 | 位置 |
|---|---|
| 移除 `httpTTS` 字段 | `SyncDomains.kt` 的 `RulesDomain.httpTTS`、`RulesDomainPatch.httpTTS` |
| 移除 `canonicalHttpTTS` | `SyncDomains.kt:207` |
| 移除三方合并分支 | `SyncV6Engine.kt:579-581, 628`、legacy 迁移 `907-918` |
| 移除本机读写 | `RoomLocalSyncAdapter.kt:310, 320, 359-380` |
| 移除 DAO 抽象 | `AppDatabase.kt:201` 的 `httpTTSDao` |
| 移除 `@Entity` 声明 | `AppDatabase.kt` 的 `HttpTTS::class` |
| 移除默认数据 | `DefaultData.httpTTS`、`assets/defaultData/httpTTS.json` |
| 移除实体注册 | `App.kt:271` 的 `RhinoWrapFactory.register(HttpTTS::class.java, ...)` |
| **删除 `httpTTS` 表** | 需新增 Room 迁移（见「数据流与接口变化」） |

#### 2.3 引用清理

- `AndroidManifest.xml`：`TTSReadAloudService`、`HttpReadAloudService` 两处 `<service>`、`MediaButtonReceiver` 的 `<receiver>`
- `AndroidManifest.xml`：`FOREGROUND_SERVICE_MEDIA_PLAYBACK` 权限（朗读移除后是否仍需？`MediaButtonReceiver` 一并删除，故可删）
- `PreferKey.kt`：8 个键（`readAloudByPage`、`ttsEngine`、`readAloudWakeLock`、`streamReadAloudAudio`、`pauseReadAloudWhilePhoneCalls`、`readAloudByMediaButton`、`contentSelectSpeakMod` 等）
- `AppConfig.kt`：`readAloudByMediaButton`、`pauseReadAloudWhilePhoneCalls`、`streamReadAloudAudio`、`mediaButtonOnExit`、`ignoreAudioFocus` 等属性
- `EventBus.kt`：`ALOUD_STATE`、`TTS_PROGRESS`、`MEDIA_BUTTON`
- `NotificationId.kt`：`ReadAloudService`
- `AppConst.kt`：`channelIdReadAloud`
- `AppPattern.kt`：`notReadAloudRegex`
- `res/xml/pref_config_aloud.xml`：整文件删除
- `res/layout/dialog_read_aloud.xml`：删除
- `CrashHandler.kt:55`：`ReadAloud.stop(context)`
- `SharedReceiverActivity.kt:39`：`MediaButtonReceiver.readAloud(...)`
- `ReadBookActivity`、`ReadBook`、`IntentHelp`、`OnLineImportActivity` 等的朗读引用
- 4 个语言包的朗读相关字符串
- `app/build.gradle` 的 `libs.media3.exoplayer`、`libs.media3.datasource.okhttp`
- `gradle/libs.versions.toml` 的 `media3` 版本键与 5 个 `media3-*` 别名（已核实零引用）
- `help/exoplayer/` 目录（`InputStreamDataSource.kt` 专为 HttpReadAloudService 而写）

**保留**：书源 JS 的 `java.openVideoPlayer` 签名兼容（先例见 `SourceHelp.kt:182-189`）；
`HttpTtsTest.kt`（androidTest）需同步删除。

### 第 3 批：音频 / 视频类型彻底移除

#### 3.1 类型常量

| 文件 | 删除 |
|---|---|
| `constant/BookType.kt` | `video = 0b100`、`audio = 0b100000`；`@IntDef` 与 `allBookType` / `allBookTypeLocal` 中的位 |
| `constant/BookSourceType.kt` | `audio = 1`、`video = 4`；`@IntDef` |

#### 3.2 数据访问层

| 文件 | 改动 |
|---|---|
| `data/dao/BookDao.kt` | 删 `flowAudio()`、`flowVideo()` 及 `IdAudio` / `IdVideo` 分支 |
| `data/dao/BookGroupDao.kt` | 删 `show` 与 `flowManageable` 查询中的 `groupId = -3` / `-6` 分支与 `type & audio/video` 排除条件 |
| `data/AppDatabase.kt` | 删 `onOpen` 中插入「音频」「视频」分组的 SQL |
| `data/entities/BookGroup.kt` | 删 `IdAudio`、`IdVideo` 常量与 `getGroupName` 分支 |
| `data/DatabaseMigrations.kt` | **保留** `Migration_54_55`（历史迁移必须能跑完旧库升级，不能改） |

#### 3.3 业务逻辑与 UI

| 文件 | 改动 |
|---|---|
| `help/book/BookExtensions.kt` | 删 `isAudio`、`isVideo`；`getBookType()` 的 audio 分支 |
| `help/source/BookSourceExtensions.kt` | 删 `BookSourceType.audio` / `video` 映射 |
| `model/webBook/BookContent.kt` | 删 `book.isAudio` / `book.isVideo` 分支与弹幕写入 |
| `help/book/BookChapterExtensions.kt` | 删 `getDanmaku()` |
| `data/entities/BookChapter.kt` | 删 `putDanmaku()` |
| `help/RuleBigDataHelp.kt` | 删 `getDanmakuFile()` |
| `ui/book/info/BookInfoActivity.kt` | 删「墨水屏版本不支持音视频书籍」提示分支 |
| `ui/book/info/edit/BookInfoEditActivity.kt` | 删类型下拉的音频/视频项 |
| `ui/book/source/edit/BookSourceEditActivity.kt` | 删书源类型下拉的音频/视频项 |
| `ui/book/cache/CacheActivity.kt` | 删 `!it.isAudio` 条件 |
| `ui/book/toc/ChapterListFragment.kt` | 删 `book?.isVideo` 分支 |
| `ui/book/read/ReadBookActivity.kt` | 删 `!book.isAudio` 条件 |
| `utils/ContextExtensions.kt`、`utils/FragmentExtensions.kt` | 删 `isVideo || isAudio` 分支 |
| `ui/login/SourceLoginViewModel.kt`、`ui/rss/read/RssJsExtensions.kt` | 删 `BookType.audio` / `video` 分支 |
| `help/storage/ImportOldData.kt` | 删音频判定（旧版数据导入，保留 text 分支） |
| `model/AudioPlay.kt`、`model/VideoPlay.kt` | 整文件删除（`VIDEO_PREF_NAME` 已核实零读取方） |

**保留**：`SourceHelp.openVideoPlayer()` 的空实现（书源 JS 签名兼容）；
`VideoPlay.VIDEO_PREF_NAME` 若被备份恢复引用需评估。

### 非目标

- **不动** RSS 订阅（用户明确保留）
- **不动** `model/Debug.kt`（共享日志基础设施）
- **不动** `pref_config_other.xml` 的「调试」设置页
- **不动** `Migration_54_55` 等历史迁移（必须能跑完旧库升级）
- **不动** 书源 JS 的 `java.openVideoPlayer` 签名（保留空实现 + toast）
- **不动** 段评（用户需要修复，只记录进 TODO.md）
- **不做** Cronet 进度条（本轮之后单独处理）
- **不改** 任何视觉呈现

## 验收标准

| 编号 | 标准 |
|---|---|
| AC-1 | README 第 35 行不再声称保留「段评」与「Web 端编辑」 |
| AC-2 | `BookSourceDebugActivity`、`RssSourceDebugActivity` 及其 Adapter / Model / 布局 / 菜单项 / manifest 注册全删，全仓零命中 |
| AC-3 | `Debug.kt` 与「调试」设置页完好；`Debug.log` 的调用点数量不变 |
| AC-4 | 3 个朗读服务、`ReadAloud`、`MediaButtonReceiver`、`HttpTTS` 实体与 DAO 等 13 个文件全删，全仓零命中 |
| AC-5 | `rules.json` 同步域不含 `httpTTS` 字段；`SyncV6Engine` 与 `RoomLocalSyncAdapter` 无 TTS 分支 |
| AC-6 | `httpTTS` 表通过 Room 迁移删除；旧库升级后该表不存在，应用正常启动 |
| AC-7 | 8 个朗读 pref 键、`pref_config_aloud.xml`、`dialog_read_aloud.xml`、manifest 的 2 个 service 与 1 个 receiver 全删 |
| AC-8 | `BookType.audio` / `video`、`BookSourceType.audio` / `video` 常量全删，全仓零命中 |
| AC-9 | `flowAudio` / `flowVideo`、`BookGroup.IdAudio` / `IdVideo`、音频/视频分组 SQL 全删 |
| AC-10 | `AudioPlay`、`VideoPlay`、`isAudio`、`isVideo`、`putDanmaku`、`getDanmaku` 全删，全仓零命中 |
| AC-11 | 书源编辑页与书籍信息编辑页的类型下拉不再有音频/视频项；书架不再有音频/视频分组 |
| AC-12 | `SourceHelp.openVideoPlayer()` 空实现保留（书源 JS 不报错） |
| AC-13 | `Migration_54_55` 等历史迁移未改动 |
| AC-14 | 全量单元测试通过（基线 364 用例；删除 `httpTTS` 后 `SyncV6EngineTest` / `SyncV6DaoTest` 需同步调整） |
| AC-15 | `:app:assembleAppDebug` 构建成功 |
| AC-16 | `pwsh -NoProfile -File tools/check-docs.ps1` 退出码 0 |
| AC-17 | 模拟器验证：书架、阅读、搜索、书源管理、书源编辑、订阅源、字典、WebDAV 同步、书签、回收站功能正常；阅读菜单无朗读按钮 |
| AC-18 | 模拟器验证：导入一个 `bookSourceType: 1`（音频）或 `4`（视频）的书源 JSON 不崩溃 |
| AC-19 | 段评修复事项已记录进 `TODO.md` |
| AC-20 | 4 个语言包的朗读 / 调试 / 音视频相关字符串同步删除，4 包 key 集合仍一致 |

## 验收标准 ↔ 测试用例映射

| 验收标准 | 验证方式 | 位置 |
|---|---|---|
| AC-1 | `Select-String README.md -Pattern '段评\|Web 端编辑'` 零命中 | 证据文本 |
| AC-2 | 6 个文件 `Test-Path` 为 False；`git grep` 零命中 | 同上 |
| AC-3 | `Debug.kt` 存在；`git grep -c "Debug.log"` 数量与改动前一致；`otherDebugScreen` 仍在 | 同上 |
| AC-4 | 13 个文件 `Test-Path` 为 False；`git grep` 零命中 | 同上 |
| AC-5 | `git grep "httpTTS" -- app/src/main/java/io/legado/app/help/sync` 零命中 | 同上 |
| AC-6 | 新增迁移后，模拟器升级场景验证表已删除 | 模拟器 |
| AC-7 | 8 个 pref 键、`pref_config_aloud.xml`、`dialog_read_aloud.xml` `Test-Path` 为 False；`media3` 依赖与 `help/exoplayer/` 已删 | 证据文本 |
| AC-8 | `git grep "BookType.audio\|BookType.video\|BookSourceType.audio\|BookSourceType.video"` 零命中 | 同上 |
| AC-9 | `git grep "flowAudio\|flowVideo\|IdAudio\|IdVideo"` 零命中 | 同上 |
| AC-10 | `git grep "AudioPlay\|VideoPlay\|isAudio\|isVideo\|putDanmaku\|getDanmaku"` 零命中 | 同上 |
| AC-11 | 模拟器截图：类型下拉与书架分组 | 截图 |
| AC-12 | `git grep "openVideoPlayer"` 仍有命中 | 证据文本 |
| AC-13 | `git diff` 中 `DatabaseMigrations.kt` 的 `Migration_54_55` 段无变化 | 同上 |
| AC-14 | `:app:testAppDebugUnitTest` | `docs/evidence/feature-trim-check.txt` |
| AC-15 | `:app:assembleAppDebug` | 同上 |
| AC-16 | `tools/check-docs.ps1` | 同上 |
| AC-17 | 模拟器巡检 | 截图 |
| AC-18 | 模拟器导入测试书源 | 截图 |
| AC-19 | `TODO.md` 含段评条目 | 证据文本 |
| AC-20 | 4 包 key 集合一致 | 证据文本 |

> **TDD 说明**：本次改动**改变可测逻辑**——`rules.json` 同步域结构变化（删 `httpTTS` 字段）、
> `BookGroupDao` 查询条件变化、`BookType` 位运算变化。
> 按判据**必须 TDD**：先改 `SyncV6EngineTest` / `SyncV6DaoTest` 使其对「无 httpTTS」断言失败并确认，
> 再改实现。

## 数据流与接口变化

### 破坏性变更 1：`rules.json` 同步载荷格式变化

**删除 `httpTTS` 字段**（用户 2026-12-14 决策「彻底删，连同步域一起」）。

后果：

| 场景 | 表现 |
|---|---|
| 本机升级后首次同步 | 导出 `rules.json` 不含 `httpTTS`；三方合并判定「本机删除了全部 TTS」 |
| 云端已有 TTS 配置 | **会被删除**（本机不再有该字段，合并视为删除） |
| 其它设备仍是旧版 | 读到不含 `httpTTS` 的 `rules.json`——GSON 缺字段用默认值（空列表），**不崩溃但 TTS 配置丢失** |
| 旧版设备回写 | 旧版会把 `httpTTS` 写回云端，新版下次同步再次删除——**反复拉锯** |

**这是用户明确接受的代价**，但需在提交信息中标注 `BREAKING CHANGE`，并在 README 说明。

### 破坏性变更 2：`httpTTS` 数据表删除

需新增 Room 迁移（版本号递增）执行 `DROP TABLE httpTTS`。

> **风险**：`DatabaseMigrations.kt` 中有 5 处针对 `httpTTS` 的历史迁移（建表、加列）。
> 历史迁移**不能改**（旧库升级路径依赖它们），只能在末尾新增一个删除表的迁移。
> Room 的 `AutoMigration` 不支持 DROP TABLE，需手写 `Migration`。

### 破坏性变更 3：`BookType` 位标志删除

`books.type` 字段中 `video = 4` 与 `audio = 32` 两位不再被任何代码识别。

用户确认**无音视频书存量**，故不写迁移。若未来出现带这两位的书，它们会：
- 落入「网络未分组」或「本地未分组」（分组查询的排除条件已删）
- 仍能正常阅读（`isType(BookType.text)` 等判定不受影响）

### 破坏性变更 4：书源 JSON 的 `bookSourceType` 字段

`bookSourceType: 1`（音频）/ `4`（视频）的书源导入后：
- `BookSourceType` 常量已删，字段值仍在但无对应分支
- 需确认 `BookSourceExtensions` 的 `when` 表达式有 `else` 兜底（AC-18 验证）

### 回滚方案

| 批次 | 回滚方式 | 数据影响 |
|---|---|---|
| 第 1 批（Web 端 + 调试） | `git revert` 完整恢复 | 无数据变更 |
| 第 2 批（朗读） | `git revert` 恢复代码；**但 `httpTTS` 表与云端配置已删除，无法恢复** | **不可逆** |
| 第 3 批（音视频） | `git revert` 恢复代码 | 无（用户确认无存量） |

**第 2 批的数据库与云端数据删除不可逆**。执行前建议：
1. 备份云端 `rules.json`（可从 WebDAV 直接下载保存）
2. 确认本机 `httpTTS` 表无需保留

## 边界情况与失败处理

| 情形 | 处理 |
|---|---|
| 旧库升级时 `httpTTS` 表有数据 | 新迁移直接 DROP，数据丢弃（用户已确认） |
| 云端 `rules.json` 含 `httpTTS` | 新版读取时 GSON 忽略未知字段，不崩溃 |
| 旧版设备与新版混用同步 | TTS 配置反复被删（用户已接受） |
| 书源 JSON 含 `bookSourceType: 1/4` | 需 `else` 兜底，AC-18 验证 |
| 书源 JS 调用 `java.openVideoPlayer` | 保留空实现 + toast，不报错 |
| 书源 JS 调用朗读相关 API | **需核查**——若存在需保留签名兼容（见「待确认」） |
| 媒体键被其它应用占用 | `MediaButtonReceiver` 删除后不再监听，无副作用 |
| `FOREGROUND_SERVICE_MEDIA_PLAYBACK` 权限 | 朗读服务删除后无消费者，可删 |
| `ExoPlayer` 依赖（`media3-exoplayer`） | 仅 `HttpReadAloudService` 使用，删服务后可评估是否移除依赖 |

## 测试方案

沿用仓库既有设施：

- **单元测试**：`.\gradlew.bat :app:testAppDebugUnitTest --console=plain`
  - `SyncV6EngineTest` / `SyncV6DaoTest` 需移除 `httpTTS` 相关断言与构造
  - 确认 364 用例基数的变化（删 TTS 后用例数应减少）
- **结构校验**：`git grep` / `Test-Path` 逐条核对 AC-1~AC-13、AC-19、AC-20
- **构建**：`.\gradlew.bat :app:assembleAppDebug`
- **门禁**：`pwsh -NoProfile -File tools/check-docs.ps1`
- **模拟器巡检**（AC-17、AC-18）：升级场景（不卸载，直接覆盖安装）+ 全新安装场景各跑一遍

## 假设与风险

### 假设

- A1：用户真机与云端**无音视频书存量**（2026-12-14 确认）
- A2：用户接受云端 TTS 配置被删除、旧版设备 TTS 配置丢失（2026-12-14 确认）
- A3：`MediaButtonReceiver` 的唯一消费者是朗读服务（已核实）
- A4：书源 JS 不调用朗读相关 API（**待核查**）

### 风险

| 风险 | 等级 | 缓解 |
|---|---|---|
| R1 `httpTTS` 表与云端配置删除不可逆 | **高** | 执行前备份云端 `rules.json`；README 写明；commit 标注 BREAKING CHANGE |
| R2 旧版设备与新版混用时 TTS 配置反复被删 | 中 | README 升级说明中告知「参与同步的设备建议统一升级」 |
| R3 历史迁移被误改导致旧库升级失败 | **高** | AC-13 显式校验 `Migration_54_55` 未变；只新增末尾迁移 |
| R4 书源 JSON 含 `bookSourceType: 1/4` 导致崩溃 | 中 | AC-18 模拟器实测；确保 `when` 有 `else` 兜底 |
| R5 书源 JS 调用朗读 API 导致报错 | 中 | 执行前 grep 核查；如有则保留签名空实现 |
| R6 `media3` 依赖残留 | 低 | 已核实仅 2 个使用点且均属朗读，一并删除（见「待确认项的核查结果」） |
| R7 漏删引用导致编译失败 | 低 | 编译期暴露，可恢复 |
| R8 4 个语言包删字符串后不对齐 | 中 | 脚本核对 4 包 key 集合一致 |
| R9 墨水屏真机未复验 | 中 | 模拟器验证后建议真机复验 |

## 待确认项的核查结果（2026-12-14 已完成）

1. **书源 JS 是否调用朗读相关 API？** —— **否**
   `git grep "readAloud\|ReadAloud\|tts\|TTS"` 在 `JsExtensions.kt`、`SourceHelp.kt`、
   `RssJsExtensions.kt` 中零命中。书源 JS 无朗读 API 调用，无需保留签名兼容。

2. **`media3` 依赖是否一并移除？** —— **是，一并移除**
   `androidx.media3` 的使用点只有 2 个：`service/HttpReadAloudService.kt`（本次删除）
   与 `help/exoplayer/InputStreamDataSource.kt`（该文件专为 `HttpReadAloudService` 的
   `DataSource` 需求而写，需一并删除）。
   故 `app/build.gradle` 的 `libs.media3.exoplayer` 与 `libs.media3.datasource.okhttp` 可删，
   并同步删除 `gradle/libs.versions.toml` 的 `media3` 版本键与 5 个 `media3-*` 别名、
   `help/exoplayer/` 目录。
   **预计再减 APK 体积**（ExoPlayer 体积可观）。

3. **`VideoPlay.VIDEO_PREF_NAME` 是否仍需保留？** —— **否**
   `git grep "VIDEO_PREF_NAME"` 全仓只命中定义处（`VideoPlay.kt:16`），**零读取方**。
   注释所称「备份恢复仍需读取」已不成立（整包备份已于 v3 移除）。
   故 `VideoPlay.kt` 整文件删除。

## 变更记录

| 时间 | 变化点 | 重新确认结果 |
|---|---|---|
| 2026-12-14 | 初始规格；范围由用户逐项决策确定 | 待批准 |
| 2026-12-14 | `HttpTTS` 由「保留同步字段」改为「彻底删，连同步域一起」 | 用户明确决策；已标注 BREAKING CHANGE 与不可逆风险 |
| 2026-12-14 | Cronet 进度条移出本规格范围 | 用户决策「三项砍完后再做」 |
| 2026-12-14 | 段评移出范围，只记录进 TODO.md | 用户决策「段评有用，需要修好，记录进 TODO」 |

## 决策记录（完成后追加）

- 决策日期：2026-12-16
- 决策：三批全部落地并随 `v3.26.1216` 一起发布；本规格归档为 done（编号 33）
- 第 1 批（书源调试 / 订阅源调试移除）：c2ab5d707
- 第 2 批（朗读 / TTS 彻底移除，含 httpTTS 表与 rules.json 同步字段）：f1c6d7383
- 第 3 批（音频 / 视频类型彻底移除）：e1cb719f1
- 被放弃的备选：保留 httpTTS 同步字段（用户明确选择「连同步域一起删」）；保留音视频类型常量（用户确认无存量后删除）
- 未达成的 AC：无
- 遗留：朗读高亮渲染链成为孤儿代码，已在 2c13b5395 清理（docs/specs/done/read-aloud-orphan.md，编号 31）
- 验证：各批提交内均有编译 + 全量单测 + 结构校验 + 模拟器/真机证据；发布时全量 385 用例 0 失败（见 docs/evidence/release-v3.26.1216-check.txt）

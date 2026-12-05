# WebDav 同步 v6：分层分域 + 逐条三方合并架构

> 状态：done · 日期：2026-12-01

## 目标

彻底重构 WebDAV 同步架构（替代 v2–v5 的「单一大文件整包覆盖」模型），解决多端并发覆盖、书架/进度互相打架、多本 WebDAV 书主键冲突、404 兼容与坚果云限流问题。

- G1：**高频数据零冲突**：阅读进度与阅读时长改为「每设备独立文件（`sync_v6/devices/<deviceId>.json`）」，翻章上传仅 1 次 PUT，无写竞争、无旧缓存覆盖；进度冲突采用「以最后操作的那台为准（`durChapterTime` 新者胜）」，支持手动回退与重读。
- G2：**低频数据分域 + 逐条三方合并**：拆分 `shelf` / `sources` / `rules` / `config` 四个独立域，基于本地基线（Base）执行条目级 3-Way Merge——双端同时改不同条目全部保留，单条修改（改分组名、改书源、开关替换规则、改排序、回收站恢复等）精准传播，首次绑定安全做并集。
- G3：**坚果云友好与低延迟**：移除启动期 6 次 `runBlocking` 建目录；基于 `PROPFIND` 返回的 `ETag`（回退 `lastModify:size`）做快速变更检测，无变更同步仅 2 次请求、未改动的大文件（如 `sources.json`）0 流量；引入全局 `syncMutex` 串行防竞态。
- G4：**协议与数据安全硬伤清零**：所有 HTTP 404 统一抛 `ObjectNotFoundException`；多本 WebDAV 书使用唯一虚拟占位 `bookUrl`（`webdav-pending://<hash>`）消除主键碰撞；异常与云端损坏全部透传至 `SyncOutcome`，绝不误报「已是最新」；401 不再静默删密码。
- G5：**平滑升级**：首次进入 v6 且云端尚无 `sync_v6/` 时，自动只读迁移旧版 `syncData.json` 与 `bookProgress.json`（保留旧文件不删）。

## 范围与非目标

### 范围内

1. **WebDAV 协议层增强**（`app/src/main/java/io/legado/app/lib/webdav/`）
   - `WebDav.kt`：`checkResult` 对 HTTP `404` 统一抛 `ObjectNotFoundException`；`WebDavException` 保留 `httpCode`；`PROPFIND` 请求并解析 `<getetag>`。
   - `WebDavFile.kt`：增加 `etag: String = ""` 与 `remoteToken()`。
   - `RemoteBookWebDav.kt`：移除 `init` 中的 `runBlocking { makeAsDir() }`，改为上传前懒建目录。
2. **v6 同步核心（纯函数 + 可注入接口）**（`app/src/main/java/io/legado/app/help/sync/`）
   - `ProgressMerge.kt`：基于 `durChapterTime` 的最后操作胜出合并（含未读默认书保护）。
   - `ThreeWayMerge.kt`：通用条目级三方合并（新增 / 修改 / 删除 / 首次并集 / 空列表保护 / 忽略本地自增主键）。
   - `ShelfSync.kt`：书架元数据（不含阅读进度）与回收站的统一状态机 + WebDAV 书唯一占位 `bookUrl`。
   - `SyncDomains.kt`：4 个域模型（`ShelfDomain` / `SourcesDomain` / `RulesDomain` / `ConfigDomain`）与 `DevicePayload`、规范化序列化与指纹。
   - `SyncV6State.kt`：本机状态与基线快照持久化（`files/sync_v6/`），无需数据库迁移。
   - `SyncStorage.kt` + `SyncV6Engine.kt`：抽象存储接口、全局串行锁、懒建目录、高频设备通道、低频分域通道、旧版一次性迁移、完整 `SyncOutcome` 汇报。
   - `RoomLocalSyncAdapter.kt`：Room DAO 与 `ReadBookConfig` 的落库适配器（按逻辑键精准增删改，杜绝自增主键重复行；变更替换规则后刷新 `ContentProcessor`）。
3. **入口与清理**
   - `AppWebDav.kt`：全面切到 `SyncV6Engine`，去除 `init` 中 `runBlocking` 与 401 删密码，统一所有调用点。
   - `ReadBook.kt` / `ReadManga.kt`：阅读页打开时的进度对比切换为 `ProgressMerge`（支持最后操作胜出）。
   - `BookTrashHelper.kt`：彻底删除本地文件时忽略 `webdav-pending://` 占位路径。
   - `App.kt` / `BaseBookshelfFragment.kt` / `BooksFragment.kt` / `MainActivity.kt`：去掉重复的 `syncReadConfig()` 外部调用（纳入 `config` 域统一同步），网络恢复改为触发 `flushPendingProgress()`（单次 PUT 本机设备文件）。
   - 移除被 v6 彻底替代的旧同步模块（`SyncDecision.kt`、`SyncPlan.kt`、`SyncMerge.kt`、`SyncState.kt`、`PendingProgressQueue.kt`、`BookProgressBundle.kt`、`UserDataSync.kt`）。

### 非目标

- 不改动 Room 数据库表结构与版本号（仍在 v90）。
- 不引入自建后端服务器，保持纯标准 WebDAV 协议。
- 不改变本地书自动上传与 WebDAV 书按需下载的业务开关语义。

## 验收标准

- AC-1：**标准 HTTP 404 识别**：非 Nextcloud 格式的 `404 Not Found` 正确抛出 `ObjectNotFoundException`，空目录首次同步正常上传不卡死。
- AC-2：**进度以最后操作为准**：设备 A 较新地回退到第 1 章（或跳到第 20 章），设备 B 同步后采纳设备 A；从未打开的默认书 `(0, 0, title=null)` 不会覆盖已有进度。
- AC-3：**高频通道零冲突**：两台设备分别读不同书并上传，互不覆盖；翻章上传仅发 1 次 PUT（无 GET）；无变化时跳过上传。
- AC-4：**低频分域逐条三方合并**：
  - 双端同时新增不同书/书签/书源 → 合并后全部保留；
  - 单端修改书源、重命名分组、开关替换规则（`isEnabled`）或改排序（`order`）→ 对端精准更新且无重复行；
  - 单端删除 → 对端传播删除；回收站恢复 → 对端同步恢复不「借尸还魂」；
  - 首次绑定（无基线）→ 新设备拉全量，已有数据的老设备做安全并集。
- AC-5：**斩断自伤冲突**：设备 B 本地无改动，设备 A 同时推了新进度和新书/新书源，设备 B 同步后同时拿到新进度和新书/新书源，绝不把设备 A 覆盖掉。
- AC-6：**多本 WebDAV 书不丢书**：新设备同步 3 本以上 WebDAV 书，Room `books` 表全部存活且各自 `bookUrl` 唯一（`webdav-pending://<hash>`）。
- AC-7：**坚果云低请求数**：无变更的整轮同步请求数 ≤ 2（`PROPFIND devices/` + `PROPFIND domains/`）；仅进度变化时 `sources.json` 0 下载、0 上传。
- AC-8：**错误真实透传**：云端 JSON 损坏 → `SyncOutcome.Reason.RemoteUnreadable`；认证 401 → `AuthFailed`（且不删除已保存密码）；限流 429/503 → `RateLimited`；绝不误报「已是最新」。
- AC-9：**旧版平滑迁移**：云端仅有旧版 `syncData.json` / `bookProgress.json` 且无 `sync_v6/` 时，首次同步自动迁移入库并上传 v6。
- AC-10：`./gradlew.bat :app:testAppDebugUnitTest` 与 `./gradlew.bat :app:assembleAppDebug` 全部通过，`pwsh -NoProfile -File tools/check-docs.ps1` 退出码 0。

## 验收标准 ↔ 测试用例映射

| 验收标准 | 测试用例 | 位置 |
|---|---|---|
| AC-1 | `WebDavErrorClassificationTest` + `SyncV6EngineTest.空服务器首次同步正常上传` | `app/src/test/java/io/legado/app/help/sync/` |
| AC-2 | `ProgressMergeTest`（全场景） | 同上 |
| AC-3 | `SyncV6EngineTest.双端分别读不同书互不覆盖且翻章仅1次PUT` | 同上 |
| AC-4 | `ThreeWayMergeTest` + `ShelfSyncTest` + `SyncV6EngineTest` | 同上 |
| AC-5 | `SyncV6EngineTest.拉取进度后不会误判本地改动并覆盖云端` | 同上 |
| AC-6 | `ShelfSyncTest` + `SyncV6DaoTest.多本WebDAV书重建不发生主键覆盖` | 同上 |
| AC-7 | `SyncV6EngineTest.无变更同步仅2次请求且不拉取大书源` | 同上 |
| AC-8 | `SyncV6EngineTest`（损坏/401/429/503）+ `SyncOutcomeTest` | 同上 |
| AC-9 | `SyncV6EngineTest.旧版syncData与bookProgress自动迁移到v6` | 同上 |
| AC-10 | `./gradlew.bat :app:testAppDebugUnitTest :app:assembleAppDebug` + `check-docs.ps1` | `docs/evidence/webdav-sync-v6-check.txt` |

## 数据流与接口变化

- 云端目录：`sync_v6/devices/<deviceId>.json`、`sync_v6/domains/{shelf,sources,rules,config}.json`。
- 本机基线目录：`appCtx.filesDir/sync_v6/`（`state.json`、`device_id`、`base_{shelf,sources,rules,config}.json`）。
- `AppWebDav` 对外方法保持兼容：`downloadAllBookProgress(withUserData, force)`、`uploadBookProgress(...)`、`getBookProgress(book)`、`flushPendingProgress()`、`upConfig()`、`formatMessage(context, outcome)`。
- `SyncOutcome.Reason` 新增 `AuthFailed`、`RateLimited`；新增 `uploadedItems: Int`（本机向云端推送变化时不再误说「已是最新」或可区分同步动作）。

## 边界情况与失败处理

- **多入口并发**：`SyncV6Engine` 内部持有全局 `Mutex`，启动/切页/下拉/手动按钮串行执行，避免并发写库与重复发请求。
- **单域失败**：某个域下载解析失败（损坏）时，不覆盖云端该域、不更新该域基线，并标记 `RemoteUnreadable` 透传到 `SyncOutcome`。
- **空列表保护**：`groups`、`sources`、`rssSources`、`rssStars` 开启空列表保护——即使 `remote` 明确为空数组也不清空本地重资产。
- **WebDAV 限流（坚果云 429/503）**：识别 HTTP 429/503 立即停止剩余域请求并返回 `RateLimited`，不记 `lastSuccessAt`（不卡节流）。
- **时钟偏差**：设备本地系统时间用于 `durChapterTime`（安卓联网设备默认自动对时）；未打开的新书 `durChapterTime = 0` 且不对外广播未读 `(0,0)` 状态，避免误回退。

## 测试方案

- 纯 JVM 单元测试：`ThreeWayMergeTest`、`ProgressMergeTest`、`ShelfSyncTest`、`SyncV6EngineTest`（内存 `FakeSyncStorage` 模拟多设备与坚果云行为）、`SyncOutcomeTest`、`SyncThrottleTest`、`SyncFingerprintTest`、`ReadRecordMergeTest`、`BookTrashTest`。
- Robolectric 真实 SQLite 测试：`SyncV6DaoTest`、`BookTrashPurgeTest`。
- 完整验证命令：
  - `./gradlew.bat :app:testAppDebugUnitTest`
  - `./gradlew.bat :app:assembleAppDebug`
  - `pwsh -NoProfile -File tools/check-docs.ps1`

## 假设与风险

- 假设：用户所有参与同步的设备统一升级到 v6，并主要使用坚果云等标准 WebDAV 服务。
- 风险 1：**旧版与 v6 并行使用**：老版本仍读写旧 `syncData.json`，v6 读写 `sync_v6/`；一次性迁移仅在云端无 `sync_v6/` 时执行，双端需统一升级到 v6。
- 风险 2：**本机基线目录被手动清空**：清空后行为自动退化为「首次绑定并集」，不会丢数据，仅可能导致已删条目在下次合并时短暂重现一次。
- 回滚方案：云端旧文件 `syncData.json` / `bookProgress.json` 全程不删除；数据库无 schema 变更，随时可 `git revert` 回退。

## 变更记录

- 2026-12-01：初版。用户确认直接推进 v6（不破不立）、主用坚果云、阅读进度采用「以最后操作的那台为准」。

## 决策记录
- 决策日期：2026-12-05（补记；实现完成于 2026-12-01，提交 `3378a3860`）
- 决策：高频进度按设备分文件独占写（`sync_v6/devices/`），低频数据拆 4 个域做条目级三方合并（`sync_v6/domains/`）；旧版 `syncData.json` / `bookProgress.json` 只读迁移、保留不删。
- 理由：单文件全量上传在双端并发时必然互相覆盖；分域后未改动的大文件可凭 ETag 完全跳过。
- 被放弃的备选：保留单文件但加锁——WebDAV 无跨设备锁语义，坚果云下不可靠。
- 未达成的 AC：无。真机实测零 FATAL EXCEPTION、零 ANR、零 WebDAV 报错；无变更快路径 0 GET / 0 PUT、<1.5 秒完成。见 `docs/evidence/webdav-sync-v6-check.txt`。

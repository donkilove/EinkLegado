# 旧版同步遗留文件清理（legacy-sync-files-cleanup）

> 依据：TODO.md T-8 · 日期：2026-12-05 · 状态：完成

## 事项

T-8 原登记为「旧版同步指纹升级后无自动清理」，下一步是「观察一个版本；若日志频繁出现『检测到旧版指纹』，再考虑显式迁移」。

本轮结论分两部分：**观察对象已不存在**（无需真机验证），以及**顺带清掉两个孤儿文件**（已实现并单测覆盖）。

## 第一部分：T-8 的前提已消失

### 观察对象本身被删除了

T-8 要观察的日志「检测到旧版指纹」在 v6 重构（`3378a3860`，2026-12-01）中随 `SyncState` 一起删除，v6 之后的任何提交都不再包含它：

```
$ git log 3378a3860..HEAD -S "检测到旧版指纹" --oneline
（无输出）
```

当前全仓库唯一带「旧版」字样的日志是 `SyncV6Engine.kt:772` 的 `检测到旧版 syncData.json，正在平滑迁移至 v6`——那是云端旧数据迁移，与指纹无关。

### T-8 描述的三个主角均已不存在

| T-8 提到的 | 现状 |
|---|---|
| `sync_state.json` | v6 重构中 `SyncState.kt` 被删除（`D`），该文件无任何读写方 |
| 由 `SyncState.save` 自然覆盖旧值 | `SyncState` 已删除，「自然覆盖」机制不存在 |
| 32 位 hashCode → `v2:<sha256>` | `SyncFingerprint.PREFIX` 现为 `"v6:"`；`ofJson` / `isLegacy` 在生产代码中零调用点，仅测试在用 |

### 升级当次的「保守分支」已被新架构取代

T-8 记录的残余风险是「升级后首次同步以本地为准上传，可能不拉取云端新增分组/书签」。v6 的 `migrateLegacyIfPresent`（`SyncV6Engine.kt:758`）已改为**只读迁移云端旧文件 + 逐条三方合并**，原「本地为准覆盖云端」路径不复存在。

### 观察期早已超出

v6 重构后已发布 4 个版本：`v3.26.120116` / `v3.26.120121` / `v3.26.120216` / `v3.26.120513`（最新），另有 17 个提交。

**结论：T-8 无法再被观察到，不需要真机验证。**

## 第二部分：清理两个孤儿文件

### 发现的孤儿文件

v6 的本机状态改落在 `filesDir/sync_v6/`（`AppWebDav.kt:56` → `SyncV6State(File(appCtx.filesDir, "sync_v6"))`），而两个旧文件从未被删除，在升级用户的手机上一直躺着：

| 文件 | 旧写入方 | v6 中的读写方 |
|---|---|---|
| `filesDir/sync_state.json` | `SyncState`（已删除） | 无 |
| `filesDir/pending_progress.json` | `PendingProgressQueue`（已删除） | 无 |

### 为什么删 `pending_progress.json` 不会丢进度

这是本轮唯一有数据风险的决定，已核实：

- v5 的 `PendingProgressQueue.add(progress)` 传入的 `progress` 来自 `BookProgress(book)`，本质是**书本行的快照**，并非独立数据源；
- v6 的 `RoomLocalSyncAdapter.exportDevicePayload`（`RoomLocalSyncAdapter.kt:54-74`）直接从 `db.bookDao.all` 重新导出全部已读进度（`ProgressMerge.hasBeenOpened(book)` 过滤）；
- 书本行仍在 Room 库里，因此下次同步会照常推齐，删除该文件不丢任何进度。

### 实现

新增 `app/src/main/java/io/legado/app/help/sync/LegacySyncFilesCleanup.kt`：

- `legacyFileNames` 为**精确文件名清单**，不使用通配符、不递归；
- 同名目标是目录时跳过（用 `isFile` 而非 `exists` 判断），绝不连带删除目录内容；
- 异常全部吞掉并返回 0——它跑在 `App.onCreate` 里，抛异常等于让应用起不来。

接入点 `App.kt:155-166`，与既有的「阅读记录迁移」「回收站过期清理」并列在启动协程中。

### 验证

#### Red（实现前）

```
$ gradlew :app:testAppDebugUnitTest --tests "io.legado.app.help.sync.LegacySyncFilesCleanupTest"
e: ...LegacySyncFilesCleanupTest.kt:48:14 Unresolved reference 'LegacySyncFilesCleanup'.
（19 处 Unresolved reference）
BUILD FAILED in 1m 32s
[exit code: 1]
```

#### Green（实现后）

```
$ gradlew :app:testAppDebugUnitTest --tests "io.legado.app.help.sync.LegacySyncFilesCleanupTest"
BUILD SUCCESSFUL in 24s
tests=10 failures=0 errors=0 skipped=0
```

10 条用例覆盖的安全边界：

| 用例 | 钉住的边界 |
|---|---|
| 两个遗留文件都存在时全部删除并返回删除数 | 正常路径 |
| 只存在其中一个时只删那一个 | 部分存在 |
| 重复执行是幂等的 | 第二次启动返回 0，不重复计数 |
| 没有任何遗留文件时返回 0 且不抛异常 | 全新安装 |
| 目录不存在时返回 0 且不抛异常 | 防御 |
| 绝不触碰 v6 自己的状态文件 | `sync_v6/` 下的 `state.json` / `device_id` / `base_shelf.json` 内容逐字保留 |
| 相似文件名不被误删 | `sync_state.json.bak`、`.tmp`、`sync_state_backup.json`、`my_sync_state.json` 等 6 个全部保留 |
| 同名目标是目录时绝不递归删除 | 目录及其内部文件保留 |
| 不删除 filesDir 下的其他无关文件 | `bookshelf.json` / `readConfig.json` 保留 |
| 清理目标清单恰好是那两个已知遗留文件 | 钉住清单本身，将来加文件名必须先改测试 |

#### 全量回归

```
$ gradlew :app:testAppDebugUnitTest
BUILD SUCCESSFUL in 23s
suites=32 tests=286 failures=0 errors=0 skipped=0
```

对比改动前 276 用例 / 31 套件，增量恰为 +10 用例 / +1 套件，无回归。

#### 残留引用核查

```
$ git grep -n "sync_state\|pending_progress" -- app/src/main
app/src/main/java/io/legado/app/App.kt:156:  // 清理 v6 重构后遗留的旧版同步本机文件（sync_state.json / pending_progress.json）。
```

唯一命中是新增的注释本身，无任何代码读写方。

## 第三部分：真机验证（PKT110，2026-12-05）

设备 `WWZHIBUKSKCM5LGA`（PKT110，1216×2640，density 560），已装 `io.legado.app.debug`，**含真实坚果云同步配置**（`dirsEnsuredForRoot = https://dav.jianguoyun.com/dav/legado/`）。

### 清理前：确认孤儿文件真实存在

```
$ adb shell run-as io.legado.app.debug ls -la files/
-rw------- 1 u0_a570 u0_a570   87 2026-12-01 12:09 sync_state.json
drwxr-xr-x 2 u0_a570 u0_a570 3452 2026-12-01 15:09 sync_v6
```

`sync_state.json` 内容（**注意：真实形态与 T-8 记述的「32 位 hashCode」不同**）：

```json
{ "lastHash": "v2:7e162f054b709a0bdb96fbc8579013f65ae1ad20c57cfff6b45d7391e36549a6" }
```

`pending_progress.json` 在本机**不存在**（v5 时代该设备未产生离线积压）。这与预期一致：清单按文件名删除，不存在的文件只是让计数为 0。

### 基线：APK 内确认含清理类

23 个 dex 的 APK（`legado_app_3.26.120516.apk`，versionCode 17365）：

```
LegacySyncFilesCleanup -> classes8.dex
sync_state.json        -> classes5.dex
pending_progress.json  -> classes5.dex
```

### 基线：清理前 md5

```
0b5eaa6b07b1387b07e34783b3b86867  files/sync_state.json
6b672822b1a793140e6d5fcaa6c9cb37  files/sync_v6/state.json
016084898dd812411f2be1da2d21f321  files/sync_v6/base_shelf.json
5f8f4c6b937df8226a735e83b541fc08  files/sync_v6/base_rules.json
47f5c98592224a69d01cfc30e66faf50  files/sync_v6/base_config.json
39637b2269abc066cb0d8fd67ced3a31  files/sync_v6/base_sources.json
```

数据库基线（`legado.db` 37 MB，含 10 本书 / 14 条阅读记录）已备份至 `build/device-backup-t8/`。

### 结果 1：孤儿文件被删除

`adb install -r` 升级（保留数据）→ `am force-stop` → 冷启动：

```
$ adb shell run-as io.legado.app.debug ls -la files/sync_state.json
ls: files/sync_state.json: No such file or directory
```

filesDir 清理后只剩 `ACache` / `profileInstalled` / `readConfig.json` / `restoreIgnore.json` / `sync_v6` / `themeConfig.json`——**`sync_state.json` 已消失，其余文件一个不少**。

### 结果 2：`sync_v6/` 完好无损

```
$ adb shell run-as io.legado.app.debug ls files/sync_v6/
base_config.json  base_rules.json  base_shelf.json  base_sources.json  state.json
```

清理后 md5：

| 文件 | 清理前 | 清理后 | 判定 |
|---|---|---|---|
| `base_shelf.json` | `016084898dd8…` | `016084898dd8…` | 未变 |
| `base_rules.json` | `5f8f4c6b937d…` | `5f8f4c6b937d…` | 未变 |
| `base_config.json` | `47f5c9859222…` | `47f5c9859222…` | 未变 |
| `base_sources.json` | `39637b2269ab…` | `39637b2269ab…` | 未变 |
| `state.json` | `6b672822b1a7…` | `2ebac4c14631…` | **变化，见下** |

`state.json` 的变化是**启动时正常同步**所致，非损坏：`lastSuccessAt` 从 `1796447809489` 推进到 `1796459767413`，`remoteDomainTokens` 新增 `SHELF` 令牌，`domainLocalHashes` 四域哈希**完全未变**。

### 结果 3：幂等（二次冷启动）

```
$ adb shell am force-stop io.legado.app.debug && am start ...
$ adb shell run-as io.legado.app.debug ls files/ | grep -E "sync_state|pending_progress"
（无输出）
$ adb shell run-as io.legado.app.debug ls files/sync_v6/
base_config.json  base_rules.json  base_shelf.json  base_sources.json  state.json
```

文件未复现、v6 状态完好、无崩溃（`FATAL EXCEPTION` 无命中，进程存活 PID 10866）。

### 结果 4：同步功能正常

点击书架右上角「同步」（`tv_sync_action` bounds `[908,184][1076,282]`）：

```
"lastSuccessAt": 1796459906617   （手动同步后再次推进）
"lastUploadedDeviceHash": "4c1352ea3535dc3caea2aaa1b6b850de5e985c17fba8127a9afd69997b69efff"
```

书架「全部」页显示 `1 / 2 · 共 10 本`，与数据库 10 本一致；6 本书正常渲染（封面、书名、作者、进度、最新章节）。

### 结果 5：阅读进度零丢失

清理前 / 清理后 / 手动同步后三次 dump `books` 表，**10 行逐行完全一致**（`durChapterIndex` / `durChapterPos` / `durChapterTime` / `syncTime` 全部相同），`readRecord` 仍为 14 行。

| 书 | durChapterIndex | durChapterPos | 清理后 |
|---|---|---|---|
| 绍宋 | 190 | 1184 | 未变 |
| 我有一本冒险者指南 | 617 | 4063 | 未变 |
| 这个地下城长蘑菇了 | 852 | 1657 | 未变 |
| 序列：吃神者 | 1109 | 545 | 未变 |
| 自由的你 | 0 | 0 | 未变 |
| 启示路 | 0 | 0 | 未变 |
| 龙族VI：蚀梦之徒 | 1 | 0 | 未变 |
| （其余 3 本） | — | — | 未变 |

### 证据截图

- [legacy-sync-files-cleanup-1-after-cleanup.png](legacy-sync-files-cleanup-1-after-cleanup.png)：清理后书架正常渲染，「全部」共 10 本
- [legacy-sync-files-cleanup-2-sync-ok.png](legacy-sync-files-cleanup-2-sync-ok.png)：手动点「同步」后无异常

## 未覆盖项与残余风险

- **本机没有 `pending_progress.json`**，因此「删除该文件不丢 v5 离线进度」仍**只有代码推理、未经实测**。推理依据：v6 的 `exportDevicePayload` 从 `db.bookDao.all` 重新导出全部已读进度，与该文件无关。若要实测需构造一台有离线积压的设备，或临时手动造出该文件验证删除行为（文件操作本身已由 10 条用例覆盖）。
- **`App.onCreate` 中的接入未做单测**。启动协程依赖 `Application` 环境，现有套件未覆盖 `App`；清理函数已抽为纯函数并充分测试，真机已验证接入生效。
- **未验证清理与同步的并发时序**。清理在启动协程中与 `downloadAllBookProgress` 并发。已确认无影响：v6 从不读这两个文件，无论删除先后都不改变同步行为；真机两次冷启动均未出现异常。
- **真实 `sync_state.json` 形态是 `v2:<sha256>` 而非 T-8 记述的「32 位 hashCode」**。不影响行为（清理不解析内容、只按文件名删除），但说明 T-8 的背景描述已过时。
- **仅在 Debug 版验证**，未验证 Release 版（R8 混淆后 `LegacySyncFilesCleanup` 为纯 Kotlin 对象、无反射依赖，风险低）。


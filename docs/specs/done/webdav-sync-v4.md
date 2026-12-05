# WebDav 同步 v4：新设备首次同步拿不到数据

> 状态：done · 日期：2026-11-30

## 目标

修掉「新设备配好 WebDAV、点同步、什么都没回来」这条链路上的三个独立缺陷，并顺带处理实测中发现的两处风险。

- G1：保护书源不被空列表覆盖的机制，不能同时把**下载方向**也拦掉。
- G2：新设备必须能拿到书源、分组、阅读进度、阅读记录。
- G3：新设备必须能拿到**书**本身（按便携性区分）。
- G4：云端载荷读不出来时，不许用本地覆盖云端。
- G5：同一批同步请求不应被重复执行。

## 背景

用户报告（原话）：

> 我给我的平板新安装了最新的 debug 版本，我发现一个问题，webdav 配置好以后我点击书架页面的同步，会卡一会儿，并且我的书源、在读的书籍、阅读进度、分组都没有同步回来。

本机起最小 WebDAV 服务器复现（见证据），日志给出直接答案：

```
syncUserData 本地书源为空，跳过上传以保护云端书源
```

三个根因互相独立，但叠在一起表现为「同步静默无效」：

| # | 缺陷 | 后果 |
|---|---|---|
| 1 | `SkipToProtectSources` 什么都不做 | 新设备永久同步不到任何东西 |
| 2 | `lastHash == null`（从未同步过）落进「双改」分支 | 新设备被当成「两边都改过」 |
| 3 | `books` 只 update 不 insert | 书架永远为空 |

## 范围与非目标

### 范围内

**A. 书源保护的语义修正（`SyncDecision`）**

`SkipToProtectSources` 从「不上传也不下载」改为「下载但不上传」，并删除该分支（语义上等价于 `ReplaceLocal`）。

自锁链条：本地没有书源 → 不上传 → 也不下载 → 本地永远没有书源 → 永远不上传。

**B. 首次同步的区分（`SyncDecision` + `SyncData.hasUserContent`）**

`lastHash == null` 时按本机是否有**用户内容**分流：

| 本机状态 | 判定 | 理由 |
|---|---|---|
| 无书/书源/书签 | `ReplaceLocal` | 真正的新设备，拉云端 |
| 有书/书源/书签 | `UploadLocalBothChanged` | 老设备首次配置，不能清空用户数据 |

判据不含 `groups`：全新安装的库里有 7 个出厂内置分组（负数 ID），若算作内容则每台新设备都被误判成老设备。

**C. 书籍按便携性重建（`BookSync` + `applyV3`）**

| 类型 | `bookUrl` 含义 | 可重建 |
|---|---|---|
| 网络书 | 书源站点详情页 URL | ✅ |
| WebDAV 书 | 本机保存路径（不搬运）+ `origin` 含 `webDav::<云端地址>` | ✅ |
| 本地书 | 本机文件路径 | ❌ 文件在别的机器磁盘上 |

`BookSync` 新增 `bookUrl` / `origin` / `originName` / `kind` / `coverUrl` / `intro` 与 `restorable()`；`applyV3` 对「本机没有且可重建」的书执行 insert。

**D. 云端不可读时放弃本次同步（`SyncDecision.SkipUnreadableRemote`）**

| 情况 | 判定 |
|---|---|
| `ObjectNotFoundException` | 云端确实没有 → `UploadLocal` |
| 下载成功但非 JSON / 解析失败 | 云端有但读不出 → 跳过 |
| 其它异常（网络/401/5xx） | 可能有但没读到 → 跳过 |

跳过时**不** `SyncState.save`。

**E. 同步节流与请求去重（`SyncThrottle`）**

- 成功同步后 60 秒内跳过隐式触发；用户点击传 `force = true` 绕过。
- 失败不记时间戳（否则临时失败被放大成「一分钟内不能重试」）。
- `migrateOldProgressIfNeeded` 不再重复拉取同一个聚合文件。

### 非目标

- 不改 WebDAV 协议层。
- 不做增量（差量）传输，仍传全量载荷。
- 不为本地书做跨设备文件传输（已有「自动上传」开关承担）。
- 不改同步指纹算法。

## 关键设计

### 为什么「保护」必须只保护一个方向

书源空保护的原始意图是对的：防止一次数据损坏用空列表冲掉云端书源。但它的实现是「跳过整次同步」，于是把**读**也一起跳过了。

正确的守护点是**单向的**：上传时若本地书源为空则不上传（避免污染云端），但下载照常。这样设备能自愈：拿到云端书源后，下一轮本地就不再为空，正常进入上传逻辑。

### 为什么用 `hasUserContent` 而不是 `isEmpty`

`SyncData.isEmpty()` 把 `groups` 计入。全新安装的库在 `AppDatabase.dbCallback.onOpen` 里会种 7 个内置分组，因此 `isEmpty()` 对新设备恒为 false，无法用来区分。

### 为什么网络书可以重建而本地书不行

`BookSync` 不带 `bookUrl` 的原设计是为了避免把 `/sdcard/...` 这类本机路径搬到别的设备——这对本地书是对的。但网络书的 `bookUrl` 是书源站点上的详情页 URL，跨设备指向同一本书；`BookshelfViewModel.addBookByUrl` 正是用 `bookUrl` + `origin` 重建书籍的。

因此导出时按 `origin` 分流：本地/WebDAV 书的 `bookUrl` 置空，网络书原样携带。

### 节流为什么不能记在失败上

`downloadAllBookProgress` 的失败通常来自网络抖动或云盘限流，属于**临时**状态。若失败也记 `lastSuccessAt`，接下来一分钟内的所有重试都会被节流吞掉，用户会看到「同步按钮没反应」，比不节流更糟。

## 验收标准

- AC-1：新设备（本机无用户内容）首次同步，云端有书源/分组/阅读记录时，三者在同步后均出现在本地。
- AC-2：老设备（本机已有书源）首次配置 WebDAV，同步后本机原有书源一条不少。
- AC-3：新设备同步后，云端可重建的书（网络书、WebDAV 书）出现在书架，本地书不被重建。
- AC-4：网络书重建后 `bookUrl` 为书源站点 URL；WebDAV 书重建后 `origin` 保留 `webDav::` 前缀且带本地类型位。
- AC-5：云端 `syncData.json` 内容损坏时，同步跳过且**不**发生上传；云端文件内容不变。
- AC-6：云端确实不存在 `syncData.json` 时，仍正常上传本地数据。
- AC-7：成功同步后 60 秒内的隐式触发被跳过；`force = true` 时不被跳过。
- AC-8：从未成功同步过时不被节流。
- AC-9：冷启动 WebDAV 请求数由 14 降到 11 以内，`bookProgress.json` 拉取由 4 次降到 1 次。
- AC-10：`gradlew :app:testAppDebugUnitTest` 全绿，用例数不少于 195。
- AC-11：文档门禁 `tools/check-docs.ps1` 退出码 0。

## 验收标准 ↔ 测试用例映射

| 验收标准 | 测试用例 | 位置 |
|---|---|---|
| AC-1 | `SyncDecisionFreshDeviceTest.从未同步过的设备面对有数据的云端应以云端为准` | `app/src/test/java/io/legado/app/help/sync/` |
| AC-2 | `SyncDecisionFreshDeviceTest.从未同步过且本机有用户数据时以本地为准上传`、`SyncDecisionFreshDeviceTest.出厂内置分组不算用户内容` | 同上 |
| AC-3 | `BookSyncPortableTest.本地书导出时清空 bookUrl`、`BookSyncPortableTest.WebDAV 书导出时清空 bookUrl 但保留 origin` | 同上 |
| AC-4 | `BookSyncPortableTest.网络书还原后 bookUrl 指向书源站点`、`BookSyncPortableTest.WebDAV 书还原后带本地类型位且 origin 可定位云端文件` | 同上 |
| AC-5 | `SyncDecisionFreshDeviceTest.云端载荷读不出来时放弃本次同步`、`云端读不出来这种判定优先于云端无数据` | 同上 |
| AC-6 | `SyncDecisionFreshDeviceTest.云端确实没有数据时仍上传本地` | 同上 |
| AC-7 | `SyncThrottleTest.刚同步成功后立即再触发应被跳过`、`用户主动点击必须绕过节流` | 同上 |
| AC-8 | `SyncThrottleTest.从未成功同步过时必须同步` | 同上 |
| AC-9 | 真机实测，见证据 `webdav-sync-v4-check.txt` | — |
| AC-10 | `gradlew :app:testAppDebugUnitTest` 用例数（228） | 证据同上 |
| AC-11 | `pwsh -File tools/check-docs.ps1` 退出码 0 | 证据同上 |

## 数据流与接口变化

- `SyncData.hasUserContent(): Boolean` 新增。
- `SyncData` 不变（载荷版本仍为 3，可向后兼容）。旧客户端读到 `BookSync` 多出的字段会忽略，新客户端读旧载荷时这些字段为空——`restorable()` 对空 `origin` 返回 false，行为退化为「只更新不新增」，与旧版一致。
- `SyncDecision.SkipToProtectSources` **删除**；新增 `SyncDecision.SkipUnreadableRemote`。
- `SyncDecision.decide(...)` 增加 `remoteUnreadable: Boolean = false` 参数（有默认值，调用点兼容）。
- `BookSync` 新增 6 个字段与 `restorable()` / `toBook()`。
- `SyncThrottle`（新）与 `SyncState.lastSuccessAt` / `markSuccess()`（新）。
- `AppWebDav.downloadAllBookProgress` 增加 `force: Boolean = false` 参数。

## 边界情况与失败处理

- **出厂内置分组不参与判定**：见「关键设计」。
- **`bookUrl` 为空的网络书**（脏数据）：`restorable()` 要求 `origin` 非空，否则不重建。
- **重建的书与唯一索引冲突**：insert 前用 `bookDao.has(name, author)` 兜底，顺序用 `minOrder - 1` 排到末尾。
- **重建立即产生「僵尸书」**：本地书被排除。网络书与 WebDAV 书在首次打开时才解析目录，失败会走各自的错误提示（不静默）。
- **时钟回拨**：`SyncThrottle` 对 `lastSuccessAt` 在未来时按「可以同步」处理，避免永久节流。
- **节流掩盖真实失败**：只在整条链路无异常时 `markSuccess`。

## 测试方案

- 纯函数（不依赖 Android）：`SyncDecision`（含新分支）、`SyncThrottle`、`BookSync.restorable/toBook`。
- 真机（本机 WebDAV 服务器）：四场景——新设备、老设备首次配置、云端损坏、节流请求数。
- 命令：`gradlew :app:testAppDebugUnitTest`；`gradlew assembleAppDebug`；`pwsh -File tools/check-docs.ps1`。

## 假设与风险

- 假设：云端载荷丢失（被误删）时，`ObjectNotFoundException` 仍按「云端无数据」处理。若云端被清空而本地是老数据，会重新上传本地——这是期望行为。
- 风险 1：**重建的 WebDAV 书 `bookUrl` 为空**。若「按需下载」开关关闭且本地无文件，打开会提示「按需下载已关闭」，这是既有提示，不是新增缺陷。
- 风险 2：**`hasUserContent` 的判据可能过窄**。若用户只有自定义分组、没有书/书源/书签，会被判成新设备而拉取云端，本地那几个分组被覆盖。判断为可接受：只有分组而无任何书的场景极罕见，且分组本身可重建。
- 风险 3：**节流 60 秒**是经验值。多设备频繁交替使用时可能感觉「同步滞后」，但用户可随时点「同步」绕过。
- 回滚方案：`git revert`；本轮无数据库结构变更，无迁移风险。

## 变更记录

- 2026-11-30：初版。实测复现用户报告，定位三个独立根因 + 两处附带风险；用户确认一并修复「卡一会儿」与「云端被覆盖」。

## 决策记录
- 决策日期：2026-12-05（补记；实现完成于 2026-11-30，提交 `447759a56`）
- 决策：新增设备的「空本地列表」与「用户真的清空了」必须区分，只有后者才允许覆盖云端；下载方向不受书源保护逻辑拦截。
- 理由：G1 的原始约束是为了防止空列表回传覆盖云端，但同一条件把下载方向也拦掉了，导致新设备永远拿不到数据。
- 被放弃的备选：以「首次同步一律以云端为准」硬覆盖本地——会在用户离线新建数据后升级的机型上丢本地数据。
- 未达成的 AC：场景 A 中「打开 WebDAV 书实际抓取目录正文」未实测（模拟器无可用书源，`https://site.example.com` 为假域名）；WebDAV 书重建后的按需下载未在本轮复测（v3 阶段已实测过该链路）。见 `docs/evidence/webdav-sync-v4-check.txt` 第 [8] 节。

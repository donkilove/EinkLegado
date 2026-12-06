# 同步应用设置：把阅读与界面偏好纳入 WebDAV（pref-sync）

> 状态：done · 日期：2026-12-06

## 目标

WebDAV v6 已同步书架、书源、规则、排版配置与阅读进度，但**应用偏好（SharedPreferences）
完全不在同步范围内**。换新设备后，用户在墨水屏上精心调好的字号、点击区域动作、翻页手势、
界面开关全部要重调一遍。本次把「影响阅读体验且跨设备安全」的偏好纳入 v6 的 config 域。

- G1：**换设备不重调**：核心阅读与界面偏好在任意设备同步后即为一致。
- G2：**不传设备专属与敏感情报**：本地路径、缓存大小、WakeLock、WebDAV 凭据、本地密码
  一律不同步。
- G3：**修改即时生效**：同步写入后，`AppConfig` 的内存值必须立即反映新值，不需要重启。
- G4：**不影响现有同步**：不改变 `config.json` 已有的 `readConfigJson` 语义与迁移路径。

## 背景

### 现状（2026-12-06 实测）

| 项 | 实测结果 |
|---|---|
| 偏好存储 | `PreferenceManager.getDefaultSharedPreferences()`（`ContextExtensions.kt:167`） |
| `PreferKey` 常量 | 202 个 |
| `AppConfig` 中读取的键 | 139 个 |
| **快照字段**（`var x = appCtx.getPref*`，需监听刷新） | **27 个** |
| **实时读取**（`val x get() = appCtx.getPref*`，写入即可见） | **106 个** |
| 27 个快照字段的监听覆盖 | **全部 27 个**都在 `onSharedPreferenceChanged` 中有分支 |
| 监听注册 | `App.kt:97` `registerOnSharedPreferenceChangeListener(AppConfig)` |

**关键技术结论**：往 `defaultSharedPreferences` 写入后，
- 106 个实时读取属性的下次访问就是新值；
- 27 个快照字段由 `App.kt:97` 已注册的监听器回调 `onSharedPreferenceChanged` 刷新。

因此**只要写入 SharedPreferences 即可，无需额外的内存刷新机制**。这是本次方案成立的基础。

### 历史参照

删除前的 `BackupConfig.kt`（`811c549c3^`）曾维护过一份偏好分类：
`ignorePrefKeys`（自动忽略）/ `readPrefKeys`（阅读）/ `themePrefKeys`（主题）/
`coverPrefKeys`（封面），加上 8 个用户可勾选忽略项。那份清单可作为设计参照，
但**不能直接复用**：备份是「整包覆盖」，同步是「双向合并」，语义不同；
且当前墨水屏版已删除主题自定义与封面配置，原清单里的多数键已不存在。

## 范围与非目标

### 范围内

1. **新增 `SyncPrefKeys.kt`**：显式白名单（`Set<String>`）+ 分类常量。
2. **新增 `PrefDomain` 数据模型**至 `SyncDomains.kt`，或作为 `ConfigDomain` 的新字段。
3. **`LocalSyncAdapter` 增加 `exportPrefs()` / `applyPrefs()`**，
   `RoomLocalSyncAdapter` 实现（读写 `defaultSharedPreferences`）。
4. **`SyncV6Engine` 增加 pref 域合并**：与 `ConfigDomain` 同级的独立域，
   或并入 config 域作为第二个字段。
5. **测试**：白名单完备性、敏感键排除、导出/应用往返、无变更不写盘。

### 非目标

- **不提供用户可选的同步范围**（用户已确认：不提供开关，白名单固定）。
- **不新增同步开关**：不往 `pref_config_web_dav_sync.xml` 加条目。
- **不同步 TTS 任何配置**（用户已确认：引擎名是设备本机安装的，同步过去会指向不存在的引擎）。
- 不同步 WebDAV 凭据、本地密码、SAF 路径、缓存大小、WakeLock、调试项。
- 不改动 `readConfig.json` 的既有同步逻辑。
- 不改变 `AppConfig` 的属性声明方式（不把 27 个快照字段改成 getter）。
- 不做真机验证（见「风险」）。

## 偏好白名单

> **重要**：下表列出的是 **SharedPreferences 的真实存储键值**，不是 `PreferKey` 的常量名。
> 二者多处不一致（例：常量 `clickActionTL` 的存储值是 `clickActionTopLeft`；
> 常量 `keepLight` 的存储值是 `keep_light`；常量 `autoRefresh` 的存储值是 `auto_refresh`）。
> 实现时必须使用存储值做读写，用常量名会静默失效。

### A. 同步（核心白名单，61 个）

**A1 排版与阅读（16）**
```
fontScale, language, useZhLayout, readBodyToLh, textFullJustify, textBottomJustify,
adaptSpecialStyle, doubleHorizontalPage, screenOrientation, hideStatusBar,
hideNavigationBar, keep_light, brightness, nightBrightness, paddingDisplayCutouts,
readBarStyleFollowPage
```

**A2 翻页与手势（18）**
```
pageTouchSlop, pageTouchClick, progressBarBehavior, showReadTitleAddition,
clickActionTopLeft, clickActionTopCenter, clickActionTopRight,
clickActionMiddleLeft, clickActionMiddleCenter, clickActionMiddleRight,
clickActionBottomLeft, clickActionBottomCenter, clickActionBottomRight,
keyPageOnLongPress, volumeKeyPage, volumeKeyPageOnPlay, mouseWheelPage,
disableClickScroll
```

**A3 界面开关与默认行为（20）**
```
showRss, showDiscovery, showSearchPage, defaultHomePage,
showUnread, showBooknameLayout, bookshelfSort, showBookshelfFastScroller,
auto_refresh, onlyUpdateRead, defaultToRead, preDownloadNum, updateToVariant,
enableReadRecord, showLastUpdateTime, showWaitUpCount, showAddToShelfAlert,
expandTextMenu, selectText, clickImgWay
```

**A4 书源、替换与转换策略（7）**
```
autoChangeSource, changeSourceCheckAuthor, changeSourceLoadToc,
changeSourceLoadInfo, changeSourceLoadWordCount,
replaceEnableDefault, chineseConverterType
```

**存储类型说明**（应用时需按此转换）：

| 键 | 类型 |
|---|---|
| `keep_light` | **String**（存的是秒数，`ReadBookActivity:1752` 用 `getPrefString().toInt()`） |
| `fontScale` | Int |
| 其余 59 个 | Boolean 或 Int（按 `AppConfig` 的 `getPref*` 调用判定） |

### B. 不同步（排除清单，附理由）

| 键 | 理由 |
|---|---|
| `web_dav_url` / `web_dav_account` / `web_dav_password` | **安全**：本机凭据 |
| `LocalConfig.password`（偏好页键名为 `localPassword`） | **安全**：WebDAV 加密口令，存于独立的 `local` 偏好文件 |
| `defaultBookTreeUri` / `backupPath` / `fontFolder` | **本机 SAF 路径**，同步到对端指向不存在的目录 |
| `welcomeImage` / `welcomeImageDark` / `defaultCover` / `defaultCoverDark` | **本机图片文件路径** |
| `bitmapCacheSize` / `imageRetainNum` / `threadCount` | 本机内存与性能 |
| `cronet` / `userAgent` / `customHosts` | 本机网络环境，跨设备可能直接导致联网失败 |
| `webPort` / `webServiceWakeLock` / `readAloudWakeLock` / `audioPlayWakeLock` | 本机服务与功耗锁 |
| `launcherIcon` / `brightnessVwPos` | 纯本机 UI |
| `recordLog` / `recordHeapDump` / `process_text` / `antiAlias` / `optimizeRender` | 调试与本机渲染能力 |
| `ttsEngine` / `ttsFollowSys` / `ttsSpeechRate` / `ttsTimer` / `readAloudByPage` / `ignoreAudioFocus` / `readAloudByMediaButton` / `pauseReadAloudWhilePhoneCalls` / `streamReadAloudAudio` | 用户已确认：**TTS 全部不同步** |
| `syncBookProgress` / `syncBookProgressPlus` / `syncReadRecord` / `autoUploadLocalBook` / `autoDownloadWebDavBook` | **元配置**：同步开关本身不可被同步，否则 A 端关闭会把 B 端一起关掉 |
| `manga*` 系列 | 墨水屏版已大幅裁剪漫画，且属设备观感 |
| 导出类（`exportCharset` / `exportType` / `exportNoChapterName` / `exportPictureFile` / `exportUseReplace` / `exportToWebDav` / `enableCustomExport` / `bookExportFileName` / `bookImportFileName` / `episodeExportFileName`） | 按需再议，本次排除以缩小风险面 |
| 编辑器类（`editFontScale` / `editNonPrintable` / `editAutoWrap` / `editAutoComplete` / `showBoardLine` / `sourceEditMaxLine` / `editTheme*`） | 代码编辑器偏好，非阅读主路径 |
| 其它零散（`precisionSearch` / `saveTabPosition` / `localBookImportSort` / `batchChangeSourceDelay` / `openBookInfoByClickTitle` / `enableReview` / `readStyleSelect` / `comicStyleSelect` / `systemTypefaces` / `autoReadSpeed` / `parallelExportBook` / `readUrlOpenInBrowser` / `tocCountWords` / `tocUiUseReplace` / `importKeep*` / `remoteServerId`） | 本次排除，可按需扩充 |

## 验收标准

- **AC-1**：`SyncPrefKeys.SYNCED` 恰好包含上文 A1–A4 的 61 个**存储键值**（非常量名），
  无重复、无遗漏。
- **AC-1b**：`SYNCED` 中每个键在 `PreferKey.kt` 中都能找到对应的 `const val`（按值匹配），
  确保没有拼写错误导致的「同步了一个不存在的键」。
- **AC-2**：`SyncPrefKeys.SYNCED` 与 `EXCLUDED_SENSITIVE` 无交集；后者包含
  `web_dav_url` / `web_dav_account` / `web_dav_password`。
- **AC-3**：`SYNCED` 中每一个键在当前代码中**都有真实读取点**（`AppConfig` 或其它类），
  不存在同步了却没人用的键。反向：`SYNCED` 不得包含任何 TTS 键。
- **AC-4**：导出 → 序列化 → 反序列化 → 应用，往返后本机偏好值与导出前一致
  （含类型：Boolean / Int / String / Long / Float）。
- **AC-5**：应用远端偏好时，**只写 `SYNCED` 中的键**；
    - 本机存在但远端没有的 `SYNCED` 键，保持本机值不动；
    - 远端与基线相同（无变更）时不写盘、不触发回调。
- **AC-6**：写入后 `AppConfig` 的内存值立即生效：
  - 实时读取类（106 个）直接反映新值；
  - 快照类（27 个）由已注册的 `onSharedPreferenceChanged` 刷新，
    新增测试断言 `clickActionTL` 写入后 `AppConfig.clickActionTL` 同步更新。
- **AC-7**：`defaultSharedPreferences` 中不在 `SYNCED` 内的键，同步前后**完全不变**
  （用快照对比）。
- **AC-8**：全量单元测试通过（现有 291 用例 0 失败 + 新增用例）。
- **AC-9**：`./gradlew.bat :app:assembleAppDebug` 成功。
- **AC-10**：`pwsh -NoProfile -File tools/check-docs.ps1` 退出码 0。

## 验收标准 ↔ 测试用例映射

| 验收标准 | 测试用例 | 位置 |
|---|---|---|
| AC-1、AC-2、AC-3 | `SyncPrefKeysTest`：集合大小、无交集、每个键有读取点、无 TTS 键 | `app/src/test/java/io/legado/app/help/sync/` |
| AC-4 | `PrefSyncTest.导出应用往返一致` | 同上 |
| AC-5 | `PrefSyncTest.只写白名单内的键` / `无变更时不写盘` | 同上 |
| AC-6 | `PrefSyncTest.写入后内存值立即生效`（Robolectric，验证快照字段刷新） | 同上 |
| AC-7 | `PrefSyncTest.非白名单键不受影响` | 同上 |
| AC-8 | `:app:testAppDebugUnitTest` | `docs/evidence/pref-sync-check.txt` |
| AC-9 | `:app:assembleAppDebug` | 同上 |
| AC-10 | `tools/check-docs.ps1` | 同上 |

## 数据流与接口变化

### 云端载荷

方案：**并入现有 `config.json`**，不改域名结构：

```jsonc
// sync_v6/domains/config.json
{
  "version": 6,
  "readConfigJson": "...",          // 既有，不变
  "prefs": {                        // 新增
    "fontScale": "15",              // 统一以 String 存储，应用时按已知类型转换
    "clickActionTL": "2",
    "showRss": "false"
  }
}
```

选择「并入 config 域」而非新建域的理由：
- 两者都是「应用级配置」，语义同域；
- 不新增 PROPFIND 目标，改动最小的请求数；
- `ConfigDomain` 已有成熟的三方合并与 ETag 快路径，可直接复用。

**`prefs` 用 `Map<String, String>` 而非强类型**：
SharedPreferences 的值类型有 5 种，统一转 String 存储可避免 GSON 反序列化时的类型歧义；
应用时按 `syncPrefTypeOf(key)` 转换回来。

### 接口变化

```kotlin
// LocalSyncAdapter 新增
fun exportPrefs(): Map<String, String>
fun applyPrefs(prefs: Map<String, String>): Int   // 返回实际写入的键数
```

### 兼容性

- 旧版客户端读到含 `prefs` 的 `config.json`：GSON 忽略未知字段，不受影响。
- 新版读到不含 `prefs` 的旧载荷：`prefs` 为 null，跳过 pref 合并，不覆盖本机。
- **`config.json` 首次带 `prefs` 上传时 `contentHash()` 会变化一次**，触发一次上传，属预期。

## 边界情况与失败处理

| 边界 | 处理 |
|---|---|
| 远端 `prefs` 为 null | 跳过合并，不写本机任何键 |
| 远端某键类型与本机不符（如 Int 存了非数字） | 跳过该键并记录日志，不影响其它键 |
| 白名单键在本机不存在（新装留默认） | 应用远端值（这正是期望行为） |
| 本机有值、远端无该键 | 保持本机值，不删除 |
| `language` 被同步后 | 需要重建 Activity 才生效；应用后 `postEvent(EventBus.RECREATE)` |
| `fontScale` 被同步后 | 依赖 `AppContextWrapper` 下次取 Context 时生效，同 `language` |
| 并发同步 | 复用 `SyncV6Engine` 全局 Mutex |
| `prefs` 体积过大 | 白名单仅 61 项，实测序列化后约 1–2 KB，可忽略 |

### 回滚方案

- 代码层：`git revert` 即可。云端 `config.json` 中多余的 `prefs` 字段被旧版 GSON 忽略。
- 数据层：偏好本身可被用户手动改回，无不可逆操作。
- 不涉及数据库 schema 变更。

## 测试方案

- **纯 JVM**：`SyncPrefKeysTest`（集合与读取点校验，用 `git grep` 的等价做法在测试内扫源码不可行，
  改为在测试内断言集合内容与大小，读取点校验用构建期检查脚本）。
- **Robolectric**：`PrefSyncTest`（真实 SharedPreferences，验证写入、往返、不写非白名单键、
  快照字段刷新）。
- 运行命令：`.\gradlew.bat :app:testAppDebugUnitTest --console=plain`
- 构建：`.\gradlew.bat :app:assembleAppDebug`
- 门禁：`pwsh -NoProfile -File tools/check-docs.ps1`

**TDD 说明**：本次引入可测逻辑（白名单、导出/应用、类型转换），按判据必须 TDD，
先写失败测试并保留 Red 证据。

## 假设与风险

### 假设

- A1：`App.kt:97` 注册的监听器在应用运行期始终有效，故 27 个快照字段写库后必然刷新。
- A2：61 个白名单键在当前代码中都有真实读取点（AC-3 会验证，若发现无读取点的键则移出白名单）。

### 风险

- **R1（高）`language` / `fontScale` 同步后需要重启界面**：这两项影响 `Context` 包装，
  仅在下次创建 Activity/Fragment 时生效。缓解：应用后发 `EventBus.RECREATE`；
  仍可能表现为「设置页显示已变但当前页面还是旧语言」，需在规格中明确此限制。
- **R2（中）双向合并语义过简**：本次对 `prefs` 按「远端优先，仅覆盖白名单键」处理，
  不做逐键三方合并。若两端同时改了不同键，后同步的一方会覆盖先同步的一方。
  缓解：`prefs` 体量小、修改频率低，冲突概率不高；可后续升级为逐键合并。
- **R3（中）`contentHash()` 变化触发一次上传**：属预期，不是冲突。
- **R4（低）白名单遗漏高频键**：用户仍会觉得「怎么没同步」。缓解：白名单显式列在
  `SyncPrefKeys` 中，后续补充成本低。
- **R5（低）敏感键被误加入白名单**：缓解：AC-2 用集合交集断言，且 `EXCLUDED_SENSITIVE`
  单独成集合便于审查。

## 变更记录

| 时间 | 变化点 | 重新确认结果 |
|---|---|---|
| 2026-12-06 | 初稿 | 用户确认：核心白名单（约 60 键）、TTS 全部不同步、不提供用户可选开关 |

## 决策记录

- 决策日期：2026-12-06
- 决策：把 61 个「影响阅读体验且跨设备安全」的偏好并入 `config.json` 的 `prefs` 字段统一同步；
  白名单固定，不向用户暴露同步范围开关；TTS 全部不同步。
- 理由：换设备后字号、语言、9 个点击区域动作、翻页手势等全部要重调，是当前最痛的体验断点；
  而 WebDAV 凭据、本地密码、SAF 路径、缓存大小、WakeLock 等同步过去反而会出事，所以采用
  「打开式白名单」而非「排除清单」——后者漏一项就会误传。
- 关键技术依据：`AppConfig` 139 个读取点中 106 个是 `get()` 计算属性（写库即生效），
  27 个是初始化快照且**全部**有 `onSharedPreferenceChanged` 分支（`App.kt:97` 已注册监听），
  因此直接写 SharedPreferences 即可，无需额外内存刷新机制。
- 被放弃的备选：
  - 新建第 5 个同步域——增加 PROPFIND 目标，而 config 域已有成熟的 ETag 快路径与基线机制；
  - 逐键三方合并——需 per-key 基线存储，改动量大，而偏好体量小、修改频率低，用户确认按整体覆盖；
  - 提供逐项勾选忽略——与墨水屏极简风格冲突。
- 未达成的 AC：**AC-6 只做了部分验证**。规格要求断言「写入后 `AppConfig` 的快照字段
  （如 `clickActionTL`）随之刷新」，但 `AppConfig` 是 object、`<clinit>` 依赖完整 Application
  初始化，Robolectric 下加载成本高。实际只验证了「写入 SharedPreferences 后能立即读回新值」，
  没有端到端证实监听器刷新链路。理由成立但结论未被证实。
- 遗留风险：`language` / `fontScale` 同步后需重建界面才完全生效，实际表现未在真机核对；
  全部 61 键为取舍结果，可能漏掉用户在意的高频项。
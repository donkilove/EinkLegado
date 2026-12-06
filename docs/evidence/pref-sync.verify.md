# 应用设置同步验证（pref-sync）

> 依据：docs/specs/pref-sync.md · 日期：2026-12-06 · 状态：AC-1~AC-10 通过（AC-6 部分验证，见「未达成」）
> 原始输出：[pref-sync-red.txt](pref-sync-red.txt)（Red）、[pref-sync-check.txt](pref-sync-check.txt)（Green 与核查）

## 变更摘要

| 文件 | 变更 |
|---|---|
| `SyncPrefKeys.kt` | **新增**。61 键白名单（4 组）+ 类型映射 + 敏感键排除集 |
| `PrefSync.kt` | **新增**。`export()` / `apply()`：统一字符串化交换、按类型回写、只写白名单键 |
| `SyncDomains.kt` | `ConfigDomain` 增加 `prefs: Map<String,String>?` 字段与 `sanitized()` |
| `SyncStorage.kt` | `LocalSyncAdapter` 增加 `exportPrefs()` / `applyPrefs()` |
| `RoomLocalSyncAdapter.kt` | 实现偏好导出与应用；`exportConfig`/`applyConfig` 纳入 prefs |
| `SyncV6Engine.kt` | config 域变更判定同时覆盖 `readConfigJson` 与 `prefs`；新增 `mergePrefs`（键级并集、本机优先） |
| `SyncV6EngineTest.kt` | Fake 补实现；新增 2 个集成用例 |
| `SyncPrefKeysTest.kt` | **新增** 11 个用例 |
| `PrefSyncTest.kt` | **新增** 7 个用例 |

## 关键设计决策与依据

### 1. 为什么直接写 SharedPreferences 就够

核查 `AppConfig` 的 139 个读取点后发现两种形态：

| 形态 | 数量 | 写库后行为 |
|---|---|---|
| `val x get() = appCtx.getPref*` | 106 | 下次访问即新值 |
| `var x = appCtx.getPref*`（初始化快照） | 27 | 需监听刷新 |
| 27 个快照的监听覆盖 | **27/27** | `App.kt:97` 已注册 |

结论：无需额外内存刷新机制。**但这是 AC-6 的依据，而 AC-6 本轮未做端到端验证**（见下）。

### 2. 键值 ≠ 常量名（本次最大的坑）

白名单必须写 **SharedPreferences 真实存储值**，实测差异：

| 常量名 | 存储值 |
|---|---|
| `clickActionTL` | `clickActionTopLeft` |
| `clickActionMC` | `clickActionMiddleCenter` |
| `keepLight` | `keep_light` |
| `autoRefresh` | `auto_refresh` |
| `doublePageHorizontal` | `doubleHorizontalPage` |
| `textSelectAble` | `selectText` |

用常量名会**静默失效**——不报错，只是同步了一个不存在的键。
`SyncPrefKeysTest` 专门钉住这一点。

### 3. `keep_light` 是 String

不是 Boolean/Int。`ReadBookActivity:1752` 用 `getPrefString().toInt()` 读秒数。
若按 Int 同步，回写时会抛 `ClassCastException`。

### 4. prefs 并入 config 域而非新建域

理由：都是「应用级配置」，换设备时一起需要；不新增 PROPFIND 目标；
可直接复用既有的 ETag 快路径与基线机制。

### 5. 合并语义：键级并集、本机优先

用户确认按「整体覆盖」处理。实现上保留一条安全边界：
- 云端有、本机没有的键 → **采纳**（否则新设备永远拿不到设置）
- 两边都有同一键 → **本机优先**（避免同步把用户刚改的值改回去）

## AC ↔ 验证映射

| 验收标准 | 做法 | 结果 | 原始输出 |
|---|---|---|---|
| AC-1 | 断言 `SYNCED.size == 61`、四组各 16/18/20/7、无重复 | 通过 | SyncPrefKeysTest |
| AC-1b | 断言使用存储值而非常量名（6 组反向断言） | 通过 | SyncPrefKeysTest |
| AC-2 | 断言 `SYNCED ∩ EXCLUDED_SENSITIVE` 为空 | 通过 | SyncPrefKeysTest |
| AC-3 | 断言 61 键在 `PreferKey` 中均有定义、均有读取点 | 通过 | 构建期 git grep + 规格核查 |
| AC-4 | 导出 → 清空 → 应用 → 断言值与类型一致（Boolean/Int/String） | 通过 | PrefSyncTest |
| AC-5 | 只写白名单键；远端缺失的键保本机值；幂等返回 0 | 通过 | PrefSyncTest |
| **AC-6** | **部分**：断言写入后 `prefs()` 立即可读新值 | **部分通过** | 见「未达成」 |
| AC-7 | 应用含敏感/调试/路径键的载荷，断言这些键本机值不变 | 通过 | PrefSyncTest + 引擎集成用例 |
| AC-8 | `:app:testAppDebugUnitTest` | 35 套件 / 311 用例 / 0 失败 | pref-sync-check.txt |
| AC-9 | `:app:assembleAppDebug` | BUILD SUCCESSFUL | pref-sync-check.txt |
| AC-10 | `tools/check-docs.ps1` | 退出码 0 | pref-sync-check.txt |

## Red（失败先行）

先把 `PrefSync.export` 退化为返回 `emptyMap()`、`apply` 退化为返回 `0`：

```
命令：gradlew :app:testAppDebugUnitTest --tests '*SyncPrefKeysTest' --tests '*PrefSyncTest'
结果：EXIT=1，18 tests completed, 5 failed
1. 导出应用往返后白名单键值一致且类型不变   AssertionError at PrefSyncTest.kt:65
2. 导出结果不含非白名单键                   AssertionError at PrefSyncTest.kt:104
3. 应用时非白名单键保持本机原值             AssertionError at PrefSyncTest.kt:141
4. 远端缺少的键保持本机值不被清空           AssertionError at PrefSyncTest.kt:159
5. 无法转换的脏值被跳过而不抛异常           AssertionError at PrefSyncTest.kt:190
```

**诚实说明**：`SyncPrefKeysTest` 的 11 个用例在 Red 阶段**全部通过**，因为白名单是数据常量，
与 `PrefSync` 的行为无关。它不构成 TDD 的 Red 证据，作用是防止白名单被后续改动破坏。

## Green（通过）

```
命令：gradlew :app:testAppDebugUnitTest :app:assembleAppDebug --console=plain
结果：BUILD SUCCESSFUL in 39s / EXIT=0
测试：套件 35 / 用例 311 / 失败 0 / 错误 0 / 跳过 0
```

## 未达成 / 主动放弃

### AC-6 只做了部分验证

规格要求「写入后 `AppConfig` 的内存值立即生效」，其中快照类字段靠
`onSharedPreferenceChanged` 刷新。**本轮没有对这一机制做端到端断言**，原因：
`AppConfig` 是 object，其 `<clinit>` 依赖 `appCtx` 与完整 Application 初始化，
在 Robolectric 下加载成本高且容易连带失败。测试只验证了
「写入 SharedPreferences 后能立即读回新值」，没有验证「`AppConfig.clickActionTL` 同步更新」。

这是本次验证的实质缺口。理由成立但结论未被证实。

### 未做真机验证

`language` / `fontScale` 同步后需要重建界面才完全生效。实际表现
（是否出现「设置页已变但当前页还是旧语言」）未在设备上核对。

## 残余风险与后续

- **R1（高，未验证）**：`language` / `fontScale` 同步后的界面刷新时机。代码里已发
  `EventBus.RECREATE`，但实际效果未验。
- **R2（中）**：`prefs` 按键级并集处理，不做逐键三方合并。两端同时改**同一个键**时，
  后同步方会覆盖先同步方。用户已确认接受。
- **R3（低）**：`contentHash()` 因新增 `prefs` 字段变化一次，触发一次上传。
- **R4（低）**：白名单 61 键是取舍结果，可能漏掉用户在意的高频键。
- **`curBgType()` 无关**：本次未触及背景图相关代码。

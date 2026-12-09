# 阅读记录时长膨胀修复

> 状态：done · 日期：2026-12-09

## 目标

修复「阅读记录」页总阅读时间成倍膨胀的缺陷。

真机（PKT110，`io.legado.app.release` 3.26.120820）实测：

- 总阅读时间：**1234天19小时19分钟54秒**
- 「绍宋」单本：**1197天22小时31分钟9秒**（占总量的绝大部分）
- 其余书目正常（4秒、4分钟15秒、36天20小时44分钟13秒、0秒）

用户报告「昨天还是 400 多天，今天变成 1234 天」，符合指数式放大特征。

## 根因

`ReadRecord` 表主键为 `(deviceId, bookName)`，设计意图是**每台设备只记自己那一行**，展示时用
`sum(readTime) group by bookName` 汇总。该设计本身正确。

缺陷在 `ReadBook.resetData()` 的取值口径（`app/src/main/java/io/legado/app/model/ReadBook.kt:105`）：

```kotlin
readRecord.deviceId = AppConst.androidId
readRecord.bookName = book.name
readRecord.readTime = appDb.readRecordDao.getReadTime(book.name) ?: 0   // ← sum 了所有设备
```

`getReadTime(bookName)` 的 SQL 是 `select sum(readTime) from readRecord where bookName = :bookName`，
即**跨设备求和**。随后 `upReadTime()`（同文件 :306）在该基数上累加本次阅读时长，并以
`OnConflictStrategy.REPLACE` 写回**本机那一行**。

于是形成自激放大回路：

| 步骤 | 本机行 readTime 的变化 |
|---|---|
| 打开书 | ← 全设备之和 + 本次阅读时长 |
| 同步 | `ReadRecordMerge.pick` 取较大值，膨胀值传播到对端 |
| 对端打开同一本书 | ← 两端之和（≈ 翻倍），再继续累加 |

每经历一轮「打开 + 同步」时长近似翻倍，与「400 多天 → 1234 天」的观测一致。

**反证**：`ReadRecordDao` 中已存在语义正确的重载
`getReadTime(androidId: String, bookName: String)`（`app/src/main/java/io/legado/app/data/dao/ReadRecordDao.kt:38`），
其 SQL 为 `where deviceId = :androidId and bookName = :bookName`，但**全仓库零调用点**——
本该用它，实际用了求和版本。

**引入来源**：提交 `21d49978f`（fix(readrecord): 修复 deviceId 从未赋值，阅读时长改为按设备合并）
在补上 `readRecord.deviceId` 赋值的同时，未同步修正取值口径，导致「每设备一行」的存储结构
与「跨设备求和」的读取口径叠加，产生放大。

### 次要同源缺陷

`resetData()` 未重置 `readStartTime`。该字段只在 `ReadBookActivity.onResume()`（:340）赋值，
而 `resetData()` 可在阅读中途被调用（`ReadBookViewModel.changeTo()` :295 换源、`MediaButtonReceiver` :93）。
换书/换源时 `readStartTime` 若仍停留在上一本书的时间点，`upReadTime()` 会把这段间隔
计入新书的时长，造成另一路虚高。

## 范围与非目标

**范围内**

- `app/src/main/java/io/legado/app/model/ReadBook.kt`
  - `resetData()`：改读本机行；重置 `readStartTime`
- `app/src/test/java/io/legado/app/model/ReadBookReadTimeTest.kt`（新增）

**非目标**

- 不修改同步协议、同步载荷结构与 `ReadRecordMerge` 的合并语义
- 不修改数据库 schema 与迁移
- **不订正已膨胀的历史数据**（用户明确选择「只修代码，历史数据保留现状」）
- 不处理「绍宋」等单本书的存量错误数值

## 验收标准

| 编号 | 标准 |
|---|---|
| AC-1 | 库中存在「本机 100 分钟 + 对端 50 分钟」时，`resetData` 后本机行基数＝本机自身 100 分钟，而非求和 150 分钟 |
| AC-2 | `resetData` 不放大本机行 readTime（打开书这一动作不吸收其他设备时长） |
| AC-3 | `resetData` 将 `readStartTime` 重置为当前时刻，换书/换源后不会把上一本书的间隔计入新书 |
| AC-4 | 既有 `ReadRecordMergeTest` 全部通过：跨设备求和的**展示**语义保持不变（每设备一行 + 展示时求和） |

## 验收标准 ↔ 测试用例映射

| 验收标准 | 测试用例 | 位置 |
|---|---|---|
| AC-1 | `打开书时基数取本机行而非跨设备求和` | `app/src/test/java/io/legado/app/model/ReadBookReadTimeTest.kt` |
| AC-2 | `打开书不会放大本机行时长` | 同上 |
| AC-3 | `resetData 重置 readStartTime` | 同上 |
| AC-4 | 既有 10 个用例 | `app/src/test/java/io/legado/app/help/sync/ReadRecordMergeTest.kt` |

## 数据流与接口变化

**无公共契约变化**：不新增/修改公开 API、不改进程边界、不改配置格式与 DB schema。

内部行为变化：

- `ReadBook.resetData()` 读取阅读时长基数的数据源，从「全设备求和」改为「本机单行」。
- `ReadBook.resetData()` 新增对 `readStartTime` 的写入。

同步侧不受影响：`RoomLocalSyncAdapter.exportDevicePayload()` 本就只导出
`db.readRecordDao.all.filter { it.deviceId == myId }`（:72），即只上传本机行。
本次修改让本地读取口径与上传口径重新一致。

## 边界情况与失败处理

| 情形 | 处理 |
|---|---|
| 本机尚无该书任何记录（首次阅读） | `getReadTime(androidId, name)` 返回 `null`，沿用既有 `?: 0` 兜底 |
| 本机行存在但 readTime 为 0 | 正常返回 0，后续累加不受影响 |
| 仅对端有记录、本机无 | 本机基数取 0（符合「各设备记自己那一行」设计；对端时长仍通过展示层求和体现） |
| `AppConst.androidId` 取不到（返回 "null" 字符串） | 与既有行为一致，不额外处理；该值全局唯一，不会与他机碰撞 |
| `enableReadRecord` 关闭 | `upReadTime()` 已提前返回，不受影响 |

## 测试方案

- 框架：JUnit4 + Robolectric 4.14.1 + Room 内存库，沿用 `ReadRecordMergeTest` 既有设施
  （`AppDatabase.dbCallback.skipSeedData = true`、`DbProvider.override(db)`）。
- 目录约定：`app/src/test/java/io/legado/app/model/`
- 运行命令：`./gradlew.bat :app:testAppDebugUnitTest`

**测试可达性风险与应对**：`resetData()` 依赖 `ContentProcessor.get()`、`TextFile.clear()`、
`ImageProvider.clear()`、`appDb.bookChapterDao`、`book.readSimulating()` 等较重路径。
先在 Robolectric 下实测直接调用 `resetData()` 是否可行：

- 可行 ⇒ 直接对 `resetData()` 写测试，最贴近真实行为。
- 不可行 ⇒ 抽出纯函数承接「基数取值口径」判定（如
  `ReadRecordMerge.baseTimeFor(localRow: ReadRecord?, bookName: String): Long`），
  用纯 JVM 测试钉住该口径，并在证据文件中记录这一取舍。

两种路径都不改变 AC 的语义，只改变测试的接触面。

## 假设与风险

**假设**

- 真机观测到的 1234 天确由本缺陷造成（已由「绍宋」单本 1197 天 + 其余书目正常 佐证：
  单本书的异常量级只能来自同书多端反复累加）。
- `getReadTime(androidId, bookName)` 重载语义正确（其 SQL 已核对）。

**风险**

- **历史数据不修复**：修复后「绍宋」仍显示 1197 天，总时长仍约 1234 天。
  用户需手动「清除」该条或接受现状。这是用户已确认的取舍。
- **回滚方案**：本次改动仅涉及 1 个源文件、2 处赋值与 1 个新增测试文件，
  回滚方式为 `git revert` 对应提交，无数据迁移、无不可逆副作用。
- **测试接触面**：若走「抽纯函数」路径，会新增一个内部方法；该决定将在实施前明确记录。

## 变更记录

| 时间 | 变化点 | 重新确认结果 |
|---|---|---|
| 2026-12-09 | 初始规格 | 用户确认范围与 AC，档位 M |

## 决策记录（完成后追加）

- **决策日期**：2026-12-09
- **决策**：
  1. `resetData()` 的阅读时长基数改用 `ReadRecordMerge.baseTimeOf(all, androidId, bookName)`，
     只取本机那一行；不再用 `getReadTime(bookName)` 的跨设备求和。
  2. `resetData()` 追加 `readStartTime = System.currentTimeMillis()`。
  3. 新增纯函数 `ReadRecordMerge.baseTimeOf` 承接口径判定，配纯 JVM 测试；
     另保留一个 Robolectric 集成测试跑真实 `resetData()`。
- **理由**：
  - 求和只应用于**展示**（`ReadRecordShow` 的 `sum(readTime) group by bookName` 保持不变），
    不能用于**累加基数**。混用两者是本次缺陷的本质。
  - 纯函数承接口径，让「本机行 vs 求和」这条不变式能在毫秒级、无 Android 依赖的测试里钉死；
    Robolectric 集成测试则确认生产代码真的接上了这个口径（防「函数对了但没接线」）。
- **被放弃的备选**：
  - *只用 Robolectric 集成测试*：`resetData()` 依赖 `AppConst`（静态初始化读应用签名）与
    多处 Android 全局状态，脆弱且慢；且 `resetData()` 不落库，断言时机极易写成假 Green
    （本次实际踩到三次，详见证据文件）。
  - *直接把每设备多行合并成单行*：会在同步时重复计数（手机 10 + 平板 10 变 20 再写回两端）。
  - *订正历史膨胀数据*：用户明确选择保留现状，见下条。
- **未达成的 AC**：无。四条 AC 全部达成。
  - 但需明确记录一项**用户已确认的取舍**：历史膨胀数据不订正，修复后「绍宋」仍显示 1197 天、
    总时长仍约 1234 天。这不是遗漏。

## 交付记录

- 修改：`app/src/main/java/io/legado/app/model/ReadBook.kt`（`resetData` 两处）
- 修改：`app/src/main/java/io/legado/app/help/sync/ReadRecordMerge.kt`（新增 `baseTimeOf`）
- 新增：`app/src/test/java/io/legado/app/help/sync/ReadRecordMergeBaseTimeTest.kt`（8 用例，纯 JVM）
- 新增：`app/src/test/java/io/legado/app/model/ReadBookReadTimeTest.kt`（3 用例，Robolectric）
- 验证：全量 345 用例 0 失败；文档门禁 I1/I2/I3 通过
- 真机验证（PKT110，debug 3.26.120911debug）：打开「绍宋」并翻页约 20 秒后，
  本机行仅 +20.8 秒，未吸收其它设备时长（对照：修复前该行基数会被写成三设备合计 925 天）
- 证据：`docs/evidence/readrecord-time-inflation-{red,green,device}.txt` 与 `.verify.md`

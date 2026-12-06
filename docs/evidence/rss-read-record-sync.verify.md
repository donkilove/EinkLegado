# RSS 已读状态同步验证（rss-read-record-sync）

> 依据：docs/specs/rss-read-record-sync.md · 日期：2026-12-06 · 状态：AC-1~AC-10 通过
> 原始输出：[rss-read-record-sync-red.txt](rss-read-record-sync-red.txt)（Red）、[rss-read-record-sync-check.txt](rss-read-record-sync-check.txt)（Green 与核查）

## 变更摘要

| 文件 | 变更 |
|---|---|
| `RssReadSync.kt` | **新增**。合并规则 + 2000 条截断 + null/空数组语义区分 |
| `SyncDomains.kt` | `ConfigDomain` 增加 `rssReadRecords: List<RssReadRecord>?` |
| `SyncStorage.kt` | `LocalSyncAdapter` 增加 `exportRssReadRecords()` / `applyRssReadDiff()` |
| `RoomLocalSyncAdapter.kt` | 实现导出与落库（先删后插）；`exportConfig` 带上已读记录 |
| `RssReadRecordDao.kt` | **新增** `deleteByRecord()` —— 原本只能按 origin 或全删 |
| `SyncV6Engine.kt` | config 域重构为三个子项独立合并；修空载荷覆盖缺陷 |
| `RssReadSyncTest.kt` | **新增** 12 个用例 |
| `SyncV6EngineTest.kt` | 新增 3 个集成用例 |

## 关键机制：为什么同步这张表就等于同步「已读」

`RssArticle.read` **不是实体字段**：

```kotlin
// RssArticleDao.kt:16-23
select t1.link, ..., ifNull(t2.read, 0) as read
from rssArticles as t1 left join rssReadRecords as t2
on t1.link = t2.record where t1.origin = :origin and t1.sort = :sort
```

点开文章 → `insertRecord(RssReadRecord)` → 列表 Flow 重发射 → JOIN 命中 → 变灰。
所以两台的 `rssReadRecords` 一致，已读状态就一致，**无需改任何 UI 或查询**。

## 过程中发现并修复的两个真实缺陷

### 1. 既有代码的本机空载荷覆盖云端（重要）

修改前：

```kotlin
if (remoteToken == lastRemoteToken && baseHash != null && localHash != baseHash) {
    putDomain(storage, snap, domain, localData)   // 无条件上传
    return DomainSyncOutcome(uploaded = 1)
}
```

新设备首次同步时，本机数据全空但 `localHash != baseHash` 成立，于是**把自己的空载荷
上传，覆盖云端**。加了 RSS 已读之后这个缺陷立刻暴露：新设备的已读记录被清零。

修复：上传前判断 `hasAnyData`（`readConfigJson` / `prefs` / `rssReadRecords` 任一非空），
本机全空则落到合并逻辑从云端拉取。

**注意**：这是既有缺陷，不是本次引入的，但本次改动把它暴露了出来。

### 2. `RssReadRecordDao` 无法按主键删除

原本只有 `deleteRecordsByOrigin` 与 `deleteAllRecord`，无法表达「删除某一条已读记录」。
新增 `deleteByRecord(record)`。

另外 `insertRecord` 用 `OnConflictStrategy.IGNORE`，已存在的记录不会被更新，
因此落库采用**先删后插**，否则 `readTime` / `title` 的更新会丢失。

## AC ↔ 验证映射

| 验收标准 | 做法 | 结果 | 原始输出 |
|---|---|---|---|
| AC-1 | `ConfigDomain.rssReadRecords` 全字段列表 | 通过 | 代码 + check.txt |
| AC-2 | 测试：A 读 3 篇同步 → B 拿到 3 条 | 通过 | RssReadSyncTest + 引擎集成 |
| AC-3 | 测试：删除传播、云端清空后本机清空 | 通过 | RssReadSyncTest + 引擎集成 |
| AC-4 | 测试：双端各读不同文章合并后全部保留 | 通过 | RssReadSyncTest |
| AC-5 | 测试：2500 条截断到 2000，按 readTime 取最近 | 通过 | RssReadSyncTest |
| AC-6 | 测试：同 record 按 readTime 新者胜 | 通过 | RssReadSyncTest |
| AC-7 | 测试：remote=null 时跳过合并；与空数组区分 | 通过 | RssReadSyncTest + 引擎集成 |
| AC-8 | `:app:testAppDebugUnitTest` | 36 套件 / 326 用例 / 0 失败 | rss-read-record-sync-check.txt |
| AC-9 | `:app:assembleAppDebug` | BUILD SUCCESSFUL | 同上 |
| AC-10 | `tools/check-docs.ps1` | 退出码 0 | 同上 |

## Red（失败先行）

把 `RssReadSync.merge` 退化为返回空合并、`limitForUpload` 退化为恒等：

```
命令：gradlew :app:testAppDebugUnitTest --tests '*RssReadSyncTest'
结果：EXIT=1，12 tests completed, 9 failed
AC-2 新设备拿到已读状态            AssertionError at RssReadSyncTest.kt:50
AC-4 双端各读不同文章合并后全部保留 AssertionError at RssReadSyncTest.kt:66
AC-3 删除传播到对端                AssertionError at RssReadSyncTest.kt:89
AC-3 云端清空后本机也清空          AssertionError
AC-6 同record按readTime新者为准    AssertionError at RssReadSyncTest.kt:147
远端readTime更新时采纳远端         AssertionError
AC-5 超过上限时按readTime取最近    AssertionError at RssReadSyncTest.kt:171
readTime 为 null 的记录排在最后    AssertionError
空 record 的条目被跳过             AssertionError
```

**诚实说明**：通过的 3 个用例（AC-7 跳过合并、旧载荷区分、AC-5 未超上限原样返回）
在退化实现下恰好也成立，不构成 Red 证据，作用是钉住边界。

## Green（通过）

```
命令：gradlew :app:testAppDebugUnitTest :app:assembleAppDebug --console=plain
结果：BUILD SUCCESSFUL in 27s / EXIT=0
测试：套件 36 / 用例 326 / 失败 0 / 错误 0 / 跳过 0
```

## 未达成 / 主动放弃

无 AC 未达成。

## 残余风险与后续

- **真实 Room 落库路径未被测试覆盖**。引擎级集成测试用的是 `FakeLocalDevice` 测试桩，
  `RoomLocalSyncAdapter.applyRssReadDiff` 里「先删后插 + `deleteByRecord`」这条真实
  SQLite 路径没有 Robolectric 用例。**这是本次最大的验证缺口** —— 逻辑正确，
  但落库实现只经过编译检查。
- **未做真机验证**：RSS 列表已读变灰的实际显示效果未核对。
- **R1 体积**：2000 条约 400 KB，会增大 config 域每次变更的传输量（未变更时 ETag 快路径仍 0 流量）。
- **R2**：RSS 源改版导致文章链接变化时，已读状态会失效。RSS 场景固有问题，非本次引入。
- **R3**：若云端文件被截断成 `{"rssReadRecords":[]}` 这种半损坏形态，本机历史会被清空。
- **`keepWhenRemoteEmpty = false` 的连带影响**：本次只对 RSS 已读关闭空列表保护，
  其它类目（书源/分组/RSS 源）的保护不变。

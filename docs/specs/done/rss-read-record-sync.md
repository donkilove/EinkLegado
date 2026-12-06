# RSS 已读状态同步（rss-read-record-sync）

> 状态：done · 日期：2026-12-06

## 目标

RSS 源与收藏已随 v6 同步，但「哪些文章读过了」没同步。多设备场景下，
在手机上读过的文章，墨水屏上仍显示为未读（列表不变灰），是功能上的半成品。

- G1：**已读状态跨设备一致**：任一设备读过某篇文章，其它设备列表同步变灰。
- G2：**并入现有同步链路**：不新增同步域、不增加 PROPFIND 请求数。
- G3：**体积可控**：已读记录表无自动清理机制，需限制参与同步的条数。
- G4：**不破坏阅读历史**：全字段同步，其它设备的历史列表也能完整显示。
- G5：**不加开关**：RSS 已读属阅读进度，与阅读进度一样默认同步。

## 背景

### `read` 标记的真实来源（2026-12-06 实测）

`RssArticle.read` **不是实体字段**，而是由 SQL JOIN 实时带出：

```kotlin
// app/src/main/java/io/legado/app/data/dao/RssArticleDao.kt:16-23
@Query(
    """select t1.link, t1.sort, ..., ifNull(t2.read, 0) as read
       from rssArticles as t1 left join rssReadRecords as t2
       on t1.link = t2.record where t1.origin = :origin and t1.sort = :sort
       order by `order` desc"""
)
fun flowByOriginSort(origin: String, sort: String): Flow<List<RssArticle>>
```

因此「标记已读」的实际动作是：
点开文章 → `RssReadRecordDao.insertRecord(RssReadRecord)` → Flow 重新发射 → JOIN 命中 → 列表显示灰色。

写入点仅两处：
- `ReadRss.kt:45` — 从文章列表点开
- `RssJsExtensions.kt:205` — JS 里主动标记

### `RssReadRecord` 的双重身份

| 角色 | 使用方 |
|---|---|
| **已读标记** | `RssArticleDao.flowByOriginSort` 的 JOIN 右表 |
| **RSS 阅读历史** | `ReadRecordDialog` → `RssSortViewModel.getRecords()` |

`RssReadRecord` 主键是 **`record`（文章链接）**，与 `sort` 无关——同一链接在多个分类下
只能有一条已读记录。

`read: Boolean = true` 恒为 `true`（`insertRecord` 从不写 `false`），`@Insert(onConflict = IGNORE)`
意味着重复点开同一文章不会更新 `readTime`。

### 体积风险

`RssReadRecord` **没有任何自动清理机制**：

```
git grep "rssReadRecord" -- App.kt   → 空（启动时不清理）
删除仅靠用户手动：ReadRecordDialog 的「清空历史」→ deleteAllRecord()
```

长期使用会无界增长。若全量同步，`config.json` 体积会随使用时间持续膨胀。

## 范围与非目标

### 范围内

1. **新增 `RssReadDomain` 同步模型**（全字段），并入 `config.json` 的 `rssReadRecords` 字段。
2. **`LocalSyncAdapter` 增加 `exportRssReadRecords()` / `applyRssReadDiff()`**。
3. **`RoomLocalSyncAdapter` 实现**：从 `rssReadRecordDao` 导出、按逻辑键落库。
4. **`SyncV6Engine` 在 config 域内对 `rssReadRecords` 做条目级三方合并**（复用 `ThreeWayMerge`）。
5. **条数上限**：只同步最近 `MAX_SYNC_RECORDS = 2000` 条（按 `readTime` 倒序）。
6. **测试**：三方合并正确性、条数截断、主键冲突、往返。

### 非目标

- **不新增同步域**：并入 `config.json`，PROPFIND 请求数保持 2 次不变。
- **不新增用户开关**：与偏好同步一致，白名单式固定行为。
- **不改 `RssReadRecord` 表结构与主键**。
- **不实现「标为未读」**：`read` 字段当前恒 true，本次不引入 false 语义。
- **不自动清理本机已有记录**：条数上限只作用于**同步载荷**，不删本机数据。
- 不改 `RssArticleDao` 的 JOIN 逻辑。

## 验收标准

- **AC-1**：`config.json` 新增 `rssReadRecords` 字段，内容为 `RssReadRecord` 全字段列表。
- **AC-2**：设备 A 读过 3 篇文章并同步，设备 B 同步后这 3 篇在 B 的列表里 `read = true`。
- **AC-3**：设备 A 删除阅读历史后同步，设备 B 对应记录也被删除（传播删除）。
- **AC-4**：两台设备各读不同的文章，同步后两边都能看到对方的已读状态（条目级并集）。
- **AC-5**：导出记录数上限为 2000；超过时按 `readTime` 取最近的 2000 条。
- **AC-6**：同一 `record` 在两端存在时，以 `readTime` 较新者为准，不产生重复行
  （主键 `record` 唯一）。
- **AC-7**：`config.json` 中不含 `rssReadRecords`（旧载荷）时，**不清空本机**记录。
- **AC-8**：全量单元测试通过（现有 311 用例 0 失败 + 新增用例）。
- **AC-9**：`./gradlew.bat :app:assembleAppDebug` 成功。
- **AC-10**：`pwsh -NoProfile -File tools/check-docs.ps1` 退出码 0。

## 验收标准 ↔ 测试用例映射

| 验收标准 | 测试用例 | 位置 |
|---|---|---|
| AC-2、AC-4 | `RssReadSyncTest.新设备拿到已读状态` / `双端各读不同文章合并后全部保留` | `app/src/test/java/io/legado/app/help/sync/` |
| AC-3 | `RssReadSyncTest.删除传播到对端` | 同上 |
| AC-5 | `RssReadSyncTest.超过2000条时按readTime取最近` | 同上 |
| AC-6 | `RssReadSyncTest.同record按readTime新者为准` | 同上 |
| AC-7 | `RssReadSyncTest.远端无该字段时不清空本机` | 同上 |
| AC-8 | `:app:testAppDebugUnitTest` | `docs/evidence/rss-read-record-sync-check.txt` |
| AC-9 | `:app:assembleAppDebug` | 同上 |
| AC-10 | `tools/check-docs.ps1` | 同上 |

## 数据流与接口变化

### 云端载荷（并入 config.json）

```jsonc
{
  "version": 6,
  "readConfigJson": "...",
  "prefs": { ... },
  "rssReadRecords": [           // 新增
    {
      "record": "https://example.com/a1",
      "title": "标题",
      "readTime": 1733500000000,
      "read": true,
      "origin": "https://rss.example.com",
      "sort": "分类",
      "image": "https://...",
      "type": 0,
      "durPos": 0,
      "pubDate": "2026-12-06"
    }
  ]
}
```

### 接口变化

```kotlin
// LocalSyncAdapter 新增
fun exportRssReadRecords(): List<RssReadRecord>
fun applyRssReadDiff(result: ThreeWayResult<RssReadRecord>): Int
```

### 合并逻辑

复用 `ThreeWayMerge.merge`：
- `key = { it.record }`（主键即逻辑键）
- `canonical = { GSON.toJson(it) }`（全字段比较）
- `conflictResolver = { l, r -> if ((r.readTime ?: 0) > (l.readTime ?: 0)) r else l }`
- `keepWhenRemoteEmpty = false`

**关键区别：区分「字段缺失」与「字段为空数组」**

`keepWhenRemoteEmpty = false` 让「清空历史」能够传播（AC-3），但必须同时保住
「旧载荷无此字段时不清空本机」（AC-7）。二者的区分点是**字段是否为 null**，
而不是列表是否为空：

| 云端载荷 | `rssReadRecords` 值 | 行为 |
|---|---|---|
| 旧版载荷，从未同步过 RSS | `null`（字段缺失） | **跳过合并**，保持本机，不上传 |
| 明确同步过，但用户清空了历史 | `[]`（空数组） | **采纳空列表**，清空本机（删除传播） |
| 正常载荷 | `[...]` | 正常三方合并 |

实现上由 `SyncV6Engine` 在调用合并前判断 `remoteData.rssReadRecords == null` 即提前返回，
从而与 `keepWhenRemoteEmpty` 的语义解耦。

## 边界情况与失败处理

| 边界 | 处理 |
|---|---|
| 旧载荷无 `rssReadRecords` 字段（null） | 跳过合并，不清空本机，也不上传（AC-7） |
| 云端为空数组 `[]` | **采纳空列表**，清空本机（AC-3 删除传播） |
| `record` 为空串 | 跳过该条（无效主键），不写入 |
| 超过 2000 条 | 按 `readTime` 倒序截断；**只影响上传**，本机记录不删 |
| 两端同一 `record` 的 `readTime` 相同 | 保留本机值（避免无意义写入） |
| `readTime` 为 null | 视为 0，排在最后 |
| config.json 体积估算 | 2000 条 × 约 200 字节 ≈ 400 KB（不含标题长的极端情况） |

### 回滚方案

纯代码改动，无数据库 schema 变更。`git revert` 即可；云端多余字段被旧版 GSON 忽略。

## 测试方案

- 纯 JVM（`ThreeWayMerge` 部分）+ Robolectric（真实 Room 落库）。
- 运行：`.\gradlew.bat :app:testAppDebugUnitTest --console=plain`
- 构建：`.\gradlew.bat :app:assembleAppDebug`
- 门禁：`pwsh -NoProfile -File tools/check-docs.ps1`

**TDD 说明**：本次引入可测逻辑（三方合并、条数截断、主键冲突），必须 TDD，
先写失败测试并保留 Red 证据。

## 假设与风险

### 假设

- A1：`RssReadRecord.record`（文章链接）在跨设备间稳定——同一条 RSS 文章链接相同。
- A2：用户 RSS 已读记录量通常远小于 2000 条。

### 风险

- **R1（中）`config.json` 体积增大**：2000 条约占 400 KB。相比 `sources.json` 仍小，
  但会让每次 config 域变更的传输量变大。缓解：条数上限；未变更时 ETag 快路径 0 流量。
- **R2（中）文章链接不稳定导致匹配不上**：若 RSS 源改版导致链接变化，已读状态失效。
  这是 RSS 场景固有问题，非本次引入。
- **R3（已解决）清空传播与空列表保护**：原设计用 `keepWhenRemoteEmpty = true` 会让
  「清空历史」无法传播，与 AC-3 冲突。**已改为 `false`**，并通过区分
  「字段为 null」与「字段为空数组」来同时满足 AC-3 与 AC-7。
  残余风险：若云端文件被截断成 `{"rssReadRecords":[]}` 这种半损坏形态，本机历史会被清空。
  属低概率（需要文件内容恰好合法但语义错误）。
- **R4（低）全字段同步含 `title`/`image`**：极端长标题会放大体积。

## 变更记录

| 时间 | 变化点 | 重新确认结果 |
|---|---|---|
| 2026-12-06 | 初稿 | 用户确认：全字段同步、限制 2000 条、不加同步开关 |

## 决策记录

- 决策日期：2026-12-06
- 决策：把 `rssReadRecords` 全字段并入 `config.json`，复用 `ThreeWayMerge` 做条目级合并；
  上限 2000 条（按 `readTime` 倒序，只影响上传）；不加用户开关，默认同步。
- 理由：`RssArticle.read` 不是实体字段而是 JOIN 带出的，因此同步这张表即等价于同步已读状态，
  无需改任何 UI 或查询。RSS 源与收藏已同步而唯独已读没同步，是功能上的半成品。
- 关键技术点：**必须区分 `null` 与 `emptyList()`**。`null` = 旧版载荷从未同步过该字段，
  须跳过合并（否则清空本机历史）；`[]` = 用户主动清空，须传播删除。
  故 `keepWhenRemoteEmpty = false`，靠字段是否为 null 来区分两种情形。
- 被放弃的备选：
  - 新建 `rss.json` 独立域——多一次 PROPFIND，坚果云请求数从 2 升到 3；
  - 开启空列表保护——「清空历史」将永远传播不到对端，与 AC-3 冲突；
  - 只同步精简字段（record/read/readTime/origin）——其它设备的历史列表会缺标题与图片。
- 未达成的 AC：无。
- **过程中发现并修复的既有缺陷（重要）**：`syncConfigDomain` 的原实现在
  `remoteToken == lastRemoteToken && localHash != baseHash` 时**无条件上传本机载荷**。
  新设备首次同步时本机数据全空但 hash 不同，会把自己的空载荷覆盖云端。
  加 RSS 已读后该缺陷立刻暴露（新设备已读记录被清零）。已加 `hasAnyData` 判断修正。
  这是既有缺陷，非本次引入，但由本次改动暴露。
- 附带修复：`RssReadRecordDao` 原本只有「按 origin 删」与「全删」，
  无法表达删除单条已读记录，新增 `deleteByRecord(record)`。
  落库采用先删后插，绕过 `insertRecord` 的 `OnConflictStrategy.IGNORE`。
- 遗留缺口：真实 Room 落库路径（`applyRssReadDiff` 的先删后插 + `deleteByRecord`）
  只有编译检查，没有 Robolectric 用例覆盖；引擎集成测试用的是内存测试桩。
  未做真机验证。
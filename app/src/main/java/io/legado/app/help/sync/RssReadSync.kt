package io.legado.app.help.sync

import io.legado.app.data.entities.RssReadRecord
import io.legado.app.utils.GSON

/**
 * RSS 已读记录的同步规则。
 *
 * ## 为什么同步这张表就等于同步「已读」
 *
 * `RssArticle.read` **不是**实体字段，而是 `RssArticleDao.flowByOriginSort` 用
 * `left join rssReadRecords on t1.link = t2.record` 实时带出的。也就是说：
 *
 * - 点开文章 → `insertRecord(RssReadRecord)` → 列表 Flow 重发射 → JOIN 命中 → 显示灰色；
 * - 只要两台的 `rssReadRecords` 一致，两边看到的已读状态就一致。
 *
 * 因此本类只负责这张表的合并与截断，不触碰 UI 与查询。
 *
 * ## 与普通三方合并的两个差异
 *
 * **1. 冲突按 `readTime` 新者胜。** 同一篇文章可能在多台设备上被点开，
 * `record`（文章链接）是主键，必须选出唯一一条。
 *
 * **2. 必须区分「字段缺失」与「字段为空数组」。** 这是本类最容易出错的地方：
 *
 * | 云端值 | 含义 | 行为 |
 * |---|---|---|
 * | `null` | 旧版载荷，从未同步过已读 | 跳过合并，**不清空**本机 |
 * | `[]` | 用户主动清空了历史 | 采纳空列表，**清空**本机（删除传播） |
 *
 * 若笼统地开启「空列表保护」，用户清空历史就永远传播不到对端；
 * 若不加保护，旧载荷里缺字段又会被误当成「云端全空」而清掉本机历史。
 * 二者只能靠 null 与 emptyList 的区分同时满足。
 */
object RssReadSync {

    /**
     * 参与同步的最大记录条数。
     *
     * `rssReadRecords` 没有任何自动清理机制（仅用户手动「清空历史」），
     * 长期使用会无界增长。全量同步会让 `config.json` 随使用时间持续膨胀，
     * 故按 `readTime` 只取最近的这一批。
     *
     * 注意：本限制**只作用于上传载荷**，不删除本机任何记录。
     */
    const val MAX_SYNC_RECORDS = 2000

    /**
     * 合并本机、云端与基线的已读记录。
     *
     * @param base 上次同步一致时的基线（`null` 表示首次同步）
     * @param local 本机当前记录
     * @param remote 云端记录（`null` 表示载荷里没有该字段，需要**跳过合并**）
     */
    fun merge(
        base: List<RssReadRecord>?,
        local: List<RssReadRecord>,
        remote: List<RssReadRecord>?
    ): ThreeWayResult<RssReadRecord> {
        // 字段缺失：旧版载荷，不能当成「云端清空」，否则会清掉本机历史
        if (remote == null) {
            return ThreeWayResult(
                merged = local,
                toDeleteLocal = emptyList(),
                toUpsertLocal = emptyList(),
                changedLocal = false,
                changedRemote = false
            )
        }

        val validLocal = local.filter { it.record.isNotBlank() }
        val validRemote = remote.filter { it.record.isNotBlank() }
        val validBase = base?.filter { it.record.isNotBlank() }

        return ThreeWayMerge.merge(
            base = validBase,
            local = validLocal,
            remote = validRemote,
            // 空数组要能传播删除，故不启用重资产空列表保护
            keepWhenRemoteEmpty = false,
            key = { it.record },
            canonical = { GSON.toJson(it) },
            conflictResolver = { l, r ->
                val lTime = l.readTime ?: 0L
                val rTime = r.readTime ?: 0L
                if (rTime > lTime) r else l
            }
        )
    }

    /**
     * 按 `readTime` 倒序取最近 [MAX_SYNC_RECORDS] 条，用于构造上传载荷。
     *
     * `readTime` 为 null 的记录视为 0，排在最末，因此极可能被挤出。
     */
    fun limitForUpload(records: List<RssReadRecord>): List<RssReadRecord> {
        if (records.size <= MAX_SYNC_RECORDS) return records
        return records
            .sortedByDescending { it.readTime ?: 0L }
            .take(MAX_SYNC_RECORDS)
    }
}

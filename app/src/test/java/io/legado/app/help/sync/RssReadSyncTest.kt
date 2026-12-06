package io.legado.app.help.sync

import io.legado.app.data.entities.RssReadRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * RSS 已读记录的合并规则测试。
 *
 * 背景：`RssArticle.read` 不是实体字段，而是 `RssArticleDao.flowByOriginSort` 用
 * `left join rssReadRecords on link = record` 实时带出来的。因此「已读状态同步」
 * 等价于「同步 rssReadRecords 表」。
 *
 * 本测试用纯 JVM（不启动 Android），因为合并规则本身与平台无关。
 */
class RssReadSyncTest {

    private fun rec(
        link: String,
        time: Long? = 1000L,
        title: String? = null,
        origin: String = "https://rss.example.com"
    ) = RssReadRecord(
        record = link,
        title = title ?: link.substringAfterLast('/'),
        readTime = time,
        read = true,
        origin = origin
    )

    /** 与生产代码保持一致的合并调用（测试先行，此处先描述期望的 API） */
    private fun merge(
        base: List<RssReadRecord>?,
        local: List<RssReadRecord>,
        remote: List<RssReadRecord>?
    ): ThreeWayResult<RssReadRecord> = RssReadSync.merge(base, local, remote)

    // ------------------------------------------------------------------
    // AC-2 / AC-4：已读状态传播与并集
    // ------------------------------------------------------------------

    @Test
    fun `AC-2 新设备拿到已读状态`() {
        val phone = listOf(rec("https://a.com/1"), rec("https://a.com/2"), rec("https://a.com/3"))
        val result = merge(base = null, local = emptyList(), remote = phone)

        assertEquals("应全部写入本机", 3, result.toUpsertLocal.size)
        assertTrue("本机应有变更", result.changedLocal)
        assertFalse("云端无需变更", result.changedRemote)
        assertEquals(
            "合并结果应含三条",
            setOf("https://a.com/1", "https://a.com/2", "https://a.com/3"),
            result.merged.map { it.record }.toSet()
        )
    }

    @Test
    fun `AC-4 双端各读不同文章合并后全部保留`() {
        val phone = listOf(rec("https://a.com/1"))
        val eink = listOf(rec("https://a.com/2"))
        val result = merge(base = emptyList(), local = eink, remote = phone)

        assertEquals(
            "并集应保留两边的记录",
            setOf("https://a.com/1", "https://a.com/2"),
            result.merged.map { it.record }.toSet()
        )
        assertEquals("本机需补一条", 1, result.toUpsertLocal.size)
        assertTrue("云端需补一条", result.changedRemote)
    }

    // ------------------------------------------------------------------
    // AC-3：删除传播
    // ------------------------------------------------------------------

    @Test
    fun `AC-3 删除传播到对端`() {
        val base = listOf(rec("https://a.com/1"), rec("https://a.com/2"))
        // 本机（设备 A）删了第 2 条
        val local = listOf(rec("https://a.com/1"))
        // 云端仍是两条
        val remote = listOf(rec("https://a.com/1"), rec("https://a.com/2"))

        val result = merge(base = base, local = local, remote = remote)

        assertEquals("合并后应只剩 1 条", 1, result.merged.size)
        assertEquals("https://a.com/1", result.merged.first().record)
        assertTrue("云端应被更新（删除第 2 条）", result.changedRemote)
    }

    @Test
    fun `AC-3 云端清空后本机也清空`() {
        val base = listOf(rec("https://a.com/1"), rec("https://a.com/2"))
        val local = listOf(rec("https://a.com/1"), rec("https://a.com/2"))
        // 设备 A 清空了历史并同步，云端变成空数组
        val remote = emptyList<RssReadRecord>()

        val result = merge(base = base, local = local, remote = remote)

        assertTrue("合并后应为空", result.merged.isEmpty())
        assertEquals("本机应删除两条", 2, result.toDeleteLocal.size)
        assertTrue("本机有变更", result.changedLocal)
    }

    // ------------------------------------------------------------------
    // AC-7：远端字段缺失（null）时不清空本机
    // ------------------------------------------------------------------

    @Test
    fun `AC-7 远端无该字段时跳过合并不清空本机`() {
        val local = listOf(rec("https://a.com/1"), rec("https://a.com/2"))
        val result = merge(base = null, local = local, remote = null)

        assertEquals("本机记录应原样保留", 2, result.merged.size)
        assertTrue("本机不应有删除", result.toDeleteLocal.isEmpty())
        assertFalse("本机无需变更", result.changedLocal)
    }

    @Test
    fun `旧载荷字段缺失与用户清空要区分`() {
        val local = listOf(rec("https://a.com/1"))

        // 字段缺失 → 保留本机
        val missing = merge(base = null, local = local, remote = null)
        assertEquals("null 应保留本机", 1, missing.merged.size)

        // 空数组 → 采纳（删除传播）
        val emptied = merge(base = local, local = local, remote = emptyList())
        assertTrue("空数组应清空本机", emptied.merged.isEmpty())
    }

    // ------------------------------------------------------------------
    // AC-6：同一 record 冲突按 readTime 新者胜
    // ------------------------------------------------------------------

    @Test
    fun `AC-6 同record按readTime新者为准`() {
        val base = listOf(rec("https://a.com/1", time = 1000L))
        val local = listOf(rec("https://a.com/1", time = 3000L, title = "本机新"))
        val remote = listOf(rec("https://a.com/1", time = 2000L, title = "云端旧"))

        val result = merge(base = base, local = local, remote = remote)

        assertEquals("应只有一条", 1, result.merged.size)
        assertEquals("本机时间更新，应胜出", "本机新", result.merged.first().title)
    }

    @Test
    fun `远端readTime更新时采纳远端`() {
        val base = listOf(rec("https://a.com/1", time = 1000L))
        val local = listOf(rec("https://a.com/1", time = 1500L, title = "本机旧"))
        val remote = listOf(rec("https://a.com/1", time = 5000L, title = "云端新"))

        val result = merge(base = base, local = local, remote = remote)

        assertEquals("云端时间更新，应胜出", "云端新", result.merged.first().title)
    }

    // ------------------------------------------------------------------
    // AC-5：条数上限
    // ------------------------------------------------------------------

    @Test
    fun `AC-5 超过上限时按readTime取最近`() {
        val many = (1..2500).map { rec("https://a.com/$it", time = it.toLong()) }
        val limited = RssReadSync.limitForUpload(many)

        assertEquals("应截断到上限", RssReadSync.MAX_SYNC_RECORDS, limited.size)
        assertTrue(
            "应保留 readTime 最大的那些",
            limited.mapNotNull { it.readTime }.min() > 500L
        )
        assertTrue(
            "最新的那条必须保留",
            limited.any { it.record == "https://a.com/2500" }
        )
    }

    @Test
    fun `AC-5 未超上限时原样返回`() {
        val few = (1..10).map { rec("https://a.com/$it", time = it.toLong()) }
        assertEquals(10, RssReadSync.limitForUpload(few).size)
    }

    @Test
    fun `readTime 为 null 的记录排在最后且可能被截断`() {
        val records = (1..RssReadSync.MAX_SYNC_RECORDS).map {
            rec("https://a.com/$it", time = it.toLong())
        } + rec("https://a.com/no-time", time = null)

        val limited = RssReadSync.limitForUpload(records)

        assertEquals(RssReadSync.MAX_SYNC_RECORDS, limited.size)
        assertFalse(
            "无时间戳的记录应被挤出",
            limited.any { it.record == "https://a.com/no-time" }
        )
    }

    // ------------------------------------------------------------------
    // 健壮性
    // ------------------------------------------------------------------

    @Test
    fun `空 record 的条目被跳过`() {
        val dirty = listOf(rec(""), rec("https://a.com/1"))
        val result = merge(base = null, local = emptyList(), remote = dirty)

        assertFalse("空 record 不应写入", result.merged.any { it.record.isEmpty() })
        assertEquals(1, result.merged.size)
    }
}

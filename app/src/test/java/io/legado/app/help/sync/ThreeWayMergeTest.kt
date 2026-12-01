package io.legado.app.help.sync

import io.legado.app.data.entities.BookGroup
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.ReplaceRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AC-4：通用条目级三方合并（新增 / 修改 / 删除 / 双端并发 / 首次并集 / 空保护 / 剥离自增主键）。
 */
class ThreeWayMergeTest {

    @Test
    fun `双端同时新增不同书源合并后全部保留`() {
        val s0 = BookSource(bookSourceUrl = "https://s0", bookSourceName = "S0")
        val sA = BookSource(bookSourceUrl = "https://sa", bookSourceName = "SA")
        val sB = BookSource(bookSourceUrl = "https://sb", bookSourceName = "SB")

        val res = ThreeWayMerge.merge(
            base = listOf(s0),
            local = listOf(s0, sA),
            remote = listOf(s0, sB),
            keepWhenRemoteEmpty = true,
            key = { it.bookSourceUrl },
            canonical = { SyncDomainCanon.canonicalJson(it) }
        )

        assertEquals(setOf("https://s0", "https://sa", "https://sb"), res.merged.map { it.bookSourceUrl }.toSet())
        assertEquals(listOf("https://sb"), res.toUpsertLocal.map { it.bookSourceUrl })
        assertTrue(res.toDeleteLocal.isEmpty())
        assertTrue(res.changedLocal)
        assertTrue(res.changedRemote)
    }

    @Test
    fun `远端修改书源内容或重命名分组能精准识别并更新本地`() {
        val gBase = BookGroup(groupId = 1, groupName = "旧名")
        val gRemote = BookGroup(groupId = 1, groupName = "新名")

        val res = ThreeWayMerge.merge(
            base = listOf(gBase),
            local = listOf(gBase),
            remote = listOf(gRemote),
            keepWhenRemoteEmpty = true,
            key = { it.groupId.toString() },
            canonical = { SyncDomainCanon.canonicalJson(it) }
        )

        assertTrue(res.changedLocal)
        assertFalse(res.changedRemote)
        assertEquals(1, res.toUpsertLocal.size)
        assertEquals("新名", res.toUpsertLocal.first().groupName)
    }

    @Test
    fun `远端开关替换规则或改排序能跨设备传播且忽略本机自增 id`() {
        val baseRule = ReplaceRule(id = 10, name = "去广告", pattern = "ad", replacement = "", isEnabled = true, order = 1)
        val localRule = baseRule.copy(id = 99) // 不同本机自增 id，但内容与 base 一致
        val remoteRule = baseRule.copy(id = 42, isEnabled = false, order = 5)

        val res = ThreeWayMerge.merge(
            base = listOf(baseRule),
            local = listOf(localRule),
            remote = listOf(remoteRule),
            key = { SyncKeys.replaceRuleKey(it) },
            canonical = { SyncDomainCanon.canonicalReplaceRule(it) }
        )

        assertTrue(res.changedLocal)
        assertFalse(res.changedRemote)
        assertEquals(1, res.toUpsertLocal.size)
        assertFalse(res.toUpsertLocal.first().isEnabled)
        assertEquals(5, res.toUpsertLocal.first().order)
    }

    @Test
    fun `远端删除条目本地未改时传播删除`() {
        val s1 = BookSource(bookSourceUrl = "https://s1", bookSourceName = "S1")
        val s2 = BookSource(bookSourceUrl = "https://s2", bookSourceName = "S2")

        val res = ThreeWayMerge.merge(
            base = listOf(s1, s2),
            local = listOf(s1, s2),
            remote = listOf(s1),
            keepWhenRemoteEmpty = true,
            key = { it.bookSourceUrl },
            canonical = { SyncDomainCanon.canonicalJson(it) }
        )

        assertEquals(listOf("https://s2"), res.toDeleteLocal.map { it.bookSourceUrl })
        assertEquals(listOf("https://s1"), res.merged.map { it.bookSourceUrl })
        assertFalse(res.changedRemote)
    }

    @Test
    fun `一端删除一端修改同一条目时优先保留修改防止静默丢数据`() {
        val base = BookSource(bookSourceUrl = "https://s1", bookSourceName = "原名")
        val remoteEdited = BookSource(bookSourceUrl = "https://s1", bookSourceName = "已修复")

        val res = ThreeWayMerge.merge(
            base = listOf(base),
            local = emptyList(), // 本地删了
            remote = listOf(remoteEdited), // 远端改了
            key = { it.bookSourceUrl },
            canonical = { SyncDomainCanon.canonicalJson(it) }
        )

        assertEquals(1, res.merged.size)
        assertEquals("已修复", res.merged.first().bookSourceName)
        assertEquals(1, res.toUpsertLocal.size)
    }

    @Test
    fun `首次绑定无基线时做安全并集且保留两边各自数据`() {
        val localOnly = BookSource(bookSourceUrl = "https://local", bookSourceName = "本地独有")
        val remoteOnly = BookSource(bookSourceUrl = "https://remote", bookSourceName = "云端独有")

        val res = ThreeWayMerge.merge(
            base = null,
            local = listOf(localOnly),
            remote = listOf(remoteOnly),
            keepWhenRemoteEmpty = true,
            key = { it.bookSourceUrl },
            canonical = { SyncDomainCanon.canonicalJson(it) }
        )

        assertEquals(setOf("https://local", "https://remote"), res.merged.map { it.bookSourceUrl }.toSet())
        assertEquals(listOf("https://remote"), res.toUpsertLocal.map { it.bookSourceUrl })
        assertTrue(res.toDeleteLocal.isEmpty())
        assertTrue(res.changedRemote)
    }

    @Test
    fun `开启空列表保护时云端空数组不清空本地资产`() {
        val local = listOf(BookGroup(groupId = -1, groupName = "全部"))
        val res = ThreeWayMerge.merge(
            base = local,
            local = local,
            remote = emptyList(),
            keepWhenRemoteEmpty = true,
            key = { it.groupId.toString() },
            canonical = { SyncDomainCanon.canonicalJson(it) }
        )

        assertFalse(res.changedLocal)
        assertTrue(res.toDeleteLocal.isEmpty())
        assertEquals(1, res.merged.size)
        assertTrue(res.changedRemote)
    }
}

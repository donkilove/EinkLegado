package io.legado.app.help.sync

import io.legado.app.data.entities.BookGroup
import io.legado.app.data.entities.BookSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空列表保护：一份异常的云端载荷不能把本机资产清空。
 *
 * 现场（2026-11-30 实测）：云端写一份极简载荷
 * `{"version":3,"groups":[],"bookmarks":[],"sources":[]}`，
 * 一次同步后本机 **7 个内置分组全部消失、书架为空**。
 *
 * 分组原本**没有**空列表保护——只有书源有。而分组比书源更严重：
 * 内置分组（全部/本地/音频/…）是书架标签栏的骨架，删掉后书架不可用，
 * 用户也很难想到「去同步里找回来」。
 *
 * 这与 `SyncData` 的「字段缺失（null）→ 跳过」是两层不同的保护：
 * 那层挡的是「旧载荷没有这个键」，这层挡的是「载荷明确写了空数组」。
 * 两者都必须有，因为 v3 客户端会真的写 `[]`。
 */
class SyncPlanEmptyProtectionTest {

    private val builtInGroups = listOf(
        BookGroup(groupId = -1L, groupName = "全部"),
        BookGroup(groupId = -2L, groupName = "本地"),
        BookGroup(groupId = -3L, groupName = "音频"),
        BookGroup(groupId = -11L, groupName = "更新失败")
    )

    private val localWithAssets = SyncData(
        groups = builtInGroups,
        sources = listOf(BookSource(bookSourceUrl = "https://a.com", bookSourceName = "a"))
    )

    // ---------------------------------------------------------------- 分组

    @Test
    fun `云端分组为空时不删除本地分组`() {
        val remote = SyncData(groups = emptyList())

        val plan = SyncPlan.planReplace(localWithAssets, remote)

        assertTrue(
            "云端分组为空时必须跳过，否则内置分组被删光、书架不可用",
            plan.groupsToDelete.isEmpty()
        )
        assertTrue(plan.groupsToInsert.isEmpty())
    }

    @Test
    fun `云端分组为空时七个内置分组全部保留`() {
        // 完整模拟全新安装的 7 个内置分组
        val all = listOf(-1L, -2L, -3L, -4L, -5L, -6L, -11L).map {
            BookGroup(groupId = it, groupName = "g$it")
        }
        val plan = SyncPlan.planReplace(SyncData(groups = all), SyncData(groups = emptyList()))

        assertEquals(0, plan.groupsToDelete.size)
    }

    @Test
    fun `云端分组非空时仍按差异删除`() {
        // 保护只在「云端为空」时生效，正常情况下的删除传播不能被破坏
        val remote = SyncData(groups = listOf(BookGroup(groupId = -1L, groupName = "全部")))

        val plan = SyncPlan.planReplace(localWithAssets, remote)

        assertEquals(
            listOf(-2L, -3L, -11L),
            plan.groupsToDelete
        )
    }

    @Test
    fun `云端新增分组仍会插入`() {
        val remote = SyncData(
            groups = builtInGroups + BookGroup(groupId = 1L, groupName = "用户分组")
        )

        val plan = SyncPlan.planReplace(localWithAssets, remote)

        assertEquals(1, plan.groupsToInsert.size)
        assertEquals(1L, plan.groupsToInsert[0].groupId)
    }

    // ---------------------------------------------------------------- 书源

    @Test
    fun `云端书源为空时不删除本地书源`() {
        val plan = SyncPlan.planReplace(localWithAssets, SyncData(sources = emptyList()))

        assertTrue(plan.sourcesToDelete.isEmpty())
        assertTrue(plan.sourcesToInsert.isEmpty())
    }

    // ---------------------------------------------------------------- 书签

    @Test
    fun `云端书签为空时会删除本地书签`() {
        // 书签**没有**保护：删掉一条书签是常见的用户操作，
        // 而书签本身也不像书源/分组那样是「一旦丢失就难以重建」的资产。
        val local = SyncData(
            bookmarks = listOf(
                io.legado.app.data.entities.Bookmark(
                    time = 1L, bookName = "b", bookAuthor = "a",
                    chapterIndex = 0, chapterPos = 0
                )
            )
        )

        val plan = SyncPlan.planReplace(local, SyncData(bookmarks = emptyList()))

        assertEquals(1, plan.bookmarksToDelete.size)
    }

    // ---------------------------------------------------------------- 组合

    @Test
    fun `极简载荷不会清空任何受保护的类目`() {
        // 实测中触发事故的那份载荷
        val hostile = SyncData(groups = emptyList(), bookmarks = emptyList(), sources = emptyList())

        val plan = SyncPlan.planReplace(localWithAssets, hostile)

        assertTrue("分组不能被清空", plan.groupsToDelete.isEmpty())
        assertTrue("书源不能被清空", plan.sourcesToDelete.isEmpty())
    }
}

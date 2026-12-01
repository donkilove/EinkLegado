package io.legado.app.help.sync

import io.legado.app.data.entities.BookProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AC-2：阅读进度以「最后操作的那台为准」，支持前进也支持重读回退，同时防止未读默认书误覆盖。
 */
class ProgressMergeTest {

    private fun progress(
        chapter: Int,
        pos: Int = 0,
        time: Long = 1000L,
        title: String? = "第${chapter}章",
        name: String = "三体",
        author: String = "刘慈欣"
    ) = BookProgress(name, author, chapter, pos, time, title)

    @Test
    fun `远端时间更新且章节更靠后时采纳远端`() {
        val local = progress(chapter = 10, time = 1000L)
        val remote = progress(chapter = 20, time = 2000L)
        assertTrue(ProgressMerge.shouldApply(local, remote))
        assertEquals(ProgressMerge.Comparison.REMOTE_NEWER, ProgressMerge.compare(local, remote))
    }

    @Test
    fun `远端时间更新但章节回退时也采纳远端（支持重读与纠错）`() {
        val local = progress(chapter = 50, time = 1000L)
        val remote = progress(chapter = 1, pos = 120, time = 2000L)
        assertTrue("用户在新设备上重读回第 1 章应同步过来", ProgressMerge.shouldApply(local, remote))
    }

    @Test
    fun `本地时间更新时不采纳远端`() {
        val local = progress(chapter = 5, time = 3000L)
        val remote = progress(chapter = 30, time = 2000L)
        assertFalse(ProgressMerge.shouldApply(local, remote))
        assertEquals(ProgressMerge.Comparison.LOCAL_NEWER, ProgressMerge.compare(local, remote))
    }

    @Test
    fun `时间戳相同时按更靠后的进度兜底`() {
        val local = progress(chapter = 10, pos = 100, time = 0L)
        val remote = progress(chapter = 10, pos = 500, time = 0L)
        assertTrue(ProgressMerge.shouldApply(local, remote))
        assertFalse(ProgressMerge.shouldApply(remote, local))
    }

    @Test
    fun `章节与位置完全一致时返回 EQUAL 不触发无效写入`() {
        val local = progress(chapter = 10, pos = 100, time = 1000L)
        val remote = progress(chapter = 10, pos = 100, time = 9999L)
        assertEquals(ProgressMerge.Comparison.EQUAL, ProgressMerge.compare(local, remote))
        assertFalse(ProgressMerge.shouldApply(local, remote))
    }

    @Test
    fun `从未打开的默认书即使时间戳更新也绝不覆盖已有进度`() {
        val local = progress(chapter = 50, pos = 200, time = 1000L)
        val unreadRemote = progress(chapter = 0, pos = 0, time = 9999L, title = null)
        assertFalse(ProgressMerge.hasBeenOpened(unreadRemote))
        assertFalse("刚导入未翻开的书绝不能把已读第50章重置回第0章", ProgressMerge.shouldApply(local, unreadRemote))
    }

    @Test
    fun `新设备未读默认书应当采纳远端已读进度`() {
        val unreadLocal = progress(chapter = 0, pos = 0, time = 9999L, title = null)
        val remote = progress(chapter = 50, pos = 200, time = 1000L)
        assertTrue(ProgressMerge.shouldApply(unreadLocal, remote))
    }

    @Test
    fun `多台远端设备合并选出最新操作那台`() {
        val key = ProgressMerge.bookKey("三体", "刘慈欣")
        val phone = mapOf(key to progress(chapter = 15, time = 2000L))
        val tablet = mapOf(key to progress(chapter = 8, time = 3000L)) // 平板更晚操作回退到第 8 章
        val merged = ProgressMerge.mergeRemoteProgresses(listOf(phone, tablet))
        assertEquals(8, merged[key]?.durChapterIndex)
        assertEquals(3000L, merged[key]?.durChapterTime)
    }
}

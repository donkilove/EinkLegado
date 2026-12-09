package io.legado.app.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 变高模式下总页数必须恒定（见 docs/specs/pager-variable-height-pages.md）。
 *
 * 既有缺陷：`EinkPager` 变高模式每页测量后把「当前页条数」当作所有未测页的估算值
 * （`paginator.setDefaultPageSize(fit.perPage)`）。各页实际条数不同时，估算值随之变化，
 * `pageCount` 就跟着跳。真机关于页复现：第 1 页 `1 / 3`，翻到末页变 `2 / 2`。
 *
 * 修复方向：不再逐页猜测，而是首帧一次性测出全部条目高度、算出全部分页边界，
 * 由 [Paginator.setPageSizes] 一次性设定，此后 `pageCount` 恒定。
 */
class PaginatorPageCountStabilityTest {

    // ---------------------------------------------------------------- 缺陷复现

    @Test
    fun `逐页估算会导致总页数抖动（缺陷复现）`() {
        val p = Paginator<Int>()
        p.setAll((1..5).toList())

        // 第 1 页实测能放 2 条
        p.commitPageSize(2)
        p.setDefaultPageSize(2)
        val countOnPage1 = p.pageCount

        // 第 2 页实测能放 3 条
        p.moveTo(1)
        p.commitPageSize(3)
        p.setDefaultPageSize(3)
        val countOnPage2 = p.pageCount

        assertEquals("第 1 页应算出 3 页（2+2+2 才能装下 5 条）", 3, countOnPage1)
        assertEquals(
            "逐页估算会把这批数据算成 2 页——这正是要修的抖动",
            2,
            countOnPage2
        )
    }

    // ---------------------------------------------------------------- 修复后：一次性设定

    @Test
    fun `一次性设定边界后总页数恒定`() {
        val p = Paginator<Int>()
        p.setAll((1..5).toList())
        // 第 1 页 2 条、第 2 页 3 条（共 5 条，2 页）
        p.setPageSizes(listOf(2, 3))

        val onPage0 = p.pageCount
        p.moveTo(1)
        val onPage1 = p.pageCount

        assertEquals("全部分页已知时应为 2 页", 2, onPage0)
        assertEquals("翻页后总页数不得变化", onPage0, onPage1)
    }

    @Test
    fun `一次性设定边界后每页内容正确`() {
        val p = Paginator<Int>()
        p.setAll((1..5).toList())
        p.setPageSizes(listOf(2, 3))

        p.moveTo(0)
        assertEquals(listOf(1, 2), p.slice())
        p.moveTo(1)
        assertEquals(listOf(3, 4, 5), p.slice())
    }

    @Test
    fun `一次性设定边界后不存在空页`() {
        val p = Paginator<Int>()
        p.setAll((1..5).toList())
        p.setPageSizes(listOf(2, 3))

        for (page in 0 until p.pageCount) {
            p.moveTo(page)
            assertTrue("第 $page 页不应为空", p.slice().isNotEmpty())
        }
    }

    @Test
    fun `一次性设定边界后末页不能再往后翻`() {
        val p = Paginator<Int>()
        p.setAll((1..5).toList())
        p.setPageSizes(listOf(2, 3))

        p.moveTo(p.pageCount - 1)
        assertEquals("已在末页，不能再往后翻", null, p.moveBy(1))
    }

    @Test
    fun `边界之和小于总数时末页仍包含剩余条目`() {
        val p = Paginator<Int>()
        p.setAll((1..10).toList())
        // 只声明前两页边界，剩余 6 条应落在末页而不是丢失
        p.setPageSizes(listOf(2, 3))

        assertEquals(2, p.pageCount)
        p.moveTo(1)
        assertEquals("末页应补齐剩余 8 条", (3..10).toList(), p.slice())
    }

    @Test
    fun `边界之和大于总数时按总数截断`() {
        val p = Paginator<Int>()
        p.setAll((1..3).toList())
        p.setPageSizes(listOf(2, 5))

        p.moveTo(0)
        assertEquals(listOf(1, 2), p.slice())
        p.moveTo(1)
        assertEquals(listOf(3), p.slice())
        assertEquals(2, p.pageCount)
    }

    @Test
    fun `单页数据设定边界后翻页栏应隐藏`() {
        val p = Paginator<Int>()
        p.setAll((1..3).toList())
        p.setPageSizes(listOf(3))

        assertEquals(1, p.pageCount)
        assertEquals(listOf(1, 2, 3), p.slice())
    }

    @Test
    fun `空列表设定空边界不崩溃`() {
        val p = Paginator<Int>()
        p.setAll(emptyList())
        p.setPageSizes(emptyList())

        assertEquals(1, p.pageCount)
        assertTrue(p.slice().isEmpty())
    }

    @Test
    fun `一次性设定边界后每页起始下标正确`() {
        val p = Paginator<Int>()
        p.setAll((1..5).toList())
        p.setPageSizes(listOf(2, 3))

        assertEquals(0, p.pageStart(0))
        assertEquals(2, p.pageStart(1))
    }

    @Test
    fun `一次性设定边界后 pageOfItem 定位正确`() {
        val p = Paginator<Int>()
        p.setAll((1..5).toList())
        p.setPageSizes(listOf(2, 3))

        assertEquals("第 0 条在第 0 页", 0, p.pageOfItem(0))
        assertEquals("第 1 条在第 0 页", 0, p.pageOfItem(1))
        assertEquals("第 2 条在第 1 页", 1, p.pageOfItem(2))
        assertEquals("第 4 条在第 1 页", 1, p.pageOfItem(4))
    }

    @Test
    fun `setAll 重置后一次性边界失效`() {
        val p = Paginator<Int>()
        p.setAll((1..5).toList())
        p.setPageSizes(listOf(2, 3))

        // 数据集合语义变化（如切换筛选），应丢弃旧边界
        p.setAll((1..20).toList(), resetPage = true)

        p.moveTo(0)
        assertEquals("重置后应回到默认估算", 8, p.slice().size)
    }
}

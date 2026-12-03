package io.legado.app.utils

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * AC-5：等高列表容量缓存测试。
 */
class PageCapacityCacheTest {

    @Before
    fun setUp() = PageCapacityCache.clear()

    @After
    fun tearDown() = PageCapacityCache.clear()

    @Test
    fun `同键同尺寸命中缓存且按总数自动切换有无翻页栏容量`() {
        PageCapacityCache.put("bookshelf", 1080, 2000, 1, PageCapacityCache.Entry(8, 7))

        val entry = PageCapacityCache.get("bookshelf", 1080, 2000, 1)
        assertNotNull(entry)
        assertEquals(8, entry!!.perPageFor(5))
        assertFalse(entry.needsPageBar(8))
        assertEquals(7, entry.perPageFor(9))
        assertTrue(entry.needsPageBar(9))
    }

    @Test
    fun `尺寸变化或不同列表键不串台`() {
        PageCapacityCache.put("bookshelf", 1080, 2000, 1, PageCapacityCache.Entry(8, 7))

        assertNull(PageCapacityCache.get("bookshelf", 2000, 1080, 1))
        assertNull(PageCapacityCache.get("chapter_list", 1080, 2000, 1))
        assertNull(PageCapacityCache.get("bookshelf", 0, 2000, 1))
    }

    /**
     * AC-3：书架条目改版后行高变化，缓存键必须升级为 `bookshelf_v2`。
     *
     * 若不换键，老用户升级后同一屏幕尺寸仍会命中按旧行高实测的每页条数，
     * 导致首帧底部被裁切或少显示一整行。这条用锁定「新旧键互不可见」来防止将来回退。
     */
    @Test
    fun `书架改版后新旧缓存键互不命中`() {
        // 旧版本按老行高缓存的容量
        PageCapacityCache.put("bookshelf", 1080, 2000, 1, PageCapacityCache.Entry(6, 5))

        // 新版本必须读不到旧键，从而触发一次重新实测
        assertNull(
            "bookshelf_v2 绝不能读到旧 bookshelf 键的容量，否则升级首帧会按旧行高裁切",
            PageCapacityCache.get("bookshelf_v2", 1080, 2000, 1)
        )

        // 新键写入后两份缓存独立共存，互不干扰
        PageCapacityCache.put("bookshelf_v2", 1080, 2000, 1, PageCapacityCache.Entry(8, 7))
        assertEquals(8, PageCapacityCache.get("bookshelf_v2", 1080, 2000, 1)!!.perPageFor(5))
        assertEquals("旧键应保持原值不受影响", 6, PageCapacityCache.get("bookshelf", 1080, 2000, 1)!!.perPageFor(5))
    }
}

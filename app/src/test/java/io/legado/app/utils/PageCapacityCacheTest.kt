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
}

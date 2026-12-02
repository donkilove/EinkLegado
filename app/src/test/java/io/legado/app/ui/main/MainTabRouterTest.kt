package io.legado.app.ui.main

import io.legado.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * AC-1：验证主界面底栏路由 [MainTabRouter] 在全部 8 种开关组合下的顺序、映射与去重正确性。
 */
class MainTabRouterTest {

    @Test
    fun `8种底栏开关组合均按书架-搜索-发现-订阅-我的顺序且无错位`() {
        val bools = listOf(false, true)
        for (showSearch in bools) {
            for (showDiscovery in bools) {
                for (showRss in bools) {
                    val positions = MainTabRouter.buildPositions(
                        showSearch = showSearch,
                        showDiscovery = showDiscovery,
                        showRss = showRss
                    )
                    val expected = buildList {
                        add(MainTabRouter.ID_BOOKSHELF)
                        if (showSearch) add(MainTabRouter.ID_SEARCH)
                        if (showDiscovery) add(MainTabRouter.ID_EXPLORE)
                        if (showRss) add(MainTabRouter.ID_RSS)
                        add(MainTabRouter.ID_MY)
                    }
                    assertEquals(expected, positions)
                    assertEquals("逻辑页不能重复", positions.size, positions.toSet().size)
                    assertEquals(MainTabRouter.ID_BOOKSHELF, positions.first())
                    assertEquals(MainTabRouter.ID_MY, positions.last())
                }
            }
        }
    }

    @Test
    fun `墨水屏默认三底栏（书架+搜索+我的）下标与菜单项一一对应`() {
        val positions = MainTabRouter.buildPositions(
            showSearch = true,
            showDiscovery = false,
            showRss = false
        )
        assertEquals(
            listOf(MainTabRouter.ID_BOOKSHELF, MainTabRouter.ID_SEARCH, MainTabRouter.ID_MY),
            positions
        )
        assertEquals(R.id.menu_bookshelf, MainTabRouter.menuItemIdOf(positions[0]))
        assertEquals(R.id.menu_search_page, MainTabRouter.menuItemIdOf(positions[1]))
        assertEquals(R.id.menu_my_config, MainTabRouter.menuItemIdOf(positions[2]))

        assertEquals(MainTabRouter.ID_BOOKSHELF, MainTabRouter.logicalIdOfMenuItem(R.id.menu_bookshelf))
        assertEquals(MainTabRouter.ID_SEARCH, MainTabRouter.logicalIdOfMenuItem(R.id.menu_search_page))
        assertEquals(MainTabRouter.ID_MY, MainTabRouter.logicalIdOfMenuItem(R.id.menu_my_config))
    }

    @Test
    fun `书架逻辑id映射到style1且其余id原样保持`() {
        assertEquals(MainTabRouter.ID_BOOKSHELF_1, MainTabRouter.fragmentIdOf(MainTabRouter.ID_BOOKSHELF))
        assertEquals(MainTabRouter.ID_SEARCH, MainTabRouter.fragmentIdOf(MainTabRouter.ID_SEARCH))
        assertEquals(MainTabRouter.ID_MY, MainTabRouter.fragmentIdOf(MainTabRouter.ID_MY))
        assertNull(MainTabRouter.menuItemIdOf(999))
        assertNull(MainTabRouter.logicalIdOfMenuItem(-1))
    }
}

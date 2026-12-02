package io.legado.app.ui.main

import io.legado.app.R

/**
 * 主界面底栏标签页路由映射（纯函数，无 Android View 依赖，便于全组合单测）。
 *
 * 底栏菜单（`res/menu/main_bnv.xml`）固定显示顺序：
 * 书架 → 搜索（可选）→ 发现（可选）→ 订阅（可选）→ 我的。
 *
 * 将「搜索」纳入 ViewPager 后，点击底栏「搜索」会停留在 MainActivity 内，
 * 底栏常驻且高亮选中态，系统返回键也能与书架/我的统一协作。
 */
object MainTabRouter {
    const val ID_BOOKSHELF = 0
    const val ID_EXPLORE = 1
    const val ID_RSS = 2
    const val ID_MY = 3
    const val ID_SEARCH = 4
    const val ID_BOOKSHELF_1 = 11

    /**
     * 按底栏显示开关生成有序的逻辑页列表，与 `main_bnv.xml` 顺序严格一致。
     */
    fun buildPositions(
        showSearch: Boolean,
        showDiscovery: Boolean,
        showRss: Boolean
    ): List<Int> = buildList {
        add(ID_BOOKSHELF)
        if (showSearch) add(ID_SEARCH)
        if (showDiscovery) add(ID_EXPLORE)
        if (showRss) add(ID_RSS)
        add(ID_MY)
    }

    /**
     * 逻辑页 id → 实际 Fragment id（墨水屏书架固定为 style1）。
     */
    fun fragmentIdOf(logicalId: Int): Int =
        if (logicalId == ID_BOOKSHELF) ID_BOOKSHELF_1 else logicalId

    /**
     * 逻辑页 id → 底栏菜单项 id。
     */
    fun menuItemIdOf(logicalId: Int): Int? = when (logicalId) {
        ID_BOOKSHELF -> R.id.menu_bookshelf
        ID_SEARCH -> R.id.menu_search_page
        ID_EXPLORE -> R.id.menu_discovery
        ID_RSS -> R.id.menu_rss
        ID_MY -> R.id.menu_my_config
        else -> null
    }

    /**
     * 底栏菜单项 id → 逻辑页 id。
     */
    fun logicalIdOfMenuItem(menuItemId: Int): Int? = when (menuItemId) {
        R.id.menu_bookshelf -> ID_BOOKSHELF
        R.id.menu_search_page -> ID_SEARCH
        R.id.menu_discovery -> ID_EXPLORE
        R.id.menu_rss -> ID_RSS
        R.id.menu_my_config -> ID_MY
        else -> null
    }
}

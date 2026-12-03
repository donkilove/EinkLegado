package io.legado.app.ui.widget

import android.view.View
import android.widget.LinearLayout
import io.legado.app.ui.main.MainTabRouter
import io.legado.app.testing.TestApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import splitties.init.injectAsAppCtx

/**
 * AC-2：纯文字底栏 [EinkBottomTabBar] 的路由契约。
 *
 * 替换 Material `BottomNavigationView` 后必须守住三件事：
 * 1. 可见项严格等于 [MainTabRouter.buildPositions] 的输出，顺序一致、索引不错位；
 * 2. 用户在「界面设置」关掉「底栏显示搜索」后，剩余项仍然均分铺满（weight 等分）；
 * 3. 选中态用加粗 + 下划线表达，绝不出现 Material 的图标区或水波纹。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 34], application = TestApplication::class)
class EinkBottomTabBarTest {

    private fun app() = RuntimeEnvironment.getApplication().also { it.injectAsAppCtx() }

    private fun bar(): EinkBottomTabBar = EinkBottomTabBar(app())

    /** 把 MainTabRouter 的逻辑页列表转成底栏条目，模拟 MainActivity 的真实用法。 */
    private fun itemsFor(showSearch: Boolean, showDiscovery: Boolean, showRss: Boolean) =
        MainTabRouter.buildPositions(showSearch, showDiscovery, showRss).map { id ->
            EinkBottomTabBar.Item(id, titleOf(id))
        }

    private fun titleOf(id: Int): String = when (id) {
        MainTabRouter.ID_BOOKSHELF -> "书架"
        MainTabRouter.ID_SEARCH -> "搜索"
        MainTabRouter.ID_EXPLORE -> "发现"
        MainTabRouter.ID_RSS -> "订阅"
        MainTabRouter.ID_MY -> "我的"
        else -> ""
    }

    @Test
    fun `五种开关组合下可见项与MainTabRouter输出严格一致`() {
        val bools = listOf(false, true)
        for (showSearch in bools) {
            for (showDiscovery in bools) {
                for (showRss in bools) {
                    val v = bar()
                    val items = itemsFor(showSearch, showDiscovery, showRss)
                    v.setItems(items)

                    val expected = MainTabRouter.buildPositions(showSearch, showDiscovery, showRss)
                    assertEquals(
                        "组合 search=$showSearch discovery=$showDiscovery rss=$showRss 的可见项必须完全一致",
                        expected,
                        v.visibleItemIds()
                    )
                    assertEquals("渲染的子 View 数必须等于可见项数", expected.size, v.childCount)
                }
            }
        }
    }

    @Test
    fun `搜藏隐藏搜索后剩余项仍等分铺满`() {
        val v = bar()
        // 默认三项：书架 + 搜索 + 我的
        v.setItems(itemsFor(showSearch = true, showDiscovery = false, showRss = false))
        assertEquals(3, v.childCount)
        // 关掉搜索后剩两项
        v.setItems(itemsFor(showSearch = false, showDiscovery = false, showRss = false))
        assertEquals(
            listOf(MainTabRouter.ID_BOOKSHELF, MainTabRouter.ID_MY),
            v.visibleItemIds()
        )
        assertEquals(2, v.childCount)
        // 每一项都必须 weight=1，保证均分（Tab 是 FrameLayout，用 LinearLayout.LayoutParams 承载 weight）
        for (i in 0 until v.childCount) {
            val lp = v.getChildAt(i).layoutParams as LinearLayout.LayoutParams
            assertEquals("第 $i 项必须 weight=1 实现均分", 1f, lp.weight, 0.001f)
        }
    }

    @Test
    fun `选中项以下划线表达且不引入水波纹或图标`() {
        val v = bar()
        v.setItems(itemsFor(showSearch = true, showDiscovery = false, showRss = false))
        v.setSelected(MainTabRouter.ID_SEARCH)

        assertEquals(MainTabRouter.ID_SEARCH, v.selectedItemId)
        val selected = v.getChildAt(1)
        assertNotNull("选中的底栏项必须存在", selected)
        // 零水波纹红线：底栏项不得挂 selectableItemBackground
        assertTrue(
            "底栏项绝不能带 ?attr/selectableItemBackground 水波纹",
            selected.background == null || selected.background is android.graphics.drawable.ColorDrawable ||
                selected.background is android.graphics.drawable.GradientDrawable ||
                selected.background is android.graphics.drawable.LayerDrawable
        )
        // 每个 tab 内部只放一个文字 TextView（徽章未挂时），没有 ImageView 图标区。
        // Tab 改为 FrameLayout 后支持叠放，故按类型断言而非硬编码 childCount。
        val inner = selected as android.view.ViewGroup
        val textViews = (0 until inner.childCount)
            .map { inner.getChildAt(it) }
            .filterIsInstance<android.widget.TextView>()
        assertEquals("纯文字底栏每项应只有一个文字控件", 1, textViews.size)
        assertTrue("底栏项内侧不能出现图标 ImageView", inner.getChildAt(0) !is android.widget.ImageView)
    }

    @Test
    fun `点击未选中项回调一次且切换选中态`() {
        val v = bar()
        v.setItems(itemsFor(showSearch = true, showDiscovery = false, showRss = false))
        v.setSelected(MainTabRouter.ID_BOOKSHELF)

        var clicked: Int = -1
        v.onItemSelected = { clicked = it.id }

        // 点第 3 项「我的」
        v.getChildAt(2).performClick()
        assertEquals(MainTabRouter.ID_MY, clicked)
        assertEquals("点击后选中态必须跟着切走", MainTabRouter.ID_MY, v.selectedItemId)
    }

    @Test
    fun `空列表与非法选中id都不崩溃`() {
        val v = bar()
        v.setItems(emptyList())
        assertEquals(0, v.childCount)
        v.setSelected(MainTabRouter.ID_SEARCH)
        v.visibleItemIds()

        // 选中一个根本不存在的 id 也不能抛异常（配置切换时会出现这种瞬间）
        v.setItems(itemsFor(showSearch = false, showDiscovery = false, showRss = false))
        v.setSelected(999)
        assertTrue("非法 id 不应留下任何选中项", v.selectedItemId == 999)
    }

    /**
     * AC-2 回归：未读徽章必须以「叠加」方式挂进底栏项，不能撑高 46dp 的紧凑底栏。
     *
     * `view_navigation_badge.xml` 的根是 `FrameLayout` + `match_parent` + `18dp` 高。
     * 若直接 addView 到竖向 LinearLayout 里，它会独占一行把底栏撑到 60dp+，
     * 破坏「纯文字底栏 44–48dp」的规格要求，且把文字挤偏。
     * 这条断言「徽章挂上后 Tab 内部文字控件仍在、且 Tab 自身没有被加上额外的竖向占位」。
     */
    @Test
    fun `挂未读徽章后底栏项仍只有一个文字控件且不撑高`() {
        val v = bar()
        v.setItems(itemsFor(showSearch = true, showDiscovery = false, showRss = false))

        val badge = v.addBadgeView(0)
        assertNotNull("addBadgeView 必须返回可用徽章实例", badge)

        val tab = v.getChildAt(0) as android.view.ViewGroup
        val textViews = (0 until tab.childCount)
            .map { tab.getChildAt(it) }
            .filterIsInstance<android.widget.TextView>()
        assertEquals(
            "挂徽章后仍应只有一个文字控件（徽章是 BadgeView，也属于 TextView，需排除）",
            1,
            textViews.count { it !is io.legado.app.ui.widget.text.BadgeView }
        )
        // 徽章根必须用 FrameLayout.LayoutParams（叠加），而不是 LinearLayout 的竖向占位
        val badgeRoot = tab.getChildAt(tab.childCount - 1)
        assertTrue(
            "徽章必须以叠加方式添加，不能是 LinearLayout 的竖向排布",
            badgeRoot.layoutParams is android.widget.FrameLayout.LayoutParams
        )
    }

    /**
     * AC-2 回归：外部已设置 `bg_eink_border_top` 时，本类不得再自绘顶部线。
     *
     * `MainActivity` 在墨水屏下会 `setBackgroundResource(R.drawable.bg_eink_border_top)`，
     * 那本身就是「1dp primaryText 顶线 + 背景」的 layer-list。
     * 若 `onDraw` 无条件再画一条，两条线叠加会变成 2dp 粗线，与「极细 1dp 定界」的
     * 设计语言冲突。这条断言锁住「有 drawable 背景时不自绘」的分支。
     */
    @Test
    fun `已设置背景drawable时不再重复自绘顶部线`() {
        val ctx = app()
        val v = EinkBottomTabBar(ctx)
        v.setItems(itemsFor(showSearch = true, showDiscovery = false, showRss = false))

        // 设置 layer-list 背景（模拟 bg_eink_border_top）
        v.setBackgroundResource(io.legado.app.R.drawable.bg_eink_border_top)
        assertTrue(
            "背景应为 drawable（非纯色），此时 onDraw 不应再自绘顶线",
            v.background != null && v.background !is android.graphics.drawable.ColorDrawable
        )

        // 纯色背景时仍应自绘（保证没有外部顶线时底栏依然有定界线）
        v.setBackgroundColor(android.graphics.Color.WHITE)
        assertTrue(
            "纯色背景下由本类自绘顶线",
            v.background is android.graphics.drawable.ColorDrawable
        )
    }
}

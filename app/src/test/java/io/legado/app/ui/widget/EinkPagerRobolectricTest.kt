package io.legado.app.ui.widget

import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import io.legado.app.testing.TestApplication
import io.legado.app.utils.PageCapacityCache
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import splitties.init.injectAsAppCtx

/**
 * AC-4 / AC-5：验证 [EinkPager] 在真实 Android RecyclerView + ViewTreeObserver 下：
 * 1. 首次布局溢出时 OnPreDraw 返回 false（拦截溢出帧、0 像素闪屏）并立刻裁成精准条数；
 * 2. 下一帧 OnPreDraw 返回 true 直接绘制最终页面；
 * 3. 单页列表全程不闪现 PageBar；
 * 4. 命中 [PageCapacityCache] 后首帧直接精确切片，无需二次拦截；
 * 5. 后台刷新 `setAll` 保住第 2 页不踢回第 1 页。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = TestApplication::class)
class EinkPagerRobolectricTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        val app = RuntimeEnvironment.getApplication()
        app.injectAsAppCtx()
        context = app
        PageCapacityCache.clear()
    }

    @After
    fun tearDown() {
        PageCapacityCache.clear()
    }

    private class FixedHeightAdapter(private val itemHeightPx: Int) :
        RecyclerView.Adapter<FixedHeightAdapter.VH>() {

        class VH(val tv: TextView) : RecyclerView.ViewHolder(tv)

        private var items: List<String> = emptyList()

        fun submitSync(newItems: List<String>) {
            items = newItems.toList()
            notifyDataSetChanged()
        }

        fun currentItems(): List<String> = items

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val tv = TextView(parent.context).apply {
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    itemHeightPx
                )
            }
            return VH(tv)
        }

        override fun onBindViewHolder(holder: VH, position: Int) {
            holder.tv.text = items[position]
        }

        override fun getItemCount(): Int = items.size
    }

    private fun layoutContainer(root: LinearLayout, width: Int, height: Int) {
        val wSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY)
        val hSpec = View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY)
        root.measure(wSpec, hSpec)
        root.layout(0, 0, width, height)
    }

    private fun buildFixture(itemHeightPx: Int = 200): Triple<LinearLayout, RecyclerView, PageBar> {
        val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val rv = RecyclerView(context).apply {
            layoutManager = LinearLayoutManager(context)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        val bar = PageBar(context).apply {
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                100
            )
        }
        root.addView(rv)
        root.addView(bar)
        return Triple(root, rv, bar)
    }

    @Test
    fun `首次布局溢出时 OnPreDraw 拦截绘制并精准裁切且无残影`() {
        val (root, rv, bar) = buildFixture(itemHeightPx = 200)
        val adapter = FixedHeightAdapter(200)
        rv.adapter = adapter

        val pager = EinkPager<String>(rv, bar, "本", uniformItemHeight = true, cacheKey = "test_shelf").apply {
            onItemsChanged = { adapter.submitSync(it) }
        }

        // 容器总高 1000，PageBar 高 100 → 有 PageBar 时剩余 900，每条 200 → 精准容积 = 4 条
        pager.setAll((1..10).map { "书$it" })
        layoutContainer(root, 1080, 1000)

        // Frame 0 预绘制：dispatchOnPreDraw() 返回 true 表示有监听器返回 false（取消绘制！）
        val frame0Cancelled = rv.viewTreeObserver.dispatchOnPreDraw()
        assertTrue("溢出帧必须被拦截，绝不能画到墨水屏上", frame0Cancelled)
        assertEquals(listOf("书1", "书2", "书3", "书4"), adapter.currentItems())
        assertTrue("多页时 PageBar 应显示", bar.isVisible)

        // Frame 1 重新排版后预绘制：精准 4 本全部放得下，放行绘制（dispatchOnPreDraw 返回 false）！
        layoutContainer(root, 1080, 1000)
        val frame1Cancelled = rv.viewTreeObserver.dispatchOnPreDraw()
        assertFalse("裁切后的最终帧应放行绘制", frame1Cancelled)
        assertEquals(listOf("书1", "书2", "书3", "书4"), adapter.currentItems())
    }

    @Test
    fun `单页列表全程不闪现 PageBar 且首帧直接放行`() {
        val (root, rv, bar) = buildFixture(itemHeightPx = 200)
        val adapter = FixedHeightAdapter(200)
        rv.adapter = adapter

        val pager = EinkPager<String>(rv, bar, "本", uniformItemHeight = true, cacheKey = "single_page").apply {
            onItemsChanged = { adapter.submitSync(it) }
        }

        // 总高 1000，3 本每本 200 = 600 <= 1000，完全放得下
        pager.setAll(listOf("书1", "书2", "书3"))
        assertFalse("测量前绝不能提前闪显 PageBar", bar.isVisible)
        layoutContainer(root, 1080, 1000)

        val drawCancelled = rv.viewTreeObserver.dispatchOnPreDraw()
        assertFalse("单页无溢出，首帧应直接放行", drawCancelled)
        assertFalse("单页列表 PageBar 始终隐藏", bar.isVisible)
        assertEquals(listOf("书1", "书2", "书3"), adapter.currentItems())
    }

    @Test
    fun `命中容量缓存的新分页器首帧直接切好精准条数无需拦截`() {
        // 先预热缓存（模拟已打开过第一个书架分组）
        PageCapacityCache.put("shelf_cached", 1080, 1000, 1, PageCapacityCache.Entry(5, 4))

        val (root, rv, bar) = buildFixture(itemHeightPx = 200)
        val adapter = FixedHeightAdapter(200)
        rv.adapter = adapter
        layoutContainer(root, 1080, 1000)

        val pager = EinkPager<String>(rv, bar, "本", uniformItemHeight = true, cacheKey = "shelf_cached").apply {
            onItemsChanged = { adapter.submitSync(it) }
        }

        pager.setAll((1..10).map { "书$it" })
        // 命中缓存：立即精准切出 4 本，不需要等到 OnPreDraw！
        assertEquals(listOf("书1", "书2", "书3", "书4"), adapter.currentItems())
        assertTrue(bar.isVisible)
        assertFalse("缓存命中时不应拦截首帧绘制", rv.viewTreeObserver.dispatchOnPreDraw())

        // 翻到第 2 页后再触发后台 setAll 刷新：必须保住第 2 页，不踢回第 1 页！
        assertTrue(pager.moveBy(1))
        assertEquals(listOf("书5", "书6", "书7", "书8"), adapter.currentItems())

        pager.setAll((1..10).map { "新书$it" })
        assertEquals("后台刷新应保留在第 2 页", listOf("新书5", "新书6", "新书7", "新书8"), adapter.currentItems())
    }

    @Test
    fun `仅1本书的分组绝不能污染共享缓存导致其他分组末行裁切`() {
        // 复现真机「已经读完」仅 1 本书 + ItemDecoration 间距，随后切到「全部」10 本书的场景
        val deco = object : RecyclerView.ItemDecoration() {
            override fun getItemOffsets(
                outRect: android.graphics.Rect,
                view: View,
                parent: RecyclerView,
                state: RecyclerView.State
            ) {
                val pos = parent.getChildAdapterPosition(view)
                outRect.set(0, if (pos == 0) 36 else 12, 0, 12)
            }
        }

        // Tab 1（已经读完）：1 本书，每本高 322 + 间距 24 = 真实步进 346
        val (root1, rv1, bar1) = buildFixture(itemHeightPx = 322)
        bar1.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 136)
        rv1.addItemDecoration(deco)
        val adapter1 = FixedHeightAdapter(322)
        rv1.adapter = adapter1
        val pager1 = EinkPager<String>(rv1, bar1, "本", uniformItemHeight = true, cacheKey = "bookshelf_bug").apply {
            onItemsChanged = { adapter1.submitSync(it) }
        }
        pager1.setAll(listOf("独书"))
        layoutContainer(root1, 1216, 2134)
        rv1.viewTreeObserver.dispatchOnPreDraw()

        // 1 本书无法测出 ItemDecoration 行距，绝不可写入全局缓存！
        assertEquals(null, PageCapacityCache.get("bookshelf_bug", 1216, 2134, 1))

        // Tab 2（全部）：10 本书，必须实测出 5 本/页（第 5 本底边 1742 <= 1998），绝不裁切第 6 本！
        val (root2, rv2, bar2) = buildFixture(itemHeightPx = 322)
        bar2.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 136)
        rv2.addItemDecoration(deco)
        val adapter2 = FixedHeightAdapter(322)
        rv2.adapter = adapter2
        val pager2 = EinkPager<String>(rv2, bar2, "本", uniformItemHeight = true, cacheKey = "bookshelf_bug").apply {
            onItemsChanged = { adapter2.submitSync(it) }
        }
        pager2.setAll((1..10).map { "书$it" })
        layoutContainer(root2, 1216, 2134)
        assertTrue("溢出帧必须拦截", rv2.viewTreeObserver.dispatchOnPreDraw())
        assertEquals(5, adapter2.currentItems().size)
        assertTrue(bar2.isVisible)

        layoutContainer(root2, 1216, 2134)
        assertFalse("精准 5 本放行绘制", rv2.viewTreeObserver.dispatchOnPreDraw())
        assertEquals(5, adapter2.currentItems().size)
        assertEquals(5, PageCapacityCache.get("bookshelf_bug", 1216, 2134, 1)?.capacityWithPageBar)
    }

    @Test
    fun `旧缓存估算偏大或字号变大时快路径绘制前校验当场自愈不留裁切帧`() {
        // 故意注入过时偏大的缓存（声称有底栏能放 6 本，步进 150），实际每本高 200 只能放 4 本
        PageCapacityCache.put("shelf_stale", 1080, 1000, 1, PageCapacityCache.Entry(7, 6, itemStep = 150))

        val (root, rv, bar) = buildFixture(itemHeightPx = 200)
        val adapter = FixedHeightAdapter(200)
        rv.adapter = adapter
        layoutContainer(root, 1080, 1000)

        val pager = EinkPager<String>(rv, bar, "本", uniformItemHeight = true, cacheKey = "shelf_stale").apply {
            onItemsChanged = { adapter.submitSync(it) }
        }

        pager.setAll((1..10).map { "书$it" })
        // 快路径先按旧缓存交了 6 本，但紧接着布局后的 OnPreDraw 必须检出溢出并拦下这一帧！
        layoutContainer(root, 1080, 1000)
        val cancelled = rv.viewTreeObserver.dispatchOnPreDraw()
        assertTrue("旧缓存导致溢出时必须在绘制前拦截并自愈", cancelled)
        assertEquals("自愈后应精准裁成 4 本", 4, adapter.currentItems().size)
        assertEquals(4, PageCapacityCache.get("shelf_stale", 1080, 1000, 1)?.capacityWithPageBar)

        layoutContainer(root, 1080, 1000)
        assertFalse("自愈后的下一帧应直接放行", rv.viewTreeObserver.dispatchOnPreDraw())
    }
}

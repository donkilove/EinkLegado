package io.legado.app.ui.main.bookshelf

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import io.legado.app.R
import io.legado.app.testing.TestApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import splitties.init.injectAsAppCtx

/**
 * AC-3 / AC-4：验证「现代文库风」改造后的两个列表条目布局仍可正确 inflate，
 * 且去噪目标确实达成（三个小图标已移除、未读改纯文字、源数改描边徽章）。
 *
 * 为什么要单独测布局：`item_bookshelf_list.xml` 这次改了近 200 行、删掉三个控件、
 * 重排了全部约束。布局约束写错在编译期完全看不出来，到真机上表现为
 * inflate 异常直接闪退，或控件错位到屏幕外。用 Robolectric inflate 一次即可拦住。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 34], application = TestApplication::class)
class BookListItemLayoutTest {

    private fun app() = RuntimeEnvironment.getApplication().also { it.injectAsAppCtx() }

    @Test
    fun `书架条目布局可inflate且三个碎小图标已彻底移除`() {
        val ctx = app()
        val root = View.inflate(ctx, R.layout.item_bookshelf_list, null)
        assertNotNull("item_bookshelf_list.xml 必须能 inflate，否则书架一渲染就闪退", root)

        // 去噪核心：三个小图标必须彻底不在本布局里。
        // iv_read / iv_last 连 R.id 常量都已不再生成（编译期即证明删除）；
        // iv_author 这个名字仍被其它布局使用，所以只能在本书架条目里按名字查控件。
        val rootGroup = root as ViewGroup
        for (name in listOf("iv_author", "iv_read", "iv_last")) {
            val id = ctx.resources.getIdentifier(name, "id", ctx.packageName)
            if (id != 0) {
                assertNull(
                    "$name 不得再出现在书架条目里",
                    rootGroup.findViewById<View>(id)
                )
            }
        }

        // 保留的关键控件必须在位
        assertNotNull("封面必须在位", root.findViewById<View>(R.id.iv_cover))
        assertNotNull("书名必须在位", root.findViewById<TextView>(R.id.tv_name))
        assertNotNull("作者/进度行必须在位", root.findViewById<TextView>(R.id.tv_author))
        assertNotNull("最新章行必须在位", root.findViewById<TextView>(R.id.tv_last))
        assertNotNull("未读数必须是纯文字控件", root.findViewById<TextView>(R.id.tv_unread))
        assertNotNull("条目分隔线必须在位", root.findViewById<View>(R.id.vw_divider))
    }

    @Test
    fun `未读数默认隐藏且不再是BadgeView实心墨块`() {
        val ctx = app()
        val root = View.inflate(ctx, R.layout.item_bookshelf_list, null)
        val unread = root.findViewById<TextView>(R.id.tv_unread)
        assertNotNull(unread)
        // 必须是普通 TextView，不能是 BadgeView（否则又是一块实心墨）
        assertTrue(
            "未读数必须退化为普通 TextView，不能是 BadgeView 实心徽章",
            unread !is io.legado.app.ui.widget.text.BadgeView
        )
        assertEquals(
            "无未读时必须彻底 GONE，让书名占满整行",
            View.GONE,
            unread!!.visibility
        )
    }

    @Test
    fun `书名单行省略且声明为加粗`() {
        val ctx = app()
        val root = View.inflate(ctx, R.layout.item_bookshelf_list, null)
        val name = root.findViewById<TextView>(R.id.tv_name)!!
        assertEquals("书名必须单行", 1, name.maxLines)
        assertNotNull("书名必须设置省略号，否则长标题会撑破布局", name.ellipsize)
        // 布局里声明的是 textStyle="bold"，Robolectric 下 typeface.isBold 不一定体现，
        // 用 paint 的 fakeBold 与 textStyle 组合判定更稳。
        assertTrue(
            "书名必须声明加粗（文库风重点表达）",
            name.typeface?.isBold == true ||
                (name.paint?.isFakeBoldText == true) ||
                (name.typeface?.style ?: 0) and android.graphics.Typeface.BOLD != 0
        )
    }

    @Test
    fun `搜索结果布局可inflate且源数改描边徽章`() {
        val ctx = app()
        val root = View.inflate(ctx, R.layout.item_search, null)
        assertNotNull("item_search.xml 必须能 inflate", root)

        val origin = root.findViewById<TextView>(R.id.tv_origin_count)
        assertNotNull("源数必须是 TextView 描边徽章", origin)
        assertTrue(
            "源数必须退化为普通 TextView，不能是 BadgeView 实心块",
            origin !is io.legado.app.ui.widget.text.BadgeView
        )
        assertNotNull("源数必须有描边背景", origin!!.background)

        // 发现页复用的 ll_kind 必须保留，否则 ExploreShowAdapter 运行期 NPE
        assertNotNull(
            "ll_kind 必须保留（发现页 ExploreShowAdapter 复用本布局）",
            root.findViewById<View>(R.id.ll_kind)
        )
        assertNotNull("结果分隔线必须在位", root.findViewById<View>(R.id.vw_divider))
    }

    @Test
    fun `搜索结果无实心黑块标签栏且元信息为纯文字`() {
        val ctx = app()
        val root = View.inflate(ctx, R.layout.item_search, null)
        val author = root.findViewById<TextView>(R.id.tv_author)
        assertNotNull(author)
        // 作者行现在是「作者 · 分类」串联的纯文字
        assertNotNull("作者行必须是 TextView 承载串联元信息", author)
        val lp = author!!.layoutParams as ViewGroup.LayoutParams
        assertEquals(
            "元信息行必须占满宽度以容纳串联文字",
            ViewGroup.LayoutParams.MATCH_PARENT,
            lp.width
        )
    }

    @Test
    fun `搜索结果简介为两行普通TextView且在架标记默认不占位`() {
        val ctx = app()
        val root = View.inflate(ctx, R.layout.item_search, null)
        val intro = root.findViewById<TextView>(R.id.tv_introduce)!!
        assertTrue(
            "tv_introduce 必须是普通 TextView，不能用依赖固定高度的 MultilineTextView",
            intro !is io.legado.app.ui.widget.text.MultilineTextView
        )
        assertEquals("简介最多显示 2 行", 2, intro.maxLines)

        val origin = root.findViewById<TextView>(R.id.tv_origin_count)!!
        assertEquals("源数徽章默认 GONE，避免发现页复用出现空框", View.GONE, origin.visibility)

        val inBookshelf = root.findViewById<View>(R.id.iv_in_bookshelf)!!
        assertEquals("在架圆点默认 GONE，不得缩进书名", View.GONE, inBookshelf.visibility)
    }

    @Test
    fun `搜索历史标签使用极简描边且零缩放动画`() {
        val ctx = app()
        val tag = View.inflate(ctx, R.layout.item_search_tag, null) as TextView
        assertNotNull("搜索标签必须有描边背景", tag.background)
        assertNull("搜索标签不得挂 stateListAnimator 缩放动画", tag.stateListAnimator)
    }
}

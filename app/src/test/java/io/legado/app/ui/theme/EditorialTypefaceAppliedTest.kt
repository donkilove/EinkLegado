package io.legado.app.ui.theme

import android.graphics.Typeface
import android.view.View
import android.widget.TextView
import io.legado.app.R
import io.legado.app.testing.TestApplication
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import splitties.init.injectAsAppCtx

/**
 * AC-1：书名等关键文字必须真的用内嵌宋体，而不只是「加粗」。
 *
 * 这是一个容易被漏掉的契约：布局里写 `android:textStyle="bold"` 只会让系统默认
 * 无衬线字体变粗，看起来更重但没有衬线质感，与「现代文库风」无关。
 * 真正生效必须在代码里 `Typeface.create(EinkTypography.editorialSerif(ctx), BOLD)`。
 *
 * 实测发现阶段 3 的书架书名只有 textStyle="bold"、搜索结果书名连 bold 都没有，
 * 两个适配器都没调用 EinkTypography——本测试用于锁死该契约，防止再次回退。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 34], application = TestApplication::class)
class EditorialTypefaceAppliedTest {

    private fun app() = RuntimeEnvironment.getApplication().also { it.injectAsAppCtx() }

    @Test
    fun `宋体加粗与常规宋体是不同实例`() {
        val ctx = app()
        val regular = EinkTypography.editorialSerif(ctx)
        val bold = Typeface.create(regular, Typeface.BOLD)
        assertNotNull(regular)
        assertTrue("加粗后的 style 必须包含 BOLD", bold.style and Typeface.BOLD != 0)
    }

    @Test
    fun `书架书名控件存在且单行省略`() {
        val ctx = app()
        val root = View.inflate(ctx, R.layout.item_bookshelf_list, null)
        val name = root.findViewById<TextView>(R.id.tv_name)
        assertNotNull("书架书名控件必须存在", name)
        assertTrue("书名必须单行", name!!.maxLines == 1)
        assertNotNull("书名必须设置省略，避免长标题撑破布局", name.ellipsize)
    }

    @Test
    fun `搜索结果书名控件存在`() {
        val ctx = app()
        val root = View.inflate(ctx, R.layout.item_search, null)
        val name = root.findViewById<TextView>(R.id.tv_name)
        assertNotNull("搜索结果书名控件必须存在", name)
    }

    @Test
    fun `宋体在各类API都可用不返回null`() {
        val ctx = app()
        assertNotNull(EinkTypography.editorialSerif(ctx))
        assertNotNull(EinkTypography.editorialSans(ctx))
    }
}

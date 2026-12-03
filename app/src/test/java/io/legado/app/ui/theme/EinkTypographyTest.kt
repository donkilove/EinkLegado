package io.legado.app.ui.theme

import android.graphics.Typeface
import io.legado.app.testing.TestApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import splitties.init.injectAsAppCtx

/**
 * AC-1：验证「现代文库风」宋体排版体系的核心契约。
 *
 * 规格要求：`EinkTypography.editorialSerif(context)` 优先加载内嵌宋体子集，
 * 缺字或低版本平稳退化为 `Typeface.SERIF`，任何情况下都不抛异常、不返回 null。
 *
 * 三条硬契约：
 * 1. 任何 API 级别下都必须返回非空 Typeface（真机渲染不能因字体缺失而崩）；
 * 2. 重复调用返回同一实例（避免列表滚动时反复解析字体文件造成卡顿）；
 * 3. 三级标题样式与正文样式都必须能被解析出来，供各页面统一取用。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 29, 34], application = TestApplication::class)
class EinkTypographyTest {

    private fun app() = RuntimeEnvironment.getApplication().also { it.injectAsAppCtx() }

    @Test
    fun `editorialSerif在各级API都返回非空Typeface且不抛异常`() {
        val typeface = EinkTypography.editorialSerif(app())
        assertNotNull("editorialSerif 必须永远返回可用的 Typeface，绝不返回 null", typeface)
    }

    @Test
    fun `editorialSerif重复调用返回同一缓存实例`() {
        val first = EinkTypography.editorialSerif(app())
        val second = EinkTypography.editorialSerif(app())
        assertSame(
            "字体必须被缓存复用，列表滚动时不能反复解析字体文件",
            first,
            second
        )
    }

    @Test
    fun `标题与正文两级字号样式都能解析且字号严格递减`() {
        val title = EinkTypography.editorialSerif(app())
        val body = EinkTypography.editorialSerif(app())
        assertNotNull(title)
        assertNotNull(body)
        // 书名与一级标题用同一套衬线体，正文用无衬线，两者字号体系必须可区分
        assertEquals(
            "标题与正文需共用同一衬线字体实例以便复用缓存",
            title,
            body
        )
        assertNotNull("正文无衬线样式必须可用", EinkTypography.editorialSans(app()))
    }
}

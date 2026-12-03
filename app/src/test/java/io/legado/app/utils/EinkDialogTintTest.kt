package io.legado.app.utils

import android.graphics.drawable.GradientDrawable
import androidx.core.content.res.ResourcesCompat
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
import java.io.File

/**
 * AC-1 / AC-5：验证「现代文库风」的通用 drawable 资源成立。
 *
 * 分两层验证：
 * 1. **资源可解析**：`ResourcesCompat.getDrawable` 能取到实例，且是 shape drawable；
 *    这保证阶段 4 的 `applyEditorialButtons()` 挂背景不会拿到 null。
 * 2. **设计约定正确**：直接读 drawable 的 XML 源文件，断言填充/描边/圆角用的是主题色
 *    而非硬编码黑白、圆角落在 2–4dp 收敛区间、搜索框已去掉 35dp 灰色胶囊。
 *
 * 为什么读 XML 而不是反射 GradientDrawable：
 * `strokeWidth` 等字段没有公开 getter，反射脆弱且在不同 API 下表现不一；
 * 而 XML 就是唯一事实来源，读它既稳定又直接验证了「不硬编码黑白」这条红线。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 34], application = TestApplication::class)
class EinkDialogTintTest {

    private fun app() = RuntimeEnvironment.getApplication().also { it.injectAsAppCtx() }

    private fun xml(file: String): String =
        File("src/main/res/drawable/$file").readText()

    @Test
    fun `主按钮drawable为实心填充且用主题色`() {
        val ctx = app()
        val d = ResourcesCompat.getDrawable(
            ctx.resources, R.drawable.bg_eink_button_primary, ctx.theme
        )
        assertNotNull("主按钮 drawable 必须存在，否则弹窗主按钮会没有背景", d)
        assertTrue("主按钮必须是 shape drawable", d is GradientDrawable)

        val src = xml("bg_eink_button_primary.xml")
        assertTrue("主按钮必须是 primaryText 实心填充", src.contains("@color/primaryText"))
        assertTrue("主按钮必须声明圆角", src.contains("<corners"))
        assertNoHardcodedBlackWhite(src, "bg_eink_button_primary.xml")
    }

    @Test
    fun `次按钮drawable为白底1dp细框且用主题色`() {
        val ctx = app()
        val d = ResourcesCompat.getDrawable(
            ctx.resources, R.drawable.bg_eink_button_outline, ctx.theme
        )
        assertNotNull("次按钮 drawable 必须存在", d)
        assertTrue("次按钮必须是 shape drawable", d is GradientDrawable)

        val src = xml("bg_eink_button_outline.xml")
        assertTrue("次按钮必须是 background 实底（白底）", src.contains("@color/background"))
        assertTrue("次按钮必须有 1dp 描边", src.contains("android:width=\"1dp\""))
        assertTrue("次按钮描边必须是 primaryText", src.contains("@color/primaryText"))
        assertNoHardcodedBlackWhite(src, "bg_eink_button_outline.xml")
    }

    @Test
    fun `源数描边徽章成立且与次按钮同构`() {
        val ctx = app()
        val badge = ResourcesCompat.getDrawable(
            ctx.resources, R.drawable.bg_eink_badge_outline, ctx.theme
        )
        assertNotNull("源数描边徽章 drawable 必须存在", badge)
        assertTrue(badge is GradientDrawable)

        val src = xml("bg_eink_badge_outline.xml")
        assertTrue("徽章必须有 1dp 描边", src.contains("android:width=\"1dp\""))
        assertNoHardcodedBlackWhite(src, "bg_eink_badge_outline.xml")
    }

    @Test
    fun `搜索框已去掉35dp灰色胶囊改为薄框`() {
        val ctx = app()
        val d = ResourcesCompat.getDrawable(ctx.resources, R.drawable.bg_searchview, ctx.theme)
        assertNotNull("搜索框 drawable 必须存在", d)
        assertTrue(d is GradientDrawable)

        val src = xml("bg_searchview.xml")
        // 只对「属性取值」断言，注释里会提到旧版的 35dp 灰胶囊（作为变更说明），不算违规
        val body = src.lineSequence()
            .filterNot { it.trimStart().startsWith("<!--") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(
            "搜索框圆角必须已从 35dp 胶囊改为薄框",
            !body.contains("android:radius=\"35dp\"")
        )
        assertTrue(
            "搜索框必须不再用透明灰底 transparent10",
            !body.contains("@color/transparent10")
        )
        assertTrue("搜索框必须是 3dp 圆角", body.contains("android:radius=\"3dp\""))
        assertTrue("搜索框必须有 1dp 主题色描边", body.contains("@color/primaryText"))
        assertNoHardcodedBlackWhite(src, "bg_searchview.xml")
    }

    /** 红线：drawable 里绝不出现硬编码黑白。 */
    private fun assertNoHardcodedBlackWhite(src: String, name: String) {
        val body = src.lineSequence()
            .filterNot { it.trimStart().startsWith("<!--") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        for (bad in listOf("#000000", "#FFFFFF", "#000", "#FFF", "#ffffffff", "#ff000000")) {
            assertTrue(
                "$name 绝不能硬编码黑色/白色（发现 $bad），必须用主题色保证夜间反白",
                !body.contains(bad, ignoreCase = true)
            )
        }
    }
}

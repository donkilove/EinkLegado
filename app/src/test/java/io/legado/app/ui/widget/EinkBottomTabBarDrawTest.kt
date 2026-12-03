package io.legado.app.ui.widget

import android.view.View
import io.legado.app.testing.TestApplication
import io.legado.app.ui.main.MainTabRouter
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import splitties.init.injectAsAppCtx

/**
 * AC-2：验证底栏的自绘能力真的开启。
 *
 * `ViewGroup` 默认 `willNotDraw = true`，框架会直接跳过 `onDraw()`。
 * 自绘 ViewGroup 若忘记调用 `setWillNotDraw(false)`，重写的 `onDraw` 永远不执行——
 * 顶部 1dp 通栏线与选中项 2dp 下划线在屏幕上完全不出现，
 * 而所有属性检查（visibility、颜色、选中态）都正常通过，是极隐蔽的缺陷。
 *
 * 这条用可断言的 `willNotDraw` 属性直接锁死，不依赖像素渲染。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 34], application = TestApplication::class)
class EinkBottomTabBarDrawTest {

    private fun app() = RuntimeEnvironment.getApplication().also { it.injectAsAppCtx() }

    @Test
    fun `底栏必须关闭willNotDraw否则onDraw永不执行`() {
        val bar = EinkBottomTabBar(app())
        assertFalse(
            "ViewGroup 默认 willNotDraw=true 会跳过 onDraw，必须显式 setWillNotDraw(false)，" +
                "否则顶部通栏线与选中下划线全部不显示",
            bar.willNotDraw()
        )
    }

    @Test
    fun `布局inflate出的底栏同样关闭willNotDraw`() {
        val ctx = app()
        val root = View.inflate(ctx, io.legado.app.R.layout.activity_main, null)
        val bar = root.findViewById<EinkBottomTabBar>(io.legado.app.R.id.bottom_navigation_view)
        assertTrue("布局里的底栏必须存在", bar != null)
        assertFalse(
            "从 XML inflate 出来的底栏也必须关闭 willNotDraw，否则真机上线条不可见",
            bar!!.willNotDraw()
        )
    }

    @Test
    fun `充入条目后willNotDraw仍为false`() {
        val bar = EinkBottomTabBar(app()).apply {
            setItems(
                listOf(
                    EinkBottomTabBar.Item(MainTabRouter.ID_BOOKSHELF, "书架"),
                    EinkBottomTabBar.Item(MainTabRouter.ID_MY, "我的")
                )
            )
            setSelected(MainTabRouter.ID_MY)
        }
        assertFalse("setItems/setSelected 不得意外重置 willNotDraw", bar.willNotDraw())
    }
}

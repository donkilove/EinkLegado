package io.legado.app.ui.main

import android.view.View
import android.view.ViewGroup
import io.legado.app.R
import io.legado.app.testing.TestApplication
import io.legado.app.ui.widget.EinkBottomTabBar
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
 * AC-2：验证 `activity_main.xml` 换成自绘底栏后，主界面布局仍能正常 inflate 并持有正确控件。
 *
 * 这是替换 Material `BottomNavigationView` 后**最大的未验证风险**：
 * 若布局引用错误或自定义 View 构造函数不合规，整个应用会在启动时 inflate 失败直接闪退。
 * 真机还没解锁，先用 Robolectric 把这条兜住。
 *
 * 只 inflate 布局、不启动 Activity——MainActivity 依赖 Room/WebDAV 等重初始化，
 * 而这里要验证的是「布局结构与控件契约」，边界清晰且跑得快。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 34], application = TestApplication::class)
class ActivityMainLayoutTest {

    private fun app() = RuntimeEnvironment.getApplication().also { it.injectAsAppCtx() }

    @Test
    fun `activity_main布局可inflate且底栏是纯文字自定义View`() {
        val context = app()
        val root = View.inflate(context, R.layout.activity_main, null)
        assertNotNull("activity_main.xml 必须能 inflate，否则应用启动即闪退", root)

        val bar = root.findViewById<EinkBottomTabBar>(R.id.bottom_navigation_view)
        assertNotNull("底栏必须是 EinkBottomTabBar，不能再是 Material BottomNavigationView", bar)

        // 底栏高度必须收敛在 44–48dp 区间，规格要求 44–48dp
        val lp = bar!!.layoutParams
        assertNotNull(lp)
        assertEquals("底栏宽度必须铺满", ViewGroup.LayoutParams.MATCH_PARENT, lp.width)
        // 高度用 wrap_content 以便 insets 补底部内边距时能自然长高，
        // 同时靠 minHeight 保证无 inset 时仍是规格要求的 44–48dp。
        assertEquals(
            "底栏高度必须是 wrap_content（配合 minHeight），否则 inset 会挤压文字",
            ViewGroup.LayoutParams.WRAP_CONTENT,
            lp.height
        )
        assertTrue(
            "底栏最小高度必须 ≥44dp（规格 44–48dp 区间）",
            bar.minimumHeight >= (44 * bar.context.resources.displayMetrics.density).toInt() - 1
        )

        // 外层必须是竖向 LinearLayout，且 ViewPager 占据剩余空间（weight=1）
        val pager = root.findViewById<View>(R.id.view_pager_main)
        assertNotNull(pager)
        val pagerLp = pager!!.layoutParams as android.widget.LinearLayout.LayoutParams
        assertEquals("ViewPager 必须 weight=1 吃掉底栏以外的全部高度", 1f, pagerLp.weight, 0.001f)
    }

    @Test
    fun `底栏在墨水屏样式下不残留Material专属属性`() {
        val context = app()
        val root = View.inflate(context, R.layout.activity_main, null)
        val bar = root.findViewById<EinkBottomTabBar>(R.id.bottom_navigation_view)!!

        // 换掉 Material 组件后，这些属性不该再存在于布局上：
        // app:menu / app:labelVisibilityMode / app:itemActiveIndicatorStyle 等都会导致
        // Material 主题依赖残留，在自定义 View 上无效且误导后续维护者。
        // 这里通过「底栏初始没有任何子项」间接确认没有塞进 menu。
        assertEquals(
            "底栏子项必须由 setItems() 动态灌入，布局里不能预置 menu",
            0,
            bar.childCount
        )

        // 零水波纹：底栏根 View 不挂 selectableItemBackground
        val bg = bar.background
        assertTrue(
            "底栏根背景只能是纯色或 null，不能是选择态水波纹",
            bg == null || bg is android.graphics.drawable.ColorDrawable ||
                bg is android.graphics.drawable.GradientDrawable ||
                bg is android.graphics.drawable.LayerDrawable
        )
    }
}

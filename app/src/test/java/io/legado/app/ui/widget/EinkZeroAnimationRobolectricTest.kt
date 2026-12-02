package io.legado.app.ui.widget

import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.room.Room
import com.google.android.material.tabs.TabLayout
import io.legado.app.R
import io.legado.app.data.AppDatabase
import io.legado.app.data.DbProvider
import io.legado.app.lib.dialogs.AndroidAlertBuilder
import io.legado.app.testing.TestApplication
import io.legado.app.ui.book.search.SearchActivity
import io.legado.app.ui.widget.anima.RefreshProgressBar
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import splitties.init.injectAsAppCtx

/**
 * AC-2 / AC-3 / AC-4：验证墨水屏全链路去动画：
 * 1. BaseActivity 在 API 33 与 API 34 均无 NoSuchMethodError 崩溃，且 startActivity 自动注入 FLAG_ACTIVITY_NO_ANIMATION；
 * 2. RefreshProgressBar 在 isAutoLoading=true 时 onDraw 绝不循环 invalidate()，且 setSecondDurProgressWithAnim 瞬间到位；
 * 3. NoAnimTabLayout / NoAnimSwitchCompat / NoAnimCheckBox / NoAnimRadioButton 切换即时生效；
 * 4. AlertDialog 窗口动画为 R.style.Style_NoAnimation（不再误设为 0）；
 * 5. EinkPopupMenu 同窗口 Overlay 瞬现、点击回调生效并立即移除。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33, 34], application = TestApplication::class)
class EinkZeroAnimationRobolectricTest {

    private lateinit var db: AppDatabase

    @Suppress("DEPRECATION")
    @Before
    fun setUp() {
        val app = RuntimeEnvironment.getApplication()
        app.injectAsAppCtx()
        val pkgInfo = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_SIGNATURES)
        if (pkgInfo.signatures.isNullOrEmpty()) {
            pkgInfo.signatures = arrayOf(Signature(ByteArray(32) { 1 }))
            Shadows.shadowOf(app.packageManager).installPackage(pkgInfo)
        }
        AppDatabase.dbCallback.skipSeedData = true
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .addCallback(AppDatabase.dbCallback)
            .build()
        DbProvider.override(db)
    }

    @After
    fun tearDown() {
        DbProvider.reset()
        db.close()
        AppDatabase.dbCallback.skipSeedData = false
    }

    @Test
    fun `BaseActivity在API33与API34均正常启停且startActivity自动注入无动画标记`() {
        val controller = Robolectric.buildActivity(SearchActivity::class.java).setup()
        val activity = controller.get()

        activity.startActivity(Intent(activity, SearchActivity::class.java))
        val started = Shadows.shadowOf(activity).nextStartedActivity
        assertNotNull(started)
        assertTrue(
            "startActivity 必须自动附加 FLAG_ACTIVITY_NO_ANIMATION",
            (started.flags and Intent.FLAG_ACTIVITY_NO_ANIMATION) != 0
        )

        activity.finish()
        assertTrue(activity.isFinishing)
        controller.destroy()
    }

    @Test
    fun `AlertDialog在墨水屏下显式使用Style_NoAnimation而非0`() {
        val controller = Robolectric.buildActivity(SearchActivity::class.java).setup()
        val activity = controller.get()

        val dialog = AndroidAlertBuilder(activity).apply {
            setTitle("测试")
            setMessage("无动画弹窗")
        }.build()
        assertEquals(
            "windowAnimations 必须是显式 Style_NoAnimation，绝不能是 0",
            R.style.Style_NoAnimation,
            dialog.window?.attributes?.windowAnimations
        )

        controller.destroy()
    }

    @Test
    fun `RefreshProgressBar在墨水屏下不循环invalidate且进度一步到位`() {
        val app = RuntimeEnvironment.getApplication()
        val bar = RefreshProgressBar(app)
        bar.measure(
            View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(6, View.MeasureSpec.EXACTLY)
        )
        bar.layout(0, 0, 1000, 6)

        bar.isAutoLoading = true
        val shadowView = Shadows.shadowOf(bar)
        shadowView.clearWasInvalidated()
        bar.draw(Canvas())
        assertEquals("墨水屏自动加载绘制时绝不能循环 invalidate()", false, shadowView.wasInvalidated())

        bar.isAutoLoading = false
        bar.setSecondDurProgressWithAnim(80)
        assertEquals("墨水屏进度更新应一步到位不做插值", 80, bar.getSecondDurProgress())
    }

    @Test
    fun `NoAnimTabLayout与开关控件切态立即生效且触发监听`() {
        val controller = Robolectric.buildActivity(SearchActivity::class.java).setup()
        val activity = controller.get()

        val tabLayout = NoAnimTabLayout(activity)
        val t0 = tabLayout.newTab().setText("正在阅读")
        val t1 = tabLayout.newTab().setText("全部")
        tabLayout.addTab(t0)
        tabLayout.addTab(t1)

        var selectedPos = -1
        tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                selectedPos = tab.position
            }
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })

        t1.select()
        assertEquals(1, tabLayout.selectedTabPosition)
        assertEquals(1, selectedPos)

        val sw = NoAnimSwitchCompat(activity)
        sw.isChecked = true
        assertTrue(sw.isChecked)

        val cb = NoAnimCheckBox(activity)
        cb.isChecked = true
        assertTrue(cb.isChecked)

        val rb = NoAnimRadioButton(activity)
        rb.isChecked = true
        assertTrue(rb.isChecked)

        controller.destroy()
    }

    @Test
    fun `EinkPopupMenu同窗口Overlay瞬现点击回调并立即消失`() {
        val controller = Robolectric.buildActivity(SearchActivity::class.java).setup()
        val activity = controller.get()
        val root = activity.findViewById<ViewGroup>(android.R.id.content)
        val anchor = View(activity)
        root.addView(anchor, ViewGroup.LayoutParams(100, 50))

        var clickedId = -1
        EinkPopupMenu.show(anchor, R.menu.replace_rule_item) { item ->
            clickedId = item.itemId
            true
        }

        val overlay = root.findViewWithTag<ViewGroup>(EinkPopupMenu.OVERLAY_TAG)
        assertNotNull("应以同窗口 Overlay 瞬现弹出菜单", overlay)

        // 点击第一项（置顶 R.id.menu_top）
        val scroll = overlay!!.getChildAt(0) as ViewGroup
        val card = scroll.getChildAt(0) as LinearLayout
        card.getChildAt(0).performClick()

        assertEquals(R.id.menu_top, clickedId)
        assertNull("点击菜单项后 Overlay 应立即移除", root.findViewWithTag<View>(EinkPopupMenu.OVERLAY_TAG))

        // 再次打开并点击空白遮罩关闭
        EinkPopupMenu.show(anchor, R.menu.replace_rule_item) { true }
        val overlay2 = root.findViewWithTag<View>(EinkPopupMenu.OVERLAY_TAG)
        assertNotNull(overlay2)
        overlay2!!.performClick()
        assertNull("点击空白遮罩后 Overlay 应立即关闭", root.findViewWithTag<View>(EinkPopupMenu.OVERLAY_TAG))

        controller.destroy()
    }
}

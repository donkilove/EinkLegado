package io.legado.app.ui.about

import android.view.View
import androidx.recyclerview.widget.RecyclerView
import io.legado.app.R
import io.legado.app.constant.AppConst
import io.legado.app.data.AppDatabase
import io.legado.app.data.DbProvider
import io.legado.app.testing.TestApplication
import io.legado.app.ui.widget.PageBar
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import splitties.init.injectAsAppCtx
import android.content.pm.PackageInfo
import android.content.pm.Signature
import org.robolectric.Shadows.shadowOf

/**
 * 关于页改为翻页（见 docs/specs/about-page-paging.md）。
 *
 * 本页原先是 `NestedScrollView` 上下拖动，与书架/目录/阅读记录等页面的
 * 「按页切换」不一致，墨水屏上滚动还会累积残影。改为 `RecyclerView` + [PageBar]，
 * 由 [io.legado.app.ui.widget.EinkPager] 以**变高模式**分页。
 *
 * 这里钉住：
 * - AC-1 页面不再滚动，改为 RecyclerView 承载、左右滑动翻页；
 * - AC-2 条目按卡片整体划分，卡片不被拆到两页；
 * - AC-4 翻页栏不显示「上一页/下一页」按钮；
 * - AC-5 所有入口条目存在且可点击。
 *
 * 注意：`AppConst` 的 `<clinit>` 会读应用签名（`packageInfo.signatures!!`），
 * Robolectric 默认不提供，须先给本包补一个，否则静态初始化直接 NPE。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = TestApplication::class)
class AboutPagerTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication().also { it.injectAsAppCtx() }
        val info = PackageInfo().apply {
            packageName = context.packageName
            signatures = arrayOf(Signature("00"))
            // AppConst.appInfo 里有 versionName!!，不补会 NPE
            versionName = "1.0.0-test"
        }
        shadowOf(context.packageManager).installPackage(info)

        AppDatabase.dbCallback.skipSeedData = true
        db = androidx.room.Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .addCallback(AppDatabase.dbCallback)
            .build()
        DbProvider.override(db)
    }

    @After
    fun tearDown() {
        DbProvider.reset()
        AppDatabase.dbCallback.skipSeedData = false
        db.close()
    }

    private fun launch(): AboutActivity =
        Robolectric.buildActivity(AboutActivity::class.java).setup().get()

    // ------------------------------------------------------------ AC-1

    @Test
    fun `关于页使用 RecyclerView 承载且不可滚动`() {
        val activity = launch()
        val rv = activity.findViewById<RecyclerView>(R.id.recycler_view)
        assertNotNull("关于页必须有 RecyclerView", rv)
        // EinkPager 会禁用滚动，翻页只靠左右滑动
        assertFalse("RecyclerView 不应允许纵向滚动", rv.canScrollVertically(1))
        assertFalse("RecyclerView 不应允许横向滚动", rv.canScrollHorizontally(1))
        activity.finish()
    }

    @Test
    fun `原 NestedScrollView 已移除`() {
        val activity = launch()
        val root = activity.findViewById<View>(android.R.id.content)
        // 递归查找，确认页面里不再有 NestedScrollView
        assertFalse("不应再有 NestedScrollView", containsNestedScrollView(root))
        activity.finish()
    }

    private fun containsNestedScrollView(view: View): Boolean {
        if (view is androidx.core.widget.NestedScrollView) return true
        if (view is android.view.ViewGroup) {
            for (i in 0 until view.childCount) {
                if (containsNestedScrollView(view.getChildAt(i))) return true
            }
        }
        return false
    }

    // ------------------------------------------------------------ AC-2

    @Test
    fun `条目按卡片整体划分`() {
        val activity = launch()
        val rv = activity.findViewById<RecyclerView>(R.id.recycler_view)
        val adapter = rv.adapter
        assertNotNull(adapter)
        // EinkPager 只把「当前页切片」交给 adapter，因此 adapter.itemCount 是页内条目数，
        // 不是全量条目数。这里断言全量：5 个条目（Hero / 理念 / 项目 / 合规 / 脚注）。
        val total = activity.aboutItemTotalForTest()
        assertEquals("关于页应拆为 5 个条目（卡片整体不拆）", 5, total)
        activity.finish()
    }

    @Test
    fun `每种条目类型都能正常创建`() {
        val activity = launch()
        val rv = activity.findViewById<RecyclerView>(R.id.recycler_view)
        val adapter = rv.adapter!!
        val types = (0 until adapter.itemCount).map { adapter.getItemViewType(it) }
        assertEquals("条目类型应互不相同", types.size, types.toSet().size)
        activity.finish()
    }

    // ------------------------------------------------------------ AC-4

    @Test
    fun `翻页栏不显示上下页按钮`() {
        val activity = launch()
        val bar = activity.findViewById<PageBar>(R.id.page_bar)
        assertNotNull("关于页必须有 PageBar", bar)
        assertFalse("翻页栏不应显示按钮（用公用组件，纯滑动）", bar.showButtons)
        activity.finish()
    }

    // ------------------------------------------------------------ AC-5

    @Test
    fun `所有入口条目均存在`() {
        val activity = launch()
        val rv = activity.findViewById<RecyclerView>(R.id.recycler_view)

        // EinkPager 一次只交付当前页切片，需逐页翻过去才能见到全部入口
        val ids = listOf(
            R.id.row_repo, R.id.row_releases, R.id.row_update_log, R.id.row_contributors,
            R.id.row_crash_log, R.id.row_license, R.id.row_privacy, R.id.row_disclaimer
        )
        val seen = mutableSetOf<Int>()
        val total = activity.aboutItemTotalForTest()
        for (page in 0 until maxOf(total, 1)) {
            activity.aboutMoveToPageForTest(page)
            rv.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
            )
            rv.layout(0, 0, 1080, 1920)
            ids.forEach { id ->
                if (activity.findViewById<View>(id) != null) seen += id
            }
        }

        assertEquals(
            "8 个入口应全部存在，实际命中 ${seen.size} 个：缺少 ${
                ids.filter { it !in seen }.joinToString { activity.resources.getResourceEntryName(it) }
            }",
            8,
            seen.size
        )
        activity.finish()
    }

    @Test
    fun `品牌名与版本号区域存在`() {
        val activity = launch()
        val rv = activity.findViewById<RecyclerView>(R.id.recycler_view)
        rv.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
        )
        rv.layout(0, 0, 1080, 1920)

        assertNotNull("品牌名应存在", activity.findViewById<View>(R.id.tv_brand_name))
        assertNotNull("版本号 pill 应存在", activity.findViewById<View>(R.id.tv_version_pill))
        activity.finish()
    }
}

package io.legado.app.ui.book.search

import android.content.pm.PackageManager
import android.content.pm.Signature
import android.view.View
import android.widget.TextView
import androidx.appcompat.widget.SearchView
import androidx.core.view.isVisible
import androidx.room.Room
import io.legado.app.R
import io.legado.app.data.AppDatabase
import io.legado.app.data.DbProvider
import io.legado.app.testing.TestApplication
import io.legado.app.ui.widget.TitleBar
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
 * AC-2 / AC-3 / AC-4 / AC-5：验证搜索页在独立 Activity 与底栏 Tab 两种模式下的返回键与焦点行为。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = TestApplication::class)
class SearchBackRobolectricTest {

    private lateinit var db: AppDatabase

    @Suppress("DEPRECATION")
    @Before
    fun setUp() {
        val app = RuntimeEnvironment.getApplication()
        app.injectAsAppCtx()
        // 补齐 Robolectric 默认缺失的签名，避免 AppConst.sha256Signature NPE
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
    fun `独立SearchActivity在搜索框持有焦点时按系统返回键直接退出不死循环`() {
        val controller = Robolectric.buildActivity(SearchActivity::class.java).setup()
        val activity = controller.get()

        val fragment = activity.supportFragmentManager
            .findFragmentById(R.id.search_fragment_container) as? SearchFragment
        assertNotNull("SearchActivity 应托管 SearchFragment", fragment)

        val titleBar = fragment!!.requireView().findViewById<TitleBar>(R.id.title_bar)
        assertNotNull("独立模式应显示左上角返回图标", titleBar.toolbar.navigationIcon)

        val searchView = titleBar.findViewById<SearchView>(R.id.search_view)
        val searchText = searchView.findViewById<TextView>(androidx.appcompat.R.id.search_src_text)
        searchText.requestFocus()
        assertTrue("前提：搜索框此时持有焦点", searchView.hasFocus())

        // 触发系统返回键：旧版 override fun finish() 会卡死不退出，新版必须直接 finish()！
        activity.onBackPressedDispatcher.onBackPressed()
        assertTrue("系统返回键必须能直接关闭独立 SearchActivity", activity.isFinishing)

        controller.destroy()
    }

    @Test
    fun `底栏Tab模式下无左上角返回箭头，handleBack按结果态回历史态再交由宿主切书架`() {
        val controller = Robolectric.buildActivity(SearchActivity::class.java).setup()
        val activity = controller.get()

        // 在宿主中挂载一个非独立（Tab 模式）的 SearchFragment 实例验证行为
        val tabFragment = SearchFragment(position = 1)
        activity.supportFragmentManager.beginTransaction()
            .replace(R.id.search_fragment_container, tabFragment)
            .commitNow()

        assertEquals(1, tabFragment.position)
        val root = tabFragment.requireView()
        val titleBar = root.findViewById<TitleBar>(R.id.title_bar)
        assertNull("底栏 Tab 模式不应显示多余的左上角返回箭头", titleBar.toolbar.navigationIcon)

        val inputHelp = root.findViewById<View>(R.id.ll_input_help)
        assertTrue("初始进入底栏搜索 Tab 应显示搜索历史视图", inputHelp.isVisible)

        // 1. 已在历史视图时按系统返回：返回 false，交由 MainActivity 切回书架 Tab
        assertFalse("历史视图下 handleBack 应交由 MainActivity 切回书架", tabFragment.handleBack())

        // 2. 模拟切入搜索结果视图（llInputHelp 隐藏）后按系统返回：先退回历史视图并消费事件
        inputHelp.visibility = View.GONE
        assertTrue("搜索结果态下按返回应先退回搜索历史", tabFragment.handleBack())
        assertTrue("退回后搜索历史视图应重新可见", inputHelp.isVisible)

        // 3. 再次按返回：交由 MainActivity 切回书架
        assertFalse("再次按返回应交由 MainActivity 切回书架", tabFragment.handleBack())

        // 4. 切离 Tab 清理焦点不抛异常
        tabFragment.onTabUnselected()

        controller.destroy()
    }
}

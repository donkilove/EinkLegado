@file:Suppress("DEPRECATION")

package io.legado.app.ui.main

import android.content.Intent
import android.os.Bundle
import android.text.format.DateUtils
import android.view.ViewGroup
import androidx.activity.addCallback
import androidx.activity.viewModels
import androidx.core.view.get
import androidx.core.view.postDelayed
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.FragmentStatePagerAdapter
import androidx.lifecycle.lifecycleScope
import androidx.viewpager.widget.ViewPager
import io.legado.app.BuildConfig
import io.legado.app.R
import io.legado.app.base.VMBaseActivity
import io.legado.app.constant.AppConst.appInfo
import io.legado.app.constant.EventBus
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.databinding.ActivityMainBinding
import io.legado.app.databinding.DialogEditTextBinding
import io.legado.app.help.AppWebDav
import io.legado.app.help.LifecycleHelp
import io.legado.app.help.book.BookHelp
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.LocalConfig
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.theme.primaryColor
import io.legado.app.service.BaseReadAloudService
import io.legado.app.ui.about.CrashLogsDialog
import io.legado.app.ui.association.ImportBookSourceDialog
import io.legado.app.ui.association.ImportReplaceRuleDialog
import io.legado.app.ui.association.ImportRssSourceDialog
import io.legado.app.ui.book.read.ReadBookActivity
import io.legado.app.ui.book.search.SearchFragment
import io.legado.app.ui.main.bookshelf.BaseBookshelfFragment
import io.legado.app.ui.main.bookshelf.style1.BookshelfFragment1
import io.legado.app.ui.main.explore.ExploreFragment
import io.legado.app.ui.main.my.MyFragment
import io.legado.app.ui.main.rss.RssFragment
import io.legado.app.ui.widget.EinkBottomTabBar
import io.legado.app.ui.widget.dialog.TextDialog
import io.legado.app.ui.widget.text.BadgeView
import io.legado.app.utils.isCreated
import io.legado.app.utils.navigationBarHeight
import io.legado.app.utils.observeEvent
import io.legado.app.utils.setEdgeEffectColor
import io.legado.app.utils.setOnApplyWindowInsetsListenerCompat
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.viewbindingdelegate.viewBinding
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import splitties.views.bottomPadding
import kotlin.coroutines.resume
import io.legado.app.help.update.AppUpdate
import io.legado.app.ui.about.UpdateDialog
import io.legado.app.ui.association.ImportDictRuleDialog
import io.legado.app.ui.association.ImportHttpTtsDialog
import io.legado.app.ui.association.ImportTxtTocRuleDialog
import io.legado.app.utils.StringUtils
import io.legado.app.utils.clearClip
import io.legado.app.utils.getClipText
import io.legado.app.utils.getPrefBoolean
import kotlin.time.Duration.Companion.hours

/**
 * 主界面
 */
@Suppress("PrivatePropertyName")
class MainActivity : VMBaseActivity<ActivityMainBinding, MainViewModel>(),
    MainViewModel.CallBack {

    override val binding by viewBinding(ActivityMainBinding::inflate)
    override val viewModel by viewModels<MainViewModel>()
    private val idBookshelf = MainTabRouter.ID_BOOKSHELF
    private val idBookshelf1 = MainTabRouter.ID_BOOKSHELF_1
    private val idExplore = MainTabRouter.ID_EXPLORE
    private val idRss = MainTabRouter.ID_RSS
    private val idMy = MainTabRouter.ID_MY
    private val idSearch = MainTabRouter.ID_SEARCH
    private var exitTime: Long = 0
    private var bookshelfReselected: Long = 0
    private var exploreReselected: Long = 0
    private var pagePosition = 0
    private var currentLogicalId = MainTabRouter.ID_BOOKSHELF

    companion object {
        /**
         * recreate() 前所在的标签页。
         * 存放在伴生对象里，因为 Activity 实例会被销毁重建，成员变量无法跨越。
         */
        private var pendingPageForRecreate = -1
    }
    private val fragmentMap = hashMapOf<Int, Fragment>()
    private var bottomMenuCount = 4
    private val EXIT_INTERVAL = 2000L
    private val realPositions = mutableListOf(idBookshelf, idSearch, idExplore, idRss, idMy)
    private val adapter by lazy {
        TabFragmentPageAdapter(supportFragmentManager)
    }
    private var onUpBooksBadgeView: BadgeView? = null

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        upBottomMenu()
        initView()
        upHomePage()
        // 因同步等原因重建界面时，回到重建前的标签页而不是书架。
        // 用 post 延后到 ViewPager 完成布局后再设置，否则会被后续的状态恢复覆盖。
        val isRecreating = pendingPageForRecreate >= 0
        if (isRecreating) {
            val target = pendingPageForRecreate.coerceIn(0, (bottomMenuCount - 1).coerceAtLeast(0))
            pendingPageForRecreate = -1
            binding.viewPagerMain.post {
                binding.viewPagerMain.setCurrentItem(target, false)
                pagePosition = target
                currentLogicalId = realPositions.getOrElse(target) { idBookshelf }
            }
        } else if (savedInstanceState == null &&
            intent?.action == Intent.ACTION_MAIN &&
            getPrefBoolean(PreferKey.defaultToRead) &&
            appDb.bookDao.lastReadBook != null
        ) {
            // 墨水屏移除启动页后，在主界面冷启动时承接「启动时打开上次阅读」
            startActivity<ReadBookActivity>()
        }
        onBackPressedDispatcher.addCallback(this) {
            val logicalId = realPositions.getOrNull(pagePosition) ?: idBookshelf
            when {
                pagePosition != 0 && logicalId == idMy -> {
                    // 「我的」页面：还停在二级页就先退回上级；已在根页则走下面的退出逻辑，绝不切到书架
                    val myPage = fragmentMap[idMy] as? MyFragment
                    if (myPage?.handleBack() == true) {
                        return@addCallback
                    }
                }

                pagePosition != 0 && logicalId == idSearch -> {
                    // 「搜索」标签页：正展示搜索结果时先退回搜索历史；已在历史页则切回书架
                    val searchPage = fragmentMap[idSearch] as? SearchFragment
                    if (searchPage?.handleBack() == true) {
                        return@addCallback
                    }
                    binding.viewPagerMain.currentItem = 0
                    return@addCallback
                }

                pagePosition != 0 -> {
                    binding.viewPagerMain.currentItem = 0
                    return@addCallback
                }
            }
            if (System.currentTimeMillis() - exitTime > EXIT_INTERVAL) {
                toastOnUi(R.string.double_click_exit)
                exitTime = System.currentTimeMillis()
            } else {
                if (BaseReadAloudService.pause) {
                    finish()
                } else {
                    moveTaskToBack(true)
                }
            }
        }
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)
        lifecycleScope.launch {
            //隐私协议
            if (!privacyPolicy()) return@launch
            //版本更新
            upVersion()
            //设置本地密码
            setLocalPassword()
            notifyAppCrash()
            //设置回调
            viewModel.setActivityCallback(this@MainActivity)
            //自动更新书源
            binding.viewPagerMain.postDelayed(1000) {
                viewModel.ruleSubsUp()
            }
            readShibboleth(1500)
            //自动更新书籍
            val isAutoRefreshedBook = savedInstanceState?.getBoolean("isAutoRefreshedBook") ?: false
            if (AppConfig.autoRefreshBook && !isAutoRefreshedBook) {
                binding.viewPagerMain.postDelayed(2000) {
                    viewModel.upAllBookToc()
                }
            }
            binding.viewPagerMain.postDelayed(3000) {
                viewModel.postLoad()
            }
        }
    }

    private fun onNavigationItemSelected(item: EinkBottomTabBar.Item): Boolean = binding.run {
        val targetIndex = realPositions.indexOf(item.id)
        if (targetIndex >= 0) {
            viewPagerMain.setCurrentItem(targetIndex, false)
        }
        return false
    }

    private fun onNavigationItemReselected(item: EinkBottomTabBar.Item) {
        when (item.id) {
            idBookshelf -> {
                if (System.currentTimeMillis() - bookshelfReselected > 300) {
                    bookshelfReselected = System.currentTimeMillis()
                } else {
                    (fragmentMap[getFragmentId(0)] as? BaseBookshelfFragment)?.gotoTop()
                }
            }

            idSearch -> {
                // 再次点击底栏「搜索」时，若停在搜索结果页则回到搜索历史输入态
                (fragmentMap[idSearch] as? SearchFragment)?.handleBack()
            }

            idExplore -> {
                if (System.currentTimeMillis() - exploreReselected > 300) {
                    exploreReselected = System.currentTimeMillis()
                } else {
                    (fragmentMap[1] as? ExploreFragment)?.compressExplore()
                }
            }

            idMy -> {
                // 墨水屏专属：再次点击「我的」回到根页
                (fragmentMap[idMy] as? MyFragment)?.resetToRoot()
            }
        }
    }

    /**
     * 同步 v2：静默对齐所有书的阅读进度，有变化时提示一句
     */
    private fun syncBookProgressSilently() {
        if (!AppConfig.syncBookProgress) return
        lifecycleScope.launch {
            val outcome = withContext(IO) {
                AppWebDav.downloadAllBookProgress()
            }
            // 这里是隐式触发（切到书架），只在真有变化时提示；
            // 失败/未配置等情况由用户主动点「同步」时再提示，避免打扰。
            if (outcome.completed && outcome.hasChanges) {
                toastOnUi(AppWebDav.formatMessage(this@MainActivity, outcome))
            }
        }
    }

    private fun initView() = binding.run {
        viewPagerMain.setEdgeEffectColor(primaryColor)
        viewPagerMain.offscreenPageLimit = 4
        viewPagerMain.adapter = adapter
        viewPagerMain.addOnPageChangeListener(PageChangeCallback())
        bottomNavigationView.onItemSelected = { onNavigationItemSelected(it) }
        bottomNavigationView.onItemReselected = { onNavigationItemReselected(it) }
        if (AppConfig.isEInkMode) {
            bottomNavigationView.setBackgroundResource(R.drawable.bg_eink_border_top)
        }
        bottomNavigationView.setOnApplyWindowInsetsListenerCompat { view, windowInsets ->
            val height = windowInsets.navigationBarHeight
            view.bottomPadding = height
            windowInsets.inset(0, 0, 0, height)
        }
        // 墨水屏：外层 ViewPager 会先吞掉水平滑动，内层书架收不到，
        // 因此在这里接住手势再转发给当前分组的书列表做翻页。
        viewPagerMain.onHorizontalSwipe = { direction ->
            when (realPositions.getOrNull(viewPagerMain.currentItem)) {
                idBookshelf -> (fragmentMap[getFragmentId(0)] as? BookshelfFragment1)?.handleSwipe(direction)
                idSearch -> (fragmentMap[idSearch] as? SearchFragment)?.onSwipePage(direction)
            }
        }
    }

    /**
     * 用户隐私与协议
     */
    private suspend fun privacyPolicy(): Boolean = suspendCancellableCoroutine sc@{ block ->
        if (LocalConfig.privacyPolicyOk) {
            block.resume(true)
            return@sc
        }
        val privacyPolicy = String(assets.open("privacyPolicy.md").readBytes())
        alert(getString(R.string.privacy_policy), privacyPolicy) {
            positiveButton(R.string.agree) {
                LocalConfig.privacyPolicyOk = true
                block.resume(true)
            }
            negativeButton(R.string.refuse) {
                finish()
                block.resume(false)
            }
        }
    }

    /**
     * 版本更新日志
     */
    private suspend fun upVersion() = suspendCancellableCoroutine sc@{ block ->
        if (LocalConfig.versionCode == appInfo.versionCode) {
            if (AppConfig.autoUpdateVariant) {
                if (LocalConfig.lastCheckUpdate + 24.hours.inWholeMilliseconds < System.currentTimeMillis()) {
                    AppUpdate.giteeUpdate.check(lifecycleScope)
                        .onSuccess {
                            showDialogFragment(
                                UpdateDialog(it)
                            )
                        }
                    LocalConfig.lastCheckUpdate = System.currentTimeMillis()
                }
            }
            block.resume(null)
            return@sc
        }
        LocalConfig.versionCode = appInfo.versionCode
        // 墨水屏：首次安装不再弹帮助文档。这条路径不在「我的」页面的帮助入口里，
        // 之前只删了入口，首次引导仍会弹出来。
        if (LocalConfig.isFirstOpenApp && !AppConfig.isEInkMode) {
            val help = String(assets.open("web/help/md/appHelp.md").readBytes())
            val dialog = TextDialog(getString(R.string.help), help, TextDialog.Mode.MD)
            dialog.setOnDismissListener {
                block.resume(null)
            }
            showDialogFragment(dialog)
        } else if (!BuildConfig.DEBUG && !AppConfig.isEInkMode) {
            val log = String(assets.open("updateLog.md").readBytes())
            val dialog = TextDialog(getString(R.string.update_log), log, TextDialog.Mode.MD)
            dialog.setOnDismissListener {
                block.resume(null)
            }
            showDialogFragment(dialog)
        } else {
            block.resume(null)
        }
    }

    /**
     * 设置本地密码
     */
    private suspend fun setLocalPassword() = suspendCancellableCoroutine sc@{ block ->
        if (LocalConfig.password != null) {
            block.resume(null)
            return@sc
        }
        alert(R.string.set_local_password, R.string.set_local_password_summary) {
            val editTextBinding = DialogEditTextBinding.inflate(layoutInflater).apply {
                editView.hint = "password"
            }
            customView {
                editTextBinding.root
            }
            onDismiss {
                block.resume(null)
            }
            okButton {
                LocalConfig.password = editTextBinding.editView.text.toString()
            }
            cancelButton {
                LocalConfig.password = ""
            }
        }
    }

    private fun notifyAppCrash() {
        if (!LocalConfig.appCrash || BuildConfig.DEBUG) {
            return
        }
        LocalConfig.appCrash = false
        alert(getString(R.string.draw), "检测到阅读发生了崩溃，是否打开崩溃日志以便报告问题？") {
            yesButton {
                showDialogFragment<CrashLogsDialog>()
            }
            noButton()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (AppConfig.autoRefreshBook) {
            outState.putBoolean("isAutoRefreshedBook", true)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        Coroutine.async {
            BookHelp.clearInvalidCache()
        }
    }

    /**
     * 如果重启太快fragment不会重建,这里更新一下书架的排序
     */
    override fun recreate() {
        (fragmentMap[getFragmentId(0)] as? BaseBookshelfFragment)?.run {
            upSort()
        }
        // 记住当前标签页。recreate 会销毁重建 Activity，ViewPager 默认回到第 0 页（书架），
        // 导致用户在「我的」页面触发一次同步重建后，后续从任何设置页返回都落在书架。
        // 用 pagePosition 而不是 binding.currentItem：重建常在界面不可见时发生，读 View 不可靠。
        pendingPageForRecreate = pagePosition
        super.recreate()
    }

    override fun observeLiveBus() {
        viewModel.onUpBooksLiveData.observe(this) {
            // 底栏项数变化会重建子 View，徽章可能是 null，这里就地补建
            val badge = onUpBooksBadgeView ?: binding.bottomNavigationView.addBadgeView(0)
            onUpBooksBadgeView = badge
            badge?.setBadgeCount(it)
        }
        observeEvent<String>(EventBus.RECREATE) {
            recreate()
        }
        observeEvent<Boolean>(EventBus.NOTIFY_MAIN) {
            binding.apply {
                if (it) {
                    onUpBooksBadgeView = null
                }
                upBottomMenu()
                if (it) {
                    viewPagerMain.setCurrentItem(bottomMenuCount - 1, false)
                }
            }
        }
        observeEvent<String>(PreferKey.threadCount) {
            viewModel.upPool()
        }
    }

    private fun upBottomMenu() {
        val showDiscovery = AppConfig.showDiscovery
        val showRss = AppConfig.showRSS
        val showSearch = AppConfig.showSearchPage
        val newPositions = MainTabRouter.buildPositions(
            showSearch = showSearch,
            showDiscovery = showDiscovery,
            showRss = showRss
        )
        realPositions.clear()
        realPositions.addAll(newPositions)
        bottomMenuCount = realPositions.size

        // 项数变化会重建全部子 View，未读徽章引用随之失效，必须置空等待下次 observe 重建。
        onUpBooksBadgeView = null
        binding.bottomNavigationView.setItems(
            realPositions.map { id ->
                EinkBottomTabBar.Item(id, bottomTabTitle(id))
            }
        )
        // 选中态跟随当前页，而不是跟随点击——配置变化重建时也要落在正确的一项上
        binding.bottomNavigationView.setSelected(realPositions.getOrNull(pagePosition) ?: idBookshelf)

        if (pagePosition >= bottomMenuCount) {
            pagePosition = 0
            currentLogicalId = idBookshelf
            binding.viewPagerMain.setCurrentItem(0, false)
        }
        adapter.notifyDataSetChanged()
    }

    /** 逻辑页 id → 底栏显示文字。集中一处，避免标题在多个调用点各写一遍。 */
    private fun bottomTabTitle(logicalId: Int): String = when (logicalId) {
        idBookshelf -> getString(R.string.bookshelf)
        idSearch -> getString(R.string.search)
        idExplore -> getString(R.string.discovery)
        idRss -> getString(R.string.rss)
        idMy -> getString(R.string.my)
        else -> ""
    }

    private fun upHomePage() {
        when (AppConfig.defaultHomePage) {
            "bookshelf" -> {}
            "explore" -> if (AppConfig.showDiscovery) {
                binding.viewPagerMain.setCurrentItem(realPositions.indexOf(idExplore), false)
            }

            "rss" -> if (AppConfig.showRSS) {
                binding.viewPagerMain.setCurrentItem(realPositions.indexOf(idRss), false)
            }

            "my" -> binding.viewPagerMain.setCurrentItem(realPositions.indexOf(idMy), false)
        }
    }

    private fun getFragmentId(position: Int): Int {
        val id = realPositions.getOrElse(position) { idBookshelf }
        return MainTabRouter.fragmentIdOf(id)
    }

    private inner class PageChangeCallback : ViewPager.SimpleOnPageChangeListener() {

        override fun onPageSelected(position: Int) {
            val prevLogicalId = currentLogicalId
            val nextLogicalId = realPositions.getOrElse(position) { idBookshelf }
            pagePosition = position
            currentLogicalId = nextLogicalId

            if (prevLogicalId == idSearch && nextLogicalId != idSearch) {
                (fragmentMap[idSearch] as? SearchFragment)?.onTabUnselected()
            }

            binding.bottomNavigationView.setSelected(nextLogicalId)
            // 墨水屏专属：进入「我的」时回到根页，避免滞留在二级设置页
            if (nextLogicalId == idMy) {
                (fragmentMap[idMy] as? MyFragment)?.resetToRoot()
            }
            // 同步 v2：切到书架时对齐一次云端进度
            if (nextLogicalId == idBookshelf) {
                syncBookProgressSilently()
            }
        }

    }

    @Suppress("DEPRECATION")
    private inner class TabFragmentPageAdapter(fm: FragmentManager) :
        FragmentStatePagerAdapter(fm, BEHAVIOR_RESUME_ONLY_CURRENT_FRAGMENT) {

        private fun getId(position: Int): Int {
            return getFragmentId(position)
        }

        override fun getItemPosition(any: Any): Int {
            val position = (any as MainFragmentInterface).position
                ?: return POSITION_NONE
            val fragmentId = getId(position)
            if ((fragmentId == idBookshelf1 && any is BookshelfFragment1)
                || (fragmentId == idSearch && any is SearchFragment)
                || (fragmentId == idExplore && any is ExploreFragment)
                || (fragmentId == idRss && any is RssFragment)
                || (fragmentId == idMy && any is MyFragment)
            ) {
                return POSITION_UNCHANGED
            }
            return POSITION_NONE
        }

        override fun getItem(position: Int): Fragment {
            return when (getId(position)) {
                idBookshelf1 -> BookshelfFragment1(position)
                idSearch -> SearchFragment(position)
                idExplore -> ExploreFragment(position)
                idRss -> RssFragment(position)
                else -> MyFragment(position)
            }
        }

        override fun getCount(): Int {
            return bottomMenuCount
        }

        override fun instantiateItem(container: ViewGroup, position: Int): Any {
            var fragment = super.instantiateItem(container, position) as Fragment
            if (fragment.isCreated && getItemPosition(fragment) == POSITION_NONE) {
                destroyItem(container, position, fragment)
                fragment = super.instantiateItem(container, position) as Fragment
            }
            fragmentMap[getId(position)] = fragment
            return fragment
        }

    }

    override fun openImportUi(type:Int, source: String) {
        when (type) {
            0 -> showDialogFragment(
                ImportBookSourceDialog(source)
            )
            1 -> showDialogFragment(
                ImportRssSourceDialog(source)
            )
            2 -> showDialogFragment(
                ImportReplaceRuleDialog(source)
            )
        }
    }

    /**
     * 读取导入口令
     */
    fun readShibboleth(delay: Long) {
        binding.viewPagerMain.postDelayed(delay) {
            val text = this@MainActivity.getClipText()
            if (!text.isNullOrBlank()) {
                if ("#L:" in text) {
                    this@MainActivity.clearClip() //清理一下防重复
                    val (url, type, customWord) = StringUtils.unShibboleth(text)
                    when(type) {
                        StringUtils.BOOK_SOURCE ->
                            showDialogFragment(ImportBookSourceDialog(url))
                        StringUtils.RSS_SOURCE ->
                            showDialogFragment(ImportRssSourceDialog(url))
                        StringUtils.DICT_RULE ->
                            showDialogFragment(ImportDictRuleDialog(url))
                        StringUtils.REPLACE_RULE ->
                            showDialogFragment(ImportReplaceRuleDialog(url))
                        StringUtils.TOC_RULE ->
                            showDialogFragment(ImportTxtTocRuleDialog(url))
                        StringUtils.TTS_RULE ->
                            showDialogFragment(ImportHttpTtsDialog(url))
                        else -> showDialogFragment(ImportHttpTtsDialog(url))
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (LifecycleHelp.activitySize() == 1) {
            readShibboleth(500)
        }
    }

}

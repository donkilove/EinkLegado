package io.legado.app.ui.book.search

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.View.GONE
import android.view.View.VISIBLE
import android.widget.TextView
import androidx.appcompat.widget.SearchView
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.flexbox.FlexboxLayoutManager
import io.legado.app.R
import io.legado.app.base.VMBaseFragment
import io.legado.app.constant.AppLog
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.SearchBook
import io.legado.app.data.entities.SearchKeyword
import io.legado.app.databinding.FragmentBookSearchBinding
import io.legado.app.lib.dialogs.alert
import io.legado.app.lib.theme.Selector
import io.legado.app.lib.theme.accentColor
import io.legado.app.lib.theme.backgroundColor
import io.legado.app.lib.theme.primaryColor
import io.legado.app.lib.theme.primaryTextColor
import io.legado.app.ui.about.AppLogDialog
import io.legado.app.ui.book.info.BookInfoActivity
import io.legado.app.ui.book.source.manage.BookSourceActivity
import io.legado.app.ui.main.MainFragmentInterface
import io.legado.app.utils.ColorUtils
import io.legado.app.utils.applyNavigationBarMargin
import io.legado.app.utils.applyNavigationBarPadding
import io.legado.app.utils.applyTint
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.gone
import io.legado.app.utils.hideSoftInput
import io.legado.app.utils.invisible
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.setEdgeEffectColor
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.startActivity
import io.legado.app.utils.transaction
import io.legado.app.utils.viewbindingdelegate.viewBinding
import io.legado.app.utils.visible
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import splitties.init.appCtx
import kotlin.math.abs

/**
 * 公共搜索界面 Fragment：
 * - 在 `MainActivity` 中作为底栏「搜索」Tab 运行（`standalone = false`），底栏常驻、不显示左上角返回箭头；
 * - 在 `SearchActivity` 中作为独立页面运行（`standalone = true`），显示返回箭头并响应带关键字跳转。
 */
class SearchFragment() : VMBaseFragment<SearchViewModel>(R.layout.fragment_book_search),
    MainFragmentInterface,
    BookAdapter.CallBack,
    HistoryKeyAdapter.CallBack,
    SearchScopeDialog.Callback,
    SearchAdapter.CallBack {

    constructor(position: Int) : this() {
        arguments = bundleOf(
            ARG_POSITION to position,
            ARG_STANDALONE to false
        )
    }

    companion object {
        private const val ARG_POSITION = "position"
        private const val ARG_STANDALONE = "standalone"
        private const val ARG_KEY = "key"
        private const val ARG_SEARCH_SCOPE = "searchScope"
        private const val DYNAMIC_GROUP_ITEM_ID_BASE = 0x20000

        fun newStandalone(key: String?, searchScope: String? = null): SearchFragment {
            return SearchFragment().apply {
                arguments = bundleOf(
                    ARG_STANDALONE to true,
                    ARG_KEY to key,
                    ARG_SEARCH_SCOPE to searchScope
                )
            }
        }
    }

    override val position: Int?
        get() = arguments?.takeIf { it.containsKey(ARG_POSITION) }?.getInt(ARG_POSITION)

    private val isStandalone: Boolean
        get() = arguments?.getBoolean(ARG_STANDALONE, false) ?: false

    override val viewModel by viewModels<SearchViewModel>()
    private val binding by viewBinding(FragmentBookSearchBinding::bind)

    private lateinit var adapter: SearchAdapter
    private lateinit var bookAdapter: BookAdapter
    private lateinit var historyKeyAdapter: HistoryKeyAdapter
    private var pager: io.legado.app.ui.widget.EinkPager<SearchBook>? = null

    private val searchView: SearchView
        get() = binding.titleBar.findViewById(R.id.search_view)

    private var groups: List<String>? = null
    private var historyFlowJob: Job? = null
    private var booksFlowJob: Job? = null
    private var precisionSearchMenuItem: MenuItem? = null
    private var isManualStopSearch = false

    /** 停止/继续按钮对应的菜单项（actionLayout 方案，与书架「同步」按钮一致）。 */
    private var startStopMenuItem: MenuItem? = null

    /** 按钮当前是否应显示；菜单重建时用它恢复状态。 */
    private var startStopVisible = false

    /** 按钮当前文案（「停止」或「继续」）。 */
    private var startStopText: CharSequence? = null

    /**
     * 本轮是否真的发起过搜索。
     *
     * 用于区分「搜完了、还有来源没搜完」与「页面刚打开、什么都没搜」这两种
     * `isSearchLiveData == false` 的情形——后者不该显示「继续」按钮，
     * 但 `SearchViewModel.hasMore` 默认是 true，只看它会导致误显示。
     */
    private var hasSearched = false

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        binding.llInputHelp.setBackgroundColor(backgroundColor)
        initToolbar()
        initRecyclerView()
        initSearchView()
        initOtherView()
        initData()
        if (isStandalone) {
            applySearchIntent(
                arguments?.getString(ARG_KEY),
                arguments?.getString(ARG_SEARCH_SCOPE)
            )
        }
    }

    private fun initToolbar() {
        setSupportToolbar(binding.titleBar.toolbar)
        if (isStandalone) {
            val inkColor = ContextCompat.getColor(requireContext(), R.color.primaryText)
            val backIcon = ContextCompat.getDrawable(requireContext(), R.drawable.ic_arrow_back)?.mutate()
            backIcon?.setTint(inkColor)
            binding.titleBar.toolbar.navigationIcon = backIcon
            binding.titleBar.toolbar.setNavigationOnClickListener {
                requireActivity().onBackPressedDispatcher.onBackPressed()
            }
        } else {
            binding.titleBar.toolbar.navigationIcon = null
            binding.titleBar.toolbar.setNavigationOnClickListener(null)
        }
    }

    override fun onCompatCreateOptionsMenu(menu: Menu) {
        menuInflater.inflate(R.menu.book_search, menu)
        precisionSearchMenuItem = menu.findItem(R.id.menu_precision_search)
        precisionSearchMenuItem?.isChecked = getPrefBoolean(PreferKey.precisionSearch)
        upScopeMenu(menu)

        // 停止/继续按钮做成 Toolbar 的 action，与书架「同步」按钮同一套做法。
        // 交给 Toolbar 排版，垂直位置自动与同属 Toolbar 的搜索框对齐；
        // actionLayout 是自定义 View，不会触发 onOptionsItemSelected，故直接挂监听。
        startStopMenuItem = menu.findItem(R.id.menu_start_stop)
        startStopMenuItem?.actionView?.setOnClickListener { onStartStopClicked() }
        // 菜单每次重建都要把显隐恢复成当前状态，否则会闪一下再消失
        startStopMenuItem?.isVisible = startStopVisible
        updateActionViewState()
    }

    override fun onCompatOptionsItemSelected(item: MenuItem) {
        when (item.itemId) {
            R.id.menu_precision_search -> {
                putPrefBoolean(
                    PreferKey.precisionSearch,
                    !getPrefBoolean(PreferKey.precisionSearch)
                )
                precisionSearchMenuItem?.isChecked = getPrefBoolean(PreferKey.precisionSearch)
                searchView.query?.toString()?.trim()?.let {
                    if (it.isNotEmpty()) {
                        searchView.setQuery(it, true)
                    }
                }
            }

            R.id.menu_search_scope -> alertSearchScope()
            R.id.menu_source_manage -> startActivity<BookSourceActivity>()
            R.id.menu_log -> showDialogFragment(AppLogDialog())
            R.id.menu_1 -> viewModel.searchScope.update("")
            else -> {
                if (item.groupId == R.id.menu_group_1) {
                    viewModel.searchScope.remove(item.title.toString())
                } else if (item.groupId == R.id.menu_group_2) {
                    viewModel.searchScope.update(item.title.toString())
                }
            }
        }
    }

    private fun upScopeMenu(targetMenu: Menu = binding.titleBar.menu) {
        targetMenu.transaction {
            targetMenu.removeGroup(R.id.menu_group_1)
            targetMenu.removeGroup(R.id.menu_group_2)
            var hasChecked = false
            var dynamicId = DYNAMIC_GROUP_ITEM_ID_BASE
            val searchScopeNames = viewModel.searchScope.displayNames
            if (viewModel.searchScope.isSource()) {
                targetMenu.add(R.id.menu_group_1, dynamicId++, Menu.NONE, searchScopeNames.first())
                    .apply {
                        isChecked = true
                        hasChecked = true
                    }
            }
            val allSourceMenu = targetMenu.add(
                R.id.menu_group_2,
                R.id.menu_1,
                Menu.NONE,
                getString(R.string.all_source)
            ).apply {
                if (searchScopeNames.isEmpty()) {
                    isChecked = true
                    hasChecked = true
                }
            }
            groups?.forEach {
                if (searchScopeNames.contains(it)) {
                    targetMenu.add(R.id.menu_group_1, dynamicId++, Menu.NONE, it).apply {
                        isChecked = true
                        hasChecked = true
                    }
                } else {
                    targetMenu.add(R.id.menu_group_2, dynamicId++, Menu.NONE, it)
                }
            }
            if (!hasChecked) {
                viewModel.searchScope.update("")
                allSourceMenu.isChecked = true
            }
            targetMenu.setGroupCheckable(R.id.menu_group_1, true, false)
            targetMenu.setGroupCheckable(R.id.menu_group_2, true, true)
        }
        binding.titleBar.refreshEInkOverflow()
    }

    private fun initSearchView() {
        searchView.applyTint(ContextCompat.getColor(requireContext(), R.color.primaryText))
        searchView.isSubmitButtonEnabled = false
        searchView.queryHint = getString(R.string.search_book_key)
        searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String): Boolean {
                searchView.clearFocus()
                view?.hideSoftInput()
                query.trim().let { searchKey ->
                    isManualStopSearch = false
                    pager?.setAllAndRecalibrate(emptyList())
                    viewModel.saveSearchKey(searchKey)
                    viewModel.searchKey = ""
                    viewModel.search(searchKey)
                }
                visibleInputHelp(false)
                return true
            }

            override fun onQueryTextChange(newText: String): Boolean {
                viewModel.stop()
                // 输入内容变化 = 上一轮搜索作废，状态与按钮一并复位。
                // 这是最可靠的复位点：清空输入框、改关键词、回到历史页都会走到这里。
                // 早前只在 visibleInputHelp(true) 里复位，但那个入口还会被
                // 「搜索中失焦」触发，无法区分，导致清空后按钮仍挂在顶栏。
                hasSearched = false
                showStartStop(false)
                upHistory(newText.trim())
                return false
            }
        })
        searchView.setOnQueryTextFocusChangeListener { _, hasFocus ->
            if (binding.refreshProgressBar.isAutoLoading || (!hasFocus && adapter.isNotEmpty() && searchView.query.isNotBlank())) {
                visibleInputHelp(false)
            } else {
                visibleInputHelp(true)
            }
        }
        visibleInputHelp(true)
    }

    private fun initRecyclerView() {
        adapter = SearchAdapter(requireContext(), this)
        bookAdapter = BookAdapter(requireContext(), this).apply {
            setHasStableIds(true)
        }
        historyKeyAdapter = HistoryKeyAdapter(requireActivity(), this).apply {
            setHasStableIds(true)
        }

        binding.recyclerView.setEdgeEffectColor(primaryColor)
        binding.rvBookshelfSearch.setEdgeEffectColor(primaryColor)
        binding.rvHistoryKey.setEdgeEffectColor(primaryColor)
        binding.rvBookshelfSearch.layoutManager = FlexboxLayoutManager(requireContext())
        binding.rvBookshelfSearch.adapter = bookAdapter
        binding.rvHistoryKey.layoutManager = FlexboxLayoutManager(requireContext())
        binding.rvHistoryKey.adapter = historyKeyAdapter
        binding.recyclerView.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerView.adapter = adapter
        binding.recyclerView.itemAnimator = null

        pager = io.legado.app.ui.widget.EinkPager<SearchBook>(
            binding.recyclerView,
            binding.pageBar,
            "本"
        ).apply {
            onItemsChanged = { items -> adapter.setItemsSync(items) }
        }
        binding.pageBar.showButtons = true

        if (isStandalone) {
            binding.rvBookshelfSearch.applyNavigationBarMargin()
            binding.rvHistoryKey.applyNavigationBarMargin()
            binding.pageBar.applyNavigationBarPadding()
        }
    }

    private fun initOtherView() {
        binding.tvClearHistory.setOnClickListener { alertClearHistory() }
    }

    /**
     * 停止/继续按钮的点击逻辑，状态机与改造前的 FAB 完全一致：
     * 搜索中 → 停止；暂停且还有更多 → 继续搜索。
     */
    private fun onStartStopClicked() {
        if (viewModel.isSearchLiveData.value == true) {
            isManualStopSearch = true
            viewModel.stop()
            binding.refreshProgressBar.isAutoLoading = false
        } else {
            viewModel.search("")
        }
    }

    private fun initData() {
        viewModel.searchScope.stateLiveData.observe(viewLifecycleOwner) {
            upScopeMenu()
            if (!binding.llInputHelp.isVisible) {
                searchView.query?.toString()?.trim()?.let {
                    if (it.isNotEmpty()) {
                        searchView.setQuery(it, true)
                    }
                }
            }
        }
        viewModel.isSearchLiveData.observe(viewLifecycleOwner) {
            if (it) {
                startSearch()
            } else {
                searchFinally()
            }
        }
        viewModel.searchBookLiveData.observe(viewLifecycleOwner) {
            pager?.setAll(it)
        }
        viewModel.upAdapterLiveData.observe(viewLifecycleOwner) {
            adapter.notifyItemRangeChanged(0, adapter.itemCount, bundleOf(it to null))
        }
        viewModel.searchFinishLiveData.observe(viewLifecycleOwner) { isEmpty ->
            if (!isEmpty || viewModel.searchScope.isAll()) return@observe
            alert("搜索结果为空") {
                val precisionSearch = appCtx.getPrefBoolean(PreferKey.precisionSearch)
                val displayScope = viewModel.searchScope.display
                if (precisionSearch) {
                    setMessage("${displayScope}分组搜索结果为空，是否关闭精准搜索？")
                    yesButton {
                        appCtx.putPrefBoolean(PreferKey.precisionSearch, false)
                        precisionSearchMenuItem?.isChecked = false
                        viewModel.searchKey = ""
                        viewModel.search(searchView.query.toString())
                    }
                } else {
                    setMessage("${displayScope}分组搜索结果为空，是否切换到全部分组？")
                    yesButton {
                        viewModel.searchScope.update("")
                    }
                }
                noButton()
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            appDb.bookSourceDao.flowEnabledGroups().collect {
                groups = it
                upScopeMenu()
            }
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                viewModel.resume()
                try {
                    awaitCancellation()
                } finally {
                    viewModel.pause()
                }
            }
        }
    }

    /**
     * 处理独立搜索页传入的关键字与搜索范围（onCreate / onNewIntent 复用）。
     */
    fun applySearchIntent(key: String?, searchScope: String?) {
        if (!isAdded || view == null) return
        searchScope?.let {
            viewModel.searchScope.update(it, postValue = false, save = false)
            upScopeMenu()
        }
        if (key.isNullOrBlank()) {
            searchView.findViewById<TextView>(androidx.appcompat.R.id.search_src_text)
                ?.requestFocus()
        } else {
            searchView.setQuery(key, true)
        }
    }

    /**
     * 处理系统返回键：
     * - 主界面底栏 Tab 模式：若正展示搜索结果，先停搜并退回历史/输入视图（返回 true）；
     *   若已在历史/输入视图，清焦点收键盘并返回 false 交由 MainActivity 切回书架。
     * - 独立 Activity 模式：直接清焦点收键盘并返回 false，交由 SearchActivity 立即 finish()，
     *   彻底根除旧版 `override fun finish()` 中 `searchView.hasFocus()` 引起的返回死循环。
     */
    fun handleBack(): Boolean {
        if (!isAdded || view == null) return false
        if (!isStandalone && !binding.llInputHelp.isVisible) {
            isManualStopSearch = true
            viewModel.stop()
            binding.refreshProgressBar.isAutoLoading = false
            searchView.clearFocus()
            view?.hideSoftInput()
            visibleInputHelp(true)
            return true
        }
        searchView.clearFocus()
        view?.hideSoftInput()
        return false
    }

    /**
     * 墨水屏左右滑动翻页：仅在显示搜索结果列表时响应；到达末页再向后翻时自动触发加载更多。
     */
    fun onSwipePage(direction: Int): Boolean {
        if (!isAdded || view == null || binding.llInputHelp.isVisible) return false
        val p = pager ?: return false
        val moved = p.onSwipe(direction)
        if (!moved && direction > 0) {
            scrollToBottom()
        }
        return moved
    }

    /**
     * 在主界面底栏切换到其他 Tab 时调用：收起键盘、清除搜索框焦点并暂停搜索。
     */
    fun onTabUnselected() {
        if (!isAdded || view == null) return
        viewModel.pause()
        searchView.clearFocus()
        view?.hideSoftInput()
    }

    private fun scrollToBottom() {
        if (isManualStopSearch) return
        if (viewModel.isSearchLiveData.value == false
            && viewModel.searchKey.isNotEmpty()
            && viewModel.hasMore
        ) {
            viewModel.search("")
        }
    }

    private fun visibleInputHelp(visible: Boolean) {
        if (visible) {
            upHistory(searchView.query.toString())
            binding.llInputHelp.visibility = VISIBLE
        } else {
            binding.llInputHelp.visibility = GONE
        }
    }

    private fun upHistory(key: String? = null) {
        booksFlowJob?.cancel()
        booksFlowJob = viewLifecycleOwner.lifecycleScope.launch {
            if (key.isNullOrBlank()) {
                binding.tvBookShow.gone()
                binding.rvBookshelfSearch.gone()
            } else {
                appDb.bookDao.flowSearch(key).conflate().collect {
                    if (it.isEmpty()) {
                        binding.tvBookShow.gone()
                        binding.rvBookshelfSearch.gone()
                    } else {
                        binding.tvBookShow.visible()
                        binding.rvBookshelfSearch.visible()
                    }
                    bookAdapter.setItems(it)
                }
            }
        }
        historyFlowJob?.cancel()
        historyFlowJob = viewLifecycleOwner.lifecycleScope.launch {
            when {
                key.isNullOrBlank() -> appDb.searchKeywordDao.flowByTime()
                else -> appDb.searchKeywordDao.flowSearch(key)
            }.catch {
                AppLog.put("搜索界面获取搜索历史数据失败\n${it.localizedMessage}", it)
            }.flowOn(IO).conflate().collect {
                historyKeyAdapter.setItems(it)
                if (it.isEmpty()) {
                    binding.tvClearHistory.invisible()
                } else {
                    binding.tvClearHistory.visible()
                }
            }
        }
    }

    private fun startSearch() {
        // 只要真正进入「搜索中」，就说明用户发起过搜索；
        // 之后 searchFinally 才允许在「还有来源未搜完」时显示「继续」。
        hasSearched = true
        binding.refreshProgressBar.visible()
        binding.refreshProgressBar.isAutoLoading = true
        showStartStop(true, getString(R.string.stop))
    }

    private fun searchFinally() {
        binding.refreshProgressBar.isAutoLoading = false
        binding.refreshProgressBar.gone()
        // 只有在「本轮确实发起过搜索」且「还有来源没搜完」时才显示「继续」。
        //
        // 少了 hasSearched 这个条件会在页面首次打开时误显示：
        // SearchViewModel.hasMore 的默认值是 true，而 isSearchLiveData 初始为 false，
        // 观察者一注册就触发 searchFinally()，于是 !isManualStopSearch && hasMore
        // 成立，用户什么都没搜就看到一个「继续」按钮。
        if (hasSearched && !isManualStopSearch && viewModel.hasMore) {
            // 还有更多来源未搜完：按钮变「继续」，用户可以接着往下搜
            showStartStop(true, getString(R.string.continue_search))
        } else {
            showStartStop(false)
        }
    }

    /**
     * 显示/隐藏「停止/继续」按钮。
     *
     * 按钮已改为 Toolbar 的 actionLayout（见 book_search.xml 的 menu_start_stop），
     * 因此**不再需要手动给搜索框让位**——Toolbar 会把搜索框（contentLayout）与
     * 这个 action 排在同一行、同一基准线上，重叠与错位问题从根上消失。
     * 早前在外层 ConstraintLayout 里叠一个 TextView 并对 title_bar 做约束，
     * 因为 TitleBar 是 AppBarLayout、高度含状态栏 inset，反复错位，已废弃。
     */
    private fun showStartStop(show: Boolean, text: CharSequence? = null) {
        startStopVisible = show
        if (text != null) startStopText = text
        updateActionViewState()
    }

    /** 把当前状态同步到菜单项与它的 actionView。菜单可能尚未创建，需判空。 */
    private fun updateActionViewState() {
        val item = startStopMenuItem ?: return
        item.isVisible = startStopVisible
        val actionView = item.actionView as? android.widget.TextView ?: return
        startStopText?.let { actionView.text = it }
    }

    override fun showBookInfo(name: String, author: String, bookUrl: String) {
        startActivity<BookInfoActivity> {
            putExtra("name", name)
            putExtra("author", author)
            putExtra("bookUrl", bookUrl)
        }
    }

    override fun isInBookshelf(book: SearchBook): Boolean {
        return viewModel.isInBookShelf(book)
    }

    override fun showBookInfo(book: Book) {
        showBookInfo(book.name, book.author, book.bookUrl)
    }

    override fun searchHistory(key: String) {
        viewLifecycleOwner.lifecycleScope.launch {
            when {
                searchView.query.toString() == key -> {
                    searchView.setQuery(key, true)
                }

                withContext(IO) { appDb.bookDao.findByName(key).isEmpty() } -> {
                    searchView.setQuery(key, true)
                }

                else -> {
                    searchView.setQuery(key, false)
                }
            }
        }
    }

    override fun deleteHistory(searchKeyword: SearchKeyword) {
        viewModel.deleteHistory(searchKeyword)
    }

    override fun onSearchScopeOk(searchScope: SearchScope) {
        viewModel.searchScope.update(searchScope.toString())
    }

    private fun alertSearchScope() {
        showDialogFragment(SearchScopeDialog())
    }

    private fun alertClearHistory() {
        alert(R.string.draw) {
            setMessage(R.string.sure_clear_search_history)
            yesButton {
                viewModel.clearHistory()
            }
            noButton()
        }
    }

    override fun onDestroyView() {
        historyFlowJob?.cancel()
        booksFlowJob?.cancel()
        pager = null
        binding.recyclerView.adapter = null
        binding.rvBookshelfSearch.adapter = null
        binding.rvHistoryKey.adapter = null
        super.onDestroyView()
    }
}

package io.legado.app.ui.main.my

import android.content.SharedPreferences
import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.core.content.ContextCompat
import androidx.preference.Preference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.PreferenceScreen
import io.legado.app.R
import io.legado.app.base.BaseFragment
import io.legado.app.constant.EventBus
import io.legado.app.constant.PreferKey
import io.legado.app.databinding.FragmentMyConfigBinding
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ThemeConfig
import io.legado.app.lib.dialogs.selector
import io.legado.app.lib.prefs.NameListPreference
import io.legado.app.lib.prefs.SwitchPreference
import io.legado.app.lib.prefs.fragment.PreferenceFragment
import io.legado.app.lib.theme.primaryColor
import io.legado.app.service.WebService
import io.legado.app.ui.about.AboutActivity
import io.legado.app.ui.about.ReadRecordActivity
import io.legado.app.ui.book.bookmark.AllBookmarkActivity
import io.legado.app.ui.book.source.manage.BookSourceActivity
import io.legado.app.ui.book.toc.rule.TxtTocRuleActivity
import io.legado.app.ui.book.trash.BookTrashActivity
import io.legado.app.ui.config.ConfigActivity
import io.legado.app.ui.config.ConfigTag
import io.legado.app.ui.dict.rule.DictRuleActivity
import io.legado.app.ui.main.MainFragmentInterface
import io.legado.app.ui.replace.ReplaceRuleActivity
import io.legado.app.utils.LogUtils
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.observeEventSticky
import io.legado.app.utils.openUrl
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.sendToClip
import io.legado.app.utils.setEdgeEffectColor
import io.legado.app.utils.startActivity
import io.legado.app.utils.viewbindingdelegate.viewBinding
import io.legado.app.ui.theme.EinkTypography
import io.legado.app.ui.widget.setupPreferencePaging

class MyFragment() : BaseFragment(R.layout.fragment_my_config), MainFragmentInterface,
    PreferenceFragmentCompat.OnPreferenceStartScreenCallback {

    constructor(position: Int) : this() {
        val bundle = Bundle()
        bundle.putInt("position", position)
        arguments = bundle
    }

    override val position: Int? get() = arguments?.getInt("position")

    private val binding by viewBinding(FragmentMyConfigBinding::bind)

    override fun onFragmentCreated(view: View, savedInstanceState: Bundle?) {
        setSupportToolbar(binding.titleBar.toolbar)
        val fragmentTag = "prefFragment"
        var preferenceFragment = childFragmentManager.findFragmentByTag(fragmentTag)
        if (preferenceFragment == null) preferenceFragment = MyPreferenceFragment()
        childFragmentManager.beginTransaction()
            .replace(R.id.pre_fragment, preferenceFragment, fragmentTag).commit()
        childFragmentManager.addOnBackStackChangedListener { upTitleBarForSubScreen() }
        upTitleBarForSubScreen()
        // 墨水屏专属：子屏里让返回键先退回「我的」根页，而不是直接切到书架
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, backCallback)
    }

    /**
     * 回到「我的」根页：切换 tab 或从其他页面回来时调用，避免滞留在二级页
     */
    /**
     * 返回键优先交给本页处理：处于二级页面时退回上级并返回 true。
     * 不依赖 OnBackPressedDispatcher 的回调顺序（实测该回调常常抢不过 Activity 上的回调）。
     */
    fun handleBack(): Boolean {
        if (childFragmentManager.backStackEntryCount > 0) {
            childFragmentManager.popBackStack()
            return true
        }
        return false
    }

    fun resetToRoot() {
        if (childFragmentManager.backStackEntryCount > 0) {
            childFragmentManager.popBackStack(
                null,
                androidx.fragment.app.FragmentManager.POP_BACK_STACK_INCLUSIVE
            )
        }
        upTitleBarForSubScreen()
    }

    private val backCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            // 只要还有返回栈就退回上级。原先这里还要求 isVisible 为 true，
            // 但该回调只在处于子屏时启用，且从独立 Activity 返回的瞬间窗口可能尚未可见，
            // 判断为 false 后会把事件转发给 Activity，触发「回到书架」。
            if (childFragmentManager.backStackEntryCount > 0) {
                childFragmentManager.popBackStack()
            } else {
                isEnabled = false
                requireActivity().onBackPressedDispatcher.onBackPressed()
                isEnabled = true
            }
        }
    }

    private var subScreenTitle: CharSequence? = null

    /**
     * 子屏时标题栏换成分类名并显示返回箭头，回到根页时还原
     */
    private fun upTitleBarForSubScreen() {
        val onSubScreen = childFragmentManager.backStackEntryCount > 0
        binding.titleBar.title = if (onSubScreen) {
            subScreenTitle ?: getString(R.string.my)
        } else {
            getString(R.string.my)
        }
        applyEditorialTitle()
        binding.titleBar.toolbar.navigationIcon = if (onSubScreen) {
            ContextCompat.getDrawable(requireContext(), R.drawable.ic_arrow_back)
        } else {
            null
        }
        binding.titleBar.setNavigationOnClickListener {
            if (childFragmentManager.backStackEntryCount > 0) {
                childFragmentManager.popBackStack()
            }
        }
        backCallback.isEnabled = onSubScreen
    }

    /**
     * 一级页面标题换成宋体（现代文库风）。
     *
     * Toolbar 的标题 TextView 没有公开的稳定 id 可查（`androidx.appcompat.R.id.toolbar_title`
     * 在本项目的 AppCompat 版本里不可见），因此遍历子 View 找与 `toolbar.title` 文字相同的
     * TextView。必须在 `setTitle` 之后调用：AppCompat 在标题首次非空时才创建该 TextView。
     *
     * 只有单个 TextView 的标题栏（本页形态）下这一策略是可靠的：
     * 副标题此时为空，不存在两个同为标题文字的控件。
     * 非墨水屏模式保持系统默认字体，不影响原有视觉。
     */
    private fun applyEditorialTitle() {
        if (!AppConfig.isEInkMode) return
        val toolbar = binding.titleBar.toolbar
        val title = toolbar.title?.toString()
        if (title.isNullOrEmpty()) return
        val serif = EinkTypography.editorialSerifBold(requireContext())
        // 用 post 延后到下一帧：AppCompat 的 Toolbar 在首次 setTitle 之后才会创建
        // 标题 TextView，同步遍历时 childCount 可能还是 0，字体就白设了。
        // 延后一帧既避开这个时序，也不影响用户感知。
        toolbar.post {
            for (i in 0 until toolbar.childCount) {
                val child = toolbar.getChildAt(i)
                if (child is TextView && child.text?.toString() == title) {
                    child.typeface = serif
                    child.textSize = 22f
                    break
                }
            }
        }
    }

    /**
     * 墨水屏专属：二级页导航。
     * 不依赖 AndroidX 默认的 showPreferenceScreen（本页是 Fragment 套 Fragment，默认实现会替换错容器），
     * 改为按 rootKey 重建 PreferenceFragment 并压入返回栈。
     */
    override fun onPreferenceStartScreen(
        caller: PreferenceFragmentCompat,
        pref: PreferenceScreen
    ): Boolean {
        subScreenTitle = pref.title
        val fragment = MyPreferenceFragment().apply {
            arguments = Bundle().apply {
                putString(PreferenceFragmentCompat.ARG_PREFERENCE_ROOT, pref.key)
            }
        }
        childFragmentManager.beginTransaction()
            .replace(R.id.pre_fragment, fragment, "prefFragment")
            .addToBackStack(null)
            .commit()
        return true
    }

    override fun onCompatCreateOptionsMenu(menu: Menu) {
        menuInflater.inflate(R.menu.main_my, menu)
    }

    override fun onCompatOptionsItemSelected(item: MenuItem) {
        when (item.itemId) {
        }
    }

    /**
     * 配置
     */
    class MyPreferenceFragment : PreferenceFragment(),
        SharedPreferences.OnSharedPreferenceChangeListener {

        override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
            putPrefBoolean(PreferKey.webService, WebService.isRun)
            // rootKey 为空显示「我的」根页，否则显示对应二级页
            setPreferencesFromResource(R.xml.pref_main, rootKey)
            findPreference<SwitchPreference>("webService")?.onLongClick {
                if (!WebService.isRun) {
                    return@onLongClick false
                }
                context?.selector(arrayListOf("复制地址", "浏览器打开")) { _, i ->
                    when (i) {
                        0 -> context?.sendToClip(it.summary.toString())
                        1 -> context?.openUrl(it.summary.toString())
                    }
                }
                true
            }
            observeEventSticky<String>(EventBus.WEB_SERVICE) {
                findPreference<SwitchPreference>(PreferKey.webService)?.let {
                    it.isChecked = WebService.isRun
                    it.summary = if (WebService.isRun) {
                        WebService.hostAddress
                    } else {
                        getString(R.string.web_service_desc)
                    }
                }
            }
        }

        override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
            super.onViewCreated(view, savedInstanceState)
            listView.setEdgeEffectColor(primaryColor)
            // 墨水屏：设置项用翻页代替滚动。分页条在 MyFragment 的布局里。
            val bar = (parentFragment as? MyFragment)?.binding?.pageBar
            setupPreferencePaging(bar)
        }

        override fun onResume() {
            super.onResume()
            preferenceManager.sharedPreferences?.registerOnSharedPreferenceChangeListener(this)
        }

        override fun onPause() {
            preferenceManager.sharedPreferences?.unregisterOnSharedPreferenceChangeListener(this)
            super.onPause()
        }

        override fun onSharedPreferenceChanged(
            sharedPreferences: SharedPreferences?,
            key: String?
        ) {
            when (key) {
                PreferKey.webService -> {
                    if (requireContext().getPrefBoolean("webService")) {
                        WebService.start(requireContext())
                    } else {
                        WebService.stop(requireContext())
                    }
                }

                "recordLog" -> LogUtils.upLevel()
            }
        }

        override fun onPreferenceTreeClick(preference: Preference): Boolean {
            when (preference.key) {
                "bookSourceManage" -> startActivity<BookSourceActivity>()
                "replaceManage" -> startActivity<ReplaceRuleActivity>()
                "dictRuleManage" -> startActivity<DictRuleActivity>()
                "txtTocRuleManage" -> startActivity<TxtTocRuleActivity>()
                "bookTrashManage" -> startActivity<BookTrashActivity>()
                "bookmark" -> startActivity<AllBookmarkActivity>()
                "setting" -> startActivity<ConfigActivity> {
                    putExtra("configTag", ConfigTag.OTHER_CONFIG)
                }

                "web_dav_setting" -> startActivity<ConfigActivity> {
                    putExtra("configTag", ConfigTag.WEB_DAV_CONFIG)
                }

                "theme_setting" -> startActivity<ConfigActivity> {
                    putExtra("configTag", ConfigTag.THEME_CONFIG)
                }

                "readRecord" -> startActivity<ReadRecordActivity>()
                "about" -> startActivity<AboutActivity>()
                "exit" -> activity?.finish()
            }
            return super.onPreferenceTreeClick(preference)
        }


    }
}

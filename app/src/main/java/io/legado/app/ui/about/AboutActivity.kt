package io.legado.app.ui.about

import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.ViewGroup
import io.legado.app.R
import io.legado.app.base.BaseActivity
import io.legado.app.constant.AppConst.appInfo
import io.legado.app.databinding.ActivityAboutBinding
import io.legado.app.databinding.ItemAboutFooterBinding
import io.legado.app.databinding.ItemAboutHeroBinding
import io.legado.app.databinding.ItemAboutLegalBinding
import io.legado.app.databinding.ItemAboutPrinciplesBinding
import io.legado.app.databinding.ItemAboutProjectBinding
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.theme.EinkTypography
import io.legado.app.ui.widget.EinkPager
import io.legado.app.ui.widget.dialog.TextDialog
import io.legado.app.utils.applyNavigationBarPadding
import io.legado.app.utils.openUrl
import io.legado.app.utils.sendToClip
import io.legado.app.utils.share
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.viewbindingdelegate.viewBinding

/**
 * 关于页：极简纸质排版风格，统一呈现 EinkLegado 品牌定位、版本信息与项目入口。
 *
 * 墨水屏：本页不再上下滚动，改为按卡片分页、左右滑动翻页（与书架/目录/阅读记录一致）。
 * 分页交给 [EinkPager]，用**变高模式**（`uniformItemHeight = false`）——
 * 关于页各卡片高度不同，只有变高模式才能按真实底边逐项统计、不裁切半张卡片。
 */
class AboutActivity : BaseActivity<ActivityAboutBinding>() {

    override val binding by viewBinding(ActivityAboutBinding::inflate)

    private val adapter by lazy { AboutAdapter() }

    private val pager by lazy {
        EinkPager<AboutItem>(
            binding.recyclerView,
            binding.pageBar,
            // 条目单位：翻页栏显示「N / M · 共 5 项」。
            // 不能传「页」——那样会显示成「共 5 页」，与「1 / 3」自相矛盾。
            getString(R.string.about_page_item_unit),
            // 各卡片高度不同，必须走变高模式
            uniformItemHeight = false
        ).apply {
            onItemsChanged = { items -> adapter.setItems(items) }
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        initView()
        pager.setAllAndRecalibrate(buildItems())
    }

    override fun onHorizontalSwipe(direction: Int): Boolean = pager.onSwipe(direction)

    /** 仅供测试：全量条目数（EinkPager 只把当前页切片交给 adapter，adapter 看不到全量） */
    @androidx.annotation.VisibleForTesting
    internal fun aboutItemTotalForTest(): Int = pager.total

    /** 仅供测试：跳到指定页（0 起） */
    @androidx.annotation.VisibleForTesting
    internal fun aboutMoveToPageForTest(page: Int): Boolean = pager.moveTo(page)

    private fun initView() {
        binding.recyclerView.adapter = adapter
        binding.pageBar.applyNavigationBarPadding()
    }

    /**
     * 条目划分：Hero / 设计理念 / 项目与版本 / 诊断与合规 / 脚注。
     * 分组标题与其卡片合并为同一条目，避免标题孤立在页尾。
     */
    private fun buildItems(): List<AboutItem> = listOf(
        AboutItem.Hero,
        AboutItem.Principles,
        AboutItem.Project,
        AboutItem.Legal,
        AboutItem.Footer
    )

    override fun onCompatCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.about, menu)
        return super.onCompatCreateOptionsMenu(menu)
    }

    override fun onCompatOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.menu_share_it -> share(
                getString(R.string.app_share_description_sigma),
                getString(R.string.about_brand_title)
            )
        }
        return super.onCompatOptionsItemSelected(item)
    }

    private fun showMdFile(title: String, fileName: String) {
        val mdText = String(assets.open(fileName).readBytes(), Charsets.UTF_8)
        showDialogFragment(TextDialog(title, mdText, TextDialog.Mode.MD))
    }

    /** 条目类型。分页粒度按卡片整体划分，卡片内部不再拆分。 */
    sealed class AboutItem {
        data object Hero : AboutItem()
        data object Principles : AboutItem()
        data object Project : AboutItem()
        data object Legal : AboutItem()
        data object Footer : AboutItem()
    }

    /**
     * 多类型条目适配器。
     *
     * 仓库既有的 [io.legado.app.base.adapter.RecyclerAdapter] 只支持单一 ViewBinding 泛型，
     * 关于页需要 5 种不同布局，故直接实现 [androidx.recyclerview.widget.RecyclerView.Adapter]。
     */
    private inner class AboutAdapter : androidx.recyclerview.widget.RecyclerView.Adapter<AboutViewHolder>() {

        private val items = mutableListOf<AboutItem>()
        private val inflater: LayoutInflater = LayoutInflater.from(this@AboutActivity)

        fun setItems(newItems: List<AboutItem>) {
            items.clear()
            items.addAll(newItems)
            notifyDataSetChanged()
        }

        override fun getItemViewType(position: Int): Int = when (items[position]) {
            AboutItem.Hero -> TYPE_HERO
            AboutItem.Principles -> TYPE_PRINCIPLES
            AboutItem.Project -> TYPE_PROJECT
            AboutItem.Legal -> TYPE_LEGAL
            AboutItem.Footer -> TYPE_FOOTER
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AboutViewHolder =
            when (viewType) {
                TYPE_HERO -> HeroHolder(ItemAboutHeroBinding.inflate(inflater, parent, false))
                TYPE_PRINCIPLES -> PlainHolder(
                    ItemAboutPrinciplesBinding.inflate(inflater, parent, false).root
                )

                TYPE_PROJECT -> ProjectHolder(ItemAboutProjectBinding.inflate(inflater, parent, false))
                TYPE_LEGAL -> LegalHolder(ItemAboutLegalBinding.inflate(inflater, parent, false))
                else -> PlainHolder(
                    ItemAboutFooterBinding.inflate(inflater, parent, false).root
                )
            }

        override fun onBindViewHolder(holder: AboutViewHolder, position: Int) {
            when (holder) {
                is HeroHolder -> holder.bind()
                is ProjectHolder -> holder.bind()
                is LegalHolder -> holder.bind()
                is PlainHolder -> Unit // 纯静态布局，无需绑定
            }
        }
    }

    private abstract class AboutViewHolder(view: android.view.View) :
        androidx.recyclerview.widget.RecyclerView.ViewHolder(view)

    /** 纯静态条目（理念卡片、脚注）：布局内容全在 XML 里，无需绑定逻辑。 */
    private class PlainHolder(view: android.view.View) : AboutViewHolder(view)

    private inner class HeroHolder(
        private val binding: ItemAboutHeroBinding
    ) : AboutViewHolder(binding.root) {

        fun bind() {
            if (AppConfig.isEInkMode) {
                binding.tvBrandName.typeface = EinkTypography.editorialSerifBold(this@AboutActivity)
            }
            val versionText = "v${appInfo.versionName} · ${getString(R.string.app_name_sigma)}"
            binding.tvVersionPill.text = versionText
            binding.tvVersionPill.setOnClickListener {
                sendToClip(appInfo.versionName)
            }
        }
    }

    private inner class ProjectHolder(
        private val binding: ItemAboutProjectBinding
    ) : AboutViewHolder(binding.root) {

        fun bind() {
            binding.rowRepo.setOnClickListener {
                openUrl(getString(R.string.repo_url))
            }
            binding.rowReleases.setOnClickListener {
                openUrl(getString(R.string.releases_url))
            }
            binding.rowUpdateLog.setOnClickListener {
                showMdFile(getString(R.string.update_log), "updateLog.md")
            }
            binding.rowContributors.setOnClickListener {
                openUrl(getString(R.string.contributors_url))
            }
        }
    }

    private inner class LegalHolder(
        private val binding: ItemAboutLegalBinding
    ) : AboutViewHolder(binding.root) {

        fun bind() {
            binding.rowCrashLog.setOnClickListener {
                showDialogFragment<CrashLogsDialog>()
            }
            binding.rowLicense.setOnClickListener {
                showMdFile(getString(R.string.license), "LICENSE.md")
            }
            binding.rowPrivacy.setOnClickListener {
                showMdFile(getString(R.string.privacy_policy), "privacyPolicy.md")
            }
            binding.rowDisclaimer.setOnClickListener {
                showMdFile(getString(R.string.disclaimer), "disclaimer.md")
            }
        }
    }

    private companion object {
        const val TYPE_HERO = 0
        const val TYPE_PRINCIPLES = 1
        const val TYPE_PROJECT = 2
        const val TYPE_LEGAL = 3
        const val TYPE_FOOTER = 4
    }
}

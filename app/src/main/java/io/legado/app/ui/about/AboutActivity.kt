package io.legado.app.ui.about

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import io.legado.app.R
import io.legado.app.base.BaseActivity
import io.legado.app.constant.AppConst.appInfo
import io.legado.app.databinding.ActivityAboutBinding
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.theme.EinkTypography
import io.legado.app.ui.widget.dialog.TextDialog
import io.legado.app.utils.openUrl
import io.legado.app.utils.sendToClip
import io.legado.app.utils.share
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.viewbindingdelegate.viewBinding

/**
 * 关于页：极简纸质排版风格，统一呈现 EinkLegado 品牌定位、版本信息与项目入口。
 */
class AboutActivity : BaseActivity<ActivityAboutBinding>() {

    override val binding by viewBinding(ActivityAboutBinding::inflate)

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        if (AppConfig.isEInkMode) {
            binding.tvBrandName.typeface = EinkTypography.editorialSerifBold(this)
        }
        val versionText = "v${appInfo.versionName} · ${getString(R.string.app_name_sigma)}"
        binding.tvVersionPill.text = versionText
        binding.tvVersionPill.setOnClickListener {
            sendToClip(appInfo.versionName)
        }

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
}

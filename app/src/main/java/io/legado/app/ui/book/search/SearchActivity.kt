package io.legado.app.ui.book.search

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.addCallback
import io.legado.app.R
import io.legado.app.base.BaseActivity
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.BookSourcePart
import io.legado.app.databinding.ActivityBookSearchBinding
import io.legado.app.utils.startActivity
import io.legado.app.utils.viewbindingdelegate.viewBinding

/**
 * 独立搜索页（供书籍详情、书源管理等外部带关键字/范围跳转）。
 *
 * 作为薄外壳复用 [SearchFragment]，彻底移除旧版 `override fun finish()` 对 `searchView.hasFocus()`
 * 的拦截死循环，改由标准 `onBackPressedDispatcher` 响应系统返回键与侧滑手势。
 */
class SearchActivity : BaseActivity<ActivityBookSearchBinding>() {

    override val binding by viewBinding(ActivityBookSearchBinding::inflate)

    private val searchFragment: SearchFragment?
        get() = supportFragmentManager.findFragmentById(R.id.search_fragment_container) as? SearchFragment

    override fun onHorizontalSwipe(direction: Int): Boolean =
        searchFragment?.onSwipePage(direction) ?: false

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        if (savedInstanceState == null) {
            val fragment = SearchFragment.newStandalone(
                key = intent?.getStringExtra("key"),
                searchScope = intent?.getStringExtra("searchScope")
            )
            supportFragmentManager.beginTransaction()
                .replace(R.id.search_fragment_container, fragment)
                .commitNow()
        }
        onBackPressedDispatcher.addCallback(this) {
            if (searchFragment?.handleBack() == true) {
                return@addCallback
            }
            finish()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        searchFragment?.applySearchIntent(
            key = intent.getStringExtra("key"),
            searchScope = intent.getStringExtra("searchScope")
        )
    }

    companion object {

        fun start(context: Context, key: String?, searchScope: String? = null) {
            context.startActivity<SearchActivity> {
                putExtra("key", key)
                putExtra("searchScope", searchScope)
            }
        }

        fun start(context: Context, source: BookSource, key: String? = null) {
            context.startActivity<SearchActivity> {
                putExtra("key", key)
                putExtra("searchScope", SearchScope(source).toString())
            }
        }

        fun start(context: Context, source: BookSourcePart, key: String? = null) {
            context.startActivity<SearchActivity> {
                putExtra("key", key)
                putExtra("searchScope", SearchScope(source).toString())
            }
        }
    }
}

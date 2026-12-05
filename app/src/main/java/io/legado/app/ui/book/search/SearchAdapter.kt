package io.legado.app.ui.book.search

import android.content.Context
import android.os.Bundle
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import io.legado.app.R
import io.legado.app.base.adapter.DiffRecyclerAdapter
import io.legado.app.base.adapter.ItemViewHolder
import io.legado.app.data.entities.SearchBook
import io.legado.app.databinding.ItemSearchBinding
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.theme.EinkTypography
import io.legado.app.utils.gone
import io.legado.app.utils.visible


class SearchAdapter(context: Context, val callBack: CallBack) :
    DiffRecyclerAdapter<SearchBook, ItemSearchBinding>(context) {

    override val keepScrollPosition = true

    override val diffItemCallback: DiffUtil.ItemCallback<SearchBook>
        get() = object : DiffUtil.ItemCallback<SearchBook>() {

            override fun areItemsTheSame(oldItem: SearchBook, newItem: SearchBook): Boolean {
                return when {
                    oldItem.name != newItem.name -> false
                    oldItem.author != newItem.author -> false
                    else -> true
                }
            }

            override fun areContentsTheSame(oldItem: SearchBook, newItem: SearchBook): Boolean {
                return false
            }

            override fun getChangePayload(oldItem: SearchBook, newItem: SearchBook): Any {
                val payload = Bundle()
                payload.putInt("origins", newItem.origins.size)
                if (oldItem.coverUrl != newItem.coverUrl)
                    payload.putString("cover", newItem.coverUrl)
                if (oldItem.kind != newItem.kind)
                    payload.putString("kind", newItem.kind)
                if (oldItem.latestChapterTitle != newItem.latestChapterTitle)
                    payload.putString("last", newItem.latestChapterTitle)
                if (oldItem.intro != newItem.intro)
                    payload.putString("intro", newItem.intro)
                return payload
            }

        }

    override fun getViewBinding(parent: ViewGroup): ItemSearchBinding {
        return ItemSearchBinding.inflate(inflater, parent, false)
    }

    override fun convert(
        holder: ItemViewHolder,
        binding: ItemSearchBinding,
        item: SearchBook,
        payloads: MutableList<Any>
    ) {
        if (payloads.isEmpty()) {
            bind(binding, item)
        } else {
            for (i in payloads.indices) {
                val bundle = payloads[i] as Bundle
                bindChange(binding, item, bundle)
            }
        }
    }

    override fun registerListener(holder: ItemViewHolder, binding: ItemSearchBinding) {
        binding.root.setOnClickListener {
            getItem(holder.layoutPosition)?.let {
                callBack.showBookInfo(it.name, it.author, it.bookUrl)
            }
        }
    }

    private fun bind(binding: ItemSearchBinding, searchBook: SearchBook) {
        binding.run {
            // 结果书名用内嵌宋体加粗，形成「现代文库风」的衬线重点。
            // 用 EinkTypography 提供的缓存实例而不是就地 Typeface.create：
            // 列表每滚动一屏要绑 N 条，每次新建 Typeface 会造成不必要的分配。
            tvName.typeface = EinkTypography.editorialSerifBold(context)
            tvName.text = searchBook.name
            ivInBookshelf.gone()
            upAuthorLine(binding, searchBook)
            upOriginCount(binding, searchBook.origins.size)
            tvLasted.gone()
            upIntro(binding, searchBook)
            ivCover.load(
                searchBook,
                AppConfig.loadCoverOnlyWifi
            )
        }
    }

    /**
     * 元信息行：`[已在书架 · ]作者 · 分类1 · 分类2`。
     *
     * 去掉冗长的「作者：」前缀与实心色块标签，改为中点串联的纯文字，
     * 保持与预览稿一致的三层极简结构。
     */
    private fun upAuthorLine(binding: ItemSearchBinding, searchBook: SearchBook) {
        val parts = buildList {
            if (callBack.isInBookshelf(searchBook)) {
                add(context.getString(R.string.in_bookshelf))
            }
            if (searchBook.author.isNotBlank()) {
                add(searchBook.author.trim())
            }
            addAll(searchBook.getKindList().filter { it.isNotBlank() })
        }
        if (parts.isEmpty()) {
            binding.tvAuthor.gone()
        } else {
            binding.tvAuthor.text = parts.joinToString(" · ")
            binding.tvAuthor.visible()
        }
    }

    private fun upIntro(binding: ItemSearchBinding, searchBook: SearchBook) {
        val cleanIntro = searchBook.intro?.trim()?.replace(WHITESPACE_REGEX, " ")
        binding.tvIntroduce.text = when {
            !cleanIntro.isNullOrEmpty() -> cleanIntro
            !searchBook.latestChapterTitle.isNullOrBlank() -> "最新 · ${searchBook.latestChapterTitle?.trim()}"
            else -> context.getString(R.string.intro_empty)
        }
    }

    /** 源数徽章：白底黑框描边 + 「N 源」文字，取代实心色块。 */
    private fun upOriginCount(binding: ItemSearchBinding, count: Int) {
        if (count > 0) {
            binding.tvOriginCount.text = context.getString(R.string.origin_count_badge, count)
            binding.tvOriginCount.visible()
        } else {
            binding.tvOriginCount.gone()
        }
    }

    private fun bindChange(binding: ItemSearchBinding, searchBook: SearchBook, bundle: Bundle) {
        binding.run {
            bundle.keySet().forEach {
                when (it) {
                    "origins" -> upOriginCount(binding, searchBook.origins.size)
                    "last" -> if (searchBook.intro.isNullOrBlank()) upIntro(binding, searchBook)
                    "intro" -> upIntro(binding, searchBook)
                    "kind", "isInBookshelf" -> upAuthorLine(binding, searchBook)
                    "cover" -> ivCover.load(
                        searchBook,
                        false
                    )
                }
            }
        }
    }

    private companion object {
        val WHITESPACE_REGEX = Regex("\\s+")
    }

    interface CallBack {

        /**
         * 是否已经加入书架
         */
        fun isInBookshelf(book: SearchBook): Boolean

        /**
         * 显示书籍详情
         */
        fun showBookInfo(name: String, author: String, bookUrl: String)
    }
}

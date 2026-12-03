package io.legado.app.ui.main.bookshelf.style1.books

import android.content.Context
import android.os.Bundle
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import io.legado.app.base.adapter.ItemViewHolder
import io.legado.app.data.entities.Book
import io.legado.app.databinding.ItemBookshelfListBinding
import io.legado.app.help.book.isLocal
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.theme.EinkTypography
import io.legado.app.utils.toTimeAgo
import splitties.views.onLongClick
import androidx.core.view.isVisible

class BooksAdapterList(
    context: Context,
    private val fragment: Fragment,
    private val callBack: CallBack,
    private val lifecycle: Lifecycle
) : BaseBooksAdapter<ItemBookshelfListBinding>(context) {

    override fun getViewBinding(parent: ViewGroup): ItemBookshelfListBinding {
        return ItemBookshelfListBinding.inflate(inflater, parent, false)
    }

    override fun convert(
        holder: ItemViewHolder,
        binding: ItemBookshelfListBinding,
        item: Book,
        payloads: MutableList<Any>
    ) = binding.run {
        // 书名必须真正用内嵌宋体加粗，而不只是布局里的 textStyle="bold"——
        // 后者只是把系统无衬线字体加粗，看不出「现代文库风」的衬线质感。
        // 用 EinkTypography 提供的缓存实例（不是就地 Typeface.create），
        // 列表每滚动一屏要绑 N 条，避免每次新建 Typeface 造成分配压力。
        // 放在每次绑定都设一遍，避免 View 复用后残留上一条的字体。
        tvName.typeface = EinkTypography.editorialSerifBold(context)
        if (payloads.isEmpty()) {
            tvName.text = item.name
            upMeta(binding, item)
            ivCover.load(item, false)
            upRefresh(binding, item)
            upLastUpdateTime(binding, item)
        } else {
            for (i in payloads.indices) {
                val bundle = payloads[i] as Bundle
                bundle.keySet().forEach {
                    when (it) {
                        "name" -> tvName.text = item.name
                        "author" -> upMeta(binding, item)
                        "dur" -> upMeta(binding, item)
                        "last" -> upMeta(binding, item)
                        "cover" -> ivCover.load(
                            item,
                            false,
                            fragment,
                            lifecycle
                        )

                        "refresh" -> upRefresh(binding, item)
                        "lastUpdateTime" -> upLastUpdateTime(binding, item)
                    }
                }
            }
        }
    }

    /**
     * 把「作者 / 当前进度 / 最新章节」压成两行 · 串联的元信息。
     *
     * 原版是三行各配一枚小图标，电子纸上一屏八条就是二十四粒图标噪音；
     * 合并成两行后信息量不减，视觉密度显著下降。
     * 空段自动跳过，避免出现「作者 ·  · 读至」这种双分隔符。
     */
    private fun upMeta(binding: ItemBookshelfListBinding, item: Book) {
        val firstLine = buildList {
            item.author.takeIf { it.isNotBlank() }?.let { add(it) }
            item.durChapterTitle?.takeIf { it.isNotBlank() }?.let { add("读至 $it") }
        }.joinToString(" · ")
        binding.tvAuthor.text = firstLine

        val lastLine = item.latestChapterTitle?.takeIf { it.isNotBlank() }
            ?.let { "最新 · $it" } ?: ""
        binding.tvLast.text = lastLine
        // 两行都空时整块隐藏，让封面与书名独占维度，不留无意义留白
        binding.tvAuthor.isVisible = firstLine.isNotEmpty()
        binding.tvLast.isVisible = lastLine.isNotEmpty()
        // 分隔线始终显示：它是条目之间的定界线，与内容是否为空无关
        binding.vwDivider.isVisible = true
    }

    /**
     * 未读状态：纯文字「N章未读」取代原来的实心圆点徽章。
     *
     * 徽章是一块实心墨，在有未读的书上一眼扫过去全是黑点，与「极简纸书」冲突；
     * 改成文字后信息更明确（几个字一眼读完），且零墨块。
     */
    private fun upRefresh(binding: ItemBookshelfListBinding, item: Book) {
        if (!item.isLocal && callBack.isUpdate(item.bookUrl)) {
            // 刷新中：隐藏未读数，显示轻量「更新中」
            binding.tvUnread.isVisible = false
            binding.rlLoading.isVisible = true
        } else {
            binding.rlLoading.isVisible = false
            if (AppConfig.showUnread) {
                val unread = item.getUnreadChapterNum()
                if (unread > 0) {
                    binding.tvUnread.text = "${unread}章未读"
                    binding.tvUnread.isVisible = true
                } else {
                    // 未读为 0 时彻底隐藏，让书名占满整行
                    binding.tvUnread.isVisible = false
                }
            } else {
                binding.tvUnread.isVisible = false
            }
        }
    }

    private fun upLastUpdateTime(binding: ItemBookshelfListBinding, item: Book) {
        if (AppConfig.showLastUpdateTime && !item.isLocal) {
            val time = item.latestChapterTime.toTimeAgo()
            if (binding.tvLastUpdateTime.text != time) {
                binding.tvLastUpdateTime.text = time
            }
        } else {
            binding.tvLastUpdateTime.text = ""
        }
    }

    override fun registerListener(holder: ItemViewHolder, binding: ItemBookshelfListBinding) {
        holder.itemView.apply {
            setOnClickListener {
                getItem(holder.layoutPosition)?.let {
                    callBack.open(it)
                }
            }

            onLongClick {
                getItem(holder.layoutPosition)?.let {
                    callBack.openBookInfo(it)
                }
            }
        }
    }
}

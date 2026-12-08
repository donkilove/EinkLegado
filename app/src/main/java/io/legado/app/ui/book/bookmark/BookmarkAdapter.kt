package io.legado.app.ui.book.bookmark

import android.content.Context
import android.view.ViewGroup
import io.legado.app.base.adapter.ItemViewHolder
import io.legado.app.base.adapter.RecyclerAdapter
import io.legado.app.data.entities.Bookmark
import io.legado.app.databinding.ItemAllBookmarkBinding
import io.legado.app.utils.gone
import splitties.views.onClick
import splitties.views.onLongClick

class BookmarkAdapter(context: Context, val callback: Callback) :
    RecyclerAdapter<Bookmark, ItemAllBookmarkBinding>(context) {

    override fun getViewBinding(parent: ViewGroup): ItemAllBookmarkBinding {
        return ItemAllBookmarkBinding.inflate(inflater, parent, false)
    }

    override fun convert(
        holder: ItemViewHolder,
        binding: ItemAllBookmarkBinding,
        item: Bookmark,
        payloads: MutableList<Any>
    ) {
        binding.tvBookTitle.text = formatBookTitle(item.bookName, item.bookAuthor)
        binding.tvChapterName.text = item.chapterName
        binding.tvChapterName.gone(item.chapterName.isBlank())

        val excerpt = item.bookText.trim()
        binding.llBookText.gone(excerpt.isEmpty())
        binding.tvBookText.text = excerpt

        val note = item.content.trim()
        binding.tvContent.gone(note.isEmpty())
        binding.tvContent.text = if (note.isNotEmpty()) "批注：$note" else ""
    }

    override fun registerListener(holder: ItemViewHolder, binding: ItemAllBookmarkBinding) {
        binding.llItemBody.onClick {
            getItemByLayoutPosition(holder.layoutPosition)?.let {
                callback.onItemClick(it, holder.layoutPosition)
            }
        }
        binding.llItemBody.onLongClick {
            getItemByLayoutPosition(holder.layoutPosition)?.let {
                callback.onEditClick(it, holder.layoutPosition)
            }
            true
        }
        binding.btnEdit.onClick {
            getItemByLayoutPosition(holder.layoutPosition)?.let {
                callback.onEditClick(it, holder.layoutPosition)
            }
        }
        binding.btnDelete.onClick {
            getItemByLayoutPosition(holder.layoutPosition)?.let {
                callback.onDeleteClick(it, holder.layoutPosition)
            }
        }
    }

    companion object {
        fun formatBookTitle(bookName: String, bookAuthor: String): String {
            val name = bookName.trim()
            val author = bookAuthor.trim()
            return when {
                name.isNotEmpty() && author.isNotEmpty() -> "$name · $author"
                name.isNotEmpty() -> name
                else -> author
            }
        }
    }

    interface Callback {

        fun onItemClick(bookmark: Bookmark, position: Int)
        fun onEditClick(bookmark: Bookmark, position: Int)
        fun onDeleteClick(bookmark: Bookmark, position: Int)

    }

}

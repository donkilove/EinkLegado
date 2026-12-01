package io.legado.app.help.sync

import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookProgress

/**
 * 阅读进度合并（v6）：**以最后操作的那台设备为准**。
 *
 * 与旧版「只前进」的区别：
 * - 比较 [BookProgress.durChapterTime]（最后阅读/翻页/跳章时间戳），较新的一端胜出；
 * - 支持用户误跳章节后手动往回翻，或从头重读一本书并同步到其他设备；
 * - 时间戳相同时（如历史数据均为 0），回退到「章节/位置更靠后者胜出」兜底。
 *
 * ## 未读默认书保护
 *
 * 新建或刚导入/同步重建的书默认 `durChapterIndex == 0 && durChapterPos == 0 && durChapterTitle == null`，
 * 但 `Book` 构造函数历史上把 `durChapterTime` 默认设成 `System.currentTimeMillis()`。
 * 若不加保护，一台刚导入同书但还没翻开的设备会把另一台已读到第 50 章的进度冲回第 0 章。
 *
 * 因此：[hasBeenOpened] 判定一本书是否真正被阅读过；未读默认书既不向外广播，也不能覆盖已有阅读进度。
 */
object ProgressMerge {

    enum class Comparison {
        REMOTE_NEWER,
        LOCAL_NEWER,
        EQUAL
    }

    /** 与 `books` 表 `(name, author)` 唯一索引一致的逻辑键 */
    fun bookKey(name: String, author: String): String = name + "\u0001" + author

    fun bookKey(book: Book): String = bookKey(book.name, book.author)

    fun bookKey(progress: BookProgress): String = bookKey(progress.name, progress.author)

    /**
     * 这条进度是否代表「用户真的打开读过」（而非刚导入/刚同步重建的空白占位）。
     */
    fun hasBeenOpened(progress: BookProgress): Boolean =
        progress.durChapterIndex > 0 ||
            progress.durChapterPos > 0 ||
            !progress.durChapterTitle.isNullOrBlank()

    fun hasBeenOpened(book: Book): Boolean =
        book.durChapterIndex > 0 ||
            book.durChapterPos > 0 ||
            !book.durChapterTitle.isNullOrBlank()

    /**
     * 对比本地进度与远端进度，按「最后操作胜出」给出方向。
     */
    fun compare(local: BookProgress, remote: BookProgress): Comparison {
        if (local.durChapterIndex == remote.durChapterIndex &&
            local.durChapterPos == remote.durChapterPos
        ) {
            return Comparison.EQUAL
        }

        val localOpened = hasBeenOpened(local)
        val remoteOpened = hasBeenOpened(remote)
        if (!remoteOpened && localOpened) return Comparison.LOCAL_NEWER
        if (remoteOpened && !localOpened) return Comparison.REMOTE_NEWER

        return when {
            remote.durChapterTime > local.durChapterTime -> Comparison.REMOTE_NEWER
            remote.durChapterTime < local.durChapterTime -> Comparison.LOCAL_NEWER
            isAheadOf(remote, local) -> Comparison.REMOTE_NEWER
            else -> Comparison.LOCAL_NEWER
        }
    }

    fun shouldApply(local: BookProgress, remote: BookProgress): Boolean =
        compare(local, remote) == Comparison.REMOTE_NEWER

    fun shouldApply(localBook: Book, remote: BookProgress): Boolean =
        shouldApply(BookProgress(localBook), remote)

    /**
     * 从多台远端设备的进度映射中，按「最后操作胜出」选出每本书的胜出进度。
     */
    fun mergeRemoteProgresses(
        remoteDevices: List<Map<String, BookProgress>>
    ): Map<String, BookProgress> {
        val merged = LinkedHashMap<String, BookProgress>()
        remoteDevices.forEach { deviceMap ->
            deviceMap.values.forEach { candidate ->
                if (!hasBeenOpened(candidate)) return@forEach
                val key = bookKey(candidate)
                val existing = merged[key]
                if (existing == null || shouldApply(existing, candidate)) {
                    merged[key] = candidate
                }
            }
        }
        return merged
    }

    /**
     * 找出本地书架中需要被远端进度更新的条目。
     * 返回 `(bookKey -> 胜出的远端进度)`，只包含真正发生变化的书。
     */
    fun planLocalUpdates(
        localBooks: List<BookProgress>,
        remoteMerged: Map<String, BookProgress>
    ): Map<String, BookProgress> {
        val updates = LinkedHashMap<String, BookProgress>()
        localBooks.forEach { local ->
            val key = bookKey(local)
            val remote = remoteMerged[key] ?: return@forEach
            if (shouldApply(local, remote)) {
                updates[key] = remote
            }
        }
        return updates
    }

    fun isAheadOf(candidate: BookProgress, target: BookProgress): Boolean =
        candidate.durChapterIndex > target.durChapterIndex ||
            (candidate.durChapterIndex == target.durChapterIndex &&
                candidate.durChapterPos > target.durChapterPos)
}

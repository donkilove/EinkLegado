package io.legado.app.help.sync

import androidx.annotation.Keep
import io.legado.app.constant.BookType
import io.legado.app.data.entities.Book
import io.legado.app.utils.GSON

/**
 * 书架书籍元数据（v6）。
 *
 * 与 v4 [BookSync] 的核心区别：
 * 1. **剔除了高频阅读进度字段**（`durChapterIndex` / `durChapterPos` / `durChapterTitle` / `durChapterTime`），
 *    进度完全交给 `sync_v6/devices/<deviceId>.json` 独立通道，彻底斩断「翻一页书就触发全书架冲突」的根因。
 * 2. **WebDAV 书重建使用唯一虚拟占位 `bookUrl`**（`webdav-pending://<hash>`），
 *    彻底修复旧版所有 WebDAV 书共用空串 `""` 导致 `@PrimaryKey bookUrl` 撞车、只活下来最后 1 本的致命缺陷。
 */
@Keep
data class ShelfBookMeta(
    val name: String = "",
    val author: String = "",
    val bookUrl: String = "",
    val origin: String = "",
    val originName: String = "",
    val kind: String? = null,
    val coverUrl: String? = null,
    val intro: String? = null,
    val group: Long = 0,
    val order: Int = 0,
    val totalChapterNum: Int = 0,
    val customTag: String? = null,
    val customCoverUrl: String? = null,
    val customIntro: String? = null
) {

    fun key(): String = name + "\u0001" + author

    fun isLocalFile(): Boolean =
        origin.startsWith(BookType.localTag) || origin.startsWith(BookType.webDavTag)

    fun isWebBook(): Boolean = origin.isNotEmpty() && !isLocalFile()

    fun isWebDavBook(): Boolean = origin.startsWith(BookType.webDavTag)

    /** 本机能否仅凭本条元数据重建出可打开的书 */
    fun restorable(): Boolean =
        (isWebBook() && bookUrl.isNotBlank()) || isWebDavBook()

    /**
     * 还原成可写回书架的 [Book]。
     *
     * 注意 `durChapterTime = 0L`：刚重建的书从未被本机打开过，绝不能用当前时间覆盖云端已有进度。
     */
    fun toBook(): Book = Book(
        bookUrl = when {
            isWebBook() -> bookUrl
            isWebDavBook() -> webDavPlaceholderUrl(origin, name, author)
            else -> ""
        },
        name = name,
        author = author,
        origin = origin,
        originName = originName,
        kind = kind,
        coverUrl = coverUrl,
        intro = intro,
        type = if (isLocalFile()) BookType.text or BookType.local else BookType.text,
        group = group,
        order = order,
        durChapterIndex = 0,
        durChapterPos = 0,
        durChapterTitle = null,
        durChapterTime = 0L,
        totalChapterNum = totalChapterNum,
        customTag = customTag,
        customCoverUrl = customCoverUrl,
        customIntro = customIntro
    )

    /** 对比与本地已有 Book 的元数据是否真的发生变化，避免无变更时误报同步数量 */
    fun hasMetadataDiff(book: Book): Boolean =
        book.group != group ||
            book.order != order ||
            book.totalChapterNum != totalChapterNum ||
            book.customTag != customTag ||
            book.customCoverUrl != customCoverUrl ||
            book.customIntro != customIntro ||
            (origin.isNotBlank() && book.origin != origin && isWebDavBook())

    companion object {
        const val WEBDAV_PENDING_PREFIX = "webdav-pending://"

        fun isPlaceholderUrl(url: String): Boolean = url.startsWith(WEBDAV_PENDING_PREFIX)

        /**
         * 为尚未按需下载到本地的 WebDAV 书生成稳定且唯一的占位主键。
         * 不同 WebDAV 书的 `origin`（或 `name+author`）不同，因此绝不撞主键。
         */
        fun webDavPlaceholderUrl(origin: String, name: String, author: String): String {
            val seed = if (origin.isNotBlank()) origin else "$name\u0001$author"
            return WEBDAV_PENDING_PREFIX + SyncFingerprint.sha256Hex(seed).take(32)
        }

        fun from(book: Book): ShelfBookMeta {
            val localFile = book.origin.startsWith(BookType.localTag) ||
                book.origin.startsWith(BookType.webDavTag)
            return ShelfBookMeta(
                name = book.name,
                author = book.author,
                bookUrl = if (localFile) "" else book.bookUrl,
                origin = book.origin,
                originName = book.originName,
                kind = book.kind,
                coverUrl = book.coverUrl,
                intro = book.intro,
                group = book.group,
                order = book.order,
                totalChapterNum = book.totalChapterNum,
                customTag = book.customTag,
                customCoverUrl = book.customCoverUrl,
                customIntro = book.customIntro
            )
        }

        fun fromLegacy(legacy: BookSync): ShelfBookMeta = ShelfBookMeta(
            name = legacy.name,
            author = legacy.author,
            bookUrl = legacy.bookUrl,
            origin = legacy.origin,
            originName = legacy.originName,
            kind = legacy.kind,
            coverUrl = legacy.coverUrl,
            intro = legacy.intro,
            group = legacy.group,
            order = legacy.order,
            totalChapterNum = legacy.totalChapterNum,
            customTag = legacy.customTag,
            customCoverUrl = legacy.customCoverUrl,
            customIntro = legacy.customIntro
        )
    }
}

/**
 * 书架 + 回收站联合三方合并结果。
 *
 * 把「在书架 / 在回收站 / 已彻底删除」当成同一本书的状态迁移来合并，
 * 从而同时支持：
 * - A 删书 → B 移入回收站；
 * - A 从回收站恢复 → B 从回收站恢复回书架（绝不借尸还魂再删掉）；
 * - A 彻底删除 → B 移除回收站条目；
 * - A 加书 X + B 加书 Y → 两本都保留；
 * - 不可重建的纯本地书（`loc_book`）在另一台设备上不造僵尸条目，但在云端保留元数据不误删。
 */
data class ShelfBooksMergeResult(
    val mergedBooks: List<ShelfBookMeta>,
    val mergedTrash: List<BookTrashSync>,
    val toInsertBooks: List<ShelfBookMeta>,
    val toUpdateBooks: List<ShelfBookMeta>,
    val toMoveToTrash: List<BookTrashSync>,
    val toRestoreFromTrash: List<ShelfBookMeta>,
    val toDeleteFromTrash: List<BookTrashSync>,
    val changedLocal: Boolean,
    val changedRemote: Boolean
) {
    val localChangeCount: Int
        get() = toInsertBooks.size + toUpdateBooks.size + toMoveToTrash.size +
            toRestoreFromTrash.size + toDeleteFromTrash.size
}

object ShelfSync {

    private sealed interface EntryState {
        data object Absent : EntryState
        data class Active(val meta: ShelfBookMeta, val sig: String) : EntryState
        data class Trashed(val trash: BookTrashSync, val sig: String) : EntryState
    }

    private fun stateOf(
        book: ShelfBookMeta?,
        trash: BookTrashSync?
    ): EntryState = when {
        book != null -> EntryState.Active(book, GSON.toJson(book))
        trash != null -> EntryState.Trashed(trash, GSON.toJson(trash))
        else -> EntryState.Absent
    }

    private fun stateSignature(state: EntryState): String = when (state) {
        EntryState.Absent -> "ABSENT"
        is EntryState.Active -> "ACTIVE:${state.sig}"
        is EntryState.Trashed -> "TRASH:${state.sig}"
    }

    fun merge(
        baseBooks: List<ShelfBookMeta>?,
        baseTrash: List<BookTrashSync>?,
        localBooks: List<ShelfBookMeta>,
        localTrash: List<BookTrashSync>,
        remoteBooks: List<ShelfBookMeta>?,
        remoteTrash: List<BookTrashSync>?
    ): ShelfBooksMergeResult {
        if (remoteBooks == null && remoteTrash == null) {
            return ShelfBooksMergeResult(
                mergedBooks = localBooks,
                mergedTrash = localTrash,
                toInsertBooks = emptyList(),
                toUpdateBooks = emptyList(),
                toMoveToTrash = emptyList(),
                toRestoreFromTrash = emptyList(),
                toDeleteFromTrash = emptyList(),
                changedLocal = false,
                changedRemote = localBooks.isNotEmpty() || localTrash.isNotEmpty()
            )
        }

        val localBookMap = localBooks.associateBy { it.key() }
        val localTrashMap = localTrash.associateBy { it.key() }
        val remoteBookMap = remoteBooks.orEmpty().associateBy { it.key() }
        val remoteTrashMap = remoteTrash.orEmpty().associateBy { it.key() }

        val mergedBooks = ArrayList<ShelfBookMeta>()
        val mergedTrash = ArrayList<BookTrashSync>()
        val toInsertBooks = ArrayList<ShelfBookMeta>()
        val toUpdateBooks = ArrayList<ShelfBookMeta>()
        val toMoveToTrash = ArrayList<BookTrashSync>()
        val toRestoreFromTrash = ArrayList<ShelfBookMeta>()
        val toDeleteFromTrash = ArrayList<BookTrashSync>()
        var changedRemote = false

        val hasBase = baseBooks != null || baseTrash != null
        val baseBookMap = baseBooks.orEmpty().associateBy { it.key() }
        val baseTrashMap = baseTrash.orEmpty().associateBy { it.key() }

        val allKeys = LinkedHashSet<String>().apply {
            addAll(baseBookMap.keys)
            addAll(baseTrashMap.keys)
            addAll(localBookMap.keys)
            addAll(localTrashMap.keys)
            addAll(remoteBookMap.keys)
            addAll(remoteTrashMap.keys)
        }

        for (k in allKeys) {
            val lState = stateOf(localBookMap[k], localTrashMap[k])
            val rState = stateOf(remoteBookMap[k], remoteTrashMap[k])

            if (!hasBase) {
                // 首次绑定：安全并集
                when {
                    lState is EntryState.Active && rState is EntryState.Active -> {
                        // 两边都有这本书：以云端元数据更新本地（仅当有差异）
                        mergedBooks.add(rState.meta)
                        if (lState.sig != rState.sig) {
                            toUpdateBooks.add(rState.meta)
                        }
                    }

                    lState is EntryState.Active && rState is EntryState.Absent -> {
                        mergedBooks.add(lState.meta)
                        changedRemote = true
                    }

                    lState is EntryState.Active && rState is EntryState.Trashed -> {
                        // 首次绑定老设备有书、云端在回收站：保守保留本地书，避免首次绑定就丢书
                        mergedBooks.add(lState.meta)
                        changedRemote = true
                    }

                    lState is EntryState.Absent && rState is EntryState.Active -> {
                        mergedBooks.add(rState.meta)
                        if (rState.meta.restorable()) {
                            toInsertBooks.add(rState.meta)
                        }
                    }

                    lState is EntryState.Absent && rState is EntryState.Trashed -> {
                        // 保留云端回收站记录，但新设备原本就没有这本书，不往本机插入空壳回收站行
                        mergedTrash.add(rState.trash)
                    }

                    lState is EntryState.Trashed && rState is EntryState.Active -> {
                        mergedBooks.add(rState.meta)
                        toRestoreFromTrash.add(rState.meta)
                    }

                    lState is EntryState.Trashed && rState is EntryState.Trashed -> {
                        val mergedItem = if (rState.trash.deletedAt >= lState.trash.deletedAt) {
                            rState.trash
                        } else {
                            lState.trash
                        }
                        mergedTrash.add(mergedItem)
                        if (mergedItem != rState.trash) changedRemote = true
                    }

                    lState is EntryState.Trashed && rState is EntryState.Absent -> {
                        mergedTrash.add(lState.trash)
                        changedRemote = true
                    }

                    else -> Unit
                }
                continue
            }

            // 有基线：三方状态合并
            val bState = stateOf(baseBookMap[k], baseTrashMap[k])

            // 特殊保护：对于「另一台设备的纯本地书（本机不可重建）」，
            // 它在 base 中存在但本机从未落库（lState == Absent），绝不能误判成「本机把它删了」。
            val nonRestorableRemoteOnly = bState is EntryState.Active &&
                !bState.meta.restorable() &&
                lState is EntryState.Absent

            val effectiveLState = if (nonRestorableRemoteOnly) bState else lState
            val bSig = stateSignature(bState)
            val lSig = stateSignature(effectiveLState)
            val rSig = stateSignature(rState)

            val localChanged = lSig != bSig
            val remoteChanged = rSig != bSig

            val target: EntryState = when {
                !localChanged && !remoteChanged -> effectiveLState
                !localChanged && remoteChanged -> rState
                localChanged && !remoteChanged -> {
                    changedRemote = true
                    effectiveLState
                }

                // 两边都改了同一本书的状态
                lSig == rSig -> effectiveLState
                else -> {
                    // 冲突兜底：优先保留 Active（避免误删），均为 Active 时本地优先，均为 Trashed 时取较新删除时间
                    when {
                        effectiveLState is EntryState.Active && rState is EntryState.Active -> {
                            changedRemote = true
                            effectiveLState
                        }

                        effectiveLState is EntryState.Active -> {
                            changedRemote = true
                            effectiveLState
                        }

                        rState is EntryState.Active -> rState
                        effectiveLState is EntryState.Trashed && rState is EntryState.Trashed -> {
                            if (effectiveLState.trash.deletedAt >= rState.trash.deletedAt) {
                                changedRemote = true
                                effectiveLState
                            } else {
                                rState
                            }
                        }

                        effectiveLState is EntryState.Trashed -> {
                            changedRemote = true
                            effectiveLState
                        }

                        else -> rState
                    }
                }
            }

            // 写入合并集合
            when (target) {
                is EntryState.Active -> mergedBooks.add(target.meta)
                is EntryState.Trashed -> mergedTrash.add(target.trash)
                EntryState.Absent -> Unit
            }

            // 翻译成对本机真实状态的动作
            applyTransition(
                currentLocal = lState,
                target = target,
                toInsertBooks = toInsertBooks,
                toUpdateBooks = toUpdateBooks,
                toMoveToTrash = toMoveToTrash,
                toRestoreFromTrash = toRestoreFromTrash,
                toDeleteFromTrash = toDeleteFromTrash
            )
        }

        val changedLocal = toInsertBooks.isNotEmpty() ||
            toUpdateBooks.isNotEmpty() ||
            toMoveToTrash.isNotEmpty() ||
            toRestoreFromTrash.isNotEmpty() ||
            toDeleteFromTrash.isNotEmpty()

        return ShelfBooksMergeResult(
            mergedBooks = mergedBooks.sortedWith(compareBy({ it.name }, { it.author })),
            mergedTrash = mergedTrash.sortedWith(compareBy({ it.name }, { it.author })),
            toInsertBooks = toInsertBooks,
            toUpdateBooks = toUpdateBooks,
            toMoveToTrash = toMoveToTrash,
            toRestoreFromTrash = toRestoreFromTrash,
            toDeleteFromTrash = toDeleteFromTrash,
            changedLocal = changedLocal,
            changedRemote = changedRemote
        )
    }

    private fun applyTransition(
        currentLocal: EntryState,
        target: EntryState,
        toInsertBooks: MutableList<ShelfBookMeta>,
        toUpdateBooks: MutableList<ShelfBookMeta>,
        toMoveToTrash: MutableList<BookTrashSync>,
        toRestoreFromTrash: MutableList<ShelfBookMeta>,
        toDeleteFromTrash: MutableList<BookTrashSync>
    ) {
        when (target) {
            is EntryState.Active -> when (currentLocal) {
                is EntryState.Active -> {
                    if (currentLocal.sig != target.sig) {
                        toUpdateBooks.add(target.meta)
                    }
                }

                is EntryState.Trashed -> {
                    toRestoreFromTrash.add(target.meta)
                }

                EntryState.Absent -> {
                    if (target.meta.restorable()) {
                        toInsertBooks.add(target.meta)
                    }
                }
            }

            is EntryState.Trashed -> when (currentLocal) {
                is EntryState.Active -> {
                    toMoveToTrash.add(target.trash)
                }

                is EntryState.Trashed, EntryState.Absent -> Unit
            }

            EntryState.Absent -> when (currentLocal) {
                is EntryState.Trashed -> {
                    toDeleteFromTrash.add(currentLocal.trash)
                }

                is EntryState.Active -> {
                    // 云端既不在书架也不在回收站（例如已被彻底删除超过 30 天），本机仍留着则移入回收站而非直接静默物理删除
                    toMoveToTrash.add(
                        BookTrashSync(
                            name = currentLocal.meta.name,
                            author = currentLocal.meta.author,
                            deletedAt = System.currentTimeMillis()
                        )
                    )
                }

                EntryState.Absent -> Unit
            }
        }
    }
}

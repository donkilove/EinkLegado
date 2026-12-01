package io.legado.app.help.sync

import androidx.annotation.Keep
import io.legado.app.constant.BookType
import io.legado.app.data.entities.Book

/**
 * 书架同步的传输对象。
 *
 * 为什么不直接序列化 [Book]：
 *
 * 1. **`Book.ReadConfig` 里有 `java.time.LocalDate`**，Gson 反射序列化它会在
 *    JDK 17 上抛 `InaccessibleObjectException`（单元测试直接失败），
 *    在 Android 上同样属于不可靠的反射路径。
 * 2. 有些字段必须按**便携性**筛选，而不是原样搬运（见下）。
 *
 * ## 哪些字段是便携的
 *
 * | 字段 | 便携 | 原因 |
 * |---|---|---|
 * | `bookUrl`（网络书） | ✅ | 书源站点上的详情页 URL，跨设备同一本书 |
 * | `bookUrl`（WebDAV 书） | ❌ | 是**本机**保存位置，各设备路径不同 |
 * | `bookUrl`（本地书） | ❌ | 是**本机**文件路径或 content:// |
 * | `origin` | ✅ | 书源 URL / `webDav::<url>` / `loc_book`，都跨设备有意义 |
 * | `originName` | ✅ | 文件名或书源书名，跨设备一致 |
 *
 * 身份是 `name + author`，与 `books` 表的唯一索引一致。
 */
@Keep
data class BookSync(
    val name: String = "",
    val author: String = "",
    /**
     * 便携形式的 `bookUrl`。
     *
     * 网络书是书源详情页 URL，直接用；WebDAV 书与本地书留空
     * （它们靠 `origin` 重新定位，见 [restorable]）。
     */
    val bookUrl: String = "",
    /** 书源 URL / `webDav::<url>` / `loc_book` */
    val origin: String = "",
    /** 书源名，或本地书籍文件名 */
    val originName: String = "",
    /** 书源侧的小说分类 */
    val kind: String? = null,
    val coverUrl: String? = null,
    val intro: String? = null,
    /** 所属分组（位掩码），跨设备有意义 */
    val group: Long = 0,
    /** 手动排序 */
    val order: Int = 0,
    val durChapterIndex: Int = 0,
    val durChapterPos: Int = 0,
    val durChapterTitle: String? = null,
    val durChapterTime: Long = 0L,
    val totalChapterNum: Int = 0,
    val customTag: String? = null,
    val customCoverUrl: String? = null,
    val customIntro: String? = null
) {

    /** 逻辑身份：与 `books` 表的 `(name, author)` 唯一索引一致 */
    fun key(): String = name + "\u0001" + author

    /** 是否为本地书（含 WebDAV 书、压缩包内书籍）：它们的 `bookUrl` 是设备本地路径，不可搬运 */
    private fun isLocalFile(): Boolean =
        origin.startsWith(BookType.localTag) || origin.startsWith(BookType.webDavTag)

    /** 是否为网络书：`bookUrl` 是书源站点上的详情页 URL */
    private fun isWebBook(): Boolean = origin.isNotEmpty() && !isLocalFile()

    /**
     * 这台设备能否只凭本条记录**重建**出一本可打开的书。
     *
     * 三种情况：
     *
     * - **网络书**：`bookUrl` 是书源 URL，可直接重建。这正是
     *   [io.legado.app.ui.main.bookshelf.BookshelfViewModel.addBookByUrl] 的做法
     *   ——给它 `bookUrl` + `origin` 就能重新取到目录与正文。
     * - **WebDAV 书**：`bookUrl` 是本机路径不可用，但 `origin` 里的
     *   `webDav::<云端地址>` 是便携的，且「按需下载」会在打开时把文件拉回来。
     *   因此也用空 `bookUrl` 重建，由 [io.legado.app.model.localBook.LocalBook]
     *   在首次读取时补上真实路径。
     * - **本地书**：文件在原来那台机器的磁盘上，新设备上**根本不存在**。
     *   重建只会得到一条点开就报「文件不存在」的僵尸记录，故不重建。
     */
    fun restorable(): Boolean = isWebBook() || origin.startsWith(BookType.webDavTag)

    /**
     * 还原成可写回书架的 [Book]。
     *
     * 只恢复书架与阅读必需字段。`readConfig`（每本书的排版覆盖）、
     * `variable`、`latestChapterTitle` 等不搬运：前者无法安全序列化，
     * 后两者是各设备自行刷新的缓存，同步过去只会互相干扰。
     *
     * 注意 `bookUrl` 只在网络书时保留；WebDAV 书留空，
     * 由 `LocalBook.getLocalUri()` 在首次读取时按 `originName` 找到/下载文件后回填。
     */
    fun toBook(): Book = Book(
        bookUrl = if (isWebBook()) bookUrl else "",
        name = name,
        author = author,
        origin = origin,
        originName = originName,
        kind = kind,
        coverUrl = coverUrl,
        intro = intro,
        // 本地/WebDAV 书必须带本地类型位，否则书架按「网络书」归类，
        // 且 isLocal 判定会走 type==0 的兜底分支
        type = if (isLocalFile()) BookType.text or BookType.local else BookType.text,
        group = group,
        order = order,
        durChapterIndex = durChapterIndex,
        durChapterPos = durChapterPos,
        durChapterTitle = durChapterTitle,
        durChapterTime = durChapterTime,
        totalChapterNum = totalChapterNum,
        customTag = customTag,
        customCoverUrl = customCoverUrl,
        customIntro = customIntro
    )

    companion object {

        /**
         * 从本地书籍提取同步字段。
         *
         * 便携性筛选：
         * - `bookUrl` 仅网络书携带；WebDAV 书与本地书留空（各设备路径不同）
         * - 不带 `tocUrl`、`variable`、`latestChapterTitle`、`latestChapterTime`、
         *   `lastCheckTime`、`lastCheckCount`、`syncTime`、`readConfig`：
         *   前三/后几项是各设备自行刷新的缓存，同步过去只会互相干扰
         */
        fun from(book: Book): BookSync {
            val localFile = book.origin.startsWith(BookType.localTag) ||
                    book.origin.startsWith(BookType.webDavTag)
            return BookSync(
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
                durChapterIndex = book.durChapterIndex,
                durChapterPos = book.durChapterPos,
                durChapterTitle = book.durChapterTitle,
                durChapterTime = book.durChapterTime,
                totalChapterNum = book.totalChapterNum,
                customTag = book.customTag,
                customCoverUrl = book.customCoverUrl,
                customIntro = book.customIntro
            )
        }
    }
}

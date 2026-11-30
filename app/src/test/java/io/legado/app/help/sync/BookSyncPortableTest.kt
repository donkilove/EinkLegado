package io.legado.app.help.sync

import io.legado.app.constant.BookType
import io.legado.app.data.entities.Book
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BookSync] 的便携性判定。
 *
 * 现场：新装平板同步后「在读的书籍」一条都没有。原因不是决策（那是另一个缺陷），
 * 而是 `applyV3` 只更新本机已有的书、**绝不新增**。当初的理由是
 * 「新增会造出 bookUrl 为空、点不开的僵尸条目」——但这个理由只对**本地书**成立。
 *
 * 网络书的 `bookUrl` 是书源站点上的详情页 URL，跨设备就是同一本书；
 * `BookshelfViewModel.addBookByUrl` 正是靠它重建书籍的。WebDAV 书的
 * `origin` 里有便携的 `webDav::<云端地址>`，配合「按需下载」也能重建。
 *
 * 因此正确做法是按**便携性**分流，而不是一律不新增。
 */
class BookSyncPortableTest {

    private fun webBook(url: String = "https://site.example.com/book/1") = Book(
        bookUrl = url,
        name = "网络书",
        author = "作者",
        origin = "https://source.example.com",
        originName = "网络书",
        type = BookType.text
    )

    private fun webDavBook() = Book(
        bookUrl = "/sdcard/Download/a.txt",
        name = "云端书",
        author = "作者",
        origin = BookType.webDavTag + "http://dav.example.com/legado/books/a.txt",
        originName = "a.txt",
        type = BookType.text or BookType.local
    )

    private fun localBook() = Book(
        bookUrl = "/sdcard/Download/local.txt",
        name = "本地书",
        author = "作者",
        origin = BookType.localTag,
        originName = "local.txt",
        type = BookType.text or BookType.local
    )

    // ---------------------------------------------------------------- 导出

    @Test
    fun `网络书导出时保留 bookUrl`() {
        val sync = BookSync.from(webBook())

        assertEquals("https://site.example.com/book/1", sync.bookUrl)
        assertTrue("网络书必须可重建", sync.restorable())
    }

    @Test
    fun `本地书导出时清空 bookUrl`() {
        val sync = BookSync.from(localBook())

        assertEquals("本地路径不能搬运到别的设备", "", sync.bookUrl)
        assertFalse("本地书的文件在别的设备上不存在，不可重建", sync.restorable())
    }

    @Test
    fun `WebDAV 书导出时清空 bookUrl 但保留 origin`() {
        val sync = BookSync.from(webDavBook())

        assertEquals("本机保存路径不能搬运", "", sync.bookUrl)
        assertEquals(
            BookType.webDavTag + "http://dav.example.com/legado/books/a.txt",
            sync.origin
        )
        assertTrue("WebDAV 书靠 origin 里的云端地址重建", sync.restorable())
    }

    @Test
    fun `导出不带各设备自行刷新的缓存字段`() {
        val book = webBook().apply {
            latestChapterTitle = "第 99 章"
            lastCheckCount = 7
        }
        val sync = BookSync.from(book)

        // DTO 里根本没有这些字段，这里固定「确实没有」的设计意图：
        // 它们若被搬运，各设备会互相覆盖对方刚刷新的结果。
        assertFalse(sync.toString().contains("第 99 章"))
    }

    // ---------------------------------------------------------------- 还原

    @Test
    fun `网络书还原后 bookUrl 指向书源站点`() {
        val book = BookSync.from(webBook()).toBook()

        assertEquals("https://site.example.com/book/1", book.bookUrl)
        assertEquals("https://source.example.com", book.origin)
        assertEquals("网络书不能被打上本地类型位", BookType.text, book.type)
    }

    @Test
    fun `本地书还原后不保留原设备的路径`() {
        val book = BookSync.from(localBook()).toBook()

        assertEquals("绝不能把别的设备的路径还原回来", "", book.bookUrl)
        // 但仍要保留本地类型位，否则书架会把它当归到「网络未分组」
        assertEquals(BookType.text or BookType.local, book.type)
    }

    @Test
    fun `WebDAV 书还原后带本地类型位且 origin 可定位云端文件`() {
        val book = BookSync.from(webDavBook()).toBook()

        assertTrue("WebDAV 书必须是本地类型，才会走本地文件的按需下载路径", book.type and BookType.local > 0)
        assertTrue(book.origin.startsWith(BookType.webDavTag))
    }

    @Test
    fun `还原保留阅读进度与书架归属`() {
        val source = webBook().apply {
            group = 0b10
            order = 5
            durChapterIndex = 12
            durChapterPos = 340
            durChapterTitle = "第 13 章"
            totalChapterNum = 100
            customTag = "标签"
        }
        val book = BookSync.from(source).toBook()

        assertEquals(0b10L, book.group)
        assertEquals(5, book.order)
        assertEquals(12, book.durChapterIndex)
        assertEquals(340, book.durChapterPos)
        assertEquals("第 13 章", book.durChapterTitle)
        assertEquals(100, book.totalChapterNum)
        assertEquals("标签", book.customTag)
    }

    @Test
    fun `序列化往返后书籍身份不变`() {
        val sync = BookSync.from(webBook())
        val roundTrip = BookSync.from(sync.toBook())

        assertEquals("往返后 (name, author) 必须一致，否则同步会当成两本不同的书", sync.key(), roundTrip.key())
    }

    @Test
    fun `压缩包内解出的本地书视为本地书`() {
        // importArchiveFile 会把 origin 写成 "loc_book::<压缩包名>"，
        // 用 origin == localTag 比较会漏掉这类书，把它们误当成网络书搬运本地路径。
        val archived = Book(
            bookUrl = "/sdcard/Download/unzipped.txt",
            name = "压缩包书",
            author = "作者",
            origin = BookType.localTag + "::archive.rar",
            originName = "unzipped.txt",
            type = BookType.text or BookType.local or BookType.archive
        )

        assertFalse(BookSync.from(archived).restorable())
        assertEquals(BookSync.from(archived).bookUrl, "")
    }

    @Test
    fun `空 origin 的书籍不可重建`() {
        // 脏数据兜底：origin 为空时无法判断这是哪类书，宁可跳过也不新增
        val broken = BookSync(name = "x", author = "y", bookUrl = "", origin = "")
        assertFalse(broken.restorable())
    }
}

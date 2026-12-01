package io.legado.app.help.sync

import io.legado.app.constant.BookType
import io.legado.app.data.entities.Book
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AC-4 / AC-6：书架元数据（不含进度）+ 回收站联合三方合并 + 多本 WebDAV 书唯一占位主键。
 */
class ShelfSyncTest {

    private fun webBook(name: String, author: String = "作者", group: Long = 0L) = ShelfBookMeta(
        name = name,
        author = author,
        bookUrl = "https://src.example.com/$name",
        origin = "https://src.example.com",
        originName = "测试源",
        group = group
    )

    private fun webDavBook(name: String, file: String) = ShelfBookMeta(
        name = name,
        author = "作者",
        bookUrl = "",
        origin = "${BookType.webDavTag}https://dav.jianguoyun.com/dav/legado/books/$file",
        originName = file
    )

    private fun localOnlyBook(name: String) = ShelfBookMeta(
        name = name,
        author = "作者",
        bookUrl = "",
        origin = BookType.localTag,
        originName = "$name.txt"
    )

    @Test
    fun `多本 WebDAV 书还原后的 bookUrl 彼此唯一且带占位前缀`() {
        val b1 = webDavBook("三体", "santi.epub").toBook()
        val b2 = webDavBook("球状闪电", "ball.epub").toBook()
        val b3 = webDavBook("流浪地球", "earth.txt").toBook()

        assertTrue(ShelfBookMeta.isPlaceholderUrl(b1.bookUrl))
        assertTrue(ShelfBookMeta.isPlaceholderUrl(b2.bookUrl))
        assertTrue(ShelfBookMeta.isPlaceholderUrl(b3.bookUrl))
        assertEquals(3, setOf(b1.bookUrl, b2.bookUrl, b3.bookUrl).size)
        assertEquals(0L, b1.durChapterTime)
    }

    @Test
    fun `翻页改变进度不会改变书架域哈希`() {
        val bookBefore = Book(
            bookUrl = "https://src.example.com/1",
            name = "三体",
            author = "刘慈欣",
            origin = "https://src.example.com",
            durChapterIndex = 1,
            durChapterPos = 10,
            durChapterTime = 1000L
        )
        val bookAfter = bookBefore.copy(durChapterIndex = 50, durChapterPos = 900, durChapterTime = 99999L)

        val h1 = ShelfDomain(books = listOf(ShelfBookMeta.from(bookBefore))).contentHash()
        val h2 = ShelfDomain(books = listOf(ShelfBookMeta.from(bookAfter))).contentHash()
        assertEquals("阅读进度变化绝不能污染书架指纹", h1, h2)
    }

    @Test
    fun `一端删书移入回收站另一端同步跟进移入`() {
        val b1 = webBook("三体")
        val trash = BookTrashSync("三体", "作者", deletedAt = 5000L)

        val res = ShelfSync.merge(
            baseBooks = listOf(b1),
            baseTrash = emptyList(),
            localBooks = listOf(b1),
            localTrash = emptyList(),
            remoteBooks = emptyList(),
            remoteTrash = listOf(trash)
        )

        assertTrue(res.changedLocal)
        assertFalse(res.changedRemote)
        assertEquals(1, res.toMoveToTrash.size)
        assertEquals(5000L, res.toMoveToTrash.first().deletedAt)
        assertTrue(res.mergedBooks.isEmpty())
        assertEquals(1, res.mergedTrash.size)
    }

    @Test
    fun `一端从回收站恢复书籍另一端同步恢复绝不借尸还魂再删掉`() {
        val b1 = webBook("三体")
        val trash = BookTrashSync("三体", "作者", deletedAt = 5000L)

        val res = ShelfSync.merge(
            baseBooks = emptyList(),
            baseTrash = listOf(trash),
            localBooks = emptyList(),
            localTrash = listOf(trash),
            remoteBooks = listOf(b1),
            remoteTrash = emptyList()
        )

        assertTrue(res.changedLocal)
        assertFalse(res.changedRemote)
        assertEquals(1, res.toRestoreFromTrash.size)
        assertEquals("三体", res.toRestoreFromTrash.first().name)
        assertTrue(res.mergedTrash.isEmpty())
        assertEquals(1, res.mergedBooks.size)
    }

    @Test
    fun `一端彻底删除回收站条目另一端同步清理`() {
        val trash = BookTrashSync("三体", "作者", deletedAt = 5000L)

        val res = ShelfSync.merge(
            baseBooks = emptyList(),
            baseTrash = listOf(trash),
            localBooks = emptyList(),
            localTrash = listOf(trash),
            remoteBooks = emptyList(),
            remoteTrash = emptyList()
        )

        assertTrue(res.changedLocal)
        assertEquals(1, res.toDeleteFromTrash.size)
        assertTrue(res.mergedTrash.isEmpty())
    }

    @Test
    fun `另一台设备的纯本地书本机不重建但云端元数据不会被误删`() {
        val locBook = localOnlyBook("私人笔记")
        assertFalse(locBook.restorable())

        val res = ShelfSync.merge(
            baseBooks = listOf(locBook),
            baseTrash = emptyList(),
            localBooks = emptyList(), // 本机从未落库这本纯本地书
            localTrash = emptyList(),
            remoteBooks = listOf(locBook),
            remoteTrash = emptyList()
        )

        assertFalse(res.changedLocal)
        assertFalse("本机不应误判成把对方的纯本地书删了", res.changedRemote)
        assertEquals(1, res.mergedBooks.size)
        assertEquals("私人笔记", res.mergedBooks.first().name)
    }
}

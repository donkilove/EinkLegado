package io.legado.app.help.sync

import androidx.room.Room
import io.legado.app.constant.BookType
import io.legado.app.data.AppDatabase
import io.legado.app.data.DbProvider
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.ReplaceRule
import io.legado.app.testing.TestApplication
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * Robolectric 真实 SQLite 落库测试（AC-4 / AC-6）：
 * - 验证多本 WebDAV 书重建绝不因主键撞车互相覆盖；
 * - 验证替换规则开关/排序修改就地更新，不产生重复行；
 * - 验证分组重命名、书源编辑、回收站移入与恢复真实落库。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = TestApplication::class)
class SyncV6DaoTest {

    private lateinit var db: AppDatabase
    private lateinit var adapter: RoomLocalSyncAdapter
    private lateinit var tempConfigFile: File

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        AppDatabase.dbCallback.skipSeedData = true
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .addCallback(AppDatabase.dbCallback)
            .build()
        DbProvider.override(db)
        tempConfigFile = File(context.cacheDir, "v6-readConfig.json").apply { delete() }
        adapter = RoomLocalSyncAdapter(
            db = db,
            deviceIdProvider = { "test-eink" },
            syncReadRecordProvider = { true },
            readConfigFileProvider = { tempConfigFile },
            onReplaceRulesChanged = {},
            onReadConfigChanged = {}
        )
    }

    @After
    fun tearDown() {
        DbProvider.reset()
        AppDatabase.dbCallback.skipSeedData = false
        db.close()
        tempConfigFile.delete()
    }

    @Test
    fun `AC-6 多本 WebDAV 书重建在真实 Room 表中全部存活无主键冲突`() {
        val remoteBooks = listOf(
            ShelfBookMeta("三体", "刘慈欣", "", "${BookType.webDavTag}https://dav/books/1.epub", "1.epub"),
            ShelfBookMeta("球状闪电", "刘慈欣", "", "${BookType.webDavTag}https://dav/books/2.epub", "2.epub"),
            ShelfBookMeta("流浪地球", "刘慈欣", "", "${BookType.webDavTag}https://dav/books/3.txt", "3.txt")
        )
        val booksResult = ShelfSync.merge(
            baseBooks = null,
            baseTrash = null,
            localBooks = emptyList(),
            localTrash = emptyList(),
            remoteBooks = remoteBooks,
            remoteTrash = emptyList()
        )
        val emptyGroups = ThreeWayMerge.merge(null, emptyList(), emptyList<BookGroup>(), key = { it.groupId.toString() }, canonical = { "" })
        val emptyBookmarks = ThreeWayMerge.merge(null, emptyList(), emptyList<io.legado.app.data.entities.Bookmark>(), key = { SyncDomainCanon.bookmarkKey(it) }, canonical = { "" })

        adapter.applyShelfDiff(booksResult, emptyGroups, emptyBookmarks)

        val stored = db.bookDao.all
        assertEquals("3 本 WebDAV 书必须全部存活，绝不能只剩最后 1 本", 3, stored.size)
        assertEquals(3, stored.map { it.bookUrl }.toSet().size)
        assertTrue(stored.all { ShelfBookMeta.isPlaceholderUrl(it.bookUrl) })
    }

    @Test
    fun `替换规则开关与排序更新就地落库不产生重复行`() {
        val initial = ReplaceRule(id = 0, name = "净化", pattern = "广告", replacement = "", isEnabled = true, order = 1)
        db.replaceRuleDao.insert(initial)
        val localBefore = db.replaceRuleDao.all
        assertEquals(1, localBefore.size)

        val remoteEdited = localBefore.first().copy(id = 9999L, isEnabled = false, order = 7)
        val repRes = ThreeWayMerge.merge(
            base = localBefore,
            local = localBefore,
            remote = listOf(remoteEdited),
            key = { SyncKeys.replaceRuleKey(it) },
            canonical = { SyncDomainCanon.canonicalReplaceRule(it) }
        )

        adapter.applyRulesDiff(
            replaceRulesResult = repRes,
            dictRulesResult = ThreeWayResult(emptyList(), emptyList(), emptyList(), false, false),
            httpTTSResult = ThreeWayResult(emptyList(), emptyList(), emptyList(), false, false),
            txtTocRulesResult = ThreeWayResult(emptyList(), emptyList(), emptyList(), false, false),
            serversResult = ThreeWayResult(emptyList(), emptyList(), emptyList(), false, false),
            searchKeywordsResult = ThreeWayResult(emptyList(), emptyList(), emptyList(), false, false),
            keyboardAssistsResult = ThreeWayResult(emptyList(), emptyList(), emptyList(), false, false)
        )

        val localAfter = db.replaceRuleDao.all
        assertEquals("必须就地更新，不能出现 2 条重复规则", 1, localAfter.size)
        assertFalse(localAfter.first().isEnabled)
        assertEquals(7, localAfter.first().order)
    }

    @Test
    fun `分组重命名与书源编辑真实写回 Room`() {
        val g1 = BookGroup(1L, "原分组名")
        val s1 = BookSource("https://s1.example", "原书源名", enabled = true)
        db.bookGroupDao.insert(g1)
        db.bookSourceDao.insert(s1)

        val gEdited = g1.copy(groupName = "新分组名")
        val sEdited = s1.copy(bookSourceName = "新书源名", enabled = false)

        val gRes = ThreeWayMerge.merge(
            base = listOf(g1),
            local = listOf(g1),
            remote = listOf(gEdited),
            keepWhenRemoteEmpty = true,
            key = { it.groupId.toString() },
            canonical = { SyncDomainCanon.canonicalJson(it) }
        )
        val sRes = ThreeWayMerge.merge(
            base = listOf(s1),
            local = listOf(s1),
            remote = listOf(sEdited),
            keepWhenRemoteEmpty = true,
            key = { it.bookSourceUrl },
            canonical = { SyncDomainCanon.canonicalJson(it) }
        )

        adapter.applyShelfDiff(
            ShelfBooksMergeResult(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), false, false),
            gRes,
            ThreeWayResult(emptyList(), emptyList(), emptyList(), false, false)
        )
        adapter.applySourcesDiff(
            sRes,
            ThreeWayResult(emptyList(), emptyList(), emptyList(), false, false),
            ThreeWayResult(emptyList(), emptyList(), emptyList(), false, false)
        )

        assertEquals("新分组名", db.bookGroupDao.all.first { it.groupId == 1L }.groupName)
        val savedSource = db.bookSourceDao.getBookSource("https://s1.example")!!
        assertEquals("新书源名", savedSource.bookSourceName)
        assertFalse(savedSource.enabled)
    }

    @Test
    fun `回收站移入与恢复真实落库`() {
        val book = Book(bookUrl = "https://src/1", name = "三体", author = "刘慈欣", origin = "https://src")
        db.bookDao.insert(book)
        val meta = ShelfBookMeta.from(book)
        val trashItem = BookTrashSync("三体", "刘慈欣", deletedAt = 12345L)

        // 1. 远端删除 → 本地移入回收站
        val delRes = ShelfSync.merge(listOf(meta), emptyList(), listOf(meta), emptyList(), emptyList(), listOf(trashItem))
        adapter.applyShelfDiff(
            delRes,
            ThreeWayResult(emptyList(), emptyList(), emptyList(), false, false),
            ThreeWayResult(emptyList(), emptyList(), emptyList(), false, false)
        )
        assertEquals(0, db.bookDao.all.size)
        assertEquals(1, db.bookTrashDao.all.size)

        // 2. 远端恢复 → 本地从回收站恢复回书架
        val restoreRes = ShelfSync.merge(emptyList(), listOf(trashItem), emptyList(), listOf(trashItem), listOf(meta), emptyList())
        adapter.applyShelfDiff(
            restoreRes,
            ThreeWayResult(emptyList(), emptyList(), emptyList(), false, false),
            ThreeWayResult(emptyList(), emptyList(), emptyList(), false, false)
        )
        assertEquals(1, db.bookDao.all.size)
        assertEquals(0, db.bookTrashDao.all.size)
        assertEquals("三体", db.bookDao.all.first().name)
    }
}

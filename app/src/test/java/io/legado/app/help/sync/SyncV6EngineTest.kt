package io.legado.app.help.sync

import io.legado.app.constant.BookType
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookGroup
import io.legado.app.data.entities.BookProgress
import io.legado.app.data.entities.BookSource
import io.legado.app.data.entities.Bookmark
import io.legado.app.data.entities.DictRule
import io.legado.app.data.entities.HttpTTS
import io.legado.app.data.entities.KeyboardAssist
import io.legado.app.data.entities.ReadRecord
import io.legado.app.data.entities.ReplaceRule
import io.legado.app.data.entities.RssReadRecord
import io.legado.app.data.entities.RssSource
import io.legado.app.data.entities.RssStar
import io.legado.app.data.entities.SearchKeyword
import io.legado.app.data.entities.Server
import io.legado.app.data.entities.TxtTocRule
import io.legado.app.lib.webdav.WebDavException
import io.legado.app.utils.GSON
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * WebDAV 同步 v6 端到端多设备集成测试（内存模拟坚果云，精确统计 HTTP 请求数）。
 *
 * 覆盖：
 * - AC-1：空服务器首次同步正常上传；
 * - AC-3：双端分别读不同书互不覆盖，翻章上传仅 1 次 PUT；
 * - AC-4：双端并发新增/编辑/删除逐条合并；
 * - AC-5：彻底修复「拉取进度后误判本地改动反手覆盖云端」的自伤缺陷；
 * - AC-7：无变更同步仅 2 次请求且不下载大书源；
 * - AC-8：云端损坏 / 401 / 429 真实透传到 SyncOutcome；
 * - AC-9：旧版 syncData.json 与 bookProgress.json 自动平滑迁移。
 */
class SyncV6EngineTest {

    private lateinit var tempRoot: File

    @Before
    fun setUp() {
        tempRoot = Files.createTempDirectory("sync-v6-test").toFile()
    }

    @After
    fun tearDown() {
        tempRoot.deleteRecursively()
    }

    // ---- 内存模拟 WebDAV（支持目录、ETag、计数、故障注入） ----

    private class FakeSyncStorage(override val rootId: String = "https://dav.jianguoyun.com/dav/legado/") : SyncStorage {
        private val dirs = LinkedHashSet<String>()
        private val files = LinkedHashMap<String, String>()
        private val etags = LinkedHashMap<String, String>()
        private var versionSeq = 0

        var listCount = 0
        var getCount = 0
        var putCount = 0
        var ensureDirCount = 0
        val requestedGets = mutableListOf<String>()
        val requestedPuts = mutableListOf<String>()

        var failWith: WebDavException? = null

        fun resetCounters() {
            listCount = 0
            getCount = 0
            putCount = 0
            ensureDirCount = 0
            requestedGets.clear()
            requestedPuts.clear()
        }

        fun seedRawFile(path: String, content: String) {
            val dir = path.substringBeforeLast("/", "")
            if (dir.isNotEmpty()) {
                var acc = ""
                dir.split("/").forEach { seg ->
                    acc += "$seg/"
                    dirs.add(acc)
                }
            }
            files[path] = content
            etags[path] = "\"etag-${++versionSeq}\""
        }

        fun readRaw(path: String): String? = files[path]

        override suspend fun listDir(relativeDir: String): List<RemoteFileMeta>? {
            failWith?.let { throw it }
            listCount++
            if (relativeDir.isNotEmpty() && relativeDir !in dirs) return null
            return files.entries
                .filter { (path, _) ->
                    path.startsWith(relativeDir) && !path.removePrefix(relativeDir).contains("/")
                }
                .map { (path, content) ->
                    RemoteFileMeta(
                        name = path.removePrefix(relativeDir),
                        lastModify = 1000L * versionSeq,
                        size = content.length.toLong(),
                        etag = etags[path].orEmpty(),
                        isDir = false
                    )
                }
        }

        override suspend fun ensureDir(relativeDir: String) {
            failWith?.let { throw it }
            ensureDirCount++
            if (relativeDir.isNotEmpty()) dirs.add(relativeDir)
        }

        override suspend fun getText(relativePath: String): String? {
            failWith?.let { throw it }
            getCount++
            requestedGets.add(relativePath)
            return files[relativePath]
        }

        override suspend fun putText(relativePath: String, content: String): String {
            failWith?.let { throw it }
            putCount++
            requestedPuts.add(relativePath)
            seedRawFile(relativePath, content)
            return etags[relativePath]!!
        }
    }

    // ---- 内存模拟单台设备的本地数据库 ----

    private class FakeLocalDevice(private val id: String) : LocalSyncAdapter {
        val books = LinkedHashMap<String, Book>()
        val trash = LinkedHashMap<String, BookTrashSync>()
        val groups = LinkedHashMap<Long, BookGroup>().apply {
            put(-1L, BookGroup(-1L, "全部"))
        }
        val bookmarks = LinkedHashMap<String, Bookmark>()
        val sources = LinkedHashMap<String, BookSource>()
        val rssSources = LinkedHashMap<String, RssSource>()
        val rssStars = LinkedHashMap<String, RssStar>()
        val replaceRules = LinkedHashMap<String, ReplaceRule>()
        val dictRules = LinkedHashMap<String, DictRule>()
        val httpTTS = LinkedHashMap<String, HttpTTS>()
        val txtTocRules = LinkedHashMap<String, TxtTocRule>()
        val servers = LinkedHashMap<String, Server>()
        val searchKeywords = LinkedHashMap<String, SearchKeyword>()
        val keyboardAssists = LinkedHashMap<String, KeyboardAssist>()
        val readRecords = LinkedHashMap<String, ReadRecord>()
        var readConfigJson: String? = """[{"fontSize":20}]"""
        /** 应用偏好（测试用：只装白名单内、能通过 SyncPrefKeys.typeOf 校验的键） */
        val prefs: MutableMap<String, String> = linkedMapOf()
        /** RSS 已读记录（键为文章链接） */
        val rssReadRecords: MutableMap<String, RssReadRecord> = linkedMapOf()

        override fun deviceId(): String = id
        override fun syncReadRecordEnabled(): Boolean = true

        fun addBook(book: Book) {
            books[ProgressMerge.bookKey(book)] = book
        }

        override fun exportDevicePayload(now: Long): DevicePayload {
            val progresses = books.values
                .filter { ProgressMerge.hasBeenOpened(it) }
                .associateBy { ProgressMerge.bookKey(it) }
                .mapValues { BookProgress(it.value) }
            val myRecords = readRecords.values.filter { it.deviceId == id }
            return DevicePayload(6, id, now, progresses, myRecords)
        }

        override fun allLocalBookProgresses(): List<BookProgress> = books.values.map { BookProgress(it) }

        override fun applyProgressUpdates(updates: Map<String, BookProgress>, syncTime: Long): Int {
            var count = 0
            updates.forEach { (k, p) ->
                val b = books[k] ?: return@forEach
                b.durChapterIndex = p.durChapterIndex
                b.durChapterPos = p.durChapterPos
                b.durChapterTitle = p.durChapterTitle
                b.durChapterTime = p.durChapterTime
                b.syncTime = syncTime
                count++
            }
            return count
        }

        override fun allLocalReadRecords(): List<ReadRecord> = readRecords.values.toList()

        override fun upsertReadRecords(records: List<ReadRecord>): Int {
            records.forEach { readRecords[ReadRecordMerge.key(it)] = it }
            return records.size
        }

        override fun exportShelf(): ShelfDomain = ShelfDomain(
            books = books.values.map { ShelfBookMeta.from(it) },
            bookTrash = trash.values.toList(),
            groups = groups.values.toList(),
            bookmarks = bookmarks.values.toList()
        )

        override fun applyShelfDiff(
            booksResult: ShelfBooksMergeResult,
            groupsResult: ThreeWayResult<BookGroup>,
            bookmarksResult: ThreeWayResult<Bookmark>
        ): Int {
            var c = 0
            booksResult.toRestoreFromTrash.forEach { meta ->
                trash.remove(meta.key())
                books[meta.key()] = meta.toBook()
                c++
            }
            booksResult.toInsertBooks.forEach { meta ->
                if (meta.restorable() && meta.key() !in books) {
                    books[meta.key()] = meta.toBook()
                    c++
                }
            }
            booksResult.toUpdateBooks.forEach { meta ->
                val b = books[meta.key()] ?: return@forEach
                if (meta.hasMetadataDiff(b)) {
                    b.group = meta.group
                    b.order = meta.order
                    b.customTag = meta.customTag
                    c++
                }
            }
            booksResult.toMoveToTrash.forEach { item ->
                if (books.remove(item.key()) != null) {
                    trash[item.key()] = item
                    c++
                }
            }
            booksResult.toDeleteFromTrash.forEach { item ->
                if (trash.remove(item.key()) != null) c++
            }
            groupsResult.toDeleteLocal.forEach { groups.remove(it.groupId); c++ }
            groupsResult.toUpsertLocal.forEach { groups[it.groupId] = it; c++ }
            bookmarksResult.toDeleteLocal.forEach { bookmarks.remove(SyncDomainCanon.bookmarkKey(it)); c++ }
            bookmarksResult.toUpsertLocal.forEach { bookmarks[SyncDomainCanon.bookmarkKey(it)] = it; c++ }
            return c
        }

        override fun exportSources(): SourcesDomain = SourcesDomain(
            sources = sources.values.toList(),
            rssSources = rssSources.values.toList(),
            rssStars = rssStars.values.toList()
        )

        override fun applySourcesDiff(
            sourcesResult: ThreeWayResult<BookSource>,
            rssSourcesResult: ThreeWayResult<RssSource>,
            rssStarsResult: ThreeWayResult<RssStar>
        ): Int {
            var c = 0
            sourcesResult.toDeleteLocal.forEach { sources.remove(it.bookSourceUrl); c++ }
            sourcesResult.toUpsertLocal.forEach { sources[it.bookSourceUrl] = it; c++ }
            rssSourcesResult.toDeleteLocal.forEach { rssSources.remove(it.sourceUrl); c++ }
            rssSourcesResult.toUpsertLocal.forEach { rssSources[it.sourceUrl] = it; c++ }
            rssStarsResult.toDeleteLocal.forEach { rssStars.remove(SyncDomainCanon.rssStarKey(it)); c++ }
            rssStarsResult.toUpsertLocal.forEach { rssStars[SyncDomainCanon.rssStarKey(it)] = it; c++ }
            return c
        }

        override fun exportRules(): RulesDomain = RulesDomain(
            replaceRules = replaceRules.values.toList(),
            dictRules = dictRules.values.toList(),
            httpTTS = httpTTS.values.toList(),
            txtTocRules = txtTocRules.values.toList(),
            servers = servers.values.toList(),
            searchKeywords = searchKeywords.values.toList(),
            keyboardAssists = keyboardAssists.values.toList()
        )

        override fun applyRulesDiff(
            replaceRulesResult: ThreeWayResult<ReplaceRule>,
            dictRulesResult: ThreeWayResult<DictRule>,
            httpTTSResult: ThreeWayResult<HttpTTS>,
            txtTocRulesResult: ThreeWayResult<TxtTocRule>,
            serversResult: ThreeWayResult<Server>,
            searchKeywordsResult: ThreeWayResult<SearchKeyword>,
            keyboardAssistsResult: ThreeWayResult<KeyboardAssist>
        ): Int {
            var c = 0
            replaceRulesResult.toDeleteLocal.forEach { replaceRules.remove(SyncKeys.replaceRuleKey(it)); c++ }
            replaceRulesResult.toUpsertLocal.forEach { replaceRules[SyncKeys.replaceRuleKey(it)] = it; c++ }
            dictRulesResult.toDeleteLocal.forEach { dictRules.remove(it.name); c++ }
            dictRulesResult.toUpsertLocal.forEach { dictRules[it.name] = it; c++ }
            httpTTSResult.toDeleteLocal.forEach { httpTTS.remove(it.name); c++ }
            httpTTSResult.toUpsertLocal.forEach { httpTTS[it.name] = it; c++ }
            txtTocRulesResult.toDeleteLocal.forEach { txtTocRules.remove(it.name); c++ }
            txtTocRulesResult.toUpsertLocal.forEach { txtTocRules[it.name] = it; c++ }
            serversResult.toDeleteLocal.forEach { servers.remove(it.name); c++ }
            serversResult.toUpsertLocal.forEach { servers[it.name] = it; c++ }
            searchKeywordsResult.toDeleteLocal.forEach { searchKeywords.remove(it.word); c++ }
            searchKeywordsResult.toUpsertLocal.forEach { searchKeywords[it.word] = it; c++ }
            keyboardAssistsResult.toDeleteLocal.forEach { keyboardAssists.remove(SyncDomainCanon.keyboardAssistKey(it)); c++ }
            keyboardAssistsResult.toUpsertLocal.forEach { keyboardAssists[SyncDomainCanon.keyboardAssistKey(it)] = it; c++ }
            return c
        }

        override fun exportConfig(): ConfigDomain = ConfigDomain(
            version = 6,
            readConfigJson = readConfigJson,
            prefs = prefs,
            rssReadRecords = exportRssReadRecords()
        )

        override fun applyConfig(config: ConfigDomain): Int {
            var changed = 0
            val newConfig = config.readConfigJson
            if (newConfig != null && newConfig != readConfigJson) {
                readConfigJson = newConfig
                changed++
            }
            val newPrefs = config.prefs
            if (newPrefs != null) {
                changed += applyPrefs(newPrefs)
            }
            return changed
        }

        override fun exportPrefs(): Map<String, String> = prefs

        override fun applyPrefs(prefs: Map<String, String>): Int {
            if (prefs.isEmpty()) return 0
            var changed = 0
            for ((k, v) in prefs) {
                if (k !in SyncPrefKeys.SYNCED) continue
                if (this.prefs[k] != v) {
                    this.prefs[k] = v
                    changed++
                }
            }
            return changed
        }

        override fun exportRssReadRecords(): List<RssReadRecord> =
            RssReadSync.limitForUpload(rssReadRecords.values.toList())

        override fun applyRssReadDiff(result: ThreeWayResult<RssReadRecord>): Int {
            if (!result.changedLocal) return 0
            var changed = 0
            result.toDeleteLocal.forEach {
                if (rssReadRecords.remove(it.record) != null) changed++
            }
            result.toUpsertLocal.forEach {
                rssReadRecords[it.record] = it
                changed++
            }
            return changed
        }
    }

    private fun engineFor(device: FakeLocalDevice, name: String, nowProvider: () -> Long = { 10_000L }): SyncV6Engine {
        val state = SyncV6State(File(tempRoot, name))
        return SyncV6Engine(state, device, clock = nowProvider)
    }

    private fun sampleBook(name: String, ch: Int = 0, time: Long = 0L, title: String? = null) = Book(
        bookUrl = "https://src.example.com/$name",
        name = name,
        author = "作者",
        origin = "https://src.example.com",
        originName = "书源",
        durChapterIndex = ch,
        durChapterPos = 0,
        durChapterTitle = title,
        durChapterTime = time
    )

    @Test
    fun `空服务器首次同步正常上传且新设备一次同步拿到书架与进度`() = runBlocking {
        val cloud = FakeSyncStorage()
        val phone = FakeLocalDevice("phone").apply {
            addBook(sampleBook("三体", ch = 25, time = 2000L, title = "第25章"))
            sources["https://src.example.com"] = BookSource("https://src.example.com", "测试书源")
            readRecords[ReadRecordMerge.key(ReadRecord("phone", "三体", 600_000L, 2000L))] =
                ReadRecord("phone", "三体", 600_000L, 2000L)
        }
        val phoneEngine = engineFor(phone, "phone-state")

        val up = phoneEngine.syncAll(cloud, withUserData = true, force = true)
        assertTrue(up.completed)
        assertTrue(up.uploadedItems > 0)

        // 全新墨水屏平板首次同步
        val eink = FakeLocalDevice("eink")
        val einkEngine = engineFor(eink, "eink-state")
        val down = einkEngine.syncAll(cloud, withUserData = true, force = true)

        assertTrue(down.completed)
        assertEquals(1, down.progressBooks)
        assertTrue(down.userDataItems > 0)
        assertEquals(25, eink.books[ProgressMerge.bookKey("三体", "作者")]?.durChapterIndex)
        assertTrue("https://src.example.com" in eink.sources)
        assertEquals(600_000L, eink.readRecords[ReadRecordMerge.key(ReadRecord("phone", "三体"))]?.readTime)
    }

    @Test
    fun `应用偏好随 config 域上传并被新设备拿到`() = runBlocking {
        val cloud = FakeSyncStorage()
        val phone = FakeLocalDevice("phone").apply {
            prefs["fontScale"] = "18"
            prefs["showRss"] = "true"
            prefs["clickActionTopLeft"] = "1"
        }
        val phoneEngine = engineFor(phone, "phone-state")
        assertTrue(phoneEngine.syncAll(cloud, withUserData = true, force = true).completed)

        // 全新设备首次同步，应拿到偏好
        val eink = FakeLocalDevice("eink")
        val einkEngine = engineFor(eink, "eink-state")
        assertTrue(einkEngine.syncAll(cloud, withUserData = true, force = true).completed)

        assertEquals("字号应同步过来", "18", eink.prefs["fontScale"])
        assertEquals("界面开关应同步过来", "true", eink.prefs["showRss"])
        assertEquals("点击区域动作应同步过来", "1", eink.prefs["clickActionTopLeft"])
    }

    @Test
    fun `敏感键即使出现在云端 config 载荷里也不会写到本机`() = runBlocking {
        val cloud = FakeSyncStorage()
        val phone = FakeLocalDevice("phone").apply {
            prefs["fontScale"] = "18"
            // 模拟被篡改的云端载荷：混入敏感键
            prefs["web_dav_password"] = "stolen"
        }
        val phoneEngine = engineFor(phone, "phone-state")
        phoneEngine.syncAll(cloud, withUserData = true, force = true)

        val eink = FakeLocalDevice("eink").apply {
            prefs["web_dav_password"] = "local-only"
        }
        val einkEngine = engineFor(eink, "eink-state")
        einkEngine.syncAll(cloud, withUserData = true, force = true)

        assertEquals("敏感键不得被云端覆盖", "local-only", eink.prefs["web_dav_password"])
        assertEquals("白名单键应正常同步", "18", eink.prefs["fontScale"])
    }

    @Test
    fun `RSS 已读记录随 config 域上传并被新设备拿到`() = runBlocking {
        val cloud = FakeSyncStorage()
        val phone = FakeLocalDevice("phone").apply {
            rssReadRecords["https://a.com/1"] = RssReadRecord(
                record = "https://a.com/1", title = "文章一", readTime = 1000L, read = true
            )
            rssReadRecords["https://a.com/2"] = RssReadRecord(
                record = "https://a.com/2", title = "文章二", readTime = 2000L, read = true
            )
        }
        val phoneEngine = engineFor(phone, "phone-state")
        assertTrue(phoneEngine.syncAll(cloud, withUserData = true, force = true).completed)

        val eink = FakeLocalDevice("eink")
        val einkEngine = engineFor(eink, "eink-state")
        assertTrue(einkEngine.syncAll(cloud, withUserData = true, force = true).completed)

        assertEquals("应拿到两条已读记录", 2, eink.rssReadRecords.size)
        assertTrue("https://a.com/1 应已读", "https://a.com/1" in eink.rssReadRecords)
        assertEquals("标题应完整同步", "文章一", eink.rssReadRecords["https://a.com/1"]?.title)
    }

    @Test
    fun `RSS 已读删除能传播到对端`() = runBlocking {
        val cloud = FakeSyncStorage()
        val phone = FakeLocalDevice("phone").apply {
            rssReadRecords["https://a.com/1"] = RssReadRecord(record = "https://a.com/1", readTime = 1000L)
            rssReadRecords["https://a.com/2"] = RssReadRecord(record = "https://a.com/2", readTime = 2000L)
        }
        val phoneEngine = engineFor(phone, "phone-state")
        phoneEngine.syncAll(cloud, withUserData = true, force = true)

        val eink = FakeLocalDevice("eink")
        val einkEngine = engineFor(eink, "eink-state")
        einkEngine.syncAll(cloud, withUserData = true, force = true)
        assertEquals("先拿到两条", 2, eink.rssReadRecords.size)

        // 手机清空历史并同步
        phone.rssReadRecords.clear()
        phoneEngine.syncAll(cloud, withUserData = true, force = true)

        // 平板再同步，应被清空（删除传播）
        einkEngine.syncAll(cloud, withUserData = true, force = true)
        assertEquals("清空应传播到对端", 0, eink.rssReadRecords.size)
    }

    @Test
    fun `旧载荷无 RSS 字段时不清空本机记录`() = runBlocking {
        val cloud = FakeSyncStorage()
        // 本机已有已读记录，但云端从未同步过该字段
        val eink = FakeLocalDevice("eink").apply {
            rssReadRecords["https://a.com/1"] = RssReadRecord(record = "https://a.com/1", readTime = 1000L)
        }
        val einkEngine = engineFor(eink, "eink-state")
        einkEngine.syncAll(cloud, withUserData = true, force = true)

        assertEquals("本机记录不应被清空", 1, eink.rssReadRecords.size)
    }

    @Test
    fun `AC-5 拉取进度后绝不会误判本地改动反手覆盖云端新书和书源`() = runBlocking {
        val cloud = FakeSyncStorage()
        var now = 100_000L
        val phone = FakeLocalDevice("phone").apply {
            addBook(sampleBook("三体", ch = 5, time = 1000L, title = "第5章"))
        }
        val eink = FakeLocalDevice("eink")
        val phoneEngine = engineFor(phone, "phone") { now }
        val einkEngine = engineFor(eink, "eink") { now }

        // 先让两端对齐
        phoneEngine.syncAll(cloud, withUserData = true, force = true)
        einkEngine.syncAll(cloud, withUserData = true, force = true)

        // 手机推进《三体》进度 + 新增《球状闪电》+ 新增书源
        now += 120_000L
        phone.books[ProgressMerge.bookKey("三体", "作者")]!!.apply {
            durChapterIndex = 12
            durChapterTitle = "第12章"
            durChapterTime = 5000L
        }
        phone.addBook(sampleBook("球状闪电"))
        phone.sources["https://new.src"] = BookSource("https://new.src", "新书源")
        phoneEngine.syncAll(cloud, withUserData = true, force = true)

        // 墨水屏本地啥也没动，点同步：必须同时拿到第 12 章进度 + 新书 + 新书源，且绝不覆盖云端
        val res = einkEngine.syncAll(cloud, withUserData = true, force = true)
        assertTrue(res.completed)
        assertEquals(12, eink.books[ProgressMerge.bookKey("三体", "作者")]?.durChapterIndex)
        assertTrue(ProgressMerge.bookKey("球状闪电", "作者") in eink.books)
        assertTrue("https://new.src" in eink.sources)
        assertEquals("墨水屏没做改动不应反向覆盖上传", 0, res.uploadedItems)
    }

    @Test
    fun `双端离线并发改不同数据合并后全部保留零丢失`() = runBlocking {
        val cloud = FakeSyncStorage()
        val phone = FakeLocalDevice("phone").apply {
            addBook(sampleBook("共同书", ch = 1, time = 1000L, title = "第1章"))
        }
        val eink = FakeLocalDevice("eink")
        val phoneEngine = engineFor(phone, "phone")
        val einkEngine = engineFor(eink, "eink")

        phoneEngine.syncAll(cloud, withUserData = true, force = true)
        einkEngine.syncAll(cloud, withUserData = true, force = true)

        // 手机离线：加《手机书》+ 读《共同书》到第 10 章
        phone.addBook(sampleBook("手机书"))
        phone.books[ProgressMerge.bookKey("共同书", "作者")]!!.apply {
            durChapterIndex = 10
            durChapterTitle = "第10章"
            durChapterTime = 2000L
        }
        phoneEngine.syncAll(cloud, withUserData = true, force = true)

        // 墨水屏离线：加《平板书》+ 改回《共同书》第 3 章（操作时间更晚=3000L，重读回退）
        eink.addBook(sampleBook("平板书"))
        eink.books[ProgressMerge.bookKey("共同书", "作者")]!!.apply {
            durChapterIndex = 3
            durChapterTitle = "第3章"
            durChapterTime = 3000L
        }
        einkEngine.syncAll(cloud, withUserData = true, force = true)

        // 手机再同步一次，两端完全收敛
        phoneEngine.syncAll(cloud, withUserData = true, force = true)

        assertEquals(setOf("共同书", "手机书", "平板书"), phone.books.values.map { it.name }.toSet())
        assertEquals(setOf("共同书", "手机书", "平板书"), eink.books.values.map { it.name }.toSet())
        assertEquals("以最后操作(3000L)为准，两端均回退到第 3 章", 3, phone.books[ProgressMerge.bookKey("共同书", "作者")]?.durChapterIndex)
        assertEquals(3, eink.books[ProgressMerge.bookKey("共同书", "作者")]?.durChapterIndex)
    }

    @Test
    fun `AC-3 与 AC-7 双端读不同书翻章仅1次PUT且无变更同步仅2次请求不拉书源`() = runBlocking {
        val cloud = FakeSyncStorage()
        val phone = FakeLocalDevice("phone").apply {
            addBook(sampleBook("书A", ch = 1, time = 1000L, title = "第1章"))
            addBook(sampleBook("书B", ch = 1, time = 1000L, title = "第1章"))
            sources["https://big.src"] = BookSource("https://big.src", "大书源")
        }
        val eink = FakeLocalDevice("eink")
        val phoneEngine = engineFor(phone, "phone")
        val einkEngine = engineFor(eink, "eink")

        phoneEngine.syncAll(cloud, withUserData = true, force = true)
        einkEngine.syncAll(cloud, withUserData = true, force = true)

        // 1. 无变更同步：仅 2 次 PROPFIND（devices/ + domains/），0 GET，0 PUT
        cloud.resetCounters()
        val noop = einkEngine.syncAll(cloud, withUserData = true, force = true)
        assertTrue(noop.completed)
        assertEquals(SyncOutcome.MessageKind.UpToDate, noop.messageKind())
        assertEquals(2, cloud.listCount)
        assertEquals(0, cloud.getCount)
        assertEquals(0, cloud.putCount)

        // 2. 手机翻章上传《书A》：仅 1 次 PUT，0 GET，0 LIST
        cloud.resetCounters()
        phone.books[ProgressMerge.bookKey("书A", "作者")]!!.apply {
            durChapterIndex = 20
            durChapterTitle = "第20章"
            durChapterTime = 5000L
        }
        assertTrue(phoneEngine.pushOwnDeviceState(cloud))
        assertEquals(1, cloud.putCount)
        assertEquals(0, cloud.getCount)
        assertEquals(0, cloud.listCount)

        // 3. 墨水屏翻章上传《书B》：写自己的 devices/eink.json，绝不覆盖手机的《书A》
        eink.books[ProgressMerge.bookKey("书B", "作者")]!!.apply {
            durChapterIndex = 30
            durChapterTitle = "第30章"
            durChapterTime = 6000L
        }
        assertTrue(einkEngine.pushOwnDeviceState(cloud))

        // 4. 墨水屏全量同步：只拉了 devices/phone.json，完全不下载 sources.json！
        cloud.resetCounters()
        val sync = einkEngine.syncAll(cloud, withUserData = true, force = true)
        assertTrue(sync.completed)
        assertEquals(1, sync.progressBooks)
        assertEquals(20, eink.books[ProgressMerge.bookKey("书A", "作者")]?.durChapterIndex)
        assertEquals(30, eink.books[ProgressMerge.bookKey("书B", "作者")]?.durChapterIndex)
        assertFalse("未改动的大书源绝不应被下载", cloud.requestedGets.any { it.contains("sources.json") })
    }

    @Test
    fun `AC-8 云端损坏与 401 与 429 真实透传到 SyncOutcome 不误报已是最新`() = runBlocking {
        val cloud = FakeSyncStorage()
        cloud.seedRawFile("sync_v6/domains/shelf.json", "NOT_JSON{{{")
        val eink = FakeLocalDevice("eink")
        val engine = engineFor(eink, "eink")

        val unreadable = engine.syncAll(cloud, withUserData = true, force = true)
        assertFalse(unreadable.completed)
        assertEquals(SyncOutcome.Reason.RemoteUnreadable, unreadable.reason)
        assertEquals("NOT_JSON{{{", cloud.readRaw("sync_v6/domains/shelf.json"))

        cloud.failWith = WebDavException("Unauthorized", 401)
        val auth = engine.syncAll(cloud, withUserData = true, force = true)
        assertFalse(auth.completed)
        assertEquals(SyncOutcome.Reason.AuthFailed, auth.reason)

        cloud.failWith = WebDavException("Too Many Requests", 429)
        val rate = engine.syncAll(cloud, withUserData = true, force = true)
        assertFalse(rate.completed)
        assertEquals(SyncOutcome.Reason.RateLimited, rate.reason)
    }

    @Test
    fun `AC-9 云端仅有旧版 syncData 与 bookProgress 时自动迁移到 v6 且保留旧文件`() = runBlocking {
        val cloud = FakeSyncStorage()
        val legacySync = LegacySyncData(
            version = 3,
            groups = listOf(BookGroup(-1L, "全部"), BookGroup(1L, "科幻")),
            sources = listOf(BookSource("https://legacy.src", "旧版书源")),
            books = listOf(
                BookSync(
                    name = "旧版书",
                    author = "作者",
                    bookUrl = "https://legacy.src/b1",
                    origin = "https://legacy.src",
                    originName = "旧版书源",
                    durChapterIndex = 8,
                    durChapterTitle = "第8章",
                    durChapterTime = 2000L
                )
            )
        )
        val legacyProgress = LegacyProgressBundle(
            version = 2,
            books = mapOf(
                "旧版书_作者" to BookProgress("旧版书", "作者", 15, 300, 4000L, "第15章")
            )
        )
        cloud.seedRawFile(SyncV6Engine.LEGACY_SYNC_DATA, GSON.toJson(legacySync))
        cloud.seedRawFile(SyncV6Engine.LEGACY_PROGRESS_BUNDLE, GSON.toJson(legacyProgress))

        val device = FakeLocalDevice("new-eink")
        val engine = engineFor(device, "migrate-state")

        val res = engine.syncAll(cloud, withUserData = true, force = true)
        assertTrue(res.completed)
        assertTrue("https://legacy.src" in device.sources)
        assertEquals("科幻", device.groups[1L]?.groupName)
        assertEquals(15, device.books[ProgressMerge.bookKey("旧版书", "作者")]?.durChapterIndex)
        assertTrue("应已写入 v6 域文件", cloud.readRaw("sync_v6/domains/shelf.json") != null)
        assertTrue("旧文件保留不删，支持随时回退", cloud.readRaw(SyncV6Engine.LEGACY_SYNC_DATA) != null)
    }
}

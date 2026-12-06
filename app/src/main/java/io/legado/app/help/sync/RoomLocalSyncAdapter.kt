package io.legado.app.help.sync

import io.legado.app.constant.AppLog
import io.legado.app.constant.EventBus
import io.legado.app.data.AppDatabase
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
import io.legado.app.help.book.ContentProcessor
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.utils.postEvent
import splitties.init.appCtx
import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import java.io.File

/**
 * 基于 Room [AppDatabase] 与 [ReadBookConfig] 的本机同步适配器。
 *
 * 关键保证：
 * - 所有写入按逻辑键精确增删改，对自增/时间戳主键表（书签 / 替换规则 / TTS / TXT 目录 / 服务器）
 *   自动复用本机已有主键或分配无碰撞新主键，杜绝重复行与误覆盖；
 * - 替换规则变更后刷新 [ContentProcessor.upReplaceRules]；
 * - 排版配置更新后重加载 [ReadBookConfig.initConfigs] 并通知界面刷新；
 * - 可在 Robolectric 测试中直接注入测试用 [AppDatabase] 与临时配置文件。
 */
class RoomLocalSyncAdapter(
    private val db: AppDatabase,
    private val deviceIdProvider: () -> String,
    private val syncReadRecordProvider: () -> Boolean = { AppConfig.syncReadRecord },
    private val readConfigFileProvider: () -> File = { File(ReadBookConfig.configFilePath) },
    private val onReplaceRulesChanged: () -> Unit = { runCatching { ContentProcessor.upReplaceRules() } },
    private val onReadConfigChanged: () -> Unit = {
        runCatching {
            ReadBookConfig.initConfigs()
            postEvent(EventBus.RECREATE, "")
        }
    },
    private val prefsProvider: () -> SharedPreferences = {
        PreferenceManager.getDefaultSharedPreferences(appCtx)
    },
    private val onPrefsChanged: () -> Unit = { runCatching { postEvent(EventBus.RECREATE, "") } }
) : LocalSyncAdapter {

    override fun deviceId(): String = deviceIdProvider()

    override fun syncReadRecordEnabled(): Boolean = syncReadRecordProvider()

    override fun exportDevicePayload(now: Long): DevicePayload {
        val myId = deviceId()
        val progresses = LinkedHashMap<String, BookProgress>()
        runCatching { db.bookDao.all }.getOrNull().orEmpty().forEach { book ->
            if (ProgressMerge.hasBeenOpened(book)) {
                progresses[ProgressMerge.bookKey(book)] = BookProgress(book)
            }
        }
        val records = runCatching {
            SyncPayloadGate.readRecords(syncReadRecordEnabled()) {
                db.readRecordDao.all.filter { it.deviceId == myId }
            }
        }.getOrNull()
        return DevicePayload(
            version = 6,
            deviceId = myId,
            updatedAt = now,
            progresses = progresses,
            readRecords = records
        )
    }

    override fun allLocalBookProgresses(): List<BookProgress> =
        runCatching { db.bookDao.all.map { BookProgress(it) } }.getOrDefault(emptyList())

    override fun applyProgressUpdates(updates: Map<String, BookProgress>, syncTime: Long): Int {
        var count = 0
        updates.values.forEach { remote ->
            val book = db.bookDao.getBook(remote.name, remote.author) ?: return@forEach
            if (!ProgressMerge.shouldApply(book, remote)) return@forEach
            book.durChapterIndex = remote.durChapterIndex
            book.durChapterPos = remote.durChapterPos
            book.durChapterTitle = remote.durChapterTitle
            book.durChapterTime = remote.durChapterTime
            book.syncTime = syncTime
            db.bookDao.update(book)
            count++
        }
        return count
    }

    override fun allLocalReadRecords(): List<ReadRecord> =
        runCatching { db.readRecordDao.all }.getOrDefault(emptyList())

    override fun upsertReadRecords(records: List<ReadRecord>): Int {
        var count = 0
        records.forEach { record ->
            db.readRecordDao.insert(record)
            count++
        }
        return count
    }

    // =========================================================================
    // 域 1：Shelf（书架元数据 + 回收站 + 分组 + 书签）
    // =========================================================================

    override fun exportShelf(): ShelfDomain = ShelfDomain(
        version = 6,
        books = runCatching { db.bookDao.all.map { ShelfBookMeta.from(it) } }.getOrDefault(emptyList()),
        bookTrash = runCatching { db.bookTrashDao.all.map { BookTrashSync.from(it) } }.getOrDefault(emptyList()),
        groups = runCatching { db.bookGroupDao.all }.getOrDefault(emptyList()),
        bookmarks = runCatching { db.bookmarkDao.all }.getOrDefault(emptyList())
    )

    override fun applyShelfDiff(
        booksResult: ShelfBooksMergeResult,
        groupsResult: ThreeWayResult<BookGroup>,
        bookmarksResult: ThreeWayResult<Bookmark>
    ): Int {
        var changed = 0

        // 1. 书架 + 回收站联合落库
        runCatching {
            // 1a. 从回收站恢复
            val localTrashByKey = db.bookTrashDao.all.associateBy { it.key() }
            booksResult.toRestoreFromTrash.forEach { meta ->
                val trash = localTrashByKey[meta.key()]
                if (trash != null) {
                    val restored = trash.toBook().apply {
                        applyMetaFields(meta)
                    }
                    db.bookDao.insert(restored)
                    db.bookTrashDao.delete(trash)
                    changed++
                } else if (meta.restorable() && !db.bookDao.has(meta.name, meta.author)) {
                    val book = meta.toBook()
                    if (book.order == 0) book.order = db.bookDao.minOrder - 1
                    db.bookDao.insert(book)
                    changed++
                }
            }

            // 1b. 新增可重建书（网络书 / WebDAV 书各自唯一占位 bookUrl）
            booksResult.toInsertBooks.forEach { meta ->
                if (!meta.restorable()) return@forEach
                if (db.bookDao.has(meta.name, meta.author)) return@forEach
                val book = meta.toBook()
                if (book.order == 0) book.order = db.bookDao.minOrder - 1
                db.bookDao.insert(book)
                changed++
            }

            // 1c. 更新已有书元数据（绝不动阅读进度）
            booksResult.toUpdateBooks.forEach { meta ->
                val book = db.bookDao.getBook(meta.name, meta.author) ?: return@forEach
                if (!meta.hasMetadataDiff(book)) return@forEach
                book.applyMetaFields(meta)
                db.bookDao.update(book)
                changed++
            }

            // 1d. 移入回收站
            booksResult.toMoveToTrash.forEach { item ->
                val book = db.bookDao.getBook(item.name, item.author) ?: return@forEach
                db.bookTrashDao.insert(io.legado.app.data.entities.BookTrash.from(book, item.deletedAt))
                db.bookDao.delete(book)
                changed++
            }

            // 1e. 同步传播来的彻底删除（清理本地回收站与本地副本）
            if (booksResult.toDeleteFromTrash.isNotEmpty()) {
                val trashByKey = db.bookTrashDao.all.associateBy { it.key() }
                booksResult.toDeleteFromTrash.forEach { item ->
                    val trash = trashByKey[item.key()] ?: return@forEach
                    BookTrashHelper.purgeLocalOnly(trash)
                    changed++
                }
            }
        }.onFailure {
            AppLog.put("同步书架失败\n${it.localizedMessage}", it)
        }

        // 2. 分组（增 / 删 / 改）
        runCatching {
            groupsResult.toDeleteLocal.forEach {
                db.bookGroupDao.delete(it)
                changed++
            }
            groupsResult.toUpsertLocal.forEach {
                db.bookGroupDao.insert(it)
                changed++
            }
        }.onFailure {
            AppLog.put("同步分组失败\n${it.localizedMessage}", it)
        }

        // 3. 书签（PK=time，按逻辑键对齐避免重复/碰撞）
        runCatching {
            val localBookmarks = db.bookmarkDao.all
            val localByKey = localBookmarks.associateBy { SyncDomainCanon.bookmarkKey(it) }
            val usedTimes = localBookmarks.mapTo(HashSet()) { it.time }

            bookmarksResult.toDeleteLocal.forEach { item ->
                localByKey[SyncDomainCanon.bookmarkKey(item)]?.let {
                    db.bookmarkDao.delete(it)
                    usedTimes.remove(it.time)
                    changed++
                }
            }
            bookmarksResult.toUpsertLocal.forEach { item ->
                val key = SyncDomainCanon.bookmarkKey(item)
                val existing = localByKey[key]
                val toWrite = if (existing != null) {
                    item.copy(time = existing.time)
                } else {
                    val safeTime = allocateUniqueLong(item.time, usedTimes)
                    usedTimes.add(safeTime)
                    item.copy(time = safeTime)
                }
                db.bookmarkDao.insert(toWrite)
                changed++
            }
        }.onFailure {
            AppLog.put("同步书签失败\n${it.localizedMessage}", it)
        }

        return changed
    }

    // =========================================================================
    // 域 2：Sources（书源 + RSS 源 + RSS 收藏）
    // =========================================================================

    override fun exportSources(): SourcesDomain = SourcesDomain(
        version = 6,
        sources = runCatching { db.bookSourceDao.all }.getOrDefault(emptyList()),
        rssSources = runCatching { db.rssSourceDao.all }.getOrDefault(emptyList()),
        rssStars = runCatching { db.rssStarDao.all }.getOrDefault(emptyList())
    )

    override fun applySourcesDiff(
        sourcesResult: ThreeWayResult<BookSource>,
        rssSourcesResult: ThreeWayResult<RssSource>,
        rssStarsResult: ThreeWayResult<RssStar>
    ): Int {
        var changed = 0

        runCatching {
            sourcesResult.toDeleteLocal.forEach {
                db.bookSourceDao.delete(it)
                changed++
            }
            sourcesResult.toUpsertLocal.forEach {
                db.bookSourceDao.insert(it)
                changed++
            }
        }.onFailure {
            AppLog.put("同步书源失败\n${it.localizedMessage}", it)
        }

        runCatching {
            rssSourcesResult.toDeleteLocal.forEach {
                db.rssSourceDao.delete(it)
                changed++
            }
            rssSourcesResult.toUpsertLocal.forEach {
                db.rssSourceDao.insert(it)
                changed++
            }
        }.onFailure {
            AppLog.put("同步 RSS 源失败\n${it.localizedMessage}", it)
        }

        runCatching {
            rssStarsResult.toDeleteLocal.forEach {
                db.rssStarDao.delete(it.origin, it.link)
                changed++
            }
            rssStarsResult.toUpsertLocal.forEach {
                db.rssStarDao.insert(it)
                changed++
            }
        }.onFailure {
            AppLog.put("同步 RSS 收藏失败\n${it.localizedMessage}", it)
        }

        return changed
    }

    // =========================================================================
    // 域 3：Rules（替换规则 / 字典 / TTS / TXT 目录 / 服务器 / 搜索历史 / 键盘）
    // =========================================================================

    override fun exportRules(): RulesDomain = RulesDomain(
        version = 6,
        replaceRules = runCatching { db.replaceRuleDao.all }.getOrDefault(emptyList()),
        dictRules = runCatching { db.dictRuleDao.all }.getOrDefault(emptyList()),
        httpTTS = runCatching { db.httpTTSDao.all }.getOrDefault(emptyList()),
        txtTocRules = runCatching { db.txtTocRuleDao.all }.getOrDefault(emptyList()),
        servers = runCatching { db.serverDao.all }.getOrDefault(emptyList()),
        searchKeywords = runCatching { db.searchKeywordDao.all }.getOrDefault(emptyList()),
        keyboardAssists = runCatching { db.keyboardAssistsDao.all }.getOrDefault(emptyList())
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
        var changed = 0
        var replaceChanged = false

        // 1. 替换规则（PK=autoGenerate id，更新复用旧 id，新增用 id=0 交由 SQLite 生成）
        runCatching {
            val localByKey = db.replaceRuleDao.all.associateBy { SyncKeys.replaceRuleKey(it) }
            replaceRulesResult.toDeleteLocal.forEach { item ->
                localByKey[SyncKeys.replaceRuleKey(item)]?.let {
                    db.replaceRuleDao.delete(it)
                    changed++
                    replaceChanged = true
                }
            }
            replaceRulesResult.toUpsertLocal.forEach { item ->
                val existing = localByKey[SyncKeys.replaceRuleKey(item)]
                val toWrite = if (existing != null) item.copy(id = existing.id) else item.copy(id = 0L)
                db.replaceRuleDao.insert(toWrite)
                changed++
                replaceChanged = true
            }
        }.onFailure {
            AppLog.put("同步替换规则失败\n${it.localizedMessage}", it)
        }
        if (replaceChanged) {
            onReplaceRulesChanged()
        }

        // 2. 字典规则（PK=name）
        runCatching {
            dictRulesResult.toDeleteLocal.forEach { db.dictRuleDao.delete(it); changed++ }
            dictRulesResult.toUpsertLocal.forEach { db.dictRuleDao.insert(it); changed++ }
        }.onFailure { AppLog.put("同步字典规则失败\n${it.localizedMessage}", it) }

        // 3. HttpTTS（PK=id，逻辑键=name）
        runCatching {
            val localAll = db.httpTTSDao.all
            val localByName = localAll.associateBy { it.name }
            val usedIds = localAll.mapTo(HashSet()) { it.id }
            httpTTSResult.toDeleteLocal.forEach { item ->
                localByName[item.name]?.let {
                    db.httpTTSDao.delete(it)
                    usedIds.remove(it.id)
                    changed++
                }
            }
            httpTTSResult.toUpsertLocal.forEach { item ->
                val existing = localByName[item.name]
                val toWrite = if (existing != null) {
                    item.copy(id = existing.id)
                } else {
                    val safeId = allocateUniqueLong(item.id, usedIds)
                    usedIds.add(safeId)
                    item.copy(id = safeId)
                }
                db.httpTTSDao.insert(toWrite)
                changed++
            }
        }.onFailure { AppLog.put("同步朗读引擎失败\n${it.localizedMessage}", it) }

        // 4. TxtTocRule（PK=id，逻辑键=name）
        runCatching {
            val localAll = db.txtTocRuleDao.all
            val localByName = localAll.associateBy { it.name }
            val usedIds = localAll.mapTo(HashSet()) { it.id }
            txtTocRulesResult.toDeleteLocal.forEach { item ->
                localByName[item.name]?.let {
                    db.txtTocRuleDao.delete(it)
                    usedIds.remove(it.id)
                    changed++
                }
            }
            txtTocRulesResult.toUpsertLocal.forEach { item ->
                val existing = localByName[item.name]
                val toWrite = if (existing != null) {
                    item.copy(id = existing.id)
                } else {
                    val safeId = allocateUniqueLong(item.id, usedIds)
                    usedIds.add(safeId)
                    item.copy(id = safeId)
                }
                db.txtTocRuleDao.insert(toWrite)
                changed++
            }
        }.onFailure { AppLog.put("同步 TXT 目录规则失败\n${it.localizedMessage}", it) }

        // 5. Server（PK=id，逻辑键=name）
        runCatching {
            val localAll = db.serverDao.all
            val localByName = localAll.associateBy { it.name }
            val usedIds = localAll.mapTo(HashSet()) { it.id }
            serversResult.toDeleteLocal.forEach { item ->
                localByName[item.name]?.let {
                    db.serverDao.delete(it)
                    usedIds.remove(it.id)
                    changed++
                }
            }
            serversResult.toUpsertLocal.forEach { item ->
                val existing = localByName[item.name]
                val toWrite = if (existing != null) {
                    item.copy(id = existing.id)
                } else {
                    val safeId = allocateUniqueLong(item.id, usedIds)
                    usedIds.add(safeId)
                    item.copy(id = safeId)
                }
                db.serverDao.insert(toWrite)
                changed++
            }
        }.onFailure { AppLog.put("同步服务器配置失败\n${it.localizedMessage}", it) }

        // 6. SearchKeyword（PK=word）
        runCatching {
            searchKeywordsResult.toDeleteLocal.forEach { db.searchKeywordDao.delete(it); changed++ }
            searchKeywordsResult.toUpsertLocal.forEach { db.searchKeywordDao.insert(it); changed++ }
        }.onFailure { AppLog.put("同步搜索历史失败\n${it.localizedMessage}", it) }

        // 7. KeyboardAssist（复合 PK=type,key）
        runCatching {
            keyboardAssistsResult.toDeleteLocal.forEach { db.keyboardAssistsDao.delete(it); changed++ }
            keyboardAssistsResult.toUpsertLocal.forEach { db.keyboardAssistsDao.insert(it); changed++ }
        }.onFailure { AppLog.put("同步键盘辅助失败\n${it.localizedMessage}", it) }

        return changed
    }

    // =========================================================================
    // 域 4：Config（阅读排版配置）
    // =========================================================================

    override fun exportConfig(): ConfigDomain {
        val file = readConfigFileProvider()
        val content = runCatching {
            if (file.exists()) file.readText(Charsets.UTF_8).takeIf { it.isNotBlank() } else null
        }.getOrNull()
        return ConfigDomain(
            version = 6,
            readConfigJson = content,
            prefs = exportPrefs(),
            rssReadRecords = exportRssReadRecords()
        )
    }

    override fun applyConfig(config: ConfigDomain): Int {
        var changed = 0
        val content = config.readConfigJson
        if (content != null) {
            val file = readConfigFileProvider()
            val current = runCatching { if (file.exists()) file.readText(Charsets.UTF_8) else null }.getOrNull()
            if (current != content) {
                file.parentFile?.let { if (!it.exists()) it.mkdirs() }
                file.writeText(content, Charsets.UTF_8)
                onReadConfigChanged()
                changed++
            }
        }
        val prefChanges = config.prefs?.let { applyPrefs(it) } ?: 0
        return changed + prefChanges
    }

    // =========================================================================
    // 域 4b：应用偏好
    // =========================================================================

    override fun exportPrefs(): Map<String, String> =
        runCatching { PrefSync.export(prefsProvider()) }.getOrDefault(emptyMap())

    override fun applyPrefs(prefs: Map<String, String>): Int {
        if (prefs.isEmpty()) return 0
        val written = runCatching { PrefSync.apply(prefsProvider(), prefs) }.getOrDefault(0)
        if (written > 0) onPrefsChanged()
        return written
    }

    // =========================================================================
    // 域 4c：RSS 已读记录
    // =========================================================================

    override fun exportRssReadRecords(): List<RssReadRecord> {
        val all = runCatching { db.rssReadRecordDao.getRecords() }.getOrDefault(emptyList())
        return RssReadSync.limitForUpload(all)
    }

    override fun applyRssReadDiff(result: ThreeWayResult<RssReadRecord>): Int {
        if (!result.changedLocal) return 0
        var changed = 0
        if (result.toDeleteLocal.isNotEmpty()) {
            val ids = result.toDeleteLocal.map { it.record }.distinct()
            changed += deleteRssReadRecords(ids)
        }
        if (result.toUpsertLocal.isNotEmpty()) {
            runCatching {
                // insertRecord 用 OnConflictStrategy.IGNORE，已存在的记录不会被更新，
                // 因此先删后插，保证 readTime 等字段被正确覆盖
                deleteRssReadRecords(result.toUpsertLocal.map { it.record })
                db.rssReadRecordDao.insertRecord(*result.toUpsertLocal.toTypedArray())
            }.onFailure { AppLog.put("写入 RSS 已读记录失败", it) }
            changed += result.toUpsertLocal.size
        }
        return changed
    }

    /** 逐条删除 RSS 已读记录（DAO 只提供按 origin 或全删）。 */
    private fun deleteRssReadRecords(records: List<String>): Int {
        if (records.isEmpty()) return 0
        return runCatching {
            records.forEach { record ->
                // 该表主键是 record，按主键精确删除
                db.rssReadRecordDao.deleteByRecord(record)
            }
            records.size
        }.getOrDefault(0)
    }

    private fun io.legado.app.data.entities.Book.applyMetaFields(meta: ShelfBookMeta) {
        group = meta.group
        order = meta.order
        totalChapterNum = meta.totalChapterNum
        customTag = meta.customTag
        customCoverUrl = meta.customCoverUrl
        customIntro = meta.customIntro
        if (meta.isWebDavBook() && meta.origin.isNotBlank()) {
            origin = meta.origin
        }
    }

    private fun allocateUniqueLong(preferred: Long, used: Set<Long>): Long {
        var candidate = if (preferred > 0L) preferred else System.currentTimeMillis()
        while (candidate in used) {
            candidate++
        }
        return candidate
    }
}

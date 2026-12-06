package io.legado.app.help.sync

import io.legado.app.data.entities.BookProgress
import io.legado.app.data.entities.RssReadRecord
import io.legado.app.lib.webdav.ObjectNotFoundException
import io.legado.app.lib.webdav.WebDavException
import io.legado.app.utils.GSON
import io.legado.app.utils.isJson
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * WebDAV 同步 v6 核心引擎。
 *
 * 架构要点：
 * 1. **全局串行锁（[syncMutex]）**：启动、切页、下拉、手动按钮、翻章上传全部串行，彻底杜绝并发竞态。
 * 2. **低频 4 域先合并（`sync_v6/domains/`）**：`shelf` / `sources` / `rules` / `config` 各自独立，
 *    通过 `PROPFIND` 返回的 ETag 秒判变化，未改动域 0 GET 0 PUT；改动域走条目级 3-Way Merge。
 * 3. **高频设备通道后对齐（`sync_v6/devices/<deviceId>.json`）**：每台设备独占写自己的文件，
 *    翻章上传仅 1 次 PUT，进度按「最后操作胜出」合并，阅读时长按设备合并。
 *    由于 `shelf.json` 不含进度字段，进度更新永远不会触发书架/书源冲突。
 * 4. **平滑迁移**：若云端完全没有 `sync_v6/` 且存在旧版 `syncData.json` / `bookProgress.json`，
 *    自动只读迁移一次，保留旧文件不删。
 * 5. **真实错误透传**：401/403 → `AuthFailed`、429/503 → `RateLimited`、损坏 JSON → `RemoteUnreadable`，
 *    绝不静默吞错说「已是最新」。
 */
class SyncV6Engine(
    private val state: SyncV6State,
    private val local: LocalSyncAdapter,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val logger: (String, Throwable?) -> Unit = { _, _ -> }
) {
    companion object {
        const val ROOT_DIR = "sync_v6/"
        const val DEVICES_DIR = "sync_v6/devices/"
        const val DOMAINS_DIR = "sync_v6/domains/"
        const val LEGACY_SYNC_DATA = "syncData.json"
        const val LEGACY_PROGRESS_BUNDLE = "bookProgress.json"
    }

    private val syncMutex = Mutex()

    /**
     * 单设备高频上传：将本设备当前所有已读进度 + 本设备阅读时长写入 `sync_v6/devices/<deviceId>.json`。
     *
     * - 仅需 **1 次 PUT**（无需先 GET，绝不覆盖其他设备）；
     * - 内容未变时 **0 次请求**；
     * - 离线期间读了多本书，恢复网络后调一次即可全量推齐。
     *
     * @return 是否实际发起了上传
     */
    suspend fun pushOwnDeviceState(storage: SyncStorage): Boolean = syncMutex.withLock {
        val snap = state.load()
        val payload = local.exportDevicePayload(clock())
        val hash = payload.contentHash()
        if (hash == snap.lastUploadedDeviceHash) return@withLock false
        if (snap.lastUploadedDeviceHash == null &&
            payload.progresses.isEmpty() &&
            payload.readRecords.isNullOrEmpty()
        ) {
            return@withLock false
        }
        putWithLazyDirs(storage, snap, "$DEVICES_DIR${payload.deviceId}.json", GSON.toJson(payload))
        snap.lastUploadedDeviceHash = hash
        state.save(snap)
        true
    }

    /**
     * 拉取其他设备的进度（用于打开书籍时检查是否有更靠后的远端操作）。
     */
    suspend fun getLatestRemoteProgress(storage: SyncStorage, bookName: String, bookAuthor: String): BookProgress? {
        return syncMutex.withLock {
            val myId = local.deviceId()
            val files = storage.listDir(DEVICES_DIR) ?: return@withLock null
            val remotePayloads = ArrayList<DevicePayload>()
            files.filter { !it.isDir && it.name.endsWith(".json", true) && it.name != "$myId.json" }
                .forEach { meta ->
                    val text = storage.getText("$DEVICES_DIR${meta.name}") ?: return@forEach
                    parseDevicePayload(text)?.let { remotePayloads.add(it) }
                }
            val merged = ProgressMerge.mergeRemoteProgresses(remotePayloads.map { it.progresses })
            state.remoteProgressCache = merged
            merged[ProgressMerge.bookKey(bookName, bookAuthor)]
        }
    }

    /**
     * 全量同步入口。
     *
     * @param storage WebDAV 存储
     * @param withUserData 是否同时同步 4 个低频域（切书架静默同步可传 false，仅同步高频进度）
     * @param force 用户主动触发时为 true，绕过 60 秒节流
     */
    suspend fun syncAll(
        storage: SyncStorage,
        withUserData: Boolean = true,
        force: Boolean = false
    ): SyncOutcome = syncMutex.withLock {
        val snap = state.load()
        val now = clock()
        if (!SyncThrottle.shouldSync(snap.lastSuccessAt, now, force)) {
            return@withLock SyncOutcome(reason = SyncOutcome.Reason.Throttled)
        }

        // 若用户切换了 WebDAV 服务器/目录，清空旧基线避免串台
        if (snap.dirsEnsuredForRoot != null && snap.dirsEnsuredForRoot != storage.rootId) {
            state.resetForNewServer()
        }

        var progressBooks = 0
        var userDataItems = 0
        var uploadedItems = 0
        var remoteUnreadable = false

        try {
            val activeSnap = state.load()
            var deviceFiles = storage.listDir(DEVICES_DIR)
            var domainFiles = if (withUserData) storage.listDir(DOMAINS_DIR) else null

            // 若云端完全没有 sync_v6/ 且本机也未建立过 v6 基线，尝试一次性迁移旧版数据
            val v6EmptyOnCloud = deviceFiles == null && (!withUserData || domainFiles == null)
            val noLocalBases = activeSnap.domainLocalHashes.isEmpty() && activeSnap.lastUploadedDeviceHash == null
            if (withUserData && v6EmptyOnCloud && noLocalBases) {
                val migrated = migrateLegacyIfPresent(storage, activeSnap)
                progressBooks += migrated.progressBooks
                userDataItems += migrated.userDataItems
                uploadedItems += migrated.uploadedItems
                if (migrated.migrated) {
                    // 迁移完成后刷新远端目录视图，避免重复拉取
                    deviceFiles = storage.listDir(DEVICES_DIR)
                    domainFiles = storage.listDir(DOMAINS_DIR)
                }
            }

            // 1. 先同步低频 4 域（新书先入库，随后第 2 步立刻对齐它们的阅读进度）
            if (withUserData) {
                val domainMap = domainFiles.orEmpty()
                    .filter { !it.isDir }
                    .associateBy { it.name }

                val shelfOutcome = syncShelfDomain(storage, activeSnap, domainMap[SyncDomain.SHELF.fileName])
                userDataItems += shelfOutcome.localChanges
                uploadedItems += shelfOutcome.uploaded
                if (shelfOutcome.unreadable) remoteUnreadable = true

                val sourcesOutcome = syncSourcesDomain(storage, activeSnap, domainMap[SyncDomain.SOURCES.fileName])
                userDataItems += sourcesOutcome.localChanges
                uploadedItems += sourcesOutcome.uploaded
                if (sourcesOutcome.unreadable) remoteUnreadable = true

                val rulesOutcome = syncRulesDomain(storage, activeSnap, domainMap[SyncDomain.RULES.fileName])
                userDataItems += rulesOutcome.localChanges
                uploadedItems += rulesOutcome.uploaded
                if (rulesOutcome.unreadable) remoteUnreadable = true

                val configOutcome = syncConfigDomain(storage, activeSnap, domainMap[SyncDomain.CONFIG.fileName])
                userDataItems += configOutcome.localChanges
                uploadedItems += configOutcome.uploaded
                if (configOutcome.unreadable) remoteUnreadable = true
            }

            // 2. 再同步高频设备通道（阅读进度 + 阅读时长）
            val deviceOutcome = syncDevices(storage, activeSnap, deviceFiles.orEmpty(), force)
            progressBooks += deviceOutcome.progressUpdates
            userDataItems += deviceOutcome.readRecordUpdates
            uploadedItems += deviceOutcome.uploaded
            if (deviceOutcome.unreadable) remoteUnreadable = true

            if (remoteUnreadable) {
                state.save(activeSnap)
                return@withLock SyncOutcome(
                    progressBooks = progressBooks,
                    userDataItems = userDataItems,
                    uploadedItems = uploadedItems,
                    completed = false,
                    reason = SyncOutcome.Reason.RemoteUnreadable
                )
            }

            activeSnap.lastSuccessAt = clock()
            state.save(activeSnap)
            SyncOutcome(
                progressBooks = progressBooks,
                userDataItems = userDataItems,
                uploadedItems = uploadedItems,
                completed = true
            )
        } catch (e: WebDavException) {
            logger("WebDAV 同步失败(${e.httpCode}): ${e.localizedMessage}", e)
            val reason = when {
                e.isAuthError -> SyncOutcome.Reason.AuthFailed
                e.isRateLimited -> SyncOutcome.Reason.RateLimited
                else -> SyncOutcome.Reason.Failed
            }
            SyncOutcome(
                progressBooks = progressBooks,
                userDataItems = userDataItems,
                uploadedItems = uploadedItems,
                completed = false,
                reason = reason
            )
        } catch (e: Exception) {
            logger("WebDAV 同步异常: ${e.localizedMessage}", e)
            SyncOutcome(
                progressBooks = progressBooks,
                userDataItems = userDataItems,
                uploadedItems = uploadedItems,
                completed = false,
                reason = SyncOutcome.Reason.Failed
            )
        }
    }

    // =========================================================================
    // 高频设备通道：每设备独占写，读取时合并
    // =========================================================================

    private data class DeviceSyncOutcome(
        val progressUpdates: Int = 0,
        val readRecordUpdates: Int = 0,
        val uploaded: Int = 0,
        val unreadable: Boolean = false
    )

    private suspend fun syncDevices(
        storage: SyncStorage,
        snap: SyncV6State.Snapshot,
        remoteDeviceFiles: List<RemoteFileMeta>,
        force: Boolean
    ): DeviceSyncOutcome {
        val myId = local.deviceId()
        val myFileName = "$myId.json"
        var uploaded = 0
        var unreadable = false

        // A. 先推送本设备自己的高频状态（仅在有变化时 PUT 1 次）
        val myPayload = local.exportDevicePayload(clock())
        val myHash = myPayload.contentHash()
        val shouldPushOwn = myHash != snap.lastUploadedDeviceHash && (
            snap.lastUploadedDeviceHash != null ||
                myPayload.progresses.isNotEmpty() ||
                !myPayload.readRecords.isNullOrEmpty()
            )
        if (shouldPushOwn) {
            putWithLazyDirs(storage, snap, "$DEVICES_DIR$myFileName", GSON.toJson(myPayload))
            snap.lastUploadedDeviceHash = myHash
            uploaded++
        }

        // B. 仅拉取 token 发生变化的其他设备文件（无变化 0 GET）
        val otherFiles = remoteDeviceFiles.filter {
            !it.isDir && it.name.endsWith(".json", true) && it.name != myFileName
        }
        val fetchedPayloads = ArrayList<DevicePayload>()
        for (meta in otherFiles) {
            val token = meta.remoteToken()
            val lastToken = snap.remoteDeviceTokens[meta.name]
            // 若无 ETag 且是手动强制同步，不跳过；否则 token 一致则跳过下载
            val canSkip = lastToken != null && lastToken == token && !(force && meta.etag.isBlank())
            if (canSkip) continue

            val text = storage.getText("$DEVICES_DIR${meta.name}") ?: continue
            val parsed = parseDevicePayload(text)
            if (parsed == null) {
                unreadable = true
                logger("云端设备进度文件损坏，跳过: ${meta.name}", null)
                continue
            }
            fetchedPayloads.add(parsed)
            snap.remoteDeviceTokens[meta.name] = token
        }

        var progressUpdates = 0
        var readRecordUpdates = 0

        if (fetchedPayloads.isNotEmpty()) {
            val remoteMerged = ProgressMerge.mergeRemoteProgresses(fetchedPayloads.map { it.progresses })
            state.remoteProgressCache = state.remoteProgressCache + remoteMerged

            val localProgresses = local.allLocalBookProgresses()
            val updates = ProgressMerge.planLocalUpdates(localProgresses, remoteMerged)
            if (updates.isNotEmpty()) {
                progressUpdates = local.applyProgressUpdates(updates, clock())
            }

            if (local.syncReadRecordEnabled()) {
                val allRemoteRecords = fetchedPayloads.flatMap { it.readRecords.orEmpty() }
                if (allRemoteRecords.isNotEmpty()) {
                    val toInsert = ReadRecordMerge.pick(local.allLocalReadRecords(), allRemoteRecords)
                    if (toInsert.isNotEmpty()) {
                        readRecordUpdates = local.upsertReadRecords(toInsert)
                    }
                }
            }

            // 合并完远端进度后，同步更新本机哈希基准，避免把刚拉下来的别人进度再回传一遍
            if (progressUpdates > 0) {
                snap.lastUploadedDeviceHash = local.exportDevicePayload(clock()).contentHash()
            }
        }

        return DeviceSyncOutcome(
            progressUpdates = progressUpdates,
            readRecordUpdates = readRecordUpdates,
            uploaded = uploaded,
            unreadable = unreadable
        )
    }

    // =========================================================================
    // 低频 4 域通道：PROPFIND ETag 快路径 + 逐条三方合并
    // =========================================================================

    private data class DomainSyncOutcome(
        val localChanges: Int = 0,
        val uploaded: Int = 0,
        val unreadable: Boolean = false
    )

    private suspend fun syncShelfDomain(
        storage: SyncStorage,
        snap: SyncV6State.Snapshot,
        remoteMeta: RemoteFileMeta?
    ): DomainSyncOutcome {
        val domain = SyncDomain.SHELF
        val localData = local.exportShelf().normalized()
        val localHash = localData.contentHash()
        val baseHash = snap.domainLocalHashes[domain.name]
        val remoteToken = remoteMeta?.remoteToken()
        val lastRemoteToken = snap.remoteDomainTokens[domain.name]

        // 1. 双向均未变 → 0 GET 0 PUT
        if (remoteMeta != null && remoteToken == lastRemoteToken && baseHash != null && localHash == baseHash) {
            return DomainSyncOutcome()
        }

        // 2. 云端尚无该域 → 直接上传本地并建立基线
        if (remoteMeta == null) {
            val etag = putDomain(storage, snap, domain, localData)
            state.saveBase(domain, localData)
            snap.domainLocalHashes[domain.name] = localHash
            if (!etag.isNullOrBlank()) snap.remoteDomainTokens[domain.name] = etag
            return DomainSyncOutcome(uploaded = 1)
        }

        // 3. 仅本地改过、云端 token 未变 → 直接上传（0 GET 1 PUT）
        if (remoteToken == lastRemoteToken && baseHash != null && localHash != baseHash) {
            val base = state.loadBase(domain, ShelfDomain::class.java)
            // 保留云端不可重建纯本地书的元数据（若存在），避免本地直推把它丢掉
            val nonRestorableFromBase = base?.books.orEmpty()
                .filter { !it.restorable() }
                .filter { b -> localData.books.none { it.key() == b.key() } }
            val toUpload = if (nonRestorableFromBase.isEmpty()) {
                localData
            } else {
                localData.copy(books = (localData.books + nonRestorableFromBase)).normalized()
            }
            val etag = putDomain(storage, snap, domain, toUpload)
            state.saveBase(domain, toUpload)
            snap.domainLocalHashes[domain.name] = localHash
            if (!etag.isNullOrBlank()) snap.remoteDomainTokens[domain.name] = etag
            return DomainSyncOutcome(uploaded = 1)
        }

        // 4. 云端变了（或首次绑定无基线）→ 下载并执行三方合并
        val text = storage.getText("$DOMAINS_DIR${domain.fileName}")
        val remoteData = parseJsonStrict<ShelfDomain>(text)?.takeIf { it.version > 0 }?.sanitized()
        if (remoteData == null) {
            logger("云端 shelf.json 损坏，跳过以保护云端", null)
            return DomainSyncOutcome(unreadable = true)
        }

        val base = state.loadBase(domain, ShelfDomain::class.java)
        val booksResult = ShelfSync.merge(
            baseBooks = base?.books,
            baseTrash = base?.bookTrash,
            localBooks = localData.books,
            localTrash = localData.bookTrash,
            remoteBooks = remoteData.books,
            remoteTrash = remoteData.bookTrash
        )
        val groupsResult = ThreeWayMerge.merge(
            base = base?.groups,
            local = localData.groups,
            remote = remoteData.groups,
            keepWhenRemoteEmpty = true,
            key = { it.groupId.toString() },
            canonical = { SyncDomainCanon.canonicalJson(it) }
        )
        val bookmarksResult = ThreeWayMerge.merge(
            base = base?.bookmarks,
            local = localData.bookmarks,
            remote = remoteData.bookmarks,
            key = { SyncDomainCanon.bookmarkKey(it) },
            canonical = { SyncDomainCanon.canonicalBookmark(it) }
        )

        var localChanges = 0
        if (booksResult.changedLocal || groupsResult.changedLocal || bookmarksResult.changedLocal) {
            localChanges = local.applyShelfDiff(booksResult, groupsResult, bookmarksResult)
        }

        val mergedDomain = ShelfDomain(
            books = booksResult.mergedBooks,
            bookTrash = booksResult.mergedTrash,
            groups = groupsResult.merged,
            bookmarks = bookmarksResult.merged
        ).normalized()

        var uploaded = 0
        val needUpload = booksResult.changedRemote || groupsResult.changedRemote || bookmarksResult.changedRemote
        if (needUpload) {
            val etag = putDomain(storage, snap, domain, mergedDomain)
            uploaded = 1
            if (!etag.isNullOrBlank()) {
                snap.remoteDomainTokens[domain.name] = etag
            } else {
                snap.remoteDomainTokens.remove(domain.name)
            }
        } else if (remoteToken != null) {
            snap.remoteDomainTokens[domain.name] = remoteToken
        }

        state.saveBase(domain, mergedDomain)
        // 记录合并后本机真实导出哈希（避免不可重建本地书导致下次误判本机改动）
        snap.domainLocalHashes[domain.name] = local.exportShelf().normalized().contentHash()
        return DomainSyncOutcome(localChanges = localChanges, uploaded = uploaded)
    }

    private suspend fun syncSourcesDomain(
        storage: SyncStorage,
        snap: SyncV6State.Snapshot,
        remoteMeta: RemoteFileMeta?
    ): DomainSyncOutcome {
        val domain = SyncDomain.SOURCES
        val localData = local.exportSources().normalized()
        val localHash = localData.contentHash()
        val baseHash = snap.domainLocalHashes[domain.name]
        val remoteToken = remoteMeta?.remoteToken()
        val lastRemoteToken = snap.remoteDomainTokens[domain.name]

        if (remoteMeta != null && remoteToken == lastRemoteToken && baseHash != null && localHash == baseHash) {
            return DomainSyncOutcome()
        }

        if (remoteMeta == null) {
            val etag = putDomain(storage, snap, domain, localData)
            state.saveBase(domain, localData)
            snap.domainLocalHashes[domain.name] = localHash
            if (!etag.isNullOrBlank()) snap.remoteDomainTokens[domain.name] = etag
            return DomainSyncOutcome(uploaded = 1)
        }

        if (remoteToken == lastRemoteToken && baseHash != null && localHash != baseHash) {
            val etag = putDomain(storage, snap, domain, localData)
            state.saveBase(domain, localData)
            snap.domainLocalHashes[domain.name] = localHash
            if (!etag.isNullOrBlank()) snap.remoteDomainTokens[domain.name] = etag
            return DomainSyncOutcome(uploaded = 1)
        }

        val text = storage.getText("$DOMAINS_DIR${domain.fileName}")
        val remoteData = parseJsonStrict<SourcesDomain>(text)?.takeIf { it.version > 0 }?.sanitized()
        if (remoteData == null) {
            logger("云端 sources.json 损坏，跳过以保护云端", null)
            return DomainSyncOutcome(unreadable = true)
        }

        val base = state.loadBase(domain, SourcesDomain::class.java)
        val sourcesResult = ThreeWayMerge.merge(
            base = base?.sources,
            local = localData.sources,
            remote = remoteData.sources,
            keepWhenRemoteEmpty = true,
            key = { it.bookSourceUrl },
            canonical = { SyncDomainCanon.canonicalJson(it) },
            conflictResolver = { l, r -> if (r.lastUpdateTime > l.lastUpdateTime) r else l }
        )
        val rssSourcesResult = ThreeWayMerge.merge(
            base = base?.rssSources,
            local = localData.rssSources,
            remote = remoteData.rssSources,
            keepWhenRemoteEmpty = true,
            key = { it.sourceUrl },
            canonical = { SyncDomainCanon.canonicalJson(it) },
            conflictResolver = { l, r -> if (r.lastUpdateTime > l.lastUpdateTime) r else l }
        )
        val rssStarsResult = ThreeWayMerge.merge(
            base = base?.rssStars,
            local = localData.rssStars,
            remote = remoteData.rssStars,
            keepWhenRemoteEmpty = true,
            key = { SyncDomainCanon.rssStarKey(it) },
            canonical = { SyncDomainCanon.canonicalJson(it) }
        )

        var localChanges = 0
        if (sourcesResult.changedLocal || rssSourcesResult.changedLocal || rssStarsResult.changedLocal) {
            localChanges = local.applySourcesDiff(sourcesResult, rssSourcesResult, rssStarsResult)
        }

        val mergedDomain = SourcesDomain(
            sources = sourcesResult.merged,
            rssSources = rssSourcesResult.merged,
            rssStars = rssStarsResult.merged
        ).normalized()

        var uploaded = 0
        if (sourcesResult.changedRemote || rssSourcesResult.changedRemote || rssStarsResult.changedRemote) {
            val etag = putDomain(storage, snap, domain, mergedDomain)
            uploaded = 1
            if (!etag.isNullOrBlank()) snap.remoteDomainTokens[domain.name] = etag
            else snap.remoteDomainTokens.remove(domain.name)
        } else if (remoteToken != null) {
            snap.remoteDomainTokens[domain.name] = remoteToken
        }

        state.saveBase(domain, mergedDomain)
        snap.domainLocalHashes[domain.name] = local.exportSources().normalized().contentHash()
        return DomainSyncOutcome(localChanges = localChanges, uploaded = uploaded)
    }

    private suspend fun syncRulesDomain(
        storage: SyncStorage,
        snap: SyncV6State.Snapshot,
        remoteMeta: RemoteFileMeta?
    ): DomainSyncOutcome {
        val domain = SyncDomain.RULES
        val localData = local.exportRules().normalized()
        val localHash = localData.contentHash()
        val baseHash = snap.domainLocalHashes[domain.name]
        val remoteToken = remoteMeta?.remoteToken()
        val lastRemoteToken = snap.remoteDomainTokens[domain.name]

        if (remoteMeta != null && remoteToken == lastRemoteToken && baseHash != null && localHash == baseHash) {
            return DomainSyncOutcome()
        }

        if (remoteMeta == null) {
            val etag = putDomain(storage, snap, domain, localData)
            state.saveBase(domain, localData)
            snap.domainLocalHashes[domain.name] = localHash
            if (!etag.isNullOrBlank()) snap.remoteDomainTokens[domain.name] = etag
            return DomainSyncOutcome(uploaded = 1)
        }

        if (remoteToken == lastRemoteToken && baseHash != null && localHash != baseHash) {
            val etag = putDomain(storage, snap, domain, localData)
            state.saveBase(domain, localData)
            snap.domainLocalHashes[domain.name] = localHash
            if (!etag.isNullOrBlank()) snap.remoteDomainTokens[domain.name] = etag
            return DomainSyncOutcome(uploaded = 1)
        }

        val text = storage.getText("$DOMAINS_DIR${domain.fileName}")
        val remoteData = parseJsonStrict<RulesDomain>(text)?.takeIf { it.version > 0 }?.sanitized()
        if (remoteData == null) {
            logger("云端 rules.json 损坏，跳过以保护云端", null)
            return DomainSyncOutcome(unreadable = true)
        }

        val base = state.loadBase(domain, RulesDomain::class.java)
        val replaceResult = ThreeWayMerge.merge(
            base = base?.replaceRules,
            local = localData.replaceRules,
            remote = remoteData.replaceRules,
            key = { SyncKeys.replaceRuleKey(it) },
            canonical = { SyncDomainCanon.canonicalReplaceRule(it) }
        )
        val dictResult = ThreeWayMerge.merge(
            base = base?.dictRules,
            local = localData.dictRules,
            remote = remoteData.dictRules,
            key = { it.name },
            canonical = { SyncDomainCanon.canonicalJson(it) }
        )
        val ttsResult = ThreeWayMerge.merge(
            base = base?.httpTTS,
            local = localData.httpTTS,
            remote = remoteData.httpTTS,
            key = { it.name },
            canonical = { SyncDomainCanon.canonicalHttpTTS(it) }
        )
        val tocResult = ThreeWayMerge.merge(
            base = base?.txtTocRules,
            local = localData.txtTocRules,
            remote = remoteData.txtTocRules,
            key = { it.name },
            canonical = { SyncDomainCanon.canonicalTxtTocRule(it) }
        )
        val serversResult = ThreeWayMerge.merge(
            base = base?.servers,
            local = localData.servers,
            remote = remoteData.servers,
            key = { it.name },
            canonical = { SyncDomainCanon.canonicalServer(it) }
        )
        val searchResult = ThreeWayMerge.merge(
            base = base?.searchKeywords,
            local = localData.searchKeywords,
            remote = remoteData.searchKeywords,
            key = { it.word },
            canonical = { SyncDomainCanon.canonicalJson(it) },
            conflictResolver = { l, r -> if (r.lastUseTime > l.lastUseTime) r else l }
        )
        val keyboardResult = ThreeWayMerge.merge(
            base = base?.keyboardAssists,
            local = localData.keyboardAssists,
            remote = remoteData.keyboardAssists,
            key = { SyncDomainCanon.keyboardAssistKey(it) },
            canonical = { SyncDomainCanon.canonicalJson(it) }
        )

        var localChanges = 0
        if (replaceResult.changedLocal || dictResult.changedLocal || ttsResult.changedLocal ||
            tocResult.changedLocal || serversResult.changedLocal || searchResult.changedLocal ||
            keyboardResult.changedLocal
        ) {
            localChanges = local.applyRulesDiff(
                replaceResult, dictResult, ttsResult, tocResult, serversResult, searchResult, keyboardResult
            )
        }

        val mergedDomain = RulesDomain(
            replaceRules = replaceResult.merged,
            dictRules = dictResult.merged,
            httpTTS = ttsResult.merged,
            txtTocRules = tocResult.merged,
            servers = serversResult.merged,
            searchKeywords = searchResult.merged,
            keyboardAssists = keyboardResult.merged
        ).normalized()

        var uploaded = 0
        if (replaceResult.changedRemote || dictResult.changedRemote || ttsResult.changedRemote ||
            tocResult.changedRemote || serversResult.changedRemote || searchResult.changedRemote ||
            keyboardResult.changedRemote
        ) {
            val etag = putDomain(storage, snap, domain, mergedDomain)
            uploaded = 1
            if (!etag.isNullOrBlank()) snap.remoteDomainTokens[domain.name] = etag
            else snap.remoteDomainTokens.remove(domain.name)
        } else if (remoteToken != null) {
            snap.remoteDomainTokens[domain.name] = remoteToken
        }

        state.saveBase(domain, mergedDomain)
        snap.domainLocalHashes[domain.name] = local.exportRules().normalized().contentHash()
        return DomainSyncOutcome(localChanges = localChanges, uploaded = uploaded)
    }

    private suspend fun syncConfigDomain(
        storage: SyncStorage,
        snap: SyncV6State.Snapshot,
        remoteMeta: RemoteFileMeta?
    ): DomainSyncOutcome {
        val domain = SyncDomain.CONFIG
        val localData = local.exportConfig()
        val localHash = localData.contentHash()
        val baseHash = snap.domainLocalHashes[domain.name]
        val remoteToken = remoteMeta?.remoteToken()
        val lastRemoteToken = snap.remoteDomainTokens[domain.name]

        if (remoteMeta != null && remoteToken == lastRemoteToken && baseHash != null && localHash == baseHash) {
            return DomainSyncOutcome()
        }

        if (remoteMeta == null) {
            // 三个子项任一非空都值得上传；全空则云端无需初始化
            val hasAnyData = localData.readConfigJson != null ||
                !localData.prefs.isNullOrEmpty() ||
                !localData.rssReadRecords.isNullOrEmpty()
            if (!hasAnyData) return DomainSyncOutcome()
            val etag = putDomain(storage, snap, domain, localData)
            state.saveBase(domain, localData)
            snap.domainLocalHashes[domain.name] = localHash
            if (!etag.isNullOrBlank()) snap.remoteDomainTokens[domain.name] = etag
            return DomainSyncOutcome(uploaded = 1)
        }

        if (remoteToken == lastRemoteToken && baseHash != null && localHash != baseHash) {
            // 本机数据全空时必须先拉取云端，绝不能把空载荷覆盖上去
            val hasAnyData = localData.readConfigJson != null ||
                !localData.prefs.isNullOrEmpty() ||
                !localData.rssReadRecords.isNullOrEmpty()
            if (hasAnyData) {
                val etag = putDomain(storage, snap, domain, localData)
                state.saveBase(domain, localData)
                snap.domainLocalHashes[domain.name] = localHash
                if (!etag.isNullOrBlank()) snap.remoteDomainTokens[domain.name] = etag
                return DomainSyncOutcome(uploaded = 1)
            }
        }

        val text = storage.getText("$DOMAINS_DIR${domain.fileName}")
        val remoteData = parseJsonStrict<ConfigDomain>(text)?.takeIf { it.version > 0 }
        if (remoteData == null) {
            logger("云端 config.json 损坏，跳过以保护云端", null)
            return DomainSyncOutcome(unreadable = true)
        }

        val base = state.loadBase(domain, ConfigDomain::class.java)

        // ---- 子项 1/2：排版配置与偏好，沿用「整体覆盖 + 本机优先」策略 ----
        val readConfigChangedLocal = base != null && localData.readConfigJson != base.readConfigJson
        val readConfigChangedRemote = base == null || remoteData.readConfigJson != base.readConfigJson
        val prefsChangedLocal = base != null && localData.prefs != base.prefs
        val prefsChangedRemote = base == null || remoteData.prefs != base.prefs

        var localChanges = 0
        var uploaded = 0

        // 排版配置 / 偏好：本机无改动且云端有改动 → 采纳云端；否则本机优先
        val finalReadConfig: String?
        if (!readConfigChangedLocal && readConfigChangedRemote) {
            finalReadConfig = remoteData.readConfigJson
        } else {
            finalReadConfig = localData.readConfigJson
        }
        val finalPrefs: Map<String, String>?
        if (!prefsChangedLocal && prefsChangedRemote) {
            finalPrefs = remoteData.prefs
        } else {
            finalPrefs = mergePrefs(localData.prefs, remoteData.prefs, base.prefs)
        }

        // ---- 子项 3：RSS 已读记录，走条目级三方合并 ----
        val rssResult = RssReadSync.merge(
            base = base?.rssReadRecords,
            local = localData.rssReadRecords.orEmpty(),
            remote = remoteData.rssReadRecords   // null 表示旧载荷缺失该字段，需跳过
        )
        if (rssResult.changedLocal) {
            localChanges += local.applyRssReadDiff(rssResult)
        }

        // 组装合并结果：已读记录取合并后的权威列表；
        // 若云端本就没有该字段且本机也没有，保持 null 以免误写空数组
        val finalRssRecords: List<RssReadRecord>? = when {
            remoteData.rssReadRecords == null -> remoteData.rssReadRecords
            else -> rssResult.merged
        }

        val mergedConfig = ConfigDomain(
            version = 6,
            readConfigJson = finalReadConfig,
            prefs = finalPrefs,
            rssReadRecords = finalRssRecords
        )

        // 应用排版配置与偏好（已读记录上面已单独落库）
        localChanges += local.applyConfig(
            ConfigDomain(version = 6, readConfigJson = finalReadConfig, prefs = finalPrefs)
        )

        // 是否需要上传
        val needUpload = readConfigChangedLocal || prefsChangedLocal ||
            rssResult.changedRemote ||
            (!readConfigChangedLocal && readConfigChangedRemote) ||
            (!prefsChangedLocal && prefsChangedRemote)

        if (needUpload) {
            val etag = putDomain(storage, snap, domain, mergedConfig)
            uploaded = 1
            if (!etag.isNullOrBlank()) snap.remoteDomainTokens[domain.name] = etag
            else snap.remoteDomainTokens.remove(domain.name)
        } else if (remoteToken != null) {
            snap.remoteDomainTokens[domain.name] = remoteToken
        }

        state.saveBase(domain, mergedConfig)
        snap.domainLocalHashes[domain.name] = local.exportConfig().contentHash()
        return DomainSyncOutcome(localChanges = localChanges, uploaded = uploaded)
    }

    /**
     * 偏好合并：**键级并集，本机优先**。
     *
     * 不做完整的逐键三方合并（用户已确认按「整体覆盖」处理），但保留一条安全边界：
     * 云端有、本机没有的键会被采纳——否则新设备永远拿不到设置。
     * 两边都有同一键时以本机为准，避免同步把用户刚改的值改回去。
     */
    private fun mergePrefs(
        local: Map<String, String>?,
        remote: Map<String, String>?,
        base: Map<String, String>?
    ): Map<String, String>? {
        if (remote.isNullOrEmpty()) return local
        if (local.isNullOrEmpty()) return remote
        val merged = LinkedHashMap<String, String>(remote)
        merged.putAll(local)   // 本机优先
        return merged
    }

    // =========================================================================
    // 旧版（v2–v5）一次性只读迁移
    // =========================================================================

    private data class MigrationResult(
        val migrated: Boolean = false,
        val progressBooks: Int = 0,
        val userDataItems: Int = 0,
        val uploadedItems: Int = 0
    )

    private suspend fun migrateLegacyIfPresent(
        storage: SyncStorage,
        snap: SyncV6State.Snapshot
    ): MigrationResult {
        val legacyDataText = runCatching { storage.getText(LEGACY_SYNC_DATA) }.getOrNull()
        val legacyProgressText = runCatching { storage.getText(LEGACY_PROGRESS_BUNDLE) }.getOrNull()
        if (legacyDataText == null && legacyProgressText == null) return MigrationResult()

        var userDataItems = 0
        var progressBooks = 0
        var uploaded = 0

        val legacyData = parseJsonStrict<LegacySyncData>(legacyDataText)
        if (legacyData != null) {
            logger("检测到旧版 syncData.json，正在平滑迁移至 v6", null)
            // 1. 书架 + 分组 + 书签（与本机安全并集）
            val localShelf = local.exportShelf().normalized()
            val legacyBooks = legacyData.books?.map { ShelfBookMeta.fromLegacy(it) }
            val booksResult = ShelfSync.merge(
                baseBooks = null,
                baseTrash = null,
                localBooks = localShelf.books,
                localTrash = localShelf.bookTrash,
                remoteBooks = legacyBooks,
                remoteTrash = legacyData.bookTrash
            )
            val groupsResult = ThreeWayMerge.merge(
                base = null,
                local = localShelf.groups,
                remote = legacyData.groups,
                keepWhenRemoteEmpty = true,
                key = { it.groupId.toString() },
                canonical = { SyncDomainCanon.canonicalJson(it) }
            )
            val bookmarksResult = ThreeWayMerge.merge(
                base = null,
                local = localShelf.bookmarks,
                remote = legacyData.bookmarks,
                key = { SyncDomainCanon.bookmarkKey(it) },
                canonical = { SyncDomainCanon.canonicalBookmark(it) }
            )
            if (booksResult.changedLocal || groupsResult.changedLocal || bookmarksResult.changedLocal) {
                userDataItems += local.applyShelfDiff(booksResult, groupsResult, bookmarksResult)
            }
            val mergedShelf = ShelfDomain(
                books = booksResult.mergedBooks,
                bookTrash = booksResult.mergedTrash,
                groups = groupsResult.merged,
                bookmarks = bookmarksResult.merged
            ).normalized()
            val shelfEtag = putDomain(storage, snap, SyncDomain.SHELF, mergedShelf)
            state.saveBase(SyncDomain.SHELF, mergedShelf)
            snap.domainLocalHashes[SyncDomain.SHELF.name] = local.exportShelf().normalized().contentHash()
            if (!shelfEtag.isNullOrBlank()) snap.remoteDomainTokens[SyncDomain.SHELF.name] = shelfEtag
            uploaded++

            // 2. 书源 + RSS
            val localSources = local.exportSources().normalized()
            val sourcesResult = ThreeWayMerge.merge(
                base = null,
                local = localSources.sources,
                remote = legacyData.sources,
                keepWhenRemoteEmpty = true,
                key = { it.bookSourceUrl },
                canonical = { SyncDomainCanon.canonicalJson(it) }
            )
            val rssResult = ThreeWayMerge.merge(
                base = null,
                local = localSources.rssSources,
                remote = legacyData.rssSources,
                keepWhenRemoteEmpty = true,
                key = { it.sourceUrl },
                canonical = { SyncDomainCanon.canonicalJson(it) }
            )
            val starsResult = ThreeWayMerge.merge(
                base = null,
                local = localSources.rssStars,
                remote = legacyData.rssStars,
                keepWhenRemoteEmpty = true,
                key = { SyncDomainCanon.rssStarKey(it) },
                canonical = { SyncDomainCanon.canonicalJson(it) }
            )
            if (sourcesResult.changedLocal || rssResult.changedLocal || starsResult.changedLocal) {
                userDataItems += local.applySourcesDiff(sourcesResult, rssResult, starsResult)
            }
            val mergedSources = SourcesDomain(
                sources = sourcesResult.merged,
                rssSources = rssResult.merged,
                rssStars = starsResult.merged
            ).normalized()
            val sourcesEtag = putDomain(storage, snap, SyncDomain.SOURCES, mergedSources)
            state.saveBase(SyncDomain.SOURCES, mergedSources)
            snap.domainLocalHashes[SyncDomain.SOURCES.name] = local.exportSources().normalized().contentHash()
            if (!sourcesEtag.isNullOrBlank()) snap.remoteDomainTokens[SyncDomain.SOURCES.name] = sourcesEtag
            uploaded++

            // 3. 规则域
            val localRules = local.exportRules().normalized()
            val repRes = ThreeWayMerge.merge(null, localRules.replaceRules, legacyData.replaceRules, key = { SyncKeys.replaceRuleKey(it) }, canonical = { SyncDomainCanon.canonicalReplaceRule(it) })
            val dictRes = ThreeWayMerge.merge(null, localRules.dictRules, legacyData.dictRules, key = { it.name }, canonical = { SyncDomainCanon.canonicalJson(it) })
            val ttsRes = ThreeWayMerge.merge(null, localRules.httpTTS, legacyData.httpTTS, key = { it.name }, canonical = { SyncDomainCanon.canonicalHttpTTS(it) })
            val tocRes = ThreeWayMerge.merge(null, localRules.txtTocRules, legacyData.txtTocRules, key = { it.name }, canonical = { SyncDomainCanon.canonicalTxtTocRule(it) })
            val srvRes = ThreeWayMerge.merge(null, localRules.servers, legacyData.servers, key = { it.name }, canonical = { SyncDomainCanon.canonicalServer(it) })
            val kwRes = ThreeWayMerge.merge(null, localRules.searchKeywords, legacyData.searchKeywords, key = { it.word }, canonical = { SyncDomainCanon.canonicalJson(it) })
            val kbRes = ThreeWayMerge.merge(null, localRules.keyboardAssists, legacyData.keyboardAssists, key = { SyncDomainCanon.keyboardAssistKey(it) }, canonical = { SyncDomainCanon.canonicalJson(it) })
            if (repRes.changedLocal || dictRes.changedLocal || ttsRes.changedLocal || tocRes.changedLocal || srvRes.changedLocal || kwRes.changedLocal || kbRes.changedLocal) {
                userDataItems += local.applyRulesDiff(repRes, dictRes, ttsRes, tocRes, srvRes, kwRes, kbRes)
            }
            val mergedRules = RulesDomain(
                replaceRules = repRes.merged,
                dictRules = dictRes.merged,
                httpTTS = ttsRes.merged,
                txtTocRules = tocRes.merged,
                servers = srvRes.merged,
                searchKeywords = kwRes.merged,
                keyboardAssists = kbRes.merged
            ).normalized()
            val rulesEtag = putDomain(storage, snap, SyncDomain.RULES, mergedRules)
            state.saveBase(SyncDomain.RULES, mergedRules)
            snap.domainLocalHashes[SyncDomain.RULES.name] = local.exportRules().normalized().contentHash()
            if (!rulesEtag.isNullOrBlank()) snap.remoteDomainTokens[SyncDomain.RULES.name] = rulesEtag
            uploaded++

            // 4. 旧版阅读记录迁移
            if (local.syncReadRecordEnabled() && !legacyData.readRecords.isNullOrEmpty()) {
                val toInsert = ReadRecordMerge.pick(local.allLocalReadRecords(), legacyData.readRecords)
                if (toInsert.isNotEmpty()) {
                    userDataItems += local.upsertReadRecords(toInsert)
                }
            }

            // 5. 旧版 BookSync 里携带的进度（兜底，避免没有 bookProgress.json 时丢进度）
            val fromBooks = legacyData.books.orEmpty().map {
                BookProgress(
                    name = it.name,
                    author = it.author,
                    durChapterIndex = it.durChapterIndex,
                    durChapterPos = it.durChapterPos,
                    durChapterTime = it.durChapterTime,
                    durChapterTitle = it.durChapterTitle
                )
            }
            if (fromBooks.isNotEmpty()) {
                val remoteMap = ProgressMerge.mergeRemoteProgresses(
                    listOf(fromBooks.associateBy { ProgressMerge.bookKey(it) })
                )
                val updates = ProgressMerge.planLocalUpdates(local.allLocalBookProgresses(), remoteMap)
                if (updates.isNotEmpty()) {
                    progressBooks += local.applyProgressUpdates(updates, clock())
                }
            }
        }

        val legacyBundle = parseJsonStrict<LegacyProgressBundle>(legacyProgressText)
        if (legacyBundle != null && legacyBundle.books.isNotEmpty()) {
            val remoteMap = ProgressMerge.mergeRemoteProgresses(listOf(legacyBundle.books))
            val updates = ProgressMerge.planLocalUpdates(local.allLocalBookProgresses(), remoteMap)
            if (updates.isNotEmpty()) {
                progressBooks += local.applyProgressUpdates(updates, clock())
            }
        }

        val migrated = legacyData != null || legacyBundle != null
        if (migrated) {
            logger("旧版 WebDAV 数据迁移到 v6 完成（进度 $progressBooks，用户数据 $userDataItems）", null)
        }
        return MigrationResult(
            migrated = migrated,
            progressBooks = progressBooks,
            userDataItems = userDataItems,
            uploadedItems = uploaded
        )
    }

    // =========================================================================
    // 工具方法：懒建目录 + 严格 JSON 解析
    // =========================================================================

    private suspend fun putDomain(
        storage: SyncStorage,
        snap: SyncV6State.Snapshot,
        domain: SyncDomain,
        payload: Any
    ): String? = putWithLazyDirs(storage, snap, "$DOMAINS_DIR${domain.fileName}", GSON.toJson(payload))

    private suspend fun putWithLazyDirs(
        storage: SyncStorage,
        snap: SyncV6State.Snapshot,
        relativePath: String,
        content: String
    ): String? {
        if (snap.dirsEnsuredForRoot != storage.rootId) {
            ensureV6Dirs(storage, snap)
        }
        return try {
            storage.putText(relativePath, content)
        } catch (e: WebDavException) {
            // 若远端目录被用户手动删掉导致 404/409，重建目录并重试一次
            if (e is ObjectNotFoundException || e.httpCode == 404 || e.httpCode == 409) {
                ensureV6Dirs(storage, snap)
                storage.putText(relativePath, content)
            } else {
                throw e
            }
        }
    }

    private suspend fun ensureV6Dirs(storage: SyncStorage, snap: SyncV6State.Snapshot) {
        storage.ensureDir("")
        storage.ensureDir(ROOT_DIR)
        storage.ensureDir(DEVICES_DIR)
        storage.ensureDir(DOMAINS_DIR)
        snap.dirsEnsuredForRoot = storage.rootId
    }

    private fun parseDevicePayload(text: String): DevicePayload? {
        if (!text.isJson()) return null
        val parsed = runCatching { GSON.fromJson(text, DevicePayload::class.java) }.getOrNull() ?: return null
        if (parsed.version <= 0) return null
        // 防止 Gson 遇到缺失字段塞入 null
        @Suppress("SENSELESS_COMPARISON")
        if (parsed.progresses == null) return parsed.copy(progresses = emptyMap())
        return parsed
    }

    private inline fun <reified T> parseJsonStrict(text: String?): T? {
        if (text == null || !text.isJson()) return null
        return runCatching { GSON.fromJson(text, T::class.java) }.getOrNull()
    }
}

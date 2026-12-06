package io.legado.app.help.sync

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

/**
 * 远端文件元信息（来自 WebDAV PROPFIND，单次列目录即可拿到全部文件的变化指纹）。
 */
data class RemoteFileMeta(
    val name: String,
    val lastModify: Long = 0L,
    val size: Long = 0L,
    val etag: String = "",
    val isDir: Boolean = false
) {
    fun remoteToken(): String = etag.trim().ifEmpty { "$lastModify:$size" }
}

/**
 * 抽象 WebDAV 存储接口：生产环境接 `WebDav`，单测环境接内存 `FakeSyncStorage`。
 * 所有路径均相对于用户配置的 `rootWebDavUrl`（例如 `sync_v6/devices/abc.json`）。
 */
interface SyncStorage {
    val rootId: String

    /** 列出目录下的直接子项；目录不存在（404）返回 null；网络/认证/限流错误直接抛异常 */
    suspend fun listDir(relativeDir: String): List<RemoteFileMeta>?

    /** 确保目录存在（懒创建） */
    suspend fun ensureDir(relativeDir: String)

    /** 下载文本内容；文件不存在（404）返回 null；其他异常直接抛出 */
    suspend fun getText(relativePath: String): String?

    /** 上传文本内容，返回服务端响应的 ETag（若无则返回 null） */
    suspend fun putText(relativePath: String, content: String): String?
}

/**
 * 本机数据库与配置读写适配器：生产环境接 Room + ReadBookConfig，单测环境接内存实现。
 */
interface LocalSyncAdapter {
    fun deviceId(): String
    fun syncReadRecordEnabled(): Boolean

    /** 导出高频数据（仅包含真正打开阅读过的书的进度 + 本设备自己的阅读时长） */
    fun exportDevicePayload(now: Long): DevicePayload

    /** 导出全部本地书的当前进度（用于与远端设备进度比对） */
    fun allLocalBookProgresses(): List<BookProgress>

    /** 应用远端胜出的进度到本地书架，返回实际更新本数 */
    fun applyProgressUpdates(updates: Map<String, BookProgress>, syncTime: Long): Int

    /** 获取本地全部阅读记录（所有设备），用于合并远端阅读时长 */
    fun allLocalReadRecords(): List<ReadRecord>

    /** 写入合并后的阅读记录，返回写入条数 */
    fun upsertReadRecords(records: List<ReadRecord>): Int

    // ---- 4 个低频域 ----

    fun exportShelf(): ShelfDomain
    fun applyShelfDiff(
        booksResult: ShelfBooksMergeResult,
        groupsResult: ThreeWayResult<BookGroup>,
        bookmarksResult: ThreeWayResult<Bookmark>
    ): Int

    fun exportSources(): SourcesDomain
    fun applySourcesDiff(
        sourcesResult: ThreeWayResult<BookSource>,
        rssSourcesResult: ThreeWayResult<RssSource>,
        rssStarsResult: ThreeWayResult<RssStar>
    ): Int

    fun exportRules(): RulesDomain
    fun applyRulesDiff(
        replaceRulesResult: ThreeWayResult<ReplaceRule>,
        dictRulesResult: ThreeWayResult<DictRule>,
        httpTTSResult: ThreeWayResult<HttpTTS>,
        txtTocRulesResult: ThreeWayResult<TxtTocRule>,
        serversResult: ThreeWayResult<Server>,
        searchKeywordsResult: ThreeWayResult<SearchKeyword>,
        keyboardAssistsResult: ThreeWayResult<KeyboardAssist>
    ): Int

    fun exportConfig(): ConfigDomain
    fun applyConfig(config: ConfigDomain): Int

    /** 导出应用偏好（只含 [SyncPrefKeys.SYNCED] 白名单内的键）。 */
    fun exportPrefs(): Map<String, String>

    /** 应用远端偏好，返回实际写入的键数。只写白名单内的键。 */
    fun applyPrefs(prefs: Map<String, String>): Int

    /** 导出 RSS 已读记录（已按 [RssReadSync.MAX_SYNC_RECORDS] 截断）。 */
    fun exportRssReadRecords(): List<RssReadRecord>

    /** 应用 RSS 已读记录的合并结果，返回实际影响的行数。 */
    fun applyRssReadDiff(result: ThreeWayResult<RssReadRecord>): Int
}

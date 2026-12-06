package io.legado.app.help.sync

import androidx.annotation.Keep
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
import io.legado.app.utils.GSON

/**
 * WebDAV 同步 v6 的分层载荷模型。
 *
 * - 高频层：[DevicePayload] —— `sync_v6/devices/<deviceId>.json`（每设备独占写）
 * - 低频层：4 个独立域 —— `sync_v6/domains/{shelf,sources,rules,config}.json`
 */
enum class SyncDomain(val fileName: String) {
    SHELF("shelf.json"),
    SOURCES("sources.json"),
    RULES("rules.json"),
    CONFIG("config.json")
}

/** 单设备高频载荷：只写自己的进度与阅读时长，永不与其他设备产生写冲突 */
@Keep
data class DevicePayload(
    val version: Int = 6,
    val deviceId: String = "",
    val updatedAt: Long = 0L,
    val progresses: Map<String, BookProgress> = emptyMap(),
    val readRecords: List<ReadRecord>? = null
) {
    /** 用于判断本设备高频数据自上次上传以来是否真的变过（排除 updatedAt 噪声） */
    fun contentHash(): String {
        val normalized = copy(
            updatedAt = 0L,
            progresses = progresses.toSortedMap(),
            readRecords = readRecords?.sortedWith(compareBy({ it.deviceId }, { it.bookName }))
        )
        return SyncFingerprint.sha256Hex(GSON.toJson(normalized))
    }
}

/** 域 1：书架元数据（不含阅读进度）+ 回收站 + 分组 + 书签 */
@Keep
data class ShelfDomain(
    val version: Int = 6,
    val books: List<ShelfBookMeta> = emptyList(),
    val bookTrash: List<BookTrashSync> = emptyList(),
    val groups: List<BookGroup> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList()
) {
    @Suppress("USELESS_ELVIS")
    fun sanitized(): ShelfDomain = copy(
        books = books ?: emptyList(),
        bookTrash = bookTrash ?: emptyList(),
        groups = groups ?: emptyList(),
        bookmarks = bookmarks ?: emptyList()
    )

    fun normalized(): ShelfDomain = sanitized().let { s ->
        s.copy(
            books = s.books.sortedWith(compareBy({ it.name }, { it.author })),
            bookTrash = s.bookTrash.sortedWith(compareBy({ it.name }, { it.author })),
            groups = s.groups.sortedBy { it.groupId },
            bookmarks = s.bookmarks.sortedBy { SyncDomainCanon.bookmarkKey(it) }
        )
    }

    fun contentHash(): String = SyncFingerprint.sha256Hex(GSON.toJson(
        normalized().copy(
            bookmarks = bookmarks.sortedBy { SyncDomainCanon.bookmarkKey(it) }
                .map { it.copy(time = 0L) }
        )
    ))
}

/** 域 2：书源 + RSS 源 + RSS 收藏（体积最大、变更最少，未改动时 0 流量跳过） */
@Keep
data class SourcesDomain(
    val version: Int = 6,
    val sources: List<BookSource> = emptyList(),
    val rssSources: List<RssSource> = emptyList(),
    val rssStars: List<RssStar> = emptyList()
) {
    @Suppress("USELESS_ELVIS")
    fun sanitized(): SourcesDomain = copy(
        sources = sources ?: emptyList(),
        rssSources = rssSources ?: emptyList(),
        rssStars = rssStars ?: emptyList()
    )

    fun normalized(): SourcesDomain = sanitized().let { s ->
        s.copy(
            sources = s.sources.sortedBy { it.bookSourceUrl },
            rssSources = s.rssSources.sortedBy { it.sourceUrl },
            rssStars = s.rssStars.sortedWith(compareBy({ it.origin }, { it.link }))
        )
    }

    fun contentHash(): String = SyncFingerprint.sha256Hex(GSON.toJson(normalized()))
}

/** 域 3：替换规则、字典、TTS、TXT 目录规则、服务器、搜索历史、键盘辅助 */
@Keep
data class RulesDomain(
    val version: Int = 6,
    val replaceRules: List<ReplaceRule> = emptyList(),
    val dictRules: List<DictRule> = emptyList(),
    val httpTTS: List<HttpTTS> = emptyList(),
    val txtTocRules: List<TxtTocRule> = emptyList(),
    val servers: List<Server> = emptyList(),
    val searchKeywords: List<SearchKeyword> = emptyList(),
    val keyboardAssists: List<KeyboardAssist> = emptyList()
) {
    @Suppress("USELESS_ELVIS")
    fun sanitized(): RulesDomain = copy(
        replaceRules = replaceRules ?: emptyList(),
        dictRules = dictRules ?: emptyList(),
        httpTTS = httpTTS ?: emptyList(),
        txtTocRules = txtTocRules ?: emptyList(),
        servers = servers ?: emptyList(),
        searchKeywords = searchKeywords ?: emptyList(),
        keyboardAssists = keyboardAssists ?: emptyList()
    )

    fun normalized(): RulesDomain = sanitized().let { s ->
        s.copy(
            replaceRules = s.replaceRules.sortedBy { SyncKeys.replaceRuleKey(it) },
            dictRules = s.dictRules.sortedBy { it.name },
            httpTTS = s.httpTTS.sortedBy { it.name },
            txtTocRules = s.txtTocRules.sortedBy { it.name },
            servers = s.servers.sortedBy { it.name },
            searchKeywords = s.searchKeywords.sortedBy { it.word },
            keyboardAssists = s.keyboardAssists.sortedWith(compareBy({ it.type }, { it.key }))
        )
    }

    fun contentHash(): String {
        val norm = normalized()
        val stripped = norm.copy(
            replaceRules = norm.replaceRules.map { it.copy(id = 0L) },
            httpTTS = norm.httpTTS.map { it.copy(id = 0L) },
            txtTocRules = norm.txtTocRules.map { it.copy(id = 0L) },
            servers = norm.servers.map { it.copy(id = 0L) }
        )
        return SyncFingerprint.sha256Hex(GSON.toJson(stripped))
    }
}

/**
 * 域 4：阅读排版配置（纳入三方合并，不再依赖跨设备不可靠的文件修改时间）
 * + 应用偏好（[prefs]，只含 [SyncPrefKeys.SYNCED] 白名单内的键）。
 *
 * 两者并入同一域的理由：都是「应用级配置」，换设备时一起需要；且不新增 PROPFIND 目标，
 * 可完整复用既有的 ETag 快路径与三方合并框架。
 */
@Keep
data class ConfigDomain(
    val version: Int = 6,
    val readConfigJson: String? = null,
    /** 应用偏好，键为 SharedPreferences 真实存储值，值为统一字符串化的原始值。 */
    val prefs: Map<String, String>? = null,
    /**
     * RSS 已读记录，合并规则见 [RssReadSync]。
     *
     * **`null` 与 `emptyList()` 语义完全不同**：`null` 表示旧版载荷从未同步过该字段，
     * 合并时须跳过（否则会清空本机历史）；`emptyList()` 表示用户主动清空，
     * 应当传播删除。
     */
    val rssReadRecords: List<RssReadRecord>? = null
) {
    fun sanitized(): ConfigDomain = copy(
        prefs = prefs?.filterKeys { it in SyncPrefKeys.SYNCED },
        rssReadRecords = rssReadRecords?.filter { it.record.isNotBlank() }
    )

    fun contentHash(): String = SyncFingerprint.sha256Hex(GSON.toJson(this))
}

/**
 * 各类目的稳定逻辑键与规范化内容签名（剥离本机自增/时间戳主键）。
 */
object SyncDomainCanon {

    fun bookmarkKey(b: Bookmark): String =
        "${b.bookName}\u0001${b.bookAuthor}\u0001${b.chapterIndex}\u0001${b.chapterPos}"

    fun rssStarKey(s: RssStar): String = "${s.origin}\u0001${s.link}"

    fun keyboardAssistKey(k: KeyboardAssist): String = "${k.type}\u0001${k.key}"

    fun canonicalBookmark(b: Bookmark): String = GSON.toJson(b.copy(time = 0L))

    fun canonicalReplaceRule(r: ReplaceRule): String = GSON.toJson(r.copy(id = 0L))

    fun canonicalHttpTTS(t: HttpTTS): String = GSON.toJson(t.copy(id = 0L))

    fun canonicalTxtTocRule(t: TxtTocRule): String = GSON.toJson(t.copy(id = 0L))

    fun canonicalServer(s: Server): String = GSON.toJson(s.copy(id = 0L))

    fun <T> canonicalJson(item: T): String = GSON.toJson(item)
}

/**
 * 供旧版 `syncData.json` 只读迁移使用的兼容解析模型。
 */
@Keep
data class LegacySyncData(
    val version: Int = 3,
    val groups: List<BookGroup> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),
    val sources: List<BookSource> = emptyList(),
    val books: List<BookSync>? = null,
    val bookTrash: List<BookTrashSync>? = null,
    val rssSources: List<RssSource>? = null,
    val replaceRules: List<ReplaceRule>? = null,
    val dictRules: List<DictRule>? = null,
    val httpTTS: List<HttpTTS>? = null,
    val txtTocRules: List<TxtTocRule>? = null,
    val servers: List<Server>? = null,
    val rssStars: List<RssStar>? = null,
    val searchKeywords: List<SearchKeyword>? = null,
    val keyboardAssists: List<KeyboardAssist>? = null,
    val readRecords: List<ReadRecord>? = null
)

@Keep
data class LegacyProgressBundle(
    val version: Int = 2,
    val books: Map<String, BookProgress> = emptyMap()
)

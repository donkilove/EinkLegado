package io.legado.app.help

import android.content.Context
import android.net.Uri
import io.legado.app.R
import io.legado.app.constant.AppConst
import io.legado.app.constant.AppLog
import io.legado.app.constant.PreferKey
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.data.entities.BookProgress
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.config.AppConfig
import io.legado.app.help.sync.RoomLocalSyncAdapter
import io.legado.app.help.sync.SyncOutcome
import io.legado.app.help.sync.SyncV6Engine
import io.legado.app.help.sync.SyncV6State
import io.legado.app.help.sync.WebDavSyncStorage
import io.legado.app.lib.webdav.Authorization
import io.legado.app.lib.webdav.WebDav
import io.legado.app.lib.webdav.WebDavFile
import io.legado.app.model.remote.RemoteBookWebDav
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.getPrefString
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import splitties.init.appCtx
import java.io.File

/**
 * WebDAV 同步统一入口（v6）。
 *
 * 与旧版的关键改进：
 * - 初始化不再在 `init` 里 `runBlocking` 发 6 次建目录请求，彻底杜绝冷启动卡顿与坚果云请求浪费；
 * - 认证 401 不再静默删除用户已保存的密码，改为明确提示；
 * - 全部同步交由 [SyncV6Engine] 执行（全局串行锁 + 高频设备独占文件 + 低频 4 域三方合并）。
 */
object AppWebDav {
    private const val defaultWebDavUrl = "https://dav.jianguoyun.com/dav/"
    private val exportsWebDavUrl get() = "${rootWebDavUrl}books/"
    private val bgWebDavUrl get() = "${rootWebDavUrl}background/"

    @Volatile
    var authorization: Authorization? = null
        private set

    @Volatile
    var defaultBookWebDav: RemoteBookWebDav? = null

    val isOk get() = authorization != null

    val isJianGuoYun get() = rootWebDavUrl.startsWith(defaultWebDavUrl, true)

    private val syncState by lazy {
        SyncV6State(File(appCtx.filesDir, "sync_v6"))
    }

    private val localAdapter by lazy {
        RoomLocalSyncAdapter(
            db = appDb,
            deviceIdProvider = { syncState.resolveDeviceId { AppConst.androidId } }
        )
    }

    private val engine by lazy {
        SyncV6Engine(
            state = syncState,
            local = localAdapter,
            logger = { msg, err ->
                if (err != null) AppLog.put(msg, err) else AppLog.put(msg)
            }
        )
    }

    init {
        refreshLocalCredentials()
    }

    private val rootWebDavUrl: String
        get() {
            val configUrl = appCtx.getPrefString(PreferKey.webDavUrl)?.trim()
            var url = if (configUrl.isNullOrEmpty()) defaultWebDavUrl else configUrl
            if (!url.endsWith("/")) url = "${url}/"
            AppConfig.webDavDir?.trim()?.let {
                if (it.isNotEmpty()) {
                    url = "${url}${it}/"
                }
            }
            return url
        }

    /** 仅从本地偏好读取凭据并构造对象，0 网络请求，绝不阻塞主线程 */
    private fun refreshLocalCredentials(): Authorization? {
        val account = appCtx.getPrefString(PreferKey.webDavAccount)?.trim()
        val password = appCtx.getPrefString(PreferKey.webDavPassword)
        if (account.isNullOrEmpty() || password.isNullOrEmpty()) {
            authorization = null
            defaultBookWebDav = null
            return null
        }
        val auth = Authorization(account, password)
        val rootBooksUrl = "${rootWebDavUrl}books/"
        defaultBookWebDav = RemoteBookWebDav(rootBooksUrl, auth)
        authorization = auth
        return auth
    }

    private fun currentStorage(): WebDavSyncStorage? {
        val auth = authorization ?: refreshLocalCredentials() ?: return null
        return WebDavSyncStorage(rootWebDavUrl, auth)
    }

    /**
     * 用户修改 WebDAV 配置后调用：刷新本地凭据，并做一次轻量认证校验。
     * 认证失败仅提示用户检查账号/应用密码，**绝不静默删掉用户密码**。
     */
    suspend fun upConfig() {
        kotlin.runCatching {
            val auth = refreshLocalCredentials() ?: return
            if (!NetworkUtils.isAvailable()) return
            if (!WebDav(rootWebDavUrl, auth).check()) {
                appCtx.toastOnUi(R.string.webdav_application_authorization_error)
            }
        }
    }

    private suspend fun getAllBgWebDavFiles(): Result<List<WebDavFile>> {
        return kotlin.runCatching {
            if (!NetworkUtils.isAvailable())
                throw NoStackTraceException("网络未连接")
            val auth = authorization ?: refreshLocalCredentials()
                ?: throw NoStackTraceException("webDav未配置")
            WebDav(bgWebDavUrl, auth).listFiles()
        }
    }

    suspend fun upBgs(files: Array<File>) {
        val auth = authorization ?: refreshLocalCredentials() ?: return
        if (!NetworkUtils.isAvailable()) return
        WebDav(bgWebDavUrl, auth).makeAsDir()
        val bgWebDavFiles = getAllBgWebDavFiles().getOrThrow()
            .map { it.displayName }
            .toSet()
        files.forEach {
            if (!bgWebDavFiles.contains(it.name) && it.exists()) {
                WebDav("$bgWebDavUrl${it.name}", auth).upload(it)
            }
        }
    }

    @Suppress("unused")
    suspend fun downBgs() {
        val auth = authorization ?: refreshLocalCredentials() ?: return
        if (!NetworkUtils.isAvailable()) return
        getAllBgWebDavFiles().getOrThrow()
    }

    @Suppress("unused")
    suspend fun exportWebDav(byteArray: ByteArray, fileName: String) {
        if (!NetworkUtils.isAvailable()) return
        try {
            val auth = authorization ?: refreshLocalCredentials() ?: return
            WebDav(exportsWebDavUrl, auth).makeAsDir()
            val putUrl = exportsWebDavUrl + fileName
            WebDav(putUrl, auth).upload(byteArray, "text/plain")
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            AppLog.put("WebDav导出失败\n${e.localizedMessage}", e, true)
        }
    }

    suspend fun exportWebDav(uri: Uri, fileName: String) {
        if (!NetworkUtils.isAvailable()) return
        try {
            val auth = authorization ?: refreshLocalCredentials() ?: return
            WebDav(exportsWebDavUrl, auth).makeAsDir()
            val putUrl = exportsWebDavUrl + fileName
            WebDav(putUrl, auth).upload(uri, "text/plain")
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            AppLog.put("WebDav导出失败\n${e.localizedMessage}", e, true)
        }
    }

    /**
     * 上传本设备的阅读进度与时长（仅 1 次 PUT 到本设备独占文件，0 冲突）。
     * 离线或失败时不更新本机已上传哈希，网络恢复或下次同步时自动一并补齐。
     */
    suspend fun uploadBookProgress(
        book: Book,
        toast: Boolean = false,
        onSuccess: (() -> Unit)? = null
    ) {
        if (!AppConfig.syncBookProgress) return
        if (!NetworkUtils.isAvailable()) return
        val storage = currentStorage() ?: return
        try {
            if (engine.pushOwnDeviceState(storage)) {
                book.syncTime = System.currentTimeMillis()
                onSuccess?.invoke()
            }
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            AppLog.put("上传进度失败，将在下次同步自动补传\n${e.localizedMessage}", e, toast)
        }
    }

    suspend fun uploadBookProgress(
        @Suppress("UNUSED_PARAMETER") bookProgress: BookProgress,
        onSuccess: (() -> Unit)? = null
    ) {
        if (!AppConfig.syncBookProgress) return
        if (!NetworkUtils.isAvailable()) return
        val storage = currentStorage() ?: return
        try {
            if (engine.pushOwnDeviceState(storage)) {
                onSuccess?.invoke()
            }
        } catch (e: Exception) {
            currentCoroutineContext().ensureActive()
            AppLog.put("上传进度失败，将在下次同步自动补传\n${e.localizedMessage}", e)
        }
    }

    /**
     * 网络恢复时补传本设备离线期间产生的阅读进度与时长（最多 1 次 PUT）。
     */
    suspend fun flushPendingProgress(): Int {
        if (!AppConfig.syncBookProgress) return 0
        if (!NetworkUtils.isAvailable()) return 0
        val storage = currentStorage() ?: return 0
        return kotlin.runCatching {
            if (engine.pushOwnDeviceState(storage)) 1 else 0
        }.onFailure {
            currentCoroutineContext().ensureActive()
            AppLog.put("补传进度失败\n${it.localizedMessage}", it)
        }.getOrDefault(0)
    }

    /**
     * 拉取其他设备对该书的最新操作进度（供阅读页打开时核对）。
     */
    suspend fun getBookProgress(book: Book): BookProgress? {
        if (!NetworkUtils.isAvailable()) return null
        val storage = currentStorage() ?: return null
        return kotlin.runCatching {
            engine.getLatestRemoteProgress(storage, book.name, book.author)
        }.onFailure {
            currentCoroutineContext().ensureActive()
            AppLog.put("拉取阅读进度失败\n${it.localizedMessage}", it)
        }.getOrNull()
    }

    /**
     * 全量同步（v6）：低频 4 域（含书架/回收站/分组/书签/书源/规则/排版配置）+ 高频设备进度与时长。
     *
     * @param withUserData 是否同步低频 4 域（隐式切页可传 false，仅同步高频进度与时长）
     * @param force 用户主动触发传 true，绕过 60 秒节流
     */
    suspend fun downloadAllBookProgress(
        withUserData: Boolean = false,
        force: Boolean = false
    ): SyncOutcome {
        if (!AppConfig.syncBookProgress) {
            return SyncOutcome(reason = SyncOutcome.Reason.Disabled)
        }
        if (!NetworkUtils.isAvailable()) {
            return SyncOutcome(reason = SyncOutcome.Reason.NetworkUnavailable)
        }
        val storage = currentStorage()
            ?: return SyncOutcome(reason = SyncOutcome.Reason.NotConfigured)
        return engine.syncAll(storage, withUserData = withUserData, force = force)
    }

    /**
     * 把 [SyncOutcome] 翻译成面向用户的清晰文案。
     */
    fun formatMessage(context: Context, outcome: SyncOutcome): String =
        when (outcome.messageKind()) {
            SyncOutcome.MessageKind.Synced -> {
                val n = outcome.progressBooks + outcome.userDataItems
                if (outcome.userDataItems == 0) {
                    context.getString(R.string.sync_progress_done, outcome.progressBooks)
                } else {
                    context.getString(R.string.sync_now_items, n)
                }
            }

            SyncOutcome.MessageKind.Uploaded -> context.getString(R.string.sync_now_uploaded)
            SyncOutcome.MessageKind.UpToDate -> context.getString(R.string.sync_now_no_change)
            SyncOutcome.MessageKind.NotConfigured -> context.getString(R.string.web_dav_not_configured)
            SyncOutcome.MessageKind.NetworkUnavailable ->
                context.getString(R.string.sync_now_network_unavailable)

            SyncOutcome.MessageKind.Disabled -> context.getString(R.string.sync_now_disabled)
            SyncOutcome.MessageKind.Throttled -> context.getString(R.string.sync_now_throttled)
            SyncOutcome.MessageKind.AuthFailed -> context.getString(R.string.sync_now_auth_failed)
            SyncOutcome.MessageKind.RateLimited -> context.getString(R.string.sync_now_rate_limited)
            SyncOutcome.MessageKind.RemoteUnreadable ->
                context.getString(R.string.sync_now_remote_unreadable)

            SyncOutcome.MessageKind.Failed -> context.getString(R.string.sync_now_failed)
        }
}

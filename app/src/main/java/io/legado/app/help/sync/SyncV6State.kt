package io.legado.app.help.sync

import io.legado.app.data.entities.BookProgress
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import java.io.File
import java.util.UUID

/**
 * WebDAV 同步 v6 的本机状态与基线存储（落在 `files/sync_v6/`）。
 *
 * 无需修改任何 Room 数据库表结构：
 * - `state.json`：记录各域的远端 token（ETag）、上次同步后的本机哈希、已上传设备哈希、已建目录标记、上次成功时间；
 * - `base_<domain>.json`：各低频域上次同步一致时的基线快照（3-Way Merge 的 Base）；
 * - `device_id`：当系统 `ANDROID_ID` 不可用时的持久化兜底设备 ID。
 */
class SyncV6State(private val dir: File) {

    data class Snapshot(
        var dirsEnsuredForRoot: String? = null,
        var lastUploadedDeviceHash: String? = null,
        var remoteDeviceTokens: MutableMap<String, String> = linkedMapOf(),
        var remoteDomainTokens: MutableMap<String, String> = linkedMapOf(),
        var domainLocalHashes: MutableMap<String, String> = linkedMapOf(),
        var lastSuccessAt: Long = 0L
    )

    private val stateFile: File get() = File(dir, "state.json")
    private val deviceIdFile: File get() = File(dir, "device_id")

    private var cached: Snapshot? = null

    /** 内存中缓存的最近一次合并后的远端进度（用于阅读页打开时快速参考） */
    @Volatile
    var remoteProgressCache: Map<String, BookProgress> = emptyMap()

    @Synchronized
    fun load(): Snapshot {
        cached?.let { return it }
        val loaded = runCatching {
            if (stateFile.exists()) {
                val text = stateFile.readText()
                if (text.isNotBlank()) {
                    GSON.fromJsonObject<Snapshot>(text).getOrNull()
                } else {
                    null
                }
            } else {
                null
            }
        }.getOrNull() ?: Snapshot()
        // 防御 Gson 把缺失 map 反序列化成 null
        @Suppress("SENSELESS_COMPARISON")
        if (loaded.remoteDeviceTokens == null) loaded.remoteDeviceTokens = linkedMapOf()
        @Suppress("SENSELESS_COMPARISON")
        if (loaded.remoteDomainTokens == null) loaded.remoteDomainTokens = linkedMapOf()
        @Suppress("SENSELESS_COMPARISON")
        if (loaded.domainLocalHashes == null) loaded.domainLocalHashes = linkedMapOf()
        cached = loaded
        return loaded
    }

    @Synchronized
    fun save(snapshot: Snapshot = load()) {
        cached = snapshot
        runCatching {
            if (!dir.exists()) dir.mkdirs()
            stateFile.writeText(GSON.toJson(snapshot))
        }
    }

    @Synchronized
    fun markSuccess(now: Long = System.currentTimeMillis()) {
        val snap = load()
        snap.lastSuccessAt = now
        save(snap)
    }

    @Synchronized
    fun resetForNewServer() {
        cached = Snapshot()
        remoteProgressCache = emptyMap()
        runCatching {
            if (dir.exists()) {
                dir.listFiles()?.forEach { f ->
                    if (f.name != "device_id") f.delete()
                }
            }
        }
    }

    /** 获取或生成稳定的文件名安全设备 ID */
    @Synchronized
    fun resolveDeviceId(androidIdProvider: () -> String?): String {
        val raw = runCatching { androidIdProvider() }.getOrNull().orEmpty().trim()
        val sanitized = raw.replace(Regex("[^a-zA-Z0-9_-]"), "")
        if (sanitized.isNotEmpty() && !sanitized.equals("null", ignoreCase = true)) {
            return sanitized
        }
        runCatching {
            if (deviceIdFile.exists()) {
                val saved = deviceIdFile.readText().trim()
                if (saved.isNotEmpty()) return saved
            }
        }
        val generated = "dev_" + UUID.randomUUID().toString().replace("-", "").take(16)
        runCatching {
            if (!dir.exists()) dir.mkdirs()
            deviceIdFile.writeText(generated)
        }
        return generated
    }

    private fun baseFile(domain: SyncDomain): File = File(dir, "base_${domain.fileName}")

    @Synchronized
    fun <T> loadBase(domain: SyncDomain, clazz: Class<T>): T? {
        val f = baseFile(domain)
        if (!f.exists()) return null
        return runCatching {
            val text = f.readText()
            if (text.isBlank()) null else GSON.fromJson(text, clazz)
        }.getOrNull()
    }

    @Synchronized
    fun saveBase(domain: SyncDomain, data: Any) {
        runCatching {
            if (!dir.exists()) dir.mkdirs()
            baseFile(domain).writeText(GSON.toJson(data))
        }
    }
}

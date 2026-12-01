package io.legado.app.help.sync

import io.legado.app.lib.webdav.Authorization
import io.legado.app.lib.webdav.ObjectNotFoundException
import io.legado.app.lib.webdav.WebDav

/**
 * 基于 [WebDav] 的 [SyncStorage] 生产实现。
 */
class WebDavSyncStorage(
    private val rootUrl: String,
    private val authorization: Authorization
) : SyncStorage {

    override val rootId: String get() = rootUrl

    private fun resolve(relativePath: String): String =
        if (relativePath.isEmpty()) rootUrl else rootUrl + relativePath

    override suspend fun listDir(relativeDir: String): List<RemoteFileMeta>? {
        return try {
            WebDav(resolve(relativeDir), authorization).listFiles().map { file ->
                RemoteFileMeta(
                    name = file.displayName,
                    lastModify = file.lastModify,
                    size = file.size,
                    etag = file.etag,
                    isDir = file.isDir
                )
            }
        } catch (_: ObjectNotFoundException) {
            null
        }
    }

    override suspend fun ensureDir(relativeDir: String) {
        WebDav(resolve(relativeDir), authorization).makeAsDir()
    }

    override suspend fun getText(relativePath: String): String? {
        return try {
            String(WebDav(resolve(relativePath), authorization).download(), Charsets.UTF_8)
        } catch (_: ObjectNotFoundException) {
            null
        }
    }

    override suspend fun putText(relativePath: String, content: String): String? {
        return WebDav(resolve(relativePath), authorization)
            .uploadReturningEtag(content.toByteArray(Charsets.UTF_8), "application/json")
    }
}

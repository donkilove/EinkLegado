package io.legado.app.lib.webdav

/**
 * webDavFile
 */
@Suppress("unused")
class WebDavFile(
    urlStr: String,
    authorization: Authorization,
    val displayName: String,
    val urlName: String,
    val size: Long,
    val contentType: String,
    val resourceType: String,
    val lastModify: Long,
    val etag: String = ""
) : WebDav(urlStr, authorization) {

    val isDir by lazy {
        isDir(contentType, resourceType)
    }

    /**
     * 用于快速判断远端文件是否发生变化。
     * 优先使用标准 WebDAV ETag（坚果云/Nextcloud/Alist 均支持），缺失时回退到 修改时间+大小。
     */
    fun remoteToken(): String = etag.trim().ifEmpty { "$lastModify:$size" }

    companion object {
        fun isDir(contentType: String, resourceType: String): Boolean {
            return contentType == "httpd/unix-directory"
                    || resourceType.lowercase().contains("collection")
        }
    }

}

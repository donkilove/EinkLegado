package io.legado.app.lib.webdav

open class WebDavException(
    msg: String,
    val httpCode: Int = 0
) : Exception(msg) {

    val isAuthError: Boolean get() = httpCode == 401 || httpCode == 403
    val isRateLimited: Boolean get() = httpCode == 429 || httpCode == 503

    override fun fillInStackTrace(): Throwable {
        return this
    }

}

class ObjectNotFoundException(msg: String) : WebDavException(msg, 404)
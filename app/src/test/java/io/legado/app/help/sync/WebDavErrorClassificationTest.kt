package io.legado.app.help.sync

import io.legado.app.lib.webdav.ObjectNotFoundException
import io.legado.app.lib.webdav.WebDav
import io.legado.app.lib.webdav.WebDavException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * AC-1：验证标准 HTTP 404（坚果云 / Alist / Nginx / Caddy / Nextcloud）均统一抛 [ObjectNotFoundException]，
 * 以及 401/403/429/503 的精确分类。
 */
class WebDavErrorClassificationTest {

    @Test
    fun `标准 HTTP 404 带 Not Found 响应文本必须抛 ObjectNotFoundException`() {
        try {
            WebDav.throwForHttpError(404, "Not Found", "<html>404</html>", "https://dav.jianguoyun.com/dav/legado/sync_v6/")
            fail("expected ObjectNotFoundException")
        } catch (e: ObjectNotFoundException) {
            assertEquals(404, e.httpCode)
        }
    }

    @Test
    fun `HTTP 404 空响应体必须抛 ObjectNotFoundException`() {
        try {
            WebDav.throwForHttpError(404, "", "", "https://alist.example.com/dav/sync_v6/")
            fail("expected ObjectNotFoundException")
        } catch (e: ObjectNotFoundException) {
            assertEquals(404, e.httpCode)
        }
    }

    @Test
    fun `SabreDAV XML ObjectNotFound 同样抛 ObjectNotFoundException`() {
        val xml = """<d:error xmlns:d="DAV:" xmlns:s="http://sabredav.org/ns"><s:exception>ObjectNotFound</s:exception><s:message>missing</s:message></d:error>"""
        try {
            WebDav.throwForHttpError(400, "", xml, "https://nextcloud.example.com/dav/")
            fail("expected ObjectNotFoundException")
        } catch (e: ObjectNotFoundException) {
            assertEquals(404, e.httpCode)
        }
    }

    @Test
    fun `401 与 403 分类为认证错误`() {
        for (code in listOf(401, 403)) {
            try {
                WebDav.throwForHttpError(code, "Unauthorized", "", "https://dav.jianguoyun.com/dav/")
                fail("expected WebDavException")
            } catch (e: WebDavException) {
                assertFalse(e is ObjectNotFoundException)
                assertEquals(code, e.httpCode)
                assertTrue(e.isAuthError)
                assertFalse(e.isRateLimited)
            }
        }
    }

    @Test
    fun `429 与 503 分类为限流错误`() {
        for (code in listOf(429, 503)) {
            try {
                WebDav.throwForHttpError(code, "Too Many Requests", "", "https://dav.jianguoyun.com/dav/")
                fail("expected WebDavException")
            } catch (e: WebDavException) {
                assertFalse(e is ObjectNotFoundException)
                assertEquals(code, e.httpCode)
                assertTrue(e.isRateLimited)
                assertFalse(e.isAuthError)
            }
        }
    }
}

package io.legado.app.help.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncFingerprintTest {

    @Test
    fun `同一份数据多次计算结果一致`() {
        val json = """{"version":6,"books":[]}"""
        assertEquals(SyncFingerprint.ofJson(json), SyncFingerprint.ofJson(json))
    }

    @Test
    fun `指纹带版本前缀且 SHA-256 长度固定`() {
        val fp = SyncFingerprint.ofJson("""{"version":6}""")
        assertTrue(fp.startsWith("v6:"))
        assertEquals("v6:".length + 64, fp.length)
    }

    @Test
    fun `内容不同则指纹不同`() {
        assertNotEquals(
            SyncFingerprint.ofJson("""{"version":6,"a":1}"""),
            SyncFingerprint.ofJson("""{"version":6,"a":2}""")
        )
    }

    @Test
    fun `旧格式纯数字指纹被识别为过期`() {
        assertTrue(SyncFingerprint.isLegacy("123456789"))
        assertTrue(SyncFingerprint.isLegacy("-987654321"))
    }

    @Test
    fun `新格式指纹与空值不被视为旧格式`() {
        assertFalse(SyncFingerprint.isLegacy(SyncFingerprint.ofJson("{}")))
        assertFalse(SyncFingerprint.isLegacy(""))
        assertFalse(SyncFingerprint.isLegacy(null))
    }
}

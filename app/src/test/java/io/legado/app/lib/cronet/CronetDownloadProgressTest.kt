package io.legado.app.lib.cronet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Cronet so 库下载进度的纯逻辑（T-17）。
 *
 * 判错的两个方向都要防：
 * - 百分比算错 → 用户看到进度条乱跳或卡在某个数
 * - `contentLength` 拿不到（-1）时硬算百分比 → 显示 NaN / 负数
 */
class CronetDownloadProgressTest {

    // ---------- AC-2：进度百分比 ----------

    @Test
    fun `total 可得时按 downloaded 除以 total 给出百分比`() {
        val p = CronetDownloadProgress(downloaded = 45, total = 100)
        assertEquals(45, p.percent)
    }

    @Test
    fun `下载起点`() {
        assertEquals(0, CronetDownloadProgress(downloaded = 0, total = 100).percent)
    }

    @Test
    fun `下载完成`() {
        assertEquals(100, CronetDownloadProgress(downloaded = 100, total = 100).percent)
    }

    @Test
    fun `服务端未给长度时 percent 为 null（走不确定进度）`() {
        assertNull(CronetDownloadProgress(downloaded = 1024, total = -1).percent)
    }

    @Test
    fun `total 为 0 时为 null，不做除法`() {
        assertNull(CronetDownloadProgress(downloaded = 0, total = 0).percent)
    }

    @Test
    fun `下载量超过 total 时钳制到 100，不出现大于 100 的百分比`() {
        assertEquals(100, CronetDownloadProgress(downloaded = 120, total = 100).percent)
    }

    @Test
    fun `负数下载量钳制到 0`() {
        assertEquals(0, CronetDownloadProgress(downloaded = -5, total = 100).percent)
    }

    // ---------- AC-5：启动/开关是否应触发预下载 ----------

    @Test
    fun `开关打开且未安装时应下载`() {
        assertTrue(CronetDownloadPolicy.shouldPreDownload(isCronet = true, installed = false))
    }

    @Test
    fun `开关关闭时即使未安装也不下载`() {
        assertFalse(CronetDownloadPolicy.shouldPreDownload(isCronet = false, installed = false))
    }

    @Test
    fun `已安装时不再下载（无论开关状态）`() {
        assertFalse(CronetDownloadPolicy.shouldPreDownload(isCronet = true, installed = true))
        assertFalse(CronetDownloadPolicy.shouldPreDownload(isCronet = false, installed = true))
    }

    // ---------- 墨水屏进度节流 ----------

    @Test
    fun `首次进度总是刷新`() {
        assertTrue(
            CronetDownloadPolicy.shouldRefreshProgress(
                lastPercent = -1,
                newPercent = 0,
                elapsedMillis = 0
            )
        )
    }

    @Test
    fun `百分比变化不足 5 且未到 2 秒时不刷新（减少墨水屏残影）`() {
        assertFalse(
            CronetDownloadPolicy.shouldRefreshProgress(
                lastPercent = 40,
                newPercent = 42,
                elapsedMillis = 500
            )
        )
    }

    @Test
    fun `百分比变化达到 5 即刷新（即使很快）`() {
        assertTrue(
            CronetDownloadPolicy.shouldRefreshProgress(
                lastPercent = 40,
                newPercent = 45,
                elapsedMillis = 100
            )
        )
    }

    @Test
    fun `累计到 2 秒即使百分比只变 1 也刷新`() {
        assertTrue(
            CronetDownloadPolicy.shouldRefreshProgress(
                lastPercent = 40,
                newPercent = 41,
                elapsedMillis = 2000
            )
        )
    }

    @Test
    fun `到达 100 时立刻刷新，不受节流限制`() {
        assertTrue(
            CronetDownloadPolicy.shouldRefreshProgress(
                lastPercent = 99,
                newPercent = 100,
                elapsedMillis = 10
            )
        )
    }

    @Test
    fun `不确定进度时（lastPercent 为 null）每次都刷新`() {
        assertTrue(
            CronetDownloadPolicy.shouldRefreshProgress(
                lastPercent = null,
                newPercent = null,
                elapsedMillis = 10
            )
        )
    }
}

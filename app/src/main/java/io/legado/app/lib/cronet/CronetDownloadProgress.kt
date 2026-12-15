package io.legado.app.lib.cronet

/**
 * Cronet so 库下载进度（纯数据，便于单测）。
 *
 * @param downloaded 已下载字节数
 * @param total 总字节数；服务端未给时为 -1
 */
data class CronetDownloadProgress(
    val downloaded: Long,
    val total: Long,
) {
    /**
     * 0..100 的百分比；`total` 未知（<= 0）时为 `null`，UI 走不确定进度。
     */
    val percent: Int?
        get() {
            if (total <= 0) return null
            if (downloaded <= 0) return 0
            if (downloaded >= total) return 100
            return (downloaded * 100 / total).toInt()
        }
}

/**
 * 下载进度节流与预下载判定（纯逻辑，便于单测）。
 *
 * 墨水屏上进度条每帧刷新会累积残影，因此只在百分比变化达到阈值、
 * 或距上次刷新足够久时才刷新 UI；到达 100% 时立刻刷新。
 */
object CronetDownloadPolicy {

    /** 百分比变化达到该值才刷新 UI */
    const val REFRESH_PERCENT_STEP = 5

    /** 或距上次刷新达到该时长（毫秒）才刷新*/
    const val REFRESH_INTERVAL_MILLIS = 2000L

    /**
     * 启动时是否应预下载 so 库。
     *
     * 用户 2026-12-15 决策：只在 Cronet 开关打开且尚未安装时才下载，
     * 不再在 `App.onCreate` 无条件下载。
     */
    fun shouldPreDownload(isCronet: Boolean, installed: Boolean): Boolean {
        return isCronet && !installed
    }

    /**
     * 是否应把新进度刷到界面上。
     *
     * @param lastPercent 上次刷新时的百分比；`null` 表示不确定进度
     * @param newPercent 当前百分比；`null` 表示不确定进度
     */
    fun shouldRefreshProgress(
        lastPercent: Int?,
        newPercent: Int?,
        elapsedMillis: Long,
    ): Boolean {
        if (newPercent == null) return true
        if (lastPercent == null) return true
        if (lastPercent < 0) return true
        if (newPercent >= 100) return true
        if (newPercent - lastPercent >= REFRESH_PERCENT_STEP) return true
        return elapsedMillis >= REFRESH_INTERVAL_MILLIS
    }
}

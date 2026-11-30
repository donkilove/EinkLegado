package io.legado.app.help.sync

/**
 * 同步节流：避免「刚同步过又同步一遍」。
 *
 * 现场：配好 WebDAV 后点书架「同步」会卡一会儿。除了首次同步本身要传 38 KB
 * 载荷 + 建 4 个目录，还有一个放大因素——**同一批请求会被重复跑**：
 *
 * 1. `App.onCreate` 跑一次 `downloadAllBookProgress(withUserData = true)`
 * 2. `MainActivity` 切到书架时再跑一次 `downloadAllBookProgress()`
 * 3. 用户点「同步」又跑一次
 *
 * 实测一次冷启动会发出 14 个请求（含 4 次 `GET bookProgress.json` → 404）。
 * 每次请求都要走完整的 PROPFIND 目录探测，在慢速网盘上单次就是几百毫秒。
 *
 * 节流规则：**成功同步后 [cooldownMillis] 内不再重复触发**。
 * 失败不记时间戳——失败可能是临时的，下次进入书架应该立即重试。
 *
 * 抽成纯函数是为了能脱离 Android / 网络单测：判断写错的代价是
 * 「要么每次都同步（卡），要么永远不同步（数据不更新）」，两者都不易察觉。
 */
object SyncThrottle {

    /** 成功同步后的静默窗口 */
    const val cooldownMillis = 60_000L

    /**
     * 现在是否应该发起一次同步。
     *
     * @param lastSuccessAt 上次**成功**同步的时间戳，0 表示从未成功过
     * @param now 当前时间戳
     * @param force 用户主动点击「同步」时为 true，绕过节流
     */
    fun shouldSync(lastSuccessAt: Long, now: Long, force: Boolean = false): Boolean {
        if (force) return true
        // 从未成功过：必须同步（这正是新设备首次同步的路径）
        if (lastSuccessAt <= 0L) return true
        // 时钟被回拨（lastSuccessAt 在未来）时不要卡死，按「可以同步」处理
        val elapsed = now - lastSuccessAt
        if (elapsed < 0L) return true
        return elapsed >= cooldownMillis
    }
}

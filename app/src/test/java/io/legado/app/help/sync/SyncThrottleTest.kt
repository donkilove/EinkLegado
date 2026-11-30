package io.legado.app.help.sync

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SyncThrottle] 的节流判定。
 *
 * 现场：配好 WebDAV 后点书架「同步」会卡一会儿。根因是同步被重复触发
 * （启动一次 + 切到书架一次 + 手动点一次），每次都是一整套 WebDAV 请求。
 *
 * 判错的两个方向都要防：
 * - 太宽松 → 每次进书架都重新同步，用户感觉「卡」
 * - 太严格 → 数据长时间不更新，用户以为同步坏了
 */
class SyncThrottleTest {

    private val now = 1_700_000_000_000L

    @Test
    fun `从未成功同步过时必须同步`() {
        assertTrue(SyncThrottle.shouldSync(lastSuccessAt = 0L, now = now))
    }

    @Test
    fun `刚同步成功后立即再触发应被跳过`() {
        assertFalse(SyncThrottle.shouldSync(lastSuccessAt = now - 1_000L, now = now))
    }

    @Test
    fun `静默窗口边界内应被跳过`() {
        assertFalse(
            SyncThrottle.shouldSync(
                lastSuccessAt = now - SyncThrottle.cooldownMillis + 1,
                now = now
            )
        )
    }

    @Test
    fun `正好到达静默窗口时应允许同步`() {
        assertTrue(
            SyncThrottle.shouldSync(
                lastSuccessAt = now - SyncThrottle.cooldownMillis,
                now = now
            )
        )
    }

    @Test
    fun `超过静默窗口后应允许同步`() {
        assertTrue(
            SyncThrottle.shouldSync(
                lastSuccessAt = now - SyncThrottle.cooldownMillis - 1,
                now = now
            )
        )
    }

    @Test
    fun `用户主动点击必须绕过节流`() {
        // 用户点「同步」时，无论刚同步过多近都必须真的跑一次——
        // 否则按钮看起来没反应，用户会连点。
        assertTrue(
            SyncThrottle.shouldSync(lastSuccessAt = now - 100L, now = now, force = true)
        )
    }

    @Test
    fun `从未来时间戳（时钟回拨）不应卡死`() {
        // 用户手动改时间或跨时区后 lastSuccessAt 可能在未来。
        // 若按 elapsed 为负判成「刚同步过」，同步会一直不执行。
        assertTrue(SyncThrottle.shouldSync(lastSuccessAt = now + 3_600_000L, now = now))
    }

    @Test
    fun `负的时间戳视为从未同步`() {
        assertTrue(SyncThrottle.shouldSync(lastSuccessAt = -1L, now = now))
    }
}

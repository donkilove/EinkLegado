package io.legado.app.help.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SyncOutcome] 的提示判定。
 *
 * 现场：书架点「同步」提示「已是最新」，但书源、分组、阅读记录都没回来。
 *
 * 根因是提示只看 `downloadAllBookProgress` 返回的**书籍进度变化数**，
 * 而 `syncUserData()` 的返回值被丢弃。用户数据同步回来再多，那个数字仍是 0。
 *
 * 所以「有没有变化」必须覆盖所有类目；而且「没完成」与「确实没变化」
 * 必须给出不同提示——把失败说成「已是最新」是最误导人的一种错误。
 */
class SyncOutcomeTest {

    @Test
    fun `只有用户数据变化也算有变化`() {
        val outcome = SyncOutcome(
            progressBooks = 0,
            userDataItems = 5,
            completed = true
        )

        assertTrue("书源/分组同步回来了就必须提示已同步，不能说已是最新", outcome.hasChanges)
        assertEquals(SyncOutcome.MessageKind.Synced, outcome.messageKind())
    }

    @Test
    fun `只有进度变化也算有变化`() {
        val outcome = SyncOutcome(progressBooks = 3, userDataItems = 0, completed = true)

        assertTrue(outcome.hasChanges)
        assertEquals(SyncOutcome.MessageKind.Synced, outcome.messageKind())
    }

    @Test
    fun `两者都无变化且完成才提示已是最新`() {
        val outcome = SyncOutcome(progressBooks = 0, userDataItems = 0, completed = true)

        assertFalse(outcome.hasChanges)
        assertEquals(SyncOutcome.MessageKind.UpToDate, outcome.messageKind())
    }

    @Test
    fun `未完成时绝不提示已是最新`() {
        // 即使两个计数都是 0，未完成也不能说「已是最新」
        val outcome = SyncOutcome(
            progressBooks = 0,
            userDataItems = 0,
            completed = false,
            reason = SyncOutcome.Reason.Failed
        )

        assertEquals(SyncOutcome.MessageKind.Failed, outcome.messageKind())
    }

    @Test
    fun `未配置时提示未配置而不是已是最新`() {
        val outcome = SyncOutcome(completed = false, reason = SyncOutcome.Reason.NotConfigured)
        assertEquals(SyncOutcome.MessageKind.NotConfigured, outcome.messageKind())
    }

    @Test
    fun `网络不可用时提示网络问题`() {
        val outcome = SyncOutcome(completed = false, reason = SyncOutcome.Reason.NetworkUnavailable)
        assertEquals(SyncOutcome.MessageKind.NetworkUnavailable, outcome.messageKind())
    }

    @Test
    fun `开关关闭时提示开关关闭`() {
        val outcome = SyncOutcome(completed = false, reason = SyncOutcome.Reason.Disabled)
        assertEquals(SyncOutcome.MessageKind.Disabled, outcome.messageKind())
    }

    @Test
    fun `被节流跳过时提示稍后再试`() {
        val outcome = SyncOutcome(completed = false, reason = SyncOutcome.Reason.Throttled)
        assertEquals(SyncOutcome.MessageKind.Throttled, outcome.messageKind())
    }

    @Test
    fun `云端读不出来时提示云端问题`() {
        val outcome = SyncOutcome(completed = false, reason = SyncOutcome.Reason.RemoteUnreadable)
        assertEquals(SyncOutcome.MessageKind.RemoteUnreadable, outcome.messageKind())
    }

    @Test
    fun `仅上传本地变更时提示已上传而不是已是最新`() {
        val outcome = SyncOutcome(uploadedItems = 1, completed = true)
        assertFalse(outcome.hasChanges)
        assertTrue(outcome.hasActivity)
        assertEquals(SyncOutcome.MessageKind.Uploaded, outcome.messageKind())
    }

    @Test
    fun `认证失败与限流各自返回明确提示`() {
        assertEquals(
            SyncOutcome.MessageKind.AuthFailed,
            SyncOutcome(completed = false, reason = SyncOutcome.Reason.AuthFailed).messageKind()
        )
        assertEquals(
            SyncOutcome.MessageKind.RateLimited,
            SyncOutcome(completed = false, reason = SyncOutcome.Reason.RateLimited).messageKind()
        )
    }

    @Test
    fun `默认构造视为未完成`() {
        // 默认值必须偏向「未完成」：宁可多提示一次失败，
        // 也不能因为忘记赋值而把一次什么都没做当成「已是最新」
        val outcome = SyncOutcome()

        assertFalse(outcome.completed)
        assertFalse(outcome.hasChanges)
        assertEquals(SyncOutcome.MessageKind.Failed, outcome.messageKind())
    }
}

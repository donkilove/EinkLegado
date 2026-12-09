package io.legado.app.help.sync

import io.legado.app.data.entities.ReadRecord
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 阅读时长基数：打开书时只取**本机**那一行，绝不跨设备求和。
 *
 * 背景（既有缺陷，见 docs/specs/done/readrecord-time-inflation.md）：
 * `ReadRecord` 的主键是 `(deviceId, bookName)`，每台设备只记自己那一行，
 * 展示时用 `sum(readTime) group by bookName` 汇总——这是对的。
 *
 * 但 `ReadBook.resetData()` 曾用 `getReadTime(bookName)`（= 跨设备求和）作本机行基数，
 * 再累加本次阅读并 REPLACE 写回本机行，形成自激放大：
 *
 *   打开书 → 本机行 ← 全设备之和 + 本次阅读
 *   同步   → 膨胀值传对端
 *   对端打开 → ← 两边之和（≈翻倍）……
 *
 * 每轮「打开 + 同步」近似翻倍，真机实测总时长被放大到 1234 天（单本「绍宋」1197 天）。
 *
 * 这里钉住 [ReadRecordMerge.baseTimeOf] 的口径：只认本机那一行。
 * 纯 JVM 测试，无需 Robolectric——该函数不依赖任何 Android 全局状态。
 */
class ReadRecordMergeBaseTimeTest {

    private fun record(device: String, book: String, time: Long, lastRead: Long = 0L) =
        ReadRecord(deviceId = device, bookName = book, readTime = time, lastRead = lastRead)

    // ------------------------------------------------------------ AC-1

    @Test
    fun `基数取本机行而非跨设备求和`() {
        val all = listOf(
            record("本机", "书", 100 * 60_000L),
            record("对端", "书", 50 * 60_000L)
        )

        assertEquals(
            "应取本机自己的 100 分钟，不能是求和后的 150 分钟",
            100 * 60_000L,
            ReadRecordMerge.baseTimeOf(all, "本机", "书")
        )
    }

    @Test
    fun `对端时长更大时也不吸收`() {
        val all = listOf(
            record("本机", "书", 10 * 60_000L),
            record("对端", "书", 999 * 60_000L)
        )

        assertEquals(
            "对端更大也不能被吸收进本机基数，否则会经同步放大",
            10 * 60_000L,
            ReadRecordMerge.baseTimeOf(all, "本机", "书")
        )
    }

    @Test
    fun `多台设备时只取自己那一行`() {
        val all = listOf(
            record("手机", "书", 1_000L),
            record("平板", "书", 2_000L),
            record("墨水屏", "书", 3_000L)
        )

        assertEquals(2_000L, ReadRecordMerge.baseTimeOf(all, "平板", "书"))
    }

    // ------------------------------------------------------------ AC-2

    @Test
    fun `本机无记录时基数为零`() {
        val all = listOf(record("对端", "书", 50 * 60_000L))

        assertEquals(
            "本机没读过这本书，基数应为 0（对端时长靠展示层求和体现）",
            0L,
            ReadRecordMerge.baseTimeOf(all, "本机", "书")
        )
    }

    @Test
    fun `空列表返回零`() {
        assertEquals(0L, ReadRecordMerge.baseTimeOf(emptyList(), "本机", "书"))
        assertEquals(0L, ReadRecordMerge.baseTimeOf(null, "本机", "书"))
    }

    @Test
    fun `不同书互不影响`() {
        val all = listOf(
            record("本机", "书A", 1_000L),
            record("本机", "书B", 2_000L)
        )

        assertEquals(1_000L, ReadRecordMerge.baseTimeOf(all, "本机", "书A"))
        assertEquals(2_000L, ReadRecordMerge.baseTimeOf(all, "本机", "书B"))
    }

    @Test
    fun `deviceId 为空时返回零而不是匹配空串行`() {
        val all = listOf(
            record("", "书", 5_000L),
            record("本机", "书", 1_000L)
        )

        assertEquals(
            "空 deviceId 属异常输入，应返回 0，避免把历史遗留行当本机",
            0L,
            ReadRecordMerge.baseTimeOf(all, "", "书")
        )
    }

    // ------------------------------------------------------------ 反证：放大回路

    @Test
    fun `反复打开不会放大本机行`() {
        val myDevice = "本机"
        var all = listOf(record(myDevice, "书", 100 * 60_000L))
        // 模拟对端同步过来一条更大的记录（旧版本已经膨胀过的值）
        all = all + record("对端", "书", 900 * 60_000L)

        repeat(5) {
            val base = ReadRecordMerge.baseTimeOf(all, myDevice, "书")
            assertEquals("第 $it 次打开后基数仍应是本机自己的 100 分钟", 100 * 60_000L, base)
        }
    }
}

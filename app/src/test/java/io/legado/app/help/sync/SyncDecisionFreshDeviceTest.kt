package io.legado.app.help.sync

import io.legado.app.data.entities.BookGroup
import io.legado.app.data.entities.BookSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * 新设备首次同步的决策测试。
 *
 * 现场：平板新装 debug 版 → 配好 WebDAV → 点书架「同步」→ 卡一会儿，
 * 书源 / 在读的书 / 阅读进度 / 分组**一样都没回来**。
 *
 * 复现后日志给出答案：
 *
 * ```
 * syncUserData 本地书源为空，跳过上传以保护云端书源
 * ```
 *
 * 新设备 `sync_state.json` 不存在，`lastHash == null`，于是落到「两边都改动」分支；
 * 而该分支在「本地书源为空、云端有书源」时**什么都不做**——既不上传也不下载。
 * 保护书源的本意是对的（别拿空列表冲掉云端），但它把**下载方向也一起拦掉了**，
 * 于是这台设备永远同步不到任何东西，而且每次进入书架都重试一遍（这就是「卡一会儿」）。
 *
 * 正确的语义是：**保护只管住上传，不能连下载一起拦住**。
 */
class SyncDecisionFreshDeviceTest {

    private val empty = SyncData()
    private val withSource = SyncData(
        sources = listOf(BookSource(bookSourceUrl = "https://a.com", bookSourceName = "a"))
    )

    // ---------------------------------------------------------------- 新设备

    @Test
    fun `从未同步过的设备面对有数据的云端应以云端为准`() {
        // lastHash == null：本机从未完成过一次同步，没有任何立场声称自己更新。
        // 这正是「新装平板配好 WebDAV」的处境，必须把云端数据拉下来。
        assertEquals(
            SyncDecision.ReplaceLocal,
            SyncDecision.decide("h-local", "h-remote", null, empty, withSource)
        )
    }

    @Test
    fun `从未同步过且本机有用户数据时以本地为准上传`() {
        // 反例保护：不能因为「没同步过」就一律拉取。本机已有书源/书/书签，
        // 说明这是「用了一阵子才配 WebDAV」的老设备，强行拉取会让用户自己的书消失。
        assertEquals(
            SyncDecision.UploadLocalBothChanged,
            SyncDecision.decide("h-local", "h-remote", null, withSource, withSource)
        )
    }

    @Test
    fun `出厂内置分组不算用户内容`() {
        // 全新安装的库里有 7 个内置分组（负数 ID），它们必须有内容判定为 false，
        // 否则每台新设备都会被误判成「老设备」，首次同步就把出厂数据推上云端。
        val factoryOnly = SyncData(
            groups = listOf(BookGroup(groupId = -1L, groupName = "全部"))
        )
        assertFalse(factoryOnly.hasUserContent())
        assertEquals(
            SyncDecision.ReplaceLocal,
            SyncDecision.decide("h-local", "h-remote", null, factoryOnly, withSource)
        )
    }

    @Test
    fun `从未同步过且云端也没有数据时上传本地`() {
        // 云端为空（remote == null）仍走 UploadLocal，这条不能被上面的改动带偏
        assertEquals(
            SyncDecision.UploadLocal,
            SyncDecision.decide("h-local", "", null, withSource, null)
        )
    }

    // ---------------------------------------------------------------- 两边都改动

    @Test
    fun `两边都改动且本地书源为空时应拉取云端而不是什么都不做`() {
        // 曾经的 SkipToProtectSources 在此**什么都不做**，设备永久卡住。
        // 现在改为拉取：不上传（保护云端书源），但要下载，设备才能自愈。
        assertEquals(
            SyncDecision.ReplaceLocal,
            SyncDecision.decide("h1", "h2", "h0", empty, withSource)
        )
    }

    @Test
    fun `两边都改动且本地有书源时仍以本地为准上传`() {
        // 既有行为不能被改坏：这是「本地删了东西要传播出去」的路径
        assertEquals(
            SyncDecision.UploadLocalBothChanged,
            SyncDecision.decide("h1", "h2", "h0", withSource, withSource)
        )
    }

    @Test
    fun `两边都改动且两端书源都为空时仍上传本地`() {
        assertEquals(
            SyncDecision.UploadLocalBothChanged,
            SyncDecision.decide("h1", "h2", "h0", empty, empty)
        )
    }

    @Test
    fun `两边都改动且本地有书源云端为空时上传本地`() {
        assertEquals(
            SyncDecision.UploadLocalBothChanged,
            SyncDecision.decide("h1", "h2", "h0", withSource, empty)
        )
    }

    // ---------------------------------------------------------------- 既有分支不回退

    @Test
    fun `本地未改动时仍以云端为准`() {
        assertEquals(
            SyncDecision.ReplaceLocal,
            SyncDecision.decide("h1", "h2", "h1", withSource, withSource)
        )
    }

    @Test
    fun `云端未改动时仍上传本地`() {
        assertEquals(
            SyncDecision.UploadLocalLocalWins,
            SyncDecision.decide("h1", "h2", "h2", withSource, withSource)
        )
    }

    @Test
    fun `旧版指纹仍走双改分支`() {
        // 旧版指纹是「同步过、但格式变了」，不是新设备，不能当成首次同步去拉取
        assertEquals(
            SyncDecision.UploadLocalBothChanged,
            SyncDecision.decide("v2:abc", "v2:def", "123456789", withSource, withSource)
        )
    }

    // ---------------------------------------------------------------- 云端读不出来

    @Test
    fun `云端载荷读不出来时放弃本次同步`() {
        // 关键：不能退化成 UploadLocal。否则一次网络抖动就能用本地覆盖云端，
        // 把别的设备刚写进去的数据抹掉。
        assertEquals(
            SyncDecision.SkipUnreadableRemote,
            SyncDecision.decide("h1", "", "h0", withSource, null, remoteUnreadable = true)
        )
    }

    @Test
    fun `云端读不出来这种判定优先于云端无数据`() {
        // 读失败时 remote 也是 null，若不先判 unreadable 就会误判成「云端空 → 上传」
        assertEquals(
            SyncDecision.SkipUnreadableRemote,
            SyncDecision.decide("h1", "", null, withSource, null, remoteUnreadable = true)
        )
    }

    @Test
    fun `云端确实没有数据时仍上传本地`() {
        // ObjectNotFoundException 的情况：文件真的不存在，remoteUnreadable 保持 false
        assertEquals(
            SyncDecision.UploadLocal,
            SyncDecision.decide("h1", "", "h0", withSource, null, remoteUnreadable = false)
        )
    }

    @Test
    fun `云端读不出来时新设备也不上传`() {
        // 新设备的本地数据是空载荷，上传上去会把云端覆盖成空
        assertEquals(
            SyncDecision.SkipUnreadableRemote,
            SyncDecision.decide("h1", "", null, empty, null, remoteUnreadable = true)
        )
    }
}

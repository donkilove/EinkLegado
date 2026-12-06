package io.legado.app.help.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 应用设置同步白名单的完备性与安全性校验。
 *
 * 这类测试的价值在于**防止白名单被改坏**：它把「哪些键该同步」这件事从注释
 * 变成可执行断言。任何一次误删、误加、拼错键值都会在这里失败。
 *
 * 注意：白名单里写的是 **SharedPreferences 真实存储值**，不是 `PreferKey` 的常量名。
 * 二者多处不一致（如常量 `clickActionTL` 的存储值是 `clickActionTopLeft`），
 * 用常量名做读写会静默失效——这正是本测试要钉住的第一个坑。
 */
class SyncPrefKeysTest {

    // ------------------------------------------------------------------
    // AC-1：白名单恰好 61 个储能键值，无重复、无遗漏
    // ------------------------------------------------------------------

    @Test
    fun `白名单共 61 个键且无重复`() {
        assertEquals("白名单数量与规格不符", 61, SyncPrefKeys.SYNCED.size)
        assertEquals(
            "白名单存在重复键",
            SyncPrefKeys.SYNCED.size,
            SyncPrefKeys.SYNCED.distinct().size
        )
    }

    @Test
    fun `白名单四组数量与规格一致`() {
        assertEquals("A1 排版与阅读", 16, SyncPrefKeys.READ_TYPOGRAPHY.size)
        assertEquals("A2 翻页与手势", 18, SyncPrefKeys.PAGING_GESTURE.size)
        assertEquals("A3 界面与默认行为", 20, SyncPrefKeys.UI_BEHAVIOR.size)
        assertEquals("A4 书源与替换策略", 7, SyncPrefKeys.SOURCE_STRATEGY.size)

        assertEquals(
            "四组之和应等于白名单总数",
            SyncPrefKeys.SYNCED.size,
            SyncPrefKeys.READ_TYPOGRAPHY.size + SyncPrefKeys.PAGING_GESTURE.size +
                SyncPrefKeys.UI_BEHAVIOR.size + SyncPrefKeys.SOURCE_STRATEGY.size
        )
    }

    // ------------------------------------------------------------------
    // AC-1b：真实存储键值，不是常量名
    // ------------------------------------------------------------------

    @Test
    fun `白名单使用真实存储键值而非常量名`() {
        // 这些常量的名字与存储值不一致，用常量名会同步一个不存在的键
        assertTrue("点击区域应存 clickActionTopLeft", "clickActionTopLeft" in SyncPrefKeys.SYNCED)
        assertTrue("点击区域应存 clickActionMiddleCenter", "clickActionMiddleCenter" in SyncPrefKeys.SYNCED)
        assertTrue("点击区域应存 clickActionBottomRight", "clickActionBottomRight" in SyncPrefKeys.SYNCED)

        assertFalse("不得使用常量名 clickActionTL", "clickActionTL" in SyncPrefKeys.SYNCED)
        assertFalse("不得使用常量名 clickActionMC", "clickActionMC" in SyncPrefKeys.SYNCED)

        assertTrue("屏幕超时应存 keep_light", "keep_light" in SyncPrefKeys.SYNCED)
        assertFalse("不得使用常量名 keepLight", "keepLight" in SyncPrefKeys.SYNCED)

        assertTrue("自动更新应存 auto_refresh", "auto_refresh" in SyncPrefKeys.SYNCED)
        assertFalse("不得使用常量名 autoRefresh", "autoRefresh" in SyncPrefKeys.SYNCED)

        assertTrue("双栏应存 doubleHorizontalPage", "doubleHorizontalPage" in SyncPrefKeys.SYNCED)
        assertFalse("不得使用常量名 doublePageHorizontal", "doublePageHorizontal" in SyncPrefKeys.SYNCED)

        assertTrue("文本选择应存 selectText", "selectText" in SyncPrefKeys.SYNCED)
        assertFalse("不得使用常量名 textSelectAble", "textSelectAble" in SyncPrefKeys.SYNCED)
    }

    // ------------------------------------------------------------------
    // AC-2：与敏感键无交集
    // ------------------------------------------------------------------

    @Test
    fun `白名单与敏感键零交集`() {
        val sensitive = SyncPrefKeys.EXCLUDED_SENSITIVE
        val overlap = SyncPrefKeys.SYNCED.intersect(sensitive)
        assertTrue("白名单不得包含敏感键，实际重叠：$overlap", overlap.isEmpty())

        assertTrue("WebDAV 地址必须排除", "web_dav_url" in sensitive)
        assertTrue("WebDAV 账号必须排除", "web_dav_account" in sensitive)
        assertTrue("WebDAV 密码必须排除", "web_dav_password" in sensitive)
    }

    @Test
    fun `白名单不包含 TTS 配置`() {
        val ttsKeys = listOf(
            "appTtsEngine", "ttsFollowSys", "ttsSpeechRate", "ttsTimer",
            "readAloudByPage", "ignoreAudioFocus", "readAloudByMediaButton",
            "pauseReadAloudWhilePhoneCalls", "streamReadAloudAudio"
        )
        for (k in ttsKeys) {
            assertFalse("TTS 相关键不得同步：$k", k in SyncPrefKeys.SYNCED)
        }
    }

    @Test
    fun `白名单不包含同步开关本身`() {
        // 元配置：若同步，A 端关闭会把 B 端一起关掉
        val metaKeys = listOf(
            "syncBookProgress", "syncBookProgressPlus", "syncReadRecord",
            "autoUploadLocalBook", "autoDownloadWebDavBook"
        )
        for (k in metaKeys) {
            assertFalse("同步开关本身不得被同步：$k", k in SyncPrefKeys.SYNCED)
        }
    }

    @Test
    fun `白名单不包含本机路径与设备专属项`() {
        val deviceKeys = listOf(
            "defaultBookTreeUri", "backupUri", "fontFolder",
            "welcomeImagePath", "welcomeImagePathDark",
            "defaultCover", "defaultCoverDark",
            "bitmapCacheSize", "imageRetainNum", "threadCount",
            "Cronet", "userAgent", "customHosts",
            "appTtsEngine"
        )
        for (k in deviceKeys) {
            assertFalse("设备专属键不得同步：$k", k in SyncPrefKeys.SYNCED)
        }
    }

    // ------------------------------------------------------------------
    // 类型映射：应用时需按类型转换，否则写回会抛 ClassCastException
    // ------------------------------------------------------------------

    @Test
    fun `keep_light 被识别为字符串类型`() {
        assertEquals(
            "keep_light 存的是秒数字符串（ReadBookActivity:1752 用 getPrefString().toInt()）",
            SyncPrefKeys.Type.STRING,
            SyncPrefKeys.typeOf("keep_light")
        )
    }

    @Test
    fun `刻度类键被识别为整型`() {
        assertEquals(SyncPrefKeys.Type.INT, SyncPrefKeys.typeOf("fontScale"))
        assertEquals(SyncPrefKeys.Type.INT, SyncPrefKeys.typeOf("clickActionTopLeft"))
        assertEquals(SyncPrefKeys.Type.INT, SyncPrefKeys.typeOf("pageTouchSlop"))
    }

    @Test
    fun `开关类键被识别为布尔型`() {
        assertEquals(SyncPrefKeys.Type.BOOLEAN, SyncPrefKeys.typeOf("showRss"))
        assertEquals(SyncPrefKeys.Type.BOOLEAN, SyncPrefKeys.typeOf("onlyUpdateRead"))
        assertEquals(SyncPrefKeys.Type.BOOLEAN, SyncPrefKeys.typeOf("hideStatusBar"))
    }

    @Test
    fun `未知键的类型查询返回 null 而非抛异常`() {
        assertEquals(null, SyncPrefKeys.typeOf("not_a_real_key_xyz"))
    }
}

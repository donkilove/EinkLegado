package io.legado.app.help.sync

import android.content.Context
import androidx.core.content.edit
import io.legado.app.testing.TestApplication
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import splitties.init.injectAsAppCtx

/**
 * 应用设置导出 / 应用的往返与安全性测试。
 *
 * 用真实 SharedPreferences（Robolectric），验证四件事：
 * 1. 导出只含白名单键，绝不含敏感键；
 * 2. 导出值能原样写回，类型不丢；
 * 3. 应用时只写白名单键，非白名单键一个都不动；
 * 4. 本机有值而远端没有的键，保持本机值不被清空。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = TestApplication::class)
class PrefSyncTest {

    private lateinit var ctx: Context

    @Before
    fun setUp() {
        ctx = RuntimeEnvironment.getApplication().also { it.injectAsAppCtx() }
        // 每个用例从干净的偏好开始
        prefs().edit { clear() }
    }

    @After
    fun tearDown() {
        prefs().edit { clear() }
    }

    /** 直接拿 defaultSharedPreferences，与生产环境一致 */
    private fun prefs() = androidx.preference.PreferenceManager.getDefaultSharedPreferences(ctx)

    // ------------------------------------------------------------------
    // AC-4：导出 → 应用往返一致，类型不丢
    // ------------------------------------------------------------------

    @Test
    fun `导出应用往返后白名单键值一致且类型不变`() {
        prefs().edit {
            putBoolean("showRss", true)
            putBoolean("onlyUpdateRead", false)
            putInt("fontScale", 15)
            putInt("clickActionTopLeft", 2)
            putString("keep_light", "30")
            putString("language", "zh")
            putInt("pageTouchSlop", 40)
        }

        val exported = PrefSync.export(prefs())
        assertTrue("导出结果应包含 showRss", "showRss" in exported)
        assertEquals("true", exported["showRss"])
        assertEquals("15", exported["fontScale"])
        assertEquals("30", exported["keep_light"])

        // 清空后应用回来
        prefs().edit { clear() }
        val written = PrefSync.apply(prefs(), exported)

        assertEquals("应写入 7 个键", 7, written)
        assertTrue("showRss 类型应为 Boolean", prefs().getBoolean("showRss", false))
        assertFalse("onlyUpdateRead 类型应为 Boolean", prefs().getBoolean("onlyUpdateRead", true))
        assertEquals("fontScale 类型应为 Int", 15, prefs().getInt("fontScale", 0))
        assertEquals("clickActionTopLeft 类型应为 Int", 2, prefs().getInt("clickActionTopLeft", 0))
        assertEquals(
            "keep_light 类型应为 String",
            "30",
            prefs().getString("keep_light", null)
        )
        assertEquals("language 类型应为 String", "zh", prefs().getString("language", null))
    }

    // ------------------------------------------------------------------
    // AC-5 / AC-7：只写白名单键，非白名单键一律不动
    // ------------------------------------------------------------------

    @Test
    fun `导出结果不含非白名单键`() {
        prefs().edit {
            putBoolean("showRss", true)                    // 白名单
            putString("web_dav_password", "secret")        // 敏感，必须排除
            putBoolean("recordHeapDump", true)             // 调试，排除
            putString("defaultBookTreeUri", "content://x") // 本机路径，排除
            putBoolean("syncBookProgress", false)          // 元配置，排除
            putString("appTtsEngine", "com.x.tts")         // TTS，排除
        }

        val exported = PrefSync.export(prefs())

        assertTrue("应含白名单键", "showRss" in exported)
        assertFalse("不得导出密码", "web_dav_password" in exported)
        assertFalse("不得导出调试项", "recordHeapDump" in exported)
        assertFalse("不得导出本机路径", "defaultBookTreeUri" in exported)
        assertFalse("不得导出同步开关", "syncBookProgress" in exported)
        assertFalse("不得导出 TTS 引擎", "appTtsEngine" in exported)
    }

    @Test
    fun `应用时非白名单键保持本机原值`() {
        prefs().edit {
            putString("web_dav_password", "local-secret")
            putBoolean("recordHeapDump", true)
            putString("defaultBookTreeUri", "content://local")
        }

        // 远端载荷里塞入恶意 / 意外的非白名单键，必须被忽略
        val remote = mapOf(
            "showRss" to "true",
            "web_dav_password" to "remote-secret",
            "recordHeapDump" to "false",
            "defaultBookTreeUri" to "content://remote"
        )

        PrefSync.apply(prefs(), remote)

        assertEquals(
            "密码不得被远端覆盖",
            "local-secret",
            prefs().getString("web_dav_password", null)
        )
        assertTrue("调试项不得被远端覆盖", prefs().getBoolean("recordHeapDump", false))
        assertEquals(
            "本机路径不得被远端覆盖",
            "content://local",
            prefs().getString("defaultBookTreeUri", null)
        )
        assertTrue("白名单键应被写入", prefs().getBoolean("showRss", false))
    }

    // ------------------------------------------------------------------
    // AC-5：本机有值而远端缺失的键，保持本机值
    // ------------------------------------------------------------------

    @Test
    fun `远端缺少的键保持本机值不被清空`() {
        prefs().edit {
            putInt("fontScale", 12)      // 本机有，远端没有
            putBoolean("showRss", false) // 两端都有
        }

        val remote = mapOf("showRss" to "true")
        PrefSync.apply(prefs(), remote)

        assertEquals("fontScale 应保留本机值", 12, prefs().getInt("fontScale", 0))
        assertTrue("showRss 应被远端覆盖", prefs().getBoolean("showRss", false))
    }

    @Test
    fun `无变更时不写盘返回 0`() {
        prefs().edit { putBoolean("showRss", true) }
        val exported = PrefSync.export(prefs())

        // 同样的值再应用一次，不应产生写入
        val written = PrefSync.apply(prefs(), exported)

        assertEquals("幂等：无变更应返回 0", 0, written)
    }

    // ------------------------------------------------------------------
    // 健壮性：脏数据不拖垮整个应用过程
    // ------------------------------------------------------------------

    @Test
    fun `无法转换的脏值被跳过而不抛异常`() {
        prefs().edit { putInt("fontScale", 12) }

        val remote = mapOf(
            "fontScale" to "not-a-number",  // 脏值
            "showRss" to "true"             // 正常值
        )

        // 不应抛异常
        PrefSync.apply(prefs(), remote)

        assertEquals("脏值应被跳过，保留本机值", 12, prefs().getInt("fontScale", 0))
        assertTrue("同一批的合法值仍应写入", prefs().getBoolean("showRss", false))
    }

    @Test
    fun `空载荷不产生任何写入`() {
        prefs().edit { putInt("fontScale", 12) }
        assertEquals(0, PrefSync.apply(prefs(), emptyMap()))
        assertEquals(12, prefs().getInt("fontScale", 0))
    }
}

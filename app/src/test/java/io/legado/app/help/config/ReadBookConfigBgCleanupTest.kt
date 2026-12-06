package io.legado.app.help.config

import io.legado.app.testing.TestApplication
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonArray
import io.legado.app.utils.fromJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import splitties.init.injectAsAppCtx

/**
 * 阅读背景图残留字段清洗的回归测试。
 *
 * 墨水屏版固定两套纯色主题（日间白底黑字 / 夜间黑底白字），图片背景的入口与渲染
 * 路径已全部移除，但 `ReadBookConfig.Config` 仍保留「0 颜色 / 1 assets / 2 其它图片」
 * 三态字段以兼容旧配置文件。本测试钉住：
 *
 * - **AC-2b**：导入带图片背景的配置包时字段被清洗，且不残留图片路径；
 * - **AC-2c / AC-5**：旧 `readConfig.json` 读入 → 清洗 → 回写 → 再读，字段落定且排版不丢；
 * - 清洗**不误伤**仍参与渲染的 `bgStrEInk`（回落值）与 `bgAlpha`（透明度）。
 *
 * 注意 `ReadBookConfig` 是 `object`，`<clinit>` 会经 `appCtx` 读偏好并加载 assets
 * 默认配置，因此必须 `injectAsAppCtx()`；这也是仓库既有做法（见 `EinkTypographyTest`）。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = TestApplication::class)
class ReadBookConfigBgCleanupTest {

    private fun app() = RuntimeEnvironment.getApplication().also { it.injectAsAppCtx() }

    private fun parseOne(json: String): ReadBookConfig.Config =
        GSON.fromJsonObject<ReadBookConfig.Config>(json).getOrThrow()

    // ------------------------------------------------------------------
    // AC-2b / AC-5：清洗把图片相关字段归零，但保留仍参与渲染的字段
    // ------------------------------------------------------------------

    @Test
    fun `清洗把图片背景字段归零且保留回落值与透明度`() {
        app()
        val legacy = parseOne(
            """
            {
              "name": "旧配置",
              "bgStr": "/storage/emulated/0/Android/data/io.legado.app/files/bg/paper.jpg",
              "bgStrNight": "/storage/emulated/0/Android/data/io.legado.app/files/bg/night.jpg",
              "bgStrEInk": "#FFFFFF",
              "bgAlpha": 80,
              "bgType": 2,
              "bgTypeNight": 2,
              "bgTypeEInk": 2,
              "textSize": 22,
              "letterSpacing": 0.15
            }
            """.trimIndent()
        )

        // 前置条件：旧配置确实是「图片背景」
        assertEquals("前置条件 bgType", 2, legacy.bgType)
        assertEquals("前置条件 bgTypeNight", 2, legacy.bgTypeNight)
        assertEquals("前置条件 bgTypeEInk", 2, legacy.bgTypeEInk)

        val cleaned = ReadConfigBgSanitizer.sanitizeBgFields(legacy)

        assertEquals("bgStr 应被清空", "", cleaned.bgStr)
        assertEquals("bgStrNight 应被清空", "", cleaned.bgStrNight)
        assertEquals("bgType 应归 0", 0, cleaned.bgType)
        assertEquals("bgTypeNight 应归 0", 0, cleaned.bgTypeNight)
        assertEquals("bgTypeEInk 应归 0", 0, cleaned.bgTypeEInk)

        // 必须保留：这两个仍参与实际渲染
        assertEquals("bgStrEInk 是回落值，不可清", "#FFFFFF", cleaned.bgStrEInk)
        assertEquals("bgAlpha 参与渲染，不可清", 80, cleaned.bgAlpha)

        // 与背景图无关的排版字段不受影响
        assertEquals("textSize 不应被改动", 22, cleaned.textSize)
        assertEquals("letterSpacing 不应被改动", 0.15f, cleaned.letterSpacing, 0.0001f)
    }

    @Test
    fun `清洗是幂等的`() {
        app()
        val config = parseOne("""{"bgStr":"/x/y.jpg","bgStrNight":"/x/z.jpg","bgType":2,"bgStrEInk":"#FFFFFF"}""")

        val once = ReadConfigBgSanitizer.sanitizeBgFields(config)
        val twice = ReadConfigBgSanitizer.sanitizeBgFields(once)

        assertEquals(once.bgStr, twice.bgStr)
        assertEquals(once.bgStrNight, twice.bgStrNight)
        assertEquals(once.bgType, twice.bgType)
        assertEquals(once.bgStrEInk, twice.bgStrEInk)
    }

    @Test
    fun `已清洗的配置被识别为干净`() {
        app()
        val dirty = parseOne("""{"bgStr":"/x/y.jpg","bgType":2}""")
        assertFalse("带图片路径的配置不应判为干净", ReadConfigBgSanitizer.isBgClean(dirty))

        val clean = ReadConfigBgSanitizer.sanitizeBgFields(dirty)
        assertTrue("清洗后应判为干净", ReadConfigBgSanitizer.isBgClean(clean))
    }

    // ------------------------------------------------------------------
    // AC-2c：旧配置数组清洗后回写再读，字段已落定
    // ------------------------------------------------------------------

    @Test
    fun `旧配置数组清洗后回写再读字段已落定且排版字段不丢`() {
        app()
        val legacyJson = """
            [
              {
                "name": "旧配置",
                "bgStr": "/storage/paper.jpg",
                "bgStrNight": "/storage/night.jpg",
                "bgStrEInk": "#FFFFFF",
                "bgType": 2,
                "bgTypeNight": 2,
                "bgTypeEInk": 2,
                "textSize": 22
              }
            ]
        """.trimIndent()

        val parsed = GSON.fromJsonArray<ReadBookConfig.Config>(legacyJson).getOrThrow()
        assertEquals("前置条件：旧配置带图片类型", 2, parsed.first().bgType)

        val cleanedList = parsed.map { ReadConfigBgSanitizer.sanitizeBgFields(it) }
        val reread = GSON.fromJsonArray<ReadBookConfig.Config>(
            GSON.toJson(cleanedList)
        ).getOrThrow().first()

        assertEquals("回写后 bgType 应为 0", 0, reread.bgType)
        assertEquals("回写后 bgTypeNight 应为 0", 0, reread.bgTypeNight)
        assertEquals("回写后 bgStr 应为空串", "", reread.bgStr)
        assertEquals("回写后 textSize 不应丢失", 22, reread.textSize)
        assertEquals("回写后 bgStrEInk 应保留", "#FFFFFF", reread.bgStrEInk)
    }

    // ------------------------------------------------------------------
    // AC-5：旧配置里的图片路径不再残留
    // ------------------------------------------------------------------

    @Test
    fun `清洗后不留任何图片路径残留`() {
        app()
        val config = parseOne(
            """{"bgStr":"/storage/paper.jpg","bgStrNight":"/storage/night.png","bgType":2,"bgTypeNight":2}"""
        )

        val cleaned = ReadConfigBgSanitizer.sanitizeBgFields(config)

        assertFalse("bgStr 不应残留 .jpg", cleaned.bgStr.contains(".jpg"))
        assertFalse("bgStrNight 不应残留 .png", cleaned.bgStrNight.contains(".png"))
        assertFalse("bgStr 不应残留分隔符", cleaned.bgStr.contains("/"))
        assertFalse("bgStrNight 不应残留分隔符", cleaned.bgStrNight.contains("/"))
    }
}

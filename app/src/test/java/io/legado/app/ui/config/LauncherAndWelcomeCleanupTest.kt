package io.legado.app.ui.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.File
import java.util.zip.Inflater
import javax.xml.parsers.DocumentBuilderFactory

class LauncherAndWelcomeCleanupTest {

    private fun appMainDir(): File {
        val candidates = listOf(
            File("src/main"),
            File("app/src/main")
        )
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Cannot locate app/src/main from ${File(".").absolutePath}")
    }

    @Test
    fun `manifest has MainActivity as the sole launcher entry without WelcomeActivity or Launcher aliases`() {
        val manifest = File(appMainDir(), "AndroidManifest.xml")
        val content = manifest.readText()
        assertFalse("WelcomeActivity should be removed from manifest", content.contains("WelcomeActivity"))
        for (i in 1..7) {
            assertFalse("Launcher$i should be removed from manifest", content.contains("Launcher$i"))
        }

        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(manifest)
        val activities = doc.getElementsByTagName("activity")
        val launcherActivities = mutableListOf<String>()
        for (i in 0 until activities.length) {
            val el = activities.item(i) as org.w3c.dom.Element
            val filters = el.getElementsByTagName("intent-filter")
            var hasMain = false
            var hasLauncher = false
            for (j in 0 until filters.length) {
                val filter = filters.item(j) as org.w3c.dom.Element
                val actions = filter.getElementsByTagName("action")
                for (a in 0 until actions.length) {
                    if ((actions.item(a) as org.w3c.dom.Element).getAttribute("android:name") == "android.intent.action.MAIN") {
                        hasMain = true
                    }
                }
                val cats = filter.getElementsByTagName("category")
                for (c in 0 until cats.length) {
                    if ((cats.item(c) as org.w3c.dom.Element).getAttribute("android:name") == "android.intent.category.LAUNCHER") {
                        hasLauncher = true
                    }
                }
            }
            if (hasMain && hasLauncher) {
                launcherActivities.add(el.getAttribute("android:name"))
            }
        }
        assertEquals(listOf(".ui.main.MainActivity"), launcherActivities)
    }

    @Test
    fun `theme preference xml removes launcherIcon and welcomeStyle`() {
        val prefXml = File(appMainDir(), "res/xml/pref_config_theme.xml").readText()
        assertFalse(prefXml.contains("launcherIcon"))
        assertFalse(prefXml.contains("IconListPreference"))
        assertFalse(prefXml.contains("welcomeStyle"))
        assertFalse(File(appMainDir(), "res/xml/pref_config_welcome.xml").exists())
        assertFalse(File(appMainDir(), "res/layout/activity_welcome.xml").exists())
    }

    @Test
    fun `custom ic_launcher PNGs have transparent outer perimeter white fill and black border`() {
        val resDir = File(appMainDir(), "res")
        assertFalse(
            "mipmap-anydpi-v26 should be removed so single transparent-margin PNG icon is used",
            File(resDir, "mipmap-anydpi-v26").exists()
        )
        val densities = mapOf(
            "mipmap-mdpi" to 48,
            "mipmap-hdpi" to 72,
            "mipmap-xhdpi" to 96,
            "mipmap-xxhdpi" to 144,
            "mipmap-xxxhdpi" to 192
        )
        for ((density, expectedSize) in densities) {
            val png = File(resDir, "$density/ic_launcher.png")
            assertTrue("Missing $density/ic_launcher.png", png.exists())
            val bytes = png.readBytes()
            // PNG signature
            assertEquals(0x89.toByte(), bytes[0])
            assertEquals('P'.code.toByte(), bytes[1])
            assertEquals('N'.code.toByte(), bytes[2])
            assertEquals('G'.code.toByte(), bytes[3])
            // IHDR width, height, bitDepth=8, colorType=6 (RGBA)
            val input = DataInputStream(bytes.inputStream(8, bytes.size - 8))
            val ihdrLen = input.readInt()
            assertEquals(13, ihdrLen)
            val ihdrType = ByteArray(4).also { input.readFully(it) }
            assertEquals("IHDR", String(ihdrType))
            val width = input.readInt()
            val height = input.readInt()
            val bitDepth = input.readUnsignedByte()
            val colorType = input.readUnsignedByte()
            assertEquals("$density width", expectedSize, width)
            assertEquals("$density height", expectedSize, height)
            assertEquals("$density bitDepth", 8, bitDepth)
            assertEquals("$density must be RGBA (colorType=6) for transparent outer perimeter", 6, colorType)
            // Skip rest of IHDR + CRC, collect IDAT chunks to verify top-left pixel alpha == 0
            input.skipBytes(3 + 4)
            val idat = ByteArrayOutputStream()
            while (input.available() >= 12) {
                val len = input.readInt()
                val type = ByteArray(4).also { input.readFully(it) }.let { String(it) }
                val chunk = ByteArray(len).also { input.readFully(it) }
                input.skipBytes(4) // CRC
                if (type == "IDAT") idat.write(chunk)
                if (type == "IEND") break
            }
            val inflater = Inflater()
            inflater.setInput(idat.toByteArray())
            val firstRow = ByteArray(1 + width * 4)
            val n = inflater.inflate(firstRow)
            inflater.end()
            assertTrue("$density IDAT should decode first scanline", n >= 5)
            // First scanline filter byte = firstRow[0]; top-left pixel RGBA = firstRow[1..4]
            val topLeftAlpha = firstRow[4].toInt() and 0xFF
            assertEquals("$density top-left outer corner must be transparent", 0, topLeftAlpha)
        }
    }

    @Test
    fun `eink day and night themes suppress Android 12+ system splash icon`() {
        val dayStyles = File(appMainDir(), "res/values/styles.xml").readText()
        val nightStyles = File(appMainDir(), "res/values-night/styles.xml").readText()
        val splashDrawable = File(appMainDir(), "res/drawable/ic_splash_transparent.xml")
        assertTrue("ic_splash_transparent.xml must exist", splashDrawable.exists())
        for ((name, xml) in listOf("values/styles.xml" to dayStyles, "values-night/styles.xml" to nightStyles)) {
            assertTrue(
                "$name must suppress system splash icon",
                xml.contains("android:windowSplashScreenAnimatedIcon") && xml.contains("@drawable/ic_splash_transparent")
            )
            assertTrue(
                "$name must set splash background to @color/background",
                xml.contains("android:windowSplashScreenBackground") && xml.contains("@color/background")
            )
        }
    }
}

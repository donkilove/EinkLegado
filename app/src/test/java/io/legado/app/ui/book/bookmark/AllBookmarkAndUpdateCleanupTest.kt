package io.legado.app.ui.book.bookmark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AllBookmarkAndUpdateCleanupTest {

    private fun appMainDir(): File {
        val candidates = listOf(File("src/main"), File("app/src/main"))
        return candidates.firstOrNull { it.isDirectory }
            ?: error("Cannot locate app/src/main from ${File(".").absolutePath}")
    }

    @Test
    fun `other config removes updateToVariant autoUpdateVariant and showMangaUi`() {
        val xml = File(appMainDir(), "res/xml/pref_config_other.xml").readText()
        assertFalse(xml.contains("updateToVariant"))
        assertFalse(xml.contains("autoUpdateVariant"))
        assertFalse(xml.contains("showMangaUi"))
    }

    @Test
    fun `AppUpdateGitHub points to donkilove EinkLegado latest release`() {
        val src = File(appMainDir(), "java/io/legado/app/help/update/AppUpdateGitHub.kt").readText()
        assertTrue(src.contains("https://api.github.com/repos/donkilove/EinkLegado/releases/latest"))
        assertFalse(src.contains("luoyacheng/legado-E"))
    }

    @Test
    fun `all bookmark page removes Canvas BookmarkDecoration and renders book title with edit and delete actions`() {
        assertFalse(
            "BookmarkDecoration.kt should be removed",
            File(appMainDir(), "java/io/legado/app/ui/book/bookmark/BookmarkDecoration.kt").exists()
        )
        val itemXml = File(appMainDir(), "res/layout/item_all_bookmark.xml").readText()
        assertTrue(itemXml.contains("tv_book_title"))
        assertTrue(itemXml.contains("tv_chapter_name"))
        assertTrue(itemXml.contains("tv_book_text"))
        assertTrue(itemXml.contains("tv_content"))
        assertTrue(itemXml.contains("btn_edit"))
        assertTrue(itemXml.contains("btn_delete"))
    }

    @Test
    fun `formatBookTitle handles book name and author combinations`() {
        assertEquals("绍宋 · 榴弹怕水", BookmarkAdapter.formatBookTitle("绍宋", "榴弹怕水"))
        assertEquals("绍宋", BookmarkAdapter.formatBookTitle("绍宋", "  "))
        assertEquals("榴弹怕水", BookmarkAdapter.formatBookTitle("", "榴弹怕水"))
    }
}

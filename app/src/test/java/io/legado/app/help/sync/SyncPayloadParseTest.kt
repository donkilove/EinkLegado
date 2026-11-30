package io.legado.app.help.sync

import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.io.File

/**
 * 用**真实的云端载荷文件**回归解析。
 *
 * 现场：书架点「同步」提示成功，日志写「云端为准：分组 0 书源 0」，
 * 但云端 syncData.json 里明明有 1 个书源、1 个用户分组、1 条阅读记录。
 *
 * 如果解析本身没问题，说明问题在「解析后如何使用」；如果解析丢了，
 * 说明字段映射/类型不匹配。这个用例把载荷内容钉死，避免以后再靠猜。
 */
class SyncPayloadParseTest {

    private val realPayload = """
        {
          "version": 3,
          "bookTrash": [],
          "bookmarks": [],
          "books": [],
          "dictRules": [],
          "groups": [
            {"bookSort": -1, "enableRefresh": true, "groupId": -1, "groupName": "全部",
             "onlyUpdateRead": false, "order": -10, "show": true},
            {"bookSort": -1, "enableRefresh": true, "groupId": 1, "groupName": "phoneGroup",
             "onlyUpdateRead": false, "order": 0, "show": true}
          ],
          "httpTTS": [],
          "keyboardAssists": [],
          "readRecords": [
            {"deviceId": "phone-device-id", "bookName": "bookA",
             "readTime": 600000, "lastRead": 1700000000000}
          ],
          "replaceRules": [],
          "rssSources": [],
          "rssStars": [],
          "searchKeywords": [],
          "servers": [],
          "sources": [
            {"bookSourceUrl": "https://phone.example.com", "bookSourceName": "phone-source",
             "bookSourceGroup": "t", "bookSourceType": 0, "customOrder": 0,
             "enabled": true, "enabledExplore": true, "lastUpdateTime": 1700000000000,
             "respondTime": 100, "weight": 0, "eventListener": false, "customButton": false}
          ],
          "txtTocRules": []
        }
    """.trimIndent()

    @Test
    fun `真实载荷能解析出书源`() {
        val data = GSON.fromJsonObject<SyncData>(realPayload).getOrThrow()

        assertEquals(1, data.sources.size)
        assertEquals("https://phone.example.com", data.sources[0].bookSourceUrl)
        assertEquals("phone-source", data.sources[0].bookSourceName)
    }

    @Test
    fun `真实载荷能解析出分组`() {
        val data = GSON.fromJsonObject<SyncData>(realPayload).getOrThrow()

        assertEquals(2, data.groups.size)
        assertEquals(1, data.groups.count { it.groupId > 0 })
    }

    @Test
    fun `真实载荷能解析出阅读记录`() {
        val data = GSON.fromJsonObject<SyncData>(realPayload).getOrThrow()

        assertEquals(1, data.readRecords?.size)
        assertEquals("phone-device-id", data.readRecords!![0].deviceId)
        assertEquals(600000L, data.readRecords!![0].readTime)
    }

    @Test
    fun `空白字段解析为 null 而不是空列表`() {
        // v3 载荷里没有的键必须保持 null，否则会被当成「云端确认没有」
        val minimal = """{"version":3,"groups":[],"bookmarks":[],"sources":[]}"""
        val data = GSON.fromJsonObject<SyncData>(minimal).getOrThrow()

        assertEquals(null, data.rssSources)
        assertEquals(null, data.books)
    }

    @Test
    fun `本机导出再解析后字段不丢`() {
        // 往返：export 的形状必须能被自己解析回来
        val original = SyncData(
            sources = listOf(
                io.legado.app.data.entities.BookSource(
                    bookSourceUrl = "https://a.com",
                    bookSourceName = "a"
                )
            )
        )
        val json = GSON.toJson(original)
        val parsed = GSON.fromJsonObject<SyncData>(json).getOrThrow()

        assertEquals(1, parsed.sources.size)
        assertEquals("https://a.com", parsed.sources[0].bookSourceUrl)
    }
}

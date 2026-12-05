package io.legado.app.help.sync

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * 旧版同步遗留文件的启动清理。
 *
 * 现场：v6 重构（`3378a3860`）删掉了 `SyncState` 与 `PendingProgressQueue`，
 * 但两者写在 `filesDir` 下的 `sync_state.json` / `pending_progress.json` 从未被删除，
 * v6 既不读也不写它们——升级用户的手机上一直躺着两个孤儿文件。
 *
 * 删除必须同时满足三条，否则清理本身会变成一次数据事故：
 * 1. **只删这两个精确文件名**，绝不递归、绝不通配，相似的 `*.bak` / `*.tmp` 一律不动；
 * 2. **不碰 v6 自己的状态**（`sync_v6/` 目录与其中的 `state.json`、`device_id`、`base_*.json`）；
 * 3. **幂等且不抛异常**，重复启动、文件不存在、删除失败都不能让 App 起不来。
 *
 * 关于「删 `pending_progress.json` 会不会丢进度」：不会。v5 的队列内容来自
 * `BookProgress(book)`，而 v6 的 `RoomLocalSyncAdapter.exportDevicePayload` 直接从
 * `db.bookDao.all` 重新导出全部已读进度——书本行仍在库里，下次同步照常推齐。
 */
class LegacySyncFilesCleanupTest {

    private lateinit var filesDir: File

    @Before
    fun setUp() {
        filesDir = Files.createTempDirectory("legacy-sync-cleanup").toFile()
    }

    @After
    fun tearDown() {
        filesDir.deleteRecursively()
    }

    private fun seed(name: String, content: String = "{}"): File =
        File(filesDir, name).apply { writeText(content) }

    @Test
    fun `两个遗留文件都存在时全部删除并返回删除数`() {
        seed(LegacySyncFilesCleanup.LEGACY_STATE_FILE)
        seed(LegacySyncFilesCleanup.LEGACY_PENDING_FILE)

        val deleted = LegacySyncFilesCleanup.purge(filesDir)

        assertEquals(2, deleted)
        assertFalse(File(filesDir, LegacySyncFilesCleanup.LEGACY_STATE_FILE).exists())
        assertFalse(File(filesDir, LegacySyncFilesCleanup.LEGACY_PENDING_FILE).exists())
    }

    @Test
    fun `只存在其中一个时只删那一个`() {
        seed(LegacySyncFilesCleanup.LEGACY_STATE_FILE)

        val deleted = LegacySyncFilesCleanup.purge(filesDir)

        assertEquals(1, deleted)
        assertFalse(File(filesDir, LegacySyncFilesCleanup.LEGACY_STATE_FILE).exists())
    }

    @Test
    fun `重复执行是幂等的`() {
        seed(LegacySyncFilesCleanup.LEGACY_STATE_FILE)
        seed(LegacySyncFilesCleanup.LEGACY_PENDING_FILE)

        assertEquals(2, LegacySyncFilesCleanup.purge(filesDir))
        // 第二次启动：文件已不在，删除数必须是 0 而不是报错或重复计数
        assertEquals(0, LegacySyncFilesCleanup.purge(filesDir))
    }

    @Test
    fun `没有任何遗留文件时返回 0 且不抛异常`() {
        assertEquals(0, LegacySyncFilesCleanup.purge(filesDir))
    }

    @Test
    fun `目录不存在时返回 0 且不抛异常`() {
        val missing = File(filesDir, "does-not-exist")
        assertFalse(missing.exists())

        assertEquals(0, LegacySyncFilesCleanup.purge(missing))
    }

    @Test
    fun `绝不触碰 v6 自己的状态文件`() {
        val v6Dir = File(filesDir, "sync_v6").apply { mkdirs() }
        val state = File(v6Dir, "state.json").apply { writeText("""{"lastSuccessAt":1}""") }
        val deviceId = File(v6Dir, "device_id").apply { writeText("dev_abc") }
        val base = File(v6Dir, "base_shelf.json").apply { writeText("{}") }
        seed(LegacySyncFilesCleanup.LEGACY_STATE_FILE)

        LegacySyncFilesCleanup.purge(filesDir)

        assertTrue("v6 状态目录必须保留", v6Dir.isDirectory)
        assertTrue("state.json 必须保留", state.exists())
        assertTrue("device_id 必须保留", deviceId.exists())
        assertTrue("base 快照必须保留", base.exists())
        assertEquals("""{"lastSuccessAt":1}""", state.readText())
    }

    @Test
    fun `相似文件名不被误删`() {
        val lookalikes = listOf(
            "sync_state.json.bak",
            "sync_state.json.tmp",
            "sync_state_backup.json",
            "my_sync_state.json",
            "pending_progress.json.bak",
            "pending_progress_backup.json"
        )
        lookalikes.forEach { seed(it, "keep") }

        val deleted = LegacySyncFilesCleanup.purge(filesDir)

        assertEquals("相似文件名一个都不该删", 0, deleted)
        lookalikes.forEach { name ->
            assertTrue("$name 必须保留", File(filesDir, name).exists())
        }
    }

    @Test
    fun `同名目标是目录时绝不递归删除`() {
        val asDir = File(filesDir, LegacySyncFilesCleanup.LEGACY_STATE_FILE).apply { mkdirs() }
        val inner = File(asDir, "inner.txt").apply { writeText("keep") }

        val deleted = LegacySyncFilesCleanup.purge(filesDir)

        assertEquals("目录不该被当作遗留文件删除", 0, deleted)
        assertTrue("目录必须保留", asDir.isDirectory)
        assertTrue("目录内文件必须保留", inner.exists())
    }

    @Test
    fun `不删除 filesDir 下的其他无关文件`() {
        seed("bookshelf.json", "keep")
        seed("readConfig.json", "keep")

        assertEquals(0, LegacySyncFilesCleanup.purge(filesDir))
        assertTrue(File(filesDir, "bookshelf.json").exists())
        assertTrue(File(filesDir, "readConfig.json").exists())
    }

    @Test
    fun `清理目标清单恰好是那两个已知遗留文件`() {
        // 钉住清单本身：将来有人往里加文件名，必须先改这个测试。
        assertEquals(
            listOf("sync_state.json", "pending_progress.json"),
            LegacySyncFilesCleanup.legacyFileNames
        )
    }
}

package io.legado.app.help.sync

import java.io.File

/**
 * 清理 v6 重构后遗留的旧版同步本地文件。
 *
 * 背景：v6 重构（`3378a3860`）删除了 `SyncState` 与 `PendingProgressQueue`，
 * 但两者写在 `filesDir` 下的 `sync_state.json` / `pending_progress.json` 从未被删除。
 * v6 的本机状态改落在 `filesDir/sync_v6/`（见 [SyncV6State]），
 * 因此这两个旧文件**既无读取方也无写入方**，是纯孤儿——升级用户的手机上一直躺着它们。
 *
 * 为什么删 `pending_progress.json` 不会丢进度：
 * v5 的队列内容来自 `BookProgress(book)`，本质是书本行的快照；
 * v6 的 `RoomLocalSyncAdapter.exportDevicePayload` 直接从 `db.bookDao.all`
 * 重新导出全部已读进度。书本行仍在库里，下次同步会照常推齐。
 *
 * 安全边界（改动前必读）：
 * - **只删 [legacyFileNames] 里列出的精确文件名**，不用通配符、不递归；
 * - **绝不触碰 `sync_v6/` 目录**——v6 的 `state.json` / `device_id` / `base_*.json` 都在里面；
 * - 同名目标是目录时跳过（`File.delete()` 对非空目录本来也会失败，这里显式不试）；
 * - 任何异常都吞掉并返回 0，清理失败绝不能让 App 起不来。
 */
object LegacySyncFilesCleanup {

    /** v6 已无读写方的旧版本机状态文件 */
    const val LEGACY_STATE_FILE = "sync_state.json"

    /** v6 已无读写方的旧版离线进度队列文件 */
    const val LEGACY_PENDING_FILE = "pending_progress.json"

    /**
     * 允许删除的完整文件名清单。
     *
     * 新增条目必须同步更新 `LegacySyncFilesCleanupTest` 里钉住清单的那条用例。
     */
    val legacyFileNames: List<String> = listOf(LEGACY_STATE_FILE, LEGACY_PENDING_FILE)

    /**
     * 删除 [filesDir] 下的旧版同步遗留文件。
     *
     * 幂等：文件不存在、目录不存在、删除失败都只是让返回计数变小，
     * 绝不抛异常——它跑在 `App.onCreate` 里，抛异常等于让应用起不来。
     *
     * @return 实际删除的文件数
     */
    fun purge(filesDir: File): Int {
        var deleted = 0
        legacyFileNames.forEach { name ->
            val target = File(filesDir, name)
            // isFile 而非 exists：同名若是目录，绝不能连带删除里面的东西
            if (!target.isFile) return@forEach
            val ok = runCatching { target.delete() }.getOrDefault(false)
            if (ok) deleted++
        }
        return deleted
    }
}

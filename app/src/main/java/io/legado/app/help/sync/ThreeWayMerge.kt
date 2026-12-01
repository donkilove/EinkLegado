package io.legado.app.help.sync

/**
 * 通用条目级三方合并结果。
 *
 * @param merged 合并后的权威列表（用于更新本地基线并在 [changedRemote] 为 true 时上传云端）
 * @param toDeleteLocal 需要从本地删除的条目
 * @param toUpsertLocal 需要写入/更新到本地的条目（包含新增与内容修改）
 * @param changedLocal 本地数据库是否需要变更
 * @param changedRemote 云端文件是否需要上传更新
 */
data class ThreeWayResult<T>(
    val merged: List<T>,
    val toDeleteLocal: List<T>,
    val toUpsertLocal: List<T>,
    val changedLocal: Boolean,
    val changedRemote: Boolean
) {
    val localChangeCount: Int get() = toDeleteLocal.size + toUpsertLocal.size
}

/**
 * 通用条目级三方合并（3-Way Merge）。
 *
 * 彻底替代旧版「整包覆盖」：
 * - 对比 `base`（上次同步一致时的基线）、`local`（本机当前）、`remote`（云端当前）；
 * - 逐条判断增/删/改，双端同时改动不同条目时全部保留，不再互相覆盖；
 * - 对比内容使用 [canonical]（规范化 JSON/签名，剥离本机自增主键），避免 Room 实体
 *   重写的仅比主键 `equals()` 导致修改被吞掉；
 * - `base == null`（首次绑定）时执行**安全并集**，新设备拿全量、老设备不丢本地数据；
 * - `keepWhenRemoteEmpty = true` 保留重资产（分组/书源/RSS）的空列表保护。
 */
object ThreeWayMerge {

    fun <T> merge(
        base: List<T>?,
        local: List<T>,
        remote: List<T>?,
        keepWhenRemoteEmpty: Boolean = false,
        firstSyncConflictWinsRemote: Boolean = true,
        key: (T) -> String,
        canonical: (T) -> String,
        conflictResolver: (localItem: T, remoteItem: T) -> T = { localItem, _ -> localItem }
    ): ThreeWayResult<T> {
        // 1. 远端载荷不含该类目：跳过本地改动，保持本地现状
        if (remote == null) {
            return ThreeWayResult(
                merged = local,
                toDeleteLocal = emptyList(),
                toUpsertLocal = emptyList(),
                changedLocal = false,
                changedRemote = local.isNotEmpty()
            )
        }

        // 2. 重资产空列表保护：云端明确为空数组但本地有数据时，绝不清空本地
        if (remote.isEmpty() && keepWhenRemoteEmpty && local.isNotEmpty()) {
            return ThreeWayResult(
                merged = local,
                toDeleteLocal = emptyList(),
                toUpsertLocal = emptyList(),
                changedLocal = false,
                changedRemote = true
            )
        }

        val localMap = LinkedHashMap<String, T>().apply {
            local.forEach { put(key(it), it) }
        }
        val remoteMap = LinkedHashMap<String, T>().apply {
            remote.forEach { put(key(it), it) }
        }

        // 3. 首次同步（无基线）：安全并集（Union）
        if (base == null) {
            val allKeys = LinkedHashSet<String>().apply {
                addAll(localMap.keys)
                addAll(remoteMap.keys)
            }
            val merged = ArrayList<T>(allKeys.size)
            val toUpsertLocal = ArrayList<T>()
            var changedRemote = false

            for (k in allKeys) {
                val l = localMap[k]
                val r = remoteMap[k]
                when {
                    l != null && r == null -> {
                        merged.add(l)
                        changedRemote = true
                    }

                    l == null && r != null -> {
                        merged.add(r)
                        toUpsertLocal.add(r)
                    }

                    l != null && r != null -> {
                        val lCan = canonical(l)
                        val rCan = canonical(r)
                        if (lCan == rCan) {
                            merged.add(l)
                        } else if (firstSyncConflictWinsRemote) {
                            merged.add(r)
                            toUpsertLocal.add(r)
                        } else {
                            val winner = conflictResolver(l, r)
                            merged.add(winner)
                            val wCan = canonical(winner)
                            if (wCan != lCan) toUpsertLocal.add(winner)
                            if (wCan != rCan) changedRemote = true
                        }
                    }
                }
            }

            return ThreeWayResult(
                merged = merged,
                toDeleteLocal = emptyList(),
                toUpsertLocal = toUpsertLocal,
                changedLocal = toUpsertLocal.isNotEmpty(),
                changedRemote = changedRemote
            )
        }

        // 4. 标准逐条三方合并（有基线）
        val baseMap = LinkedHashMap<String, T>().apply {
            base.forEach { put(key(it), it) }
        }
        val allKeys = LinkedHashSet<String>().apply {
            addAll(baseMap.keys)
            addAll(localMap.keys)
            addAll(remoteMap.keys)
        }

        val merged = ArrayList<T>(allKeys.size)
        val toDeleteLocal = ArrayList<T>()
        val toUpsertLocal = ArrayList<T>()
        var changedRemote = false

        for (k in allKeys) {
            val b = baseMap[k]
            val l = localMap[k]
            val r = remoteMap[k]

            val bCan = b?.let(canonical)
            val lCan = l?.let(canonical)
            val rCan = r?.let(canonical)

            val localChanged = lCan != bCan
            val remoteChanged = rCan != bCan

            when {
                // 两端都没动
                !localChanged && !remoteChanged -> {
                    if (l != null) merged.add(l)
                }

                // 只有云端动了（增 / 改 / 删）
                !localChanged && remoteChanged -> {
                    if (r == null) {
                        if (l != null) toDeleteLocal.add(l)
                    } else {
                        merged.add(r)
                        toUpsertLocal.add(r)
                    }
                }

                // 只有本地动了（增 / 改 / 删）
                localChanged && !remoteChanged -> {
                    if (l == null) {
                        if (r != null) changedRemote = true
                    } else {
                        merged.add(l)
                        changedRemote = true
                    }
                }

                // 两端同时改了同一条
                else -> {
                    if (lCan == rCan) {
                        if (l != null) merged.add(l)
                    } else if (l == null && r != null) {
                        // 一端删、一端改：优先保住有修改的那份，避免静默丢数据
                        merged.add(r)
                        toUpsertLocal.add(r)
                    } else if (l != null && r == null) {
                        merged.add(l)
                        changedRemote = true
                    } else if (l != null && r != null) {
                        val winner = conflictResolver(l, r)
                        merged.add(winner)
                        val wCan = canonical(winner)
                        if (wCan != lCan) toUpsertLocal.add(winner)
                        if (wCan != rCan) changedRemote = true
                    }
                }
            }
        }

        return ThreeWayResult(
            merged = merged,
            toDeleteLocal = toDeleteLocal,
            toUpsertLocal = toUpsertLocal,
            changedLocal = toDeleteLocal.isNotEmpty() || toUpsertLocal.isNotEmpty(),
            changedRemote = changedRemote
        )
    }
}

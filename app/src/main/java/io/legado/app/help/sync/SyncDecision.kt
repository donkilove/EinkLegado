package io.legado.app.help.sync

/**
 * 同步决策：本次同步该由哪一端覆盖哪一端。
 *
 * 这些决策原本埋在 [io.legado.app.help.AppWebDav.syncUserData] 的 `when` 里，
 * 与网络请求、数据库写入混在一起，无法单独验证。而这条链路的失败是**静默**的——
 * 判错分支就会用云端覆盖本地（或反过来），用户数据消失且没有任何报错。
 *
 * 所以把它抽成纯函数：不碰 [io.legado.app.data.appDb]、不碰网络、不碰文件系统，
 * 只根据三个指纹与两端数据得出结论。
 */
sealed interface SyncDecision {

    /** 云端还没有数据，直接上传本地。 */
    data object UploadLocal : SyncDecision

    /** 本地自上次同步后未改动，以云端为准整体替换本地（删除得以传播下来）。 */
    data object ReplaceLocal : SyncDecision

    /** 云端未改动而本地改过，上传本地（删除得以传播上去）。 */
    data object UploadLocalLocalWins : SyncDecision

    /** 两边都改过，本地优先上传。 */
    data object UploadLocalBothChanged : SyncDecision

    /**
     * 云端有载荷但**读不出来**（下载失败、JSON 解析失败、字段损坏）。
     *
     * 这时绝不能按「云端没有数据」处理——那会用本地覆盖云端，
     * 把其它设备刚写进去的数据抹掉，且用户得不到任何提示。
     *
     * 与 [UploadLocal] 的区别看似细微，实际是「云端从未有过数据」与
     * 「云端有数据但我读不到」两种完全不同的处境，后者必须放弃本次同步。
     */
    data object SkipUnreadableRemote : SyncDecision

    companion object {

        /**
         * 计算同步决策。
         *
         * 判定顺序敏感：
         * 0. 云端载荷读不出来 → 放弃本次
         * 1. 云端确认无数据
         * 2. 从未同步过（新设备 / 老设备首次配置）
         * 3. 本地未改
         * 4. 云端未改
         * 5. 双改（含书源空保护）
         *
         * @param localHash 本地当前数据的指纹
         * @param remoteHash 云端数据的指纹
         * @param lastHash 上次同步完成时记录的指纹，`null` 表示从未同步过
         * @param local 本地全量快照
         * @param remote 云端全量快照，`null` 表示云端无数据或解析失败
         * @param remoteUnreadable 云端**确实存在**文件但读不出来。
         *   与 `remote == null` 同时出现时本参数优先：宁可本次不同步，
         *   也不能把「读失败」当成「云端空」而用本地覆盖云端。
         */
        fun decide(
            localHash: String,
            remoteHash: String,
            lastHash: String?,
            local: SyncData,
            remote: SyncData?,
            remoteUnreadable: Boolean = false
        ): SyncDecision {
            // 0. 云端有文件但读不出来：放弃本次同步。
            //
            //    既有实现把下载/解析失败一律折叠成 `remote == null`，
            //    于是这种情况会走到「云端无数据 → 上传本地」，
            //    用本机的数据覆盖掉云端——别的设备刚写入的内容就此消失，
            //    而且因为 `SyncState.save(localHash)` 会把指纹记成「已同步」，
            //    对面设备下一轮还会被判成「本地改动」再覆盖一次。
            if (remoteUnreadable) return SkipUnreadableRemote

            // 1. 云端没有数据：没有可比较的对象，直接上传本地。
            if (remote == null) return UploadLocal

            // 2. 从未同步过：本机没有任何立场说「我更新」，但也不能一律拉取。
            //
            //    这里必须区分两种「从未同步过」：
            //
            //    a) **真正的新设备**（本机一条用户数据都没有）：出厂库只有 7 个内置分组，
            //       没有任何值得保护的东西。此时拉取云端，否则这台设备永远同步不到东西
            //       ——这正是「新装平板配好 WebDAV 点同步，书源/在读/进度/分组一样都没回来」
            //       的现场。
            //
            //    b) **用过一阵子才配 WebDAV 的设备**（本机已有书/书源/书签）：
            //       它的数据在云端看来也是「别处没有的」。此时若强行拉取，
            //       用户自己的书会凭空消失。走「本地为准上传」，让本机数据先进入云端，
            //       其它设备下一轮再对齐。
            //
            //    判据用 [SyncData.hasUserContent] 而不是 [SyncData.isEmpty]：
            //    后者把出厂内置分组也算作内容，会让每台新设备都被误判成 (b)。
            if (lastHash == null) {
                return if (local.hasUserContent()) UploadLocalBothChanged else ReplaceLocal
            }

            // 3. 本地自上次同步后没动过：老实接受云端，让云端的删除也能传播下来。
            if (localHash == lastHash) return ReplaceLocal

            // 4. 云端没动、本地动了：上传本地，让本地的删除传播上去。
            if (remoteHash == lastHash) return UploadLocalLocalWins

            // 5. 两边都动过：本地优先。但本地书源为空、云端有书源时不能上传，
            //    避免数据损坏时用空列表冲掉云端书源。
            //
            //    注意这里返回的是 ReplaceLocal 而不是「什么都不做」：
            //    保护要管住的只是**上传方向**，不能连下载一起拦掉。
            //    原先返回 SkipToProtectSources（不上传也不下载）会让设备永久卡住——
            //    本地没有书源 → 不上传，也不下载 → 本地永远没有书源 → 永远不上传。
            //    改为拉取后，本机拿到云端书源，下一轮就能正常上传了。
            if (local.sources.isEmpty() && remote.sources.isNotEmpty()) {
                return ReplaceLocal
            }
            return UploadLocalBothChanged
        }
    }
}

package io.legado.app.help.sync

/**
 * 一次同步的完整结果（v6）。
 *
 * 原则：**未完成时绝不说「已是最新」**。
 * 区分：
 * - 拉取/合并了远端变化（[progressBooks] / [userDataItems]）
 * - 本机向云端推送了更新（[uploadedItems]）
 * - 真正双向一致无任何变更（UpToDate）
 * - 各类失败（未配置 / 断网 / 开关关闭 / 节流 / 认证失败 / 限流 / 云端损坏 / 异常）
 */
data class SyncOutcome(
    /** 阅读进度发生变化的书籍数 */
    val progressBooks: Int = 0,
    /** 用户数据（书架/回收站/分组/书签/书源/规则/阅读记录/排版）在本机发生变化的条数 */
    val userDataItems: Int = 0,
    /** 本次向云端推送更新的域/设备文件数 */
    val uploadedItems: Int = 0,
    /** 本次是否真的连上了云端并完整结束 */
    val completed: Boolean = false,
    /** 未完成时的具体原因 */
    val reason: Reason = Reason.None
) {

    enum class Reason {
        None,
        /** 未配置 WebDAV */
        NotConfigured,
        /** 网络不可用 */
        NetworkUnavailable,
        /** 「同步阅读进度」开关关闭 */
        Disabled,
        /** 被节流跳过（距上次成功同步过近且非用户主动触发） */
        Throttled,
        /** WebDAV 认证失败（401 / 403） */
        AuthFailed,
        /** 网盘限流或服务繁忙（如坚果云 429 / 503） */
        RateLimited,
        /** 云端载荷存在但读不出来，本次主动跳过以保护云端 */
        RemoteUnreadable,
        /** 同步过程中抛异常 */
        Failed
    }

    /** 本机数据是否发生了变化（用于启动/切页静默同步决定是否弹提示） */
    val hasChanges: Boolean get() = progressBooks > 0 || userDataItems > 0

    /** 是否有拉取或上传动作（用于手动点「同步」时区分「已同步」与「已是最新」） */
    val hasActivity: Boolean get() = hasChanges || uploadedItems > 0

    fun messageKind(): MessageKind = when {
        !completed -> when (reason) {
            Reason.None, Reason.Failed -> MessageKind.Failed
            Reason.NotConfigured -> MessageKind.NotConfigured
            Reason.NetworkUnavailable -> MessageKind.NetworkUnavailable
            Reason.Disabled -> MessageKind.Disabled
            Reason.Throttled -> MessageKind.Throttled
            Reason.AuthFailed -> MessageKind.AuthFailed
            Reason.RateLimited -> MessageKind.RateLimited
            Reason.RemoteUnreadable -> MessageKind.RemoteUnreadable
        }

        hasChanges -> MessageKind.Synced
        uploadedItems > 0 -> MessageKind.Uploaded
        else -> MessageKind.UpToDate
    }

    enum class MessageKind {
        /** 同步成功且本机拿到变化 */
        Synced,

        /** 同步成功且已将本地改动上传至云端 */
        Uploaded,

        /** 同步成功且两端完全一致无变化 */
        UpToDate,

        /** 未配置 WebDAV */
        NotConfigured,

        /** 网络不可用 */
        NetworkUnavailable,

        /** 同步开关关闭 */
        Disabled,

        /** 距上次同步过近，本次跳过 */
        Throttled,

        /** WebDAV 认证失败 */
        AuthFailed,

        /** 网盘限流/服务繁忙 */
        RateLimited,

        /** 云端载荷读不出来 */
        RemoteUnreadable,

        /** 同步失败 */
        Failed
    }
}

package io.legado.app.help.sync

/**
 * 一次全量同步的结果。
 *
 * 为什么需要这个类型：此前 `downloadAllBookProgress` 只返回一个 `Int`
 * （变化的书籍数），而 `syncUserData()` 的返回值被直接丢弃。于是书架上的
 * 「同步」按钮只看得见**书籍进度**的变化——书源、分组、书签、阅读记录
 * 同步回来再多，那个数字仍是 0，界面就提示「已是最新」。
 *
 * 用户的实际感受是「点了同步说已是最新，但数据明明没同步回来」。
 * 判定「有没有变化」必须覆盖所有参与同步的类目，不能只看一项。
 */
data class SyncOutcome(
    /** 阅读进度发生变化的书籍数 */
    val progressBooks: Int = 0,
    /** 用户数据（分组/书签/书源/书籍/阅读记录等）的变化条数 */
    val userDataItems: Int = 0,
    /**
     * 本次是否真的连上了云端并完成了一次同步。
     *
     * 为 false 时不能说「已是最新」——那会让用户以为同步成功，
     * 实际可能是断网、未配置、被节流跳过、或云端载荷读不出来。
     */
    val completed: Boolean = false,
    /** 未完成时的原因，用于给出可操作的提示而不是一句「已是最新」 */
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
        /** 云端载荷存在但读不出来，本次主动跳过以保护云端 */
        RemoteUnreadable,
        /** 同步过程中抛异常 */
        Failed
    }

    /** 是否有任何变化 */
    val hasChanges: Boolean get() = progressBooks > 0 || userDataItems > 0

    /**
     * 给用户看的提示该选哪一句话。
     *
     * 抽成纯函数是为了能单测：这段判断直接决定用户看到什么，
     * 而「显示已是最新」与「实际什么都没同步」的错配正是本次要修的缺陷。
     */
    fun messageKind(): MessageKind = when {
        !completed -> when (reason) {
            Reason.None, Reason.Failed -> MessageKind.Failed
            Reason.NotConfigured -> MessageKind.NotConfigured
            Reason.NetworkUnavailable -> MessageKind.NetworkUnavailable
            Reason.Disabled -> MessageKind.Disabled
            Reason.Throttled -> MessageKind.Throttled
            Reason.RemoteUnreadable -> MessageKind.RemoteUnreadable
        }

        hasChanges -> MessageKind.Synced
        else -> MessageKind.UpToDate
    }

    enum class MessageKind {
        /** 同步成功且有变化 */
        Synced,

        /** 同步成功但确实没有变化 */
        UpToDate,

        /** 未配置 WebDAV */
        NotConfigured,

        /** 网络不可用 */
        NetworkUnavailable,

        /** 同步开关关闭 */
        Disabled,

        /** 距上次同步过近，本次跳过 */
        Throttled,

        /** 云端载荷读不出来 */
        RemoteUnreadable,

        /** 同步失败 */
        Failed
    }
}

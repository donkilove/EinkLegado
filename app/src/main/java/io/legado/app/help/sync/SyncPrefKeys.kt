package io.legado.app.help.sync

import android.content.SharedPreferences

/**
 * 应用偏好同步的键白名单与类型映射。
 *
 * ## 为什么需要显式白名单
 *
 * `PreferKey` 有 202 个常量，覆盖阅读、界面、网络、TTS、导出、调试等各方面。
 * 其中相当一部分**不该跨设备**：
 *
 * - WebDAV 凭据与本地密码：跨设备同步等于泄露；
 * - SAF 路径（`defaultBookTreeUri` / `backupUri`）与图片路径：对端设备上不存在；
 * - `bitmapCacheSize` / `threadCount` / WakeLock：本机资源与功耗；
 * - `Cronet` / `userAgent` / `customHosts`：本机网络环境，同步过去可能直接联网失败；
 * - TTS 引擎名：对端可能没装这个引擎；
 * - `syncBookProgress` 等同步开关本身：一经同步，A 端关闭会把 B 端一起关掉。
 *
 * 所以只维护一份「打开同步」的白名单，而不是「排除清单」——后者漏掉一项就会误传。
 *
 * ## 键名 ≠ 常量名
 *
 * 白名单里写的是 **SharedPreferences 的真实存储值**，与 `PreferKey` 常量名多处不一致：
 *
 * | 常量名 | 存储值 |
 * |---|---|
 * | `clickActionTL` | `clickActionTopLeft` |
 * | `keepLight` | `keep_light` |
 * | `autoRefresh` | `auto_refresh` |
 * | `doublePageHorizontal` | `doubleHorizontalPage` |
 * | `textSelectAble` | `selectText` |
 * | `backupPath` | `backupUri` |
 *
 * 用常量名做读写会**静默失效**——不报错，只是同步了一个不存在的键。
 */
object SyncPrefKeys {

    /** 同步值的类型。`SharedPreferences` 存的是原始类型，应用时必须按此转换回来。 */
    enum class Type { BOOLEAN, INT, STRING }

    /**
     * A1：排版与阅读。
     *
     * 这些是「换到新设备后最想立刻一致」的项——字号、语言、行距与对齐方式。
     * 注意 `keep_light` 是 String（存秒数），不是 Boolean。
     */
    val READ_TYPOGRAPHY: Set<String> = setOf(
        "fontScale",
        "language",
        "useZhLayout",
        "readBodyToLh",
        "textFullJustify",
        "textBottomJustify",
        "adaptSpecialStyle",
        "doubleHorizontalPage",
        "screenOrientation",
        "hideStatusBar",
        "hideNavigationBar",
        "keep_light",
        "brightness",
        "nightBrightness",
        "paddingDisplayCutouts",
        "readBarStyleFollowPage"
    )

    /**
     * A2：翻页与手势。
     *
     * 9 个点击区域动作是典型「折腾一次就想全设备一致」的配置。
     */
    val PAGING_GESTURE: Set<String> = setOf(
        "pageTouchSlop",
        "pageTouchClick",
        "progressBarBehavior",
        "showReadTitleAddition",
        "clickActionTopLeft",
        "clickActionTopCenter",
        "clickActionTopRight",
        "clickActionMiddleLeft",
        "clickActionMiddleCenter",
        "clickActionMiddleRight",
        "clickActionBottomLeft",
        "clickActionBottomCenter",
        "clickActionBottomRight",
        "keyPageOnLongPress",
        "volumeKeyPage",
        "volumeKeyPageOnPlay",
        "mouseWheelPage",
        "disableClickScroll"
    )

    /** A3：界面开关与默认行为。 */
    val UI_BEHAVIOR: Set<String> = setOf(
        "showRss",
        "showDiscovery",
        "showSearchPage",
        "defaultHomePage",
        "showUnread",
        "showBooknameLayout",
        "bookshelfSort",
        "showBookshelfFastScroller",
        "auto_refresh",
        "onlyUpdateRead",
        "defaultToRead",
        "preDownloadNum",
        "updateToVariant",
        "enableReadRecord",
        "showLastUpdateTime",
        "showWaitUpCount",
        "showAddToShelfAlert",
        "expandTextMenu",
        "selectText",
        "clickImgWay"
    )

    /** A4：书源、替换与转换策略。 */
    val SOURCE_STRATEGY: Set<String> = setOf(
        "autoChangeSource",
        "changeSourceCheckAuthor",
        "changeSourceLoadToc",
        "changeSourceLoadInfo",
        "changeSourceLoadWordCount",
        "replaceEnableDefault",
        "chineseConverterType"
    )

    /** 需要同步的全部键。 */
    val SYNCED: Set<String> = READ_TYPOGRAPHY + PAGING_GESTURE + UI_BEHAVIOR + SOURCE_STRATEGY

    /**
     * 明确排除的敏感键。
     *
     * 本集合不参与同步逻辑，只用于**断言白名单与它零交集**，
     * 让「误把密码加进白名单」这类错误在测试里立刻暴露。
     */
    val EXCLUDED_SENSITIVE: Set<String> = setOf(
        "web_dav_url",
        "web_dav_account",
        "web_dav_password"
    )

    /** 需要按字符串读写、不能当布尔或整数处理的键。 */
    private val STRING_KEYS: Set<String> = setOf(
        "keep_light",   // 秒数字符串，ReadBookActivity:1752 用 getPrefString().toInt()
        "language"      // 语言代码，如 "zh" / "zh-TW" / "en"
    )

    /** 布尔开关。其余白名单键按整数处理。 */
    private val BOOLEAN_KEYS: Set<String> = setOf(
        "useZhLayout", "readBodyToLh", "textFullJustify", "textBottomJustify",
        "adaptSpecialStyle", "doubleHorizontalPage", "hideStatusBar", "hideNavigationBar",
        "paddingDisplayCutouts", "readBarStyleFollowPage",
        "keyPageOnLongPress", "volumeKeyPage", "volumeKeyPageOnPlay", "mouseWheelPage",
        "disableClickScroll",
        "showRss", "showDiscovery", "showSearchPage",
        "showUnread", "showBooknameLayout", "showBookshelfFastScroller",
        "auto_refresh", "onlyUpdateRead", "defaultToRead", "updateToVariant",
        "enableReadRecord", "showLastUpdateTime", "showWaitUpCount", "showAddToShelfAlert",
        "expandTextMenu", "selectText",
        "autoChangeSource", "changeSourceCheckAuthor", "changeSourceLoadToc",
        "changeSourceLoadInfo", "changeSourceLoadWordCount", "replaceEnableDefault"
    )

    /**
     * 查询某个键的存储类型；非白名单键返回 `null`。
     *
     * 返回 `null` 而不是抛异常，是为了让调用方能对未知键做跳过处理，
     * 不至于因为云端载荷里混入一个陌生键就整个同步失败。
     */
    fun typeOf(key: String): Type? = when {
        key !in SYNCED -> null
        key in STRING_KEYS -> Type.STRING
        key in BOOLEAN_KEYS -> Type.BOOLEAN
        else -> Type.INT
    }
}

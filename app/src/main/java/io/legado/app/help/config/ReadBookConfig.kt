package io.legado.app.help.config

import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import androidx.annotation.Keep
import androidx.core.graphics.toColorInt
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.constant.PageAnim
import io.legado.app.constant.PreferKey
import io.legado.app.help.DefaultData
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.utils.BitmapUtils
import io.legado.app.utils.FileUtils
import io.legado.app.utils.GSON
import io.legado.app.utils.compress.ZipUtils
import io.legado.app.utils.createFolderReplace
import io.legado.app.utils.externalCache
import io.legado.app.utils.externalFiles
import io.legado.app.utils.fromJsonArray
import io.legado.app.utils.fromJsonObject
import io.legado.app.utils.getCompatColor
import io.legado.app.utils.getFile
import io.legado.app.utils.getMeanColor
import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.getPrefInt
import io.legado.app.utils.hexString
import io.legado.app.utils.printOnDebug
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.putPrefInt
import io.legado.app.utils.resizeAndRecycle
import splitties.init.appCtx
import java.io.File
import androidx.core.graphics.drawable.toDrawable
import io.legado.app.help.config.ThemeConfig
import io.legado.app.lib.theme.getPrimaryTextColor
import io.legado.app.lib.theme.accentColor
import io.legado.app.lib.theme.backgroundColor

/**
 * 阅读界面配置
 */
@Suppress("ConstPropertyName")
@Keep
object ReadBookConfig {
    const val configFileName = "readConfig.json"

    /**
     * 历史遗留文件名：「共用布局」功能已删除，此常量仅用于兼容旧备份/同步包，
     * 不再有新的内容写入。
     */
    const val shareConfigFileName = "shareReadConfig.json"
    val configFilePath = FileUtils.getPath(appCtx.filesDir, configFileName)
    val shareConfigFilePath = FileUtils.getPath(appCtx.filesDir, shareConfigFileName)
    val configList: ArrayList<Config> = arrayListOf()
    var durConfig
        get() = getConfig(styleSelect)
        set(value) {
            configList[styleSelect] = value
        }

    var isComic: Boolean = false
    var bg: Drawable? = null
    var bgMeanColor: Int = 0
    val textColor: Int get() = durConfig.curTextColor()
    val textAccentColor: Int get() = durConfig.curTextAccentColor()
    var isNineBgImg = false

    init {
        initConfigs()
        migrateShareConfig()
    }

    @Synchronized
    fun getConfig(index: Int): Config {
        if (configList.size < 5) {
            resetAll()
        }
        return configList.getOrNull(index) ?: configList[0]
    }

    fun initConfigs() {
        val configFile = File(configFilePath)
        var configs: List<Config>? = null
        if (configFile.exists()) {
            try {
                val json = configFile.readText()
                configs = GSON.fromJsonArray<Config>(json).getOrThrow()
            } catch (e: Exception) {
                AppLog.put("读取排版配置文件出错", e)
            }
        }
        (configs ?: DefaultData.readConfigs).let {
            configList.clear()
            configList.addAll(it)
        }
        // 清掉旧配置里已失效的背景图字段，并把结果写回，避免脏值长期残留并同步到云端
        sanitizeStoredBgFields()
    }

    /**
     * 把 [configList] 中残留的背景图字段清洗掉，仅在确有脏值时才写回文件。
     *
     * 墨水屏版已无图片背景能力（见 [ReadConfigBgSanitizer] 的说明），
     * 旧版写出的 `readConfig.json` 与导入的配置包里仍可能带着图片路径。
     */
    private fun sanitizeStoredBgFields() {
        if (configList.all { ReadConfigBgSanitizer.isBgClean(it) }) return
        for (i in configList.indices) {
            configList[i] = ReadConfigBgSanitizer.sanitizeBgFields(configList[i])
        }
        runCatching {
            GSON.toJson(configList).let {
                FileUtils.delete(configFilePath)
                FileUtils.createFileIfNotExist(configFilePath).writeText(it)
            }
        }.onFailure {
            AppLog.put("清洗背景图字段后写回排版配置失败", it)
        }
    }

    /**
     * 一次性迁移：此前「共用布局」开关打开时，排版参数存在 shareReadConfig.json 里，
     * 而不是 configList[styleSelect]。该功能已删除（样式槽位也不再可切换），
     * 这里把历史内容并入当前槽位，避免用户的字号、边距等设置看起来丢失，然后清掉旧文件。
     */
    private fun migrateShareConfig() {
        val configFile = File(shareConfigFilePath)
        if (!appCtx.getPrefBoolean(PreferKey.shareLayout)) {
            configFile.delete()
            return
        }
        if (!configFile.exists()) return
        runCatching {
            val c = GSON.fromJsonObject<Config>(configFile.readText()).getOrThrow()
            configList[styleSelect] = c
            GSON.toJson(configList).let {
                FileUtils.delete(configFilePath)
                FileUtils.createFileIfNotExist(configFilePath).writeText(it)
            }
        }.onFailure {
            it.printOnDebug()
        }
        configFile.delete()
        appCtx.putPrefBoolean(PreferKey.shareLayout, false)
    }

    /**
     * 清洗背景图残留字段。
     *
     * 墨水屏版固定两套纯色主题，图片背景能力已移除，但 `Config` 里仍保留
     * 「0 颜色 / 1 assets 图片 / 2 其它图片」的三态字段以兼容旧配置文件。
     * 读取旧配置或导入外部配置包时，统一走本方法把无意义的图片字段归为中性值，
     * 避免陈旧图片路径长期残留并被同步到云端。
     *
     * 保留（不可清除）：
     * - [Config.bgStrEInk]：`curBgColorInt()` 的回落值
     * - [Config.bgAlpha]：正文背景透明度，参与渲染
     */
    fun sanitizeBgFields(config: Config): Config = config.sanitizeBgFields()

    fun upBg(width: Int, height: Int) {
        val drawable = durConfig.curBgDrawable(width, height)
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            bgMeanColor = drawable.bitmap.getMeanColor()
        } else if (drawable is ColorDrawable) {
            bgMeanColor = drawable.color
        }
        val tmp = bg
        bg = drawable
        if (tmp is BitmapDrawable) { //太快执行，可能还正在被使用，延时防崩溃
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                tmp.bitmap?.recycle()
            }
        }
    }

    fun save() {
        Coroutine.async {
            synchronized(this) {
                GSON.toJson(configList).let {
                    FileUtils.delete(configFilePath)
                    FileUtils.createFileIfNotExist(configFilePath).writeText(it)
                }
            }
        }
    }

    fun deleteDur(): Boolean {
        if (configList.size > 5) {
            val removeIndex = styleSelect
            configList.removeAt(removeIndex)
            if (removeIndex <= readStyleSelect) {
                readStyleSelect -= 1
            }
            if (removeIndex <= comicStyleSelect) {
                comicStyleSelect -= 1
            }
            return true
        }
        return false
    }

    /**
     * 清理导入配置包留下的临时文件。
     *
     * 名称沿用历史（含 Bg），但**背景图相关逻辑已移除**：墨水屏版不再支持图片背景，
     * `getBgPath()` 与 `externalFiles/bg` 的收集删除都是空跑，故一并删除。
     * 保留本方法是因为它仍在清理 [appCtx] 缓存目录下的 `readConfig` 与 `readConfig.zip`，
     * 这两个是本应用真实产生的临时文件。
     */
    fun clearBgAndCache() {
        FileUtils.delete(appCtx.externalCache.getFile("readConfig"))
        val configZipPath = FileUtils.getPath(appCtx.externalCache, "readConfig.zip")
        FileUtils.delete(configZipPath)
    }

    private fun resetAll() {
        DefaultData.readConfigs.let {
            configList.clear()
            configList.addAll(it)
            save()
        }
    }

    //配置写入读取
    var readBodyToLh = appCtx.getPrefBoolean(PreferKey.readBodyToLh, true)
    var autoReadSpeed = appCtx.getPrefInt(PreferKey.autoReadSpeed, 10)
        set(value) {
            field = value
            appCtx.putPrefInt(PreferKey.autoReadSpeed, value)
        }
    var styleSelect: Int
        get() = if (isComic) comicStyleSelect else readStyleSelect
        set(value) {
            if (isComic) {
                comicStyleSelect = value
            } else {
                readStyleSelect = value
            }
        }
    var readStyleSelect = appCtx.getPrefInt(PreferKey.readStyleSelect)
        set(value) {
            field = value
            if (appCtx.getPrefInt(PreferKey.readStyleSelect) != value) {
                appCtx.putPrefInt(PreferKey.readStyleSelect, value)
            }
        }
    var comicStyleSelect = appCtx.getPrefInt(PreferKey.comicStyleSelect, readStyleSelect)
        set(value) {
            field = value
            if (appCtx.getPrefInt(PreferKey.comicStyleSelect) != value) {
                appCtx.putPrefInt(PreferKey.comicStyleSelect, value)
            }
        }

    /**
     * 两端对齐
     */
    val textFullJustify get() = appCtx.getPrefBoolean(PreferKey.textFullJustify, true)

    /**
     * 底部对齐
     */
    val textBottomJustify get() = appCtx.getPrefBoolean(PreferKey.textBottomJustify, true)

    var hideStatusBar = appCtx.getPrefBoolean(PreferKey.hideStatusBar)
    var hideNavigationBar = appCtx.getPrefBoolean(PreferKey.hideNavigationBar)
    var useZhLayout = appCtx.getPrefBoolean(PreferKey.useZhLayout)

    /** 排版配置。样式槽位已不再可切换，此前按「共用布局」分流的逻辑随之删除。 */
    val config get() = durConfig

    var bgAlpha: Int
        get() = config.bgAlpha
        set(value) {
            config.bgAlpha = value
        }

    var textFont: String
        get() = config.textFont
        set(value) {
            config.textFont = value
        }

    var textBold: Int
        get() = config.textBold
        set(value) {
            config.textBold = value
        }

    var textSize: Int
        get() = config.textSize
        set(value) {
            config.textSize = value
        }

    var letterSpacing: Float
        get() = config.letterSpacing
        set(value) {
            config.letterSpacing = value
        }

    var lineSpacingExtra: Int
        get() = config.lineSpacingExtra
        set(value) {
            config.lineSpacingExtra = value
        }

    var paragraphSpacing: Int
        get() = config.paragraphSpacing
        set(value) {
            config.paragraphSpacing = value
        }

    /**
     * 标题位置 0:居左 1:居中 2:隐藏
     */
    var titleMode: Int
        get() = config.titleMode
        set(value) {
            config.titleMode = value
        }
    var titleSize: Int
        get() = config.titleSize
        set(value) {
            config.titleSize = value
        }

    /**
     * 是否标题居中
     */
    val isMiddleTitle get() = titleMode == 1

    var titleTopSpacing: Int
        get() = config.titleTopSpacing
        set(value) {
            config.titleTopSpacing = value
        }

    var titleBottomSpacing: Int
        get() = config.titleBottomSpacing
        set(value) {
            config.titleBottomSpacing = value
        }

    var paragraphIndent: String
        get() = config.paragraphIndent
        set(value) {
            config.paragraphIndent = value
        }

    var underlineMode: Int
        get() = config.underlineMode
        set(value) {
            config.underlineMode = value
        }

    var paddingBottom: Int
        get() = config.paddingBottom
        set(value) {
            config.paddingBottom = value
        }

    var paddingLeft: Int
        get() = config.paddingLeft
        set(value) {
            config.paddingLeft = value
        }

    var paddingRight: Int
        get() = config.paddingRight
        set(value) {
            config.paddingRight = value
        }

    var paddingTop: Int
        get() = config.paddingTop
        set(value) {
            config.paddingTop = value
        }

    var headerPaddingBottom: Int
        get() = config.headerPaddingBottom
        set(value) {
            config.headerPaddingBottom = value
        }

    var headerPaddingLeft: Int
        get() = config.headerPaddingLeft
        set(value) {
            config.headerPaddingLeft = value
        }

    var headerPaddingRight: Int
        get() = config.headerPaddingRight
        set(value) {
            config.headerPaddingRight = value
        }

    var headerPaddingTop: Int
        get() = config.headerPaddingTop
        set(value) {
            config.headerPaddingTop = value
        }

    var footerPaddingBottom: Int
        get() = config.footerPaddingBottom
        set(value) {
            config.footerPaddingBottom = value
        }

    var footerPaddingLeft: Int
        get() = config.footerPaddingLeft
        set(value) {
            config.footerPaddingLeft = value
        }

    var footerPaddingRight: Int
        get() = config.footerPaddingRight
        set(value) {
            config.footerPaddingRight = value
        }

    var footerPaddingTop: Int
        get() = config.footerPaddingTop
        set(value) {
            config.footerPaddingTop = value
        }

    var showHeaderLine: Boolean
        get() = config.showHeaderLine
        set(value) {
            config.showHeaderLine = value
        }

    var showFooterLine: Boolean
        get() = config.showFooterLine
        set(value) {
            config.showFooterLine = value
        }

    fun getExportConfig(): Config {
        return durConfig.copy()
    }

    fun import(byteArray: ByteArray): Config {
        val configZipPath = FileUtils.getPath(appCtx.externalCache, "readConfig.zip")
        FileUtils.delete(configZipPath)
        val zipFile = FileUtils.createFileIfNotExist(configZipPath)
        zipFile.writeBytes(byteArray)
        val configDir = appCtx.externalCache.getFile("readConfig")
        configDir.createFolderReplace()
        ZipUtils.unZipToPath(zipFile, configDir)
        val configFile = configDir.getFile(configFileName)
        val config: Config = GSON.fromJsonObject<Config>(configFile.readText()).getOrThrow()
        if (config.textFont.isNotEmpty()) {
            val fontName = config.textFont
            val fontPath =
                FileUtils.getPath(appCtx.externalFiles, "font", fontName)
            val fontFile = configDir.getFile(fontName)
            if (fontFile.exists()) {
                if (!FileUtils.exist(fontPath)) {
                    fontFile.copyTo(File(fontPath))
                }
                config.textFont = fontPath
            } else {
                config.textFont = ""
            }
        }
        // 墨水屏版无图片背景能力：导入的配置包可能来自旧版或其它平台，
        // 里面带的图片路径一律清洗掉，不复制图片、不解析颜色。
        ReadConfigBgSanitizer.sanitizeBgFields(config).let { cleaned ->
            config.bgStr = cleaned.bgStr
            config.bgStrNight = cleaned.bgStrNight
            config.bgType = cleaned.bgType
            config.bgTypeNight = cleaned.bgTypeNight
            config.bgTypeEInk = cleaned.bgTypeEInk
        }
        config.curTextColor()
        config.curTextAccentColor()
        return config
    }

    @Keep
    data class Config(
        var name: String = "",
        var bgStr: String = "#EEEEEE",//白天背景
        var bgStrNight: String = "#000000",//夜间背景
        var bgStrEInk: String = "#FFFFFF",//EInk背景
        var bgAlpha: Int = 100,//背景透明度
        var bgType: Int = 0,//白天背景类型 0:颜色, 1:assets图片, 2其它图片
        var bgTypeNight: Int = 0,//夜间背景类型
        var bgTypeEInk: Int = 0,//EInk背景类型
        private var darkStatusIcon: Boolean = true,//白天是否暗色状态栏
        private var darkStatusIconNight: Boolean = false,//晚上是否暗色状态栏
        private var darkStatusIconEInk: Boolean = true,
        private var textColor: String = "#3E3D3B",//白天文字颜色
        private var textColorNight: String = "#ADADAD",//夜间文字颜色
        private var textColorEInk: String = "#000000",
        private var textAccentColor: String = "#E53935",//白天强调文字颜色
        private var textAccentColorNight: String = "#FE4D55",//夜间强调文字颜色
        private var textAccentColorEInk: String = "#000000",
        var textFont: String = "",//字体
        var textBold: Int = 0,//是否粗体字 0:正常, 1:粗体, 2:细体
        var textSize: Int = 20,//文字大小
        var letterSpacing: Float = 0.1f,//字间距
        var lineSpacingExtra: Int = 12,//行间距
        var paragraphSpacing: Int = 2,//段距
        var titleMode: Int = 0,//标题位置 0:居左 1:居中 2:隐藏
        var titleSize: Int = 0,
        var titleTopSpacing: Int = 0,
        var titleBottomSpacing: Int = 0,
        var paragraphIndent: String = "　　",//段落缩进
        var underlineMode: Int = 0, //下划线
        var paddingBottom: Int = 6,
        var paddingLeft: Int = 16,
        var paddingRight: Int = 16,
        var paddingTop: Int = 6,
        var headerPaddingBottom: Int = 0,
        var headerPaddingLeft: Int = 16,
        var headerPaddingRight: Int = 16,
        var headerPaddingTop: Int = 0,
        var footerPaddingBottom: Int = 6,
        var footerPaddingLeft: Int = 16,
        var footerPaddingRight: Int = 16,
        var footerPaddingTop: Int = 6,
        var showHeaderLine: Boolean = false,
        var showFooterLine: Boolean = true,
        var tipHeaderLeft: Int = ReadTipConfig.time,
        var tipHeaderMiddle: Int = ReadTipConfig.none,
        var tipHeaderRight: Int = ReadTipConfig.battery,
        var tipFooterLeft: Int = ReadTipConfig.chapterTitle,
        var tipFooterMiddle: Int = ReadTipConfig.none,
        var tipFooterRight: Int = ReadTipConfig.pageAndTotal,
        var tipColor: Int = 0,
        var tipDividerColor: Int = -1,
        var headerMode: Int = 0,
        var footerMode: Int = 0
    ) {

        /**
         * 正文颜色。
         *
         * 墨水屏：不再支持在阅读界面单独设置，统一跟随主题。
         * 关键是要跟「背景色」配对：背景本身也可能被主题改成深色，
         * 如果文字色只看白天/夜间开关，就会出现浅底浅字（实测白屏）。
         * 所以这里按背景的明暗反推正文色。
         */
        fun curTextColor(): Int {
            // 注意 getPrimaryTextColor(dark) 的参数语义是「用深色文字」：
            // dark=true 取到 #DE000000（黑），dark=false 取到 #FFFFFFFF（白）。
            // 所以背景是浅色时正好传 true。
            val bg = runCatching { curBgColorInt() }.getOrDefault(bgStrEInk.toColorInt())
            return appCtx.getPrimaryTextColor(io.legado.app.utils.ColorUtils.isColorLight(bg))
        }

        /** 强调色（章节标题、链接等）。墨水屏：统一跟随主题强调色，不再单独设置。 */
        fun curTextAccentColor(): Int =
            runCatching {
                ThemeConfig.getDurConfig(appCtx).accentColor.toColorInt()
            }.getOrDefault(appCtx.accentColor)

        fun setCurStatusIconDark(isDark: Boolean) {
            when {
                AppConfig.isEInkMode -> darkStatusIconEInk = isDark
                AppConfig.isNightTheme -> darkStatusIconNight = isDark
                else -> darkStatusIcon = isDark
            }
        }

        fun curStatusIconDark(): Boolean {
            return when {
                AppConfig.isEInkMode -> darkStatusIconEInk
                AppConfig.isNightTheme -> darkStatusIconNight
                else -> darkStatusIcon
            }
        }


        fun curBgStr(): String {
            // 墨水屏：背景色统一跟随主题，不再单独设置。
            // 注意不能用 R.color.background——它只跟随系统的夜间模式，
            // 与 App 自己的「夜间主题」开关无关。
            return "#${curBgColorInt().hexString}"
        }

        /**
         * 当前主题的背景色（Int）。取不到时回落到原来的墨水屏背景色。
         */
        fun curBgColorInt(): Int {
            return runCatching {
                ThemeConfig.getDurConfig(appCtx).backgroundColor.toColorInt()
            }.getOrDefault(bgStrEInk.toColorInt())
        }

        /**
         * 当前背景类型。墨水屏版固定纯色，恒为 0。
         *
         * 保留该函数是因为调用方（`BaseReadBookActivity`、`ReadMenu`）用它判断
         * 「背景是否为纯色以决定是否描边/跟随页面取色」，语义上仍成立。
         */
        fun curBgType(): Int = 0

        fun curBgDrawable(width: Int, height: Int): Drawable {
            // 墨水屏：背景固定为纯色，图片背景相关逻辑已移除
            val color = runCatching { curBgStr().toColorInt() }.getOrDefault(0xFFFFFFFF.toInt())
            return color.toDrawable()
        }

        /**
         * 清洗背景图残留字段（纯函数，不触碰 `appCtx`，可在 JVM 单测中直接验证）。
         *
         * 墨水屏版固定两套纯色主题，「0 颜色 / 1 assets 图片 / 2 其它图片」三态里的
         * 后两者永不可达，但旧配置文件与外部配置包里可能带着图片路径。读取时统一归零，
         * 避免陈旧路径长期残留并被当作真实配置同步到云端。
         *
         * **必须保留**的字段：
         * - [bgStrEInk]：`curBgColorInt()` 的 `getOrDefault` 回落值，删掉会退化为纯白底
         * - [bgAlpha]：正文背景透明度，仍被 `PageView.upBgAlpha()` 使用
         * - [bg] / `bgMeanColor` 在 `ReadBookConfig` 上，不在本类，与此无关
         */
        fun sanitizeBgFields(): Config = copy(
            bgStr = "",
            bgStrNight = "",
            bgType = 0,
            bgTypeNight = 0,
            bgTypeEInk = 0
        )

        fun toMap() = mapOf(
            "name" to name,
            "bgStr" to bgStr,
            "bgStrNight" to bgStrNight,
            "bgStrEInk" to bgStrEInk,
            "bgAlpha" to bgAlpha,
            "bgType" to bgType,
            "bgTypeNight" to bgTypeNight,
            "bgTypeEInk" to bgTypeEInk,
            "darkStatusIcon" to darkStatusIcon,
            "darkStatusIconNight" to darkStatusIconNight,
            "darkStatusIconEInk" to darkStatusIconEInk,
            "textColor" to textColor,
            "textColorNight" to textColorNight,
            "textColorEInk" to textColorEInk,
            "textAccentColor" to textAccentColor,
            "textAccentColorNight" to textAccentColorNight,
            "textAccentColorEInk" to textAccentColorEInk,
            "textFont" to textFont,
            "textBold" to textBold,
            "textSize" to textSize,
            "letterSpacing" to letterSpacing,
            "lineSpacingExtra" to lineSpacingExtra,
            "paragraphSpacing" to paragraphSpacing,
            "titleMode" to titleMode,
            "titleSize" to titleSize,
            "titleTopSpacing" to titleTopSpacing,
            "titleBottomSpacing" to titleBottomSpacing,
            "paragraphIndent" to paragraphIndent,
            "underlineMode" to underlineMode,
            "paddingBottom" to paddingBottom,
            "paddingLeft" to paddingLeft,
            "paddingRight" to paddingRight,
            "paddingTop" to paddingTop,
            "headerPaddingBottom" to headerPaddingBottom,
            "headerPaddingLeft" to headerPaddingLeft,
            "headerPaddingRight" to headerPaddingRight,
            "headerPaddingTop" to headerPaddingTop,
            "footerPaddingBottom" to footerPaddingBottom,
            "footerPaddingLeft" to footerPaddingLeft,
            "footerPaddingRight" to footerPaddingRight,
            "footerPaddingTop" to footerPaddingTop,
            "showHeaderLine" to showHeaderLine,
            "showFooterLine" to showFooterLine,
            "tipHeaderLeft" to tipHeaderLeft,
            "tipHeaderMiddle" to tipHeaderMiddle,
            "tipHeaderRight" to tipHeaderRight,
            "tipFooterLeft" to tipFooterLeft,
            "tipFooterMiddle" to tipFooterMiddle,
            "tipFooterRight" to tipFooterRight,
            "tipColor" to tipColor,
            "tipDividerColor" to tipDividerColor,
            "headerMode" to headerMode,
            "footerMode" to footerMode
        )

    }

}

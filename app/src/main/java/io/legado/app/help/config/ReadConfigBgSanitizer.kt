package io.legado.app.help.config

/**
 * 阅读排版配置中「背景图」残留字段的清洗规则。
 *
 * ## 背景
 *
 * 墨水屏版固定两套纯色主题——日间白底黑字、夜间黑底白字。图片背景的
 * **入口与渲染路径已全部移除**：
 *
 * - 主题设置页的「背景图片」等 14 项已删除（见 `pref_config_theme.xml` 头部注释）；
 * - 阅读样式对话框无背景图选项；
 * - `BgTextConfigDialog` 的唯一入口 `showBgTextConfig()` 零调用点；
 * - `ReadBookConfig.Config.curBgDrawable()` 只返回纯色；
 * - `setCurBg()` 在墨水屏分支强制 `bgTypeEInk = 0`。
 *
 * 但 `Config` 里仍保留「0 颜色 / 1 assets 图片 / 2 其它图片」的三态字段以兼容旧配置。
 * 旧版自身写出的 `readConfig.json`、以及用户导入的外部配置包，都可能带着早已失效的
 * 图片路径。这些路径会被当作真实配置同步到云端并长期残留。
 *
 * ## 因此
 *
 * 读取旧配置或导入配置包时统一调用 [sanitizeBgFields]，把图片相关字段归为中性值。
 *
 * ## 为什么单独成文件
 *
 * 规则本身是纯函数，与 Android 运行时无关；抽出来便于单测直接验证，
 * 也避免把「数据清洗」这件事藏在 700 多行的配置门面里。
 */
object ReadConfigBgSanitizer {

    /**
     * 清洗背景图残留字段。
     *
     * 清洗项（图片能力已移除，值无意义）：
     * - `bgStr` / `bgStrNight`：白天 / 夜间背景，可能是图片路径或颜色串 → 置空串
     * - `bgType` / `bgTypeNight` / `bgTypeEInk`：背景类型三态 → 归 0（颜色）
     *
     * **不清洗**（仍参与实际渲染，清掉会改变可见行为）：
     * - `bgStrEInk`：`Config.curBgColorInt()` 的 `getOrDefault` 回落值，
     *   清掉会让取不到主题色时退化为纯白底
     * - `bgAlpha`：正文背景透明度，仍被 `PageView.upBgAlpha()` 读取
     *
     * 本方法是**纯函数且幂等**：对已清洗的配置再调用一次，结果不变。
     */
    fun sanitizeBgFields(config: ReadBookConfig.Config): ReadBookConfig.Config = config.copy(
        bgStr = "",
        bgStrNight = "",
        bgType = 0,
        bgTypeNight = 0,
        bgTypeEInk = 0
    )

    /**
     * 这份配置的背景字段是否已干净，用于避免每次读取都无谓重写 `readConfig.json`。
     */
    fun isBgClean(config: ReadBookConfig.Config): Boolean =
        config.bgStr.isEmpty() &&
            config.bgStrNight.isEmpty() &&
            config.bgType == 0 &&
            config.bgTypeNight == 0 &&
            config.bgTypeEInk == 0
}

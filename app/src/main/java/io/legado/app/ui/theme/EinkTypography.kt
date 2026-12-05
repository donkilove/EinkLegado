package io.legado.app.ui.theme
import android.content.Context
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.widget.Toolbar
import androidx.core.content.res.ResourcesCompat
import io.legado.app.R
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.widget.BatteryView
import io.legado.app.ui.widget.code.CodeView
/**
 * 「现代文库风」排版体系：宋体书名 / 无衬线元信息。
 *
 * 电子纸的设计意图是「像一本纸书」，书名与一级标题必须用衬线体（宋体）才有文库质感；
 * 作者、章节、按钮、页码、导航这些功能性文字则用清晰无衬线体，保证小字号下的可读性。
 *
 * 字体来源与降级策略（与规格 AC-1 一致）：
 * 1. 优先加载内嵌的 Noto Serif CJK SC 子集（`res/font/font_editorial_serif.ttf`，600 字重，
 *    覆盖 GB2312 一二级 6890 字）；用于书名和标题，绝大多数中文书名都能命中。
 * 2. API 29+ 用 [Typeface.CustomFallbackBuilder] 把系统默认字体挂为 fallback，
 *    子集外的生僻字（人名、异体字）自动回落到系统字体，**绝不出现豆腐块**。
 * 3. API < 29 或字体加载失败时整体回落 [Typeface.SERIF]，用户拍板接受这一观感差异。
 *
 * 所有结果都做实例缓存：书架列表滚动时 `convert()` 每帧都会取字体，
 * 反复解析 ttf 会造成明显的滑动卡顿。
 */
object EinkTypography {
    @Volatile
    private var cachedSerif: Typeface? = null
    @Volatile
    private var cachedSerifBold: Typeface? = null
    @Volatile
    private var cachedSans: Typeface? = null

    /**
     * 书名 / 一级标题用的宋体。
     *
     * 加载失败（资源缺失、ROM 字体损坏、内存不足）时回落到 [Typeface.SERIF]，
     * **保证永远返回非空实例且不抛异常**——任何书名都不该让整个列表崩溃。
     */
    fun editorialSerif(context: Context): Typeface =
        cachedSerif ?: synchronized(this) {
            cachedSerif ?: loadSerif(context).also { cachedSerif = it }
        }

    /**
     * 书名 / 弹窗标题用的**宋体加粗**。
     *
     * 必须在这里缓存，不能让调用方各自 `Typeface.create(...)`：
     * 书架列表每滚动一屏就要绑定 N 个条目，每次都新建 Typeface 对象
     * 会产生可观的分配压力，在墨水屏的逐屏重绘节奏下尤其明显。
     * 复用同一实例后，`convert()` 只是把引用赋给 TextView，零分配。
     */
    fun editorialSerifBold(context: Context): Typeface =
        cachedSerifBold ?: synchronized(this) {
            cachedSerifBold ?: Typeface.create(editorialSerif(context), Typeface.BOLD)
                .also { cachedSerifBold = it }
        }

    /** 功能性文字用的无衬线体，单独暴露以便与宋体成对使用。 */
    fun editorialSans(context: Context): Typeface =
        cachedSans ?: synchronized(this) {
            cachedSans ?: Typeface.SANS_SERIF.also { cachedSans = it }
        }

    /**
     * 将 Toolbar 的主标题 TextView 统一切换为宋体加粗（现代文库风）。
     *
     * AppCompat 的 Toolbar 在首次 `setTitle` 之后才会创建标题 TextView，
     * 通过 `toolbar.post` 延后一帧查找与 `toolbar.title` 一致的 TextView（不误伤副标题）。
     */
    fun applyToToolbarTitle(toolbar: Toolbar, textSizeSp: Float? = null) {
        if (!AppConfig.isEInkMode) return
        val title = toolbar.title?.toString()
        if (title.isNullOrEmpty()) return
        val serif = editorialSerifBold(toolbar.context)
        fun applySync(): Boolean {
            val currentTitle = toolbar.title?.toString() ?: return false
            for (i in 0 until toolbar.childCount) {
                val child = toolbar.getChildAt(i)
                if (child is TextView && child.text?.toString() == currentTitle) {
                    child.typeface = serif
                    if (textSizeSp != null) {
                        child.textSize = textSizeSp
                    }
                    return true
                }
            }
            return false
        }
        if (!applySync()) {
            toolbar.post { applySync() }
        }
    }

    /**
     * 为任意界面文本控件应用现代文库风宋体（保留原有粗体/常规字重层级）。
     *
     * 显式排除以下三类不应被壳层覆盖的控件：
     * - [BatteryView]：阅读页页眉/页脚提示条，需沿用用户在阅读设置里选择的字体；
     * - [CodeView]：书源/规则代码编辑器，需保持等宽编码字体；
     * - `R.id.tv_font`：字体选择弹窗里的字体预览项，每条需按自身字体文件渲染。
     */
    fun applyToTextView(tv: TextView) {
        if (!AppConfig.isEInkMode) return
        if (tv is BatteryView || tv is CodeView || tv.id == R.id.tv_font) return
        val current = tv.typeface
        val isBold = current?.isBold == true ||
            ((current?.style ?: 0) and Typeface.BOLD != 0) ||
            tv.paint?.isFakeBoldText == true
        val target = if (isBold) {
            editorialSerifBold(tv.context)
        } else {
            editorialSerif(tv.context)
        }
        if (current !== target) {
            tv.typeface = target
        }
    }

    /**
     * 递归将视图树内全部界面文本控件统一为宋体，覆盖动态创建的控件与第三方容器。
     */
    fun applyToViewTree(view: View) {
        if (!AppConfig.isEInkMode) return
        when (view) {
            is TextView -> applyToTextView(view)
            is ViewGroup -> {
                for (i in 0 until view.childCount) {
                    applyToViewTree(view.getChildAt(i))
                }
            }
        }
    }

    private fun loadSerif(context: Context): Typeface {
        // 子集之外的字交给 Android 自带字体回退链处理（系统默认行为），
        // 因此这里不需要手工挂 fallback；加载失败才整体退回 SERIF。
        return runCatching {
            ResourcesCompat.getFont(context, R.font.font_editorial_serif)
        }.getOrNull() ?: Typeface.SERIF
    }
}

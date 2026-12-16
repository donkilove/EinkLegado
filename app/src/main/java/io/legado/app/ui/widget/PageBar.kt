package io.legado.app.ui.widget

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import io.legado.app.lib.theme.bottomBackground
import io.legado.app.lib.theme.getPrimaryTextColor
import io.legado.app.ui.theme.EinkTypography
import io.legado.app.utils.ColorUtils

/**
 * 翻页栏：电子纸上用翻页代替滚动。
 *
 * 三个元素：上一页 / 页码信息 / 下一页。到达首尾时对应按钮置灰不可点。
 *
 * 颜色跟随主题（日间白底黑字、夜间黑底白字）。原先这里写死 Color.WHITE / Color.BLACK，
 * 夜间主题下就变成深色列表里嵌一条白色横条。
 */
@SuppressLint("ViewConstructor")
class PageBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private val tvPrev: TextView
    private val tvInfo: TextView
    private val tvNext: TextView

    /** 参数为 -1（上一页）或 +1（下一页） */
    var onPageChange: ((Int) -> Unit)? = null

    /**
     * 是否显示左右翻页按钮。
     *
     * 用户 2026-12-16 决定：**全应用一律不显示**「上一页 / 下一页」按钮，
     * 翻页只靠左右滑动或底部跳转箭头。保留该属性是为了让既有的
     * `showButtons = false` 调用点与断言（`AboutPagerTest`）继续成立。
     */
    var showButtons: Boolean = false
        set(value) {
            field = value
            tvPrev.isVisible = value
            tvNext.isVisible = value
        }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12), dp(4), dp(12), dp(4))

        val bgColor = context.bottomBackground
        // 线性混色：线条与文字都按**自身背景**的明暗取，而不是全局 primaryTextColor。
        // 后者由 isDarkTheme 决定，而 isDarkTheme 实际判断的是「主色是否偏亮」，
        // 与本栏背景不是同一个量；主色偏暗时会取到白色，
        // 于是浅色翻页栏上出现白线白字、内容整体消失。
        val ink = context.getPrimaryTextColor(ColorUtils.isColorLight(bgColor))
        // 顶部 1dp 细分隔线：把翻页栏与列表首项在视觉上分开，避免内容「粘」在一起。
        // 用两层叠加实现——底层为线条色，顶层内缩 1dp 露出，等价于 layer-list，
        // 这样不必为一条线新增 drawable 资源。
        setBackground(
            LayerDrawable(
                arrayOf(
                    GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        setColor(ink)
                    },
                    GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        setColor(bgColor)
                    }
                )
            ).apply {
                // 规格要求 0.5dp 细分隔线。直接取 1px 而不是 dp(0.5) 取整：
                // 在 xhdpi(2x) 上 0.5dp = 1px，但 dp() 走 toInt() 会把 0.5*2=1.0 保留为 1，
                // 而 dp(1)=2px 会让线偏粗。这里显式取 max(1, 0.5dp 换算结果)，
                // 既保证低密度屏至少 1px 可见，又不在高密度屏上画成 2px 粗线。
                val hairline = (0.5f * resources.displayMetrics.density).toInt().coerceAtLeast(1)
                setLayerInset(1, 0, hairline, 0, 0)
            }
        )

        // 正文色直接复用按背景算出的墨色，保证任何一套主题下都有足够对比度
        val textColor = ink
        val disabledColor = ColorUtils.withAlpha(textColor, 0.4f)

        tvPrev = createButton("‹ 上一页", textColor, disabledColor)
        tvInfo = TextView(context).apply {
            gravity = Gravity.CENTER
            textSize = 14f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(6), 0, dp(6))
            setTextColor(textColor)
            typeface = EinkTypography.editorialSerif(context)
            // 等宽数字：页码在 9→10、99→100 变化时不会左右跳动
            fontFeatureSettings = "tnum"
        }
        tvNext = createButton("下一页 ›", textColor, disabledColor)

        // 属性初始化不经过 setter，这里按默认值补一次显隐（默认 false = 不显示按钮）
        tvPrev.isVisible = showButtons
        tvNext.isVisible = showButtons

        // 按钮宽度随文字自适应，避免窄屏下挤压中间的页码信息
        addView(
            tvPrev,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT)
        )
        addView(
            tvInfo,
            LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
        )
        addView(
            tvNext,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.MATCH_PARENT)
        )

        tvPrev.setOnClickListener { if (tvPrev.isEnabled) onPageChange?.invoke(-1) }
        tvNext.setOnClickListener { if (tvNext.isEnabled) onPageChange?.invoke(1) }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun createButton(text: String, color: Int, disabledColor: Int): TextView =
        TextView(context).apply {
            this.text = text
            gravity = Gravity.CENTER
            textSize = 15f
            setTextColor(color)
            typeface = EinkTypography.editorialSerif(context)
            setPadding(dp(8), dp(10), dp(8), dp(10))
            isClickable = true
            isFocusable = true
            // 置灰色随主题走，避免深色主题下用固定的浅灰
            tag = disabledColor
        }

    /**
     * @param page 当前页，从 0 开始
     * @param pageCount 总页数（至少 1）
     * @param total 总条目数
     * @param itemName 条目单位，如「条」
     */
    fun update(page: Int, pageCount: Int, total: Int, itemName: String = "条") {
        this.visibility = if (pageCount <= 1) View.GONE else View.VISIBLE
        if (pageCount <= 1) return
        tvInfo.text = "${page + 1} / $pageCount · 共 $total $itemName"
        setButtonEnabled(tvPrev, page > 0)
        setButtonEnabled(tvNext, page < pageCount - 1)
    }

    private fun setButtonEnabled(button: TextView, enabled: Boolean) {
        button.isEnabled = enabled
        // 与 init 中同一套墨色算法：按本栏背景明暗取，避免全局 isDarkTheme 误判
        val normalColor = context.getPrimaryTextColor(
            ColorUtils.isColorLight(context.bottomBackground)
        )
        val disabledColor = button.tag as? Int ?: ColorUtils.withAlpha(normalColor, 0.4f)
        button.setTextColor(if (enabled) normalColor else disabledColor)
    }

    /** 用于隐藏整条翻页栏（例如空列表） */
    fun hide() {
        isVisible = false
    }

    /**
     * 离线精准测量翻页栏显示后的真实高度（即使当前为 GONE 或文案为空）。
     * 避免先闪显翻页栏，又避免空文案导致测量高度偏小几个像素。
     */
    fun measureExpectedHeight(maxWidth: Int): Int {
        if (isVisible && height > 0 && !tvInfo.text.isNullOrEmpty()) return height
        val prevText = tvInfo.text
        if (prevText.isNullOrEmpty()) {
            tvInfo.text = "1 / 2 · 共 10 项"
        }
        val lpHeight = layoutParams?.height ?: LayoutParams.WRAP_CONTENT
        val hSpec = if (lpHeight > 0) {
            MeasureSpec.makeMeasureSpec(lpHeight, MeasureSpec.EXACTLY)
        } else {
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        }
        val wSpec = MeasureSpec.makeMeasureSpec(maxWidth.coerceAtLeast(1), MeasureSpec.EXACTLY)
        measure(wSpec, hSpec)
        val measured = measuredHeight
        if (prevText.isNullOrEmpty()) {
            tvInfo.text = prevText
        }
        return measured
    }
}

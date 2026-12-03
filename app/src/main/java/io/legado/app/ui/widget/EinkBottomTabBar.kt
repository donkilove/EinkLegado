package io.legado.app.ui.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.Gravity
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import io.legado.app.databinding.ViewNavigationBadgeBinding
import io.legado.app.lib.theme.bottomBackground
import io.legado.app.lib.theme.getPrimaryTextColor
import io.legado.app.lib.theme.getSecondaryTextColor
import io.legado.app.ui.theme.EinkTypography
import io.legado.app.ui.widget.text.BadgeView
import io.legado.app.utils.ColorUtils

/**
 * 「现代文库风」纯文字底栏。
 *
 * 为什么不用 Material `BottomNavigationView`：
 * 它会强制为每一项预留 24dp 图标区，即便 `labelVisibilityMode=unlabeled` 也压不下高度，
 * 且选中态是 Material 的反色胶囊 + 水波纹，与「极简纸书」的 1dp 定界语言完全冲突；
 * 想在上面画 2dp 纯黑下划线需要大量反射式覆盖测量与绘制，维护成本远高于自绘。
 *
 * 因此这里改用自绘 `LinearLayout`：
 * - 顶部 1dp 通栏实线（由外层 `bg_eink_border_top` 或本类背景承担）；
 * - 各项 `weight=1` 均分，纯文字居中，无图标、无水波纹、无切换动画；
 * - 选中项加粗 + 文字下方 2dp 实线下划线，未选中用次级文字色。
 *
 * 墨色取自底栏**自身背景**的明暗（见 [cachedInkColor]），而非全局 `isDarkTheme`，
 * 避免用户自定义主题后出现白底白线导致整条底栏消失。
 *
 * 路由仍然完全走 [io.legado.app.ui.main.MainTabRouter]，本类只负责「显示哪些项」与「报告点了哪一项」，
 * 不持有任何页面索引概念，避免与 ViewPager 的页序耦合。
 */
class EinkBottomTabBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    /** 一个底栏条目：`id` 是 [io.legado.app.ui.main.MainTabRouter] 的逻辑页 id。 */
    data class Item(val id: Int, val title: String)

    /** 当前选中的逻辑页 id；没有选中时为 [NO_ID]。 */
    var selectedItemId: Int = NO_ID
        private set

    /**
     * 线条与选中文字的墨色。
     *
     * **不直接用 `context.primaryTextColor`**：那个值由全局 `isDarkTheme` 决定，
     * 与底栏自身背景的明暗可能不一致（主题色被用户自定义后尤其明显），
     * 结果就是白底画白线，整条底栏的定界线与下划线全部消失。
     *
     * 参数语义务必注意：[getPrimaryTextColor] 的形参名叫 `dark`，但它实际决定的是
     * 「是否使用深色文字」——传 `true` 得到 `md_light_primary_text`（#DE000000 深字，
     * 用于浅背景），传 `false` 得到 `md_dark_primary_text`（#FFFFFFFF 白字，用于深背景）。
     * 形参名与语义相反，一旦按字面理解就会写反，产生「白底画白线」这种
     * 只有真渲染才看得见的缺陷。
     */
    /**
     * 缓存的墨色。背景变化时由 [refreshIfReady] 重新计算。
     *
     * 不能写成 `get()` 计算属性：`onDraw` 每帧都会读它，
     * 而计算过程包含 `isColorLight`（亮度运算）与 `ContextCompat.getColor`（资源查找），
     * 在墨水屏的逐帧重绘场景下是无谓开销。
     */
    private var cachedInkColor: Int = Color.BLACK

    /**
     * 重算墨色。背景明暗决定用深字还是浅字。
     *
     * 参数语义务必注意：[getPrimaryTextColor] 的形参名叫 `dark`，
     * 但它实际决定的是「是否使用深色文字」——传 `true` 得到
     * `md_light_primary_text`（#DE000000 深字，用于浅背景），
     * 传 `false` 得到 `md_dark_primary_text`（#FFFFFFFF 白字，用于深背景）。
     * 形参名与语义相反，按字面理解就会写反，产生「白底画白线」这种
     * 只有真渲染才看得见的缺陷。
     */
    private fun computeInkColor(): Int =
        if (ColorUtils.isColorLight(effectiveBackgroundColor())) {
            // 浅背景 → 要深字：传 true（对应 md_light_primary_text 深色）
            context.getPrimaryTextColor(true)
        } else {
            // 深背景 → 要浅字：传 false（对应 md_dark_primary_text 白色）
            context.getPrimaryTextColor(false)
        }

    /**
     * 实际生效的背景色。
     *
     * 直接从当前 background drawable 取色：`setBackgroundColor(WHITE)` 内部会转调
     * `setBackground(ColorDrawable)`，若单独缓存颜色字段会被这一次调用覆盖成透明，
     * 导致判断失效。直接读 drawable 没有这条覆盖链，任何设置路径都准确。
     *
     * 当背景是 drawable（如 `MainActivity` 设置的 `bg_eink_border_top`）时无法直接取色，
     * 退回 `context.bottomBackground`。这是**正确**的而非退让：
     * `bottomBackground` 的默认值就是 `ThemeUtils.resolveColor(context, android.R.attr.colorBackground)`，
     * 与 `bg_eink_border_top` 内部使用的 `?android:attr/colorBackground` 同源，两者在本应用里恒等。
     */
    private fun effectiveBackgroundColor(): Int {
        val bg = background
        if (bg is ColorDrawable) return bg.color
        return context.bottomBackground
    }

    /** 点击回调，只在**切换到不同项**时触发（重复点击同项不回调，交由上层做 reselect 语义）。 */
    var onItemSelected: ((Item) -> Unit)? = null

    /** 重复点击已选中项的回调，对应原先 `OnNavigationItemReselectedListener` 的「回到顶部/回根页」。 */
    var onItemReselected: ((Item) -> Unit)? = null

    /**
     * 底栏条目。
     *
     * 用 `by lazy` 而不是直接初始化：父类 `View` 的构造过程会回调本类重写的
     * `setBackground()`，那一刻 Kotlin 的字段初始化尚未执行，
     * 直接写成 `= mutableListOf()` 会得到 null 并在 inflate 时抛 NPE
     * （表现为应用启动即 InflateException 闪退）。lazy 保证任何访问时机都拿到实例。
     */
    private val items: MutableList<Item> by lazy { mutableListOf() }

    /** 选中项下划线画笔，2dp 实线，颜色随主题。用 lazy 规避构造期回调访问。 */
    private val indicatorPaint: Paint by lazy {
        Paint().apply {
            isAntiAlias = true
            style = Paint.Style.FILL
        }
    }

    /**
     * 构造是否已完成。
     *
     * 父类 `View` 的构造过程会回调 `setBackground` 等重写方法，
     * 那时本类的字段尚未初始化、子 View 也还没建好，任何刷新逻辑都会崩。
     * 用一个显式标志把「构造期回调」与「真实设置背景」隔离开，
     * 这是 View 子类的通用防护写法，比在每个重写里散落判空更可靠。
     */
    private var constructionDone = false

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        // 纯文字底栏不需要 Material 的 elevation 阴影
        elevation = 0f
        isBaselineAligned = false
        // 关键：ViewGroup 默认 willNotDraw = true，框架会跳过 onDraw()。
        // 不显式关掉这个标志，本类重写的 onDraw 永远不执行——
        // 表现为顶部 1dp 通栏线与选中项 2dp 下划线在屏幕上完全不出现，
        // 而所有 View 属性检查（visibility、颜色、选中态）都正常，极难发现。
        setWillNotDraw(false)
        // init 结束即构造完成，此后 setBackground 系列才允许触发刷新
        constructionDone = true
        // 按初始背景算一次墨色，供后续 onDraw / 文字着色直接读取
        cachedInkColor = computeInkColor()
    }

    /**
     * 重建全部条目。每次调用都完全重建，因为底栏项数会随「界面设置」开关变化，
     * 复用旧 View 反而容易残留错误的下划线位置。
     */
    fun setItems(newItems: List<Item>) {
        items.clear()
        items.addAll(newItems)
        removeAllViews()
        newItems.forEachIndexed { index, item ->
            val tab = createTab(item, index)
            addView(
                tab,
                LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
            )
        }
        // 项数变化后，若原选中项还在就保持，否则落到第一项
        if (items.none { it.id == selectedItemId }) {
            selectedItemId = items.firstOrNull()?.id ?: NO_ID
        }
        applySelectedState()
        requestLayout()
        invalidate()
    }

    /** 切换选中项。传入不存在的 id 时不崩溃，只是不高亮任何一项。 */
    fun setSelected(id: Int) {
        if (selectedItemId == id) return
        selectedItemId = id
        applySelectedState()
        invalidate()
    }

    /** 当前渲染出的条目 id 列表，供测试与上层核对路由一致性。 */
    fun visibleItemIds(): List<Int> = items.map { it.id }

    /**
     * 在指定索引的条目上挂未读徽章。
     *
     * 保留与旧 `ThemeBottomNavigationVIew.addBadgeView` 相同的签名，
     * 这样 `MainActivity` 的未读数显示逻辑一行都不用改。
     *
     * **必须叠加而不是追加**：徽章布局 `view_navigation_badge.xml` 的根是
     * `FrameLayout` + `match_parent` + `18dp` 高。若像旧实现那样直接 `addView` 到
     * 竖向 LinearLayout 的 Tab 里，它会独占一整行把 46dp 的紧凑底栏撑高、并把文字挤偏。
     * 这里改用 FrameLayout 容器叠放，徽章浮在文字上层，不参与版面高度。
     */
    fun addBadgeView(index: Int): BadgeView? {
        val tab = getChildAt(index) as? ViewGroup ?: return null
        val badgeBinding = ViewNavigationBadgeBinding.inflate(LayoutInflater.from(context))
        val badgeRoot = badgeBinding.root
        // 以叠加方式添加：FrameLayout 的子 View 不会撑开兄弟节点的高度
        if (tab is FrameLayout) {
            tab.addView(
                badgeRoot,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.CENTER_HORIZONTAL
                )
            )
        } else {
            // 兜底：理论不可达，保留旧行为但不影响编译
            tab.addView(badgeRoot)
        }
        return badgeBinding.viewBadge
    }

    private fun createTab(item: Item, index: Int): FrameLayout {
        // 用 FrameLayout 而不是 LinearLayout：
        // 纯文字底栏只需要「文字居中」+「徽章浮在右上」两层叠放，
        // FrameLayout 天然支持叠放，避免徽章把底栏撑高。
        val tab = FrameLayout(context).apply {
            isClickable = true
            isFocusable = true
            setPadding(0, dp(6), 0, dp(6))
            layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, 1f)
            // 零水波纹红线：这里刻意不设 selectableItemBackground
            setOnClickListener { handleClick(index) }
        }

        val label = TextView(context).apply {
            text = item.title
            gravity = Gravity.CENTER
            textSize = 15f
            includeFontPadding = false
            setPadding(0, 0, 0, 0)
            // 初始色随后由 applySelectedState() 按底栏背景明暗统一刷新
            setTextColor(cachedInkColor)
        }
        tab.addView(
            label,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )
        return tab
    }

    private fun handleClick(index: Int) {
        val item = items.getOrNull(index) ?: return
        if (item.id == selectedItemId) {
            onItemReselected?.invoke(item)
        } else {
            selectedItemId = item.id
            applySelectedState()
            invalidate()
            onItemSelected?.invoke(item)
        }
    }

    /**
     * 逐个 item 刷新文字字重与颜色。
     * 选中项用内嵌宋体加粗（文库风格的重点表达），未选中用次级文字色降低噪音。
     */
    private fun applySelectedState() {
        val light = ColorUtils.isColorLight(effectiveBackgroundColor())
        // 与 cachedInkColor 同一套语义：浅背景要深字（传 true），深背景要浅字（传 false）
        val primary = context.getPrimaryTextColor(light)
        val secondary = context.getSecondaryTextColor(light)
        for (i in 0 until childCount) {
            val tab = getChildAt(i) as? ViewGroup ?: continue
            // Tab 是 FrameLayout，里面可能同时有文字与徽章两层。
            // 按类型找 TextView，而不是假设它一定在 child(0)——
            // 徽章一旦挂上，索引就不稳定了。
            val label = (0 until tab.childCount)
                .map { tab.getChildAt(it) }
                .filterIsInstance<TextView>()
                .firstOrNull { it !is BadgeView } ?: continue
            val item = items.getOrNull(i) ?: continue
            val isSelected = item.id == selectedItemId
            label.setTextColor(if (isSelected) primary else secondary)
            // 用缓存实例，避免选中态切换时反复 Typeface.create
            label.typeface = if (isSelected) {
                EinkTypography.editorialSerifBold(context)
            } else {
                EinkTypography.editorialSerif(context)
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val ink = cachedInkColor
        indicatorPaint.color = ink
        // 顶部 1dp 通栏实线。
        //
        // 注意与外部背景的协作：`MainActivity` 在墨水屏下会调用
        // `setBackgroundResource(R.drawable.bg_eink_border_top)`，那本身就是一个
        // 「1dp primaryText 顶线 + 背景色」的 layer-list。若这里再画一条，
        // 会与背景 drawable 的顶线重叠成 2dp 粗线，视觉上偏重。
        // 因此仅在**没有设置背景 drawable** 时由本类自绘；
        // 有 drawable（含 bg_eink_border_top）时交给它画，避免重复。
        val hasBackgroundDrawable = background != null && background !is ColorDrawable
        if (!hasBackgroundDrawable) {
            val lineHeight = dp(1).coerceAtLeast(1)
            canvas.drawRect(0f, 0f, width.toFloat(), lineHeight.toFloat(), indicatorPaint)
        }

        // 选中项下方的 2dp 下划线
        val selectedIndex = items.indexOfFirst { it.id == selectedItemId }
        if (selectedIndex < 0 || selectedIndex >= childCount) return
        val tab = getChildAt(selectedIndex)
        if (tab.width == 0) return
        val underlineH = dp(2).coerceAtLeast(1)
        val half = tab.width * 0.28f
        val cx = tab.left + tab.width / 2f
        canvas.drawRect(
            cx - half,
            height - underlineH.toFloat(),
            cx + half,
            height.toFloat(),
            indicatorPaint
        )
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    override fun setBackground(background: Drawable?) {
        super.setBackground(background)
        refreshIfReady()
    }

    override fun setBackgroundColor(color: Int) {
        super.setBackgroundColor(color)
        refreshIfReady()
    }

    override fun setBackgroundResource(resId: Int) {
        super.setBackgroundResource(resId)
        refreshIfReady()
    }

    /** 背景变化后按新背景明暗重算线条与文字色；构造期直接跳过。 */
    private fun refreshIfReady() {
        if (!constructionDone) return
        // 背景变了，墨色要重算，否则会沿用旧背景的对比色（浅底白线）
        cachedInkColor = computeInkColor()
        if (items.isNotEmpty()) {
            applySelectedState()
        }
        invalidate()
    }

    companion object {
        const val NO_ID = -1
    }
}

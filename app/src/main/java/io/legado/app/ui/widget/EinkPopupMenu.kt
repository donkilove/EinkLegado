package io.legado.app.ui.widget

import android.app.Activity
import android.content.ContextWrapper
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.MenuRes
import androidx.appcompat.widget.AppCompatImageView
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.children
import io.legado.app.R
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.theme.backgroundColor
import io.legado.app.lib.theme.getPrimaryTextColor
import io.legado.app.lib.theme.primaryTextColor
import io.legado.app.ui.theme.EinkTypography
import io.legado.app.utils.ColorUtils

/**
 * 墨水屏无动画弹出菜单：同窗口 Overlay 瞬现、瞬隐，不走系统 `PopupWindow` 展开过渡动画。
 *
 * 与 `TitleBar.showEInkMenu` 保持同一套视觉与交互模型，并支持按锚点位置自动贴靠与边界防裁切。
 */
object EinkPopupMenu {

    internal const val OVERLAY_TAG = "eink_popup_menu_overlay"

    fun show(
        anchor: View,
        @MenuRes menuRes: Int,
        onPrepare: ((Menu) -> Unit)? = null,
        onItemClick: (MenuItem) -> Boolean
    ) {
        val popup = PopupMenu(anchor.context, anchor)
        popup.inflate(menuRes)
        onPrepare?.invoke(popup.menu)
        if (!AppConfig.isEInkMode) {
            popup.setOnMenuItemClickListener { onItemClick(it) }
            popup.show()
            return
        }
        showMenu(anchor, popup.menu, fallbackPopup = popup, onItemClick = onItemClick)
    }

    /**
     * 以已有 [Menu] 实例展示墨水屏无动画菜单（供 `SelectActionBar`、`TitleBar` 子菜单与溢出菜单复用）。
     */
    fun show(
        anchor: View,
        menu: Menu,
        fallbackPopup: PopupMenu? = null,
        itemFilter: ((MenuItem) -> Boolean)? = null,
        onItemClick: (MenuItem) -> Boolean
    ) {
        if (!AppConfig.isEInkMode) {
            fallbackPopup?.show()
            return
        }
        showMenu(anchor, menu, fallbackPopup, itemFilter, onItemClick)
    }

    private fun showMenu(
        anchor: View,
        menu: Menu,
        fallbackPopup: PopupMenu?,
        itemFilter: ((MenuItem) -> Boolean)? = null,
        onItemClick: (MenuItem) -> Boolean
    ) {
        val act = findActivity(anchor)
        val root = act?.findViewById<ViewGroup>(android.R.id.content)
        if (root == null) {
            fallbackPopup?.setOnMenuItemClickListener { onItemClick(it) }
            fallbackPopup?.show()
            return
        }
        dismiss(root)

        val visibleItems = menu.children
            .filter { it.isVisible && (itemFilter == null || itemFilter(it)) }
            .toList()
        if (visibleItems.isEmpty()) return

        val context = anchor.context
        val density = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        val textColor = context.getPrimaryTextColor(
            ColorUtils.isColorLight(context.backgroundColor)
        )

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(4))
        }

        visibleItems.forEach { item ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(12), dp(24), dp(12))
                isClickable = true
                setOnClickListener {
                    dismiss(root)
                    onItemClick(item)
                }
            }
            item.icon?.let { icon ->
                val iv = AppCompatImageView(context).apply {
                    setImageDrawable(icon)
                    imageTintList = ColorStateList.valueOf(textColor)
                }
                row.addView(
                    iv,
                    LinearLayout.LayoutParams(dp(20), dp(20)).apply {
                        marginEnd = dp(12)
                    }
                )
            }
            val label = if (item.isCheckable && item.isChecked) {
                "✓ ${item.title}"
            } else {
                item.title
            }
            row.addView(TextView(context).apply {
                text = label
                setTextColor(textColor)
                textSize = 15f
                typeface = EinkTypography.editorialSerif(context)
            })
            card.addView(row)
        }

        val menuBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(context.backgroundColor)
            setStroke(dp(1).coerceAtLeast(1), textColor)
            // 圆角 3dp：与搜索框（3dp）、弹窗按钮（2dp）收敛到同一档细微圆角
            cornerRadius = dp(3).toFloat()
        }

        val container = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            background = menuBg
            elevation = 0f
            addView(
                card,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
            )
        }

        val overlay = FrameLayout(context).apply {
            tag = OVERLAY_TAG
            setBackgroundColor(Color.TRANSPARENT)
            isClickable = true
            isFocusable = true
            setOnClickListener { dismiss(root) }
        }

        val rootLoc = IntArray(2)
        val anchorLoc = IntArray(2)
        root.getLocationOnScreen(rootLoc)
        anchor.getLocationOnScreen(anchorLoc)

        val rootW = root.width.coerceAtLeast(context.resources.displayMetrics.widthPixels)
        val rootH = root.height.coerceAtLeast(context.resources.displayMetrics.heightPixels)
        val margin = dp(8)
        val maxH = (rootH - margin * 2).coerceAtLeast(dp(120))

        container.measure(
            View.MeasureSpec.makeMeasureSpec(rootW - margin * 2, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(maxH, View.MeasureSpec.AT_MOST)
        )
        val cardW = container.measuredWidth
        val cardH = container.measuredHeight.coerceAtMost(maxH)

        val relLeft = anchorLoc[0] - rootLoc[0]
        val relTop = anchorLoc[1] - rootLoc[1]
        val relBottom = relTop + anchor.height

        val x = relLeft.coerceIn(margin, (rootW - cardW - margin).coerceAtLeast(margin))
        val y = if (relBottom + cardH + margin <= rootH) {
            relBottom
        } else {
            (relTop - cardH).coerceAtLeast(margin)
        }

        overlay.addView(
            container,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                cardH
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                leftMargin = x
                topMargin = y
            }
        )
        root.addView(
            overlay,
            ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
    }

    fun dismiss(root: ViewGroup) {
        root.findViewWithTag<View>(OVERLAY_TAG)?.let { root.removeView(it) }
    }

    private fun findActivity(view: View): Activity? {
        var ctx = view.context
        while (ctx is ContextWrapper) {
            if (ctx is Activity) return ctx
            ctx = ctx.baseContext
        }
        return null
    }
}

package io.legado.app.utils

import android.app.Activity
import android.app.Dialog
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
import androidx.core.view.forEach
import androidx.fragment.app.DialogFragment
import io.legado.app.R
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.theme.Selector
import io.legado.app.lib.theme.ThemeStore
import io.legado.app.lib.theme.accentColor
import io.legado.app.lib.theme.backgroundColor
import io.legado.app.lib.theme.filletBackground
import io.legado.app.lib.theme.getPrimaryTextColor
import io.legado.app.lib.theme.primaryTextColor
import io.legado.app.ui.theme.EinkTypography
import io.legado.app.utils.ColorUtils
import splitties.systemservices.windowManager

fun AlertDialog.applyTint(): AlertDialog {
    window?.let { w ->
        w.setBackgroundDrawable(context.filletBackground)
        if (AppConfig.isEInkMode) {
            w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            val attr = w.attributes
            attr.dimAmount = 0f
            attr.windowAnimations = R.style.Style_NoAnimation
            w.attributes = attr
        }
    }
    if (AppConfig.isEInkMode) {
        // 墨水屏：全弹窗正文/列表/输入/按钮统一走宋体，并保留标题加粗与主次按钮层级
        window?.decorView?.let { EinkTypography.applyToViewTree(it) }
        // 墨水屏：标题换宋体加粗，与列表页的书名保持同一套排版语言
        applyEditorialTitle()
        // 主次按钮分层：主按钮实心反色，次按钮白底细框
        applyEditorialButtons()
    } else {
        val colorStateList = Selector.colorBuild()
            .setDefaultColor(ThemeStore.accentColor(context))
            .setPressedColor(ColorUtils.darkenColor(ThemeStore.accentColor(context)))
            .create()
        if (getButton(AlertDialog.BUTTON_NEGATIVE) != null) {
            getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(colorStateList)
        }
        if (getButton(AlertDialog.BUTTON_POSITIVE) != null) {
            getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(colorStateList)
        }
        if (getButton(AlertDialog.BUTTON_NEUTRAL) != null) {
            getButton(AlertDialog.BUTTON_NEUTRAL).setTextColor(colorStateList)
        }
    }
    window?.decorView?.post {
        listView?.forEach {
            it.applyTint(context.accentColor)
        }
    }
    return this
}

/**
 * 弹窗标题改用宋体加粗。
 *
 * alertTitle 是 AppCompat 内部固定 id，遍历 decorView 找到它即可，
 * 不需要自定义布局，也不会影响任何既有弹窗的构建路径。
 */
private fun AlertDialog.applyEditorialTitle() {
    val titleView = window?.decorView?.findViewById<TextView>(
        androidx.appcompat.R.id.alertTitle
    ) ?: return
    titleView.typeface = EinkTypography.editorialSerifBold(context)
}

/**
 * 弹窗按钮主次分层（现代文库风）。
 *
 * - 确认按钮（POSITIVE）实心 primaryText 底 + 反色文字，成为页面上唯一的实心块；
 * - 取消 / 中性的按钮白底 + 1dp 细框 + 正文字色，退为次要层级。
 *
 * 二者都不加水波纹、不加 elevation，与全应用零动画约束一致。
 */
private fun AlertDialog.applyEditorialButtons() {
    val density = context.resources.displayMetrics.density
    fun dp(v: Int) = (v * density).toInt()

    getButton(AlertDialog.BUTTON_POSITIVE)?.let { btn ->
        btn.background = ResourcesCompat.getDrawable(
            context.resources,
            R.drawable.bg_eink_button_primary,
            context.theme
        )
        btn.setTextColor(context.backgroundColor)
        btn.setPadding(dp(16), dp(6), dp(16), dp(6))
        btn.minWidth = dp(56)
        btn.minHeight = dp(32)
        (btn.layoutParams as? ViewGroup.MarginLayoutParams)?.marginStart = dp(8)
    }
    for (which in intArrayOf(AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL)) {
        getButton(which)?.let { btn ->
            btn.background = ResourcesCompat.getDrawable(
                context.resources,
                R.drawable.bg_eink_button_outline,
                context.theme
            )
            // 次按钮底色是 @color/background，文字色必须按**弹窗背景**明暗取，
            // 不能直接用 primaryTextColor（它由 isDarkTheme 决定，而 isDarkTheme
            // 判断的是主色亮度，与本弹窗背景无关，主色偏暗时会取到白色造成白底白字）。
            btn.setTextColor(
                context.getPrimaryTextColor(ColorUtils.isColorLight(context.backgroundColor))
            )
            btn.setPadding(dp(16), dp(6), dp(16), dp(6))
            btn.minWidth = dp(56)
            btn.minHeight = dp(32)
            (btn.layoutParams as? ViewGroup.MarginLayoutParams)?.marginStart = dp(8)
        }
    }
}

fun AlertDialog.requestInputMethod() {
    window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
}

fun DialogFragment.setLayout(widthMix: Float, heightMix: Float) {
    dialog?.setLayout(widthMix, heightMix)
}

fun Dialog.setLayout(widthMix: Float, heightMix: Float) {
    val dm = context.windowManager.windowSize
    window?.setLayout(
        (dm.widthPixels * widthMix).toInt(),
        (dm.heightPixels * heightMix).toInt()
    )
}

fun DialogFragment.setLayout(width: Int, heightMix: Float) {
    dialog?.setLayout(width, heightMix)
}

fun Dialog.setLayout(width: Int, heightMix: Float) {
    val dm = context.windowManager.windowSize
    window?.setLayout(
        width,
        (dm.heightPixels * heightMix).toInt()
    )
}

fun DialogFragment.setLayout(widthMix: Float, height: Int) {
    dialog?.setLayout(widthMix, height)
}

fun Dialog.setLayout(widthMix: Float, height: Int) {
    val dm = context.windowManager.windowSize
    window?.setLayout(
        (dm.widthPixels * widthMix).toInt(),
        height
    )
}

fun DialogFragment.setLayout(width: Int, height: Int) {
    dialog?.setLayout(width, height)
}

fun Dialog.setLayout(width: Int, height: Int) {
    window?.setLayout(width, height)
}

fun Dialog.toggleSystemBar(show: Boolean) {
    window?.let { window ->
        WindowCompat.getInsetsController(window, window.decorView).run {
            if (show) {
                show(WindowInsetsCompat.Type.systemBars())
                window.clearFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
            } else {
                hide(WindowInsetsCompat.Type.systemBars())
                systemBarsBehavior = BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS)
            }
        }
    }
}

fun Dialog.keepScreenOn(on: Boolean) {
    window?.let { window ->
        val isScreenOn =
            (window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0
        if (on == isScreenOn) return
        if (on) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}

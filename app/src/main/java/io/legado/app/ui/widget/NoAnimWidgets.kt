package io.legado.app.ui.widget

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.widget.AppCompatCheckBox
import androidx.appcompat.widget.AppCompatRadioButton
import androidx.appcompat.widget.SwitchCompat
import com.google.android.material.tabs.TabLayout
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.theme.EinkTypography

/**
 * 墨水屏无动画控件集（全走公开 API，不依赖 Android 9+ 已失效的隐藏反射）。
 *
 * 由 `BaseActivity.onCreateView` 统一接管 XML 充气，全应用零侵入生效：
 * - [NoAnimTabLayout]：切换标签时 0ms 瞬切下划线与滚动位置，消除书架分组栏滑条动画，并统一宋体；
 * - [NoAnimSwitchCompat] / [NoAnimCheckBox] / [NoAnimRadioButton]：切态瞬间结束绘制过渡。
 */
open class NoAnimTabLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = com.google.android.material.R.attr.tabStyle
) : TabLayout(context, attrs, defStyleAttr) {

    init {
        if (AppConfig.isEInkMode) {
            tabRippleColor = ColorStateList.valueOf(Color.TRANSPARENT)
        }
    }

    override fun addTab(tab: Tab, position: Int, setSelected: Boolean) {
        super.addTab(tab, position, setSelected)
        applyEditorialTabFonts()
    }

    override fun selectTab(tab: Tab?, updateIndicator: Boolean) {
        if (!AppConfig.isEInkMode) {
            super.selectTab(tab, updateIndicator)
            return
        }
        // updateIndicator = false 跳过 TabLayout.animateToTab() 的 300ms 滑动动画，
        // 随后由 setScrollPosition(pos, 0f, true) 同步瞬切选中态、指示线与水平滚动位置。
        super.selectTab(tab, false)
        if (updateIndicator && tab != null && tab.position != Tab.INVALID_POSITION) {
            setScrollPosition(tab.position, 0f, true)
        }
        applyEditorialTabFonts()
    }

    private fun applyEditorialTabFonts() {
        if (!AppConfig.isEInkMode) return
        val strip = getChildAt(0) as? ViewGroup ?: return
        val bold = EinkTypography.editorialSerifBold(context)
        val regular = EinkTypography.editorialSerif(context)
        for (i in 0 until strip.childCount) {
            val tabView = strip.getChildAt(i)
            val typeface = if (i == selectedTabPosition) bold else regular
            applyTabTextTypeface(tabView, typeface)
        }
    }

    private fun applyTabTextTypeface(view: View, typeface: android.graphics.Typeface) {
        when (view) {
            is TextView -> view.typeface = typeface
            is ViewGroup -> {
                for (i in 0 until view.childCount) {
                    applyTabTextTypeface(view.getChildAt(i), typeface)
                }
            }
        }
    }
}

open class NoAnimSwitchCompat @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = androidx.appcompat.R.attr.switchStyle
) : SwitchCompat(context, attrs, defStyleAttr) {

    init {
        EinkTypography.applyToTextView(this)
    }

    override fun setChecked(checked: Boolean) {
        super.setChecked(checked)
        if (AppConfig.isEInkMode) {
            jumpDrawablesToCurrentState()
        }
    }
}

open class NoAnimCheckBox @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = androidx.appcompat.R.attr.checkboxStyle
) : AppCompatCheckBox(context, attrs, defStyleAttr) {

    init {
        EinkTypography.applyToTextView(this)
    }

    override fun setChecked(checked: Boolean) {
        super.setChecked(checked)
        if (AppConfig.isEInkMode) {
            jumpDrawablesToCurrentState()
        }
    }
}

open class NoAnimRadioButton @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = androidx.appcompat.R.attr.radioButtonStyle
) : AppCompatRadioButton(context, attrs, defStyleAttr) {

    init {
        EinkTypography.applyToTextView(this)
    }

    override fun setChecked(checked: Boolean) {
        super.setChecked(checked)
        if (AppConfig.isEInkMode) {
            jumpDrawablesToCurrentState()
        }
    }
}

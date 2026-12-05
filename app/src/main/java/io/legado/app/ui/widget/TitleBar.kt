package io.legado.app.ui.widget

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.Menu
import android.view.View
import android.widget.ImageView
import androidx.annotation.ColorInt
import androidx.annotation.StyleRes
import androidx.appcompat.widget.Toolbar
import androidx.core.graphics.alpha
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.children
import com.google.android.material.appbar.AppBarLayout
import io.legado.app.R
import io.legado.app.help.config.AppConfig
import io.legado.app.lib.theme.elevation
import io.legado.app.lib.theme.primaryColor
import io.legado.app.lib.theme.primaryTextColor
import io.legado.app.lib.theme.transparentNavBar
import io.legado.app.ui.theme.EinkTypography
import io.legado.app.utils.activity
import io.legado.app.utils.setOnApplyWindowInsetsListenerCompat
import splitties.views.bottomPadding
import splitties.views.topPadding

@Suppress("unused", "MemberVisibilityCanBePrivate")
class TitleBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : AppBarLayout(context, attrs) {

    val toolbar: Toolbar
    val menu: Menu
        get() = toolbar.menu

    var title: CharSequence?
        get() = toolbar.title
        set(title) {
            if (toolbar.title != title) {
                toolbar.title = title
            }
            EinkTypography.applyToToolbarTitle(toolbar)
        }

    var subtitle: CharSequence?
        get() = toolbar.subtitle
        set(subtitle) {
            if (toolbar.subtitle != subtitle) {
                toolbar.subtitle = subtitle
            }
        }

    private val displayHomeAsUp: Boolean
    private val navigationIconTint: ColorStateList?
    private val navigationIconTintMode: Int
    private val fitStatusBar: Boolean
    private val fitNavigationBar: Boolean
    private val attachToActivity: Boolean
    private val opaque: Boolean

    init {
        val a = context.obtainStyledAttributes(
            attrs, R.styleable.TitleBar,
            R.attr.titleBarStyle, 0
        )
        navigationIconTint = a.getColorStateList(R.styleable.TitleBar_navigationIconTint)
        navigationIconTintMode = a.getInt(R.styleable.TitleBar_navigationIconTintMode, 9)
        attachToActivity = a.getBoolean(R.styleable.TitleBar_attachToActivity, true)
        displayHomeAsUp = a.getBoolean(R.styleable.TitleBar_displayHomeAsUp, true)
        fitStatusBar = a.getBoolean(R.styleable.TitleBar_fitStatusBar, true)
        fitNavigationBar = a.getBoolean(R.styleable.TitleBar_fitNavigationBar, false)
        opaque = a.getBoolean(R.styleable.TitleBar_opaque, false)

        val navigationIcon = a.getDrawable(R.styleable.TitleBar_navigationIcon)
        val navigationContentDescription =
            a.getText(R.styleable.TitleBar_navigationContentDescription)
        val titleText = a.getString(R.styleable.TitleBar_title)
        val subtitleText = a.getString(R.styleable.TitleBar_subtitle)

        when (a.getInt(R.styleable.TitleBar_themeMode, 0)) {
            1 -> inflate(context, R.layout.view_title_bar_dark, this)
            else -> inflate(context, R.layout.view_title_bar, this)
        }
        toolbar = findViewById(R.id.toolbar)

        toolbar.apply {
            navigationIcon?.let {
                this.navigationIcon = it
                this.navigationContentDescription = navigationContentDescription
            }

            if (a.hasValue(R.styleable.TitleBar_titleTextAppearance)) {
                this.setTitleTextAppearance(
                    context,
                    a.getResourceId(R.styleable.TitleBar_titleTextAppearance, 0)
                )
            }

            if (a.hasValue(R.styleable.TitleBar_titleTextColor)) {
                this.setTitleTextColor(a.getColor(R.styleable.TitleBar_titleTextColor, -0x1))
            }

            if (a.hasValue(R.styleable.TitleBar_subtitleTextAppearance)) {
                this.setSubtitleTextAppearance(
                    context,
                    a.getResourceId(R.styleable.TitleBar_subtitleTextAppearance, 0)
                )
            }

            if (a.hasValue(R.styleable.TitleBar_subtitleTextColor)) {
                this.setSubtitleTextColor(a.getColor(R.styleable.TitleBar_subtitleTextColor, -0x1))
            }


            if (a.hasValue(R.styleable.TitleBar_contentInsetLeft)
                || a.hasValue(R.styleable.TitleBar_contentInsetRight)
            ) {
                this.setContentInsetsAbsolute(
                    a.getDimensionPixelSize(R.styleable.TitleBar_contentInsetLeft, 0),
                    a.getDimensionPixelSize(R.styleable.TitleBar_contentInsetRight, 0)
                )
            }

            if (a.hasValue(R.styleable.TitleBar_contentInsetStart)
                || a.hasValue(R.styleable.TitleBar_contentInsetEnd)
            ) {
                this.setContentInsetsRelative(
                    a.getDimensionPixelSize(R.styleable.TitleBar_contentInsetStart, 0),
                    a.getDimensionPixelSize(R.styleable.TitleBar_contentInsetEnd, 0)
                )
            }

            if (a.hasValue(R.styleable.TitleBar_contentInsetStartWithNavigation)) {
                this.contentInsetStartWithNavigation = a.getDimensionPixelOffset(
                    R.styleable.TitleBar_contentInsetStartWithNavigation, 0
                )
            }

            if (a.hasValue(R.styleable.TitleBar_contentInsetEndWithActions)) {
                this.contentInsetEndWithActions = a.getDimensionPixelOffset(
                    R.styleable.TitleBar_contentInsetEndWithActions, 0
                )
            }

            if (!titleText.isNullOrBlank()) {
                this.title = titleText
            }

            if (!subtitleText.isNullOrBlank()) {
                this.subtitle = subtitleText
            }

            if (a.hasValue(R.styleable.TitleBar_contentLayout)) {
                inflate(context, a.getResourceId(R.styleable.TitleBar_contentLayout, 0), this)
            }
        }

        if (!isInEditMode) {
//            if (fitStatusBar) {
//                setPadding(paddingLeft, context.statusBarHeight, paddingRight, paddingBottom)
//            }
//
//            if (fitNavigationBar) {
//                setPadding(paddingLeft, paddingTop, paddingRight, context.navigationBarHeight)
//            }

            if (fitStatusBar || fitNavigationBar) {
                setOnApplyWindowInsetsListenerCompat { _, windowInsets ->
                    val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
                    if (fitStatusBar) {
                        topPadding = insets.top
                    }
                    if (fitNavigationBar) {
                        bottomPadding = insets.bottom
                    }
                    windowInsets
                }
            }

            if (AppConfig.isEInkMode) {
                // 墨水屏：背景用 bg_eink_border_bottom（主题背景色 + 1dp 分隔线）。
                // 该 drawable 的背景色已改为 ?android:attr/colorBackground，
                // 会跟随夜间模式，不再写死成白色。
                setBackgroundResource(R.drawable.bg_eink_border_bottom)
            } else if (!opaque && context.transparentNavBar) {
                setBackgroundColor(Color.TRANSPARENT)
            } else {
                setBackgroundColor(context.primaryColor)
                elevation = context.elevation
            }

            stateListAnimator = null
            EinkTypography.applyToToolbarTitle(toolbar)
        }
        a.recycle()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attachToActivity()
        EinkTypography.applyToViewTree(toolbar)
        EinkTypography.applyToToolbarTitle(toolbar)
        setupEInkOverflow()
    }

    fun setNavigationOnClickListener(clickListener: ((View) -> Unit)) {
        toolbar.setNavigationOnClickListener(clickListener)
    }

    fun setTitle(titleId: Int) {
        toolbar.setTitle(titleId)
        EinkTypography.applyToToolbarTitle(toolbar)
    }

    fun setSubTitle(subtitleId: Int) {
        toolbar.setSubtitle(subtitleId)
        EinkTypography.applyToViewTree(toolbar)
        EinkTypography.applyToToolbarTitle(toolbar)
    }

    fun setTitleTextColor(@ColorInt color: Int) {
        toolbar.setTitleTextColor(color)
    }

    fun setTitleTextAppearance(@StyleRes resId: Int) {
        toolbar.setTitleTextAppearance(context, resId)
    }

    fun setSubTitleTextColor(@ColorInt color: Int) {
        toolbar.setSubtitleTextColor(color)
    }

    fun setSubTitleTextAppearance(@StyleRes resId: Int) {
        toolbar.setSubtitleTextAppearance(context, resId)
    }

    fun setTextColor(@ColorInt color: Int) {
        setTitleTextColor(color)
        setSubTitleTextColor(color)
    }

    fun setColorFilter(@ColorInt color: Int) {
        val colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_ATOP)
        toolbar.children.firstOrNull { it is ImageView }?.background?.colorFilter = colorFilter
        toolbar.navigationIcon?.colorFilter = colorFilter
        toolbar.overflowIcon?.colorFilter = colorFilter
        toolbar.menu.children.forEach {
            it.icon?.colorFilter = colorFilter
        }
    }

    override fun setBackgroundColor(color: Int) {
        if (color.alpha < 255) {
            //这里不能改为0f,改为0f在横屏模式下文字和图标颜色会变
            elevation = 0.1f
        }
        super.setBackgroundColor(color)
    }

    override fun setBackground(background: Drawable?) {
        if (background is ColorDrawable) {
            if (background.alpha < 255) {
                //这里不能改为0f,改为0f在横屏模式下文字和图标颜色会变
                elevation = 0.1f
            }
        }
        super.setBackground(background)
    }

    fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, fullScreen: Boolean) {
//        if (fitStatusBar) {
//            val topPadding = if (!isInMultiWindowMode && fullScreen) context.statusBarHeight else 0
//            setPadding(paddingLeft, topPadding, paddingRight, paddingBottom)
//        }
    }

    private fun attachToActivity() {
        if (attachToActivity) {
            activity?.let {
                it.setSupportActionBar(toolbar)
                it.supportActionBar?.setDisplayHomeAsUpEnabled(displayHomeAsUp)
            }
        }
    }

    /**
     * 墨水屏：接管 Toolbar 的溢出菜单按钮（⋮）与所有带子菜单的操作图标按钮（如排序 AZ、分组等）。
     *
     * 系统 Toolbar 的溢出菜单与 SubMenu 均通过系统 PopupWindow 弹出，带有缩放/展开过渡动画，
     * 样式里的 windowAnimationStyle/popupAnimationStyle 无法消除。
     * 统一替换为同窗口 [EinkPopupMenu] 覆盖层，实现 0ms 瞬现瞬隐。
     */
    @android.annotation.SuppressLint("RestrictedApi")
    private fun setupEInkOverflow(retry: Int = 0) {
        if (!AppConfig.isEInkMode) return
        post {
            runCatching {
                val actionMenuView = toolbar.children
                    .filterIsInstance<androidx.appcompat.widget.ActionMenuView>()
                    .firstOrNull()

                if (actionMenuView == null || actionMenuView.childCount == 0) {
                    if (retry < OVERFLOW_RETRY_MAX) {
                        postDelayed({ setupEInkOverflow(retry + 1) }, OVERFLOW_RETRY_DELAY)
                    }
                    return@post
                }

                var overflowFound = false
                actionMenuView.children.forEach { child ->
                    val lp = child.layoutParams as? androidx.appcompat.widget.ActionMenuView.LayoutParams
                    if (lp?.isOverflowButton == true) {
                        overflowFound = true
                        child.setOnTouchListener(null)
                        child.setOnClickListener {
                            showEInkOverflowMenu(child)
                        }
                    } else if (child is androidx.appcompat.view.menu.ActionMenuItemView) {
                        val itemData = child.itemData
                        if (itemData != null && itemData.hasSubMenu()) {
                            child.setOnTouchListener(null)
                            child.setOnClickListener {
                                showEInkSubMenu(child, itemData)
                            }
                        }
                    }
                }

                if (!overflowFound && retry < OVERFLOW_RETRY_MAX) {
                    postDelayed({ setupEInkOverflow(retry + 1) }, OVERFLOW_RETRY_DELAY)
                }
            }
        }
    }

    /**
     * 菜单项发生变化后重新接管溢出按钮与子菜单操作按钮。
     */
    fun refreshEInkOverflow() {
        setupEInkOverflow()
    }

    @android.annotation.SuppressLint("RestrictedApi")
    private fun collectShownActionItems(): Set<android.view.MenuItem> {
        val result = hashSetOf<android.view.MenuItem>()
        val actionMenuView = toolbar.children
            .filterIsInstance<androidx.appcompat.widget.ActionMenuView>()
            .firstOrNull() ?: return result
        actionMenuView.children.forEach { child ->
            if (child is androidx.appcompat.view.menu.ActionMenuItemView) {
                child.itemData?.let { result.add(it) }
            }
        }
        return result
    }

    private fun prepareHostMenuIfNeeded() {
        if (!attachToActivity) return
        val act = activity ?: return
        runCatching {
            act.onPrepareOptionsMenu(toolbar.menu)
            act.onMenuOpened(android.view.Window.FEATURE_OPTIONS_PANEL, toolbar.menu)
        }
    }

    @android.annotation.SuppressLint("RestrictedApi")
    private fun dispatchMenuItem(menu: Menu, item: android.view.MenuItem) {
        val builder = menu as? androidx.appcompat.view.menu.MenuBuilder
        if (builder != null) {
            builder.performItemAction(item, 0)
        } else {
            menu.performIdentifierAction(item.itemId, 0)
        }
    }

    private fun showEInkSubMenu(anchor: View, parentItem: android.view.MenuItem) {
        prepareHostMenuIfNeeded()
        val subMenu = parentItem.subMenu ?: return
        EinkPopupMenu.show(anchor, subMenu) { subItem ->
            if (subItem.hasSubMenu()) {
                showEInkSubMenu(anchor, subItem)
            } else {
                dispatchMenuItem(subMenu, subItem)
            }
            true
        }
    }

    private fun showEInkOverflowMenu(anchor: View) {
        prepareHostMenuIfNeeded()
        val shownActions = collectShownActionItems()
        EinkPopupMenu.show(
            anchor = anchor,
            menu = toolbar.menu,
            itemFilter = { item -> item !in shownActions }
        ) { item ->
            if (item.hasSubMenu()) {
                showEInkSubMenu(anchor, item)
            } else {
                dispatchMenuItem(toolbar.menu, item)
            }
            true
        }
    }

    private companion object {
        const val EINK_MENU_TAG = "eink_menu_overlay"

        /** 溢出按钮晚于本 View 创建时的重试次数与间隔 */
        const val OVERFLOW_RETRY_MAX = 10
        const val OVERFLOW_RETRY_DELAY = 60L
    }

}
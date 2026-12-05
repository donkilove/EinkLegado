package io.legado.app.base

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.AttributeSet
import android.view.Menu
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.addCallback
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatActivity
import androidx.viewbinding.ViewBinding
import io.legado.app.R
import io.legado.app.constant.AppConst
import io.legado.app.constant.AppLog
import io.legado.app.constant.Theme
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.ThemeConfig
import io.legado.app.lib.theme.ThemeStore
import io.legado.app.lib.theme.backgroundColor
import io.legado.app.lib.theme.primaryColor
import io.legado.app.ui.theme.EinkTypography
import io.legado.app.ui.widget.NoAnimCheckBox
import io.legado.app.ui.widget.NoAnimRadioButton
import io.legado.app.ui.widget.NoAnimSwitchCompat
import io.legado.app.ui.widget.NoAnimTabLayout
import io.legado.app.ui.widget.TitleBar
import io.legado.app.utils.ColorUtils
import io.legado.app.utils.applyBackgroundTint
import io.legado.app.utils.applyOpenTint
import io.legado.app.utils.applyTint
import io.legado.app.utils.disableAutoFill
import io.legado.app.utils.fullScreen
import io.legado.app.utils.hideSoftInput
import io.legado.app.utils.setLightStatusBar
import io.legado.app.utils.setNavigationBarColorAuto
import io.legado.app.utils.setStatusBarColorAuto
import io.legado.app.utils.toastOnUi
import io.legado.app.utils.windowSize
import kotlin.math.abs

abstract class BaseActivity<VB : ViewBinding>(
    val fullScreen: Boolean = true,
    private val theme: Theme = Theme.Auto,
    private val toolBarTheme: Theme = Theme.Auto,
    private val transparent: Boolean = false,
    private val imageBg: Boolean = true,
    private val showOpenMenuIcon: Boolean = true
) : AppCompatActivity() {

    protected abstract val binding: VB

    val isInMultiWindow: Boolean
        @SuppressLint("ObsoleteSdkInt")
        get() {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                isInMultiWindowMode
            } else {
                false
            }
        }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppContextWrapper.wrap(newBase))
    }

    override fun onCreateView(
        parent: View?,
        name: String,
        context: Context,
        attrs: AttributeSet
    ): View? {
        if (AppConst.menuViewNames.contains(name) && parent?.parent is FrameLayout) {
            (parent.parent as View).setBackgroundColor(backgroundColor)
        }
        val created = if (AppConfig.isEInkMode) {
            when (name) {
                "com.google.android.material.tabs.TabLayout" ->
                    NoAnimTabLayout(context, attrs)
                "androidx.appcompat.widget.SwitchCompat" ->
                    NoAnimSwitchCompat(context, attrs)
                "CheckBox", "androidx.appcompat.widget.AppCompatCheckBox" ->
                    NoAnimCheckBox(context, attrs)
                "RadioButton", "androidx.appcompat.widget.AppCompatRadioButton" ->
                    NoAnimRadioButton(context, attrs)
                else -> super.onCreateView(parent, name, context, attrs)
            }
        } else {
            super.onCreateView(parent, name, context, attrs)
        }
        if (AppConfig.isEInkMode && created is TextView) {
            EinkTypography.applyToTextView(created)
        }
        return created
    }

    override fun startActivity(intent: Intent, options: Bundle?) {
        if (AppConfig.isEInkMode && options == null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
            val noAnimOptions = ActivityOptions.makeCustomAnimation(
                this, R.anim.anim_none, R.anim.anim_none
            ).toBundle()
            super.startActivity(intent, noAnimOptions)
        } else {
            super.startActivity(intent, options)
        }
    }

    @SuppressLint("ObsoleteSdkInt")
    override fun onCreate(savedInstanceState: Bundle?) {
        window.decorView.disableAutoFill()
        initTheme()
        super.onCreate(savedInstanceState)
        setupSystemBar()
        setContentView(binding.root)
        upBackgroundImage()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            findViewById<TitleBar>(R.id.title_bar)
                ?.onMultiWindowModeChanged(isInMultiWindowMode, fullScreen)
        }
        onBackPressedDispatcher.addCallback(this) {
            finish()
        }
        observeLiveBus()
        onActivityCreated(savedInstanceState)
        if (AppConfig.isEInkMode) {
            EinkTypography.applyToViewTree(window.decorView)
            window.decorView.post {
                if (!isFinishing && !isDestroyed) {
                    EinkTypography.applyToViewTree(window.decorView)
                }
            }
        }
        // 墨水屏：显式关闭界面切换转场。
        // 主题里的 windowAnimationStyle=@null 只能压掉传统的窗口动画，
        // Android 12 及以上的系统转场（transition collecting）仍会让新界面横向滑入，
        // 必须在代码里再关一次。
        overrideActivityTransitionCompat()
    }

    /**
     * 墨水屏：页面级左右滑动回调。
     *
     * 列表分页后，左右滑动用于翻页；没有分页的页面保持默认（不响应）。
     * 返回 true 表示该次手势已被消费。
     */
    open fun onHorizontalSwipe(direction: Int): Boolean = false

    private var swipeDownX = 0f
    private var swipeDownY = 0f

    /**
     * 识别左右滑动并转交给 [onHorizontalSwipe]。不消费事件，正常分发照旧。
     */
    private fun detectHorizontalSwipe(ev: MotionEvent) {
        if (!AppConfig.isEInkMode) return
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                swipeDownX = ev.x
                swipeDownY = ev.y
            }

            MotionEvent.ACTION_UP -> {
                val dx = ev.x - swipeDownX
                val dy = ev.y - swipeDownY
                val threshold = resources.displayMetrics.widthPixels * 0.15f
                if (abs(dx) > threshold && abs(dx) > abs(dy) * 1.5f) {
                    onHorizontalSwipe(if (dx > 0) -1 else 1)
                }
            }
        }
    }

    /**
     * 关闭本 Activity 的进入/退出转场。Android 14 (API 34)+ 用 overrideActivityTransition，
     * 旧版本回落到 overridePendingTransition；显式传 R.anim.anim_none 避免 OEM 把 0 当成默认滑入动画。
     */
    private fun overrideActivityTransitionCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, R.anim.anim_none, R.anim.anim_none)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, R.anim.anim_none, R.anim.anim_none)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.anim_none, R.anim.anim_none)
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    override fun onMultiWindowModeChanged(isInMultiWindowMode: Boolean, newConfig: Configuration) {
        super.onMultiWindowModeChanged(isInMultiWindowMode, newConfig)
        findViewById<TitleBar>(R.id.title_bar)
            ?.onMultiWindowModeChanged(isInMultiWindowMode, fullScreen)
        setupSystemBar()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        findViewById<TitleBar>(R.id.title_bar)
            ?.onMultiWindowModeChanged(isInMultiWindow, fullScreen)
        setupSystemBar()
    }

    abstract fun onActivityCreated(savedInstanceState: Bundle?)

    final override fun onCreateOptionsMenu(menu: Menu): Boolean {
        val bool = onCompatCreateOptionsMenu(menu)
        menu.applyTint(this, toolBarTheme)
        findViewById<TitleBar>(R.id.title_bar)?.let { tb ->
            tb.refreshEInkOverflow()
            if (AppConfig.isEInkMode) {
                tb.post { EinkTypography.applyToViewTree(tb.toolbar) }
            }
        }
        return bool
    }

    override fun onPrepareOptionsMenu(menu: Menu): Boolean {
        val bool = super.onPrepareOptionsMenu(menu)
        findViewById<TitleBar>(R.id.title_bar)?.refreshEInkOverflow()
        return bool
    }

    override fun onMenuOpened(featureId: Int, menu: Menu): Boolean {
        menu.applyOpenTint(this, showOpenMenuIcon)
        return super.onMenuOpened(featureId, menu)
    }

    open fun onCompatCreateOptionsMenu(menu: Menu) = super.onCreateOptionsMenu(menu)

    final override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == android.R.id.home) {
            supportFinishAfterTransition()
            return true
        }
        return onCompatOptionsItemSelected(item)
    }

    open fun onCompatOptionsItemSelected(item: MenuItem) = super.onOptionsItemSelected(item)

    open fun initTheme() {
        when (theme) {
            Theme.Transparent -> setTheme(R.style.AppTheme_Transparent)
            Theme.Dark -> {
                setTheme(R.style.AppTheme_Dark)
               window.decorView.applyBackgroundTint(backgroundColor)
            }

            Theme.Light -> {
                setTheme(R.style.AppTheme_Light)
               window.decorView.applyBackgroundTint(backgroundColor)
            }

            Theme.EInk -> setTheme(R.style.AppTheme_EInk)

            else -> {
                if (AppConfig.isEInkMode) {
                    // 墨水屏专属：去掉水波纹、高亮动画与窗口切换动画
                    setTheme(R.style.AppTheme_EInk)
                } else if (ColorUtils.isColorLight(primaryColor)) {
                    setTheme(R.style.AppTheme_Light)
                } else {
                    setTheme(R.style.AppTheme_Dark)
                }
               window.decorView.applyBackgroundTint(backgroundColor)
            }
        }
    }

    open fun upBackgroundImage() {
        if (imageBg) {
            try {
                ThemeConfig.getBgImage(this, windowManager.windowSize)?.let { drawable ->
                   window.decorView.background = drawable
                }
            } catch (_: OutOfMemoryError) {
                toastOnUi("背景图片太大,内存溢出")
            } catch (e: Exception) {
                AppLog.put("加载背景出错\n${e.localizedMessage}", e)
            }
        }
    }

    open fun setupSystemBar() {
        if (fullScreen && !isInMultiWindow) {
            fullScreen()
        }
        val isTransparentStatusBar = AppConfig.isTransparentStatusBar
        val statusBarColor = ThemeStore.statusBarColor(this, isTransparentStatusBar)
        setStatusBarColorAuto(statusBarColor, isTransparentStatusBar, fullScreen)
        if (toolBarTheme == Theme.Dark) {
            setLightStatusBar(false)
        } else if (toolBarTheme == Theme.Light) {
            setLightStatusBar(true)
        }
        upNavigationBarColor()
    }

    open fun upNavigationBarColor() {
        if (AppConfig.immNavigationBar) {
            setNavigationBarColorAuto(ThemeStore.navigationBarColor(this))
        } else {
            val nbColor = ColorUtils.darkenColor(ThemeStore.navigationBarColor(this))
            setNavigationBarColorAuto(nbColor)
        }
    }

    open fun observeLiveBus() {
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        detectHorizontalSwipe(ev)
        return try {
            super.dispatchTouchEvent(ev)
        } catch (e: IllegalArgumentException) {
            e.printStackTrace()
            false
        }
    }

    override fun finish() {
        currentFocus?.hideSoftInput()
        super.finish()
        // 墨水屏：关闭退出转场（overrideActivityTransition 始于 API 34 UPSIDE_DOWN_CAKE）
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, R.anim.anim_none, R.anim.anim_none)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.anim_none, R.anim.anim_none)
        }
    }
}
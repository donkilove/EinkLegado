package io.legado.app.ui.widget

import android.view.View
import android.view.ViewTreeObserver
import androidx.core.view.isVisible
import androidx.preference.Preference
import androidx.preference.PreferenceGroup
import androidx.preference.PreferenceGroupAdapter
import androidx.preference.PreferenceScreen
import androidx.recyclerview.widget.RecyclerView

/**
 * 设置页分页器 v2（零闪屏、零定时器、按页实测不溢出）。
 *
 * 相比 v1 的关键修复：
 * 1. 引入 `OnPreDrawListener` 绘制前拦截：排版完成、像素上屏前完成隐藏裁切并 `return false`，
 *    彻底消除「先画出全部设置项再瞬间隐藏」的闪烁与墨水屏残影；
 * 2. 彻底移除 `postDelayed(80L)` 轮询；
 * 3. 修复 `childCount == 0` 时误判 `fit = 1` 导致整页变成每页 1 项的 BUG；
 * 4. 修复 `recalibrate()` 漏恢复 `groups` 可见性的 BUG；
 * 5. 修复重复 `bind()` 叠加注册 `OnLayoutChangeListener` 及视图 detach 后回调泄漏。
 */
class PreferencePager(
    private val recyclerView: RecyclerView,
    private val pageBar: PageBar,
    private val itemName: String = "项"
) {

    companion object {
        private const val MAX_SUPPRESSED_FRAMES = 2
    }

    private val all = mutableListOf<Preference>()

    /** 所有分类容器：分页时按「分类内是否有可见项」决定分类本身显不显示 */
    private val groups = mutableListOf<PreferenceGroup>()

    /** 已测出的每页叶子项条数（支持含不同数量分类标题的页面各占精准条数） */
    private val measuredPageSizes = mutableListOf<Int?>()
    private var defaultPerPage = Int.MAX_VALUE
    private var page = 0
    private var lastMeasuredFullHeight = 0

    private var awaitingMeasure = false
    private var suppressedFrames = 0
    private var preDrawAttached = false
    private var layoutListenerAttached = false
    private var calibratedNotified = false

    /** 测量完成后回调 */
    var onCalibrated: (() -> Unit)? = null

    private val preDrawListener = ViewTreeObserver.OnPreDrawListener {
        handlePreDraw()
    }

    private val layoutChangeListener = View.OnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
        if (awaitingMeasure) return@OnLayoutChangeListener
        val h = bottom - top
        if (h <= 0 || all.isEmpty()) return@OnLayoutChangeListener
        val fullH = computeFullHeight(h)
        if (h != oldBottom - oldTop && fullH != lastMeasuredFullHeight) {
            prepareMeasureCurrentPage(resetAllBoundaries = true)
        }
    }

    fun bind(screen: PreferenceScreen) {
        all.clear()
        groups.clear()
        collectLeaves(screen, all)
        measuredPageSizes.clear()
        defaultPerPage = Int.MAX_VALUE
        page = 0
        lastMeasuredFullHeight = 0
        calibratedNotified = false

        if (!layoutListenerAttached) {
            recyclerView.addOnLayoutChangeListener(layoutChangeListener)
            layoutListenerAttached = true
        }

        if (all.isEmpty()) {
            disarmMeasure()
            pageBar.hide()
            return
        }

        prepareMeasureCurrentPage(resetAllBoundaries = true)
    }

    private fun collectLeaves(group: PreferenceGroup, out: MutableList<Preference>) {
        for (i in 0 until group.preferenceCount) {
            val pref = group.getPreference(i)
            when {
                // 子页面（PreferenceScreen）是独立页面，不展开
                pref is PreferenceScreen -> Unit
                // 分类（PreferenceCategory）是本页内分组标题，展开收集叶子项
                pref is PreferenceGroup -> {
                    groups.add(pref)
                    collectLeaves(pref, out)
                }

                else -> out.add(pref)
            }
        }
    }

    /** 重新测量（例如子页切换、字号变化后） */
    fun recalibrate() {
        if (all.isEmpty()) return
        page = 0
        calibratedNotified = false
        prepareMeasureCurrentPage(resetAllBoundaries = true)
    }

    private fun prepareMeasureCurrentPage(resetAllBoundaries: Boolean) {
        if (resetAllBoundaries) {
            measuredPageSizes.clear()
            defaultPerPage = Int.MAX_VALUE
        }
        val start = pageStart(page)
        // 仅打开从当前页起始位置往后的项用于测量，前面已翻过的页保持隐藏
        all.forEachIndexed { index, pref ->
            pref.isVisible = index >= start
        }
        updateGroupVisibility()
        armMeasure()
    }

    private fun armMeasure() {
        awaitingMeasure = true
        suppressedFrames = 0
        attachPreDrawListener()
    }

    private fun disarmMeasure() {
        awaitingMeasure = false
        suppressedFrames = 0
        detachPreDrawListener()
    }

    private fun attachPreDrawListener() {
        if (preDrawAttached) return
        val vto = recyclerView.viewTreeObserver
        if (vto.isAlive) {
            vto.addOnPreDrawListener(preDrawListener)
            preDrawAttached = true
        }
    }

    private fun detachPreDrawListener() {
        if (!preDrawAttached) return
        val vto = recyclerView.viewTreeObserver
        if (vto.isAlive) {
            vto.removeOnPreDrawListener(preDrawListener)
        }
        preDrawAttached = false
    }

    private fun handlePreDraw(): Boolean {
        if (!awaitingMeasure) {
            detachPreDrawListener()
            return true
        }
        if (suppressedFrames >= MAX_SUPPRESSED_FRAMES) {
            disarmMeasure()
            return true
        }
        val h = recyclerView.height
        if (h <= 0 || all.isEmpty()) {
            return true
        }
        val childCount = recyclerView.childCount
        // 关键修复：子项尚未布局出时绝不落入 fit = 1，等待下次预绘制
        if (childCount <= 0) {
            return true
        }

        val currentBottomLimit = h - recyclerView.paddingBottom
        if (currentBottomLimit <= 0) return true

        val barH = measurePageBarHeight()
        val barTakingSpace = pageBar.isVisible && pageBar.height > 0
        val bottomWithoutBar = if (barTakingSpace) currentBottomLimit + barH else currentBottomLimit
        val bottomWithBar = if (barTakingSpace) currentBottomLimit else (currentBottomLimit - barH).coerceAtLeast(1)

        val adapter = recyclerView.adapter as? PreferenceGroupAdapter
        val leafSet = HashSet<Preference>(all)

        var fitWithoutBar = 0
        var fitWithBar = 0
        for (i in 0 until childCount) {
            val child = recyclerView.getChildAt(i) ?: continue
            val bottom = child.bottom
            if (bottom <= 0) continue
            val pos = recyclerView.getChildAdapterPosition(child)
            val item = if (pos >= 0 && adapter != null && pos < adapter.itemCount) {
                adapter.getItem(pos)
            } else {
                null
            }
            val isLeaf = item != null && item in leafSet
            if (bottom <= bottomWithoutBar && isLeaf) {
                fitWithoutBar++
            }
            if (bottom <= bottomWithBar && isLeaf) {
                fitWithBar++
            }
        }

        lastMeasuredFullHeight = computeFullHeight(h)

        val remaining = all.size - pageStart(page)
        val allFitOnSinglePage = page == 0 && fitWithoutBar >= all.size
        val chosenFit = if (allFitOnSinglePage) {
            all.size.coerceAtLeast(1)
        } else {
            fitWithBar.coerceAtLeast(1).coerceAtMost(remaining.coerceAtLeast(1))
        }

        while (measuredPageSizes.size <= page) {
            measuredPageSizes.add(null)
        }
        measuredPageSizes[page] = chosenFit
        if (defaultPerPage == Int.MAX_VALUE) {
            defaultPerPage = chosenFit
        }

        val needHideExtras = applyPageVisibility()
        val needBarToggle = pageBar.isVisible != (pageCount > 1)
        pageBar.update(page, pageCount, all.size, itemName)
        recyclerView.scrollToPosition(0)

        if (needHideExtras || needBarToggle) {
            suppressedFrames++
            // 取消溢出帧绘制，本该在下一页的设置项 0 像素上屏！
            return false
        }

        disarmMeasure()
        if (!calibratedNotified) {
            calibratedNotified = true
            onCalibrated?.invoke()
        }
        return true
    }

    /**
     * 按当前页范围更新叶子项与分类标题可见性。
     * @return 是否改变了任何项的可见性
     */
    private fun applyPageVisibility(): Boolean {
        val start = pageStart(page)
        val size = sizeOf(page)
        val end = start + size
        var changed = false
        all.forEachIndexed { index, preference ->
            val targetVisible = index in start until end
            if (preference.isVisible != targetVisible) {
                preference.isVisible = targetVisible
                changed = true
            }
        }
        if (updateGroupVisibility()) changed = true
        return changed
    }

    private fun updateGroupVisibility(): Boolean {
        var changed = false
        groups.forEach { group ->
            var hasVisible = false
            for (i in 0 until group.preferenceCount) {
                if (group.getPreference(i).isVisible) {
                    hasVisible = true
                    break
                }
            }
            if (group.isVisible != hasVisible) {
                group.isVisible = hasVisible
                changed = true
            }
        }
        return changed
    }

    private fun sizeOf(pageIndex: Int): Int =
        measuredPageSizes.getOrNull(pageIndex) ?: defaultPerPage.coerceAtLeast(1)

    private fun pageStart(pageIndex: Int): Int {
        var start = 0
        for (i in 0 until pageIndex) {
            if (start >= all.size) return start
            start += sizeOf(i).coerceAtLeast(1)
        }
        return start
    }

    private val pageCount: Int
        get() {
            if (all.isEmpty() || defaultPerPage == Int.MAX_VALUE) return 1
            var idx = 0
            var count = 1
            while (true) {
                idx += sizeOf(count - 1).coerceAtLeast(1)
                if (idx >= all.size) return count
                count++
            }
        }

    fun moveBy(delta: Int) {
        val target = (page + delta).coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        if (target == page) return
        page = target
        if (measuredPageSizes.getOrNull(page) != null) {
            disarmMeasure()
            applyPageVisibility()
            pageBar.update(page, pageCount, all.size, itemName)
            recyclerView.scrollToPosition(0)
        } else {
            // 新页尚未测量：先挂绘制前拦截器再显示候选区间，零闪屏
            prepareMeasureCurrentPage(resetAllBoundaries = false)
        }
    }

    private fun computeFullHeight(currentHeight: Int): Int {
        val deducted = if (pageBar.isVisible && pageBar.height > 0) pageBar.height else 0
        return currentHeight + deducted
    }

    private fun measurePageBarHeight(): Int =
        pageBar.measureExpectedHeight(recyclerView.width)

    private val pageChangeHandler: (Int) -> Unit = { delta -> moveBy(delta) }

    fun bindPageBar() {
        pageBar.onPageChange = pageChangeHandler
        recyclerView.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    if (awaitingMeasure) attachPreDrawListener()
                }

                override fun onViewDetachedFromWindow(v: View) {
                    disarmMeasure()
                    if (layoutListenerAttached) {
                        recyclerView.removeOnLayoutChangeListener(layoutChangeListener)
                        layoutListenerAttached = false
                    }
                    if (pageBar.onPageChange === pageChangeHandler) {
                        pageBar.onPageChange = null
                        pageBar.hide()
                    }
                }
            }
        )
    }
}

fun androidx.preference.PreferenceFragmentCompat.setupPreferencePaging(
    pageBar: PageBar?
): PreferencePager? {
    if (pageBar == null) return null
    return PreferencePager(listView, pageBar).apply {
        bindPageBar()
        preferenceScreen?.let { bind(it) }
    }
}

fun androidx.preference.PreferenceFragmentCompat.setupPreferencePagingWithSwipe(
    pageBar: PageBar?,
    host: io.legado.app.ui.config.ConfigActivity?
): PreferencePager? {
    val pager = setupPreferencePaging(pageBar) ?: return null
    host?.bindPreferencePager(pager)
    listView.addOnAttachStateChangeListener(
        object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) {
                host?.unbindPreferencePager(pager)
            }
        }
    )
    return pager
}

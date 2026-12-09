package io.legado.app.ui.widget

import android.content.Context
import android.view.View
import android.view.ViewTreeObserver
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import io.legado.app.utils.PageCapacityCache
import io.legado.app.utils.PageFitCalculator
import io.legado.app.utils.Paginator

/**
 * 墨水屏列表分页器 v2（零闪屏、零定时器、瞬时翻页）。
 *
 * 与 v1 的本质区别：
 * 1. **绘制前拦截（`OnPreDrawListener`）**：彻底删除 120ms/180ms 定时轮询。
 *    排版完成、尚未向墨水屏绘制任何像素前就完成精准裁切并 `return false` 取消溢出帧，
 *    本该在下一页的条目 0 像素上屏，彻底消灭墨水屏残影。
 * 2. **离线预扣 `PageBar` 高度**：不再提前把翻页栏闪显出来，单页列表永不闪现底栏。
 * 3. **等高容量缓存（[PageCapacityCache]）**：书架、目录、缓存、回收站按 `(cacheKey, width, fullHeight)`
 *    缓存容积；切换分组、刷新列表、翻页命中缓存时 0 拦截、首帧直接出图。
 * 4. **保住页码 & 生命周期安全**：默认刷新数据不把用户踢回第 1 页；视图 detach 自动摘除所有监听。
 */
class EinkPager<T>(
    private val recyclerView: RecyclerView,
    private val pageBar: PageBar,
    private val itemName: String = "条",
    private val columns: Int = 1,
    private val uniformItemHeight: Boolean = false,
    private val cacheKey: String? = null
) {

    companion object {
        /** 未测页用于排版测量的最大探测条数（不会绘制到屏幕，绘制前会被拦截裁切） */
        private const val PROBE_LIMIT = 40

        /** 单次测量周期最多连续拦截的帧数（防极端布局下死锁不绘制） */
        private const val MAX_SUPPRESSED_FRAMES = 2
    }

    private val paginator = Paginator<T>(PROBE_LIMIT)

    /** 等高模式最近一次实测的容量对（无翻页栏 / 有翻页栏） */
    private var cachedUniformEntry: PageCapacityCache.Entry? = null
    private var lastMeasuredWidth = 0
    private var lastMeasuredFullHeight = 0

    /** 当前是否等待在 OnPreDraw 中完成一次裁切测量 */
    private var awaitingMeasure = false
    /** 命中等高缓存快路径后的单次绘制前校验：正常 0 帧拦截，若发生溢出或步进变化（如调字号/边距）则当场自愈 */
    private var awaitingVerify = false
    private var pendingResetPage = false
    private var suppressedFrames = 0
    private var calibratedNotified = false

    /** 最近一次交给 adapter 的切片长度，用于判断裁切后是否需要拦截重绘 */
    private var lastDeliveredSize = -1
    private var lastDeliveredStart = -1

    /** 兜底观测异步 Adapter 数据落地 */
    private var observedAdapter: RecyclerView.Adapter<*>? = null
    private val adapterObserver = object : RecyclerView.AdapterDataObserver() {
        override fun onChanged() = onAdapterDataArrived()
        override fun onItemRangeInserted(positionStart: Int, itemCount: Int) = onAdapterDataArrived()
        override fun onItemRangeRemoved(positionStart: Int, itemCount: Int) = onAdapterDataArrived()
    }

    /** 当前页数据变化通知，调用方在这里刷新 adapter（推荐同步提交） */
    var onItemsChanged: ((List<T>) -> Unit)? = null

    /**
     * 首次完成每页条数校准后回调（如目录页定位到当前阅读章）。
     * 若回调内触发了跳页，本次预绘制会一并拦截并在同一切换周期内直接画出目标页。
     */
    var onCalibrated: (() -> Unit)? = null

    val total: Int get() = paginator.total
    val page: Int get() = paginator.page
    val pageCount: Int get() = paginator.pageCount

    val layoutManager: LinearLayoutManager?
        get() = recyclerView.layoutManager as? LinearLayoutManager

    private val preDrawListener = ViewTreeObserver.OnPreDrawListener {
        handlePreDraw()
    }

    private var preDrawAttached = false

    private val layoutChangeListener = View.OnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
        // 正在等待本轮 OnPreDraw 测量或快路径校验时，绝不因 LinearLayout 先排 RecyclerView 再排 PageBar 的半途尺寸变化打断
        if (awaitingMeasure || awaitingVerify) return@OnLayoutChangeListener
        val w = right - left
        val h = bottom - top
        val oldW = oldRight - oldLeft
        val oldH = oldBottom - oldTop
        if (w <= 0 || h <= 0 || paginator.total == 0) return@OnLayoutChangeListener
        val fullH = computeFullHeight(h)
        if (w != oldW || fullH != lastMeasuredFullHeight || w != lastMeasuredWidth) {
            if (h != oldH || w != oldW) {
                onContainerSizeChanged(w, fullH)
            }
        }
    }

    private val attachStateListener = object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) {
            if (awaitingMeasure || awaitingVerify) attachPreDrawListener()
        }

        override fun onViewDetachedFromWindow(v: View) {
            detachPreDrawListener()
            detachAdapterObserver()
        }
    }

    init {
        disableScrolling()
        recyclerView.itemAnimator = null
        pageBar.showButtons = false
        pageBar.hide()
        pageBar.onPageChange = { delta -> moveBy(delta) }
        recyclerView.addOnLayoutChangeListener(layoutChangeListener)
        recyclerView.addOnAttachStateChangeListener(attachStateListener)
    }

    private fun disableScrolling() {
        val existing = recyclerView.layoutManager
        if (existing is LinearLayoutManager && existing !is UnscrollableLayoutManager) {
            recyclerView.layoutManager = UnscrollableLayoutManager(
                recyclerView.context, existing.orientation, existing.reverseLayout
            ).apply {
                stackFromEnd = existing.stackFromEnd
            }
        }
        recyclerView.isNestedScrollingEnabled = false
        recyclerView.overScrollMode = View.OVER_SCROLL_NEVER
    }

    private class UnscrollableLayoutManager(
        context: Context,
        orientation: Int,
        reverseLayout: Boolean
    ) : LinearLayoutManager(context, orientation, reverseLayout) {
        override fun canScrollVertically(): Boolean = false
        override fun canScrollHorizontally(): Boolean = false
    }

    /**
     * 全量数据更新。
     *
     * 默认保留当前页码（后台刷新书架/同步更新时不会把用户踢回第 1 页），
     * 仅在总数减少超出页数时安全钳回末页。
     */
    fun setAll(items: List<T>) {
        applySetAll(items, resetPage = false)
    }

    /**
     * 数据集合语义变化（搜索词变化、切换排序/筛选）时调用，显式回到第 1 页。
     */
    fun setAllAndRecalibrate(items: List<T>) {
        applySetAll(items, resetPage = true)
    }

    private fun applySetAll(items: List<T>, resetPage: Boolean) {
        disableScrolling()
        ensureAdapterObserver()

        if (items.isEmpty()) {
            disarmMeasure()
            paginator.setAll(emptyList(), resetPage = true, keepUniform = false)
            deliverSlice(emptyList(), start = 0)
            updatePageBar()
            return
        }

        // 等高模式快路径：命中同尺寸缓存直接以精准条数首帧出图；附带单次绘制前校验，正常 0 帧拦截，溢出/改字号时当场自愈
        if (uniformItemHeight) {
            val w = recyclerView.width
            val h = recyclerView.height
            if (w > 0 && h > 0) {
                val fullH = computeFullHeight(h)
                val cached = resolveCachedEntry(w, fullH)
                if (cached != null) {
                    cachedUniformEntry = cached
                    lastMeasuredWidth = w
                    lastMeasuredFullHeight = fullH
                    val perPage = cached.perPageFor(items.size)
                    paginator.setAll(items, resetPage = resetPage, keepUniform = true)
                    paginator.setUniformPageSize(perPage, resetPage = resetPage)
                    pendingResetPage = resetPage
                    deliverCurrentSlice()
                    updatePageBar()
                    armVerify()
                    notifyCalibratedIfNeeded()
                    return
                }
            }
        }

        // 尚未缓存或变高模式：准备探测切片，并挂绘制前拦截器（0 像素溢出上屏）
        paginator.setAll(items, resetPage = resetPage, keepUniform = false)
        pendingResetPage = resetPage
        val probe = paginator.probeSlice(PROBE_LIMIT)
        deliverSlice(probe, start = paginator.pageStart(paginator.page))
        armMeasure()
    }

    fun moveBy(delta: Int): Boolean {
        if (paginator.moveBy(delta) == null) return false
        onPageNavigated()
        return true
    }

    fun moveTo(target: Int): Boolean {
        if (target !in 0 until paginator.pageCount) return false
        paginator.moveTo(target)
        onPageNavigated()
        return true
    }

    private fun onPageNavigated() {
        recyclerView.scrollToPosition(0)
        if (paginator.isPageMeasured(paginator.page)) {
            disarmMeasure()
            deliverCurrentSlice()
            updatePageBar()
            return
        }
        // 变高模式首次访问新页：挂绘制前拦截器，先算准再画，零闪屏
        pendingResetPage = false
        val probe = paginator.probeSlice(PROBE_LIMIT)
        deliverSlice(probe, start = paginator.pageStart(paginator.page))
        armMeasure()
    }

    fun onSwipe(direction: Int): Boolean = moveBy(direction)

    fun jumpToItem(itemIndex: Int): Boolean {
        val target = paginator.pageOfItem(itemIndex)
        return moveTo(target)
    }

    fun indexInPage(itemIndex: Int): Int =
        (itemIndex - paginator.pageStart(paginator.page)).coerceAtLeast(0)

    // =========================================================================
    // 核心：OnPreDrawListener 零闪屏裁切
    // =========================================================================

    private fun armMeasure() {
        awaitingMeasure = true
        awaitingVerify = false
        suppressedFrames = 0
        attachPreDrawListener()
    }

    private fun armVerify() {
        awaitingMeasure = false
        awaitingVerify = true
        suppressedFrames = 0
        attachPreDrawListener()
    }

    private fun disarmMeasure() {
        awaitingMeasure = false
        awaitingVerify = false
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

    private fun onContainerSizeChanged(newWidth: Int, newFullHeight: Int) {
        if (uniformItemHeight) {
            val cached = resolveCachedEntry(newWidth, newFullHeight)
            if (cached != null) {
                cachedUniformEntry = cached
                lastMeasuredWidth = newWidth
                lastMeasuredFullHeight = newFullHeight
                val perPage = cached.perPageFor(paginator.total)
                paginator.setUniformPageSize(perPage, resetPage = false)
                pendingResetPage = false
                deliverCurrentSlice()
                updatePageBar()
                armVerify()
                notifyCalibratedIfNeeded()
                return
            }
        }
        // 容器尺寸变了且无缓存：重新测量当前页（保住页码）
        pendingResetPage = false
        val probe = paginator.probeSlice(PROBE_LIMIT)
        deliverSlice(probe, start = paginator.pageStart(paginator.page))
        armMeasure()
    }

    private fun handlePreDraw(): Boolean {
        if (!awaitingMeasure && !awaitingVerify) {
            detachPreDrawListener()
            return true
        }
        if (suppressedFrames >= MAX_SUPPRESSED_FRAMES) {
            disarmMeasure()
            return true
        }
        val w = recyclerView.width
        val h = recyclerView.height
        if (w <= 0 || h <= 0) {
            return true
        }
        val childCount = recyclerView.childCount
        if (childCount <= 0) {
            // 异步 Adapter 可能尚未回流，等待 AdapterDataObserver 触发下一次布局，不误提交 0/1
            return true
        }

        // 快路径单次校验：未溢出且行步进未变 -> 0 帧拦截直接放行；否则当场作废旧缓存并转入精准重算，零像素溢出上屏
        if (awaitingVerify) {
            val bottomLimit = h - recyclerView.paddingBottom
            val lastBottom = recyclerView.getChildAt(childCount - 1).bottom
            val overflow = lastBottom > bottomLimit
            val cached = cachedUniformEntry
            val cols = columns.coerceAtLeast(1)
            val stepMismatch = if (cached != null && cached.itemStep > 0 && childCount > cols) {
                val actualStep = recyclerView.getChildAt(cols).bottom - recyclerView.getChildAt(0).bottom
                actualStep > 0 && actualStep != cached.itemStep
            } else {
                false
            }
            if (!overflow && !stepMismatch) {
                disarmMeasure()
                return true
            }
            val fullH = computeFullHeight(h)
            cacheKey?.let { PageCapacityCache.invalidate(it, w, fullH, columns) }
            cachedUniformEntry = null
            awaitingVerify = false
            awaitingMeasure = true
            suppressedFrames = 0
        }

        val childBottoms = IntArray(childCount) { recyclerView.getChildAt(it).bottom }
        val firstChildTop = recyclerView.getChildAt(0).top
        val barHeight = measurePageBarHeight()
        val barTakingSpace = pageBar.isVisible && pageBar.height > 0
        val pageStart = paginator.pageStart(paginator.page)

        val fit = PageFitCalculator.calculate(
            childBottoms = childBottoms,
            firstChildTop = firstChildTop,
            containerHeight = h,
            paddingTop = recyclerView.paddingTop,
            paddingBottom = recyclerView.paddingBottom,
            pageBarVisible = barTakingSpace,
            pageBarHeight = barHeight,
            pageStart = pageStart,
            totalItems = paginator.total,
            columns = columns,
            uniformItemHeight = uniformItemHeight
        ) ?: return true

        val fullH = computeFullHeight(h)
        lastMeasuredWidth = w
        lastMeasuredFullHeight = fullH

        if (uniformItemHeight) {
            // 仅当测到至少 2 行的真实步进（含 ItemDecoration 间距）时才写入缓存，绝不让 1 条目分组污染全局缓存
            if (fit.stepReliable) {
                val entry = PageCapacityCache.Entry(
                    capacityWithoutPageBar = fit.capacityWithoutPageBar,
                    capacityWithPageBar = fit.capacityWithPageBar,
                    itemStep = fit.itemStep
                )
                cachedUniformEntry = entry
                cacheKey?.let { PageCapacityCache.put(it, w, fullH, columns, entry) }
            }

            paginator.setUniformPageSize(fit.perPage, resetPage = pendingResetPage)
            val targetSlice = paginator.slice()
            val targetStart = paginator.pageStart(paginator.page)
            val barNeedsToggle = pageBar.isVisible != fit.needsPageBar
            val sliceChanged = targetSlice.size != lastDeliveredSize || targetStart != lastDeliveredStart

            updatePageBar()

            if (sliceChanged || barNeedsToggle) {
                deliverSlice(targetSlice, targetStart)
                suppressedFrames++
                // 取消本次溢出帧绘制：本该在下一页的书 0 像素上屏！
                return false
            }

            disarmMeasure()
            val beforeNotifyStart = lastDeliveredStart
            val beforeNotifySize = lastDeliveredSize
            notifyCalibratedIfNeeded()
            // 若 onCalibrated 内触发了跳页（如目录定位到第 150 章），一并拦掉第 1 页，直接画目标页
            if (lastDeliveredStart != beforeNotifyStart || lastDeliveredSize != beforeNotifySize) {
                return false
            }
            return true
        }

        // 变高模式：首次一次性测出全部分页边界，此后页数恒定
        val computed = computeAllPageSizes(h)
        if (computed != null) {
            paginator.setPageSizes(computed)
            val targetSlice = paginator.slice()
            val targetStart = paginator.pageStart(paginator.page)
            val barNeedsToggle = pageBar.isVisible != (paginator.pageCount > 1)
            val sliceChanged = targetSlice.size != lastDeliveredSize ||
                targetStart != lastDeliveredStart

            updatePageBar()

            if (sliceChanged || barNeedsToggle) {
                deliverSlice(targetSlice, targetStart)
                suppressedFrames++
                return false
            }
            disarmMeasure()
            notifyCalibratedIfNeeded()
            return true
        }

        // 兜底：强制测量失败时退回逐页测量（行为等同修复前，不崩溃）
        val changed = paginator.commitPageSize(fit.perPage)
        paginator.setDefaultPageSize(fit.perPage)
        val targetSlice = paginator.slice()
        val targetStart = paginator.pageStart(paginator.page)
        val barNeedsToggle = pageBar.isVisible != (paginator.pageCount > 1)
        val sliceChanged = changed || targetSlice.size != lastDeliveredSize || targetStart != lastDeliveredStart

        updatePageBar()

        if (sliceChanged || barNeedsToggle) {
            deliverSlice(targetSlice, targetStart)
            suppressedFrames++
            return false
        }

        disarmMeasure()
        notifyCalibratedIfNeeded()
        return true
    }

    /**
     * 变高模式：一次性测出**全部条目**的真实高度，算出每页条数。
     *
     * 逐页测量只能猜未测页能放几条，各页条数不同时 `pageCount` 必然抖动
     * （真机关于页复现 `1/3` → `2/2`）。这里改用 `MeasureSpec.UNSPECIFIED`
     * 让 RecyclerView 一次性把探测切片内的条目全部布局出来，拿到每个条目的
     * 真实底边后直接切页，从此页数恒定。
     *
     * @return 每页条数列表；无法测量时返回 null，由调用方回退到逐页测量
     */
    private fun computeAllPageSizes(containerHeight: Int): List<Int>? {
        if (paginator.total <= 0) return null
        val width = recyclerView.width
        if (width <= 0) return null

        val start = paginator.pageStart(paginator.page)
        val items = paginator.probeSlice(PROBE_LIMIT)
        if (items.isEmpty()) return null

        // 用与当前 adapter 同源的数据临时量出每个条目的真实高度
        val heights = measureItemHeights(items, width) ?: return null
        if (heights.isEmpty()) return null

        // 可用高度：扣除翻页栏（多页时占位）
        val fullH = computeFullHeight(containerHeight)
        val barHeight = measurePageBarHeight()
        val paddingTop = recyclerView.paddingTop
        val paddingBottom = recyclerView.paddingBottom
        val bottomLimitWithBar = (fullH - barHeight - paddingBottom).coerceAtLeast(1)
        val bottomLimitNoBar = (fullH - paddingBottom).coerceAtLeast(1)

        val sizes = mutableListOf<Int>()
        var index = 0
        // 先按「有翻页栏」切页
        while (index < paginator.total) {
            var acc = paddingTop
            var count = 0
            while (index + count < paginator.total && index + count < heights.size) {
                val next = acc + heights[index + count]
                if (count > 0 && next > bottomLimitWithBar) break
                acc = next
                count++
            }
            if (count <= 0) count = 1
            sizes.add(count)
            index += count
        }

        // 若最终只有 1 页，翻页栏不会显示，可用高度更大 —— 用无栏高度重算一次
        if (sizes.size <= 1) {
            sizes.clear()
            index = 0
            while (index < paginator.total) {
                var acc = paddingTop
                var count = 0
                while (index + count < paginator.total && index + count < heights.size) {
                    val next = acc + heights[index + count]
                    if (count > 0 && next > bottomLimitNoBar) break
                    acc = next
                    count++
                }
                if (count <= 0) count = 1
                sizes.add(count)
                index += count
            }
        }
        return sizes.ifEmpty { null }
    }

    /**
     * 用 `UNSPECIFIED` 高度强制测量探测切片内每个条目的真实高度。
     *
     * `RecyclerView` 正常布局只为可见区域创建 child，拿不到全部条目高度；
     * 用 `UNSPECIFIED` 测量可让全部条目都完成布局（实测 5 条全部拿到坐标）。
     */
    private fun measureItemHeights(items: List<T>, width: Int): List<Int>? {
        val adapter = recyclerView.adapter ?: return null
        val wSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY)
        val hSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        val heights = mutableListOf<Int>()
        return runCatching {
            for (position in items.indices) {
                val holder = adapter.createViewHolder(recyclerView, adapter.getItemViewType(position))
                adapter.bindViewHolder(holder, position)
                val itemView = holder.itemView
                itemView.measure(wSpec, hSpec)
                val h = itemView.measuredHeight
                if (h > 0) heights.add(h)
            }
            heights.ifEmpty { null }
        }.getOrNull()
    }

    private fun resolveCachedEntry(width: Int, fullHeight: Int): PageCapacityCache.Entry? {
        if (cachedUniformEntry != null && width == lastMeasuredWidth && fullHeight == lastMeasuredFullHeight) {
            return cachedUniformEntry
        }
        val key = cacheKey ?: return null
        return PageCapacityCache.get(key, width, fullHeight, columns)
    }

    private fun computeFullHeight(currentHeight: Int): Int {
        // 只有 PageBar 已经完成布局（height > 0）时，recyclerView 才真正被它压缩了高度
        val deducted = if (pageBar.isVisible && pageBar.height > 0) pageBar.height else 0
        return currentHeight + deducted
    }

    private fun measurePageBarHeight(): Int =
        pageBar.measureExpectedHeight(recyclerView.width)

    private fun deliverCurrentSlice() {
        deliverSlice(paginator.slice(), paginator.pageStart(paginator.page))
    }

    private fun deliverSlice(slice: List<T>, start: Int) {
        lastDeliveredSize = slice.size
        lastDeliveredStart = start
        onItemsChanged?.invoke(slice)
    }

    private fun notifyCalibratedIfNeeded() {
        if (calibratedNotified) return
        calibratedNotified = true
        onCalibrated?.invoke()
    }

    private fun updatePageBar() {
        pageBar.update(paginator.page, paginator.pageCount, paginator.total, itemName)
    }

    private fun ensureAdapterObserver() {
        val current = recyclerView.adapter
        if (current === observedAdapter) return
        detachAdapterObserver()
        if (current != null) {
            runCatching { current.registerAdapterDataObserver(adapterObserver) }
            observedAdapter = current
        }
    }

    private fun detachAdapterObserver() {
        observedAdapter?.let { old ->
            runCatching { old.unregisterAdapterDataObserver(adapterObserver) }
        }
        observedAdapter = null
    }

    private fun onAdapterDataArrived() {
        if (awaitingMeasure || awaitingVerify) {
            attachPreDrawListener()
        }
    }
}

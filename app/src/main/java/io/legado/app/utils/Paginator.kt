package io.legado.app.utils

/**
 * 列表分页助手（支持等高统一条数与变高逐页条数）。
 *
 * v2 改进：
 * - [MIN_PAGE_SIZE] 由 3 降为 1，大字号或横屏只能放下 1~2 项时不再强塞溢出；
 * - [setAll] 默认保留当前页码（仅数据缩短超界时钳回末页），后台刷新列表不再把用户踢回第 1 页；
 * - 新增 [isPageMeasured]，配合 [io.legado.app.ui.widget.EinkPager] 在翻回已测页时 0 测量瞬时出图。
 */
class Paginator<T>(defaultPageSize: Int = DEFAULT_PAGE_SIZE) {

    companion object {
        /** 未测量的页使用的初始预估条数 */
        private const val DEFAULT_PAGE_SIZE = 8

        /** 单页最少条数：1 条，避免高条目场景强行溢出屏幕 */
        const val MIN_PAGE_SIZE = 1
    }

    private var defaultPageSize: Int = defaultPageSize.coerceAtLeast(MIN_PAGE_SIZE)

    private var all: List<T> = emptyList()

    /**
     * 已测量过的页各自的实际条数；`null` 表示该页尚未测量，使用 [defaultPageSize] 估算。
     */
    private val measuredSizes = mutableListOf<Int?>()

    /**
     * 一次性设定的全部分页边界（每页条数）。
     *
     * 非 `null` 时**完全取代** [measuredSizes] / [defaultPageSize] 的估算：
     * 页数、每页内容、起始下标都由它决定，翻页过程中不再重算，因此 `pageCount` 恒定。
     *
     * 变高模式（各页条数不同）下，逐页测量只能"猜"未测页，必然导致页数抖动；
     * 由 [io.legado.app.ui.widget.EinkPager] 在首帧一次性测出全部条目高度后
     * 调用 [setPageSizes] 设定，即可从第一帧起就准确。
     */
    private var pageSizes: List<Int>? = null

    /** 是否已通过 [setUniformPageSize] 锁定统一每页条数 */
    var isUniformCalibrated: Boolean = false
        private set

    var page: Int = 0
        private set

    val total: Int get() = all.size

    private fun sizeOf(pageIndex: Int): Int =
        pageSizes?.getOrNull(pageIndex) ?: measuredSizes.getOrNull(pageIndex) ?: defaultPageSize

    /** 第 [pageIndex] 页是否已经完成真实测量（或处于统一等高已校准 / 全量边界已设定状态） */
    fun isPageMeasured(pageIndex: Int): Boolean =
        pageSizes != null || isUniformCalibrated || measuredSizes.getOrNull(pageIndex) != null

    /** 第 pageIndex 页的起始下标（按累计已定页码求和） */
    private fun startOf(pageIndex: Int): Int {
        pageSizes?.let { sizes ->
            var start = 0
            for (i in 0 until pageIndex) {
                if (start >= all.size) return start
                start += (sizes.getOrNull(i) ?: 1).coerceAtLeast(1)
            }
            return start.coerceAtMost(all.size)
        }
        if (isUniformCalibrated) {
            return (pageIndex * defaultPageSize).coerceAtMost(all.size)
        }
        var start = 0
        for (i in 0 until pageIndex) {
            if (start >= all.size) return start
            start += sizeOf(i).coerceAtLeast(1)
        }
        return start
    }

    val pageCount: Int
        get() {
            if (all.isEmpty()) return 1
            pageSizes?.let { sizes ->
                if (sizes.isEmpty()) return 1
                return sizes.size
            }
            if (isUniformCalibrated) {
                val per = defaultPageSize.coerceAtLeast(1)
                return (all.size + per - 1) / per
            }
            var idx = 0
            var count = 1
            while (true) {
                idx += sizeOf(count - 1).coerceAtLeast(1)
                if (idx >= all.size) return count
                count++
            }
        }

    /**
     * 一次性设定全部分页边界，此后 [pageCount] 与每页内容恒定。
     *
     * 用于变高模式：各页能放的条数不同，逐页测量只能猜测未测页，
     * 会导致总页数在翻页过程中变化（真机关于页复现 1/3 → 2/2）。
     * 由调用方在首帧一次性测出全部条目高度、算出每页条数后传入本方法。
     *
     * 边界之和小于总数时，末页自动补齐剩余条目（不丢数据）；
     * 大于总数时按总数截断。
     *
     * @param sizes 每页条数，按页序；空列表等同于只有 1 页
     */
    fun setPageSizes(sizes: List<Int>) {
        pageSizes = if (sizes.isEmpty()) {
            emptyList()
        } else {
            val normalized = sizes.map { it.coerceAtLeast(1) }.toMutableList()
            // 末页补齐剩余条目，确保没有数据被丢弃
            var sum = normalized.sum()
            if (sum < all.size) {
                normalized[normalized.size - 1] += all.size - sum
                sum = normalized.sum()
            }
            // 超出总数时截断多余页
            if (sum > all.size) {
                var acc = 0
                val trimmed = mutableListOf<Int>()
                for (s in normalized) {
                    if (acc >= all.size) break
                    val take = minOf(s, all.size - acc)
                    trimmed.add(take)
                    acc += take
                }
                return setPageSizesInternal(trimmed)
            }
            normalized
        }
        setPageSizesInternal(pageSizes!!)
    }

    private fun setPageSizesInternal(sizes: List<Int>) {
        pageSizes = sizes
        measuredSizes.clear()
        isUniformCalibrated = false
        page = page.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
    }

    /**
     * 全量数据更新。
     *
     * @param items 新全量列表
     * @param resetPage true 时强制回到第 0 页（切换搜索词/筛选条件/排序时使用）；
     *   false（默认）时保留当前页码并在总数变少时安全钳到末页（后台刷新书架不再踢回第 1 页）。
     * @param keepUniform true 且已处于等高校准状态时保留统一条数，避免无谓重测。
     */
    fun setAll(
        items: List<T>,
        resetPage: Boolean = false,
        keepUniform: Boolean = false
    ): List<T> {
        all = items
        if (!keepUniform) {
            measuredSizes.clear()
            isUniformCalibrated = false
            // 数据集合语义变化（切换筛选/排序/搜索词）后，旧的全量边界不再适用
            pageSizes = null
        }
        page = if (resetPage) 0 else page.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        return slice()
    }

    /**
     * 回填当前页实际放得下的条数。渲染前测量出结果后调用。
     * 与已有已测值相同则返回 false，避免重复刷新。
     */
    fun commitPageSize(actual: Int): Boolean {
        val value = actual.coerceAtLeast(MIN_PAGE_SIZE)
        while (measuredSizes.size <= page) {
            measuredSizes.add(null)
        }
        val prev = measuredSizes[page]
        if (prev == value) return false
        measuredSizes[page] = value
        page = page.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        return true
    }

    /** 设置未测量页的预估条数（首次校准用） */
    fun setDefaultPageSize(size: Int) {
        defaultPageSize = size.coerceAtLeast(MIN_PAGE_SIZE)
    }

    /**
     * 所有页统一用 [size] 条，并丢弃各页零散测量值。
     *
     * @param resetPage true 时回到第 0 页；false 时尽量保留当前页码（钳入有效范围）。
     */
    fun setUniformPageSize(size: Int, resetPage: Boolean = true) {
        defaultPageSize = size.coerceAtLeast(MIN_PAGE_SIZE)
        measuredSizes.clear()
        isUniformCalibrated = true
        page = if (resetPage) 0 else page.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
    }

    fun moveTo(target: Int): List<T> {
        page = target.coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        return slice()
    }

    fun moveBy(delta: Int): List<T>? {
        val target = page + delta
        if (target !in 0 until pageCount) return null
        page = target
        return slice()
    }

    /**
     * 找出第 [itemIndex] 条数据所在页。
     */
    fun pageOfItem(itemIndex: Int): Int {
        if (itemIndex <= 0 || all.isEmpty()) return 0
        if (isUniformCalibrated) {
            val per = defaultPageSize.coerceAtLeast(1)
            return (itemIndex / per).coerceIn(0, (pageCount - 1).coerceAtLeast(0))
        }
        var start = 0
        var p = 0
        val count = pageCount
        while (p < count) {
            val size = sizeOf(p).coerceAtLeast(1)
            if (itemIndex < start + size) return p
            start += size
            p++
        }
        return (count - 1).coerceAtLeast(0)
    }

    /** 第 [pageIndex] 页的起始下标 */
    fun pageStart(pageIndex: Int): Int = startOf(pageIndex)

    /** 取从当前页起始下标开始的探测切片（用于未测页绘制前测量） */
    fun probeSlice(maxProbe: Int): List<T> {
        if (all.isEmpty()) return emptyList()
        val start = startOf(page)
        if (start >= all.size) return emptyList()
        val end = minOf(start + maxProbe.coerceAtLeast(1), all.size)
        return all.subList(start, end)
    }

    fun slice(): List<T> {
        if (all.isEmpty()) return emptyList()
        val start = startOf(page)
        if (start >= all.size) return emptyList()
        val end = minOf(start + sizeOf(page).coerceAtLeast(1), all.size)
        return all.subList(start, end)
    }
}

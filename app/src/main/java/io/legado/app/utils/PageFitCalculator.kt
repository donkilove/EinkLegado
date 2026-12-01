package io.legado.app.utils

/**
 * 纯函数页面容量计算器（不依赖 Android View，便于全分支单测）。
 *
 * 关键修正：
 * 1. `childBottoms` 是相对容器顶部（0）的底边坐标，因此底部边界为 `containerHeight - paddingBottom`，
 *    绝不重复扣除 `paddingTop`。
 * 2. 提前根据 `pageBarHeight` 离线判断是否需要分页：
 *    - 首页全放得下 → `needsPageBar = false`，翻页栏从头到尾不闪现；
 *    - 放不下 → 当场扣除 `pageBarHeight` 一步算出最终容积，无需等翻页栏显隐后再重排一轮。
 */
object PageFitCalculator {

    data class FitResult(
        /** 应提交给 Paginator 的当前页（或统一）条数 */
        val perPage: Int,
        /** 当前列表是否需要显示翻页栏 */
        val needsPageBar: Boolean,
        /** 无翻页栏时的最大可容纳条数（供等高缓存使用） */
        val capacityWithoutPageBar: Int,
        /** 有翻页栏时的最大可容纳条数（供等高缓存使用） */
        val capacityWithPageBar: Int,
        /** 实测行步进（相邻两行底边差，含 ItemDecoration 间距）；0 表示未在等高模式下测得 */
        val itemStep: Int = 0,
        /**
         * 步进是否可靠：仅当至少渲染了 2 行（`childBottoms.size > columns`）时才测到了真实行间距。
         * 只有 1 条目（如「已经读完」仅 1 本书）时缺失 ItemDecoration 行距，绝不可写入全局等高缓存。
         */
        val stepReliable: Boolean = true
    )

    fun calculate(
        childBottoms: IntArray,
        firstChildTop: Int,
        containerHeight: Int,
        paddingTop: Int,
        paddingBottom: Int,
        pageBarVisible: Boolean,
        pageBarHeight: Int,
        pageStart: Int,
        totalItems: Int,
        columns: Int = 1,
        uniformItemHeight: Boolean = false
    ): FitResult? {
        val currentBottomLimit = containerHeight - paddingBottom
        if (currentBottomLimit <= 0 || childBottoms.isEmpty() || totalItems <= 0) return null

        val safeBarHeight = pageBarHeight.coerceAtLeast(0)
        // 无翻页栏时的底边极限 与 有翻页栏时的底边极限
        val bottomWithoutBar = if (pageBarVisible) {
            currentBottomLimit + safeBarHeight
        } else {
            currentBottomLimit
        }
        val bottomWithBar = if (pageBarVisible) {
            currentBottomLimit
        } else {
            (currentBottomLimit - safeBarHeight).coerceAtLeast(1)
        }

        // 等高模式：由实测行步进推导完整容积，同时若已排版子项实际超界，按真实可见子项封顶（绝不裁切半行）
        if (uniformItemHeight) {
            val cols = columns.coerceAtLeast(1)
            val hasMultiRow = childBottoms.size > cols && (childBottoms[cols] - childBottoms[0]) > 0
            val itemStep = computeUniformStep(childBottoms, firstChildTop, cols)
            if (itemStep <= 0) return null

            // 第 1 行真实底边：第 k 行（1-indexed）底边为 firstRowBottom + (k - 1) * itemStep
            val firstRowCount = minOf(cols, childBottoms.size)
            var firstRowBottom = childBottoms[0]
            for (i in 1 until firstRowCount) {
                if (childBottoms[i] > firstRowBottom) firstRowBottom = childBottoms[i]
            }

            val rowsWithoutBar = if (bottomWithoutBar < firstRowBottom) {
                1
            } else {
                1 + (bottomWithoutBar - firstRowBottom) / itemStep
            }
            val rowsWithBar = if (bottomWithBar < firstRowBottom) {
                1
            } else {
                1 + (bottomWithBar - firstRowBottom) / itemStep
            }

            var capWithoutBar = rowsWithoutBar.coerceAtLeast(1) * cols
            var capWithBar = rowsWithBar.coerceAtLeast(1) * cols

            // 若当前已排出的子项本身就已经触碰/超出底边，则以真实完全可见的子项数为上限，杜绝底部裁切几个像素
            if (childBottoms.last() > bottomWithoutBar) {
                val actualWithoutBar = countFitting(childBottoms, bottomWithoutBar, cols).coerceAtLeast(1)
                capWithoutBar = minOf(capWithoutBar, actualWithoutBar)
            }
            if (childBottoms.last() > bottomWithBar) {
                val actualWithBar = countFitting(childBottoms, bottomWithBar, cols).coerceAtLeast(1)
                capWithBar = minOf(capWithBar, actualWithBar)
            }
            capWithBar = capWithBar.coerceAtMost(capWithoutBar)

            val needsBar = totalItems > capWithoutBar
            val perPage = if (needsBar) capWithBar else capWithoutBar
            return FitResult(
                perPage = perPage,
                needsPageBar = needsBar,
                capacityWithoutPageBar = capWithoutBar,
                capacityWithPageBar = capWithBar,
                itemStep = itemStep,
                stepReliable = hasMultiRow
            )
        }

        // 变高模式：按每个子项真实底边逐项统计
        val fitWithoutBar = countFitting(childBottoms, bottomWithoutBar, columns)
        val fitWithBar = countFitting(childBottoms, bottomWithBar, columns)

        val allOnSinglePage = pageStart == 0 &&
            childBottoms.size >= totalItems &&
            fitWithoutBar >= totalItems

        return if (allOnSinglePage) {
            FitResult(
                perPage = totalItems.coerceAtLeast(1),
                needsPageBar = false,
                capacityWithoutPageBar = fitWithoutBar.coerceAtLeast(1),
                capacityWithPageBar = fitWithBar.coerceAtLeast(1)
            )
        } else {
            val perPage = fitWithBar.coerceAtLeast(1)
            FitResult(
                perPage = perPage,
                needsPageBar = true,
                capacityWithoutPageBar = fitWithoutBar.coerceAtLeast(1),
                capacityWithPageBar = perPage
            )
        }
    }

    private fun countFitting(childBottoms: IntArray, bottomLimit: Int, columns: Int): Int {
        var count = 0
        for (b in childBottoms) {
            if (b > bottomLimit) break
            count++
        }
        if (columns > 1 && count > 0) {
            return (count / columns).coerceAtLeast(1) * columns
        }
        return count
    }

    private fun computeUniformStep(
        childBottoms: IntArray,
        firstChildTop: Int,
        columns: Int
    ): Int {
        val cols = columns.coerceAtLeast(1)
        // 若至少渲染了 2 行，直接用第 2 行底边减第 1 行底边，天然包含 ItemDecoration / 分割线 / margin
        if (childBottoms.size > cols) {
            val rowDiff = childBottoms[cols] - childBottoms[0]
            if (rowDiff > 0) return rowDiff
        }
        return (childBottoms[0] - firstChildTop).coerceAtLeast(0)
    }
}

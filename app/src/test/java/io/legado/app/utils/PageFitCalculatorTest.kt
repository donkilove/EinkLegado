package io.legado.app.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AC-2：纯函数页面容量计算测试。
 */
class PageFitCalculatorTest {

    @Test
    fun `首页全部条目的底边都在无翻页栏高度内时不显示翻页栏`() {
        // 容器高 1000，4 条每条高 200，全部放下且不需 PageBar
        val fit = PageFitCalculator.calculate(
            childBottoms = intArrayOf(200, 400, 600, 800),
            firstChildTop = 0,
            containerHeight = 1000,
            paddingTop = 0,
            paddingBottom = 0,
            pageBarVisible = false,
            pageBarHeight = 120,
            pageStart = 0,
            totalItems = 4,
            uniformItemHeight = false
        )
        assertNotNull(fit)
        assertFalse(fit!!.needsPageBar)
        assertEquals(4, fit.perPage)
    }

    @Test
    fun `超出单屏时提前离线扣除 PageBar 高度一步算出精准条数`() {
        // 容器高 1000，PageBar 高 120 → 有 PageBar 时底边极限 = 880
        // 6 条每条高 200，底边 [200, 400, 600, 800, 1000, 1200]
        // 无 PageBar 可放 5 条，但总数 6 条 > 5，必须显示 PageBar → 扣掉 120 后底边 880，只能放 4 条！
        val fit = PageFitCalculator.calculate(
            childBottoms = intArrayOf(200, 400, 600, 800, 1000, 1200),
            firstChildTop = 0,
            containerHeight = 1000,
            paddingTop = 0,
            paddingBottom = 0,
            pageBarVisible = false,
            pageBarHeight = 120,
            pageStart = 0,
            totalItems = 6,
            uniformItemHeight = false
        )
        assertNotNull(fit)
        assertTrue(fit!!.needsPageBar)
        assertEquals(4, fit.perPage)
    }

    @Test
    fun `paddingTop 大于 0 时绝不重复扣除导致少算条数`() {
        // 容器高 1000，paddingTop = 100，子项 top=100，每条高 200 → 底边 [300, 500, 700, 900, 1100]
        // 真正能放下的应该是 4 条（bottom 900 <= 1000），旧版双扣 paddingTop 会错算成 3 条
        val fit = PageFitCalculator.calculate(
            childBottoms = intArrayOf(300, 500, 700, 900, 1100),
            firstChildTop = 100,
            containerHeight = 1000,
            paddingTop = 100,
            paddingBottom = 0,
            pageBarVisible = true,
            pageBarHeight = 100,
            pageStart = 0,
            totalItems = 10,
            uniformItemHeight = false
        )
        assertNotNull(fit)
        assertEquals(4, fit!!.perPage)
    }

    @Test
    fun `等高模式仅凭 2 条数据即可算出含分割线步进的完整容积`() {
        // 容器高 1000，PageBar 高 100，每条高 200 + 分割线 10 → 步进 210
        // 无 PageBar 可用 1000 / 210 = 4 条；有 PageBar 可用 900 / 210 = 4 条
        val fit = PageFitCalculator.calculate(
            childBottoms = intArrayOf(200, 410),
            firstChildTop = 0,
            containerHeight = 1000,
            paddingTop = 0,
            paddingBottom = 0,
            pageBarVisible = false,
            pageBarHeight = 100,
            pageStart = 0,
            totalItems = 2,
            uniformItemHeight = true
        )
        assertNotNull(fit)
        assertFalse(fit!!.needsPageBar)
        assertEquals(4, fit.capacityWithoutPageBar)
        assertEquals(4, fit.capacityWithPageBar)
    }

    @Test
    fun `大条目单屏只放得下 2 条时精准返回 2 条不强塞 3 条`() {
        val fit = PageFitCalculator.calculate(
            childBottoms = intArrayOf(400, 800, 1200),
            firstChildTop = 0,
            containerHeight = 950,
            paddingTop = 0,
            paddingBottom = 0,
            pageBarVisible = true,
            pageBarHeight = 100,
            pageStart = 0,
            totalItems = 10,
            uniformItemHeight = false
        )
        assertNotNull(fit)
        assertEquals(2, fit!!.perPage)
    }

    @Test
    fun `等高模式最后一条实际超界哪怕几像素也必须按真实可见数封顶不裁切`() {
        // 前两条步进 300，容器可用 1800（1800/300=6），但第 6 条因字体/误差底边落到 1808 > 1800
        // 必须封顶为 5 条，绝不把第 6 条底行裁掉 8 像素
        val fit = PageFitCalculator.calculate(
            childBottoms = intArrayOf(300, 600, 900, 1200, 1500, 1808),
            firstChildTop = 0,
            containerHeight = 1800,
            paddingTop = 0,
            paddingBottom = 0,
            pageBarVisible = true,
            pageBarHeight = 100,
            pageStart = 0,
            totalItems = 10,
            uniformItemHeight = true
        )
        assertNotNull(fit)
        assertEquals(5, fit!!.perPage)
        assertEquals(5, fit.capacityWithPageBar)
    }

    @Test
    fun `等高模式仅 1 条数据时步进不可靠，标记 stepReliable 为 false 防止污染全局缓存`() {
        // 复现真机「已经读完」仅 1 本书的场景：单条缺失 24px ItemDecoration 行距，不能信任其推导步进
        val fit = PageFitCalculator.calculate(
            childBottoms = intArrayOf(358),
            firstChildTop = 36,
            containerHeight = 2134,
            paddingTop = 0,
            paddingBottom = 0,
            pageBarVisible = false,
            pageBarHeight = 136,
            pageStart = 0,
            totalItems = 1,
            uniformItemHeight = true
        )
        assertNotNull(fit)
        assertFalse("仅 1 行时缺失 ItemDecoration 行距，绝不能标记步进可靠", fit!!.stepReliable)
        assertFalse(fit.needsPageBar)
    }

    @Test
    fun `真机书架精确像素几何：2134高 136底栏 322项高加24间距 精准算出5本不裁切`() {
        // 真机 PKT110 实测数据：rv 无底栏 2134，底栏 136（有底栏 1998），第 1 本 [36..358]，步进 346
        // 第 5 本底边 = 358 + 4*346 = 1742 <= 1998；第 6 本底边 = 2088 > 1998（且 <= 2134）
        val fit = PageFitCalculator.calculate(
            childBottoms = intArrayOf(358, 704, 1050, 1396),
            firstChildTop = 36,
            containerHeight = 2134,
            paddingTop = 0,
            paddingBottom = 0,
            pageBarVisible = false,
            pageBarHeight = 136,
            pageStart = 0,
            totalItems = 10,
            uniformItemHeight = true
        )
        assertNotNull(fit)
        assertTrue(fit!!.stepReliable)
        assertEquals(346, fit.itemStep)
        assertEquals(6, fit.capacityWithoutPageBar)
        assertEquals(5, fit.capacityWithPageBar)
        assertEquals(5, fit.perPage)
        assertTrue(fit.needsPageBar)
    }

    @Test
    fun `容器高度未就绪或无子项时返回 null`() {
        assertNull(
            PageFitCalculator.calculate(
                childBottoms = intArrayOf(),
                firstChildTop = 0,
                containerHeight = 1000,
                paddingTop = 0,
                paddingBottom = 0,
                pageBarVisible = false,
                pageBarHeight = 100,
                pageStart = 0,
                totalItems = 5
            )
        )
        assertNull(
            PageFitCalculator.calculate(
                childBottoms = intArrayOf(200),
                firstChildTop = 0,
                containerHeight = 0,
                paddingTop = 0,
                paddingBottom = 0,
                pageBarVisible = false,
                pageBarHeight = 100,
                pageStart = 0,
                totalItems = 5
            )
        )
    }
}

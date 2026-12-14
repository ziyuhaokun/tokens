package com.ziyuhaokun.tokens.ui

import com.ziyuhaokun.tokens.data.NumberFormats
import com.ziyuhaokun.tokens.data.Range
import com.ziyuhaokun.tokens.data.UsageAgg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 首页图表窗口的纯函数面：档位切换、空数据、今天裁剪。
 * Compose 的实际渲染仍要在设备上看，这里锁住的是喂给它的数据形状。
 */
class DashboardModelTest {

    private fun points(vararg costs: Double): List<UsageAgg.TrendPoint> =
        costs.mapIndexed { i, cost ->
            UsageAgg.TrendPoint(label = "%02d".format(i), cost = cost, tokens = (cost * 100).toLong())
        }

    @Test
    fun `empty trend yields an empty window`() {
        val window = chartWindow(emptyList(), Range.D7)

        assertTrue(window.values.isEmpty())
        assertEquals("", window.startLabel)
        assertEquals("", window.endLabel)
    }

    @Test
    fun `today trims leading idle hours and ends with now`() {
        val trend = points(0.0, 0.0, 0.0, 1.0, 0.0, 2.0)

        val window = chartWindow(trend, Range.TODAY)

        assertEquals(listOf(1.0, 0.0, 2.0), window.values)
        assertEquals("03:00", window.startLabel)
        assertEquals("现在", window.endLabel)
        assertEquals(listOf("03:00", "04:00", "05:00"), window.pointLabels)
    }

    @Test
    fun `today without usage keeps the whole window`() {
        val trend = points(0.0, 0.0, 0.0)

        val window = chartWindow(trend, Range.TODAY)

        assertEquals(3, window.values.size)
        assertEquals("00:00", window.startLabel)
    }

    @Test
    fun `24h keeps every hourly slot`() {
        val trend = points(*DoubleArray(24) { it.toDouble() })

        val window = chartWindow(trend, Range.H24)

        assertEquals(24, window.values.size)
        assertEquals("00:00", window.startLabel)
        assertEquals("现在", window.endLabel)
    }

    @Test
    fun `daily ranges label the window start and end as today`() {
        val trend = points(*DoubleArray(7) { it.toDouble() })

        val window = chartWindow(trend, Range.D7)

        assertEquals(7, window.values.size)
        assertEquals("00", window.startLabel)
        assertEquals("今天", window.endLabel)
        assertEquals(7, window.pointLabels.size)
    }

    @Test
    fun `chart window carries presence for every point`() {
        val trend = listOf(
            UsageAgg.TrendPoint("00", 0.0, 0, present = false),
            UsageAgg.TrendPoint("01", 0.0, 0, present = true),
            UsageAgg.TrendPoint("02", 1.0, 100, present = true),
        )

        val window = chartWindow(trend, Range.D7)

        assertEquals(listOf(false, true, true), window.present)
        assertEquals(window.values.size, window.present.size)
    }

    @Test
    fun `description does not report zero for a missing latest slot`() {
        val nf = NumberFormats.DEFAULT
        val description = trendDescription(
            rangeLabel = "7D",
            nf = nf,
            total = 3.0,
            values = listOf(1.0, 2.0, 0.0),
            labels = listOf("12-01", "12-02", "12-03"),
            present = listOf(true, true, false),
        )

        assertTrue(description.contains("最新无数据"))
        assertTrue(description.contains("1 个时段无数据"))
    }
}

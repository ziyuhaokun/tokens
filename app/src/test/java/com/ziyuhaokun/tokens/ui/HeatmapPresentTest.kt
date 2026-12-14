package com.ziyuhaokun.tokens.ui

import com.ziyuhaokun.tokens.data.DayUsage
import com.ziyuhaokun.tokens.data.NumberFormats
import com.ziyuhaokun.tokens.data.YearMetric
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 热力格与明细文字的三态：缺失 / 真实 0 / 有用量。 */
class HeatmapPresentTest {

    private val date: LocalDate = LocalDate.of(2026, 12, 1)
    private val thresholds = doubleArrayOf(1.0, 2.0, 3.0)

    private fun day(cost: Double, tokens: Long, present: Boolean) =
        DayUsage(date = date, cost = cost, tokens = tokens, activeSeconds = 0L, present = present)

    @Test
    fun `missing day is blank while a real zero keeps the empty tint`() {
        assertEquals(
            HeatCell.Missing,
            heatCellOf(day(0.0, 0L, present = false), YearMetric.COST, thresholds),
        )
        assertEquals(
            HeatCell.Empty,
            heatCellOf(day(0.0, 0L, present = true), YearMetric.COST, thresholds),
        )
    }

    @Test
    fun `a present day still follows the colour ramp`() {
        assertEquals(
            HeatCell.Level1,
            heatCellOf(day(0.5, 10L, present = true), YearMetric.COST, thresholds),
        )
        assertEquals(
            HeatCell.Level4,
            heatCellOf(day(9.0, 10L, present = true), YearMetric.COST, thresholds),
        )
    }

    @Test
    fun `detail shows no data only for a missing day`() {
        val nf = NumberFormats.DEFAULT
        val missing = dayDetailValues(day(0.0, 0L, present = false), YearMetric.COST, nf)
        val zero = dayDetailValues(day(0.0, 0L, present = true), YearMetric.COST, nf)

        assertTrue(missing.missing)
        assertEquals("无数据", missing.primary)
        assertEquals("—", missing.secondary)
        assertFalse(zero.missing)
        assertEquals(nf.money(0.0), zero.primary)
        assertEquals(nf.tokens(0L), zero.secondary)
    }
}

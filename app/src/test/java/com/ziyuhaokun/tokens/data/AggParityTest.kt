package com.ziyuhaokun.tokens.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * C5 的证据测试：同一份 bucket，两条聚合路径必须折出同样的总额；
 * 补位（缺数据的时段补 0）则由各自视图决定，这里把差异原样记录下来。
 *
 * 说明：本文件不改生产代码，只记录现状，供拍板选 A / B / C。
 */
class AggParityTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val end: LocalDate = LocalDate.of(2026, 11, 20)
    private val now: ZonedDateTime = end.atTime(10, 30).atZone(zone)

    // ---------------------------------------------------------------- 折段一致

    @Test
    fun `trend and year agree on totals for the same window`() {
        val usage = usage(
            bucket(end, cost = 1.0, tokens = 100),
            bucket(end.minusDays(10), cost = 0.25, tokens = 25),
            bucket(end.minusDays(300), cost = 0.5, tokens = 50),
        )

        val trend = UsageAgg.trend(usage, Range.D365, zone, now)
        val year = YearAgg.build(usage, end, zone)

        assertEquals(1.75, trend.sumOf { it.cost }, 1e-9)
        assertEquals(1.75, year.totalCost, 1e-9)
        assertEquals(175L, trend.sumOf { it.tokens })
        assertEquals(175L, year.totalTokens)
    }

    @Test
    fun `both paths skip buckets without a start time`() {
        val usage = usage(
            bucket(end, cost = 1.0, tokens = 10),
            bucketWithMillis(0L, cost = 99.0, tokens = 999),
            bucketWithMillis(-1L, cost = 99.0, tokens = 999),
        )

        val trend = UsageAgg.trend(usage, Range.D7, zone, now)
        val year = YearAgg.build(usage, end, zone)

        assertEquals(1.0, trend.sumOf { it.cost }, 1e-9)
        assertEquals(10L, trend.sumOf { it.tokens })
        assertEquals(1.0, year.totalCost, 1e-9)
        assertEquals(10L, year.totalTokens)
        assertEquals(1, year.activeDays)
    }

    @Test
    fun `trend drops buckets outside its range while year clips to its own window`() {
        val usage = usage(
            bucket(end.minusDays(10), cost = 2.0, tokens = 20),
            bucket(end.minusDays(400), cost = 9.0, tokens = 90),
        )

        val trend7 = UsageAgg.trend(usage, Range.D7, zone, now)
        val trend365 = UsageAgg.trend(usage, Range.D365, zone, now)
        val year = YearAgg.build(usage, end, zone)

        // D7 只看 7 天：10 天前的那笔已经不显示。
        assertEquals(0.0, trend7.sumOf { it.cost }, 1e-9)
        // D365 与 YearAgg 的窗口对齐（今天 - 364 ~ 今天）。
        assertEquals(2.0, trend365.sumOf { it.cost }, 1e-9)
        assertEquals(2.0, year.totalCost, 1e-9)
    }

    // ---------------------------------------------------------------- 补位口径差异（特征测试）

    @Test
    fun `padding differs between trend and year and neither marks a real zero`() {
        val zeroDay = end.minusDays(2)
        val usage = usage(
            bucket(end.minusDays(3), cost = 1.0, tokens = 10),
            // 真实存在、但费用和 token 都是 0 的 bucket。
            bucket(zeroDay, cost = 0.0, tokens = 0),
        )

        val trend = UsageAgg.trend(usage, Range.D7, zone, now)
        val year = YearAgg.build(usage, end, zone)

        // 1. 长度口径不同：trend 跟着档位（D7 → 7 格），year 永远铺满 365 天。
        assertEquals(7, trend.size)
        assertEquals(365, year.days.size)

        // 2. trend 的数值仍是 0；C5-A 之后由 present = false 显式标记缺失。
        val missingDay = end.minusDays(1)
        val missing = trend.first { it.label == "${missingDay.monthValue}-${missingDay.dayOfMonth}" }
        assertEquals(0.0, missing.cost, 0.0)
        assertEquals(0L, missing.tokens)
        assertFalse(missing.present)

        // 3. year 的 hasUsage 仍是「有没有量」，它把「真实的 0」标成 false；
        //    「有没有数据」看 present，不靠值去猜。
        val zeroUsageDay = year.days.single { it.date == zeroDay }
        assertFalse("真实 0 与缺失在 hasUsage 上不可区分", zeroUsageDay.hasUsage)
        assertTrue("真实 0 仍然是一天有数据", zeroUsageDay.present)
        assertEquals(0.0, zeroUsageDay.cost, 0.0)
        assertEquals(0L, zeroUsageDay.tokens)

        // 4. 两条路径的缺失槽位数值仍是 0；present 是区分「假 0」的唯一依据。
        assertEquals(1, year.activeDays)
        assertEquals(1, trend.count { it.cost > 0.0 || it.tokens > 0L })
    }

    @Test
    fun `missing days are padded from opposite ends of the window`() {
        val usage = usage(bucket(end.minusDays(3), cost = 1.0, tokens = 10))

        val trend = UsageAgg.trend(usage, Range.D7, zone, now)
        val year = YearAgg.build(usage, end, zone)

        // trend 从「档位第一天」补到今天；year 从「365 天窗口第一天」补到最后一天。
        assertEquals("${end.minusDays(6).monthValue}-${end.minusDays(6).dayOfMonth}", trend.first().label)
        assertEquals(end.minusDays(364), year.days.first().date)
        assertEquals(end, year.days.last().date)
        // 两边缺失的日子都补 0，只是窗口宽度不同。
        assertEquals(0.0, trend.first().cost, 0.0)
        assertEquals(0.0, year.days.first().cost, 0.0)
    }

    // ---------------------------------------------------------------- 时区与夏令时

    @Test
    fun `fall back day folds two 01 hours into one local day but keeps two hourly slots`() {
        val ny = ZoneId.of("America/New_York")
        val day = LocalDate.of(2026, 11, 1)
        // 2026-11-01 01:30 EDT = 05:30Z；01:30 EST = 06:30Z：同一个本地小时出现两次。
        val usage = usage(
            bucketAt(Instant.parse("2026-11-01T05:30:00Z"), cost = 0.5),
            bucketAt(Instant.parse("2026-11-01T06:30:00Z"), cost = 0.25),
        )

        val year = YearAgg.build(usage, day, ny)
        val trend = UsageAgg.trend(usage, Range.TODAY, ny, ZonedDateTime.of(2026, 11, 1, 23, 30, 0, 0, ny))

        // 按日历日折：两笔都落在 2026-11-01，合成一天。
        assertEquals(0.75, year.days.single { it.date == day }.cost, 1e-9)
        // 按绝对小时补位：25 格，两个「01」各自拿到自己的费用。
        assertEquals(25, trend.size)
        assertEquals(listOf(0.5, 0.25), trend.filter { it.label == "01" }.map { it.cost })
    }

    @Test
    fun `spring forward day keeps 23 hourly slots while year still has one day`() {
        val ny = ZoneId.of("America/New_York")
        val day = LocalDate.of(2026, 3, 8)
        val usage = usage(bucketAt(Instant.parse("2026-03-08T07:30:00Z"), cost = 1.0))

        val trend = UsageAgg.trend(usage, Range.TODAY, ny, ZonedDateTime.of(2026, 3, 8, 23, 30, 0, 0, ny))
        val year = YearAgg.build(usage, day, ny)

        assertEquals(23, trend.size)
        assertTrue("02" !in trend.map { it.label })
        assertEquals(1.0, year.days.single { it.date == day }.cost, 1e-9)
    }

    // ---------------------------------------------------------------- helpers

    private fun bucket(date: LocalDate, cost: Double, tokens: Long) = bucketAt(
        date.atTime(12, 0).atZone(zone).toInstant(),
        cost = cost,
        tokens = tokens,
    )

    private fun bucketWithMillis(millis: Long, cost: Double, tokens: Long) = Bucket(
        source = "cli",
        model = "claude-sonnet",
        project = "tokens",
        hostname = "host-a",
        bucketStartMillis = millis,
        inputTokens = tokens,
        outputTokens = 0,
        cachedInputTokens = 0,
        reasoningOutputTokens = 0,
        cacheCreation5m = 0,
        cacheCreation1h = 0,
        estimatedCost = cost,
    )

    private fun bucketAt(instant: Instant, cost: Double, tokens: Long = 0L) = Bucket(
        source = "cli",
        model = "claude-sonnet",
        project = "tokens",
        hostname = "host-a",
        bucketStartMillis = instant.toEpochMilli(),
        inputTokens = tokens,
        outputTokens = 0,
        cachedInputTokens = 0,
        reasoningOutputTokens = 0,
        cacheCreation5m = 0,
        cacheCreation1h = 0,
        estimatedCost = cost,
    )

    private fun usage(vararg buckets: Bucket) = Usage(
        accountHandle = "me",
        buckets = buckets.toList(),
        sessions = emptyList(),
        hasAnyData = buckets.isNotEmpty(),
        names = UsageNames(),
        rawJson = "",
    )
}

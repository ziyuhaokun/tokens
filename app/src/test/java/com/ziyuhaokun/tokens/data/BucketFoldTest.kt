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
 * C5（拍板 A）：两条聚合路径共享折段，并用 `present` 显式区分「缺失」与「真实的 0」。
 *
 * 补位口径仍留在各自视图：trend 按档位、YearAgg 铺 365 天；
 * 但哪一格有数据、哪一格是补出来的，由同一份 [BucketFold] 回答。
 */
class BucketFoldTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val end: LocalDate = LocalDate.of(2026, 11, 20)
    private val now: ZonedDateTime = end.atTime(10, 30).atZone(zone)

    @Test
    fun `a real zero bucket is present while a padded day is missing`() {
        val zeroDay = end.minusDays(2)
        val usage = usage(
            // 真实存在、但费用和 token 都是 0 的 bucket。
            bucket(zeroDay, cost = 0.0, tokens = 0),
        )

        val trend = UsageAgg.trend(usage, Range.D7, zone, now)
        val zero = trend.single { it.label == label(zeroDay) }
        val missing = trend.single { it.label == label(end.minusDays(1)) }

        assertTrue("真实的 0 不能被标成缺失", zero.present)
        assertEquals(0.0, zero.cost, 0.0)
        assertFalse("补位出来的 0 必须显式标成缺失", missing.present)

        val year = YearAgg.build(usage, end, zone)
        assertTrue(year.days.single { it.date == zeroDay }.present)
        assertFalse(year.days.single { it.date == end.minusDays(1) }.present)
        // 值口径不变：真实 0 仍然不算「有用量」。
        assertFalse(year.days.single { it.date == zeroDay }.hasUsage)
        assertEquals(0, year.activeDays)
    }

    @Test
    fun `both paths share the non positive start guard and mark the rest missing`() {
        val usage = usage(
            bucketWithMillis(0L, cost = 9.0, tokens = 90),
            bucketWithMillis(-1L, cost = 9.0, tokens = 90),
        )

        val trend = UsageAgg.trend(usage, Range.D7, zone, now)
        val year = YearAgg.build(usage, end, zone)

        assertTrue("没有合法 bucket 的槽位全部是缺失", trend.none { it.present })
        assertTrue("没有合法 bucket 的日子全部是缺失", year.days.none { it.present })
        assertEquals(0.0, trend.sumOf { it.cost }, 0.0)
        assertEquals(0.0, year.totalCost, 0.0)
    }

    @Test
    fun `hourly slots mark presence by the absolute hour`() {
        // 2026-11-20 02:30Z = 上海 10:30，落在 10:00 槽。
        val usage = usage(bucketAt(Instant.parse("2026-11-20T02:30:00Z"), cost = 1.0))

        val trend = UsageAgg.trend(usage, Range.H24, zone, now)

        assertEquals(1, trend.count { it.present })
        assertEquals("10", trend.single { it.present }.label)
        assertEquals(1.0, trend.sumOf { it.cost }, 1e-9)
    }

    @Test
    fun `a session without buckets still makes the day present`() {
        val sessionDay = end.minusDays(5)
        val usage = Usage(
            accountHandle = "me",
            buckets = emptyList(),
            sessions = listOf(
                Session(
                    source = "cli",
                    project = "tokens",
                    activeSeconds = 120L,
                    startMillis = sessionDay.atTime(9, 0).atZone(zone).toInstant().toEpochMilli(),
                ),
            ),
            hasAnyData = true,
            names = UsageNames(),
            rawJson = "",
        )

        val day = YearAgg.build(usage, end, zone).days.single { it.date == sessionDay }

        assertTrue("有会话就是真实的一天", day.present)
        assertEquals(120L, day.activeSeconds)
        assertFalse("没有费用 / token 仍然不算有用量", day.hasUsage)
    }

    @Test
    fun `shared fold keeps the parity of totals and active days`() {
        val usage = usage(
            bucket(end, cost = 1.0, tokens = 100),
            bucket(end.minusDays(10), cost = 0.25, tokens = 25),
            bucket(end.minusDays(40), cost = 0.0, tokens = 0),
        )

        val trend = UsageAgg.trend(usage, Range.D365, zone, now)
        val year = YearAgg.build(usage, end, zone)

        assertEquals(year.totalCost, trend.sumOf { it.cost }, 1e-9)
        assertEquals(year.totalTokens, trend.sumOf { it.tokens })
        assertEquals(3, trend.count { it.present })
        assertEquals(3, year.days.count { it.present })
        // 真实的 0 不进 activeDays，但确实是被数据覆盖的一天。
        assertEquals(2, year.activeDays)
    }

    // ---------------------------------------------------------------- helpers

    private fun label(date: LocalDate): String = "${date.monthValue}-${date.dayOfMonth}"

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

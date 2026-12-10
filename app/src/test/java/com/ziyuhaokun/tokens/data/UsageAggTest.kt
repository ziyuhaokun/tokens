package com.ziyuhaokun.tokens.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class UsageAggTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val today: LocalDate = LocalDate.of(2026, 11, 20)
    private val fixedNow = ZonedDateTime.of(2026, 11, 20, 10, 30, 0, 0, zone)

    private fun bucket(
        source: String,
        date: LocalDate = today,
        hour: Int = 12,
        cost: Double = 0.0,
        input: Long = 0,
        output: Long = 0,
        cached: Long = 0,
        reasoning: Long = 0,
        cache5m: Long = 0,
        cache1h: Long = 0,
        hostname: String = "host-a",
        model: String = "claude-sonnet",
        project: String = "tokens",
    ) = Bucket(
        source = source,
        model = model,
        project = project,
        hostname = hostname,
        bucketStartMillis = date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli(),
        inputTokens = input,
        outputTokens = output,
        cachedInputTokens = cached,
        reasoningOutputTokens = reasoning,
        cacheCreation5m = cache5m,
        cacheCreation1h = cache1h,
        estimatedCost = cost,
    )

    private fun usage(
        buckets: List<Bucket> = emptyList(),
        sessions: List<Session> = emptyList(),
        names: UsageNames = UsageNames(),
    ) = Usage(
        accountHandle = "me",
        buckets = buckets,
        sessions = sessions,
        hasAnyData = buckets.isNotEmpty(),
        names = names,
        rawJson = "",
    )

    @Test
    fun `totals sum buckets and sessions`() {
        val buckets = listOf(
            bucket("cli", cost = 0.5, input = 100, output = 20, cached = 30, reasoning = 5, cache5m = 2, cache1h = 1),
            bucket("web", cost = 0.25, input = 10, output = 1, hostname = "host-b"),
            bucket("cli", cost = 1.25, hostname = ""),
        )
        val sessions = listOf(
            Session("cli", "tokens", activeSeconds = 600),
            Session("web", "tokens", activeSeconds = 300),
        )

        val totals = UsageAgg.totals(usage(buckets, sessions))

        assertEquals(2.0, totals.cost, 1e-9)
        // 158 = 100+20+30+5+2+1，缓存读、缓存写都算进总量
        assertEquals(169L, totals.tokens)
        assertEquals(30L, totals.cachedInput)
        assertEquals(900L, totals.activeSeconds)
        assertEquals(2, totals.sessions)
        // 空 hostname 不算一台机器
        assertEquals(2, totals.hosts)
        assertEquals(2, totals.sources)
    }

    @Test
    fun `totals of empty usage are zero`() {
        val totals = UsageAgg.totals(usage())

        assertEquals(0.0, totals.cost, 0.0)
        assertEquals(0L, totals.tokens)
        assertEquals(0, totals.sessions)
        assertEquals(0, totals.hosts)
        assertEquals(0, totals.sources)
    }

    @Test
    fun `bySource sorts by cost desc and resolves display names`() {
        val buckets = listOf(
            bucket("web", cost = 0.1, input = 10),
            bucket("cli", cost = 2.0, input = 20),
            bucket("cursor", cost = 0.5, input = 30),
            bucket("cli", cost = 1.0, input = 40),
        )
        val names = UsageNames(sources = mapOf("cli" to "Claude Code", "cursor" to "Cursor"))

        val rows = UsageAgg.bySource(usage(buckets, names = names))

        assertEquals(listOf("cli", "cursor", "web"), rows.map { it.key })
        assertEquals(listOf("Claude Code", "Cursor", "web"), rows.map { it.name })
        assertEquals(listOf(3.0, 0.5, 0.1), rows.map { it.cost })
        assertEquals(60L, rows.first().tokens)
    }

    @Test
    fun `trend length matches each range`() {
        val empty = usage()

        // TODAY 从本地零点铺到当前小时（10:30 → 00..10 共 11 格），H24 固定 24 格。
        assertEquals(11, UsageAgg.trend(empty, Range.TODAY, zone, fixedNow).size)
        assertEquals(24, UsageAgg.trend(empty, Range.H24, zone, fixedNow).size)
        assertEquals(7, UsageAgg.trend(empty, Range.D7, zone, fixedNow).size)
        assertEquals(30, UsageAgg.trend(empty, Range.D30, zone, fixedNow).size)
        assertEquals(90, UsageAgg.trend(empty, Range.D90, zone, fixedNow).size)
        assertEquals(180, UsageAgg.trend(empty, Range.D180, zone, fixedNow).size)
        assertEquals(365, UsageAgg.trend(empty, Range.D365, zone, fixedNow).size)
    }

    @Test
    fun `today trend labels are the hours from local midnight to now`() {
        val labels = UsageAgg.trend(usage(), Range.TODAY, zone, fixedNow).map { it.label }

        assertEquals((0..fixedNow.hour).map { "%02d".format(it) }, labels)
    }

    @Test
    fun `today trend has 23 slots on the spring forward day`() {
        val ny = ZoneId.of("America/New_York")
        val now = ZonedDateTime.of(2026, 3, 8, 23, 30, 0, 0, ny)

        val labels = UsageAgg.trend(usage(), Range.TODAY, ny, now).map { it.label }

        // 02:00 不存在：真实小时只有 23 个，不能造一个假 0 槽。
        assertEquals(23, labels.size)
        assertTrue("02" !in labels)
        assertTrue("03" in labels)
    }

    @Test
    fun `today trend has 25 slots on the fall back day`() {
        val ny = ZoneId.of("America/New_York")
        val now = ZonedDateTime.of(2026, 11, 1, 23, 30, 0, 0, ny)

        val labels = UsageAgg.trend(usage(), Range.TODAY, ny, now).map { it.label }

        // 01:00 出现两次：两个真实小时都要保留，不能被同一个键合并。
        assertEquals(25, labels.size)
        assertEquals(2, labels.count { it == "01" })
    }

    @Test
    fun `today trend puts a bucket in the label matching its hour`() {
        val point = UsageAgg.trend(
            usage(listOf(bucket("cli", date = today, hour = fixedNow.hour, cost = 0.5, input = 7))),
            Range.TODAY,
            zone,
            fixedNow,
        ).single { it.label == "%02d".format(fixedNow.hour) }

        assertEquals(0.5, point.cost, 1e-9)
        assertEquals(7L, point.tokens)
    }

    @Test
    fun `daily trend labels are month day pairs and every bucket today is counted`() {
        val points = UsageAgg.trend(
            usage(listOf(bucket("cli", date = today, cost = 0.5, input = 7))),
            Range.D7,
            zone,
            fixedNow,
        )

        assertEquals(7, points.size)
        assertEquals(7, points.map { it.label }.toSet().size)
        assertTrue(points.all { Regex("\\d{1,2}-\\d{1,2}").matches(it.label) })
        assertEquals(0.5, points.sumOf { it.cost }, 1e-9)
        assertEquals(7L, points.sumOf { it.tokens })
    }

    @Test
    fun `tokenComposition groups breakdown parts sorted desc and omits zeros`() {
        val buckets = listOf(
            bucket("cli", input = 100, output = 40, cached = 500, cache5m = 20, cache1h = 10, reasoning = 0),
            bucket("web", input = 50, output = 10, cached = 100, reasoning = 15),
        )

        val rows = UsageAgg.tokenComposition(usage(buckets))

        assertEquals(listOf("cache_read", "input", "output", "cache_write", "reasoning"), rows.map { it.key })
        assertEquals(listOf(600L, 150L, 50L, 30L, 15L), rows.map { it.tokens })
    }
}

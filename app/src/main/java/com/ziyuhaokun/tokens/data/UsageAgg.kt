package com.ziyuhaokun.tokens.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** 客户端的聚合口径，与 Windows 桌面端保持一致。 */
object UsageAgg {

    data class Totals(
        val cost: Double,
        val tokens: Long,
        val cachedInput: Long,
        val activeSeconds: Long,
        val sessions: Int,
        val hosts: Int,
        val sources: Int,
    )

    data class Row(
        val key: String,
        val name: String,
        val cost: Double,
        val tokens: Long,
        val sessions: Int = 0,
        val activeSeconds: Long = 0,
    )

    data class TrendPoint(val label: String, val cost: Double, val tokens: Long)

    fun totals(usage: Usage): Totals = Totals(
        cost = usage.buckets.sumOf { it.estimatedCost },
        tokens = usage.buckets.sumOf { it.tokens },
        cachedInput = usage.buckets.sumOf { it.cachedInputTokens },
        // 会话直接信服务端已按请求窗口裁剪。YearAgg 要按天摆放会话，才自己再过滤一次；
        // 这里的 totals 只求和，不再引入第二套窗口口径。
        activeSeconds = usage.sessions.sumOf { it.activeSeconds },
        sessions = usage.sessions.size,
        hosts = usage.buckets.map { it.hostname }.filter { it.isNotBlank() }.toSet().size,
        sources = usage.buckets.map { it.source }.toSet().size,
    )

    fun bySource(usage: Usage): List<Row> = rows(usage, keyOf = { it.source }, nameOf = { usage.sourceName(it) })

    fun byModel(usage: Usage): List<Row> = rows(usage, keyOf = { it.model }, nameOf = { usage.modelName(it) })

    /** Token 构成（输入 / 输出 / 缓存读 / 缓存写 / 推理），按用量降序过滤掉 0 项。 */
    fun tokenComposition(usage: Usage): List<Row> {
        var total = TokenBreakdown.ZERO
        for (bucket in usage.buckets) {
            total += bucket.breakdown
        }
        return listOf(
            Row(key = "cache_read", name = "缓存读", cost = 0.0, tokens = total.cacheRead),
            Row(key = "input", name = "输入", cost = 0.0, tokens = total.input),
            Row(key = "output", name = "输出", cost = 0.0, tokens = total.output),
            Row(key = "cache_write", name = "缓存写", cost = 0.0, tokens = total.cacheWrite),
            Row(key = "reasoning", name = "推理", cost = 0.0, tokens = total.reasoning),
        ).filter { it.tokens > 0L }.sortedByDescending { it.tokens }
    }

    fun byProject(usage: Usage): List<Row> {
        val sessionsByProject = usage.sessions.groupBy { it.project }
        return rows(
            usage,
            keyOf = { it.project },
            nameOf = { it },
            decorate = { row ->
                val list = sessionsByProject[row.key].orEmpty()
                row.copy(sessions = list.size, activeSeconds = list.sumOf { it.activeSeconds })
            },
        )
    }

    private fun rows(
        usage: Usage,
        keyOf: (Bucket) -> String,
        nameOf: (String) -> String,
        decorate: (Row) -> Row = { it },
    ): List<Row> {
        val map = LinkedHashMap<String, Row>()
        for (bucket in usage.buckets) {
            val key = keyOf(bucket)
            val current = map[key] ?: Row(key = key, name = nameOf(key), cost = 0.0, tokens = 0)
            map[key] = current.copy(
                cost = current.cost + bucket.estimatedCost,
                tokens = current.tokens + bucket.tokens,
            )
        }
        return map.values.map(decorate).sortedWith(compareByDescending<Row> { it.cost }.thenByDescending { it.tokens })
    }

    /** 今天/24H 走小时粒度，其余走天粒度；返回与范围严格对齐的定长序列。 */
    fun trend(
        usage: Usage,
        range: Range,
        zone: ZoneId = ZoneId.systemDefault(),
        now: ZonedDateTime = ZonedDateTime.now(zone),
    ): List<TrendPoint> {
        val cost = HashMap<Any, Double>()
        val tokens = HashMap<Any, Long>()

        if (range.isHourly) {
            // 槽位按绝对小时生成，不按 LocalDateTime 拼 24 个格子：
            // 夏令时切换日会少一小时或多一小时，固定 24 槽不是丢数据就是造出假 0。
            val end = now.truncatedTo(ChronoUnit.HOURS).toInstant()
            val slots: List<Instant> = if (range == Range.TODAY) {
                val start = now.toLocalDate().atStartOfDay(zone).toInstant()
                generateSequence(start) { it.plusSeconds(3_600) }
                    .takeWhile { it <= end }
                    .toList()
            } else {
                (23 downTo 0).map { end.minusSeconds(it * 3_600L) }
            }
            for (bucket in usage.buckets) {
                if (bucket.bucketStartMillis <= 0) continue
                val key = Instant.ofEpochMilli(bucket.bucketStartMillis).truncatedTo(ChronoUnit.HOURS)
                cost[key] = (cost[key] ?: 0.0) + bucket.estimatedCost
                tokens[key] = (tokens[key] ?: 0L) + bucket.tokens
            }
            return slots.map { slot ->
                TrendPoint(
                    label = "%02d".format(slot.atZone(zone).hour),
                    cost = cost[slot] ?: 0.0,
                    tokens = tokens[slot] ?: 0L,
                )
            }
        }

        val days = range.days
        for (bucket in usage.buckets) {
            if (bucket.bucketStartMillis <= 0) continue
            val key = Instant.ofEpochMilli(bucket.bucketStartMillis).atZone(zone).toLocalDate()
            cost[key] = (cost[key] ?: 0.0) + bucket.estimatedCost
            tokens[key] = (tokens[key] ?: 0L) + bucket.tokens
        }
        val today = now.toLocalDate()
        return (0 until days).map { offset ->
            val day: LocalDate = today.minusDays((days - 1 - offset).toLong())
            TrendPoint("${day.monthValue}-${day.dayOfMonth}", cost[day] ?: 0.0, tokens[day] ?: 0L)
        }
    }
}

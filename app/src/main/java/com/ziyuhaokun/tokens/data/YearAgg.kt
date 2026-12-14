package com.ziyuhaokun.tokens.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * 一天的量，热力图一格。
 *
 * [present] 为 false 表示这一天没有任何 bucket / 会话，是补位出来的；
 * [hasUsage] 仍然是「有没有量」的派生值，两者不能互相替代：
 * 真实存在但全 0 的一天 present = true、hasUsage = false。
 */
data class DayUsage(
    val date: LocalDate,
    val cost: Double,
    val tokens: Long,
    val activeSeconds: Long,
    val present: Boolean = true,
) {
    val hasUsage: Boolean get() = tokens > 0 || cost > 0.0
}

/** 过去一年（365 天，含今天）的按日视图。 */
data class YearData(
    val start: LocalDate,
    val end: LocalDate,
    val days: List<DayUsage>,
    val totalCost: Double,
    val totalTokens: Long,
    val activeDays: Int,
    val longestStreak: Int,
    val bestByCost: DayUsage?,
    val bestByTokens: DayUsage?,
) {
    val averageCostPerActiveDay: Double
        get() = if (activeDays <= 0) 0.0 else totalCost / activeDays

    val averageTokensPerActiveDay: Long
        get() = if (activeDays <= 0) 0L else Math.round(totalTokens.toDouble() / activeDays)

    /** 「最高一天」必须跟着当前指标走：费用最高那天不一定是 token 最多那天。 */
    fun bestDay(metric: YearMetric): DayUsage? = when (metric) {
        YearMetric.COST -> bestByCost
        YearMetric.TOKENS -> bestByTokens
    }
}

/**
 * 把半小时 bucket 折成「本地日」。
 *
 * 口径和仪表盘一致：一天的费用是当天所有 bucket 的 estimatedCost 之和，
 * token 用 Bucket.tokens（缓存读、缓存写都算进去）。会话按 firstMessageAt
 * 落到开始那天——和 CLI 把活跃时间记在起始半小时桶的做法一致。
 */
object YearAgg {

    const val DAYS = 365

    fun build(usage: Usage, endDate: LocalDate, zone: ZoneId = ZoneId.systemDefault()): YearData {
        val start = endDate.minusDays((DAYS - 1).toLong())

        // 守卫与归日只由 BucketFold 写一份；窗口裁剪留在这一层。
        val folded = BucketFold.byDay(usage.buckets, zone)

        val active = HashMap<LocalDate, Long>()
        for (session in usage.sessions) {
            if (session.startMillis <= 0L) continue
            val day = Instant.ofEpochMilli(session.startMillis).atZone(zone).toLocalDate()
            if (day < start || day > endDate) continue
            active[day] = (active[day] ?: 0L) + session.activeSeconds
        }

        val days = (0 until DAYS).map { offset ->
            val date = start.plusDays(offset.toLong())
            val total = folded[date]
            val activeSeconds = active[date] ?: 0L
            DayUsage(
                date = date,
                cost = total?.cost ?: 0.0,
                tokens = total?.tokens ?: 0L,
                activeSeconds = activeSeconds,
                // 有 bucket 或会话就是真实的一天；即使值全 0 也不能标成缺失。
                present = total != null || active.containsKey(date),
            )
        }

        var streak = 0
        var bestStreak = 0
        var bestCost: DayUsage? = null
        var bestTokens: DayUsage? = null
        for (day in days) {
            if (day.hasUsage) {
                streak++
                if (streak > bestStreak) bestStreak = streak
                if (bestCost == null || day.cost > bestCost.cost) bestCost = day
                if (bestTokens == null || day.tokens > bestTokens.tokens) bestTokens = day
            } else {
                streak = 0
            }
        }

        return YearData(
            start = start,
            end = endDate,
            days = days,
            totalCost = days.sumOf { it.cost },
            totalTokens = days.sumOf { it.tokens },
            activeDays = days.count { it.hasUsage },
            longestStreak = bestStreak,
            bestByCost = bestCost,
            bestByTokens = bestTokens,
        )
    }
}

/** 热力图看哪个指标。色阶按这个切，不按界面上的文案。 */
enum class YearMetric(val label: String) {
    COST("费用"),
    TOKENS("Tokens"),
}

/**
 * 用非零日的分位数当色阶阈值：不同账号的量级差几个数量级，固定阈值会一片死黑。
 *
 * 阈值必须是 Double：取整会把 $0.3 和 $1.9 压成同一档，小额日全都一个颜色。
 */
internal fun thresholds(data: YearData, metric: YearMetric): DoubleArray {
    val values = data.days.map { valueOf(it, metric) }.filter { it > 0.0 }.sorted()
    if (values.isEmpty()) return doubleArrayOf(0.0, 0.0, 0.0)
    fun at(p: Double): Double = values[((values.size - 1) * p).toInt()]
    return doubleArrayOf(at(0.4), at(0.7), at(0.9))
}

internal fun levelOf(day: DayUsage?, metric: YearMetric, thresholds: DoubleArray): Int {
    if (day == null || !day.hasUsage) return 0
    val value = valueOf(day, metric)
    return when {
        value <= thresholds[0] -> 1
        value <= thresholds[1] -> 2
        value <= thresholds[2] -> 3
        else -> 4
    }
}

private fun valueOf(day: DayUsage?, metric: YearMetric): Double =
    when (metric) {
        YearMetric.COST -> day?.cost ?: 0.0
        YearMetric.TOKENS -> (day?.tokens ?: 0L).toDouble()
    }

package com.ziyuhaokun.tokens.ui

import com.ziyuhaokun.tokens.data.NumberFormats
import com.ziyuhaokun.tokens.data.Range
import com.ziyuhaokun.tokens.data.Usage
import com.ziyuhaokun.tokens.data.UsageAgg
import kotlin.math.roundToInt

/** 分布卡片可切换的计量维度（对齐桌面端 ModernMetricSwitch）。 */
internal enum class DetailMetric(val label: String) {
    COST("费用"),
    TOKENS("Token"),
}

/** 首页要展示的全部聚合结果。按 (usage, range) 算一次，不在每次重组时重算。 */
internal class DashboardModel(
    val totals: UsageAgg.Totals,
    val chart: ChartWindow,
    val bySource: List<UsageAgg.Row>,
    val byModel: List<UsageAgg.Row>,
    val tokenComposition: List<UsageAgg.Row>,
    val byProject: List<UsageAgg.Row>,
)

/** 图上实际画哪一段 + 两端标签。 */
internal class ChartWindow(
    val values: List<Double>,
    val startLabel: String,
    val endLabel: String,
    val pointLabels: List<String> = emptyList(),
    /** 与 [values] 一一对应。false = 这个槽位没有数据，是补位出来的 0。 */
    val present: List<Boolean> = emptyList(),
)

internal fun buildModel(usage: Usage, range: Range): DashboardModel = DashboardModel(
    totals = UsageAgg.totals(usage),
    chart = chartWindow(UsageAgg.trend(usage, range), range),
    bySource = UsageAgg.bySource(usage),
    byModel = UsageAgg.byModel(usage),
    tokenComposition = UsageAgg.tokenComposition(usage),
    byProject = UsageAgg.byProject(usage),
)

/**
 * 「今天」只画到当前小时，并从第一个有用量的小时开始（桌面端「9:00 → 现在」）。
 */
internal fun chartWindow(trend: List<UsageAgg.TrendPoint>, range: Range): ChartWindow {
    if (trend.isEmpty()) return ChartWindow(emptyList(), "", "")
    return when (range) {
        Range.TODAY -> {
            // trend 已经是从零点到当前小时的槽位（夏令时日照实多/少一小时），
            // 这里只裁掉开头没有用量的时段，不再按墙钟小时当下标。
            val firstActive = trend.indexOfFirst { it.cost > 0.0 || it.tokens > 0 }
            val start = if (firstActive < 0) 0 else firstActive
            val slice = trend.subList(start, trend.size)
            ChartWindow(
                values = slice.map { it.cost },
                startLabel = "${slice.first().label}:00",
                endLabel = "现在",
                pointLabels = slice.map { "${it.label}:00" },
                present = slice.map { it.present },
            )
        }

        Range.H24 -> ChartWindow(
            values = trend.map { it.cost },
            startLabel = "${trend.first().label}:00",
            endLabel = "现在",
            pointLabels = trend.map { "${it.label}:00" },
            present = trend.map { it.present },
        )
        else -> ChartWindow(
            values = trend.map { it.cost },
            startLabel = trend.first().label,
            endLabel = "今天",
            pointLabels = trend.map { it.label },
            present = trend.map { it.present },
        )
    }
}

internal fun metricValue(row: UsageAgg.Row, metric: DetailMetric): Double =
    if (metric == DetailMetric.COST) row.cost else row.tokens.toDouble()

internal fun formatMetricValue(value: Double, metric: DetailMetric, nf: NumberFormats): String =
    if (metric == DetailMetric.COST) nf.money(value) else nf.tokens(value.toLong())

/** 环心金额：超过 100 省去小数位，保证 6 位数字在 88dp 环心里依然清晰。 */
internal fun formatCenterCost(cost: Double, nf: NumberFormats): String {
    val parts = nf.moneyParts(cost)
    val integer = parts.symbol + parts.integer
    return if (parts.integerDigits.length >= 3) integer else integer + parts.decimals
}

internal fun formatShare(share: Double): String {
    val pct = (share * 100.0).roundToInt()
    return when {
        pct == 0 && share > 0.0 -> "<1%"
        else -> "$pct%"
    }
}

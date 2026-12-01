package com.ziyuhaokun.tokens.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ziyuhaokun.tokens.data.NumberFormats
import com.ziyuhaokun.tokens.data.Range
import com.ziyuhaokun.tokens.data.Usage
import com.ziyuhaokun.tokens.data.UsageAgg
import java.time.LocalTime
import kotlin.math.roundToInt

/** 分布卡片可切换的计量维度（对齐桌面端 ModernMetricSwitch）。 */
private enum class DetailMetric(val label: String) {
    COST("费用"),
    TOKENS("Token"),
}

/** 首页要展示的全部聚合结果。按 (usage, range) 算一次，不在每次重组时重算。 */
private class DashboardModel(
    val totals: UsageAgg.Totals,
    val chart: ChartWindow,
    val bySource: List<UsageAgg.Row>,
    val byModel: List<UsageAgg.Row>,
    val tokenComposition: List<UsageAgg.Row>,
    val byProject: List<UsageAgg.Row>,
)

/** 图上实际画哪一段 + 两端标签。 */
private class ChartWindow(
    val values: List<Double>,
    val startLabel: String,
    val endLabel: String,
    val pointLabels: List<String> = emptyList(),
)

private fun buildModel(usage: Usage, range: Range): DashboardModel = DashboardModel(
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
private fun chartWindow(trend: List<UsageAgg.TrendPoint>, range: Range): ChartWindow {
    if (trend.isEmpty()) return ChartWindow(emptyList(), "", "")
    return when (range) {
        Range.TODAY -> {
            val end = LocalTime.now().hour.coerceIn(1, trend.lastIndex)
            val firstActive = trend.indexOfFirst { it.cost > 0.0 || it.tokens > 0 }
            val start = when {
                firstActive < 0 -> 0
                firstActive >= end -> end - 1
                else -> firstActive
            }
            val slice = trend.subList(start, end + 1)
            ChartWindow(slice.map { it.cost }, "${slice.first().label}:00", "现在", slice.map { "${it.label}:00" })
        }

        Range.H24 -> ChartWindow(trend.map { it.cost }, "${trend.first().label}:00", "现在", trend.map { "${it.label}:00" })
        else -> ChartWindow(trend.map { it.cost }, trend.first().label, "今天", trend.map { it.label })
    }
}

@Composable
fun DashboardScreen(
    state: DashboardState,
    tab: AppTab,
    onTab: (AppTab) -> Unit,
    onRange: (Range) -> Unit,
    onRefresh: () -> Unit,
    onSettings: () -> Unit,
    onPrint: () -> Unit,
) {
    val usage = state.usage
    ScreenScaffold(refreshing = state.loading, onRefresh = onRefresh) {
        Spacer(Modifier.height(8.dp))

        ScreenHeader(
            subtitle = Fmt.handle(usage?.accountHandle),
            tab = tab,
            onTab = onTab,
            onSettings = onSettings,
        )

        Spacer(Modifier.height(6.dp))
        RangeTabs(selected = state.range, onSelect = onRange)
        Spacer(Modifier.height(8.dp))

        if (state.error != null) {
            ErrorCard(message = state.error, staleAt = if (state.stale) state.fetchedAt else null)
            Spacer(Modifier.height(TokensSpace.CardGap))
        }

        if (usage == null) {
            EmptyCard(loading = state.loading)
        } else {
            val model = remember(usage, state.range) { buildModel(usage, state.range) }
            val totals = model.totals

            HeroCard(
                range = state.range,
                totals = totals,
                chart = model.chart,
                loading = state.loading,
                onPrint = onPrint,
            )

            Spacer(Modifier.height(TokensSpace.CardGap))
            if (isLargeText()) {
                CacheCard(cachedInput = totals.cachedInput, tokens = totals.tokens)
                Spacer(Modifier.height(TokensSpace.CardGap))
                ActivityCard(
                    activeSeconds = totals.activeSeconds,
                    sessions = totals.sessions,
                    hosts = totals.hosts,
                )
            } else {
                Row(
                    modifier = Modifier.height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(TokensSpace.CardGap),
                ) {
                    CacheCard(
                        cachedInput = totals.cachedInput,
                        tokens = totals.tokens,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    ActivityCard(
                        activeSeconds = totals.activeSeconds,
                        sessions = totals.sessions,
                        hosts = totals.hosts,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }

            // 分布环卡片区：对齐 vibe-usage-app ModernDetailsSection（72 格彩色刻度环 + Top3 色块行 + 可展开其余）
            var sourceMetric by rememberSaveable { mutableStateOf(DetailMetric.COST) }
            var modelMetric by rememberSaveable { mutableStateOf(DetailMetric.COST) }
            var projectMetric by rememberSaveable { mutableStateOf(DetailMetric.COST) }

            Spacer(Modifier.height(TokensSpace.CardGap))
            DistributionCard(
                title = "工具分布",
                rows = model.bySource,
                metric = sourceMetric,
                onMetric = { sourceMetric = it },
            )

            Spacer(Modifier.height(TokensSpace.CardGap))
            DistributionCard(
                title = "模型分布",
                rows = model.byModel,
                metric = modelMetric,
                onMetric = { modelMetric = it },
            )

            Spacer(Modifier.height(TokensSpace.CardGap))
            DistributionCard(
                title = "Token 构成",
                rows = model.tokenComposition,
                metric = DetailMetric.TOKENS,
                onMetric = null,
            )

            val projects = model.byProject
            val onlyUnknown = projects.isNotEmpty() && projects.all { it.key == "unknown" }
            Spacer(Modifier.height(TokensSpace.CardGap))
            if (onlyUnknown) {
                SoftCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CardLabel("项目分布")
                        Spacer(Modifier.weight(1f))
                        SmallLabel("未上传项目名", color = Palette.Dim)
                    }
                }
            } else {
                DistributionCard(
                    title = "项目分布",
                    rows = projects,
                    metric = projectMetric,
                    onMetric = { projectMetric = it },
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Footer(
            fetchedAt = state.fetchedAt,
            stale = state.stale,
            loading = state.loading,
            onRefresh = onRefresh,
        )
        Spacer(Modifier.height(18.dp))
    }
}

@Composable
private fun HeroCard(
    range: Range,
    totals: UsageAgg.Totals,
    chart: ChartWindow,
    loading: Boolean,
    onPrint: () -> Unit,
) {
    val nf = LocalNumberFormats.current
    val (integer, _) = nf.moneyParts(totals.cost)
    SoftCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CardLabel("近期消耗")
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (loading) "刷新中…" else range.label,
                color = Palette.Dim,
                fontSize = TokensType.Micro,
                fontFamily = if (!loading && range != Range.TODAY) NumericFont else AppFont,
            )
            Spacer(Modifier.weight(1f))
            TextAction(text = "打印小票", onClick = onPrint, modifier = Modifier.offset(x = 10.dp))
        }

        Spacer(Modifier.height(2.dp))

        val large = isLargeText()
        val moneySize = when {
            !large -> TokensType.Display
            isExtraLargeText() -> 32.sp
            else -> 38.sp
        }
        val stacked = large || integer.length >= 7
        if (stacked) {
            AnimatedBigMoney(cost = totals.cost, size = moneySize)
            SmallLabel("预估费用")
            Spacer(Modifier.height(12.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StatPair("Token", nf.tokens(totals.tokens))
                StatPair("活跃", Fmt.duration(totals.activeSeconds))
            }
        } else {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(modifier = Modifier.weight(1f)) {
                    AnimatedBigMoney(cost = totals.cost, size = moneySize)
                    SmallLabel("预估费用")
                }
                Column(
                    horizontalAlignment = Alignment.Start,
                    modifier = Modifier.padding(bottom = 2.dp),
                ) {
                    StatPair("Token", nf.tokens(totals.tokens))
                    Spacer(Modifier.height(6.dp))
                    StatPair("活跃", Fmt.duration(totals.activeSeconds))
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        AreaChart(
            values = chart.values,
            startLabel = chart.startLabel,
            endLabel = chart.endLabel,
            height = 148.dp,
            description = trendDescription(range.label, nf, totals.cost, chart.values, chart.pointLabels),
            pointLabels = chart.pointLabels,
            formatValue = { nf.money(it) },
        )
    }
}

@Composable
private fun AnimatedBigMoney(cost: Double, size: TextUnit) {
    val nf = LocalNumberFormats.current
    val shown = rememberCountUp(target = cost)
    val (integer, decimals) = nf.moneyParts(shown)
    BigMoney(
        integer = integer,
        decimals = decimals,
        size = size,
        sizing = nf.moneyParts(cost),
        modifier = Modifier.semantics { contentDescription = nf.money(cost) },
    )
}

@Composable
private fun CacheCard(cachedInput: Long, tokens: Long, modifier: Modifier = Modifier) {
    val nf = LocalNumberFormats.current
    val ratio = if (tokens > 0) (cachedInput.toFloat() / tokens.toFloat()) else 0f
    SoftCard(
        modifier = modifier,
        contentPadding = TokensSpace.CardPaddingCompact,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        CardLabel("缓存读")
        Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            DialRing(
                progress = ratio,
                value = "${(ratio * 100).toInt()}",
                size = 104.dp,
                description = "缓存读占 tokens ${(ratio * 100).toInt()}%",
            )
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            Column {
                SmallLabel("缓存读", color = Palette.Dim)
                Text(
                    text = nf.tokens(cachedInput),
                    color = Palette.TextSoft,
                    fontSize = TokensType.Value,
                    fontWeight = FontWeight.Medium,
                    fontFamily = NumericFont,
                )
            }
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                SmallLabel("总计", color = Palette.Dim)
                Text(
                    text = nf.tokens(tokens),
                    color = Palette.TextSoft,
                    fontSize = TokensType.Value,
                    fontWeight = FontWeight.Medium,
                    fontFamily = NumericFont,
                )
            }
        }
    }
}

@Composable
private fun ActivityCard(
    activeSeconds: Long,
    sessions: Int,
    hosts: Int,
    modifier: Modifier = Modifier,
) {
    SoftCard(
        modifier = modifier,
        contentPadding = TokensSpace.CardPaddingCompact,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        CardLabel("活跃")
        Column(modifier = Modifier.padding(vertical = 10.dp)) {
            FitText(
                text = Fmt.duration(activeSeconds),
                color = Palette.Text,
                size = if (isLargeText()) 26.sp else 30.sp,
                letterSpacing = (-0.8).sp,
            )
            Spacer(Modifier.height(2.dp))
            SmallLabel("生成耗时", color = Palette.Dim)
        }
        Column {
            StatPair("Sessions", sessions.toString())
            Spacer(Modifier.height(6.dp))
            StatPair("设备", "${hosts}台")
            if (sessions == 0) {
                Spacer(Modifier.height(8.dp))
                SmallLabel("服务端无 sessions", color = Palette.Dim)
            }
        }
    }
}

/**
 * 分布环卡片（移植自 vibe-usage-app ModernDetailCard）：
 * - 标题行：左标题 + 右侧可选「费用 / Token」无框胶囊切换
 * - 主体：标准字号左 72 格分段刻度环 + 右排行色块表；大字号自动切上下排
 * - 色板：Top 3 用蓝 / 青 / 紫红，其余折叠为灰色「其余 N 个」可点展开
 */
@Composable
private fun DistributionCard(
    title: String,
    rows: List<UsageAgg.Row>,
    metric: DetailMetric,
    onMetric: ((DetailMetric) -> Unit)?,
) {
    val nf = LocalNumberFormats.current
    val colors = LocalTokensColors.current
    val rankPalette = remember(colors) {
        listOf(colors.rankBlue, colors.rankTeal, colors.rankMagenta)
    }

    val sorted = remember(rows, metric) {
        val list = if (metric == DetailMetric.COST) {
            rows.sortedWith(compareByDescending<UsageAgg.Row> { it.cost }.thenByDescending { it.tokens })
        } else {
            rows.sortedWith(compareByDescending<UsageAgg.Row> { it.tokens }.thenByDescending { it.cost })
        }
        list.filter { metricValue(it, metric) > 0.0 }
    }

    val total = remember(sorted, metric) { sorted.sumOf { metricValue(it, metric) } }
    // 前 3 项直接分配主色；正好 4 项时全部展示（第 4 项灰），超过 4 项则第 4 行显示「其余 N 个」可展开。
    val topCount = if (sorted.size <= 4) sorted.size else 3
    val listed = remember(sorted, topCount) { sorted.take(topCount) }
    val collapsed = remember(sorted, topCount) { if (sorted.size > 4) sorted.drop(3) else emptyList() }
    val remainderTotal = remember(collapsed, metric) { collapsed.sumOf { metricValue(it, metric) } }

    var expanded by remember(title, sorted) { mutableStateOf(false) }

    val segments = remember(listed, collapsed, remainderTotal, rankPalette, colors.rankGray, metric) {
        buildList {
            listed.forEachIndexed { index, row ->
                val swatch = rankPalette.getOrElse(index) { colors.rankGray }
                add(RingSegment(metricValue(row, metric), swatch))
            }
            if (collapsed.isNotEmpty() && remainderTotal > 0.0) {
                add(RingSegment(remainderTotal, colors.rankGray))
            }
        }
    }

    val centerValue = when {
        total <= 0.0 -> "—"
        metric == DetailMetric.COST -> formatCenterCost(total, nf)
        else -> nf.tokens(total.toLong())
    }

    SoftCard(contentPadding = TokensSpace.CardPaddingCompact) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CardLabel(title)
            Spacer(Modifier.weight(1f))
            if (onMetric != null) {
                ModernPillSwitch(
                    options = listOf(DetailMetric.COST to "费用", DetailMetric.TOKENS to "Token"),
                    selected = metric,
                    onSelect = onMetric,
                    monoLabel = { it == DetailMetric.TOKENS },
                    minTouchHeight = 32.dp,
                    pillHeight = 22.dp,
                    horizontalPadding = 8.dp,
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        if (sorted.isEmpty()) {
            Text(
                text = "暂无数据",
                color = Palette.Dim,
                fontSize = TokensType.Caption,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        } else if (isLargeText()) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                DistributionRing(
                    segments = segments,
                    centerValue = centerValue,
                    centerLabel = metric.label,
                    size = 96.dp,
                    monoLabel = metric == DetailMetric.TOKENS,
                )
            }
            DistributionRows(
                listed = listed,
                collapsed = collapsed,
                remainderTotal = remainderTotal,
                total = total,
                metric = metric,
                rankPalette = rankPalette,
                graySwatch = colors.rankGray,
                expanded = expanded,
                onToggleExpanded = { expanded = !expanded },
                nf = nf,
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                DistributionRing(
                    segments = segments,
                    centerValue = centerValue,
                    centerLabel = metric.label,
                    size = 88.dp,
                    monoLabel = metric == DetailMetric.TOKENS,
                )
                Column(modifier = Modifier.weight(1f)) {
                    DistributionRows(
                        listed = listed,
                        collapsed = collapsed,
                        remainderTotal = remainderTotal,
                        total = total,
                        metric = metric,
                        rankPalette = rankPalette,
                        graySwatch = colors.rankGray,
                        expanded = expanded,
                        onToggleExpanded = { expanded = !expanded },
                        nf = nf,
                    )
                }
            }
        }
    }
}

@Composable
private fun DistributionRows(
    listed: List<UsageAgg.Row>,
    collapsed: List<UsageAgg.Row>,
    remainderTotal: Double,
    total: Double,
    metric: DetailMetric,
    rankPalette: List<Color>,
    graySwatch: Color,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    nf: NumberFormats,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        listed.forEachIndexed { index, row ->
            val v = metricValue(row, metric)
            DistributionRowItem(
                swatch = rankPalette.getOrElse(index) { graySwatch },
                name = row.name,
                value = formatMetricValue(v, metric, nf),
                share = if (total > 0.0) v / total else 0.0,
            )
        }
        if (collapsed.isNotEmpty()) {
            DistributionRowItem(
                swatch = graySwatch,
                name = if (expanded) "收起其余 ${collapsed.size} 项" else "其余 ${collapsed.size} 项",
                value = formatMetricValue(remainderTotal, metric, nf),
                share = if (total > 0.0) remainderTotal / total else 0.0,
                secondary = true,
                onClick = onToggleExpanded,
            )
            if (expanded) {
                Spacer(Modifier.height(4.dp))
                HairlineDivider()
                Spacer(Modifier.height(4.dp))
                collapsed.forEach { row ->
                    val v = metricValue(row, metric)
                    DistributionRowItem(
                        swatch = graySwatch,
                        name = row.name,
                        value = formatMetricValue(v, metric, nf),
                        share = if (total > 0.0) v / total else 0.0,
                    )
                }
            }
        }
    }
}

@Composable
private fun DistributionRowItem(
    swatch: Color,
    name: String,
    value: String,
    share: Double,
    secondary: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val shareText = formatShare(share)
    val rowModifier = Modifier
        .fillMaxWidth()
        .then(
            if (onClick != null) {
                Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(role = Role.Button, onClick = onClick)
            } else {
                Modifier
            },
        )
        .padding(vertical = 4.dp)
        .semantics(mergeDescendants = true) {
            contentDescription = "$name，$value，$shareText"
        }

    Row(
        modifier = rowModifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(swatch),
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = name,
            color = if (secondary) Palette.Muted else Palette.Text,
            fontSize = TokensType.Label,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            color = if (secondary) Palette.Muted else Palette.Text,
            fontSize = TokensType.Label,
            fontWeight = FontWeight.Medium,
            fontFamily = NumericFont,
            letterSpacing = (-0.2).sp,
            maxLines = 1,
        )
        Text(
            text = shareText,
            color = Palette.Muted,
            fontSize = TokensType.Micro,
            fontFamily = NumericFont,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(34.dp),
        )
    }
}

private fun metricValue(row: UsageAgg.Row, metric: DetailMetric): Double =
    if (metric == DetailMetric.COST) row.cost else row.tokens.toDouble()

private fun formatMetricValue(value: Double, metric: DetailMetric, nf: NumberFormats): String =
    if (metric == DetailMetric.COST) nf.money(value) else nf.tokens(value.toLong())

/** 环心金额：超过 100 省去小数位，保证 6 位数字在 88dp 环心里依然清晰。 */
private fun formatCenterCost(cost: Double, nf: NumberFormats): String {
    val (integer, decimals) = nf.moneyParts(cost)
    val digitsOnly = integer.filter { it.isDigit() }
    return if (digitsOnly.length >= 3) integer else integer + decimals
}

private fun formatShare(share: Double): String {
    val pct = (share * 100.0).roundToInt()
    return when {
        pct == 0 && share > 0.0 -> "<1%"
        else -> "$pct%"
    }
}

@Composable
internal fun ErrorCard(message: String, staleAt: Long?) {
    SoftCard(contentPadding = TokensSpace.CardPaddingCompact) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(Palette.Warn),
            )
            Spacer(Modifier.width(8.dp))
            Text(text = message, color = Palette.Warn, fontSize = TokensType.Body, fontWeight = FontWeight.Medium)
        }
        if (staleAt != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "显示上次缓存 · ${Fmt.clock(staleAt)}",
                color = Palette.Dim,
                fontSize = TokensType.Caption,
                fontFamily = NumericFont,
            )
        }
    }
}

@Composable
internal fun EmptyCard(loading: Boolean) {
    SoftCard {
        Text(
            text = if (loading) "正在拉取…" else "暂无数据",
            color = Palette.TextSoft,
            fontSize = TokensType.CardTitle,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "当前区间没有记录，桌面端或 CLI 同步后将自动显示。",
            color = Palette.Dim,
            fontSize = TokensType.Caption,
            lineHeight = 18.sp,
        )
    }
}

/** 底栏：状态圆点（对齐桌面端 Modern 正常亮白、陈旧灰暗）+ 更新时间 + 刷新。 */
@Composable
internal fun Footer(fetchedAt: Long?, stale: Boolean, loading: Boolean, onRefresh: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (stale) Palette.Dim else Palette.Ok),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "更新于 ${Fmt.clock(fetchedAt)} · ${Fmt.ago(fetchedAt)}",
            color = Palette.Muted,
            fontSize = TokensType.Micro,
            fontFamily = NumericFont,
            modifier = Modifier.weight(1f),
        )
        TextAction(
            text = if (loading) "刷新中…" else "刷新",
            onClick = onRefresh,
            enabled = !loading,
        )
    }
}

/**
 * 趋势图给读屏用的整段描述。
 */
internal fun trendDescription(
    rangeLabel: String,
    nf: NumberFormats,
    total: Double,
    values: List<Double>,
    labels: List<String>,
): String {
    val peakIndex = values.indices.maxByOrNull { values[it] }
    val peak = if (peakIndex != null && values[peakIndex] > 0.0) {
        val at = labels.getOrNull(peakIndex)?.takeIf { it.isNotBlank() }?.let { "（$it）" }.orEmpty()
        "，最高 ${nf.money(values[peakIndex])}$at"
    } else {
        ""
    }
    val latest = values.lastOrNull()?.let { "，最新 ${nf.money(it)}" }.orEmpty()
    return "$rangeLabel 费用趋势，合计 ${nf.money(total)}$peak$latest"
}

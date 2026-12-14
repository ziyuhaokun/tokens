package com.ziyuhaokun.tokens.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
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
import com.ziyuhaokun.tokens.data.UsageAgg

@Composable
internal fun HeroCard(
    range: Range,
    totals: UsageAgg.Totals,
    chart: ChartWindow,
    loading: Boolean,
    onPrint: () -> Unit,
) {
    val nf = LocalNumberFormats.current
    val parts = nf.moneyParts(totals.cost)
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
            // 32dp 而不是 44dp：标题行不该被点击区撑高，2dp 的紧致间距才看得出来。
            TextAction(text = "打印小票", onClick = onPrint, minHeight = 32.dp, flushEnd = true)
        }

        val large = isLargeText()
        val moneySize = when {
            !large -> TokensType.Display
            isExtraLargeText() -> 32.sp
            else -> 38.sp
        }
        // 折行阈值保持含货币符号的旧口径，字号档位不因 C4 改变。
        val stacked = large || (parts.symbol + parts.integer).length >= 7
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
            description = trendDescription(range.label, nf, totals.cost, chart.values, chart.pointLabels, chart.present),
            pointLabels = chart.pointLabels,
            formatValue = { nf.money(it) },
            present = chart.present,
        )
    }
}

@Composable
private fun AnimatedBigMoney(cost: Double, size: TextUnit) {
    val nf = LocalNumberFormats.current
    val shown = rememberCountUp(target = cost)
    val shownParts = nf.moneyParts(shown)
    BigMoney(
        integer = shownParts.integer,
        decimals = shownParts.decimals,
        symbol = shownParts.symbol,
        size = size,
        sizing = nf.moneyParts(cost),
        modifier = Modifier.semantics { contentDescription = nf.money(cost) },
    )
}

/** 中间内容带高度：缓存环与活跃时长共用，保证两张等高卡的中段有同一条水平线。 */
private val MiddleBand = 112.dp

@Composable
internal fun CacheCard(cachedInput: Long, tokens: Long, modifier: Modifier = Modifier) {
    val nf = LocalNumberFormats.current
    val ratio = if (tokens > 0) (cachedInput.toFloat() / tokens.toFloat()) else 0f
    SoftCard(
        modifier = modifier,
        contentPadding = TokensSpace.CardPaddingCompact,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        CardLabel("缓存")
        Box(
            modifier = Modifier.fillMaxWidth().height(MiddleBand),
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
                SmallLabel("读取", color = Palette.Dim)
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
internal fun ActivityCard(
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
        Box(
            modifier = Modifier.fillMaxWidth().height(MiddleBand),
            contentAlignment = Alignment.CenterStart,
        ) {
            Column {
                FitText(
                    text = Fmt.duration(activeSeconds),
                    color = Palette.Text,
                    size = if (isLargeText()) 26.sp else 30.sp,
                    letterSpacing = (-0.8).sp,
                )
                Spacer(Modifier.height(2.dp))
                SmallLabel("生成耗时", color = Palette.Dim)
            }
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
internal fun DistributionCard(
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
                    // 贴住卡片右缘：补偿胶囊自身的 8dp 内边距，和下方百分比列对齐。
                    modifier = Modifier.offset(x = 8.dp),
                )
            }
        }

        // 标题行被 32dp 点击区撑高后，留 2dp 才是视觉上的 10dp 左右。
        Spacer(Modifier.height(2.dp))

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
    // 百分比列随字号一起变宽：固定 34dp 在 130% 字号下装不下「36.2%」。
    val shareWidth = 34.dp * LocalDensity.current.fontScale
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
            modifier = Modifier.weight(1f).alignByBaseline(),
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
            modifier = Modifier.alignByBaseline(),
        )
        Text(
            text = shareText,
            color = Palette.Muted,
            fontSize = TokensType.Micro,
            fontFamily = NumericFont,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(shareWidth).alignByBaseline(),
        )
    }
}

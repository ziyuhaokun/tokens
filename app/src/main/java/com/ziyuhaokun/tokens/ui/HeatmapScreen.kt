package com.ziyuhaokun.tokens.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ziyuhaokun.tokens.data.DayUsage
import com.ziyuhaokun.tokens.data.NumberFormats
import com.ziyuhaokun.tokens.data.YearData
import com.ziyuhaokun.tokens.data.YearMetric
import com.ziyuhaokun.tokens.data.levelOf
import com.ziyuhaokun.tokens.data.thresholds
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 热力色阶：单色模式用桌面端同款暖白/暖炭墨色阶（chartAccent），选彩色强调色时自动跟随。
 */
private fun heatRamp(colors: TokensColors): List<Color> = listOf(
    colors.chartAccent.copy(alpha = 0.22f),
    colors.chartAccent.copy(alpha = 0.42f),
    colors.chartAccent.copy(alpha = 0.66f),
    colors.chartAccent.copy(alpha = 0.94f),
)

/** 月份标签列宽：11sp 的「11月」正好放得下。 */
private val HeatLabelWidth = 34.dp

/** 标签列和热力区之间的留白。 */
private val HeatLabelGap = 6.dp

private val HeatCellGap = 2.dp
private val HeatCellRadius = 2.dp

/**
 * 行高下限。月份标签是 11sp、行高约 16dp，行距再紧标签就会上下叠字，
 * 所以格子小的时候行高由文字决定，格子在自己那一行里垂直居中。
 * 这是字体倍率 1.0 时的值，实际按 LocalDensity.fontScale 放大。
 */
private val HeatMinRowHeight = 16.dp

/** 年份标签带（「2025」）的高度，只出现在跨年的那一行上方。 */
private val HeatYearBand = 16.dp

private val HeatTickHeight = 16.dp

@Composable
fun HeatmapScreen(
    state: HeatmapState,
    tab: AppTab,
    onTab: (AppTab) -> Unit,
    onMetric: (YearMetric) -> Unit,
    onSettings: () -> Unit,
    onRefresh: () -> Unit,
) {
    val data = state.data
    ScreenScaffold(refreshing = state.loading, onRefresh = onRefresh) {
        Spacer(Modifier.height(14.dp))
        ScreenHeader(
            subtitle = Fmt.handle(state.accountHandle),
            tab = tab,
            onTab = onTab,
            onSettings = onSettings,
        )
        Spacer(Modifier.height(18.dp))

        if (state.error != null) {
            ErrorCard(message = state.error, staleAt = if (state.stale) state.fetchedAt else null)
            Spacer(Modifier.height(TokensSpace.CardGap))
        }

        if (data == null) {
            EmptyCard(loading = state.loading)
            Spacer(Modifier.height(TokensSpace.CardGap))
            Footer(fetchedAt = state.fetchedAt, stale = state.stale, loading = state.loading, onRefresh = onRefresh)
            Spacer(Modifier.height(28.dp))
            return@ScreenScaffold
        }

        YearHero(data = data, metric = state.metric)
        Spacer(Modifier.height(TokensSpace.CardGap))
        HeatCard(data = data, metric = state.metric, onMetric = onMetric)
        Spacer(Modifier.height(TokensSpace.CardGap))
        YearStats(data = data, metric = state.metric)
        Spacer(Modifier.height(TokensSpace.CardGap))
        Footer(fetchedAt = state.fetchedAt, stale = state.stale, loading = state.loading, onRefresh = onRefresh)
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun YearHero(data: YearData, metric: YearMetric) {
    val nf = LocalNumberFormats.current
    Column {
        Text(
            text = "过去一年",
            color = Palette.Muted,
            fontSize = TokensType.Caption,
        )
        Spacer(Modifier.height(8.dp))
        // BigMoney 自己会把 "$" 拆成小号前缀，这里不用手工拆。
        if (metric == YearMetric.COST) {
            val parts = nf.moneyParts(data.totalCost)
            BigMoney(integer = parts.integer, decimals = parts.decimals, symbol = parts.symbol)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${data.activeDays} 天有用量 · ${nf.tokens(data.totalTokens)} tokens",
                color = Palette.Dim,
                fontSize = TokensType.Caption,
            )
        } else {
            val (integer, rest) = nf.tokensParts(data.totalTokens)
            BigMoney(integer = integer, decimals = rest)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "${data.activeDays} 天有用量 · ${nf.money(data.totalCost)}",
                color = Palette.Dim,
                fontSize = TokensType.Caption,
            )
        }
    }
}

/**
 * 一行热力格的几何。绘制和点击命中共用同一份，避免两处各算一遍又算不齐。
 */
private data class HeatRowLayout(
    val month: Int,
    val year: Int,
    val days: List<LocalDate?>,
    /** 这一行上方的年份标签带高度：只有跨年那一行才有。 */
    val band: Dp,
    /** 格子顶边相对热力区顶部的偏移。 */
    val top: Dp,
)

private data class HeatGridLayout(
    val rowHeight: Dp,
    val rows: List<HeatRowLayout>,
    val height: Dp,
)

/**
 * 365 天窗口必然横跨两个同月（例如 2025-11 和 2026-11），光看「11月」
 * 分不清是哪一年，所以在跨年处留一条年份标签带。首行也带一条，
 * 让第一段的年份有出处。
 */
private fun heatGridLayout(
    months: List<Pair<Int, List<LocalDate?>>>,
    cell: Dp,
    textScale: Float,
    fallbackYear: Int,
): HeatGridLayout {
    val rowHeight = maxOf(cell + HeatCellGap, HeatMinRowHeight * textScale)
    val bandHeight = HeatYearBand * textScale
    var top = 0.dp
    var lastYear: Int? = null
    val rows = months.map { (month, days) ->
        val year = days.firstNotNullOfOrNull { it }?.year ?: lastYear ?: fallbackYear
        val band = if (year != lastYear) bandHeight else 0.dp
        val rowTop = top + band
        top = rowTop + rowHeight
        lastYear = year
        HeatRowLayout(month = month, year = year, days = days, band = band, top = rowTop)
    }
    return HeatGridLayout(rowHeight = rowHeight, rows = rows, height = top)
}

/**
 * 一个热力格的三种事实：缺失（没有 bucket / 会话）、真实 0（有记录但量是 0）、
 * 以及按分位切出的四档用量。缺失不画填充，真实 0 画 faint，两者不再混为一谈。
 */
internal enum class HeatCell { Missing, Empty, Level1, Level2, Level3, Level4 }

internal fun heatCellOf(day: DayUsage?, metric: YearMetric, thresholds: DoubleArray): HeatCell {
    if (day == null || !day.present) return HeatCell.Missing
    if (!day.hasUsage) return HeatCell.Empty
    return when (levelOf(day, metric, thresholds)) {
        1 -> HeatCell.Level1
        2 -> HeatCell.Level2
        3 -> HeatCell.Level3
        else -> HeatCell.Level4
    }
}

/** 选中某天时下方明细的两段文字；缺失日不报 0。 */
internal data class DayDetailValues(val primary: String, val secondary: String, val missing: Boolean)

internal fun dayDetailValues(entry: DayUsage?, metric: YearMetric, nf: NumberFormats): DayDetailValues {
    if (entry == null || !entry.present) {
        return DayDetailValues(primary = "无数据", secondary = "—", missing = true)
    }
    val primary = if (metric == YearMetric.COST) nf.money(entry.cost) else nf.tokens(entry.tokens)
    val secondary = if (metric == YearMetric.COST) nf.tokens(entry.tokens) else nf.money(entry.cost)
    return DayDetailValues(primary = primary, secondary = secondary, missing = false)
}

/**
 * 日历格：每行一个月，每列一天（1..31）。手机宽度下这样比
 * GitHub 那种 53 列的周视图好读得多，也正好对应参考图「一年，一看就看全」。
 *
 * 格子整块画在一张 Canvas 上（13 × 31 ≈ 400 个格），点击靠 pointerInput 命中测试；
 * 一个月 400 个可点 Box 的写法在低端机上光是组合就要几十毫秒。
 */
@Composable
internal fun HeatCard(data: YearData, metric: YearMetric, onMetric: (YearMetric) -> Unit) {
    val byDate = remember(data) { data.days.associateBy { it.date } }
    val thresholds = remember(data, metric) { thresholds(data, metric) }
    val colors = LocalTokensColors.current
    val nf = LocalNumberFormats.current
    val ramp = remember(colors) { heatRamp(colors) }
    val empty = colors.faint
    var selected by remember { mutableStateOf<LocalDate?>(null) }
    val months = remember(data) { monthsOf(data) }
    // 标签字号随主题放大，行高和年份带也要跟着放大，否则大字号下月份会叠在一起。
    val textScale = LocalDensity.current.fontScale
    // 月份标签列宽也要跟着字号放大：原来固定 34dp，大字号下「12月」会挤进格子里去。
    val labelWidth = HeatLabelWidth * textScale.coerceAtLeast(1f)
    // 读屏用户没法点小格子，给他们「前一天 / 后一天 / 最近一天」三个自定义操作。
    val allDates = remember(months) { months.flatMap { it.second }.filterNotNull().sorted() }

    SoftCard(contentPadding = TokensSpace.CardPaddingCompact) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CardLabel("每日用量")
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${data.activeDays}/${data.days.size} 天",
                color = Palette.Dim,
                fontSize = TokensType.Micro,
                maxLines = 1,
            )
            Spacer(Modifier.weight(1f))
            MetricSwitch(selected = metric, onSelect = onMetric)
        }

        Spacer(Modifier.height(12.dp))

        // 月份标签列 + 31 天的格子。格子边长按可用宽度算出来，
        // 底色、选中描边、点击命中都用同一份几何。
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val gridWidth = (maxWidth - labelWidth - HeatLabelGap).coerceAtLeast(HeatCellGap)
            val cell = ((gridWidth - HeatCellGap * 30) / 31).coerceAtLeast(1.dp)
            val layout = remember(data, cell, textScale) {
                heatGridLayout(months, cell, textScale, data.end.year)
            }
            val tickHeight = HeatTickHeight * textScale

            Column {
                // 日期刻度：1 / 10 / 20 / 31，跟格子同列对齐。
                Row {
                    Spacer(Modifier.width(labelWidth + HeatLabelGap))
                    for (day in 1..31) {
                        Box(
                            modifier = Modifier.weight(1f).height(tickHeight),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (day == 1 || day == 10 || day == 20 || day == 31) {
                                Text(
                                    text = "$day",
                                    color = Palette.Dim,
                                    fontSize = TokensType.Micro,
                                    fontFamily = NumericFont,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.wrapContentWidth(
                                        align = Alignment.CenterHorizontally,
                                        unbounded = true,
                                    ),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))

                Row(Modifier.fillMaxWidth()) {
                    // 月份 / 年份标签列：行高和 Canvas 里那一行完全一致，所以天然对齐。
                    Column(Modifier.width(labelWidth)) {
                        layout.rows.forEach { row ->
                            if (row.band > 0.dp) {
                                Box(
                                    modifier = Modifier.height(row.band),
                                    contentAlignment = Alignment.BottomStart,
                                ) {
                                    Text(
                                        text = "${row.year}",
                                        color = Palette.Dim,
                                        fontSize = TokensType.Micro,
                                        fontFamily = NumericFont,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier.height(layout.rowHeight),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(
                                    text = "${row.month}月",
                                    color = Palette.Dim,
                                    fontSize = TokensType.Micro,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(HeatLabelGap))
                    Canvas(
                        modifier = Modifier
                            .width(gridWidth)
                            .height(layout.height)
                            .semantics {
                                contentDescription = "过去一年每日用量热力图，${data.activeDays} 天有用量。" +
                                    "空白格表示当天没有数据。可用自定义操作逐日选择，当天明细会在下方读出"
                                // 焦点落回画布时，读屏先报当前选中的是哪天、值是多少。
                                stateDescription = selected?.let { date ->
                                    val day = byDate[date]
                                    val value = when {
                                        day == null || !day.present -> "无数据"
                                        metric == YearMetric.COST -> nf.money(day.cost)
                                        else -> nf.tokens(day.tokens)
                                    }
                                    "已选 ${date.format(DateTimeFormatter.ofPattern("M月d日", Locale.CHINA))}，$value"
                                } ?: "尚未选择日期"
                                customActions = listOf(
                                    CustomAccessibilityAction("选中前一天") {
                                        selected = stepDate(allDates, selected, -1)
                                        true
                                    },
                                    CustomAccessibilityAction("选中后一天") {
                                        selected = stepDate(allDates, selected, 1)
                                        true
                                    },
                                    CustomAccessibilityAction("选中最近一天") {
                                        selected = allDates.lastOrNull()
                                        true
                                    },
                                )
                            }
                            .pointerInput(data, cell, textScale) {
                                detectTapGestures { offset ->
                                    val gapPx = HeatCellGap.toPx()
                                    val cellPx = cell.toPx()
                                    val rowHeightPx = layout.rowHeight.toPx()
                                    // 点在格子间隙里也算这一格，手指不用那么准。
                                    val column = (offset.x / (cellPx + gapPx)).toInt()
                                    if (column !in 0..30) return@detectTapGestures
                                    val row = layout.rows.firstOrNull { row ->
                                        val cellTop = row.top.toPx() + (rowHeightPx - cellPx) / 2f
                                        offset.y >= cellTop - gapPx / 2f &&
                                            offset.y <= cellTop + cellPx + gapPx / 2f
                                    } ?: return@detectTapGestures
                                    // date == null 是窗口外的空格，不画也不响应。
                                    val date = row.days[column] ?: return@detectTapGestures
                                    selected = if (selected == date) null else date
                                }
                            },
                    ) {
                        val gapPx = HeatCellGap.toPx()
                        val cellPx = (size.width - gapPx * 30) / 31f
                        val rowHeightPx = layout.rowHeight.toPx()
                        val corner = CornerRadius(HeatCellRadius.toPx())
                        val outline = 1.5.dp.toPx()
                        layout.rows.forEach { row ->
                            val cellTop = row.top.toPx() + (rowHeightPx - cellPx) / 2f
                            row.days.forEachIndexed { index, date ->
                                if (date == null) return@forEachIndexed
                                val cell = heatCellOf(byDate[date], metric, thresholds)
                                val left = index * (cellPx + gapPx)
                                val fill = when (cell) {
                                    HeatCell.Missing -> null
                                    HeatCell.Empty -> empty
                                    HeatCell.Level1 -> ramp[0]
                                    HeatCell.Level2 -> ramp[1]
                                    HeatCell.Level3 -> ramp[2]
                                    HeatCell.Level4 -> ramp[3]
                                }
                                if (fill != null) {
                                    drawRoundRect(
                                        color = fill,
                                        topLeft = Offset(left, cellTop),
                                        size = Size(cellPx, cellPx),
                                        cornerRadius = corner,
                                    )
                                } else {
                                    // 缺失格只留极细描边：网格骨架还在，但不冒充「0」的浅色填充。
                                    drawRoundRect(
                                        color = colors.hairlineSoft,
                                        topLeft = Offset(left, cellTop),
                                        size = Size(cellPx, cellPx),
                                        cornerRadius = corner,
                                        style = Stroke(width = 1.dp.toPx()),
                                    )
                                }
                                if (date == selected) {
                                    // 描边往里收半条线，不然会被格子边界切掉一半。
                                    val half = outline / 2f
                                    drawRoundRect(
                                        color = colors.text,
                                        topLeft = Offset(left + half, cellTop + half),
                                        size = Size(cellPx - outline, cellPx - outline),
                                        cornerRadius = corner,
                                        style = Stroke(width = outline),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = "${data.start.format(DateTimeFormatter.ofPattern("yyyy年M月d日", Locale.CHINA))} – " +
                data.end.format(DateTimeFormatter.ofPattern("M月d日", Locale.CHINA)),
            color = Palette.Dim,
            fontSize = TokensType.Micro,
        )
        Spacer(Modifier.height(8.dp))
        Legend(thresholds = thresholds, metric = metric, empty = empty, ramp = ramp)

        Spacer(Modifier.height(10.dp))
        HairlineDivider()
        Spacer(Modifier.height(10.dp))
        DayDetail(date = selected, entry = selected?.let { byDate[it] }, metric = metric)
    }
}

@Composable
private fun MetricSwitch(selected: YearMetric, onSelect: (YearMetric) -> Unit) {
    ModernPillSwitch(
        options = YearMetric.entries.map { it to it.label },
        selected = selected,
        onSelect = onSelect,
        monoLabel = { it == YearMetric.TOKENS },
        // 44dp 是常用最小触控目标，36dp 对拇指偏小。
        minTouchHeight = 44.dp,
        pillHeight = 24.dp,
        horizontalPadding = 10.dp,
    )
}

@Composable
private fun Legend(thresholds: DoubleArray, metric: YearMetric, empty: Color, ramp: List<Color>) {
    val swatch = RoundedCornerShape(2.dp)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("无", color = Palette.Dim, fontSize = TokensType.Micro)
        Spacer(Modifier.width(6.dp))
        Box(Modifier.width(11.dp).height(11.dp).clip(swatch).border(1.dp, Palette.HairlineSoft, swatch))
        Spacer(Modifier.width(8.dp))
        Text("少", color = Palette.Dim, fontSize = TokensType.Micro)
        Spacer(Modifier.width(6.dp))
        Box(Modifier.width(11.dp).height(11.dp).clip(swatch).background(empty))
        Spacer(Modifier.width(3.dp))
        ramp.forEach { color ->
            Box(Modifier.width(11.dp).height(11.dp).clip(swatch).background(color))
            Spacer(Modifier.width(3.dp))
        }
        Text("多", color = Palette.Dim, fontSize = TokensType.Micro)
        Spacer(Modifier.weight(1f))
        Text(
            text = if (metric == YearMetric.COST) "按每日费用" else "按每日 tokens",
            color = Palette.Dim,
            fontSize = TokensType.Micro,
            maxLines = 1,
        )
    }
}

@Composable
private fun DayDetail(date: LocalDate?, entry: DayUsage?, metric: YearMetric) {
    val nf = LocalNumberFormats.current
    if (date == null) {
        Text(
            text = "点任意一格看当天明细",
            color = Palette.Dim,
            fontSize = TokensType.Caption,
        )
        return
    }
    val active = entry?.activeSeconds ?: 0L
    val values = dayDetailValues(entry, metric, nf)
    // liveRegion：选中的日期变了，读屏会自动把这一行读出来。
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = date.format(DateTimeFormatter.ofPattern("M月d日 EEE", Locale.CHINA)),
            color = Palette.TextSoft,
            fontSize = TokensType.Body,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = values.primary,
            color = if (values.missing) Palette.Dim else Palette.Text,
            fontSize = TokensType.Value,
            fontFamily = NumericFont,
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = values.secondary,
            color = Palette.Dim,
            fontSize = TokensType.Caption,
            fontFamily = NumericFont,
            maxLines = 1,
        )
    }
    Spacer(Modifier.height(4.dp))
    Text(
        text = when {
            values.missing -> "无数据"
            active > 0 -> "活跃 ${Fmt.duration(active)}"
            else -> "无会话记录"
        },
        color = Palette.Dim,
        fontSize = TokensType.Micro,
    )
}

@Composable
private fun YearStats(data: YearData, metric: YearMetric) {
    val nf = LocalNumberFormats.current
    SoftCard {
        Row {
            StatBlock(
                label = "活跃天数",
                value = "${data.activeDays}",
                hint = "共 ${data.days.size} 天",
                modifier = Modifier.weight(1f),
            )
            StatBlock(
                label = "最长连续",
                value = "${data.longestStreak} 天",
                hint = "每天都有用量",
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(12.dp))
        Row {
            val best = data.bestDay(metric)
            StatBlock(
                label = "最高一天",
                value = best?.let { if (metric == YearMetric.COST) nf.money(it.cost) else nf.tokens(it.tokens) } ?: "—",
                hint = best?.date?.format(DateTimeFormatter.ofPattern("M月d日", Locale.CHINA)) ?: "",
                modifier = Modifier.weight(1f),
            )
            StatBlock(
                label = "日均",
                value = if (metric == YearMetric.COST) nf.money(data.averageCostPerActiveDay)
                else nf.tokens(data.averageTokensPerActiveDay),
                hint = "按有用量的天算",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun StatBlock(label: String, value: String, hint: String, modifier: Modifier = Modifier) {
    val mono = remember(value) { value.none { it.code > 127 && it != '¥' && it != '—' } }
    Column(modifier = modifier) {
        Text(label, color = Palette.Muted, fontSize = TokensType.Caption)
        Spacer(Modifier.height(3.dp))
        Text(
            text = value,
            color = Palette.Text,
            fontSize = TokensType.Title,
            fontWeight = FontWeight.Light,
            fontFamily = if (mono) NumericFont else AppFont,
            maxLines = 1,
        )
        Spacer(Modifier.height(2.dp))
        Text(hint, color = Palette.Dim, fontSize = TokensType.Micro)
    }
}

/**
 * 按「年-月」分行，返回 (月份, 该月在这个窗口里的日期)。
 *
 * 不能只按 monthValue 分组：365 天窗口一定横跨两个同月（例如 2025-11 和
 * 2026-11），按月份号分会把两年的同一个月摞进同一行，日期全错位。
 */
internal fun monthsOf(data: YearData): List<Pair<Int, List<LocalDate?>>> {
    val byMonth = data.days
        .groupBy { it.date.year * 100 + it.date.monthValue }
        .toSortedMap()
    return byMonth.map { (key, days) ->
        // 31 个槽位，按「日」摆到对应列。窗口边缘的月份只有部分日期，
        // 直接按顺序塞会让 21 号跑到第 1 列去。
        val slots = MutableList<LocalDate?>(31) { null }
        for (day in days) slots[day.date.dayOfMonth - 1] = day.date
        (key % 100) to slots
    }
}


/**
 * 在按时间升序的日期里把当前选中日移动 [delta] 天（到头就停在头 / 尾）。
 * 还没选中任何一天时：往前从最后一天开始，往后从第一天开始。
 */
internal fun stepDate(dates: List<LocalDate>, current: LocalDate?, delta: Int): LocalDate? {
    if (dates.isEmpty()) return null
    val index = current?.let { dates.indexOf(it) } ?: -1
    if (index < 0) return if (delta < 0) dates.last() else dates.first()
    return dates[(index + delta).coerceIn(0, dates.lastIndex)]
}

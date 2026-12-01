package com.ziyuhaokun.tokens.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.ziyuhaokun.tokens.data.Range
import com.ziyuhaokun.tokens.data.UsageAgg

/**
 * 页面外壳：下拉刷新 + 竖向滚动 + 安全区内边距 + 页面左右留白。
 * 概览和热力两个页面共用，手势和边距保持一致。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenScaffold(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        state = state,
        // 只让顶部和左右避开系统栏；底部让内容穿到手势条下面，才叫沉浸式。
        modifier = Modifier
            .fillMaxSize()
            .background(Palette.Bg)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            ),
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = state,
                isRefreshing = refreshing,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = Palette.RaisedTop,
                color = Palette.Text,
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = TokensSpace.Page)
                // 末尾留出手势条的高度，滑到底时最后一张卡片不会被小白条盖住。
                .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 8.dp),
            content = content,
        )
    }
}

/**
 * 桌面端 ModernCardBackground 同款材质：
 * 紧致圆角（12dp）+ 上亮下暗微渐变 + 顶部 1dp 白色渐隐边缘高光 + 底部 1dp 紧阴影。
 */
@Composable
fun SoftCard(
    modifier: Modifier = Modifier,
    contentPadding: Dp = TokensSpace.CardPadding,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    raised: Boolean = false,
    radius: Dp = TokensSpace.CardRadius,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalTokensColors.current
    val topColor = if (raised) colors.raisedTop else colors.cardTop
    val bottomColor = if (raised) colors.raisedBottom else colors.cardBottom
    val highlight = if (raised && colors.isDark) Color.White.copy(alpha = 0.08f) else colors.cardHighlight
    val shadowColor = colors.cardShadow
    val subtleBorder = if (colors.isDark) Color.Transparent else colors.hairlineSoft
    val shape = RoundedCornerShape(radius)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val r = radius.toPx()
                val cr = CornerRadius(r, r)
                // 底部 1dp 紧阴影（模拟 `shadow(black 0.45, radius: 1, y: 1)`）
                drawRoundRect(
                    color = shadowColor,
                    topLeft = Offset(0f, 1.dp.toPx()),
                    size = size,
                    cornerRadius = cr,
                )
            }
            .clip(shape)
            .background(Brush.verticalGradient(listOf(topColor, bottomColor)))
            .drawWithContent {
                drawContent()
                val strokePx = 1.dp.toPx()
                val half = strokePx / 2f
                val r = (radius.toPx() - half).coerceAtLeast(0f)
                val cr = CornerRadius(r, r)
                val insetSize = Size(size.width - strokePx, size.height - strokePx)
                if (subtleBorder.alpha > 0f) {
                    drawRoundRect(
                        color = subtleBorder,
                        topLeft = Offset(half, half),
                        size = insetSize,
                        cornerRadius = cr,
                        style = Stroke(width = strokePx),
                    )
                }
                // `inset 0 1px 0 rgba(255,255,255,.07)`：顶部边缘高光顺圆角渐隐。
                val fadeHeight = radius.toPx().coerceAtLeast(strokePx * 2f)
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(highlight, Color.Transparent),
                        startY = 0f,
                        endY = fadeHeight,
                    ),
                    topLeft = Offset(half, half),
                    size = insetSize,
                    cornerRadius = cr,
                    style = Stroke(width = strokePx),
                )
            }
            .padding(contentPadding),
        verticalArrangement = verticalArrangement,
        content = content,
    )
}

/** 卡片标题：对齐 ModernCard（14sp SemiBold，次级亮白，不抢大数字风头）。 */
@Composable
fun CardLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = Palette.Muted,
        fontSize = TokensType.CardTitle,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier,
    )
}

@Composable
fun SmallLabel(text: String, modifier: Modifier = Modifier, color: Color = Palette.Muted) {
    Text(text = text, color = color, fontSize = TokensType.Caption, modifier = modifier)
}

/**
 * 桌面端 ModernLamp：凹槽小圆灯，开启时亮白微发光，关闭时暗灰。
 */
@Composable
fun ModernLamp(isOn: Boolean, modifier: Modifier = Modifier) {
    val colors = LocalTokensColors.current
    val lampOnColor = if (colors.isDark) Color(0xFFEEF0F2) else colors.text
    val lampOffColor = if (colors.isDark) Color(0xFF2B3036) else colors.text.copy(alpha = 0.22f)
    Canvas(modifier = modifier.size(12.dp)) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val outerR = size.minDimension / 2f
        // 凹槽底
        drawCircle(color = colors.well, radius = outerR, center = c)
        // 凹槽内顶暗边 + 下唇极淡反光
        drawCircle(
            color = Color.Black.copy(alpha = if (colors.isDark) 0.55f else 0.14f),
            radius = outerR - 0.5.dp.toPx(),
            center = c,
            style = Stroke(width = 1.dp.toPx()),
        )
        if (isOn && colors.isDark) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.text.copy(alpha = 0.55f), Color.Transparent),
                    center = c,
                    radius = outerR,
                ),
                radius = outerR,
                center = c,
            )
        }
        drawCircle(
            color = if (isOn) lampOnColor else lampOffColor,
            radius = 3.dp.toPx(),
            center = c,
        )
    }
}

/**
 * 「$」小号弱灰 +「41」大号 JetBrains Mono Light +「.20」小号次灰 —— 精准对齐桌面端 RecentUsageBigNumber。
 * 三段拼成一段文字，天然基线对齐且支持整体自动缩放。
 */
@Composable
fun BigMoney(
    integer: String,
    decimals: String,
    modifier: Modifier = Modifier,
    size: TextUnit = TokensType.Display,
    minSize: TextUnit = 22.sp,
    sizing: Pair<String, String>? = null,
) {
    val prefix = integer.takeWhile { !it.isDigit() && it != '-' }
    val digits = integer.drop(prefix.length)
    val accent = Palette.Accent
    val muted = Palette.Muted
    val dim = Palette.Dim
    val text = remember(prefix, digits, decimals, accent, muted, dim) {
        moneyText(prefix, digits, decimals, accent, muted, dim)
    }
    val baseStyle = TextStyle(
        color = accent,
        fontSize = size,
        fontWeight = FontWeight.Light,
        fontFamily = NumericFont,
    )
    if (sizing == null) {
        BasicText(
            text = text,
            modifier = modifier,
            style = baseStyle,
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = minSize, maxFontSize = size, stepSize = 1.sp),
        )
        return
    }

    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier = modifier) {
        val maxWidth = constraints.maxWidth
        val fitted = remember(sizing, maxWidth, size, minSize, accent, muted, dim) {
            val sizingPrefix = sizing.first.takeWhile { !it.isDigit() && it != '-' }
            val sizingText = moneyText(
                prefix = sizingPrefix,
                digits = sizing.first.drop(sizingPrefix.length),
                decimals = sizing.second,
                accent = accent,
                muted = muted,
                dim = dim,
            )
            var current = size.value
            var chosen = minSize.value
            while (current >= minSize.value) {
                val width = measurer.measure(
                    text = sizingText,
                    style = TextStyle(
                        fontSize = current.sp,
                        fontWeight = FontWeight.Light,
                        fontFamily = NumericFont,
                    ),
                    maxLines = 1,
                    softWrap = false,
                ).size.width
                if (width <= maxWidth) {
                    chosen = current
                    break
                }
                current -= 1f
            }
            chosen.sp
        }
        BasicText(
            text = text,
            style = baseStyle.copy(fontSize = fitted),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** 「$」50% 小号 +「41」44pt Light 紧字距 +「.20」62% 小号。 */
private fun moneyText(
    prefix: String,
    digits: String,
    decimals: String,
    accent: Color,
    muted: Color,
    dim: Color,
) = buildAnnotatedString {
    if (prefix.isNotEmpty()) {
        withStyle(SpanStyle(color = dim, fontSize = 0.50.em, fontWeight = FontWeight.Light)) { append(prefix) }
        withStyle(SpanStyle(fontSize = 0.08.em)) { append(' ') }
    }
    withStyle(SpanStyle(color = accent, letterSpacing = (-0.055).em, fontWeight = FontWeight.Light)) {
        append(digits)
    }
    if (decimals.isNotEmpty()) {
        withStyle(
            SpanStyle(
                color = muted,
                fontSize = 0.50.em,
                letterSpacing = (-0.03).em,
                fontWeight = FontWeight.Light,
            ),
        ) {
            append(decimals)
        }
    }
}

/**
 * 数字滚动：[target] 变了就从当前显示的值平滑滚到新值；第一次出现从 [initial] 滚起。
 */
@Composable
fun rememberCountUp(target: Double, initial: Double = 0.0, durationMillis: Int = 520): Double {
    val motion = LocalMotionEnabled.current
    val fraction = remember { Animatable(if (motion) 0f else 1f) }
    var from by remember { mutableDoubleStateOf(if (motion) initial else target) }
    var to by remember { mutableDoubleStateOf(target) }
    LaunchedEffect(target, motion) {
        if (!motion) {
            from = target
            to = target
            fraction.snapTo(1f)
            return@LaunchedEffect
        }
        if (target == to && fraction.value >= 1f) return@LaunchedEffect
        from = from + (to - from) * fraction.value
        to = target
        fraction.snapTo(0f)
        fraction.animateTo(1f, tween(durationMillis, easing = FastOutSlowInEasing))
    }
    return from + (to - from) * fraction.value
}

/** 单行、放不下就自动缩小的大号文字（例如「2459h 46m」）。 */
@Composable
fun FitText(
    text: String,
    color: Color,
    size: TextUnit,
    modifier: Modifier = Modifier,
    minSize: TextUnit = 16.sp,
    fontWeight: FontWeight = FontWeight.Light,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    fontFamily: androidx.compose.ui.text.font.FontFamily = NumericFont,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = color,
            fontSize = size,
            fontWeight = fontWeight,
            letterSpacing = letterSpacing,
            fontFamily = fontFamily,
        ),
        maxLines = 1,
        softWrap = false,
        autoSize = TextAutoSize.StepBased(minFontSize = minSize, maxFontSize = size, stepSize = 1.sp),
    )
}

/** 「Token  65.5M」对齐桌面端 RecentUsageRowLabel：左侧 12sp 次级标签，右侧等宽 Medium 数值。 */
@Composable
fun StatPair(label: String, value: String, valueColor: Color = Palette.Text) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            color = Palette.Muted,
            fontSize = TokensType.Caption,
            maxLines = 1,
            softWrap = false,
            modifier = if (isLargeText()) Modifier else Modifier.widthIn(min = 48.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = value,
            color = valueColor,
            fontSize = TokensType.Value,
            fontWeight = FontWeight.Medium,
            fontFamily = NumericFont,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/** 可点的文字链接（「设置」「刷新」「← 返回」），触控高度保持 44dp。 */
@Composable
fun TextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Palette.Muted,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier
            .heightIn(min = TokensSpace.MinTouch)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (enabled) color else Palette.Dim,
            fontSize = TokensType.Body,
            fontWeight = FontWeight.Medium,
        )
    }
}

/**
 * 桌面端无外框胶囊切换器（ModernMetricSwitch / SettingsSegmented 同款）：
 * 选中项使用 10% 透明胶囊底 + 高亮文字，未选中透明底 + 次级文字。
 */
@Composable
fun <T> ModernPillSwitch(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    monoLabel: (T) -> Boolean = { false },
    minTouchHeight: Dp = 36.dp,
    pillHeight: Dp = 26.dp,
    horizontalPadding: Dp = 10.dp,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { (value, label) ->
            val isOn = value == selected
            Box(
                modifier = Modifier
                    .heightIn(min = minTouchHeight)
                    .semantics { this.selected = isOn }
                    .clickable(role = Role.Tab) { if (!isOn) onSelect(value) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = pillHeight)
                        .clip(CircleShape)
                        .background(if (isOn) Palette.Chip else Color.Transparent)
                        .padding(horizontal = horizontalPadding, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = if (isOn) Palette.Text else Palette.Muted,
                        fontSize = TokensType.Caption,
                        fontFamily = if (monoLabel(value)) NumericFont else AppFont,
                        fontWeight = if (isOn) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

/** 一级视图。 */
enum class AppTab(val label: String) {
    OVERVIEW("概览"),
    YEAR("热力"),
}

/**
 * 标题行（对齐 ModernHeaderBar + ModernSubscriptionRow）：
 * 左边 Tokens（SemiBold）+ 账号；右边凹槽发光灯 + 概览/热力无框胶囊 + 竖分隔线 + 设置。
 */
@Composable
fun ScreenHeader(
    subtitle: String,
    tab: AppTab,
    onTab: (AppTab) -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Tokens",
                color = Palette.Text,
                fontSize = TokensType.Header,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.25).sp,
            )
            Text(
                text = subtitle,
                color = Palette.Dim,
                fontSize = TokensType.Micro,
                fontFamily = NumericFont,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AppTabSwitch(selected = tab, onSelect = onTab)
        Box(
            modifier = Modifier
                .padding(horizontal = 6.dp)
                .width(1.dp)
                .height(14.dp)
                .background(Palette.Hairline),
        )
        TextAction(text = "设置", onClick = onSettings)
    }
}

@Composable
private fun AppTabSwitch(selected: AppTab, onSelect: (AppTab) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppTab.entries.forEach { entry ->
            val isOn = entry == selected
            Box(
                modifier = Modifier
                    .heightIn(min = TokensSpace.MinTouch)
                    .semantics { this.selected = isOn }
                    .clickable(role = Role.Tab) { if (!isOn) onSelect(entry) },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isOn) Palette.Chip else Color.Transparent)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (entry == AppTab.OVERVIEW) {
                        ModernLamp(isOn = isOn)
                    }
                    Text(
                        text = entry.label,
                        color = if (isOn) Palette.Text else Palette.Muted,
                        fontSize = TokensType.Label,
                        fontWeight = if (isOn) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * 时间范围（对齐桌面端 RecentUsageChip）：无外框、无下划线，选中项点亮 10% 透明胶囊底。
 * 英文/数字周期（24H / 7D / ...）用等宽字体，「今天」用正文体。
 */
@Composable
fun RangeTabs(selected: Range, onSelect: (Range) -> Unit, modifier: Modifier = Modifier) {
    if (isLargeText()) {
        Row(
            modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Range.entries.forEach { range ->
                RangeTab(range, range == selected, onSelect, Modifier)
            }
        }
    } else {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Range.entries.forEach { range ->
                RangeTab(range, range == selected, onSelect, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun RangeTab(range: Range, active: Boolean, onSelect: (Range) -> Unit, modifier: Modifier) {
    val isMono = range != Range.TODAY
    Box(
        modifier = modifier
            .heightIn(min = TokensSpace.MinTouch)
            .semantics { this.selected = active }
            .clickable(role = Role.Tab) { onSelect(range) },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (active) Palette.Chip else Color.Transparent)
                .padding(horizontal = 9.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = range.label,
                color = if (active) Palette.Accent else Palette.Muted,
                fontSize = TokensType.Caption,
                fontFamily = if (isMono) NumericFont else AppFont,
                fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * 排行行（旧版备用保留，视觉已统一为 Modern 语义色）。
 */
@Composable
fun RankingRow(
    row: UsageAgg.Row,
    maxCost: Double,
    showSessions: Boolean = false,
    divider: Boolean = true,
) {
    val nf = LocalNumberFormats.current
    val share = if (maxCost > 0.0) (row.cost / maxCost).toFloat().coerceIn(0f, 1f) else 0f
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "${row.name}，${nf.money(row.cost)}，${nf.tokens(row.tokens)} tokens"
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = row.name,
                color = Palette.TextSoft,
                fontSize = TokensType.Body,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (showSessions) {
                Text(
                    text = "${row.sessions} · ${Fmt.duration(row.activeSeconds)}",
                    color = Palette.Dim,
                    fontSize = TokensType.Caption,
                    fontFamily = NumericFont,
                )
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text = nf.money(row.cost),
                color = Palette.Text,
                fontSize = TokensType.Value,
                fontWeight = FontWeight.Medium,
                fontFamily = NumericFont,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = nf.tokens(row.tokens),
                color = Palette.Muted,
                fontSize = TokensType.Caption,
                fontFamily = NumericFont,
                maxLines = 1,
                modifier = Modifier.width(60.dp),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(if (divider) Palette.HairlineSoft else Color.Transparent),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(share)
                    .height(2.dp)
                    .background(Palette.ChartAccent.copy(alpha = 0.65f)),
            )
        }
    }
}

@Composable
fun HairlineDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Palette.HairlineSoft),
    )
}

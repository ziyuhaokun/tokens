package com.ziyuhaokun.tokens.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 桌面端 RecentUsagePlot 同款平滑面积曲线：
 * - Fritsch–Carlson 单调三次样条（绝不越过 0 基线或峰值参考线）
 * - 1.6dp 暖白墨色（或强调色）细线 + 28%→2% 垂直渐隐填充 + 3dp 实心末点
 * - 顶部纯数字峰值标签 + `[3, 3]` 虚线参考线
 * - 底部实线基线 + 中间 2 处 4dp 小刻度与时间标签
 * - 按住 / 拖动：竖线 + 空心圆环标记 + 抬升渐变气泡（顶高光 + 边框）
 */
@Composable
fun AreaChart(
    values: List<Double>,
    startLabel: String,
    endLabel: String,
    modifier: Modifier = Modifier,
    height: Dp = 148.dp,
    description: String? = null,
    pointLabels: List<String> = emptyList(),
    formatValue: ((Double) -> String)? = null,
) {
    val colors = LocalTokensColors.current
    val motion = LocalMotionEnabled.current
    val haptic = LocalHapticFeedback.current
    val textMeasurer = rememberTextMeasurer()
    val interactive = formatValue != null
    val topInset = if (interactive) 22.dp else 0.dp

    val drawIn = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(motion) {
        if (!motion) {
            drawIn.snapTo(1f)
        } else if (drawIn.value < 1f) {
            drawIn.animateTo(1f, tween(durationMillis = 820, easing = FastOutSlowInEasing))
        }
    }

    val morph = remember { Animatable(1f) }
    var from by remember { mutableStateOf(values) }
    var to by remember { mutableStateOf(values) }
    LaunchedEffect(values, motion) {
        if (!motion) {
            from = values
            to = values
            morph.snapTo(1f)
            return@LaunchedEffect
        }
        if (values == to) return@LaunchedEffect
        from = blendSeries(from, to, morph.value)
        to = values
        morph.snapTo(0f)
        morph.animateTo(1f, tween(durationMillis = 480, easing = FastOutSlowInEasing))
    }

    var scrubIndex by remember { mutableIntStateOf(-1) }
    var lastScrub by remember { mutableIntStateOf(-1) }
    val scrubAlpha = animateFloatAsState(
        targetValue = if (scrubIndex >= 0) 1f else 0f,
        animationSpec = if (!motion) snap() else if (scrubIndex >= 0) tween(110) else tween(280),
        label = "scrub",
    )
    val pointCount = rememberUpdatedState(to.size)

    val muted = colors.muted
    val peakValue = to.maxOrNull()?.takeIf { it.isFinite() && it > 0.0 }
    // 对齐桌面端：左上角只放干净的峰值数字（例如 $9.4），不写多余「峰值」二字。
    val peakLayout = remember(peakValue, formatValue, muted, textMeasurer) {
        if (peakValue == null || formatValue == null) {
            null
        } else {
            textMeasurer.measure(
                text = formatValue(peakValue),
                style = TextStyle(color = muted, fontSize = TokensType.Micro, fontFamily = NumericFont),
                maxLines = 1,
            )
        }
    }

    // 中间 2 个等分刻度（对齐桌面端 9:00 · 11:00 · 13:00 · 现在）
    val midTicks = remember(pointLabels) {
        if (pointLabels.size < 4) {
            emptyList()
        } else {
            val i1 = ((pointLabels.lastIndex) / 3f).roundToInt().coerceIn(1, pointLabels.lastIndex - 1)
            val i2 = ((pointLabels.lastIndex) * 2f / 3f).roundToInt().coerceIn(i1, pointLabels.lastIndex - 1)
            buildList {
                if (pointLabels[i1].isNotBlank()) add(i1.toFloat() / pointLabels.lastIndex to pointLabels[i1])
                if (i2 != i1 && pointLabels[i2].isNotBlank()) add(i2.toFloat() / pointLabels.lastIndex to pointLabels[i2])
            }
        }
    }

    val chartInk = colors.chartAccent
    val baselineColor = chartInk.copy(alpha = 0.14f)
    val dashColor = colors.text.copy(alpha = 0.12f)
    val tickColor = colors.text.copy(alpha = 0.20f)
    val guideColor = colors.text.copy(alpha = 0.30f)
    val bubbleTextColor = colors.text
    val bubbleTop = colors.raisedTop
    val bubbleBottom = colors.raisedBottom
    val bubbleHighlight = if (colors.isDark) Color.White.copy(alpha = 0.08f) else colors.cardHighlight
    val bubbleBorder = if (colors.isDark) Color.Black.copy(alpha = 0.45f) else colors.hairline
    val markerFill = colors.markerFill

    Column(modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .then(
                    if (description != null) Modifier.semantics { contentDescription = description } else Modifier,
                )
                .then(
                    if (!interactive) {
                        Modifier
                    } else {
                        Modifier.pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val dotPx = 3.dp.toPx()
                                fun indexAt(x: Float): Int {
                                    val n = pointCount.value
                                    if (n <= 1) return 0
                                    val right = (size.width - dotPx).coerceAtLeast(1f)
                                    return ((x / right) * (n - 1)).roundToInt().coerceIn(0, n - 1)
                                }
                                fun moveTo(x: Float) {
                                    val index = indexAt(x)
                                    if (index != scrubIndex) {
                                        scrubIndex = index
                                        lastScrub = index
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                                moveTo(down.position.x)
                                val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                                    change.consume()
                                }
                                if (slop != null) {
                                    horizontalDrag(down.id) { change ->
                                        moveTo(change.position.x)
                                        change.consume()
                                    }
                                }
                                scrubIndex = -1
                            }
                        }
                    },
                ),
        ) {
            val shown = blendSeries(from, to, morph.value)
            val topInsetPx = topInset.toPx()
            drawUsageArea(
                values = shown,
                color = chartInk,
                baselineColor = baselineColor,
                drawIn = drawIn.value,
                topInset = topInsetPx,
            )

            // 底部中间小刻度（4dp 高，对齐桌面端 RecentUsagePlot）
            if (midTicks.isNotEmpty() && drawIn.value > 0.6f) {
                val tickAlpha = ((drawIn.value - 0.6f) / 0.4f).coerceIn(0f, 1f)
                val dotPx = 3.dp.toPx()
                val usableW = (size.width - dotPx).coerceAtLeast(1f)
                val tickH = 4.dp.toPx()
                midTicks.forEach { (ratio, _) ->
                    val x = ratio * usableW
                    drawLine(
                        color = tickColor.copy(alpha = tickColor.alpha * tickAlpha),
                        start = Offset(x, size.height - tickH),
                        end = Offset(x, size.height),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
            }

            if (!interactive || shown.isEmpty()) return@Canvas

            val scrub = scrubAlpha.value

            // 峰值参考线：虚线 [3, 3] 穿过峰值高度，左上角仅标纯金额。
            val peakAlpha = ((drawIn.value - 0.6f) / 0.4f).coerceIn(0f, 1f) * (1f - scrub)
            if (peakLayout != null && peakAlpha > 0f) {
                val peakY = topInsetPx + 5.dp.toPx()
                drawLine(
                    color = dashColor.copy(alpha = dashColor.alpha * peakAlpha),
                    start = Offset(0f, peakY),
                    end = Offset(size.width, peakY),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())),
                )
                drawText(
                    textLayoutResult = peakLayout,
                    alpha = peakAlpha,
                    topLeft = Offset(0f, (peakY - 4.dp.toPx() - peakLayout.size.height).coerceAtLeast(0f)),
                )
            }

            // 按住查看：竖线 + 空心圆环（深底 + 1.5dp 暖白描边）+ 抬升渐变气泡。
            val index = lastScrub
            if (scrub > 0f && index in shown.indices && index < to.size) {
                val point = usagePoints(shown, topInset = topInsetPx)[index]
                val label = pointLabels.getOrNull(index).orEmpty()
                val money = formatValue!!(to[index])
                val bubbleText = textMeasurer.measure(
                    text = buildAnnotatedString {
                        if (label.isNotEmpty()) {
                            withStyle(SpanStyle(color = muted)) { append(label) }
                            append("  ")
                        }
                        withStyle(SpanStyle(color = bubbleTextColor, fontWeight = FontWeight.Medium)) { append(money) }
                    },
                    style = TextStyle(fontSize = TokensType.Micro, fontFamily = NumericFont),
                    maxLines = 1,
                )
                val padX = 8.dp.toPx()
                val padY = 4.dp.toPx()
                val bubbleW = bubbleText.size.width + padX * 2
                val bubbleH = bubbleText.size.height + padY * 2
                val bubbleLeft = (point.x - bubbleW / 2f).coerceIn(0f, (size.width - bubbleW).coerceAtLeast(0f))
                val radius = CornerRadius(6.dp.toPx())

                drawLine(
                    color = guideColor.copy(alpha = guideColor.alpha * scrub),
                    start = Offset(point.x, point.y),
                    end = Offset(point.x, size.height - 1.dp.toPx()),
                    strokeWidth = 1.dp.toPx(),
                )
                val markerR = 4.dp.toPx()
                drawCircle(markerFill.copy(alpha = scrub), markerR, point)
                drawCircle(
                    color = chartInk.copy(alpha = scrub),
                    radius = markerR,
                    center = point,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(bubbleTop.copy(alpha = scrub), bubbleBottom.copy(alpha = scrub)),
                        startY = 0f,
                        endY = bubbleH,
                    ),
                    topLeft = Offset(bubbleLeft, 0f),
                    size = Size(bubbleW, bubbleH),
                    cornerRadius = radius,
                )
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(bubbleHighlight.copy(alpha = bubbleHighlight.alpha * scrub), Color.Transparent),
                        startY = 0f,
                        endY = 6.dp.toPx(),
                    ),
                    topLeft = Offset(bubbleLeft, 0f),
                    size = Size(bubbleW, bubbleH),
                    cornerRadius = radius,
                    style = Stroke(width = 1.dp.toPx()),
                )
                drawRoundRect(
                    color = bubbleBorder.copy(alpha = bubbleBorder.alpha * scrub),
                    topLeft = Offset(bubbleLeft, 0f),
                    size = Size(bubbleW, bubbleH),
                    cornerRadius = radius,
                    style = Stroke(width = 1.dp.toPx()),
                )
                drawText(
                    textLayoutResult = bubbleText,
                    alpha = scrub,
                    topLeft = Offset(bubbleLeft + padX, padY),
                )
            }
        }

        // 底轴标签：起始 + 可选中间两档 + 末端（「现在 / 今天」高亮）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(startLabel, color = Palette.Muted, fontSize = TokensType.Micro, fontFamily = NumericFont)
            if (midTicks.isNotEmpty() && !isLargeText()) {
                midTicks.forEach { (_, label) ->
                    Spacer(Modifier.weight(1f))
                    Text(label, color = Palette.Muted, fontSize = TokensType.Micro, fontFamily = NumericFont)
                }
            }
            Spacer(Modifier.weight(1f))
            val isPresent = endLabel.firstOrNull()?.isDigit() != true
            Text(
                text = endLabel,
                color = if (isPresent) Palette.Text else Palette.Muted,
                fontSize = TokensType.Micro,
                fontFamily = if (isPresent) AppFont else NumericFont,
                fontWeight = if (isPresent) FontWeight.Medium else FontWeight.Normal,
            )
        }
    }
}

/**
 * 在两组数据之间按 [t]（0 = from，1 = to）逐点插值。
 */
internal fun blendSeries(from: List<Double>, to: List<Double>, t: Float): List<Double> {
    if (t >= 1f || to.isEmpty()) return to
    val start = when {
        from.isEmpty() -> List(to.size) { 0.0 }
        from.size == to.size -> from
        from.size == 1 -> List(to.size) { from[0] }
        else -> List(to.size) { i ->
            val pos = if (to.size == 1) 0.0 else i.toDouble() / (to.size - 1) * (from.size - 1)
            val lo = pos.toInt().coerceIn(0, from.lastIndex)
            val hi = (lo + 1).coerceAtMost(from.lastIndex)
            from[lo] + (from[hi] - from[lo]) * (pos - lo)
        }
    }
    return List(to.size) { i ->
        val a = start[i].takeIf { it.isFinite() } ?: 0.0
        val b = to[i].takeIf { it.isFinite() } ?: 0.0
        a + (b - a) * t
    }
}

/**
 * Fritsch–Carlson 单调三次样条切线（对齐 vibe-usage-app RecentUsageCurve.monotonePath）。
 * 保证曲线在任意单调区间内不过冲，永不跌破基线或越过峰值虚线。
 */
internal fun monotoneTangents(points: List<Offset>): FloatArray {
    val count = points.size
    if (count <= 1) return FloatArray(count)
    val slopes = FloatArray(count - 1) { index ->
        val dx = points[index + 1].x - points[index].x
        if (dx == 0f) 0f else (points[index + 1].y - points[index].y) / dx
    }
    val tangents = FloatArray(count)
    tangents[0] = slopes[0]
    tangents[count - 1] = slopes[count - 2]
    for (index in 1 until count - 1) {
        val left = slopes[index - 1]
        val right = slopes[index]
        if (left * right <= 0f) {
            tangents[index] = 0f
        } else {
            val h0 = points[index].x - points[index - 1].x
            val h1 = points[index + 1].x - points[index].x
            val w0 = 2f * h1 + h0
            val w1 = h1 + 2f * h0
            tangents[index] = (w0 + w1) / (w0 / left + w1 / right)
        }
    }
    return tangents
}

private fun monotonePath(points: List<Offset>): Path = Path().apply {
    if (points.isEmpty()) return@apply
    moveTo(points.first().x, points.first().y)
    if (points.size <= 1) return@apply
    val tangents = monotoneTangents(points)
    for (index in 0 until points.lastIndex) {
        val p0 = points[index]
        val p1 = points[index + 1]
        val h = (p1.x - p0.x) / 3f
        cubicTo(
            p0.x + h, p0.y + tangents[index] * h,
            p1.x - h, p1.y - tangents[index + 1] * h,
            p1.x, p1.y,
        )
    }
}

/** 每个数据点在画布上的位置。首页图表、峰值线、按住查看的圆点和小组件共用。 */
internal fun DrawScope.usagePoints(
    values: List<Double>,
    reveal: Float = 1f,
    topInset: Float = 0f,
): List<Offset> {
    if (values.isEmpty()) return emptyList()
    val dotRadius = 3.dp.toPx()
    val baseline = size.height - 1.dp.toPx()
    val top = topInset + dotRadius + 2.dp.toPx()
    val max = values.maxOf { if (it.isFinite()) it else 0.0 }.takeIf { it > 0.0 } ?: 1.0
    val right = (size.width - dotRadius).coerceAtLeast(1f)
    val step = right / values.lastIndex.coerceAtLeast(1)
    return values.mapIndexed { index, value ->
        val ratio = if (value.isFinite()) (value / max).toFloat().coerceIn(0f, 1f) else 0f
        val x = if (values.size == 1) right else index * step
        Offset(x, baseline - ratio * (baseline - top) * reveal)
    }
}

/**
 * 首页和桌面 4×4 小组件共用的单调面积图。
 */
internal fun DrawScope.drawUsageArea(
    values: List<Double>,
    color: Color,
    baselineColor: Color,
    reveal: Float = 1f,
    drawIn: Float = 1f,
    topInset: Float = 0f,
) {
    if (values.isEmpty()) return
    val dotRadius = 3.dp.toPx()
    val baseline = size.height - 0.5.dp.toPx()
    val top = topInset + dotRadius + 2.dp.toPx()
    val points = usagePoints(values, reveal, topInset)
    val line = monotonePath(points)
    val fill = Path().apply {
        addPath(line)
        lineTo(points.last().x, baseline)
        lineTo(points.first().x, baseline)
        close()
    }
    fun clipped(block: DrawScope.() -> Unit) {
        if (drawIn >= 1f) block() else clipRect(right = size.width * drawIn.coerceAtLeast(0f)) { block() }
    }
    // 实线基线（对齐 RecentUsageCurve: 1pt, ink 14%）
    drawLine(
        color = baselineColor,
        start = Offset(0f, baseline),
        end = Offset(size.width, baseline),
        strokeWidth = 1.dp.toPx(),
    )
    clipped {
        drawPath(
            path = fill,
            brush = Brush.verticalGradient(
                colors = listOf(color.copy(alpha = 0.28f), color.copy(alpha = 0.02f)),
                startY = top,
                endY = baseline,
            ),
        )
    }
    clipped {
        drawPath(
            path = line,
            color = color.copy(alpha = 0.92f),
            style = Stroke(
                width = (if (values.size > 60) 1.3.dp else 1.6.dp).toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
    val dotScale = ((drawIn - 0.85f) / 0.15f).coerceIn(0f, 1f)
    if (dotScale > 0f) drawCircle(color, dotRadius * dotScale, points.last())
}

/**
 * 精密刻度表盘（对齐 vibe-usage-app ModernQuotaRing）：
 * 外圈 72 根放射刻度沿进度由 45%→90% 渐变点亮，内圈粗进度弧由 45%→95% 渐变扫掠，
 * 中心为 JetBrains Mono Light 大号数值。
 */
@Composable
fun DialRing(
    progress: Float,
    value: String,
    caption: String? = null,
    modifier: Modifier = Modifier,
    unit: String = "%",
    size: Dp = 128.dp,
    description: String? = null,
) {
    val colors = LocalTokensColors.current
    val motion = LocalMotionEnabled.current
    val animated = animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = if (motion) tween(600, easing = FastOutSlowInEasing) else snap(),
        label = "dial",
    )
    val scale = size.value / 132f
    Box(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = description ?: "${caption.orEmpty()} $value$unit".trim() },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val ticks = 72
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val outer = this.size.minDimension / 2f
            val tickLength = 6.dp.toPx() * scale
            val inner = outer - tickLength
            val arcWidth = (5.dp.toPx() * scale).coerceAtLeast(3.dp.toPx())
            val arcRadius = inner - 6.dp.toPx() * scale - arcWidth / 2f
            val p = animated.value
            val ink = colors.chartAccent

            // 外圈刻度：沿已点亮比例从 45% 增亮到 90%，未点亮 13% 暖白。
            for (i in 0 until ticks) {
                val frac = (i + 0.5f) / ticks
                val angle = (frac * 2.0 * PI) - PI / 2.0
                val cosA = cos(angle).toFloat()
                val sinA = sin(angle).toFloat()
                val lit = p > 0f && frac <= p
                val tickColor = if (lit) {
                    ink.copy(alpha = 0.45f + 0.45f * (frac / p).coerceIn(0f, 1f))
                } else {
                    colors.faint
                }
                drawLine(
                    color = tickColor,
                    start = Offset(center.x + cosA * inner, center.y + sinA * inner),
                    end = Offset(center.x + cosA * outer, center.y + sinA * outer),
                    strokeWidth = (1.5.dp.toPx() * scale).coerceAtLeast(1.dp.toPx()),
                    cap = StrokeCap.Butt,
                )
            }

            // 内圈底轨 + 渐变进度弧（从正上方顺时针）
            val arcTopLeft = Offset(center.x - arcRadius, center.y - arcRadius)
            val arcSize = Size(arcRadius * 2, arcRadius * 2)
            drawArc(
                color = colors.ink.copy(alpha = 0.09f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = arcWidth),
            )
            if (p > 0f) {
                drawArc(
                    color = ink.copy(alpha = 0.88f),
                    startAngle = -90f,
                    sweepAngle = 360f * p,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = arcWidth, cap = StrokeCap.Butt),
                )
            }
        }
        val valueSp = (36 * scale).coerceAtLeast(22f)
        val tightLine = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)
        val density = LocalDensity.current
        val captionOffset = with(density) {
            valueSp.sp.toDp() * 0.355f + 2.dp + TokensType.Micro.toDp() / 2
        }
        Row(modifier = Modifier.offset(x = (-1).dp).clearAndSetSemantics { }) {
            Text(
                text = unit,
                color = Color.Transparent,
                fontSize = TokensType.Caption,
                fontFamily = NumericFont,
                style = TextStyle(lineHeight = TokensType.Caption, lineHeightStyle = tightLine),
                modifier = Modifier.alignByBaseline().padding(end = 1.dp),
            )
            Text(
                text = value,
                color = Palette.Text,
                fontSize = valueSp.sp,
                fontWeight = FontWeight.Light,
                fontFamily = NumericFont,
                letterSpacing = (-1).sp,
                style = TextStyle(lineHeight = valueSp.sp, lineHeightStyle = tightLine),
                modifier = Modifier.alignByBaseline(),
            )
            Text(
                text = unit,
                color = Palette.Muted,
                fontSize = TokensType.Caption,
                fontFamily = NumericFont,
                fontWeight = FontWeight.Light,
                style = TextStyle(lineHeight = TokensType.Caption, lineHeightStyle = tightLine),
                modifier = Modifier.alignByBaseline().padding(start = 1.dp),
            )
        }
        if (caption != null) {
            Text(
                text = caption,
                color = Palette.Muted,
                fontSize = TokensType.Micro,
                style = TextStyle(lineHeight = TokensType.Micro, lineHeightStyle = tightLine),
                modifier = Modifier.offset(y = captionOffset).clearAndSetSemantics { },
            )
        }
    }
}

/** 分布环的一段：数值 + 对应色块颜色。 */
data class RingSegment(
    val value: Double,
    val color: Color,
)

/**
 * 72 格分段刻度分布环（精准移植 vibe-usage-app ModernDistributionRing）：
 * 每段按最大余数法分配刻度数，多段之间自动留 1 格暗隙；空数据时全部显示暗刻度。
 */
@Composable
fun DistributionRing(
    segments: List<RingSegment>,
    centerValue: String,
    centerLabel: String,
    modifier: Modifier = Modifier,
    size: Dp = 92.dp,
    monoLabel: Boolean = false,
) {
    val colors = LocalTokensColors.current
    val owners = remember(segments) { distributionTickOwners(segments.map { it.value }) }
    val gapColor = if (segments.isEmpty() || segments.all { it.value <= 0.0 }) colors.faint else colors.ringGap
    val scale = size.value / 88f

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val count = owners.size
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val outer = this.size.minDimension / 2f - 0.5.dp.toPx()
            val inner = outer - (9.dp.toPx() * scale)
            val strokePx = (1.7.dp.toPx() * scale).coerceAtLeast(1.2.dp.toPx())
            for (i in 0 until count) {
                val angle = ((i + 0.5) / count) * 2.0 * PI - PI / 2.0
                val cosA = cos(angle).toFloat()
                val sinA = sin(angle).toFloat()
                val owner = owners[i]
                val color = if (owner != null) segments[owner].color else gapColor
                drawLine(
                    color = color,
                    start = Offset(center.x + cosA * inner, center.y + sinA * inner),
                    end = Offset(center.x + cosA * outer, center.y + sinA * outer),
                    strokeWidth = strokePx,
                    cap = StrokeCap.Butt,
                )
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .padding(horizontal = 14.dp)
                .clearAndSetSemantics { },
        ) {
            FitText(
                text = centerValue,
                color = if (segments.isEmpty()) Palette.Dim else Palette.Text,
                size = 13.5.sp,
                minSize = 10.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = NumericFont,
            )
            Text(
                text = centerLabel,
                color = Palette.Muted,
                fontSize = TokensType.Micro,
                fontFamily = if (monoLabel) NumericFont else AppFont,
                maxLines = 1,
            )
        }
    }
}

/**
 * 72 格分布环的刻度归属算法（直接对应 ModernDistributionRing.tickOwners）：
 * 正份额至少占 1 格，余数按最大余数分配，超过 1 段时每段末格留 null 当段间暗隙。
 */
internal fun distributionTickOwners(values: List<Double>, count: Int = 72): List<Int?> {
    val sum = values.sumOf { it.coerceAtLeast(0.0) }
    if (sum <= 0.0 || count <= 0) return List(count.coerceAtLeast(0)) { null }
    val exact = values.map { it.coerceAtLeast(0.0) / sum * count }
    val runs = IntArray(values.size) { i ->
        if (exact[i] > 0.0) maxOf(1, floor(exact[i]).toInt()) else 0
    }
    var left = count - runs.sum()
    val byRemainder = exact.indices
        .filter { exact[it] > 0.0 }
        .sortedByDescending { exact[it] - floor(exact[it]) }
    while (left > 0 && byRemainder.isNotEmpty()) {
        for (index in byRemainder) {
            if (left <= 0) break
            runs[index] += 1
            left -= 1
        }
    }
    while (left < 0) {
        val longest = runs.indices.maxByOrNull { runs[it] } ?: break
        if (runs[longest] <= 1) break
        runs[longest] -= 1
        left += 1
    }
    val separated = runs.count { it > 0 } > 1
    val owners = ArrayList<Int?>(count)
    for (segment in runs.indices) {
        val run = runs[segment]
        if (run <= 0) continue
        val lit = if (separated && run > 1) run - 1 else run
        repeat(lit) { owners.add(segment) }
        repeat(run - lit) { owners.add(null) }
    }
    return owners
}

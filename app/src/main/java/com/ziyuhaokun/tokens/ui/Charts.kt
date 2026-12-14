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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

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
    /** 与 [values] 对齐；false 的槽位不画点、气泡显示「无数据」。 */
    present: List<Boolean> = emptyList(),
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
                present = present,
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
                val missing = present.size == to.size && !present[index]
                val valueText = if (missing) "无数据" else formatValue!!(to[index])
                val bubbleText = textMeasurer.measure(
                    text = buildAnnotatedString {
                        if (label.isNotEmpty()) {
                            withStyle(SpanStyle(color = muted)) { append(label) }
                            append("  ")
                        }
                        if (missing) {
                            withStyle(SpanStyle(color = muted)) { append(valueText) }
                        } else {
                            withStyle(SpanStyle(color = bubbleTextColor, fontWeight = FontWeight.Medium)) { append(valueText) }
                        }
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
                if (!missing) {
                    val markerR = 4.dp.toPx()
                    drawCircle(markerFill.copy(alpha = scrub), markerR, point)
                    drawCircle(
                        color = chartInk.copy(alpha = scrub),
                        radius = markerR,
                        center = point,
                        style = Stroke(width = 1.5.dp.toPx()),
                    )
                }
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

        // 底轴标签：起始 + 可选中间两档 + 末端（「现在 / 今天」高亮）。
        // 位置必须和 Canvas 里的刻度共用同一个 ratio；用 weight 均分会随标签宽度漂移。
        val showMid = midTicks.isNotEmpty() && !isLargeText()
        val axisDotPx = with(LocalDensity.current) { 3.dp.toPx() }
        val isPresent = endLabel.firstOrNull()?.isDigit() != true
        Layout(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            content = {
                Text(startLabel, color = Palette.Muted, fontSize = TokensType.Micro, fontFamily = NumericFont)
                if (showMid) {
                    midTicks.forEach { (_, label) ->
                        Text(label, color = Palette.Muted, fontSize = TokensType.Micro, fontFamily = NumericFont)
                    }
                }
                Text(
                    text = endLabel,
                    color = if (isPresent) Palette.Text else Palette.Muted,
                    fontSize = TokensType.Micro,
                    fontFamily = if (isPresent) AppFont else NumericFont,
                    fontWeight = if (isPresent) FontWeight.Medium else FontWeight.Normal,
                )
            },
        ) { measurables, constraints ->
            val labels = measurables.map { it.measure(Constraints()) }
            val width = constraints.maxWidth
            val height = labels.maxOfOrNull { it.height } ?: 0
            layout(width, height) {
                labels.first().place(0, 0)
                var index = 1
                if (showMid) {
                    midTicks.forEach { (ratio, _) ->
                        val label = labels[index++]
                        // 和绘制刻度一样取 usableW = width - dot；文字以刻度为中心。
                        val center = ratio * (width - axisDotPx)
                        label.place(
                            (center - label.width / 2f).roundToInt().coerceIn(0, (width - label.width).coerceAtLeast(0)),
                            0,
                        )
                    }
                }
                // 末端对齐最后一个数据点，而不是画布右缘。
                val end = labels.last()
                end.place((width - axisDotPx - end.width).roundToInt().coerceAtLeast(0), 0)
            }
        }
    }
}

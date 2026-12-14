package com.ziyuhaokun.tokens.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp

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
 * 把 present 掩码切成连续可画的区间。缺失槽位不进任何区间，
 * 曲线与填充在缺口处断开，不把「没有数据」画成贴底的 0。
 */
internal fun presentRuns(present: List<Boolean>): List<IntRange> {
    val runs = mutableListOf<IntRange>()
    var start = -1
    for (index in present.indices) {
        if (present[index]) {
            if (start < 0) start = index
        } else if (start >= 0) {
            runs += start..(index - 1)
            start = -1
        }
    }
    if (start >= 0) runs += start..present.lastIndex
    return runs
}

/**
 * 首页和桌面 4×4 小组件共用的单调面积图。
 *
 * [present] 为空或长度不匹配时按「全部有数据」画；否则只连有数据的相邻槽位，
 * 缺口两侧各自成段，单独的一个点画成圆点。
 */
internal fun DrawScope.drawUsageArea(
    values: List<Double>,
    color: Color,
    baselineColor: Color,
    reveal: Float = 1f,
    drawIn: Float = 1f,
    topInset: Float = 0f,
    present: List<Boolean>? = null,
) {
    if (values.isEmpty()) return
    val dotRadius = 3.dp.toPx()
    val baseline = size.height - 0.5.dp.toPx()
    val top = topInset + dotRadius + 2.dp.toPx()
    val points = usagePoints(values, reveal, topInset)
    val mask = present?.takeIf { it.size == values.size } ?: List(values.size) { true }
    val runs = presentRuns(mask)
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
        runs.forEach { run ->
            val runPoints = points.subList(run.first, run.last + 1)
            if (runPoints.size < 2) return@forEach
            val line = monotonePath(runPoints)
            val fill = Path().apply {
                addPath(line)
                lineTo(runPoints.last().x, baseline)
                lineTo(runPoints.first().x, baseline)
                close()
            }
            drawPath(
                path = fill,
                brush = Brush.verticalGradient(
                    colors = listOf(color.copy(alpha = 0.28f), color.copy(alpha = 0.02f)),
                    startY = top,
                    endY = baseline,
                ),
            )
        }
    }
    clipped {
        runs.forEach { run ->
            val runPoints = points.subList(run.first, run.last + 1)
            if (runPoints.size < 2) {
                drawCircle(color.copy(alpha = 0.92f), dotRadius, runPoints.first())
                return@forEach
            }
            drawPath(
                path = monotonePath(runPoints),
                color = color.copy(alpha = 0.92f),
                style = Stroke(
                    width = (if (values.size > 60) 1.3.dp else 1.6.dp).toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
    }
    val dotScale = ((drawIn - 0.85f) / 0.15f).coerceIn(0f, 1f)
    if (dotScale > 0f && mask.last()) drawCircle(color, dotRadius * dotScale, points.last())
}

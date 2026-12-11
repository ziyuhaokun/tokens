package com.ziyuhaokun.tokens.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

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
        // 「61%」作为一个整体居中：数字和单位都参与宽度。数值带负字距，
        // 末位字形的墨迹会向右溢出约 1dp，补一个左偏让可见组落在环心。
        Row(modifier = Modifier.offset(x = (-1).dp).clearAndSetSemantics { }) {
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
        // 数字行盒在字面上方还有一段行距，整组按行盒居中会让墨迹整体低约 1dp。
        val opticalLift = with(LocalDensity.current) { 13.5.sp.toDp() * 0.07f }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .padding(horizontal = 14.dp)
                .offset(y = -opticalLift)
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
            // 数字与标签作为一个整体参与环心居中：
            // - 标签行盒贴上数字基线，扣掉数字行盒在基线以下的 0.3em 行距；
            // - 标签上报的高度同步减去这段抬起量，整体居中才不会被标签尾巴带低。
            Text(
                text = centerLabel,
                color = Palette.Muted,
                fontSize = TokensType.Micro,
                fontFamily = if (monoLabel) NumericFont else AppFont,
                maxLines = 1,
                modifier = Modifier.layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    val labelLift = (13.5.sp.toDp() * 0.3f).roundToPx()
                    layout(placeable.width, (placeable.height - labelLift).coerceAtLeast(0)) {
                        placeable.placeRelative(0, -labelLift)
                    }
                },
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

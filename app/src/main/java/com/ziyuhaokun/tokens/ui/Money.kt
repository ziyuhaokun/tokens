package com.ziyuhaokun.tokens.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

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

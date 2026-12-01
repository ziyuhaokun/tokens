package com.ziyuhaokun.tokens.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ziyuhaokun.tokens.data.AccentChoice
import com.ziyuhaokun.tokens.data.FontScaleChoice
import com.ziyuhaokun.tokens.data.ThemeMode

/**
 * 视觉颜色角色，移植自 vibe-usage-app ModernTheme / SettingsTheme.modern。
 *
 * 设计语言：冷炭灰精密面板底 + 上亮下暗微渐变卡片（顶部 7% 白色边缘高光 + 底部紧阴影）+
 * 暖白墨色曲线与刻度（#EDE9E1）；正常状态不用刺眼绿，语义色只留给琥珀告警、珊瑚红报错与分布环色块。
 * 浅色模式沿用同一结构与对比度层级；强调色默认单色（原汁原味冷底暖墨），选彩后作用于核心金额与图表。
 */
@Immutable
data class TokensColors(
    val bg: Color,
    val cardTop: Color,
    val cardBottom: Color,
    val cardHighlight: Color,
    val cardShadow: Color,
    val raisedTop: Color,
    val raisedBottom: Color,
    val well: Color,
    val field: Color,
    val chip: Color,
    val hairline: Color,
    val hairlineSoft: Color,
    val text: Color,
    val textSoft: Color,
    val muted: Color,
    val dim: Color,
    val faint: Color,
    val ink: Color,
    val chartAccent: Color,
    val prominentLabel: Color,
    val markerFill: Color,
    val ringGap: Color,
    val ok: Color,
    val amber: Color,
    val warn: Color,
    val rankBlue: Color,
    val rankTeal: Color,
    val rankMagenta: Color,
    val rankGray: Color,
    val accent: Color,
    val isDark: Boolean,
)

private val ModernDarkText = Color(0xFFE7EBEE)
private val ModernDarkInk = Color(0xFFEDE9E1)

/** 深色：严格对齐 vibe-usage-app ModernTheme / SettingsTheme.modern。 */
val DarkTokensColors = TokensColors(
    bg = Color(0xFF131619),
    cardTop = Color(0xFF1E2227),
    cardBottom = Color(0xFF181B1F),
    cardHighlight = Color.White.copy(alpha = 0.07f),
    cardShadow = Color.Black.copy(alpha = 0.45f),
    raisedTop = Color(0xFF2A2E34),
    raisedBottom = Color(0xFF22262B),
    well = Color(0xFF0D1013),
    field = ModernDarkText.copy(alpha = 0.08f),
    chip = ModernDarkText.copy(alpha = 0.10f),
    hairline = ModernDarkText.copy(alpha = 0.14f),
    hairlineSoft = ModernDarkText.copy(alpha = 0.08f),
    text = ModernDarkText,
    textSoft = ModernDarkText.copy(alpha = 0.86f),
    muted = ModernDarkText.copy(alpha = 0.62f),
    dim = ModernDarkText.copy(alpha = 0.50f),
    faint = ModernDarkInk.copy(alpha = 0.13f),
    ink = ModernDarkInk,
    chartAccent = ModernDarkInk,
    prominentLabel = Color(0xFF16191C),
    markerFill = Color(0xFF1B1E23),
    ringGap = ModernDarkInk.copy(alpha = 0.07f),
    ok = ModernDarkText.copy(alpha = 0.86f),
    amber = Color(0xFFE7B369),
    warn = Color(0xFFE8796C),
    rankBlue = Color(0xFF608ECA),
    rankTeal = Color(0xFF4EB397),
    rankMagenta = Color(0xFF9C5B88),
    rankGray = ModernDarkText.copy(alpha = 0.26f),
    accent = ModernDarkText,
    isDark = true,
)

private val ModernLightText = Color(0xFF131619)
private val ModernLightInk = Color(0xFF2B2824)

/** 浅色：同套精密仪表盘结构的冷浅灰版本，保持一致层级与可读性。 */
val LightTokensColors = TokensColors(
    bg = Color(0xFFEFF1F3),
    cardTop = Color(0xFFFFFFFF),
    cardBottom = Color(0xFFF7F8FA),
    cardHighlight = Color.White.copy(alpha = 0.90f),
    cardShadow = Color(0xFF131619).copy(alpha = 0.08f),
    raisedTop = Color(0xFFFFFFFF),
    raisedBottom = Color(0xFFF3F5F7),
    well = Color(0xFFDDE1E6),
    field = ModernLightText.copy(alpha = 0.06f),
    chip = ModernLightText.copy(alpha = 0.09f),
    hairline = ModernLightText.copy(alpha = 0.14f),
    hairlineSoft = ModernLightText.copy(alpha = 0.08f),
    text = ModernLightText,
    textSoft = ModernLightText.copy(alpha = 0.86f),
    muted = ModernLightText.copy(alpha = 0.62f),
    dim = ModernLightText.copy(alpha = 0.50f),
    faint = ModernLightInk.copy(alpha = 0.12f),
    ink = ModernLightInk,
    chartAccent = ModernLightInk,
    prominentLabel = Color(0xFFF7F8FA),
    markerFill = Color(0xFFFFFFFF),
    ringGap = ModernLightInk.copy(alpha = 0.06f),
    ok = ModernLightText.copy(alpha = 0.86f),
    amber = Color(0xFFB97A22),
    warn = Color(0xFFC84B3E),
    rankBlue = Color(0xFF3E6FA8),
    rankTeal = Color(0xFF2E8E74),
    rankMagenta = Color(0xFF824270),
    rankGray = ModernLightText.copy(alpha = 0.28f),
    accent = ModernLightText,
    isDark = false,
)

val LocalTokensColors = staticCompositionLocalOf { DarkTokensColors }

/** 动态效果开关：false 时不播放入场/切换动画。 */
val LocalMotionEnabled = staticCompositionLocalOf { true }

/** 用户选的字号倍率。布局靠它决定要不要换行/缩字号，避免大字号挤成一团。 */
val LocalFontScale = staticCompositionLocalOf { 1f }

/**
 * 字号阶梯（结合桌面端 44 / 22 / 13 / 11 节奏与移动端可读性）。
 * 任何文字不小于 [Micro]（11sp）。
 */
object TokensType {
    /** 首页 / 年度的大金额（桌面端 44pt JetBrains Mono Light）。 */
    val Display = 44.sp
    /** 页面标题、次级大数字（桌面端 22pt）。 */
    val Title = 22.sp
    /** App 名、页头。 */
    val Header = 17.sp
    /** 卡片标题（「近期消耗」「按工具」——桌面端 13pt SemiBold，移动端 14sp 更清晰）。 */
    val CardTitle = 14.sp
    /** 正文、列表名称、可点的文字链接。 */
    val Body = 14.sp
    /** 结构化数字（等宽）。 */
    val Value = 13.5.sp
    /** 数字旁的标签（「Token」「活跃」）。 */
    val Label = 12.5.sp
    /** 次要说明、脚注。 */
    val Caption = 12.sp
    /** 最小号：坐标轴、图例、热力图刻度、百分比。 */
    val Micro = 11.sp
}

/** 间距与圆角（对齐桌面端紧致精密卡片比例）。 */
object TokensSpace {
    val Page = 14.dp
    val CardGap = 10.dp
    val CardPadding = 16.dp
    val CardPaddingCompact = 16.dp
    val CardRadius = 12.dp
    /** 可点击元素的最小点击高度。 */
    val MinTouch = 44.dp
}

/** 数字字体：JetBrains Mono（含 Light / Regular / Medium / Bold）。 */
val NumericFont: FontFamily = MonoNumericFont

/**
 * 大字号时把多列改成单列。
 * 读 LocalDensity：它已经叠了系统 fontScale 和 App 内的字号倍率，
 * 只认 App 倍率会让纯系统大字号用户进不了大字号布局。
 */
@Composable
fun isLargeText(): Boolean = largeText(LocalDensity.current.fontScale)

/** 金额进一步缩小用的更粗阈值，同样按最终生效字号判断。 */
@Composable
fun isExtraLargeText(): Boolean = extraLargeText(LocalDensity.current.fontScale)

/**
 * 颜色入口。保留 `Palette.Text` 写法，内部从当前主题读取。
 */
object Palette {
    val Bg: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.bg
    val CardTop: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.cardTop
    val CardBottom: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.cardBottom
    val CardHighlight: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.cardHighlight
    val CardShadow: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.cardShadow
    val RaisedTop: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.raisedTop
    val RaisedBottom: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.raisedBottom
    val Well: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.well
    val Field: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.field
    val Chip: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.chip
    val Hairline: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.hairline
    val HairlineSoft: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.hairlineSoft
    val Text: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.text
    val TextSoft: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.textSoft
    val Muted: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.muted
    val Dim: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.dim
    val Faint: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.faint
    val Ink: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.ink
    val ChartAccent: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.chartAccent
    val ProminentLabel: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.prominentLabel
    val MarkerFill: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.markerFill
    val RingGap: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.ringGap
    val Ok: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.ok
    val Amber: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.amber
    val Warn: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.warn
    val RankBlue: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.rankBlue
    val RankTeal: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.rankTeal
    val RankMagenta: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.rankMagenta
    val RankGray: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.rankGray
    val Accent: Color @Composable @ReadOnlyComposable get() = LocalTokensColors.current.accent
}

/** 强调色：单色 = 桌面端原汁原味冷白正文 + 暖白图表墨色；其余采用同系克制低饱和色。 */
fun accentColor(choice: AccentChoice, isDark: Boolean): Color = when (choice) {
    AccentChoice.MONO -> if (isDark) ModernDarkText else ModernLightText
    AccentChoice.BLUE -> if (isDark) Color(0xFF608ECA) else Color(0xFF3E6FA8)
    AccentChoice.PURPLE -> if (isDark) Color(0xFF9E84D8) else Color(0xFF6A4FB0)
    AccentChoice.TEAL -> if (isDark) Color(0xFF4EB397) else Color(0xFF2E8E74)
    AccentChoice.ORANGE -> if (isDark) Color(0xFFE7B369) else Color(0xFFB97A22)
}

private val DefaultTypography = Typography()
private val TokensTypography = Typography(
    displayLarge = DefaultTypography.displayLarge.copy(fontFamily = AppFont),
    displayMedium = DefaultTypography.displayMedium.copy(fontFamily = AppFont),
    displaySmall = DefaultTypography.displaySmall.copy(fontFamily = AppFont),
    headlineLarge = DefaultTypography.headlineLarge.copy(fontFamily = AppFont),
    headlineMedium = DefaultTypography.headlineMedium.copy(fontFamily = AppFont),
    headlineSmall = DefaultTypography.headlineSmall.copy(fontFamily = AppFont),
    titleLarge = DefaultTypography.titleLarge.copy(fontFamily = AppFont),
    titleMedium = DefaultTypography.titleMedium.copy(fontFamily = AppFont),
    titleSmall = DefaultTypography.titleSmall.copy(fontFamily = AppFont),
    bodyLarge = DefaultTypography.bodyLarge.copy(fontFamily = AppFont),
    bodyMedium = DefaultTypography.bodyMedium.copy(fontFamily = AppFont),
    bodySmall = DefaultTypography.bodySmall.copy(fontFamily = AppFont),
    labelLarge = DefaultTypography.labelLarge.copy(fontFamily = AppFont),
    labelMedium = DefaultTypography.labelMedium.copy(fontFamily = AppFont),
    labelSmall = DefaultTypography.labelSmall.copy(fontFamily = AppFont),
)

@Composable
fun TokensTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    accent: AccentChoice = AccentChoice.MONO,
    fontScale: FontScaleChoice = FontScaleChoice.STANDARD,
    motion: Boolean = true,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val base = if (dark) DarkTokensColors else LightTokensColors
    val chosenAccent = accentColor(accent, dark)
    val chartInk = if (accent == AccentChoice.MONO) base.ink else chosenAccent
    val colors = base.copy(accent = chosenAccent, chartAccent = chartInk)

    val scheme = if (dark) {
        darkColorScheme(
            primary = colors.accent,
            onPrimary = colors.prominentLabel,
            secondary = colors.muted,
            background = colors.bg,
            onBackground = colors.text,
            surface = colors.cardBottom,
            onSurface = colors.text,
            surfaceVariant = colors.cardTop,
            onSurfaceVariant = colors.muted,
            outline = colors.hairline,
            error = colors.warn,
        )
    } else {
        lightColorScheme(
            primary = colors.accent,
            onPrimary = colors.prominentLabel,
            secondary = colors.muted,
            background = colors.bg,
            onBackground = colors.text,
            surface = colors.cardBottom,
            onSurface = colors.text,
            surfaceVariant = colors.cardTop,
            onSurfaceVariant = colors.muted,
            outline = colors.hairline,
            error = colors.warn,
        )
    }

    // 文字大小走 density.fontScale：所有 sp 一起缩放，不用逐个改字号。
    val density = LocalDensity.current
    val scaled = Density(density.density, density.fontScale * fontScale.scale)

    CompositionLocalProvider(
        LocalTokensColors provides colors,
        LocalMotionEnabled provides motion,
        LocalFontScale provides fontScale.scale,
        LocalDensity provides scaled,
    ) {
        MaterialTheme(colorScheme = scheme, typography = TokensTypography) {
            ProvideTextStyle(value = TextStyle(fontFamily = AppFont), content = content)
        }
    }
}

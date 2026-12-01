package com.ziyuhaokun.tokens.ui

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.ziyuhaokun.tokens.R

/**
 * 小票用的等宽字体：打包进来的 JetBrains Mono（SIL OFL 1.1，见 third_party/JetBrainsMono-OFL.txt）。
 * 三个字重覆盖正文/强调/标题；Light 落到 Regular，避免细字重在小票上糊掉。
 */
val ReceiptFont: FontFamily = FontFamily(
    Font(R.font.jetbrains_mono_regular, FontWeight.Light),
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

/**
 * 界面数字等宽字体（对齐 vibe-usage-app ModernTheme.mono）：
 * 大金额与圆环核心数值使用 JetBrains Mono Light，其余数值用 Regular / Medium。
 */
val MonoNumericFont: FontFamily = FontFamily(
    Font(R.font.jetbrains_mono_light, FontWeight.Light),
    Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
    Font(R.font.jetbrains_mono_medium, FontWeight.Medium),
    Font(R.font.jetbrains_mono_medium, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono_bold, FontWeight.Bold),
)

/**
 * 界面正文与标签字体（对齐 vibe-usage-app ModernTheme.text）：
 * Schibsted Grotesk 覆盖拉丁字母与标点（SIL OFL 1.1，见 third_party/SchibstedGrotesk-OFL.txt），
 * 中文自动回退到系统黑体。
 */
val AppFont: FontFamily = FontFamily(
    Font(R.font.schibsted_grotesk_regular, FontWeight.Light),
    Font(R.font.schibsted_grotesk_regular, FontWeight.Normal),
    Font(R.font.schibsted_grotesk_medium, FontWeight.Medium),
    Font(R.font.schibsted_grotesk_semibold, FontWeight.SemiBold),
    Font(R.font.schibsted_grotesk_semibold, FontWeight.Bold),
)

package com.ziyuhaokun.tokens.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.android.tools.screenshot.PreviewTest
import com.ziyuhaokun.tokens.data.DayUsage
import com.ziyuhaokun.tokens.data.Range
import com.ziyuhaokun.tokens.data.UsageAgg
import com.ziyuhaokun.tokens.data.YearData
import com.ziyuhaokun.tokens.data.YearMetric
import java.time.LocalDate

// C5-A 的视觉核对样本：曲线在缺失处断开；热力图的缺失格留白，真实 0 是 faint。
// 由 layoutlib 在 JVM 上渲染成 PNG（./gradlew :app:updateDebugScreenshotTest）。

private val sampleEnd: LocalDate = LocalDate.of(2026, 12, 13)
private val sampleStart: LocalDate = sampleEnd.minusDays(364)

private fun sampleYear(): YearData {
    val days = (0 until 365).map { offset ->
        val date = sampleStart.plusDays(offset.toLong())
        when {
            // 每 9 天一个真实的 0：有记录，但没有量。
            offset % 9 == 0 -> DayUsage(date, 0.0, 0L, 0L, present = true)
            // 每 7 天留两天空白：没有任何 bucket / 会话。
            offset % 7 in 0..1 -> DayUsage(date, 0.0, 0L, 0L, present = false)
            else -> {
                val v = ((offset * 37) % 23) / 7.0
                DayUsage(date, v, (v * 1_000_000).toLong(), 0L, present = true)
            }
        }
    }
    return YearData(
        start = sampleStart,
        end = sampleEnd,
        days = days,
        totalCost = days.sumOf { it.cost },
        totalTokens = days.sumOf { it.tokens },
        activeDays = days.count { it.hasUsage },
        longestStreak = 4,
        bestByCost = days.maxByOrNull { it.cost },
        bestByTokens = days.maxByOrNull { it.tokens },
    )
}

/** 一天真实 0（贴底点）+ 一天缺失（断口），看曲线是否只断在该断的地方。 */
private val sampleChart = ChartWindow(
    values = listOf(1.2, 0.0, 0.0, 0.0, 2.4, 1.1, 3.0),
    startLabel = "12-07",
    endLabel = "今天",
    pointLabels = listOf("12-07", "12-08", "12-09", "12-10", "12-11", "12-12", "12-13"),
    present = listOf(true, true, false, true, true, true, true),
)

class PresentPreview {

    @PreviewTest
    @Preview(name = "PresentLight", widthDp = 390, heightDp = 980, showBackground = true)
    @Composable
    fun presentLight() {
        sample(dark = false)
    }

    @PreviewTest
    @Preview(name = "PresentDark", widthDp = 390, heightDp = 980, showBackground = true)
    @Composable
    fun presentDark() {
        sample(dark = true)
    }
}

@Composable
private fun sample(dark: Boolean) {
    CompositionLocalProvider(
        LocalTokensColors provides if (dark) DarkTokensColors else LightTokensColors,
        LocalMotionEnabled provides false,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Palette.Bg)
                .padding(TokensSpace.Page),
            verticalArrangement = Arrangement.spacedBy(TokensSpace.CardGap),
        ) {
            HeroCard(
                range = Range.D7,
                totals = UsageAgg.Totals(
                    cost = 7.7,
                    tokens = 770_000_000,
                    cachedInput = 120_000_000,
                    activeSeconds = 18_000,
                    sessions = 12,
                    hosts = 2,
                    sources = 3,
                ),
                chart = sampleChart,
                loading = false,
                onPrint = {},
            )
            HeatCard(data = sampleYear(), metric = YearMetric.COST, onMetric = {})
        }
    }
}

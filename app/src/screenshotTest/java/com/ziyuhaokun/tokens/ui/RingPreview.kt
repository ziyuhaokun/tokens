package com.ziyuhaokun.tokens.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.android.tools.screenshot.PreviewTest
import com.ziyuhaokun.tokens.data.UsageAgg

// 环心文字的固定排版样本：缓存环 + 三种分布环，数据固定，只看排版和基线。
// 由 layoutlib 在 JVM 上渲染成 PNG（./gradlew :app:updateDebugScreenshotTest）。

private val previewTools = listOf(
    UsageAgg.Row(key = "claude-code", name = "Claude Code", cost = 46.60, tokens = 40_100_000),
    UsageAgg.Row(key = "cursor", name = "Cursor", cost = 33.03, tokens = 20_300_000),
    UsageAgg.Row(key = "codex", name = "Codex", cost = 22.78, tokens = 5_100_000),
)

private val previewModels = listOf(
    UsageAgg.Row(key = "claude-opus", name = "claude-opus", cost = 48.92, tokens = 40_100_000),
    UsageAgg.Row(key = "claude-sonnet", name = "claude-sonnet", cost = 40.13, tokens = 20_300_000),
    UsageAgg.Row(key = "gpt-5", name = "gpt-5", cost = 23.84, tokens = 5_100_000),
)

private val previewComposition = listOf(
    UsageAgg.Row(key = "input", name = "输入", cost = 0.0, tokens = 25_000_000),
    UsageAgg.Row(key = "output", name = "输出", cost = 0.0, tokens = 8_200_000),
    UsageAgg.Row(key = "cache_read", name = "缓存读", cost = 0.0, tokens = 41_300_000),
    UsageAgg.Row(key = "cache_write", name = "缓存写", cost = 0.0, tokens = 2_400_000),
)

class RingPreview {

    @PreviewTest
    @Preview(name = "RingCards", widthDp = 390, heightDp = 1100, showBackground = true)
    @Composable
    fun ringCards() {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Palette.Bg)
                .padding(TokensSpace.Page),
            verticalArrangement = Arrangement.spacedBy(TokensSpace.CardGap),
        ) {
            CacheCard(cachedInput = 41_300_000, tokens = 65_500_000)
            DistributionCard(title = "工具分布", rows = previewTools, metric = DetailMetric.COST, onMetric = {})
            DistributionCard(title = "模型分布", rows = previewModels, metric = DetailMetric.COST, onMetric = {})
            DistributionCard(title = "Token 构成", rows = previewComposition, metric = DetailMetric.TOKENS, onMetric = null)
        }
    }

    @PreviewTest
    @Preview(name = "RingCardsLarge", widthDp = 390, heightDp = 1500, fontScale = 1.3f, showBackground = true)
    @Composable
    fun ringCardsLarge() {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Palette.Bg)
                .padding(TokensSpace.Page),
            verticalArrangement = Arrangement.spacedBy(TokensSpace.CardGap),
        ) {
            CacheCard(cachedInput = 41_300_000, tokens = 65_500_000)
            DistributionCard(title = "工具分布", rows = previewTools, metric = DetailMetric.COST, onMetric = {})
            DistributionCard(title = "Token 构成", rows = previewComposition, metric = DetailMetric.TOKENS, onMetric = null)
        }
    }
}

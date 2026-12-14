package com.ziyuhaokun.tokens.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ziyuhaokun.tokens.data.NumberFormats
import com.ziyuhaokun.tokens.data.Range

@Composable
fun DashboardScreen(
    state: DashboardState,
    tab: AppTab,
    onTab: (AppTab) -> Unit,
    onRange: (Range) -> Unit,
    onRefresh: () -> Unit,
    onSettings: () -> Unit,
    onPrint: () -> Unit,
) {
    val usage = state.usage
    ScreenScaffold(refreshing = state.loading, onRefresh = onRefresh) {
        Spacer(Modifier.height(8.dp))

        ScreenHeader(
            subtitle = Fmt.handle(usage?.accountHandle),
            tab = tab,
            onTab = onTab,
            onSettings = onSettings,
        )

        Spacer(Modifier.height(6.dp))
        RangeTabs(selected = state.range, onSelect = onRange)
        Spacer(Modifier.height(4.dp))

        if (state.error != null) {
            ErrorCard(message = state.error, staleAt = if (state.stale) state.fetchedAt else null)
            Spacer(Modifier.height(TokensSpace.CardGap))
        }

        if (usage == null) {
            EmptyCard(loading = state.loading)
        } else {
            val model = remember(usage, state.range) { buildModel(usage, state.range) }
            val totals = model.totals

            HeroCard(
                range = state.range,
                totals = totals,
                chart = model.chart,
                loading = state.loading,
                onPrint = onPrint,
            )

            Spacer(Modifier.height(TokensSpace.CardGap))
            if (isLargeText()) {
                CacheCard(cachedInput = totals.cachedInput, tokens = totals.tokens)
                Spacer(Modifier.height(TokensSpace.CardGap))
                ActivityCard(
                    activeSeconds = totals.activeSeconds,
                    sessions = totals.sessions,
                    hosts = totals.hosts,
                )
            } else {
                Row(
                    modifier = Modifier.height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(TokensSpace.CardGap),
                ) {
                    CacheCard(
                        cachedInput = totals.cachedInput,
                        tokens = totals.tokens,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    ActivityCard(
                        activeSeconds = totals.activeSeconds,
                        sessions = totals.sessions,
                        hosts = totals.hosts,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }

            // 分布环卡片区：对齐 vibe-usage-app ModernDetailsSection（72 格彩色刻度环 + Top3 色块行 + 可展开其余）
            var sourceMetric by rememberSaveable { mutableStateOf(DetailMetric.COST) }
            var modelMetric by rememberSaveable { mutableStateOf(DetailMetric.COST) }
            var projectMetric by rememberSaveable { mutableStateOf(DetailMetric.COST) }

            Spacer(Modifier.height(TokensSpace.CardGap))
            DistributionCard(
                title = "工具分布",
                rows = model.bySource,
                metric = sourceMetric,
                onMetric = { sourceMetric = it },
            )

            Spacer(Modifier.height(TokensSpace.CardGap))
            DistributionCard(
                title = "模型分布",
                rows = model.byModel,
                metric = modelMetric,
                onMetric = { modelMetric = it },
            )

            Spacer(Modifier.height(TokensSpace.CardGap))
            DistributionCard(
                title = "Token 构成",
                rows = model.tokenComposition,
                metric = DetailMetric.TOKENS,
                onMetric = null,
            )

            val projects = model.byProject
            val onlyUnknown = projects.isNotEmpty() && projects.all { it.key == "unknown" }
            Spacer(Modifier.height(TokensSpace.CardGap))
            if (onlyUnknown) {
                SoftCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CardLabel("项目分布")
                        Spacer(Modifier.weight(1f))
                        SmallLabel("未上传项目名", color = Palette.Dim)
                    }
                }
            } else {
                DistributionCard(
                    title = "项目分布",
                    rows = projects,
                    metric = projectMetric,
                    onMetric = { projectMetric = it },
                )
            }
        }

        Spacer(Modifier.height(10.dp))
        Footer(
            fetchedAt = state.fetchedAt,
            stale = state.stale,
            loading = state.loading,
            onRefresh = onRefresh,
        )
        Spacer(Modifier.height(18.dp))
    }
}

@Composable
internal fun ErrorCard(message: String, staleAt: Long?) {
    SoftCard(contentPadding = TokensSpace.CardPaddingCompact) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(Palette.Warn),
            )
            Spacer(Modifier.width(8.dp))
            Text(text = message, color = Palette.Warn, fontSize = TokensType.Body, fontWeight = FontWeight.Medium)
        }
        if (staleAt != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = "显示上次缓存 · ${Fmt.clock(staleAt)}",
                color = Palette.Dim,
                fontSize = TokensType.Caption,
                fontFamily = NumericFont,
            )
        }
    }
}

@Composable
internal fun EmptyCard(loading: Boolean) {
    SoftCard {
        Text(
            text = if (loading) "正在拉取…" else "暂无数据",
            color = Palette.TextSoft,
            fontSize = TokensType.CardTitle,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "当前区间没有记录，桌面端或 CLI 同步后将自动显示。",
            color = Palette.Dim,
            fontSize = TokensType.Caption,
            lineHeight = 18.sp,
        )
    }
}

/** 底栏：状态圆点（对齐桌面端 Modern 正常亮白、陈旧灰暗）+ 更新时间 + 刷新。 */
@Composable
internal fun Footer(fetchedAt: Long?, stale: Boolean, loading: Boolean, onRefresh: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (stale) Palette.Dim else Palette.Ok),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "更新于 ${Fmt.clock(fetchedAt)} · ${Fmt.ago(fetchedAt)}",
            color = Palette.Muted,
            fontSize = TokensType.Micro,
            fontFamily = NumericFont,
            modifier = Modifier.weight(1f),
        )
        TextAction(
            text = if (loading) "刷新中…" else "刷新",
            onClick = onRefresh,
            enabled = !loading,
            flushEnd = true,
        )
    }
}

/**
 * 趋势图给读屏用的整段描述。
 */
internal fun trendDescription(
    rangeLabel: String,
    nf: NumberFormats,
    total: Double,
    values: List<Double>,
    labels: List<String>,
    present: List<Boolean> = emptyList(),
): String {
    val peakIndex = values.indices.maxByOrNull { values[it] }
    val peak = if (peakIndex != null && values[peakIndex] > 0.0) {
        val at = labels.getOrNull(peakIndex)?.takeIf { it.isNotBlank() }?.let { "（$it）" }.orEmpty()
        "，最高 ${nf.money(values[peakIndex])}$at"
    } else {
        ""
    }
    val latestMissing = values.isNotEmpty() && present.size == values.size && !present.last()
    val latest = when {
        values.isEmpty() -> ""
        latestMissing -> "，最新无数据"
        else -> "，最新 ${nf.money(values.last())}"
    }
    val gaps = if (present.size == values.size) present.count { !it } else 0
    val missing = if (gaps > 0) "，$gaps 个时段无数据" else ""
    return "$rangeLabel 费用趋势，合计 ${nf.money(total)}$peak$latest$missing"
}

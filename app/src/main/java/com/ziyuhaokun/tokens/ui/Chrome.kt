package com.ziyuhaokun.tokens.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ziyuhaokun.tokens.data.Range

/**
 * 页面外壳：下拉刷新 + 竖向滚动 + 安全区内边距 + 页面左右留白。
 * 概览和热力两个页面共用，手势和边距保持一致。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScreenScaffold(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    val state = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        state = state,
        // 只让顶部和左右避开系统栏；底部让内容穿到手势条下面，才叫沉浸式。
        modifier = Modifier
            .fillMaxSize()
            .background(Palette.Bg)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            ),
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = state,
                isRefreshing = refreshing,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = Palette.RaisedTop,
                color = Palette.Text,
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = TokensSpace.Page)
                // 末尾留出手势条的高度，滑到底时最后一张卡片不会被小白条盖住。
                .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 8.dp),
            content = content,
        )
    }
}

/**
 * 桌面端 ModernCardBackground 同款材质：
 * 紧致圆角（12dp）+ 上亮下暗微渐变 + 顶部 1dp 白色渐隐边缘高光 + 底部 1dp 紧阴影。
 */
@Composable
fun SoftCard(
    modifier: Modifier = Modifier,
    contentPadding: Dp = TokensSpace.CardPadding,
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    raised: Boolean = false,
    radius: Dp = TokensSpace.CardRadius,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalTokensColors.current
    val topColor = if (raised) colors.raisedTop else colors.cardTop
    val bottomColor = if (raised) colors.raisedBottom else colors.cardBottom
    val highlight = if (raised && colors.isDark) Color.White.copy(alpha = 0.08f) else colors.cardHighlight
    val shadowColor = colors.cardShadow
    val subtleBorder = if (colors.isDark) Color.Transparent else colors.hairlineSoft
    val shape = RoundedCornerShape(radius)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val r = radius.toPx()
                val cr = CornerRadius(r, r)
                // 底部 1dp 紧阴影（模拟 `shadow(black 0.45, radius: 1, y: 1)`）
                drawRoundRect(
                    color = shadowColor,
                    topLeft = Offset(0f, 1.dp.toPx()),
                    size = size,
                    cornerRadius = cr,
                )
            }
            .clip(shape)
            .background(Brush.verticalGradient(listOf(topColor, bottomColor)))
            .drawWithContent {
                drawContent()
                val strokePx = 1.dp.toPx()
                val half = strokePx / 2f
                val r = (radius.toPx() - half).coerceAtLeast(0f)
                val cr = CornerRadius(r, r)
                val insetSize = Size(size.width - strokePx, size.height - strokePx)
                if (subtleBorder.alpha > 0f) {
                    drawRoundRect(
                        color = subtleBorder,
                        topLeft = Offset(half, half),
                        size = insetSize,
                        cornerRadius = cr,
                        style = Stroke(width = strokePx),
                    )
                }
                // `inset 0 1px 0 rgba(255,255,255,.07)`：顶部边缘高光顺圆角渐隐。
                val fadeHeight = radius.toPx().coerceAtLeast(strokePx * 2f)
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(highlight, Color.Transparent),
                        startY = 0f,
                        endY = fadeHeight,
                    ),
                    topLeft = Offset(half, half),
                    size = insetSize,
                    cornerRadius = cr,
                    style = Stroke(width = strokePx),
                )
            }
            .padding(contentPadding),
        verticalArrangement = verticalArrangement,
        content = content,
    )
}

/** 卡片标题：对齐 ModernCard（14sp SemiBold，次级亮白，不抢大数字风头）。 */
@Composable
fun CardLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        color = Palette.Muted,
        fontSize = TokensType.CardTitle,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier,
    )
}

@Composable
fun SmallLabel(text: String, modifier: Modifier = Modifier, color: Color = Palette.Muted) {
    Text(text = text, color = color, fontSize = TokensType.Caption, modifier = modifier)
}

/**
 * 桌面端 ModernLamp：凹槽小圆灯，开启时亮白微发光，关闭时暗灰。
 */
@Composable
fun ModernLamp(isOn: Boolean, modifier: Modifier = Modifier) {
    val colors = LocalTokensColors.current
    val lampOnColor = if (colors.isDark) Color(0xFFEEF0F2) else colors.text
    val lampOffColor = if (colors.isDark) Color(0xFF2B3036) else colors.text.copy(alpha = 0.22f)
    Canvas(modifier = modifier.size(12.dp)) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val outerR = size.minDimension / 2f
        // 凹槽底
        drawCircle(color = colors.well, radius = outerR, center = c)
        // 凹槽内顶暗边 + 下唇极淡反光
        drawCircle(
            color = Color.Black.copy(alpha = if (colors.isDark) 0.55f else 0.14f),
            radius = outerR - 0.5.dp.toPx(),
            center = c,
            style = Stroke(width = 1.dp.toPx()),
        )
        if (isOn && colors.isDark) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.text.copy(alpha = 0.55f), Color.Transparent),
                    center = c,
                    radius = outerR,
                ),
                radius = outerR,
                center = c,
            )
        }
        drawCircle(
            color = if (isOn) lampOnColor else lampOffColor,
            radius = 3.dp.toPx(),
            center = c,
        )
    }
}

/** 一级视图。 */
enum class AppTab(val label: String) {
    OVERVIEW("概览"),
    YEAR("热力"),
}

/**
 * 标题行（对齐 ModernHeaderBar + ModernSubscriptionRow）：
 * 左边 Tokens（SemiBold）+ 账号；右边凹槽发光灯 + 概览/热力无框胶囊 + 竖分隔线 + 设置。
 */
@Composable
fun ScreenHeader(
    subtitle: String,
    tab: AppTab,
    onTab: (AppTab) -> Unit,
    onSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Tokens",
                color = Palette.Text,
                fontSize = TokensType.Header,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.25).sp,
            )
            Text(
                text = subtitle,
                color = Palette.Dim,
                fontSize = TokensType.Micro,
                fontFamily = NumericFont,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AppTabSwitch(selected = tab, onSelect = onTab)
        Box(
            modifier = Modifier
                .padding(horizontal = 10.dp)
                .width(1.dp)
                .height(14.dp)
                .background(Palette.Hairline),
        )
        // 32dp 行高让右侧控件与左侧两行标题在视觉中心上对齐；44dp 会把文字压低约 5dp。
        TextAction(text = "设置", onClick = onSettings, minHeight = 32.dp, flushEnd = true)
    }
}

@Composable
private fun AppTabSwitch(selected: AppTab, onSelect: (AppTab) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppTab.entries.forEach { entry ->
            val isOn = entry == selected
            Box(
                modifier = Modifier
                    .heightIn(min = 32.dp)
                    .semantics { this.selected = isOn }
                    .clickable(role = Role.Tab) { if (!isOn) onSelect(entry) },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isOn) Palette.Chip else Color.Transparent)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (entry == AppTab.OVERVIEW) {
                        ModernLamp(isOn = isOn)
                    }
                    Text(
                        text = entry.label,
                        color = if (isOn) Palette.Text else Palette.Muted,
                        fontSize = TokensType.Label,
                        fontWeight = if (isOn) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * 时间范围（对齐桌面端 RecentUsageChip）：无外框、无下划线，选中项点亮 10% 透明胶囊底。
 * 英文/数字周期（24H / 7D / ...）用等宽字体，「今天」用正文体。
 */
@Composable
fun RangeTabs(selected: Range, onSelect: (Range) -> Unit, modifier: Modifier = Modifier) {
    if (isLargeText()) {
        Row(
            modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Range.entries.forEach { range ->
                RangeTab(range, range == selected, onSelect, Modifier)
            }
        }
    } else {
        // 不用等分权重：等分格会把首尾文字从 14dp 页边距再往里推约 12dp，
        // 且胶囊宽窄不一时刻度间的空白不均。SpaceBetween 让首尾贴住页边距。
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Range.entries.forEach { range ->
                RangeTab(range, range == selected, onSelect, Modifier)
            }
        }
    }
}

@Composable
private fun RangeTab(range: Range, active: Boolean, onSelect: (Range) -> Unit, modifier: Modifier) {
    val isMono = range != Range.TODAY
    Box(
        modifier = modifier
            .heightIn(min = 32.dp)
            .semantics { this.selected = active }
            .clickable(role = Role.Tab) { onSelect(range) },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (active) Palette.Chip else Color.Transparent)
                .padding(horizontal = 9.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = range.label,
                color = if (active) Palette.Accent else Palette.Muted,
                fontSize = TokensType.Caption,
                fontFamily = if (isMono) NumericFont else AppFont,
                fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
fun HairlineDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(Palette.HairlineSoft),
    )
}

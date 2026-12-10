package com.ziyuhaokun.tokens.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ziyuhaokun.tokens.data.UsageAgg

/** 「Token  65.5M」对齐桌面端 RecentUsageRowLabel：左侧 12sp 次级标签，右侧等宽 Medium 数值。 */
@Composable
fun StatPair(label: String, value: String, valueColor: Color = Palette.Text) {
    // 标签与数值字号不同，必须按基线对齐；CenterVertically 对齐的是行盒，基线会漂。
    Row {
        Text(
            text = label,
            color = Palette.Muted,
            fontSize = TokensType.Caption,
            maxLines = 1,
            softWrap = false,
            modifier = (if (isLargeText()) Modifier else Modifier.widthIn(min = 48.dp))
                .alignByBaseline(),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = value,
            color = valueColor,
            fontSize = TokensType.Value,
            fontWeight = FontWeight.Medium,
            fontFamily = NumericFont,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.alignByBaseline(),
        )
    }
}

/** TextAction 左右内边距；[TextAction] 贴右时用它做等量反向补偿。 */
private val ActionSidePadding = 10.dp

/**
 * 可点的文字链接（「设置」「刷新」「← 返回」）。
 * [flushEnd] = true 时把 10dp 内边距从视觉右缘移出去，让文字真正贴住父容器右缘；
 * 点击区仍随文字一起右移，不缩小。[minHeight] 让标题行可以不被 44dp 撑高。
 */
@Composable
fun TextAction(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = Palette.Muted,
    enabled: Boolean = true,
    minHeight: Dp = TokensSpace.MinTouch,
    flushEnd: Boolean = false,
) {
    Box(
        modifier = modifier
            .then(if (flushEnd) Modifier.offset(x = ActionSidePadding) else Modifier)
            .heightIn(min = minHeight)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = ActionSidePadding),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = if (enabled) color else Palette.Dim,
            fontSize = TokensType.Body,
            fontWeight = FontWeight.Medium,
        )
    }
}

/**
 * 桌面端无外框胶囊切换器（ModernMetricSwitch / SettingsSegmented 同款）：
 * 选中项使用 10% 透明胶囊底 + 高亮文字，未选中透明底 + 次级文字。
 */
@Composable
fun <T> ModernPillSwitch(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    monoLabel: (T) -> Boolean = { false },
    minTouchHeight: Dp = 36.dp,
    pillHeight: Dp = 26.dp,
    horizontalPadding: Dp = 10.dp,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { (value, label) ->
            val isOn = value == selected
            Box(
                modifier = Modifier
                    .heightIn(min = minTouchHeight)
                    .semantics { this.selected = isOn }
                    .clickable(role = Role.Tab) { if (!isOn) onSelect(value) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = pillHeight)
                        .clip(CircleShape)
                        .background(if (isOn) Palette.Chip else Color.Transparent)
                        .padding(horizontal = horizontalPadding, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = if (isOn) Palette.Text else Palette.Muted,
                        fontSize = TokensType.Caption,
                        fontFamily = if (monoLabel(value)) NumericFont else AppFont,
                        fontWeight = if (isOn) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

/**
 * 排行行（旧版备用保留，视觉已统一为 Modern 语义色）。
 */
@Composable
fun RankingRow(
    row: UsageAgg.Row,
    maxCost: Double,
    showSessions: Boolean = false,
    divider: Boolean = true,
) {
    val nf = LocalNumberFormats.current
    val share = if (maxCost > 0.0) (row.cost / maxCost).toFloat().coerceIn(0f, 1f) else 0f
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "${row.name}，${nf.money(row.cost)}，${nf.tokens(row.tokens)} tokens"
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = row.name,
                color = Palette.TextSoft,
                fontSize = TokensType.Body,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (showSessions) {
                Text(
                    text = "${row.sessions} · ${Fmt.duration(row.activeSeconds)}",
                    color = Palette.Dim,
                    fontSize = TokensType.Caption,
                    fontFamily = NumericFont,
                )
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text = nf.money(row.cost),
                color = Palette.Text,
                fontSize = TokensType.Value,
                fontWeight = FontWeight.Medium,
                fontFamily = NumericFont,
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = nf.tokens(row.tokens),
                color = Palette.Muted,
                fontSize = TokensType.Caption,
                fontFamily = NumericFont,
                maxLines = 1,
                modifier = Modifier.width(60.dp),
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .clip(RoundedCornerShape(1.dp))
                .background(if (divider) Palette.HairlineSoft else Color.Transparent),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(share)
                    .height(2.dp)
                    .background(Palette.ChartAccent.copy(alpha = 0.65f)),
            )
        }
    }
}

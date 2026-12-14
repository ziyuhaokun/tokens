package com.ziyuhaokun.tokens.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ziyuhaokun.tokens.data.AccentChoice
import com.ziyuhaokun.tokens.data.CurrencyChoice
import com.ziyuhaokun.tokens.data.DEFAULT_CNY_PER_USD
import com.ziyuhaokun.tokens.data.ReceiptLanguage
import com.ziyuhaokun.tokens.data.ReceiptStyle
import com.ziyuhaokun.tokens.data.SettingsChange
import com.ziyuhaokun.tokens.data.UnitStyle
import com.ziyuhaokun.tokens.widget.WidgetSize
import com.ziyuhaokun.tokens.data.FontScaleChoice
import com.ziyuhaokun.tokens.data.StoredSettings
import com.ziyuhaokun.tokens.data.ThemeMode

/**
 * 设置独立成页：左边标签、右边控件，一屏能看全。
 * 所有选项点一下就生效（写 DataStore），不需要「保存」。
 */
@Composable
fun SettingsScreen(
    settings: StoredSettings?,
    versionName: String,
    onBack: () -> Unit,
    /** 普通设置项的唯一保存入口：界面只描述「改了什么」。 */
    onChange: (SettingsChange) -> Unit,
    /** 主题切换额外带上触点坐标：圆形揭开从这个点开始。 */
    onThemeModeAt: (ThemeMode, Offset) -> Unit,
    /** 按当前样式 / 语言打一张小票看看。 */
    onPreviewReceipt: () -> Unit,
    /** 桌面支持从 App 里直接添加小组件时为 true。 */
    canPinWidget: Boolean,
    onPinWidget: suspend (WidgetSize) -> Boolean,
    onSignOut: () -> Unit,
    onClearCache: () -> Unit,
    /** 「检查更新」那一行显示的文字（随检查 / 下载进度变化）。 */
    updateStatus: String = "检查更新",
    /** 有新版本要处理时为 true，那一行换成醒目的颜色。 */
    updateAttention: Boolean = false,
    /** 正在检查时不接点击，免得连点发出一串请求。 */
    updateBusy: Boolean = false,
    onCheckUpdate: () -> Unit = {},
) {
    var cleared by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Palette.Bg)
            // 底部不避让：内容穿到手势条下面；末尾再补出手势条高度的留白。
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = TokensSpace.Page)
            .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 8.dp),
    ) {
        Spacer(Modifier.height(8.dp))

        // 返回 + 标题。TextAction 自带 10dp 横向内边距，往左挪回来才对得上标题的左边缘。
        TextAction(
            text = "← 返回",
            onClick = onBack,
            modifier = Modifier.offset(x = (-10).dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "设置",
            color = Palette.Text,
            fontSize = TokensType.Title,
            fontWeight = FontWeight.SemiBold,
        )

        Spacer(Modifier.height(TokensSpace.CardGap))

        // 外观
        SettingsGroup("外观") {
            SettingsRow("主题") {
                SegmentedRow(
                    options = ThemeMode.entries.map { it to it.label },
                    selected = settings?.themeMode ?: ThemeMode.SYSTEM,
                    onSelect = { onChange(SettingsChange.Theme(it)) },
                    // 指尖位置：主题切换的圆形揭开从这个点开始。
                    onSelectAt = onThemeModeAt,
                )
            }
            HairlineDivider()
            SettingsRow("文字大小") {
                SegmentedRow(
                    options = FontScaleChoice.entries.map { it to it.label },
                    selected = settings?.fontScale ?: FontScaleChoice.STANDARD,
                    onSelect = { onChange(SettingsChange.FontScale(it)) },
                )
            }
            HairlineDivider()
            SettingsRow("动态效果") {
                SegmentedRow(
                    options = listOf(true to "完整", false to "精简"),
                    selected = settings?.motion ?: true,
                    onSelect = { onChange(SettingsChange.Motion(it)) },
                )
            }
        }

        Spacer(Modifier.height(TokensSpace.CardGap))

        // 强调色
        SettingsGroup("配色") {
            SettingsRow("强调色") {
                AccentRow(
                    selected = settings?.accent ?: AccentChoice.MONO,
                    onSelect = { onChange(SettingsChange.Accent(it)) },
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "只作用于大金额、选中的标签、图表主线和热力图最亮档。选「单色」就是纯黑白。",
                color = Palette.Dim,
                fontSize = TokensType.Caption,
                lineHeight = TokensType.Caption * 1.45f,
            )
        }

        Spacer(Modifier.height(TokensSpace.CardGap))

        // 数字显示：货币与 token 单位，首页 / 热力 / 小组件 / 小票一起生效。
        val currency = settings?.currency ?: CurrencyChoice.USD
        SettingsGroup("数字显示") {
            SettingsRow("货币") {
                SegmentedRow(
                    options = CurrencyChoice.entries.map { it to it.label },
                    selected = currency,
                    onSelect = { onChange(SettingsChange.Currency(it)) },
                )
            }
            if (currency == CurrencyChoice.CNY) {
                HairlineDivider()
                SettingsRow("汇率") {
                    RateField(
                        rate = settings?.cnyPerUsd ?: DEFAULT_CNY_PER_USD,
                        onCommit = { onChange(SettingsChange.CnyPerUsd(it)) },
                    )
                }
            }
            HairlineDivider()
            SettingsRow("Token 单位") {
                SegmentedRow(
                    options = UnitStyle.entries.map { it to it.label },
                    selected = settings?.units ?: UnitStyle.EN,
                    onSelect = { onChange(SettingsChange.Units(it)) },
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (currency == CurrencyChoice.CNY) {
                    "服务端按美元估算费用，这里按上面的汇率换算成人民币，仅供参考。"
                } else {
                    "费用是服务端按美元估算的值。"
                },
                color = Palette.Dim,
                fontSize = TokensType.Caption,
                lineHeight = TokensType.Caption * 1.45f,
            )
        }

        Spacer(Modifier.height(TokensSpace.CardGap))

        // 小票：纸张样式 + 文字语言；货币 / 单位跟「数字显示」走。
        val receiptStyle = settings?.receiptStyle ?: ReceiptStyle.CLASSIC
        SettingsGroup("小票") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SettingsRowLabel("样式", Modifier.weight(1f))
                Text(receiptStyle.label, color = Palette.Dim, fontSize = TokensType.Caption)
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ReceiptStyle.entries.forEach { style ->
                    ReceiptStyleSwatch(
                        style = style,
                        selected = style == receiptStyle,
                        onClick = { if (style != receiptStyle) onChange(SettingsChange.ReceiptStyle(style)) },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            HairlineDivider()
            SettingsRow("语言") {
                SegmentedRow(
                    options = ReceiptLanguage.entries.map { it to it.label },
                    selected = settings?.receiptLanguage ?: ReceiptLanguage.MIXED,
                    onSelect = { onChange(SettingsChange.ReceiptLanguage(it)) },
                )
            }
            HairlineDivider()
            ActionRow("预览小票") { onPreviewReceipt() }
        }

        Spacer(Modifier.height(TokensSpace.CardGap))

        WidgetSettingsGroup(canPinWidget, onPinWidget)

        Spacer(Modifier.height(TokensSpace.CardGap))

        // 数据
        SettingsGroup("数据") {
            SettingsRow("服务器") {
                Text(
                    text = settings?.baseUrl ?: "—",
                    color = Palette.TextSoft,
                    fontSize = TokensType.Value,
                    fontFamily = NumericFont,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            HairlineDivider()
            SettingsRow("API Key") {
                Text(
                    text = settings?.apiKey?.let { maskKey(it) } ?: "未配置",
                    color = Palette.Dim,
                    fontSize = TokensType.Value,
                    fontFamily = NumericFont,
                    maxLines = 1,
                )
            }
            HairlineDivider()
            ActionRow(
                label = if (cleared) "缓存已清除" else "清除本地缓存",
                valueColor = if (cleared) Palette.Ok else null,
            ) {
                // onClearCache 内部会在清完之后自己触发刷新。
                onClearCache()
                cleared = true
            }
        }

        Spacer(Modifier.height(TokensSpace.CardGap))

        // 关于
        SettingsGroup("关于") {
            SettingsRow("版本") {
                Text(
                    text = "v$versionName",
                    color = Palette.TextSoft,
                    fontSize = TokensType.Value,
                    fontFamily = NumericFont,
                )
            }
            HairlineDivider()
            ActionRow(
                label = updateStatus,
                valueColor = if (updateAttention) Palette.Amber else null,
                enabled = !updateBusy,
            ) { onCheckUpdate() }
            HairlineDivider()
            ActionRow("退出登录（清除 Key）", valueColor = Palette.Warn) { onSignOut() }
        }

        Spacer(Modifier.height(24.dp))
    }
}

/**
 * 一排色点：26dp 的色块放在 44dp 的点击区域里（水波纹裁成圆形）。
 * 选中态不在色块上盖符号，改成外面套一圈 2dp 的正文色细环——
 * 任何色块上都看得见，也不用担心「✓」跟底色撞色。
 */
@Composable
private fun AccentRow(selected: AccentChoice, onSelect: (AccentChoice) -> Unit) {
    val isDark = LocalTokensColors.current.isDark
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        AccentChoice.entries.forEach { choice ->
            val isOn = choice == selected
            Box(
                modifier = Modifier
                    .size(TokensSpace.MinTouch)
                    .clip(CircleShape)
                    .semantics {
                        contentDescription = choice.label
                        this.selected = isOn
                    }
                    .clickable(role = Role.Tab) { onSelect(choice) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(accentColor(choice, isDark))
                        .border(width = 1.dp, color = Palette.Hairline, shape = CircleShape)
                        .then(
                            if (isOn) Modifier.border(2.dp, Palette.Text, CircleShape) else Modifier
                        ),
                )
            }
        }
    }
}

/** 只露最后 4 位，其余全打码——截图、录屏里露出的位数越少越好。 */
internal fun maskKey(key: String): String {
    if (key.length <= 8) return "••••"
    return "••••" + key.takeLast(4)
}

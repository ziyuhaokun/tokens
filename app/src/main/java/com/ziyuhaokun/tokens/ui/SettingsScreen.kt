package com.ziyuhaokun.tokens.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import java.math.BigDecimal
import java.math.RoundingMode
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ziyuhaokun.tokens.R
import com.ziyuhaokun.tokens.data.AccentChoice
import com.ziyuhaokun.tokens.data.CNY_RATE_RANGE
import com.ziyuhaokun.tokens.data.CurrencyChoice
import com.ziyuhaokun.tokens.data.DEFAULT_CNY_PER_USD
import com.ziyuhaokun.tokens.data.ReceiptLanguage
import com.ziyuhaokun.tokens.data.ReceiptStyle
import com.ziyuhaokun.tokens.data.UnitStyle
import com.ziyuhaokun.tokens.widget.WidgetSize
import com.ziyuhaokun.tokens.data.FontScaleChoice
import com.ziyuhaokun.tokens.data.StoredSettings
import com.ziyuhaokun.tokens.data.ThemeMode
import kotlinx.coroutines.launch

/**
 * 设置独立成页：左边标签、右边控件，一屏能看全。
 * 所有选项点一下就生效（写 DataStore），不需要「保存」。
 */
@Composable
fun SettingsScreen(
    settings: StoredSettings?,
    versionName: String,
    onBack: () -> Unit,
    onThemeMode: (ThemeMode) -> Unit,
    /** 和 [onThemeMode] 同一个动作，额外带上点击的屏幕坐标。 */
    onThemeModeAt: (ThemeMode, Offset) -> Unit,
    onAccent: (AccentChoice) -> Unit,
    onFontScale: (FontScaleChoice) -> Unit,
    onMotion: (Boolean) -> Unit,
    onCurrency: (CurrencyChoice) -> Unit,
    onCnyPerUsd: (Double) -> Unit,
    onUnits: (UnitStyle) -> Unit,
    onReceiptStyle: (ReceiptStyle) -> Unit,
    onReceiptLanguage: (ReceiptLanguage) -> Unit,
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
                    onSelect = onThemeMode,
                    // 指尖位置：主题切换的圆形揭开从这个点开始。
                    onSelectAt = onThemeModeAt,
                )
            }
            HairlineDivider()
            SettingsRow("文字大小") {
                SegmentedRow(
                    options = FontScaleChoice.entries.map { it to it.label },
                    selected = settings?.fontScale ?: FontScaleChoice.STANDARD,
                    onSelect = onFontScale,
                )
            }
            HairlineDivider()
            SettingsRow("动态效果") {
                SegmentedRow(
                    options = listOf(true to "完整", false to "精简"),
                    selected = settings?.motion ?: true,
                    onSelect = onMotion,
                )
            }
        }

        Spacer(Modifier.height(TokensSpace.CardGap))

        // 强调色
        SettingsGroup("配色") {
            SettingsRow("强调色") {
                AccentRow(
                    selected = settings?.accent ?: AccentChoice.MONO,
                    onSelect = onAccent,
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
                    onSelect = onCurrency,
                )
            }
            if (currency == CurrencyChoice.CNY) {
                HairlineDivider()
                SettingsRow("汇率") {
                    RateField(
                        rate = settings?.cnyPerUsd ?: DEFAULT_CNY_PER_USD,
                        onCommit = onCnyPerUsd,
                    )
                }
            }
            HairlineDivider()
            SettingsRow("Token 单位") {
                SegmentedRow(
                    options = UnitStyle.entries.map { it to it.label },
                    selected = settings?.units ?: UnitStyle.EN,
                    onSelect = onUnits,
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
                        onClick = { if (style != receiptStyle) onReceiptStyle(style) },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            HairlineDivider()
            SettingsRow("语言") {
                SegmentedRow(
                    options = ReceiptLanguage.entries.map { it to it.label },
                    selected = settings?.receiptLanguage ?: ReceiptLanguage.MIXED,
                    onSelect = onReceiptLanguage,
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

@Composable
private fun WidgetSettingsGroup(
    canPin: Boolean,
    onPin: suspend (WidgetSize) -> Boolean,
) {
    val scope = rememberCoroutineScope()
    var requesting by remember { mutableStateOf<WidgetSize?>(null) }
    var lastRequested by rememberSaveable { mutableStateOf<WidgetSize?>(null) }
    var lastAccepted by rememberSaveable { mutableStateOf(false) }
    val manualPath = stringResource(R.string.widget_pin_manual)

    SettingsGroup("桌面小组件") {
        Text(
            text = stringResource(R.string.widget_preview_samples),
            color = Palette.Dim,
            fontSize = TokensType.Caption,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        WidgetSize.entries.forEachIndexed { index, size ->
            if (index > 0) HairlineDivider()
            WidgetPreviewRow(
                size = size,
                canPin = canPin,
                enabled = requesting == null,
            ) {
                requesting = size
                scope.launch {
                    try {
                        lastAccepted = onPin(size)
                        lastRequested = size
                    } finally {
                        requesting = null
                    }
                }
            }
            if (canPin && (requesting ?: lastRequested) == size) {
                val status = when {
                    requesting != null -> R.string.widget_pin_requesting
                    lastAccepted -> R.string.widget_pin_requested
                    else -> R.string.widget_pin_unavailable
                }
                val requester = remember { BringIntoViewRequester() }
                Column(
                    modifier = Modifier
                        .bringIntoViewRequester(requester)
                        .padding(bottom = 8.dp),
                ) {
                    Text(
                        text = stringResource(status) + "\n" + manualPath,
                        color = if (requesting == null && !lastAccepted) Palette.Warn else Palette.Dim,
                        fontSize = TokensType.Caption,
                        lineHeight = TokensType.Caption * 1.45f,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    if (requesting == null) WidgetPinPermissionHelp()
                }
                LaunchedEffect(status) { requester.bringIntoView() }
            }
        }
        if (!canPin || (lastRequested == null && requesting == null)) {
            Text(
                text = if (canPin) manualPath else stringResource(R.string.widget_pin_unavailable) + "\n" + manualPath,
                color = Palette.Dim,
                fontSize = TokensType.Caption,
                lineHeight = TokensType.Caption * 1.45f,
                modifier = Modifier.padding(top = if (canPin) 8.dp else 0.dp),
            )
            if (!canPin) WidgetPinPermissionHelp()
        }
    }
}

@Composable
private fun WidgetPreviewRow(size: WidgetSize, canPin: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    val dark = LocalTokensColors.current.isDark
    // 每个尺寸按真实宽高比（2×2 正方、4×2 宽矮、4×4 正方），不拉成同一个框。
    val (layout, previewWidth, previewHeight) = when (size) {
        WidgetSize.SMALL -> Triple(R.layout.widget_preview_small, 150, 150)
        WidgetSize.MEDIUM -> Triple(R.layout.widget_preview_medium, 320, 150)
        WidgetSize.LARGE -> Triple(R.layout.widget_preview_large, 320, 320)
    }
    val thumbHeight = 84.dp
    val aspect = previewWidth.toFloat() / previewHeight
    // 按原比例给框，且不超过容器宽度；用 Fit 保证四个边都不被裁。
    val thumbWidth = minOf(176.dp, thumbHeight * aspect)
    val image = remember(context, size, dark) {
        // 密度必须与位图像素一致：视图按 density 把 px 换成 dp，
        // 用 1.5 倍像素配 3 倍密度，内容只能分到一半宽度，数字就被切掉了。
        val scale = 2
        val config = Configuration(context.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            densityDpi = 160 * scale
            fontScale = 1f
        }
        val preview = LayoutInflater.from(context.createConfigurationContext(config)).inflate(layout, null)
        val width = previewWidth * scale
        val height = previewHeight * scale
        preview.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        preview.layout(0, 0, width, height)
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
            preview.draw(android.graphics.Canvas(bitmap))
        }.asImageBitmap()
    }
    val action = if (canPin) {
        Modifier.clickable(
            enabled = enabled,
            onClickLabel = stringResource(R.string.widget_preview_add),
            role = Role.Button,
            onClick = onClick,
        )
    } else Modifier

    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).then(action).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            bitmap = image,
            contentDescription = null,
            modifier = Modifier.size(width = thumbWidth, height = thumbHeight).clip(RoundedCornerShape(10.dp)),
            contentScale = ContentScale.Fit,
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(size.label, color = Palette.TextSoft, fontSize = TokensType.Body)
            if (canPin) {
                Text(stringResource(R.string.widget_preview_add), color = Palette.Dim, fontSize = TokensType.Caption)
            }
        }
    }
}

@Composable
private fun WidgetPinPermissionHelp() {
    if (!Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true)) return

    val context = LocalContext.current
    Text(
        text = stringResource(R.string.widget_pin_permission_help),
        color = Palette.Dim,
        fontSize = TokensType.Caption,
        lineHeight = TokensType.Caption * 1.45f,
        modifier = Modifier.padding(top = 8.dp),
    )
    ActionRow(stringResource(R.string.widget_pin_open_app_info)) {
        val appInfo = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        try {
            context.startActivity(appInfo)
        } catch (_: ActivityNotFoundException) {
            // 系统入口不可用时，保留上方的手动路径。
        }
    }
}

/** 对齐桌面端 SettingsSectionTitle：卡片上方正文色 SemiBold 标题。 */
@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Text(
            text = title,
            color = Palette.Text,
            fontSize = TokensType.Label,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 6.dp),
        )
        SoftCard(contentPadding = TokensSpace.CardPaddingCompact) { content() }
    }
}

/**
 * 左标签右控件。大字号时控件换成标签下方一行：
 * 「文字大小」那种四个选项的分段选择器在窄屏上放不进右侧。
 */
@Composable
private fun SettingsRow(label: String, content: @Composable () -> Unit) {
    val stacked = isLargeText()
    val rowModifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .padding(vertical = 8.dp)

    if (stacked) {
        Column(modifier = rowModifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SettingsRowLabel(label)
            content()
        }
    } else {
        Row(modifier = rowModifier, verticalAlignment = Alignment.CenterVertically) {
            SettingsRowLabel(label, Modifier.weight(1f))
            content()
        }
    }
}

@Composable
private fun SettingsRowLabel(label: String, modifier: Modifier = Modifier) {
    Text(text = label, color = Palette.TextSoft, fontSize = TokensType.Body, modifier = modifier)
}

@Composable
private fun ActionRow(label: String, valueColor: Color? = null, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text = label, color = valueColor ?: Palette.TextSoft, fontSize = TokensType.Body)
    }
}

/** 一行分段选择器（对齐桌面端 SettingsSegmented）：无外框，选中项点亮 10% 透明胶囊底。 */
@Composable
private fun <T> SegmentedRow(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    /** 需要知道「从哪儿点的」时传入（主题切换的圆形揭开用）。 */
    onSelectAt: ((T, Offset) -> Unit)? = null,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        options.forEach { (value, label) ->
            val isOn = value == selected
            var center by remember { mutableStateOf(Offset.Zero) }
            Box(
                modifier = Modifier
                    .heightIn(min = 38.dp)
                    .onGloballyPositioned { coords ->
                        val topLeft = coords.positionInWindow()
                        center = topLeft + Offset(coords.size.width / 2f, coords.size.height / 2f)
                    }
                    .semantics { this.selected = isOn }
                    .clickable(role = Role.Tab) {
                        if (isOn) return@clickable
                        if (onSelectAt != null) onSelectAt(value, center) else onSelect(value)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .heightIn(min = 28.dp)
                        .clip(CircleShape)
                        .background(if (isOn) Palette.Chip else Color.Transparent)
                        .padding(horizontal = 11.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = if (isOn) Palette.Text else Palette.Muted,
                        fontSize = TokensType.Caption,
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
 * 一排色点：26dp 的色块放在 44dp 的点击区域里（水波纹裁成圆形）。
 * 选中态不在色块上盖符号，改成外面套一圈 2dp 的正文色细环——
 * 任何色块上都看得见，也不用担心「✓」跟底色撞色。
 */
/**
 * 「1 USD = [7.10] CNY」。按完成或离开输入框时保存；
 * 超出 [CNY_RATE_RANGE]（例如手滑输成 71）时标红、不保存。
 */
@Composable
private fun RateField(rate: Double, onCommit: (Double) -> Unit) {
    val state = rememberTextFieldState(formatRate(rate))
    // 外部改了汇率（例如另一处保存）时同步到输入框；正在输入的同值不打断。
    LaunchedEffect(rate) {
        if (state.text.toString().toDoubleOrNull() != rate) state.setTextAndPlaceCursorAtEnd(formatRate(rate))
    }
    val text = state.text.toString()
    val parsed = text.toDoubleOrNull()
    val valid = parsed != null && parsed in CNY_RATE_RANGE
    val focus = LocalFocusManager.current
    fun commit() {
        if (valid && parsed != rate) onCommit(parsed!!)
    }
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(6.dp)
    val borderColor = when {
        !valid -> Palette.Warn
        focused -> Palette.Text.copy(alpha = 0.45f)
        else -> Color.Transparent
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("1 USD =", color = Palette.Dim, fontSize = TokensType.Label, fontFamily = NumericFont)
        Spacer(Modifier.width(8.dp))
        BasicTextField(
            state = state,
            // 只收数字和小数点，最多 7 个字符。
            inputTransformation = InputTransformation {
                if (length > 7 || !asCharSequence().all { it.isDigit() || it == '.' }) revertAllChanges()
            },
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = TextStyle(
                color = if (valid) Palette.Text else Palette.Warn,
                fontSize = TokensType.Value,
                fontFamily = NumericFont,
                textAlign = TextAlign.End,
            ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            onKeyboardAction = {
                commit()
                focus.clearFocus()
            },
            cursorBrush = SolidColor(Palette.Text),
            modifier = Modifier
                .width(84.dp)
                .heightIn(min = 38.dp)
                .clip(shape)
                .background(Palette.Field)
                .border(1.5.dp, borderColor, shape)
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .onFocusChanged {
                    focused = it.isFocused
                    if (!it.isFocused) commit()
                }
                .semantics { contentDescription = "人民币汇率，1 美元兑 $text 人民币" },
        )
        Spacer(Modifier.width(8.dp))
        Text("CNY", color = Palette.Dim, fontSize = TokensType.Label, fontFamily = NumericFont)
    }
}

/** 7.1 → "7.1"，7.1234 → "7.1234"：最多 4 位小数，去掉末尾的 0。 */
private fun formatRate(rate: Double): String =
    BigDecimal(rate).setScale(4, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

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

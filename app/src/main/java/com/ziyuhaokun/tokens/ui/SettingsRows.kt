package com.ziyuhaokun.tokens.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ziyuhaokun.tokens.data.CNY_RATE_RANGE
import java.math.BigDecimal
import java.math.RoundingMode

/** 对齐桌面端 SettingsSectionTitle：卡片上方正文色 SemiBold 标题。 */
@Composable
internal fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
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
internal fun SettingsRow(label: String, content: @Composable () -> Unit) {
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
internal fun SettingsRowLabel(label: String, modifier: Modifier = Modifier) {
    Text(text = label, color = Palette.TextSoft, fontSize = TokensType.Body, modifier = modifier)
}

@Composable
internal fun ActionRow(label: String, valueColor: Color? = null, enabled: Boolean = true, onClick: () -> Unit) {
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
internal fun <T> SegmentedRow(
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
                    .heightIn(min = 44.dp)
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
 * 「1 USD = [7.10] CNY」。按完成或离开输入框时保存；
 * 超出 [CNY_RATE_RANGE]（例如手滑输成 71）时标红、不保存。
 */
@Composable
internal fun RateField(rate: Double, onCommit: (Double) -> Unit) {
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
                .heightIn(min = 44.dp)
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

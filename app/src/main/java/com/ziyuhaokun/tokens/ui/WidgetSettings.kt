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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.ziyuhaokun.tokens.R
import com.ziyuhaokun.tokens.widget.WidgetSize
import kotlinx.coroutines.launch

@Composable
internal fun WidgetSettingsGroup(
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

package com.ziyuhaokun.tokens.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import kotlinx.coroutines.CancellationException

/**
 * 设置页浮层：左上角的返回按钮、系统返回键和返回手势都走同一条退出路径。
 *
 * 用 [PredictiveBackHandler] 而不是 BackHandler：手指从屏幕边缘往回拖时，
 * 页面会跟着手势右移、缩小，松手前就能看到「回到首页」的预览，不会一按就突然消失。
 */
@Composable
internal fun SettingsOverlay(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val motion = LocalMotionEnabled.current
    // 1 = 完全打开，0 = 完全退回。进场时从 0 长到 1，返回手势时跟着手指走。
    val reveal = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (motion) reveal.animateTo(1f, tween(durationMillis = 220, easing = FastOutSlowInEasing))
    }

    PredictiveBackHandler(enabled = true) { events ->
        try {
            events.collect { event -> reveal.snapTo((1f - event.progress).coerceIn(0f, 1f)) }
            if (motion) reveal.animateTo(0f, tween(durationMillis = 120)) else reveal.snapTo(0f)
            onDismiss()
        } catch (e: CancellationException) {
            // 手势取消：弹回完全打开。
            if (motion) reveal.animateTo(1f, tween(durationMillis = 180)) else reveal.snapTo(1f)
            throw e
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val back = 1f - reveal.value
                // 只位移四分之一屏：拖到底时首页已经露出来，又不会把设置页甩出屏幕。
                translationX = size.width * 0.25f * back
                alpha = 1f - 0.35f * back
                val shrink = 1f - 0.04f * back
                scaleX = shrink
                scaleY = shrink
            },
    ) {
        content()
    }
}

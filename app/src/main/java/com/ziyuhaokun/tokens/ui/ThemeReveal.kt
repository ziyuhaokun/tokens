package com.ziyuhaokun.tokens.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntSize
import kotlin.math.sqrt

/** 从触点算到屏幕最远角的距离：圆扩到这个半径就盖满整屏。 */
internal fun farthestCornerDistance(center: Offset, size: IntSize): Float {
    if (size == IntSize.Zero) return 0f
    val dx = maxOf(center.x, size.width - center.x)
    val dy = maxOf(center.y, size.height - center.y)
    return sqrt(dx * dx + dy * dy)
}

/** 圆形主题揭示的绘制状态。截图、圆心、尺寸和半径都在这里，界面只负责画。 */
@Stable
class ThemeReveal internal constructor(val captureLayer: GraphicsLayer) {
    var snapshot by mutableStateOf<ImageBitmap?>(null)
    var center by mutableStateOf(Offset.Zero)
    var size by mutableStateOf(IntSize.Zero)
    var topLeft by mutableStateOf(Offset.Zero)
    val radius = Animatable(0f)
}

@Composable
fun rememberThemeReveal(): ThemeReveal {
    val layer = rememberGraphicsLayer()
    return remember(layer) { ThemeReveal(layer) }
}

/**
 * 整屏录一层：切主题的瞬间取上一帧当「旧画面」，圆外继续显示它、圆内已经是新主题。
 * [recording] 只在设置页打开时为真，平时不额外占绘制开销。
 */
@Composable
fun ThemeRevealHost(
    reveal: ThemeReveal,
    recording: Boolean,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                reveal.size = coords.size
                reveal.topLeft = coords.positionInWindow()
            }
            .drawWithContent {
                if (recording && reveal.snapshot == null) {
                    reveal.captureLayer.record { this@drawWithContent.drawContent() }
                    drawLayer(reveal.captureLayer)
                } else {
                    drawContent()
                }
                reveal.snapshot?.let { old ->
                    val radius = reveal.radius.value
                    val dst = IntSize(size.width.toInt(), size.height.toInt())
                    if (radius > 0f) {
                        val hole = Path().apply {
                            addOval(Rect(center = reveal.center, radius = radius))
                        }
                        clipPath(hole, clipOp = ClipOp.Difference) {
                            drawImage(image = old, dstSize = dst)
                        }
                    } else {
                        drawImage(old, dstSize = dst)
                    }
                }
            },
    ) {
        content()
    }
}

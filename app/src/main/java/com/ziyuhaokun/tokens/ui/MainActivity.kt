package com.ziyuhaokun.tokens.ui

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.ziyuhaokun.tokens.AppContainer

/**
 * Activity 只负责生命周期与窗口：安全标志、系统栏、两个 ViewModel。
 * 界面树在 [AppRoot] 里，状态不再散在 Activity 中。
 */
class MainActivity : ComponentActivity() {

    private val container by lazy { AppContainer.get(applicationContext) }
    private val viewModel: DashboardViewModel by viewModels {
        DashboardViewModel.factory(container.repository, container.widgetSync)
    }
    private val heatmap: HeatmapViewModel by viewModels {
        HeatmapViewModel.factory(container.repository)
    }
    private val versionName: String by lazy {
        runCatching { packageManager.getPackageInfo(packageName, 0).versionName }
            .getOrNull() ?: "—"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 冷启动/转屏重建的第一帧可能就有 key 输入框：先无条件保护，
        // 等设置流确认已配置后再由 AppRoot 清掉。
        setSecureWindow(true)
        setContent {
            AppRoot(
                container = container,
                dashboard = viewModel,
                heatmap = heatmap,
                versionName = versionName,
                onSecureWindow = ::setSecureWindow,
                onSystemBars = ::applySystemBars,
            )
        }
    }

    override fun onResume() {
        super.onResume()
        // 冷启动时 ViewModel 已经在拉了，这里只在数据老于 1 分钟时补拉，避免重复请求。
        viewModel.onResume()
        // 热力页停留时回前台：只在它当前可见时才补拉。
        heatmap.onResume()
    }

    /**
     * 只有「屏幕上确实有凭据」时才加 FLAG_SECURE。常驻会让用户连自己的用量截图都截不了，
     * 所以按需开关：引导页挂着时开，进主界面就关。
     */
    private fun setSecureWindow(secure: Boolean) {
        if (secure) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private fun applySystemBars(dark: Boolean) {
        enableEdgeToEdge(
            statusBarStyle = if (dark) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
            },
            navigationBarStyle = if (dark) {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
            },
        )
    }
}

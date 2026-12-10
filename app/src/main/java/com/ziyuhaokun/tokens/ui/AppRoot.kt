package com.ziyuhaokun.tokens.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ziyuhaokun.tokens.AppContainer
import com.ziyuhaokun.tokens.data.AccentChoice
import com.ziyuhaokun.tokens.data.FontScaleChoice
import com.ziyuhaokun.tokens.data.NumberFormats
import com.ziyuhaokun.tokens.data.ReceiptBuilder
import com.ziyuhaokun.tokens.data.ReceiptData
import com.ziyuhaokun.tokens.data.ReceiptLanguage
import com.ziyuhaokun.tokens.data.ReceiptStyle
import com.ziyuhaokun.tokens.data.StoredSettings
import com.ziyuhaokun.tokens.data.ThemeMode
import com.ziyuhaokun.tokens.data.UpdateState
import com.ziyuhaokun.tokens.data.Usage
import kotlinx.coroutines.launch

/**
 * 整个界面树的根：主题、窗口安全、两个页面、设置 / 小票 / 更新三个浮层。
 *
 * 它不持有 Activity，只通过 [onSecureWindow] 与 [onSystemBars] 改窗口。
 * 这样 MainActivity 只剩生命周期与窗口职责，状态不再散在 Activity 里。
 */
@Composable
fun AppRoot(
    container: AppContainer,
    dashboard: DashboardViewModel,
    heatmap: HeatmapViewModel,
    versionName: String,
    onSecureWindow: (Boolean) -> Unit,
    onSystemBars: (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()

    // 提到最外层：录制层要知道设置页是否打开，小票 / 浮层也都从这里读。
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val stored by container.repository.settings.collectAsStateWithLifecycle(initialValue = null)
    // 主题切换自己留一份即时值：点下去立刻换配色，不等 DataStore 往返。
    var themeOverride by remember { mutableStateOf<ThemeMode?>(null) }
    // 冷启动第一帧还没有设置流的值：用上次存下的同步镜像，强制深 / 浅色的用户不会先闪一帧系统主题。
    val bootTheme = remember { container.settings.bootThemeMode() }
    val themeMode = themeOverride ?: stored?.themeMode ?: bootTheme
    val dark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    // 系统栏图标必须跟着 App 自己的深浅色走，不能跟系统主题走。
    LaunchedEffect(dark) { onSystemBars(dark) }
    // 设置流写回来之后才丢掉即时值，避免新旧主题闪一帧。
    LaunchedEffect(stored?.themeMode) {
        if (themeOverride != null && stored?.themeMode == themeOverride) themeOverride = null
    }

    // 货币 / token 单位：整个界面通过 LocalNumberFormats 读取。
    val numberFormats = stored?.numberFormats ?: NumberFormats.DEFAULT

    val reveal = rememberThemeReveal()

    /**
     * 主题切换的圆形揭开：先把当前画面录进一层，换主题后让旧画面从圆外保留、
     * 新主题从触点向外长出。半径只在绘制阶段读，不会重组。
     */
    fun switchTheme(mode: ThemeMode, at: Offset?) {
        // 动画没放完之前不接第二次点击，免得互相打断。
        if (reveal.snapshot != null) return
        val motion = stored?.motion ?: true
        if (!motion) {
            scope.launch { container.settings.saveThemeMode(mode) }
            return
        }
        scope.launch {
            // 顺序很关键：先把旧画面盖上去（和屏幕上此刻完全一样，看不出变化），
            // 再换配色——否则「换主题」的那一帧会直接露出新配色，就是那下闪屏。
            val shot = if (reveal.size != IntSize.Zero) {
                runCatching { reveal.captureLayer.toImageBitmap() }.getOrNull()
            } else {
                null
            }
            if (shot != null) {
                reveal.center = (at ?: Offset(reveal.size.width / 2f, reveal.size.height / 2f)) - reveal.topLeft
                reveal.radius.snapTo(0f)
                reveal.snapshot = shot
                // 等这一帧画完（盖住旧画面）再动主题。
                withFrameNanos { }
            }
            themeOverride = mode
            container.settings.saveThemeMode(mode)
            if (shot != null) {
                reveal.radius.animateTo(
                    targetValue = farthestCornerDistance(reveal.center, reveal.size),
                    animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing),
                )
                reveal.snapshot = null
            }
        }
    }

    CompositionLocalProvider(LocalNumberFormats provides numberFormats) {
        // 只在设置页打开时录制（那时才可能切主题），平时不额外占绘制开销。
        ThemeRevealHost(reveal = reveal, recording = showSettings) {
            TokensTheme(
                themeMode = themeMode,
                accent = stored?.accent ?: AccentChoice.MONO,
                fontScale = stored?.fontScale ?: FontScaleChoice.STANDARD,
                motion = stored?.motion ?: true,
            ) {
                AppShell(
                    container = container,
                    dashboard = dashboard,
                    heatmap = heatmap,
                    stored = stored,
                    versionName = versionName,
                    showSettings = showSettings,
                    onShowSettings = { showSettings = true },
                    onCloseSettings = {
                        showSettings = false
                        dashboard.clearSaveError()
                    },
                    onSwitchTheme = ::switchTheme,
                    onSecureWindow = onSecureWindow,
                )
            }
        }
    }
}

/**
 * 页面与浮层的装配。设置页盖在首页上面：下层页面保持在场，返回手势才有可预览的目标。
 */
@Composable
private fun AppShell(
    container: AppContainer,
    dashboard: DashboardViewModel,
    heatmap: HeatmapViewModel,
    stored: StoredSettings?,
    versionName: String,
    showSettings: Boolean,
    onShowSettings: () -> Unit,
    onCloseSettings: () -> Unit,
    onSwitchTheme: (ThemeMode, Offset?) -> Unit,
    onSecureWindow: (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val state by dashboard.state.collectAsStateWithLifecycle()
    val heatmapState by heatmap.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(AppTab.OVERVIEW) }
    val motion = stored?.motion ?: true

    // 正在展示的小票；null = 没打开。按下那一刻的数据定格，之后刷新不改它。
    // 存成可保存状态：转屏后小票还在，不要求用户重新点一次。
    var receipt by rememberSaveable { mutableStateOf<ReceiptData?>(null) }
    fun printReceipt() {
        // 设置页预览时可能还没拉到数据：用空数据也能看样式，金额全是 0。
        val usage = state.usage ?: Usage.EMPTY
        receipt = ReceiptBuilder.build(usage, state.range, state.fetchedAt, state.stale)
    }

    // 自动更新：状态放在应用级的 UpdateManager 里，转屏不会丢下载进度。
    val updater = container.updater
    val updateState by updater.state.collectAsStateWithLifecycle()
    val updateDialogOpen by updater.dialogOpen.collectAsStateWithLifecycle()
    val updateNotice by updater.notice.collectAsStateWithLifecycle()
    // 配置好之后才查（引导页上不弹窗）；距上次检查不到 6 小时会自己跳过。
    LaunchedEffect(state.ready, state.configured) {
        if (state.ready && state.configured) updater.autoCheck()
    }

    fun refreshEverything() {
        dashboard.refresh()
        heatmap.refresh()
        scope.launch { container.widgetSync.onCredentialsChanged(configured = true) }
    }

    // 引导页上有 API Key 输入框，这段时间禁止截屏/录屏/最近任务预览。
    LaunchedEffect(state.ready, state.configured) {
        onSecureWindow(!state.ready || !state.configured)
    }

    // 设置页不是独立 Activity：系统返回键要自己接住，否则会直接退出 App。
    Box(Modifier.fillMaxSize()) {
        when {
            !state.ready -> Box(Modifier.fillMaxSize().background(Palette.Bg))

            // 先验证再保存：只有验证通过 configured 才会变 true，失败原因留在引导页上。
            !state.configured -> SetupScreen(
                saving = state.saving,
                error = state.saveError,
                login = state.login,
                onLogin = dashboard::startBrowserLogin,
                onCancelLogin = dashboard::cancelBrowserLogin,
                onSave = dashboard::saveCredentials,
            )

            else -> {
                // 整年数据第一次切过去才拉；之后 10 分钟内复用。
                LaunchedEffect(tab) {
                    if (tab == AppTab.YEAR) heatmap.onShown() else heatmap.onHidden()
                }
                // 用 Crossfade 传进来的那一页（shown），而不是外层的 tab：
                // 否则淡出的那一层也会画成新页面，淡入淡出等于没做。
                val content: @Composable (AppTab) -> Unit = { shown ->
                    when (shown) {
                        AppTab.OVERVIEW -> DashboardScreen(
                            state = state,
                            tab = tab,
                            onTab = { tab = it },
                            onRange = dashboard::selectRange,
                            onRefresh = dashboard::refresh,
                            onSettings = onShowSettings,
                            onPrint = ::printReceipt,
                        )

                        AppTab.YEAR -> HeatmapScreen(
                            state = heatmapState,
                            tab = tab,
                            onTab = { tab = it },
                            onMetric = heatmap::selectMetric,
                            onSettings = onShowSettings,
                            onRefresh = heatmap::refresh,
                        )
                    }
                }
                Box(Modifier.fillMaxSize()) {
                    // 动态效果开关：关掉就硬切，不做淡入。
                    if (motion) {
                        Crossfade(targetState = tab, label = "tab") { content(it) }
                    } else {
                        content(tab)
                    }
                    if (showSettings) {
                        SettingsOverlay(onDismiss = onCloseSettings) {
                            SettingsScreen(
                                settings = stored,
                                versionName = versionName,
                                onBack = onCloseSettings,
                                onThemeMode = { mode -> onSwitchTheme(mode, null) },
                                onThemeModeAt = { mode, at -> onSwitchTheme(mode, at) },
                                onAccent = { scope.launch { container.settings.saveAccent(it) } },
                                onFontScale = { scope.launch { container.settings.saveFontScale(it) } },
                                onMotion = { scope.launch { container.settings.saveMotion(it) } },
                                onCurrency = { scope.launch { container.settings.saveCurrency(it) } },
                                onCnyPerUsd = { scope.launch { container.settings.saveCnyPerUsd(it) } },
                                onUnits = { scope.launch { container.settings.saveUnits(it) } },
                                onReceiptStyle = { scope.launch { container.settings.saveReceiptStyle(it) } },
                                onReceiptLanguage = { scope.launch { container.settings.saveReceiptLanguage(it) } },
                                onPreviewReceipt = ::printReceipt,
                                canPinWidget = remember { container.widgetSync.canPin() },
                                onPinWidget = container.widgetSync::pin,
                                onSignOut = {
                                    dashboard.signOut()
                                    onCloseSettings()
                                },
                                onClearCache = {
                                    scope.launch {
                                        container.repository.clearCache()
                                        refreshEverything()
                                    }
                                },
                                updateStatus = updateStatusLabel(updateState),
                                updateAttention = updateNeedsAttention(updateState),
                                updateBusy = updateState is UpdateState.Checking,
                                onCheckUpdate = {
                                    val s = updateState
                                    // 已经有新版本 / 在下载 / 已下载 / 下载失败：直接打开弹窗；其余情况重新检查。
                                    if (s is UpdateState.Available || s is UpdateState.Downloading ||
                                        s is UpdateState.Ready || (s is UpdateState.Failed && s.info != null)
                                    ) {
                                        updater.showDialog()
                                    } else {
                                        updater.checkNow()
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
        if (state.ready && state.configured && updateDialogOpen) {
            UpdateDialog(
                state = updateState,
                currentVersion = updater.currentVersion,
                notice = updateNotice,
                onUpdate = updater::startDownload,
                onInstall = { updater.install() },
                onCancelDownload = updater::cancelDownload,
                onLater = updater::dismiss,
                onSkip = updater::skipThisVersion,
            )
        }
        // 盖在页面上面；它自己的 BackHandler 后注册，返回键先关小票。
        receipt?.let { shown ->
            ReceiptSheet(
                data = shown,
                formats = stored?.numberFormats ?: NumberFormats.DEFAULT,
                style = stored?.receiptStyle ?: ReceiptStyle.CLASSIC,
                language = stored?.receiptLanguage ?: ReceiptLanguage.MIXED,
                onDismiss = { receipt = null },
            )
        }
    }
}

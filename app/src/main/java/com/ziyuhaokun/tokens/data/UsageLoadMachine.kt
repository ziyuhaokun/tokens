package com.ziyuhaokun.tokens.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/**
 * 加载生命周期发出去的事件。两个 ViewModel 各自 reduce 成自己的界面字段，
 * 不共享任何状态结构。
 */
sealed interface LoadEvent {
    /** 同一身份的设置又发了一次（主题、字号等）：只刷新界面镜像，不重新请求。 */
    data class SettingsUpdated(val settings: StoredSettings) : LoadEvent

    /** 第一次拿到设置，或换了账号 / 服务器。[first] 用于首页决定初始范围。 */
    data class IdentityChanged(val settings: StoredSettings, val first: Boolean) : LoadEvent

    /** 未配置或地址失效：清空数据，取消在途。 */
    data class Clearing(val settings: StoredSettings) : LoadEvent

    /** 缓存先上屏。[usage] 可能为 null（没有可用缓存）。 */
    data class Cache(val usage: Usage?, val fetchedAt: Long?, val window: TimeWindow) : LoadEvent

    data class Loading(val window: TimeWindow) : LoadEvent

    data class Result(
        val usage: Usage?,
        val fetchedAt: Long?,
        val error: String?,
        val stale: Boolean,
        val window: TimeWindow,
    ) : LoadEvent
}

/**
 * 六步加载生命周期只写一份：
 *
 * 设置流变化 → 身份判定与取消在途 → 先摆缓存 → 拉网络 → 只有成功才记新鲜期 → 算 stale。
 *
 * 依赖全部注入 lambda（照 [UsageFetchCoordinator] 的既有范式），不直接吃 UsageRepository，
 * 所以能在 JVM 上用 runBlocking + 注入 clock / scope 测试。
 *
 * 界面差异用四个小开关表达，不进机器：
 * - [staleOf]：stale 口径（首页与热力图对「失败但屏上还有旧数据」的定义不同）；
 * - [hasData]：屏幕上是否已有数据；
 * - [cacheFirst]：是否先用缓存覆盖（首页总是，热力图只在空屏时）；
 * - [loadOnIdentityChange]：身份变化后是否立刻加载（热力图等可见）。
 *
 * 身份变化与未配置都会先取消在途、清零新鲜期；[load] 还给每次加载发一个代数 token，
 * 过期结果一律丢弃——所以即使某个视图在切换身份时不立刻重拉，旧账号的结果也上不了屏。
 */
class UsageLoadMachine(
    private val settings: Flow<StoredSettings>,
    private val cached: suspend (StoredSettings, TimeWindow) -> Snapshot?,
    private val load: suspend (StoredSettings, TimeWindow) -> Snapshot,
    private val freshness: FreshnessPolicy,
    private val now: () -> Long,
    private val scope: CoroutineScope,
    private val onEvent: suspend (LoadEvent) -> Unit,
    private val staleOf: (Snapshot, hasData: Boolean) -> Boolean,
    private val hasData: () -> Boolean = { false },
    private val cacheFirst: (hasData: Boolean) -> Boolean = { true },
    private val loadOnIdentityChange: () -> Boolean = { true },
) {
    private var current: StoredSettings? = null
    private var inflight: Job? = null
    private var lastSuccessAt = 0L

    /** 每次加载 / 取消 / 身份变化都 +1；旧 token 的结果不再发事件。 */
    private var generation = 0

    fun start() {
        scope.launch {
            settings.collect { stored ->
                val previous = current
                current = stored
                if (!stored.configured) {
                    invalidateInflight()
                    onEvent(LoadEvent.Clearing(stored))
                    return@collect
                }
                if (previous == null || previous.cacheScope != stored.cacheScope) {
                    // 身份变化先无条件取消旧账号的在途请求、清零新鲜期，
                    // 再决定这一侧要不要立刻发起新加载。
                    invalidateInflight()
                    onEvent(LoadEvent.IdentityChanged(stored, first = previous == null))
                    if (loadOnIdentityChange()) load()
                } else {
                    onEvent(LoadEvent.SettingsUpdated(stored))
                }
            }
        }
    }

    /** 取消在途并重新加载。[showCache] 为 true 时先摆缓存。 */
    fun load(showCache: Boolean = true) {
        val stored = current ?: return
        if (!stored.configured) return
        inflight?.cancel()
        val token = ++generation
        inflight = scope.launch {
            // 缓存读取、网络请求、聚合共用同一个窗口，跨零点也不会错位。
            val window = TimeWindow.now()
            if (showCache && cacheFirst(hasData())) {
                val hit = cached(stored, window)
                if (token != generation) return@launch
                onEvent(LoadEvent.Cache(hit?.usage, hit?.fetchedAt, window))
            }
            if (token != generation) return@launch
            onEvent(LoadEvent.Loading(window))
            val snapshot = load(stored, window)
            // 被新加载 / 身份变化顶掉的请求，结果一律不上屏。
            if (token != generation) return@launch
            // 只有成功才记新鲜期。失败也计时的话，回前台会白白跳过重试窗口。
            if (snapshot.error == null) lastSuccessAt = now()
            onEvent(
                LoadEvent.Result(
                    usage = snapshot.usage,
                    fetchedAt = snapshot.fetchedAt,
                    error = snapshot.error,
                    stale = staleOf(snapshot, hasData()),
                    window = window,
                ),
            )
        }
    }

    /** 强制刷新：不摆缓存，直接拉网络。 */
    fun refresh() = load(showCache = false)

    /** 只由「上次成功」计时。 */
    fun isFresh(): Boolean = freshness.isFresh(now(), lastSuccessAt)

    fun isLoading(): Boolean = inflight?.isActive == true

    fun cancel() = invalidateInflight()

    /** 取消在途、作废旧代数、清零新鲜期：之后任何旧结果都不许上屏。 */
    private fun invalidateInflight() {
        inflight?.cancel()
        inflight = null
        generation++
        lastSuccessAt = 0L
    }
}

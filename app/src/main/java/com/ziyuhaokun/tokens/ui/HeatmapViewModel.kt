package com.ziyuhaokun.tokens.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ziyuhaokun.tokens.data.FreshnessPolicy
import com.ziyuhaokun.tokens.data.LoadEvent
import com.ziyuhaokun.tokens.data.TimeWindow
import com.ziyuhaokun.tokens.data.Usage
import com.ziyuhaokun.tokens.data.UsageLoadMachine
import com.ziyuhaokun.tokens.data.UsageRepository
import com.ziyuhaokun.tokens.data.YearAgg
import com.ziyuhaokun.tokens.data.YearData
import com.ziyuhaokun.tokens.data.YearMetric
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

@Immutable
data class HeatmapState(
    val accountHandle: String? = null,
    val data: YearData? = null,
    val metric: YearMetric = YearMetric.COST,
    val fetchedAt: Long? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val stale: Boolean = false,
)

/**
 * 整年数据只在切到「热力」时才拉，并且有缓存就先用缓存：
 * 一次 365 天的响应约 1.5MB，不该拦着首屏。
 *
 * 跟着设置流走：换 key / 换服务器 / 退出登录时清空并按新身份重拉，
 * 不能只在第一次读一下 settings 就一直用下去。
 */
class HeatmapViewModel(
    private val repository: UsageRepository,
    private val now: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {

    private val _state = MutableStateFlow(HeatmapState())
    val state: StateFlow<HeatmapState> = _state.asStateFlow()

    private var visible = false

    private val machine = UsageLoadMachine(
        settings = repository.settings,
        cached = { stored, window -> repository.cachedYear(stored, window) },
        load = { stored, window -> repository.loadYear(stored, window) },
        freshness = FRESHNESS,
        now = now,
        scope = viewModelScope,
        onEvent = ::reduce,
        // 保持 Heatmap 原来的口径：缓存回退，或失败时屏上还留着旧数据，都算 stale。
        staleOf = { snapshot, hasData -> snapshot.fromCache || (snapshot.error != null && hasData) },
        hasData = { _state.value.data != null },
        // 热力图不在空屏时用缓存覆盖：屏幕上已经有更新的结果。
        cacheFirst = { hasData -> !hasData },
        // 不可见就不拉：整年响应约 1.5MB，不该拦着首屏。
        loadOnIdentityChange = { visible },
    )

    init {
        machine.start()
    }

    private suspend fun reduce(event: LoadEvent) {
        when (event) {
            is LoadEvent.SettingsUpdated -> Unit

            // 身份变了（含第一次拿到设置）：丢掉旧账号的数据。
            is LoadEvent.IdentityChanged -> _state.value = HeatmapState(metric = _state.value.metric)
            is LoadEvent.Clearing -> _state.value = HeatmapState(metric = _state.value.metric)

            is LoadEvent.Cache -> {
                val usage = event.usage ?: return
                val data = build(usage, event.window)
                _state.update {
                    it.copy(
                        accountHandle = usage.accountHandle ?: it.accountHandle,
                        data = data ?: it.data,
                        fetchedAt = event.fetchedAt,
                        stale = true,
                    )
                }
            }

            is LoadEvent.Loading -> _state.update { it.copy(loading = true, error = null) }

            is LoadEvent.Result -> {
                val data = event.usage?.let { build(it, event.window) }
                _state.update {
                    it.copy(
                        accountHandle = event.usage?.accountHandle ?: it.accountHandle,
                        data = data ?: it.data,
                        fetchedAt = event.fetchedAt ?: it.fetchedAt,
                        loading = false,
                        error = event.error,
                        stale = event.stale,
                    )
                }
            }
        }
    }

    fun onShown() {
        visible = true
        val current = _state.value
        val fresh = current.data != null && machine.isFresh()
        if (fresh && !current.stale) return
        if (machine.isLoading()) return
        machine.load()
    }

    fun onHidden() {
        visible = false
    }

    /** 回前台：只在热力页可见时补拉；新鲜度仍按 10 分钟算，刚拉过就不重复请求。 */
    fun onResume() {
        if (!visible) return
        onShown()
    }

    fun refresh() = machine.load()

    fun selectMetric(metric: YearMetric) {
        if (metric != _state.value.metric) _state.update { it.copy(metric = metric) }
    }

    /** 365 天聚合放到后台线程，别在主线程上折腾 1.5MB 的数据。 */
    private suspend fun build(usage: Usage?, window: TimeWindow): YearData? =
        usage?.let {
            withContext(Dispatchers.Default) { YearAgg.build(it, window.date, window.zone) }
        }

    companion object {
        /** 整年数据很重：10 分钟内不重复拉。 */
        private val FRESHNESS = FreshnessPolicy(10 * 60 * 1000L)

        fun factory(repository: UsageRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T =
                HeatmapViewModel(repository) as T
        }
    }
}

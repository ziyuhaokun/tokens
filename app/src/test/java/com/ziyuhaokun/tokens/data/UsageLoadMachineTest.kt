package com.ziyuhaokun.tokens.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger

/**
 * C3 的加载生命周期：缓存先上、成功才记新鲜期、身份变化取消在途、stale 口径。
 *
 * 机器只吃注入的 lambda，测试用 Unconfined scope + StateFlow 就能确定性地看事件顺序。
 */
class UsageLoadMachineTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val date: LocalDate = LocalDate.of(2026, 11, 20)

    private val dashboardStale: (Snapshot, Boolean) -> Boolean =
        { snapshot, _ -> snapshot.fromCache && snapshot.usage != null }

    private val heatmapStale: (Snapshot, Boolean) -> Boolean =
        { snapshot, hasData -> snapshot.fromCache || (snapshot.error != null && hasData) }

    @Test
    fun `cache is emitted before loading and the network result`() {
        val events = mutableListOf<LoadEvent>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val machine = machine(
                flow = MutableStateFlow(settings()),
                scope = scope,
                events = events,
                cached = { _, _ -> Snapshot(usage("cache"), 111L, null, true) },
                load = { _, _ -> Snapshot(usage("net"), 222L, null, false) },
            )

            machine.start()

            assertEquals(
                listOf("IdentityChanged", "Cache", "Loading", "Result"),
                events.map { it::class.simpleName },
            )
            assertEquals("cache", (events[1] as LoadEvent.Cache).usage?.accountHandle)
            assertEquals(111L, (events[1] as LoadEvent.Cache).fetchedAt)
            assertEquals("net", (events.last() as LoadEvent.Result).usage?.accountHandle)
            assertEquals(222L, (events.last() as LoadEvent.Result).fetchedAt)
            assertFalse((events.last() as LoadEvent.Result).stale)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `only a successful load records freshness`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        var now = 100_000L
        try {
            val failing = machine(
                flow = MutableStateFlow(settings()),
                scope = scope,
                events = mutableListOf(),
                load = { _, _ -> Snapshot(null, null, "down", false) },
                now = { now },
            )
            failing.start()
            assertFalse("失败不能成为新的 last success", failing.isFresh())

            now = 200_000L
            val succeeding = machine(
                flow = MutableStateFlow(settings()),
                scope = scope,
                events = mutableListOf(),
                load = { _, _ -> Snapshot(usage(), 1L, null, false) },
                now = { now },
            )
            succeeding.start()
            assertTrue(succeeding.isFresh())

            now += 60_000L
            assertFalse("跨过 60 秒窗口就要重新拉", succeeding.isFresh())
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `identity change cancels the in-flight load and a late result never wins`() {
        val gateA = CompletableDeferred<Snapshot>()
        val events = mutableListOf<LoadEvent>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val flow = MutableStateFlow(settings(key = "A"))
            val machine = machine(
                flow = flow,
                scope = scope,
                events = events,
                load = { stored, _ ->
                    if (stored.apiKey == "A") gateA.await() else Snapshot(usage("B"), 2L, null, false)
                },
            )
            machine.start()

            flow.value = settings(key = "B")
            gateA.complete(Snapshot(usage("A"), 1L, null, false))

            val results = events.filterIsInstance<LoadEvent.Result>()
            assertEquals("只有新身份的结果允许上屏", 1, results.size)
            assertEquals("B", results.single().usage?.accountHandle)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `identity change still cancels in-flight when the new identity loads later`() {
        // 热力图隐藏时换身份：这一侧不会立刻 load，但旧账号的在途请求也必须被取消。
        val gateA = CompletableDeferred<Snapshot>()
        val events = mutableListOf<LoadEvent>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        var shouldLoad = true
        try {
            val flow = MutableStateFlow(settings(key = "A"))
            val machine = machine(
                flow = flow,
                scope = scope,
                events = events,
                load = { stored, _ ->
                    if (stored.apiKey == "A") gateA.await() else Snapshot(usage("B"), 2L, null, false)
                },
                loadOnIdentityChange = { shouldLoad },
            )
            machine.start()

            shouldLoad = false
            flow.value = settings(key = "B")
            gateA.complete(Snapshot(usage("A"), 1L, null, false))

            assertTrue(
                "旧身份的晚到结果不许上屏",
                events.none { it is LoadEvent.Result && it.usage?.accountHandle == "A" },
            )
            assertFalse("身份变化必须清零新鲜期", machine.isFresh())

            // 可见后补拉：拿到的必须是新身份的数据。
            machine.load()
            val results = events.filterIsInstance<LoadEvent.Result>()
            assertEquals(1, results.size)
            assertEquals("B", results.single().usage?.accountHandle)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `dashboard stale requires a cached fallback`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val fromCache = run(
                scope,
                cached = { _, _ -> Snapshot(usage("cache"), 111L, null, true) },
                load = { _, _ -> Snapshot(usage("cache"), 111L, "down", true) },
            ).filterIsInstance<LoadEvent.Result>().single()
            assertTrue(fromCache.stale)

            val freshNetwork = run(
                scope,
                load = { _, _ -> Snapshot(usage("net"), 222L, null, false) },
            ).filterIsInstance<LoadEvent.Result>().single()
            assertFalse(freshNetwork.stale)

            // Dashboard 旧口径：失败但缓存读不回来时，即使屏上还有旧数据也不标 stale。
            val failedWithData = run(
                scope,
                load = { _, _ -> Snapshot(null, null, "down", false) },
                hasData = { true },
            ).filterIsInstance<LoadEvent.Result>().single()
            assertFalse(failedWithData.stale)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `heatmap stale also covers a failure while old data stays on screen`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val failedWithData = run(
                scope,
                load = { _, _ -> Snapshot(null, null, "down", false) },
                hasData = { true },
                staleOf = heatmapStale,
            ).filterIsInstance<LoadEvent.Result>().single()
            assertTrue(failedWithData.stale)

            val failedEmpty = run(
                scope,
                load = { _, _ -> Snapshot(null, null, "down", false) },
                hasData = { false },
                staleOf = heatmapStale,
            ).filterIsInstance<LoadEvent.Result>().single()
            assertFalse(failedEmpty.stale)

            val freshNetwork = run(
                scope,
                load = { _, _ -> Snapshot(usage("net"), 222L, null, false) },
                staleOf = heatmapStale,
            ).filterIsInstance<LoadEvent.Result>().single()
            assertFalse(freshNetwork.stale)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `same identity settings emission does not reload`() {
        val loads = AtomicInteger()
        val events = mutableListOf<LoadEvent>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val flow = MutableStateFlow(settings())
            val machine = machine(
                flow = flow,
                scope = scope,
                events = events,
                load = { _, _ -> loads.incrementAndGet(); Snapshot(usage(), 1L, null, false) },
            )
            machine.start()

            // 只改外观：身份（key + 地址）没变，不该发请求。
            flow.value = settings().copy(themeMode = ThemeMode.DARK)

            assertEquals(1, loads.get())
            assertTrue(events.last() is LoadEvent.SettingsUpdated)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `unconfigured settings clear and never load`() {
        val loads = AtomicInteger()
        val events = mutableListOf<LoadEvent>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val flow = MutableStateFlow(settings(key = null))
            val machine = machine(
                flow = flow,
                scope = scope,
                events = events,
                load = { _, _ -> loads.incrementAndGet(); Snapshot(usage(), 1L, null, false) },
            )
            machine.start()

            assertTrue(events.single() is LoadEvent.Clearing)
            assertEquals(0, loads.get())
            assertFalse(machine.isFresh())
        } finally {
            scope.cancel()
        }
    }

    /** 跑一台机器，返回它发出的事件。 */
    private fun run(
        scope: CoroutineScope,
        cached: suspend (StoredSettings, TimeWindow) -> Snapshot? = { _, _ -> null },
        load: suspend (StoredSettings, TimeWindow) -> Snapshot,
        hasData: () -> Boolean = { false },
        staleOf: (Snapshot, Boolean) -> Boolean = dashboardStale,
    ): List<LoadEvent> {
        val events = mutableListOf<LoadEvent>()
        val machine = machine(
            flow = MutableStateFlow(settings()),
            scope = scope,
            events = events,
            cached = cached,
            load = load,
            hasData = hasData,
            staleOf = staleOf,
        )
        machine.start()
        return events
    }

    private fun machine(
        flow: MutableStateFlow<StoredSettings>,
        scope: CoroutineScope,
        events: MutableList<LoadEvent>,
        cached: suspend (StoredSettings, TimeWindow) -> Snapshot? = { _, _ -> null },
        load: suspend (StoredSettings, TimeWindow) -> Snapshot = { _, _ -> Snapshot(usage(), 222L, null, false) },
        now: () -> Long = { 1_000L },
        hasData: () -> Boolean = { false },
        staleOf: (Snapshot, Boolean) -> Boolean = dashboardStale,
        cacheFirst: (Boolean) -> Boolean = { true },
        loadOnIdentityChange: () -> Boolean = { true },
    ) = UsageLoadMachine(
        settings = flow,
        cached = cached,
        load = load,
        freshness = FreshnessPolicy(60_000L),
        now = now,
        scope = scope,
        onEvent = { events += it },
        staleOf = staleOf,
        hasData = hasData,
        cacheFirst = cacheFirst,
        loadOnIdentityChange = loadOnIdentityChange,
    )

    private fun settings(
        key: String? = "vbu_a",
        baseUrl: String = "https://vibefriends.com",
        range: Range = Range.D7,
    ) = StoredSettings(apiKey = key, baseUrl = baseUrl, range = range)

    private fun usage(handle: String = "me") = Usage(
        accountHandle = handle,
        buckets = emptyList(),
        sessions = emptyList(),
        hasAnyData = false,
        names = UsageNames(),
        rawJson = "",
    )
}

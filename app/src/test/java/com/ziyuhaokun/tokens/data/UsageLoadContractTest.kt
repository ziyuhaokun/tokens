package com.ziyuhaokun.tokens.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicInteger

/**
 * C3 的加载契约：两个 ViewModel 将来共用的状态机，必须从数据层拿到同样的判断依据。
 *
 * 这里钉的是「缓存能不能先摆」「失败算不算一次成功」「没配 key 时有没有缓存」，
 * 不含 ViewModel 的事件顺序（那是 C3 新建 UsageLoadMachine 后补的 seam 测试），
 * 但状态机依赖的每个判断依据都在这里锁住。
 */
class UsageLoadContractTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val date: LocalDate = LocalDate.of(2026, 11, 20)

    @Test
    fun `a cache hit is a complete stale candidate`() = runBlocking {
        val coordinator = coordinator(
            read = { _, _ -> CacheEntry("""{"buckets":[],"account":{"handle":"me"}}""", 123L) },
        )

        val cached = coordinator.cached(settings(), "7d", zone)

        assertTrue("缓存必须先能摆上屏幕", cached != null)
        assertTrue(cached!!.fromCache)
        assertEquals(123L, cached.fetchedAt)
        assertEquals("me", cached.usage?.accountHandle)
        // stale = 来自缓存且有数据；没有数据就不该标 stale。
        assertTrue(cached.fromCache && cached.usage != null)
    }

    @Test
    fun `a failed load keeps the cache timestamp and never becomes the new last success`() = runBlocking {
        val coordinator = coordinator(
            fetch = { throw UsageApiException.Network("down") },
            read = { _, _ -> CacheEntry("""{"buckets":[],"account":{"handle":"me"}}""", 123L) },
            now = { 9_999L },
        )

        val snapshot = coordinator.load(settings(), "7d", emptyMap(), zone)

        assertTrue(snapshot.fromCache)
        // 失败时 fetchedAt 必须还是缓存的时间，不能换成 now：否则界面会假装刚刷新成功。
        assertEquals(123L, snapshot.fetchedAt)
        assertTrue(snapshot.error != null)
    }

    @Test
    fun `a failed load without cache provides no stale candidate`() = runBlocking {
        val coordinator = coordinator(fetch = { throw UsageApiException.Network("down") })

        val snapshot = coordinator.load(settings(), "7d", emptyMap(), zone)

        assertFalse(snapshot.fromCache)
        assertNull(snapshot.usage)
        assertNull(snapshot.fetchedAt)
    }

    @Test
    fun `a successful load is the only source of a fresh timestamp`() = runBlocking {
        val calls = AtomicInteger()
        val coordinator = coordinator(
            fetch = { calls.incrementAndGet(); usage() },
            now = { 9_999L },
        )

        val snapshot = coordinator.load(settings(), "7d", emptyMap(), zone)

        assertEquals(1, calls.get())
        assertFalse(snapshot.fromCache)
        assertEquals(9_999L, snapshot.fetchedAt)
        assertNull(snapshot.error)
    }

    @Test
    fun `an unconfigured account has no cache and no request`() = runBlocking {
        val calls = AtomicInteger()
        val coordinator = coordinator(fetch = { calls.incrementAndGet(); usage() })

        val cached = coordinator.cached(settings(key = null), "7d", zone)
        val snapshot = coordinator.load(settings(key = null), "7d", emptyMap(), zone)

        assertNull(cached)
        assertEquals("未配置 API Key", snapshot.error)
        assertNull(snapshot.usage)
        assertNull(snapshot.fetchedAt)
        assertEquals(0, calls.get())
    }

    @Test
    fun `the injected clock decides whether a success is fresh`() {
        val policy = FreshnessPolicy(60_000L)

        // 成功一次记下 now；在窗口内算新鲜，跨过窗口就要重新拉。
        assertFalse(policy.isFresh(nowMillis = 30_000L, lastSuccessAt = 0L))
        assertTrue(policy.isFresh(nowMillis = 90_000L, lastSuccessAt = 60_000L))
        assertFalse(policy.isFresh(nowMillis = 120_000L, lastSuccessAt = 60_000L))
    }

    private fun settings(key: String? = "vbu_test") = StoredSettings(
        apiKey = key,
        baseUrl = "https://vibefriends.com",
        range = Range.D7,
    )

    private fun usage(raw: String = """{"ok":true}""") = Usage(
        accountHandle = "me",
        buckets = emptyList(),
        sessions = emptyList(),
        hasAnyData = false,
        names = UsageNames(),
        rawJson = raw,
    )

    private fun coordinator(
        fetch: suspend () -> Usage = { usage() },
        read: suspend (String, CacheMeta) -> CacheEntry? = { _, _ -> null },
        write: suspend (String, CacheMeta, String, Long) -> Unit = { _, _, _, _ -> },
        now: () -> Long = { 1_234L },
    ) = UsageFetchCoordinator(
        fetch = { _, _, _, _ -> fetch() },
        readCache = read,
        writeCache = write,
        now = now,
    )

    private suspend fun UsageFetchCoordinator.load(
        settings: StoredSettings,
        id: String,
        params: Map<String, String>,
        zone: ZoneId,
    ): Snapshot = load(settings, CacheMeta(id, TimeWindow(date, zone)), params)

    private suspend fun UsageFetchCoordinator.cached(
        settings: StoredSettings,
        id: String,
        zone: ZoneId,
    ): Snapshot? = cached(settings, CacheMeta(id, TimeWindow(date, zone)))
}

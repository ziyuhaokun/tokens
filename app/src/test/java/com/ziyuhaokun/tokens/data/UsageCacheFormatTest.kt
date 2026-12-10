package com.ziyuhaokun.tokens.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class UsageCacheFormatTest {

    private val zone = ZoneId.of("Asia/Shanghai")
    private val meta = CacheMeta("today", TimeWindow(LocalDate.of(2026, 11, 20), zone))

    @Test
    fun `round trip keeps the identity and the raw json`() {
        val json = """{"buckets":[],"hasAnyData":false}"""

        val entry = decodeCacheEntry(encodeCacheEntry(meta, 123L, json))!!

        assertEquals(123L, entry.fetchedAt)
        assertEquals(meta, entry.meta)
        assertEquals(json, entry.json)
    }

    @Test
    fun `a cache from another day has a different identity`() {
        val yesterday = meta.copy(window = meta.window.copy(date = LocalDate.of(2026, 11, 19)))

        val entry = decodeCacheEntry(encodeCacheEntry(yesterday, 1L, "{}"))!!

        assertNotEquals(meta, entry.meta)
    }

    @Test
    fun `legacy files without an identity are a miss`() {
        // 旧格式：第一行 fetchedAt，之后直接是 JSON。
        assertNull(decodeCacheEntry("123\n{\"buckets\":[]}"))
        assertNull(decodeCacheEntry("{\"buckets\":[]}"))
    }

    @Test
    fun `malformed headers are rejected`() {
        assertNull(decodeCacheEntry("v2\n123\n"))
        assertNull(decodeCacheEntry("v2\nabc\ntoday|2026-11-20|Asia/Shanghai\n{}"))
        assertNull(decodeCacheEntry("v2\n123\ntoday|not-a-date|Asia/Shanghai\n{}"))
        assertNull(decodeCacheEntry("v2\n123\ntoday|2026-11-20|Not/AZone\n{}"))
        assertNull(decodeCacheEntry("v2\n123\ntoday|2026-11-20\n{}"))
    }
}

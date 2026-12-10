package com.ziyuhaokun.tokens.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FreshnessPolicyTest {

    private val policy = FreshnessPolicy(60_000L)

    @Test
    fun `no successful load yet is never fresh`() {
        assertFalse(policy.isFresh(nowMillis = 0L, lastSuccessAt = 0L))
        assertFalse(policy.isFresh(nowMillis = 1L, lastSuccessAt = 0L))
    }

    @Test
    fun `freshness follows the injected clock and stops at the boundary`() {
        assertTrue(policy.isFresh(nowMillis = 10_000L, lastSuccessAt = 1_000L))
        assertTrue(policy.isFresh(nowMillis = 60_999L, lastSuccessAt = 1_000L))
        // 正好 60 秒：不再新鲜，允许下一次刷新。
        assertFalse(policy.isFresh(nowMillis = 61_000L, lastSuccessAt = 1_000L))
        assertFalse(policy.isFresh(nowMillis = 90_000L, lastSuccessAt = 1_000L))
    }
}

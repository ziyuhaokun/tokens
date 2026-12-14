package com.ziyuhaokun.tokens.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 缺口切分是纯函数：喂给 Canvas 前先锁住「哪些槽位可以连线」。 */
class ChartGeometryTest {

    @Test
    fun `all present is one run`() {
        assertEquals(listOf(0..3), presentRuns(listOf(true, true, true, true)))
    }

    @Test
    fun `missing slots split the series`() {
        assertEquals(
            listOf(0..1, 3..4),
            presentRuns(listOf(true, true, false, true, true)),
        )
    }

    @Test
    fun `leading and trailing gaps are not drawn`() {
        assertEquals(listOf(2..3), presentRuns(listOf(false, false, true, true, false)))
    }

    @Test
    fun `all missing has no runs`() {
        assertTrue(presentRuns(listOf(false, false, false)).isEmpty())
    }

    @Test
    fun `an isolated present slot becomes a single point run`() {
        assertEquals(listOf(1..1), presentRuns(listOf(false, true, false)))
    }
}

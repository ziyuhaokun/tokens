package com.ziyuhaokun.tokens.ui

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModernChartsTest {

    @Test
    fun `distributionTickOwners fills all ticks for single segment without gap`() {
        val owners = distributionTickOwners(listOf(42.0), count = 72)

        assertEquals(72, owners.size)
        assertTrue(owners.all { it == 0 })
    }

    @Test
    fun `distributionTickOwners separates multiple segments with one gap tick each`() {
        val owners = distributionTickOwners(listOf(50.0, 30.0, 20.0), count = 72)

        assertEquals(72, owners.size)
        // 三段之间各有 1 个暗隙（null）
        assertEquals(3, owners.count { it == null })
        assertTrue(owners.count { it == 0 } > owners.count { it == 1 })
        assertTrue(owners.count { it == 1 } > owners.count { it == 2 })
    }

    @Test
    fun `distributionTickOwners gives tiny positive share at least one tick`() {
        val owners = distributionTickOwners(listOf(1000.0, 1.0), count = 72)

        assertEquals(72, owners.size)
        assertTrue(owners.contains(1))
    }

    @Test
    fun `distributionTickOwners returns all nulls for empty or zero inputs`() {
        val empty = distributionTickOwners(emptyList(), count = 72)
        val zeros = distributionTickOwners(listOf(0.0, 0.0), count = 72)

        assertEquals(72, empty.size)
        assertTrue(empty.all { it == null })
        assertEquals(72, zeros.size)
        assertTrue(zeros.all { it == null })
    }

    @Test
    fun `monotoneTangents zeroes slope at local extrema to prevent overshoot`() {
        val points = listOf(
            Offset(0f, 100f),
            Offset(10f, 20f), // 局部最高点（画布坐标 y 最小）
            Offset(20f, 100f),
        )
        val tangents = monotoneTangents(points)

        assertEquals(3, tangents.size)
        assertEquals(0f, tangents[1], 1e-6f)
        assertTrue(tangents[0] < 0f)
        assertTrue(tangents[2] > 0f)
    }

    @Test
    fun `monotoneTangents handles constant horizontal line`() {
        val points = listOf(Offset(0f, 50f), Offset(10f, 50f), Offset(20f, 50f))
        val tangents = monotoneTangents(points)

        assertTrue(tangents.all { it == 0f })
        assertNull(distributionTickOwners(listOf(-1.0), count = 4).first())
    }
}

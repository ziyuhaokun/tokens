package com.ziyuhaokun.tokens.data

import androidx.datastore.preferences.core.mutablePreferencesOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * C2 的写入口契约：12 个变更各写各的 key，汇率越界一个字节都不写。
 *
 * [SettingsChange.applyTo] 是纯函数（只碰 Preferences），所以不需要 Android Context / DataStore。
 */
class SettingsChangeTest {

    private val allChanges = listOf(
        SettingsChange.TimeRange(Range.D30),
        SettingsChange.Theme(ThemeMode.DARK),
        SettingsChange.Accent(AccentChoice.BLUE),
        SettingsChange.FontScale(FontScaleChoice.LARGE),
        SettingsChange.Motion(false),
        SettingsChange.Currency(CurrencyChoice.CNY),
        SettingsChange.CnyPerUsd(7.2),
        SettingsChange.Units(UnitStyle.CN),
        SettingsChange.ReceiptStyle(ReceiptStyle.NIGHT),
        SettingsChange.ReceiptLanguage(ReceiptLanguage.ZH),
        SettingsChange.LastUpdateCheck(123L),
        SettingsChange.SkippedVersion("v1.2.3"),
    )

    @Test
    fun `twelve changes write twelve distinct preference keys`() {
        val keys = allChanges.map { change ->
            val prefs = mutablePreferencesOf()
            assertEquals(SaveResult.Accepted, change.applyTo(prefs))
            assertEquals("一次变更只写一个 key", 1, prefs.asMap().size)
            prefs.asMap().keys.single()
        }
        assertEquals("12 个变更必须落在 12 个不同的 key 上", 12, keys.toSet().size)
    }

    @Test
    fun `each change stores its typed payload under its own key`() {
        val prefs = mutablePreferencesOf()
        allChanges.forEach { it.applyTo(prefs) }
        val map = prefs.asMap()

        assertEquals(Range.D30.id, map[SettingsKeys.rangeId])
        assertEquals(ThemeMode.DARK.id, map[SettingsKeys.themeMode])
        assertEquals(AccentChoice.BLUE.id, map[SettingsKeys.accent])
        assertEquals(FontScaleChoice.LARGE.id, map[SettingsKeys.fontScale])
        assertEquals(false, map[SettingsKeys.motion])
        assertEquals(CurrencyChoice.CNY.id, map[SettingsKeys.currency])
        assertEquals(7.2, map[SettingsKeys.cnyPerUsd])
        assertEquals(UnitStyle.CN.id, map[SettingsKeys.units])
        assertEquals(ReceiptStyle.NIGHT.id, map[SettingsKeys.receiptStyle])
        assertEquals(ReceiptLanguage.ZH.id, map[SettingsKeys.receiptLanguage])
        assertEquals(123L, map[SettingsKeys.lastUpdateCheck])
        assertEquals("v1.2.3", map[SettingsKeys.skippedVersion])
    }

    @Test
    fun `a change never rewrites keys owned by other settings`() {
        val prefs = mutablePreferencesOf()
        SettingsChange.Theme(ThemeMode.DARK).applyTo(prefs)
        val themeBefore = prefs.asMap()[SettingsKeys.themeMode]

        SettingsChange.Units(UnitStyle.CN).applyTo(prefs)

        assertEquals(themeBefore, prefs.asMap()[SettingsKeys.themeMode])
        assertEquals(2, prefs.asMap().size)
    }

    @Test
    fun `exchange rate outside the range is rejected without writing`() {
        for (rate in listOf(0.71, 0.9, 20.1, 71.0)) {
            val prefs = mutablePreferencesOf()
            assertTrue("$rate 应被拒", SettingsChange.CnyPerUsd(rate).applyTo(prefs) is SaveResult.Rejected)
            assertTrue("被拒时不允许落盘", prefs.asMap().isEmpty())
        }
        for (rate in listOf(1.0, 7.1, 20.0)) {
            val prefs = mutablePreferencesOf()
            assertEquals(SaveResult.Accepted, SettingsChange.CnyPerUsd(rate).applyTo(prefs))
            assertEquals(rate, prefs.asMap()[SettingsKeys.cnyPerUsd])
        }
    }
}

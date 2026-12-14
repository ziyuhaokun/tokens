package com.ziyuhaokun.tokens.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * C2 的设置契约：持久化 id、默认值、汇率区间、缓存身份。
 *
 * 这些是 SettingsStore 真正对外的行为。C2 把 14 个写方法收成一个
 * save(SettingsChange) 之后，这里每一条都必须原样成立。
 */
class SettingsContractTest {

    @Test
    fun `every settings enum survives an id round trip`() {
        assertRoundTrip(Range.entries, { it.id }, Range::fromId, Range.D7)
        assertRoundTrip(ThemeMode.entries, { it.id }, ThemeMode::fromId, ThemeMode.SYSTEM)
        assertRoundTrip(AccentChoice.entries, { it.id }, AccentChoice::fromId, AccentChoice.MONO)
        assertRoundTrip(FontScaleChoice.entries, { it.id }, FontScaleChoice::fromId, FontScaleChoice.STANDARD)
        assertRoundTrip(CurrencyChoice.entries, { it.id }, CurrencyChoice::fromId, CurrencyChoice.USD)
        assertRoundTrip(UnitStyle.entries, { it.id }, UnitStyle::fromId, UnitStyle.EN)
        assertRoundTrip(ReceiptStyle.entries, { it.id }, ReceiptStyle::fromId, ReceiptStyle.CLASSIC)
        assertRoundTrip(ReceiptLanguage.entries, { it.id }, ReceiptLanguage::fromId, ReceiptLanguage.MIXED)
    }

    @Test
    fun `unknown or missing ids fall back to the documented default`() {
        assertEquals(Range.D7, Range.fromId(null))
        assertEquals(Range.D7, Range.fromId("nope"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromId("nope"))
        assertEquals(AccentChoice.MONO, AccentChoice.fromId("nope"))
        assertEquals(FontScaleChoice.STANDARD, FontScaleChoice.fromId("nope"))
        assertEquals(CurrencyChoice.USD, CurrencyChoice.fromId("nope"))
        assertEquals(UnitStyle.EN, UnitStyle.fromId("nope"))
        assertEquals(ReceiptStyle.CLASSIC, ReceiptStyle.fromId("nope"))
        assertEquals(ReceiptLanguage.MIXED, ReceiptLanguage.fromId("nope"))
    }

    @Test
    fun `stored settings defaults stay unchanged`() {
        val settings = settings()

        assertNull(settings.apiKey)
        assertEquals(DEFAULT_BASE_URL, settings.baseUrl)
        assertFalse(settings.serverAddressInvalid)
        assertEquals(Range.D7, settings.range)
        assertEquals(ThemeMode.SYSTEM, settings.themeMode)
        assertEquals(AccentChoice.MONO, settings.accent)
        assertEquals(FontScaleChoice.STANDARD, settings.fontScale)
        assertTrue(settings.motion)
        assertEquals(CurrencyChoice.USD, settings.currency)
        assertEquals(7.10, settings.cnyPerUsd, 0.0)
        assertEquals(UnitStyle.EN, settings.units)
        assertEquals(ReceiptStyle.CLASSIC, settings.receiptStyle)
        assertEquals(ReceiptLanguage.MIXED, settings.receiptLanguage)
        assertEquals(0L, settings.lastUpdateCheck)
        assertNull(settings.skippedVersion)
    }

    @Test
    fun `exchange rate range rejects a mistyped decimal`() {
        // 手滑输成 0.71 / 71 会把所有金额缩小或放大十倍，必须拒绝。
        assertFalse(0.71 in CNY_RATE_RANGE)
        assertFalse(0.9 in CNY_RATE_RANGE)
        assertFalse(20.1 in CNY_RATE_RANGE)
        assertFalse(71.0 in CNY_RATE_RANGE)
        // 区间两端是允许的。
        assertTrue(1.0 in CNY_RATE_RANGE)
        assertTrue(7.1 in CNY_RATE_RANGE)
        assertTrue(20.0 in CNY_RATE_RANGE)
        assertEquals(1.0, CNY_RATE_RANGE.start, 0.0)
        assertEquals(20.0, CNY_RATE_RANGE.endInclusive, 0.0)
    }

    @Test
    fun `configured and cache identity follow the key and server only`() {
        val configured = settings(apiKey = "vbu_key", baseUrl = "https://example.com")

        assertTrue(configured.configured)
        assertTrue(configured.cacheScope != null)
        assertEquals(UsageCache.scopeOf("https://example.com", "vbu_key"), configured.cacheScope)
        // 尾部斜杠不算新身份。
        assertEquals(configured.cacheScope, configured.copy(baseUrl = "https://example.com/").cacheScope)
        // 改外观不换身份：不该触发重新拉取或清空缓存。
        assertEquals(configured.cacheScope, configured.copy(themeMode = ThemeMode.DARK).cacheScope)
        assertEquals(configured.cacheScope, configured.copy(accent = AccentChoice.BLUE).cacheScope)
        assertEquals(configured.cacheScope, configured.copy(fontScale = FontScaleChoice.LARGE).cacheScope)
        assertEquals(configured.cacheScope, configured.copy(motion = false).cacheScope)
        assertEquals(configured.cacheScope, configured.copy(currency = CurrencyChoice.CNY).cacheScope)
        // 换 key 或换服务器就是新身份。
        assertNotEquals(configured.cacheScope, configured.copy(apiKey = "vbu_other").cacheScope)
        assertNotEquals(configured.cacheScope, configured.copy(baseUrl = "https://other.example").cacheScope)
    }

    @Test
    fun `unconfigured settings have no cache identity`() {
        assertFalse(settings().configured)
        assertNull(settings().cacheScope)
        assertFalse(settings(apiKey = "   ").configured)
        assertNull(settings(apiKey = "   ").cacheScope)
    }

    @Test
    fun `number formats are derived from currency rate and units`() {
        val cny = settings(currency = CurrencyChoice.CNY, cnyPerUsd = 7.2, units = UnitStyle.CN)

        assertEquals("¥720.00", cny.numberFormats.money(100.0))
        assertEquals("1.00万", cny.numberFormats.tokens(10_000))
        assertEquals("$100.00", settings().numberFormats.money(100.0))
        assertEquals("1.0K", settings().numberFormats.tokens(1_000))
    }

    private fun settings(
        apiKey: String? = null,
        baseUrl: String = DEFAULT_BASE_URL,
        range: Range = Range.D7,
        currency: CurrencyChoice = CurrencyChoice.USD,
        cnyPerUsd: Double = DEFAULT_CNY_PER_USD,
        units: UnitStyle = UnitStyle.EN,
    ) = StoredSettings(
        apiKey = apiKey,
        baseUrl = baseUrl,
        range = range,
        currency = currency,
        cnyPerUsd = cnyPerUsd,
        units = units,
    )

    private fun <T> assertRoundTrip(
        entries: List<T>,
        id: (T) -> String,
        fromId: (String?) -> T,
        default: T,
    ) {
        assertEquals("ids must be unique", entries.size, entries.map(id).toSet().size)
        for (entry in entries) {
            assertEquals(entry, fromId(id(entry)))
        }
        assertEquals(default, fromId(null))
    }
}

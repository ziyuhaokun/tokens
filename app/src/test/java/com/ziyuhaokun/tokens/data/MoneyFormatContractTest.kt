package com.ziyuhaokun.tokens.data

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * C4 的显示契约：金额字符串（负号位置、千分位、两位小数）。
 *
 * 只钉重构后不变的公开输出。moneyParts 的返回类型会由 C4 改成 MoneyParts，
 * 所以这里不直接调用它；拆分后的视觉结果由 ui/CenterCostFormatTest 钉住。
 */
class MoneyFormatContractTest {

    private val usd = NumberFormats.DEFAULT
    private val cny = NumberFormats(currency = CurrencyChoice.CNY, cnyPerUsd = 7.10)

    @Test
    fun `negative money keeps the sign in front of the digits and after the symbol`() {
        assertEquals("$-1.50", usd.money(-1.5))
        assertEquals("$-1,234.50", usd.money(-1234.5))
        assertEquals("¥-7.10", cny.money(-1.0))
    }

    @Test
    fun `money always has two decimals and grouping`() {
        assertEquals("$0.00", usd.money(0.0))
        assertEquals("$-0.00", usd.money(-0.0))
        assertEquals("$1,234.50", usd.money(1234.5))
        assertEquals("¥17,467.28", cny.money(2460.18))
    }

    @Test
    fun `token formatting is unchanged by the money refactor`() {
        assertEquals("999", usd.tokens(999))
        assertEquals("1.5K", usd.tokens(1_500))
        assertEquals("3" to ".46B", usd.tokensParts(3_456_789_012))
        assertEquals("4021" to "万", NumberFormats(units = UnitStyle.CN).tokensParts(40_210_000))
    }
}

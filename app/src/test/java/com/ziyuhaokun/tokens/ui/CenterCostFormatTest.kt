package com.ziyuhaokun.tokens.ui

import com.ziyuhaokun.tokens.data.CurrencyChoice
import com.ziyuhaokun.tokens.data.NumberFormats
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * C4 的环心金额：三位数字以内带小数，三位以上只留整数段。
 *
 * 这条规则由「整数段里的数字个数」决定（不含货币符号与负号），
 * C4 把反解数字的逻辑收进 MoneyParts.integerDigits 后，结果必须不变。
 */
class CenterCostFormatTest {

    private val usd = NumberFormats.DEFAULT
    private val cny = NumberFormats(currency = CurrencyChoice.CNY, cnyPerUsd = 7.10)

    @Test
    fun `fewer than three digits keeps the decimals`() {
        assertEquals("$0.50", formatCenterCost(0.5, usd))
        assertEquals("$12.50", formatCenterCost(12.5, usd))
        assertEquals("$99.99", formatCenterCost(99.99, usd))
    }

    @Test
    fun `three or more digits drops the decimals`() {
        assertEquals("$100", formatCenterCost(100.0, usd))
        assertEquals("$1,234", formatCenterCost(1234.5, usd))
        assertEquals("¥17,467", formatCenterCost(2460.18, cny))
    }

    @Test
    fun `negative amounts count digits without the sign`() {
        assertEquals("$-1.50", formatCenterCost(-1.5, usd))
        assertEquals("$-123", formatCenterCost(-123.45, usd))
        assertEquals("$-1,234", formatCenterCost(-1234.5, usd))
    }
}

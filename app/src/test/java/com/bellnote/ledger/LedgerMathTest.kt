package com.bellnote.ledger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LedgerMathTest {
    @Test
    fun formatsFenWithGroupingAndTwoDecimals() {
        assertEquals("0.00", LedgerMath.formatYuan(0))
        assertEquals("0.05", LedgerMath.formatYuan(5))
        assertEquals("18.50", LedgerMath.formatYuan(1850))
        assertEquals("1,234,567.89", LedgerMath.formatYuan(123456789))
        assertEquals("-18.50", LedgerMath.formatYuan(-1850))
    }

    @Test
    fun parsesYuanStringsWithoutFloatingPoint() {
        assertEquals(1850L, LedgerMath.parseYuan("18.5"))
        assertEquals(1850L, LedgerMath.parseYuan("18.50"))
        assertEquals(1L, LedgerMath.parseYuan("0.01"))
        assertEquals(123450L, LedgerMath.parseYuan("￥1,234.50"))
        assertEquals(2000L, LedgerMath.parseYuan("20元"))
        assertEquals(9_999_999_999L, LedgerMath.parseYuan("99,999,999.99"))
    }

    @Test
    fun rejectsZeroNegativeOverPreciseAndTooLargeAmounts() {
        assertNull(LedgerMath.parseYuan(""))
        assertNull(LedgerMath.parseYuan("0"))
        assertNull(LedgerMath.parseYuan("0.00"))
        assertNull(LedgerMath.parseYuan("-1"))
        assertNull(LedgerMath.parseYuan("12.345"))
        assertNull(LedgerMath.parseYuan("abc"))
        assertNull(LedgerMath.parseYuan("100,000,000.00"))
        assertNull(LedgerMath.parseYuan("999999999999999999999"))
    }
}

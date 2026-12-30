package com.bellnote.ledger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class ExpenseParserTest {
    private val now = 1_800_000_000_000L

    @Test
    fun parsesBundledSampleScreenshotText() {
        val text = """
            09:41
            账单详情
            支付成功
            ¥18.50
            实付金额：¥18.50
            商户名称：一食堂二楼
            商品说明：午餐
            支付时间：2026-12-30 12:10
            支付方式：零钱
        """.trimIndent()
        val draft = ExpenseParser.parse(text, now)
        assertEquals(1850L, draft.amountFen)
        assertEquals("一食堂二楼", draft.merchant)
        assertEquals("餐饮", draft.category)
        assertNull(draft.warning)
        assertNotNull(draft.imageHash)
        val time = Instant.ofEpochMilli(draft.occurredAt).atZone(ZoneId.systemDefault())
        assertEquals(2026, time.year)
        assertEquals(12, time.monthValue)
        assertEquals(30, time.dayOfMonth)
        assertEquals(12, time.hour)
        assertEquals(10, time.minute)
    }

    @Test
    fun readsValueOnFollowingLineWhenOcrSplitsColumns() {
        val text = "商户名称\n一食堂二楼\n实付金额：￥1,234.50\n2026-12-29 08:15"
        val draft = ExpenseParser.parse(text, now)
        assertEquals(123450L, draft.amountFen)
        assertEquals("一食堂二楼", draft.merchant)
        assertEquals("餐饮", draft.category)
    }

    @Test
    fun prefersActualPaidOverLargerTotalAndWarns() {
        val text = "商品合计 ¥99.00\n实付金额 ¥18.50\n商户：小卖部"
        val draft = ExpenseParser.parse(text, now)
        assertEquals(1850L, draft.amountFen)
        assertEquals("小卖部", draft.merchant)
        assertEquals("购物", draft.category)
        assertNotNull(draft.warning)
    }

    @Test
    fun choosesLargestWhenNoLabelAndWarns() {
        val draft = ExpenseParser.parse("¥12.00\n¥25.50\n午餐", now)
        assertEquals(2550L, draft.amountFen)
        assertEquals("餐饮", draft.category)
        assertNotNull(draft.warning)
    }

    @Test
    fun returnsNullAmountWhenNothingUsableWasFound() {
        val draft = ExpenseParser.parse("支付成功\n今天天气不错", now)
        assertNull(draft.amountFen)
        assertNull(draft.imageHash)
        assertEquals("没认出金额，请自己填上。", draft.warning)
    }

    @Test
    fun rejectsZeroAmount() {
        val draft = ExpenseParser.parse("实付金额 ¥0.00", now)
        assertNull(draft.amountFen)
    }

    @Test
    fun parsesOneLineManualEntry() {
        val draft = ExpenseParser.parse("午饭 18.5", now)
        assertEquals(1850L, draft.amountFen)
        assertEquals("午饭", draft.merchant)
        assertEquals("餐饮", draft.category)
        assertEquals(now, draft.occurredAt)
    }

    @Test
    fun mapsCategoriesFromMerchantOrText() {
        assertEquals("交通", ExpenseParser.parse("地铁 4元", now).category)
        assertEquals("学习", ExpenseParser.parse("书店 42元", now).category)
        assertEquals("购物", ExpenseParser.parse("超市 66元", now).category)
        assertEquals("娱乐", ExpenseParser.parse("电影票 45元", now).category)
        assertEquals("其他", ExpenseParser.parse("杂项 10元", now).category)
    }

    @Test
    fun normalizesFullWidthDigits() {
        val draft = ExpenseParser.parse("实付金额：￥１２．５０", now)
        assertEquals(1250L, draft.amountFen)
    }

    @Test
    fun imageHashIgnoresWhitespaceButChangesWithAmount() {
        val a = ExpenseParser.imageHash("¥18.50\n一食堂二楼", 1850L)
        val b = ExpenseParser.imageHash(" ¥18.50   一食堂二楼 ", 1850L)
        val c = ExpenseParser.imageHash("¥18.50\n一食堂二楼", 1851L)
        assertEquals(a, b)
        assertNotEquals(a, c)
        assertEquals(64, a.length)
        assertTrue(a.matches(Regex("[0-9a-f]{64}")))
    }
}

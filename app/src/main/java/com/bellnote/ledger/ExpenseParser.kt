package com.bellnote.ledger

import java.security.MessageDigest
import java.text.Normalizer
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Turns messy OCR text or a one-line quick entry into a reviewable draft.
 * It only suggests values: the user still has to confirm on the review screen.
 */
object ExpenseParser {
    private const val MAX_MERCHANT_LENGTH = 20

    private val labelRegex = Regex(
        """(实付金额|实付|支付金额|付款金额|合计|总计|订单金额|消费金额)\s*[:：]?\s*[¥￥]?\s*(\d[\d,，]*(?:\.\d{1,2})?)"""
    )
    private val currencyRegex = Regex("""[¥￥]\s*(\d[\d,，]*(?:\.\d{1,2})?)""")
    private val yuanRegex = Regex("""(\d[\d,，]*(?:\.\d{1,2})?)\s*元""")
    private val plainRegex = Regex("""(?<![\d.])(\d{1,7}\.\d{1,2})(?![\d.])""")
    private val merchantRegex = Regex(
        """^(?:商户名称|收款商户|收款方|付款给|商户名|商户|商家)(?:\s*[:：]\s*|\s+)(.+)$"""
    )
    private val dateTimeRegex = Regex(
        """(\d{4})\s*[-/年]\s*(\d{1,2})\s*[-/月]\s*(\d{1,2})\s*日?\s*(\d{1,2})\s*[:：]\s*(\d{2})"""
    )
    private val monthDayTimeRegex = Regex(
        """(\d{1,2})\s*月\s*(\d{1,2})\s*日\s*(\d{1,2})\s*[:：]\s*(\d{2})"""
    )

    private data class AmountCandidate(val fen: Long, val priority: Int)

    private val categoryKeywords = listOf(
        "餐饮" to listOf("食堂", "餐", "饭", "咖啡", "奶茶", "外卖", "小吃", "面馆", "火锅"),
        "交通" to listOf("地铁", "公交", "打车", "高铁", "火车", "出租", "滴滴", "出行"),
        "学习" to listOf("书店", "书", "文具", "打印", "学费", "课程", "培训"),
        "购物" to listOf("超市", "商店", "购物", "便利店", "商场", "百货", "小卖部"),
        "娱乐" to listOf("电影", "游戏", "会员", "演出", "KTV", "ktv")
    )

    private val stopMerchantWords = listOf(
        "支付成功", "支付失败", "付款成功", "交易成功", "账单详情", "交易详情", "查看详情",
        "微信支付", "支付宝", "银行卡", "零钱", "余额", "实付", "合计", "金额", "订单",
        "收款方", "商户", "时间", "备注", "商品说明"
    )

    fun parse(text: String, now: Long = System.currentTimeMillis()): ExpenseDraft {
        val evidence = text.trim()
        val normalized = Normalizer.normalize(text, Normalizer.Form.NFKC)
            .replace('\u00A0', ' ')
            .replace("\r\n", "\n")
        val lines = normalized.lines().map { it.trim() }.filter { it.isNotEmpty() }

        val labelled = labelRegex.findAll(normalized).mapNotNull { match ->
            val keyword = match.groupValues[1]
            val fen = LedgerMath.parseYuan(match.groupValues[2]) ?: return@mapNotNull null
            AmountCandidate(fen, labelPriority(keyword))
        }.toList()
        val symbolic = currencyRegex.findAll(normalized).mapNotNull { match ->
            LedgerMath.parseYuan(match.groupValues[1])?.let { AmountCandidate(it, 2) }
        }.toList()
        val withYuan = yuanRegex.findAll(normalized).mapNotNull { match ->
            LedgerMath.parseYuan(match.groupValues[1])?.let { AmountCandidate(it, 1) }
        }.toList()
        val plain = plainRegex.findAll(normalized).mapNotNull { match ->
            val line = lines.firstOrNull { it.contains(match.value) }.orEmpty()
            if (dateTimeRegex.containsMatchIn(line) || monthDayTimeRegex.containsMatchIn(line)) null
            else LedgerMath.parseYuan(match.groupValues[1])?.let { AmountCandidate(it, 0) }
        }.toList()

        val chosen = when {
            labelled.isNotEmpty() -> labelled.maxWithOrNull(
                compareBy<AmountCandidate> { it.priority }.thenBy { it.fen }
            )!!.fen
            symbolic.isNotEmpty() || withYuan.isNotEmpty() ->
                (symbolic + withYuan).maxOf { it.fen }
            plain.isNotEmpty() -> plain.maxOf { it.fen }
            else -> null
        }
        val distinctAmounts = (labelled + symbolic + withYuan + plain).map { it.fen }.distinct()
        val warning = when {
            chosen == null -> "没认出金额，请自己填上。"
            distinctAmounts.size > 1 -> "图里看到了多个金额，已先填入 ¥${LedgerMath.formatYuan(chosen)}，请核对。"
            else -> null
        }

        val merchant = extractMerchant(lines)
        return ExpenseDraft(
            amountFen = chosen,
            merchant = merchant,
            category = categoryFor("$merchant $normalized"),
            occurredAt = extractTime(normalized, now) ?: now,
            evidence = evidence,
            imageHash = chosen?.let { imageHash(evidence, it) },
            warning = warning
        )
    }

    private fun labelPriority(keyword: String): Int = when {
        keyword.contains("实付") -> 5
        keyword.contains("支付金额") || keyword.contains("付款金额") -> 4
        else -> 3
    }

    private fun extractMerchant(lines: List<String>): String {
        for (line in lines) {
            val m = merchantRegex.matchEntire(line) ?: continue
            val candidate = m.groupValues[1]
                .trim()
                .trim('：', ':', '-', ' ', '—')
                .replace(Regex("""\s+"""), " ")
            if (candidate.isNotBlank()) return candidate.take(MAX_MERCHANT_LENGTH)
        }

        val fallback = lines
            .filter { it.length in 2..40 }
            .filter { Regex("""[\u4e00-\u9fff]""").containsMatchIn(it) }
            .filterNot { line -> stopMerchantWords.any { line.contains(it) } }
            .maxByOrNull { it.length }
            ?: return "未知商户"
        val cleaned = fallback
            .replace(currencyRegex, " ")
            .replace(yuanRegex, " ")
            .replace(Regex("""\d+(?:\.\d+)?"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim(' ', '：', ':', '-', '—')
        return cleaned.take(MAX_MERCHANT_LENGTH).ifBlank { "未知商户" }
    }

    private fun categoryFor(haystack: String): String {
        for ((category, words) in categoryKeywords) {
            if (words.any { haystack.contains(it, ignoreCase = true) }) return category
        }
        return "其他"
    }

    private fun extractTime(normalized: String, now: Long): Long? {
        dateTimeRegex.find(normalized)?.let { m ->
            val values = m.groupValues.drop(1).mapNotNull { it.toIntOrNull() }
            if (values.size == 5) {
                return epochOrNull(values[0], values[1], values[2], values[3], values[4])
            }
        }
        monthDayTimeRegex.find(normalized)?.let { m ->
            val values = m.groupValues.drop(1).mapNotNull { it.toIntOrNull() }
            if (values.size == 4) {
                val year = java.time.Instant.ofEpochMilli(now)
                    .atZone(ZoneId.systemDefault()).year
                return epochOrNull(year, values[0], values[1], values[2], values[3])
            }
        }
        return null
    }

    private fun epochOrNull(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long? {
        return try {
            LocalDateTime.of(year, month, day, hour, minute)
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        } catch (_: Exception) {
            null
        }
    }

    /** Stable key for "same screenshot + same amount". Whitespace and line endings do not matter. */
    fun imageHash(text: String, amountFen: Long): String {
        val stable = text.replace(Regex("""\s+"""), " ").trim() + "|" + amountFen
        val digest = MessageDigest.getInstance("SHA-256").digest(stable.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}

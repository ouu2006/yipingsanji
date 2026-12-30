package com.bellnote.ledger

/** Pure integer money helpers. No Float or Double touches an amount. */
object LedgerMath {
    const val MAX_AMOUNT_FEN = 9_999_999_999L // ¥99,999,999.99

    /** 1850 -> "18.50", 123456789 -> "1,234,567.89". */
    fun formatYuan(fen: Long): String {
        val negative = fen < 0
        val abs = if (negative) -fen else fen
        val whole = abs / 100
        val cents = abs % 100
        val grouped = whole.toString().reversed().chunked(3).joinToString(",").reversed()
        return buildString {
            if (negative) append('-')
            append(grouped)
            append('.')
            append(cents.toString().padStart(2, '0'))
        }
    }

    /**
     * Parse a positive yuan string to integer fen. Accepts optional ¥/￥, thousands commas,
     * a trailing 元, and at most two decimal places. Zero/negative/invalid/too large -> null.
     */
    fun parseYuan(input: String): Long? {
        var s = input.trim()
        s = s.replace("¥", "").replace("￥", "").replace(",", "").replace("，", "").replace(" ", "")
        if (s.endsWith("元")) s = s.dropLast(1)
        if (!Regex("""\d{1,9}(\.\d{1,2})?""").matches(s)) return null
        val parts = s.split('.')
        val whole = parts[0].toLongOrNull() ?: return null
        val cents = (parts.getOrNull(1) ?: "").padEnd(2, '0').ifEmpty { "00" }.toLongOrNull() ?: return null
        if (whole > MAX_AMOUNT_FEN / 100) return null
        val fen = whole * 100 + cents
        return if (fen in 1..MAX_AMOUNT_FEN) fen else null
    }
}

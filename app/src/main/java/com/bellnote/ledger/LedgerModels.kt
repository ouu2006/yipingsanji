package com.bellnote.ledger

/** A reviewed-but-not-yet-saved expense. [amountFen] is null when OCR found no usable amount. */
data class ExpenseDraft(
    val amountFen: Long?,
    val merchant: String,
    val category: String,
    val occurredAt: Long,
    val evidence: String,
    val imageHash: String? = null,
    val warning: String? = null
)

/** One row in the local ledger. All money is stored as integer fen. */
data class LedgerEntry(
    val id: Long = 0L,
    val amountFen: Long,
    val merchant: String,
    val category: String,
    val occurredAt: Long,
    val note: String = "",
    val source: String,
    val evidence: String = "",
    val imageHash: String? = null,
    val createdAt: Long
)

object LedgerSource {
    const val SCREENSHOT = "screenshot"
    const val SAMPLE = "sample"
    const val MANUAL = "manual"

    fun label(source: String): String = when (source) {
        SCREENSHOT -> "截图识别"
        SAMPLE -> "样例体验"
        MANUAL -> "手动记账"
        else -> "已修改"
    }

    fun shortLabel(source: String): String = when (source) {
        SCREENSHOT -> "截图"
        SAMPLE -> "样例"
        MANUAL -> "手动"
        else -> "修改"
    }
}

object Categories {
    val ALL = listOf("餐饮", "交通", "学习", "购物", "娱乐", "其他")

    fun normalize(value: String?): String {
        val v = value?.trim().orEmpty()
        return if (v in ALL) v else "其他"
    }
}

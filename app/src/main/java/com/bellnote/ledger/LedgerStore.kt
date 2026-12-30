package com.bellnote.ledger

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.Instant
import java.time.ZoneId

/** Own, small SQLite ledger. It never opens Bellnote's todo database. */
class LedgerStore(context: Context) : SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                amount_fen INTEGER NOT NULL CHECK(amount_fen > 0),
                merchant TEXT NOT NULL,
                category TEXT NOT NULL,
                occurred_at INTEGER NOT NULL,
                note TEXT NOT NULL DEFAULT '',
                source TEXT NOT NULL,
                evidence TEXT NOT NULL DEFAULT '',
                image_hash TEXT,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_transactions_occurred_at ON $TABLE(occurred_at DESC)")
        db.execSQL("CREATE UNIQUE INDEX idx_transactions_image_hash ON $TABLE(image_hash) WHERE image_hash IS NOT NULL")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun insert(draft: ExpenseDraft, source: String = LedgerSource.SCREENSHOT, note: String = ""): Long {
        val amount = draft.amountFen ?: throw IllegalArgumentException("amount is required")
        require(amount in 1..LedgerMath.MAX_AMOUNT_FEN)
        val values = ContentValues().apply {
            put("amount_fen", amount)
            put("merchant", draft.merchant.trim().ifBlank { "未知商户" })
            put("category", Categories.normalize(draft.category))
            put("occurred_at", draft.occurredAt)
            put("note", note.trim())
            put("source", source)
            put("evidence", draft.evidence)
            put("image_hash", draft.imageHash)
            put("created_at", System.currentTimeMillis())
        }
        return writableDatabase.insertOrThrow(TABLE, null, values)
    }

    fun update(entry: LedgerEntry): Boolean {
        val values = entryValues(entry)
        return writableDatabase.update(TABLE, values, "id = ?", arrayOf(entry.id.toString())) > 0
    }

    fun delete(id: Long): Boolean =
        writableDatabase.delete(TABLE, "id = ?", arrayOf(id.toString())) > 0

    /** Put a just-deleted row back with its original id so the list does not jump. */
    fun restore(entry: LedgerEntry): Long {
        val values = entryValues(entry).apply { put("id", entry.id) }
        return writableDatabase.insertOrThrow(TABLE, null, values)
    }

    fun getById(id: Long): LedgerEntry? {
        readableDatabase.query(TABLE, COLUMNS, "id = ?", arrayOf(id.toString()), null, null, null, "1").use { c ->
            return if (c.moveToFirst()) c.toEntry() else null
        }
    }

    fun listRecent(limit: Int = 200): List<LedgerEntry> {
        val rows = ArrayList<LedgerEntry>()
        readableDatabase.query(
            TABLE, COLUMNS, null, null, null, null, "occurred_at DESC, id DESC", limit.toString()
        ).use { c ->
            while (c.moveToNext()) rows.add(c.toEntry())
        }
        return rows
    }

    fun monthTotalFen(now: Long): Long = singleLong(
        "SELECT COALESCE(SUM(amount_fen), 0) FROM $TABLE WHERE occurred_at >= ? AND occurred_at < ?",
        monthRange(now)
    )

    fun monthCount(now: Long): Int = singleLong(
        "SELECT COUNT(*) FROM $TABLE WHERE occurred_at >= ? AND occurred_at < ?",
        monthRange(now)
    ).toInt()

    fun dayTotalFen(now: Long): Long {
        val zone = ZoneId.systemDefault()
        val day = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return singleLong(
            "SELECT COALESCE(SUM(amount_fen), 0) FROM $TABLE WHERE occurred_at >= ? AND occurred_at < ?",
            arrayOf(start.toString(), end.toString())
        )
    }

    fun countAll(): Int =
        singleLong("SELECT COUNT(*) FROM $TABLE", emptyArray()).toInt()

    fun clearAll(): Int = writableDatabase.delete(TABLE, null, null)

    fun findByImageHash(hash: String?): LedgerEntry? {
        if (hash.isNullOrBlank()) return null
        readableDatabase.query(TABLE, COLUMNS, "image_hash = ?", arrayOf(hash), null, null, null, "1").use { c ->
            return if (c.moveToFirst()) c.toEntry() else null
        }
    }

    private fun singleLong(sql: String, args: Array<String>): Long {
        readableDatabase.rawQuery(sql, args).use { c ->
            return if (c.moveToFirst()) c.getLong(0) else 0L
        }
    }

    private fun monthRange(now: Long): Array<String> {
        val zone = ZoneId.systemDefault()
        val date = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().withDayOfMonth(1)
        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = date.plusMonths(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return arrayOf(start.toString(), end.toString())
    }

    private fun entryValues(entry: LedgerEntry): ContentValues = ContentValues().apply {
        put("amount_fen", entry.amountFen)
        put("merchant", entry.merchant)
        put("category", entry.category)
        put("occurred_at", entry.occurredAt)
        put("note", entry.note)
        put("source", entry.source)
        put("evidence", entry.evidence)
        if (entry.imageHash == null) putNull("image_hash") else put("image_hash", entry.imageHash)
        put("created_at", entry.createdAt)
    }

    private fun Cursor.toEntry(): LedgerEntry = LedgerEntry(
        id = getLong(getColumnIndexOrThrow("id")),
        amountFen = getLong(getColumnIndexOrThrow("amount_fen")),
        merchant = getString(getColumnIndexOrThrow("merchant")),
        category = getString(getColumnIndexOrThrow("category")),
        occurredAt = getLong(getColumnIndexOrThrow("occurred_at")),
        note = getString(getColumnIndexOrThrow("note")),
        source = getString(getColumnIndexOrThrow("source")),
        evidence = getString(getColumnIndexOrThrow("evidence")),
        imageHash = getStringOrNull("image_hash"),
        createdAt = getLong(getColumnIndexOrThrow("created_at"))
    )

    private fun Cursor.getStringOrNull(name: String): String? {
        val idx = getColumnIndexOrThrow(name)
        return if (isNull(idx)) null else getString(idx)
    }

    companion object {
        const val DB_NAME = "yiping_records.db"
        const val DB_VERSION = 1
        const val TABLE = "transactions"
        private val COLUMNS = arrayOf(
            "id", "amount_fen", "merchant", "category", "occurred_at",
            "note", "source", "evidence", "image_hash", "created_at"
        )
    }
}

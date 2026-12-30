package com.bellnote.ui

import android.database.sqlite.SQLiteConstraintException
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.bellnote.R
import com.bellnote.ledger.Categories
import com.bellnote.ledger.ExpenseDraft
import com.bellnote.ledger.ExpenseParser
import com.bellnote.ledger.LedgerEntry
import com.bellnote.ledger.LedgerMath
import com.bellnote.ledger.LedgerSource
import com.bellnote.ledger.LedgerStore

class ExpenseReviewActivity : AppCompatActivity() {
    private lateinit var store: LedgerStore
    private lateinit var etAmount: EditText
    private lateinit var etMerchant: EditText
    private lateinit var spinnerCategory: Spinner
    private lateinit var tvOccurredAt: TextView
    private lateinit var etNote: EditText
    private lateinit var tvEvidence: TextView
    private lateinit var tvSourceBadge: TextView
    private lateinit var tvAmountError: TextView
    private lateinit var tvParseHint: TextView
    private lateinit var tvDuplicate: TextView
    private lateinit var tvReviewTitle: TextView
    private lateinit var btnSave: TextView
    private lateinit var btnDelete: TextView

    private var editingEntry: LedgerEntry? = null
    private var draft: ExpenseDraft? = null
    private var entrySource: String = LedgerSource.MANUAL

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_expense_review)
        store = LedgerStore(this)
        bindViews()
        setupCategorySpinner()
        setupClicks()

        val editingId = intent.getLongExtra(EXTRA_ENTRY_ID, -1L)
        if (editingId > 0L) {
            val existing = store.getById(editingId)
            if (existing == null) {
                toast("这条账目已经不存在")
                finish()
                return
            }
            editingEntry = existing
            entrySource = existing.source
            populateExisting(existing)
        } else {
            val raw = intent.getStringExtra(EXTRA_RAW_TEXT).orEmpty()
            entrySource = intent.getStringExtra(EXTRA_SOURCE) ?: LedgerSource.MANUAL
            val now = intent.getLongExtra(EXTRA_NOW, System.currentTimeMillis())
            val parsed = ExpenseParser.parse(raw, now)
            draft = parsed
            populateDraft(parsed, raw)
        }
    }

    private fun bindViews() {
        etAmount = findViewById(R.id.etAmount)
        etMerchant = findViewById(R.id.etMerchant)
        spinnerCategory = findViewById(R.id.spinnerCategory)
        tvOccurredAt = findViewById(R.id.tvOccurredAt)
        etNote = findViewById(R.id.etNote)
        tvEvidence = findViewById(R.id.tvEvidence)
        tvSourceBadge = findViewById(R.id.tvSourceBadge)
        tvAmountError = findViewById(R.id.tvAmountError)
        tvParseHint = findViewById(R.id.tvParseHint)
        tvDuplicate = findViewById(R.id.tvDuplicate)
        tvReviewTitle = findViewById(R.id.tvReviewTitle)
        btnSave = findViewById(R.id.btnSave)
        btnDelete = findViewById(R.id.btnDelete)
    }

    private fun setupCategorySpinner() {
        val categoryAdapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            Categories.ALL
        )
        categoryAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerCategory.adapter = categoryAdapter
    }

    private fun setupClicks() {
        findViewById<TextView>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<TextView>(R.id.btnCancel).setOnClickListener { finish() }
        btnSave.setOnClickListener { save() }
        btnDelete.setOnClickListener { confirmDelete() }
    }

    private fun populateExisting(entry: LedgerEntry) {
        tvReviewTitle.text = "修改这一笔"
        btnSave.text = "保存修改"
        btnDelete.visibility = View.VISIBLE
        etAmount.setText(LedgerMath.formatYuan(entry.amountFen))
        etAmount.setSelection(etAmount.text.length)
        etMerchant.setText(entry.merchant)
        spinnerCategory.setSelection(Categories.ALL.indexOf(Categories.normalize(entry.category)).coerceAtLeast(0))
        tvOccurredAt.text = LedgerFormat.full(entry.occurredAt)
        etNote.setText(entry.note)
        tvEvidence.text = entry.evidence.ifBlank { "（没有原文，这是手动记的一笔）" }
        tvSourceBadge.text = LedgerSource.label(entry.source)
        tvAmountError.visibility = View.GONE
        tvParseHint.visibility = View.GONE
        tvDuplicate.visibility = View.GONE
    }

    private fun populateDraft(parsed: ExpenseDraft, raw: String) {
        tvReviewTitle.text = "复核这一笔"
        btnSave.text = "确认入账"
        btnDelete.visibility = View.GONE

        val amountText = parsed.amountFen?.let { LedgerMath.formatYuan(it) }.orEmpty()
        etAmount.setText(amountText)
        if (amountText.isNotEmpty()) etAmount.setSelection(amountText.length)
        etMerchant.setText(if (parsed.merchant == "未知商户") "" else parsed.merchant)
        spinnerCategory.setSelection(
            Categories.ALL.indexOf(Categories.normalize(parsed.category)).coerceAtLeast(0)
        )
        tvOccurredAt.text = LedgerFormat.full(parsed.occurredAt)
        tvEvidence.text = raw.ifBlank { "（没有识别原文，请手动填写）" }
        tvSourceBadge.text = LedgerSource.label(entrySource)

        if (parsed.amountFen == null) {
            tvAmountError.text = "没认出金额，请填一个"
            tvAmountError.visibility = View.VISIBLE
            tvParseHint.visibility = View.GONE
        } else {
            tvAmountError.visibility = View.GONE
            if (parsed.warning != null) {
                tvParseHint.text = parsed.warning
                tvParseHint.visibility = View.VISIBLE
            } else {
                tvParseHint.visibility = View.GONE
            }
        }

        if (entrySource != LedgerSource.MANUAL && parsed.imageHash != null) {
            val duplicate = store.findByImageHash(parsed.imageHash)
            if (duplicate != null) {
                tvDuplicate.text = "这张截图已经记过：${duplicate.merchant} · ¥${LedgerMath.formatYuan(duplicate.amountFen)}（${LedgerFormat.short(duplicate.occurredAt)}）。确认时不会重复入账。"
                tvDuplicate.visibility = View.VISIBLE
            } else {
                tvDuplicate.visibility = View.GONE
            }
        } else {
            tvDuplicate.visibility = View.GONE
        }
    }

    private fun save() {
        val amountFen = LedgerMath.parseYuan(etAmount.text.toString())
        if (amountFen == null) {
            tvAmountError.text = "金额不对，请填一个大于 0 的数字，最多两位小数"
            tvAmountError.visibility = View.VISIBLE
            etAmount.requestFocus()
            return
        }
        tvAmountError.visibility = View.GONE

        val merchant = etMerchant.text.toString().trim().ifBlank { "未知商户" }.take(30)
        val category = Categories.normalize(spinnerCategory.selectedItem?.toString())
        val note = etNote.text.toString().trim().take(60)

        val existing = editingEntry
        if (existing != null) {
            // 截图账的去重键带着金额；复核时改了金额，键也要跟着变。
            val updatedHash = existing.imageHash?.let { ExpenseParser.imageHash(existing.evidence, amountFen) }
            val updated = existing.copy(
                amountFen = amountFen,
                merchant = merchant,
                category = category,
                note = note,
                imageHash = updatedHash
            )
            val ok = try {
                store.update(updated)
            } catch (e: Exception) {
                Log.w(TAG, "update failed", e)
                false
            }
            if (ok) {
                setResult(RESULT_OK)
                toast("修改已保存")
                finish()
            } else {
                toast("保存失败，请再试一次")
            }
            return
        }

        val currentDraft = draft ?: return
        val evidence = currentDraft.evidence
        val hash = if (entrySource == LedgerSource.SCREENSHOT || entrySource == LedgerSource.SAMPLE) {
            ExpenseParser.imageHash(evidence, amountFen)
        } else {
            null
        }

        if (hash != null) {
            val duplicate = store.findByImageHash(hash)
            if (duplicate != null) {
                tvDuplicate.text = "这张截图已经记过：${duplicate.merchant} · ¥${LedgerMath.formatYuan(duplicate.amountFen)}（${LedgerFormat.short(duplicate.occurredAt)}）。不会重复入账。"
                tvDuplicate.visibility = View.VISIBLE
                toast("这张截图已经记过，不会重复入账")
                return
            }
        }

        val finalDraft = currentDraft.copy(
            amountFen = amountFen,
            merchant = merchant,
            category = category,
            imageHash = hash,
            warning = null
        )
        try {
            store.insert(finalDraft, entrySource, note)
            setResult(RESULT_OK)
            toast("已记入本月账本")
            finish()
        } catch (e: SQLiteConstraintException) {
            Log.w(TAG, "duplicate image hash", e)
            tvDuplicate.text = "这张截图已经记过，不会重复入账。"
            tvDuplicate.visibility = View.VISIBLE
            toast("这张截图已经记过，不会重复入账")
        } catch (e: Exception) {
            Log.w(TAG, "insert failed", e)
            toast("入账失败，请再试一次")
        }
    }

    private fun confirmDelete() {
        val entry = editingEntry ?: return
        AlertDialog.Builder(this)
            .setTitle("删除这一笔？")
            .setMessage("${entry.merchant} · ¥${LedgerMath.formatYuan(entry.amountFen)}\n删除后不能从这里撤销。")
            .setPositiveButton("删除") { _, _ ->
                if (store.delete(entry.id)) {
                    setResult(RESULT_OK)
                    toast("已删除")
                    finish()
                } else {
                    toast("删除失败，请再试一次")
                }
            }
            .setNegativeButton("留着", null)
            .show()
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val TAG = "ExpenseReview"
        const val EXTRA_ENTRY_ID = "entry_id"
        const val EXTRA_RAW_TEXT = "raw_text"
        const val EXTRA_SOURCE = "source"
        const val EXTRA_NOW = "now"
    }
}

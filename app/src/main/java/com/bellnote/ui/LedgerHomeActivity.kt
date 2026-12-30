package com.bellnote.ui

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.util.Log
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bellnote.R
import com.bellnote.ai.OfflineOcr
import com.bellnote.ledger.LedgerEntry
import com.bellnote.ledger.LedgerMath
import com.bellnote.ledger.LedgerSource
import com.bellnote.ledger.LedgerStore

class LedgerHomeActivity : AppCompatActivity() {
    private lateinit var store: LedgerStore
    private lateinit var adapter: LedgerEntryAdapter
    private var currentTab = 0
    private var deletedEntry: LedgerEntry? = null
    private val handler = Handler(Looper.getMainLooper())
    private val hideUndo = Runnable { undoBar?.visibility = View.GONE }

    private lateinit var tvDate: TextView
    private lateinit var tvMonthTotal: TextView
    private lateinit var tvMonthCount: TextView
    private lateinit var tvToday: TextView
    private lateinit var homeTop: View
    private lateinit var btnShot: TextView
    private lateinit var btnManual: TextView
    private lateinit var btnDemo: TextView
    private lateinit var tvOcrStatus: TextView
    private lateinit var listHeader: View
    private lateinit var tvSectionTitle: TextView
    private lateinit var btnSeeAll: TextView
    private lateinit var tvEmpty: TextView
    private lateinit var rvEntries: RecyclerView
    private lateinit var meSection: View
    private lateinit var scrollHome: View
    private lateinit var navHome: TextView
    private lateinit var navList: TextView
    private lateinit var navMe: TextView
    private var undoBar: View? = null
    private lateinit var tvUndoMessage: TextView

    private val pickImage = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@registerForActivityResult
        val bitmap = loadScaledBitmap(uri)
        if (bitmap == null) {
            toast("这张图读不出来，换一张或手动记一笔")
        } else {
            runOcr(bitmap, LedgerSource.SCREENSHOT)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ledger_home)
        store = LedgerStore(this)
        bindViews()
        setupList()
        setupActions()
        selectTab(0)
    }

    override fun onResume() {
        super.onResume()
        if (::store.isInitialized) refresh()
    }

    override fun onDestroy() {
        handler.removeCallbacks(hideUndo)
        super.onDestroy()
    }

    private fun bindViews() {
        tvDate = findViewById(R.id.tvDate)
        tvMonthTotal = findViewById(R.id.tvMonthTotal)
        tvMonthCount = findViewById(R.id.tvMonthCount)
        tvToday = findViewById(R.id.tvToday)
        homeTop = findViewById(R.id.homeTop)
        btnShot = findViewById(R.id.btnShot)
        btnManual = findViewById(R.id.btnManual)
        btnDemo = findViewById(R.id.btnDemo)
        tvOcrStatus = findViewById(R.id.tvOcrStatus)
        listHeader = findViewById(R.id.listHeader)
        tvSectionTitle = findViewById(R.id.tvSectionTitle)
        btnSeeAll = findViewById(R.id.btnSeeAll)
        tvEmpty = findViewById(R.id.tvEmpty)
        rvEntries = findViewById(R.id.rvEntries)
        meSection = findViewById(R.id.meSection)
        scrollHome = findViewById(R.id.scrollHome)
        navHome = findViewById(R.id.navHome)
        navList = findViewById(R.id.navList)
        navMe = findViewById(R.id.navMe)
        undoBar = findViewById(R.id.undoBar)
        tvUndoMessage = findViewById(R.id.tvUndoMessage)
    }

    private fun setupList() {
        adapter = LedgerEntryAdapter(
            onClick = { entry -> openReviewForEdit(entry.id) },
            onLongClick = { entry -> confirmDelete(entry) }
        )
        rvEntries.layoutManager = LinearLayoutManager(this)
        rvEntries.adapter = adapter
    }

    private fun setupActions() {
        btnShot.setOnClickListener {
            pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
        btnDemo.setOnClickListener {
            val bitmap = try {
                BitmapFactory.decodeResource(resources, R.drawable.demo_payment)
            } catch (e: Exception) {
                Log.w(TAG, "sample image failed", e)
                null
            }
            if (bitmap == null) toast("样例图没找到，请用手动记账")
            else runOcr(bitmap, LedgerSource.SAMPLE)
        }
        btnManual.setOnClickListener { showManualDialog() }
        btnSeeAll.setOnClickListener { selectTab(1) }
        navHome.setOnClickListener { selectTab(0) }
        navList.setOnClickListener { selectTab(1) }
        navMe.setOnClickListener { selectTab(2) }
        findViewById<TextView>(R.id.btnUndo).setOnClickListener { undoDelete() }
        findViewById<TextView>(R.id.btnClear).setOnClickListener { confirmClear() }
        findViewById<TextView>(R.id.btnAbout).setOnClickListener { showAbout() }
    }

    private fun selectTab(tab: Int) {
        currentTab = tab
        homeTop.visibility = if (tab == 0) View.VISIBLE else View.GONE
        meSection.visibility = if (tab == 2) View.VISIBLE else View.GONE
        listHeader.visibility = if (tab == 2) View.GONE else View.VISIBLE
        tvSectionTitle.text = if (tab == 1) "全部明细" else "最近明细"
        btnSeeAll.visibility = if (tab == 0) View.VISIBLE else View.GONE

        val selected = ContextCompat.getColor(this, R.color.ys_accent)
        val normal = ContextCompat.getColor(this, R.color.ys_ink_soft)
        navHome.text = if (tab == 0) "●  首页" else "首页"
        navList.text = if (tab == 1) "●  明细" else "明细"
        navMe.text = if (tab == 2) "●  我的" else "我的"
        navHome.setTextColor(if (tab == 0) selected else normal)
        navList.setTextColor(if (tab == 1) selected else normal)
        navMe.setTextColor(if (tab == 2) selected else normal)

        refresh()
        scrollHome.post { scrollHome.scrollTo(0, 0) }
    }

    private fun refresh() {
        val now = System.currentTimeMillis()
        val entries = store.listRecent(200)
        tvDate.text = LedgerFormat.todayHeader(now)
        tvMonthTotal.text = "¥${LedgerMath.formatYuan(store.monthTotalFen(now))}"
        tvMonthCount.text = "共 ${store.monthCount(now)} 笔"
        tvToday.text = "今天 ¥${LedgerMath.formatYuan(store.dayTotalFen(now))}"

        if (currentTab == 2) {
            rvEntries.visibility = View.GONE
            tvEmpty.visibility = View.GONE
            adapter.submit(emptyList())
            return
        }
        rvEntries.visibility = View.VISIBLE
        val visible = if (currentTab == 0) entries.take(5) else entries
        adapter.submit(visible)
        tvEmpty.visibility = if (visible.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun runOcr(bitmap: Bitmap, source: String) {
        setOcrBusy(true, if (source == LedgerSource.SAMPLE) "正在读样例图…" else "正在读这张截图…")
        OfflineOcr.recognize(bitmap) { text ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                setOcrBusy(false)
                when {
                    text.startsWith("OCR 失败") -> toast("这张图没读出来，换一张或手动记一笔")
                    text.isBlank() -> toast("这张图里没看到文字，换一张或手动记一笔")
                    else -> openReviewRaw(text, source)
                }
            }
        }
    }

    private fun setOcrBusy(busy: Boolean, message: String = "") {
        tvOcrStatus.visibility = if (busy) View.VISIBLE else View.GONE
        if (busy) tvOcrStatus.text = message
        btnShot.isEnabled = !busy
        btnDemo.isEnabled = !busy
        btnManual.isEnabled = !busy
        btnShot.alpha = if (busy) 0.65f else 1f
        btnDemo.alpha = if (busy) 0.65f else 1f
        btnManual.alpha = if (busy) 0.65f else 1f
    }

    private fun showManualDialog() {
        val input = EditText(this).apply {
            hint = "比如：午饭 18.5"
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_DONE
            textSize = 16f
            setTextColor(ContextCompat.getColor(context, R.color.ys_ink))
            setHintTextColor(ContextCompat.getColor(context, R.color.ys_mute))
        }
        val helper = TextView(this).apply {
            text = "写一句话就行，金额、分类和时间会先认出来，下一步还能改。"
            textSize = 12f
            setTextColor(ContextCompat.getColor(context, R.color.ys_ink_soft))
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(52, 20, 52, 0)
            addView(helper)
            addView(input, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 14 })
        }
        AlertDialog.Builder(this)
            .setTitle("手动记一笔")
            .setView(container)
            .setPositiveButton("去复核") { _, _ ->
                val raw = input.text.toString().trim()
                if (raw.isBlank()) {
                    toast("先写一句，比如：午饭 18.5")
                } else {
                    openReviewRaw(raw, LedgerSource.MANUAL)
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun openReviewRaw(raw: String, source: String) {
        val intent = Intent(this, ExpenseReviewActivity::class.java).apply {
            putExtra(ExpenseReviewActivity.EXTRA_RAW_TEXT, raw)
            putExtra(ExpenseReviewActivity.EXTRA_SOURCE, source)
            putExtra(ExpenseReviewActivity.EXTRA_NOW, System.currentTimeMillis())
        }
        startActivity(intent)
    }

    private fun openReviewForEdit(id: Long) {
        startActivity(Intent(this, ExpenseReviewActivity::class.java).apply {
            putExtra(ExpenseReviewActivity.EXTRA_ENTRY_ID, id)
        })
    }

    private fun confirmDelete(entry: LedgerEntry) {
        AlertDialog.Builder(this)
            .setTitle("删除这一笔？")
            .setMessage("${entry.merchant} · ¥${LedgerMath.formatYuan(entry.amountFen)}\n删除后可以立刻点「撤销」找回。")
            .setPositiveButton("删除") { _, _ -> performDelete(entry) }
            .setNegativeButton("留着", null)
            .show()
    }

    private fun performDelete(entry: LedgerEntry) {
        if (!store.delete(entry.id)) return
        deletedEntry = entry
        tvUndoMessage.text = "已删除「${entry.merchant}」"
        undoBar?.visibility = View.VISIBLE
        handler.removeCallbacks(hideUndo)
        handler.postDelayed(hideUndo, 5000)
        refresh()
    }

    private fun undoDelete() {
        val entry = deletedEntry ?: return
        try {
            store.restore(entry)
            deletedEntry = null
            handler.removeCallbacks(hideUndo)
            undoBar?.visibility = View.GONE
            refresh()
            toast("已恢复「${entry.merchant}」")
        } catch (e: Exception) {
            Log.w(TAG, "restore failed", e)
            toast("没能恢复，可能已经有一笔相同的账")
        }
    }

    private fun confirmClear() {
        if (store.countAll() == 0) {
            toast("账本已经是空的")
            return
        }
        AlertDialog.Builder(this)
            .setTitle("清空所有账目？")
            .setMessage("只清空一屏三记自己的本地账本，不影响其他应用。清空后不能撤销。")
            .setPositiveButton("清空") { _, _ ->
                store.clearAll()
                deletedEntry = null
                handler.removeCallbacks(hideUndo)
                undoBar?.visibility = View.GONE
                refresh()
                toast("账本已清空")
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showAbout() {
        AlertDialog.Builder(this)
            .setTitle("关于一屏三记")
            .setMessage(
                "一屏三记 0.1.0 雏形\n\n" +
                    "一个独立原型，以 Bellnote 3.22.2 为代码底座，沿用其 MIT 许可。\n\n" +
                    "流程：ML Kit 离线中文 OCR → 规则抽取 → 人工复核 → 本地 SQLite。\n\n" +
                    "截图不离开手机，账本也不上传。"
            )
            .setPositiveButton("知道了", null)
            .show()
    }

    private fun loadScaledBitmap(uri: Uri): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            if (longest <= 0) return null
            var sample = 1
            while (longest / sample > 1800) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        } catch (e: Exception) {
            Log.w(TAG, "could not decode selected image", e)
            null
        }
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    companion object {
        private const val TAG = "LedgerHome"
    }
}

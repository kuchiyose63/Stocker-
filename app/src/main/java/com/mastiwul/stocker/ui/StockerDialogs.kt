package com.mastiwul.stocker.ui

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.AppCompatButton
import androidx.core.content.ContextCompat
import com.mastiwul.stocker.R
import com.mastiwul.stocker.data.StockerRepository
import com.mastiwul.stocker.model.DepositEntry
import com.mastiwul.stocker.model.PartyAccount
import com.mastiwul.stocker.model.PartyType
import com.mastiwul.stocker.model.PickupEntry
import com.mastiwul.stocker.model.ReturnEntry
import com.mastiwul.stocker.model.StockInEntry
import com.mastiwul.stocker.model.StockItem
import com.mastiwul.stocker.model.TransactionLedgerRow
import com.mastiwul.stocker.print.TableExportHelper
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class StockerDialogs(
    private val context: Context,
    private val repo: StockerRepository,
    private val requestPhotoCapture: (prefix: String, onSaved: (String) -> Unit) -> Unit,
    private val onExportExcelRequested: () -> Unit,
    private val onExportJsonRequested: () -> Unit,
    private val onImportFileRequested: () -> Unit,
    private val onPrintReceiptRequested: (TransactionLedgerRow) -> Unit,
    private val onDataChanged: () -> Unit
) {

    private val numFmt = NumberFormat.getNumberInstance(Locale("id", "ID"))

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    private fun todayText(): String =
        SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")).format(Date())

    private fun createFormBody(): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(24, 14, 24, 16)
    }

    private fun label(text: String): TextView = TextView(context).apply {
        this.text = text
        textSize = 12f
        setTypeface(null, Typeface.BOLD)
        setTextColor(Color.parseColor("#1E293B"))
        setPadding(0, 14, 0, 5)
    }

    private fun input(hint: String, prefill: String = "", inputType: Int = InputType.TYPE_CLASS_TEXT): EditText =
        EditText(context).apply {
            this.hint = hint
            setText(prefill)
            this.inputType = inputType
            textSize = 13.5f
            setTextColor(Color.parseColor("#0F172A"))
            background = ContextCompat.getDrawable(context, R.drawable.bg_otomax_input)
            setPadding(24, 18, 24, 18)
        }

    private fun styledSpinner(items: List<String>, selectedIndex: Int = 0): Spinner =
        Spinner(context).apply {
            adapter = ArrayAdapter(
                context,
                android.R.layout.simple_spinner_dropdown_item,
                items
            )
            background = ContextCompat.getDrawable(context, R.drawable.bg_otomax_input)
            setPadding(12, 8, 12, 8)
            if (selectedIndex in items.indices) setSelection(selectedIndex)
        }

    private fun raisedButton(text: String, primary: Boolean = false): AppCompatButton =
        AppCompatButton(context).apply {
            this.text = text
            isAllCaps = false
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(if (primary) Color.WHITE else Color.parseColor("#0F172A"))
            background = ContextCompat.getDrawable(
                context,
                if (primary) R.drawable.bg_otomax_button_primary else R.drawable.bg_otomax_button
            )
            setPadding(24, 14, 24, 14)
            minHeight = 0
            minimumHeight = 0
        }

    private fun sunkenReadout(initialText: String, textColorHex: String = "#0D47A1"): TextView =
        TextView(context).apply {
            text = initialText
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(textColorHex))
            background = ContextCompat.getDrawable(context, R.drawable.bg_otomax_input)
            setPadding(24, 18, 24, 18)
        }

    private fun freshCard(bgHex: String = "#FFFFFF", strokeHex: String = "#CBD5E1"): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                setStroke(2, Color.parseColor(strokeHex))
                cornerRadius = 14f
            }
            setPadding(20, 16, 20, 16)
        }

    private fun badgePill(text: String, bgHex: String, textHex: String): TextView =
        TextView(context).apply {
            this.text = text
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(textHex))
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = 999f
            }
            setPadding(16, 6, 16, 6)
        }

    private fun showOtomaxDialog(
        title: String,
        bannerHint: String,
        bodyContent: LinearLayout,
        primaryBtnText: String? = "Simpan",
        onPrimaryClick: (() -> Boolean)? = null,
        neutralBtnText: String? = null,
        onNeutralClick: (() -> Unit)? = null
    ) {
        val windowRoot = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(context, R.drawable.bg_otomax_window)
        }

        val titleBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#DCE4F0"))
            setPadding(24, 14, 16, 14)
        }
        val tvTitle = TextView(context).apply {
            text = "$title - Stocker"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnCloseX = raisedButton("✕", primary = false).apply {
            setPadding(20, 6, 20, 6)
            textSize = 12f
        }
        titleBar.addView(tvTitle)
        titleBar.addView(btnCloseX)
        windowRoot.addView(titleBar)

        val dividerTop = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 3)
            setBackgroundColor(Color.parseColor("#94A3B8"))
        }
        windowRoot.addView(dividerTop)

        if (bannerHint.isNotBlank()) {
            val tvBanner = TextView(context).apply {
                text = bannerHint
                textSize = 11.5f
                setTextColor(Color.parseColor("#334155"))
                background = ContextCompat.getDrawable(context, R.drawable.bg_otomax_info_banner)
                setPadding(20, 14, 20, 14)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    setMargins(20, 16, 20, 4)
                }
            }
            windowRoot.addView(tvBanner)
        }

        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        scroll.addView(bodyContent)
        windowRoot.addView(scroll)

        val dividerBottom = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 3)
            setBackgroundColor(Color.parseColor("#CBD5E1"))
        }
        windowRoot.addView(dividerBottom)

        val footerBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            setPadding(20, 14, 20, 16)
        }

        val dialog = AlertDialog.Builder(context)
            .setView(windowRoot)
            .create()

        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        btnCloseX.setOnClickListener { dialog.dismiss() }

        if (neutralBtnText != null && onNeutralClick != null) {
            val btnNeutral = raisedButton(neutralBtnText, primary = false).apply {
                setTextColor(Color.parseColor("#0D47A1"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginEnd = 14 }
                setOnClickListener {
                    dialog.dismiss()
                    onNeutralClick()
                }
            }
            footerBar.addView(btnNeutral)
        }

        val btnCancel = raisedButton(if (onPrimaryClick == null) "Tutup" else "Batal", primary = false).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = if (onPrimaryClick != null) 14 else 0 }
            setOnClickListener { dialog.dismiss() }
        }
        footerBar.addView(btnCancel)

        if (primaryBtnText != null && onPrimaryClick != null) {
            val btnSave = raisedButton(primaryBtnText, primary = true).apply {
                setOnClickListener {
                    if (onPrimaryClick()) {
                        dialog.dismiss()
                    }
                }
            }
            footerBar.addView(btnSave)
        }

        windowRoot.addView(footerBar)
        dialog.show()
    }

    private fun attachDatePicker(etDate: EditText, onDatePicked: (() -> Unit)? = null) {
        val cal = Calendar.getInstance()
        val fmt = SimpleDateFormat("dd MMM yyyy", Locale("id", "ID"))
        etDate.setText(fmt.format(cal.time))
        etDate.isFocusable = false
        etDate.isClickable = true
        etDate.setCompoundDrawablesWithIntrinsicBounds(0, 0, android.R.drawable.ic_menu_my_calendar, 0)
        etDate.setOnClickListener {
            DatePickerDialog(
                context,
                { _, year, month, dayOfMonth ->
                    cal.set(year, month, dayOfMonth)
                    etDate.setText(fmt.format(cal.time))
                    onDatePicked?.invoke()
                },
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH),
                cal.get(Calendar.DAY_OF_MONTH)
            ).show()
        }
    }

    private fun addPhotoSelector(
        box: LinearLayout,
        prefix: String,
        onPathChanged: (String) -> Unit
    ) {
        box.addView(label("Foto Dokumentasi (Opsional)"))
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val tvStatus = TextView(context).apply {
            text = "Belum ada foto"
            textSize = 12f
            setTextColor(Color.parseColor("#475569"))
            setPadding(16, 0, 0, 0)
        }
        val btnAttach = raisedButton("Lampirkan Foto", primary = false).apply {
            setOnClickListener {
                requestPhotoCapture(prefix) { savedPath ->
                    if (savedPath.isNotBlank()) {
                        onPathChanged(savedPath)
                        tvStatus.text = "Terlampir ✓"
                        tvStatus.setTextColor(Color.parseColor("#16A34A"))
                    }
                }
            }
        }
        row.addView(btnAttach)
        row.addView(tvStatus)
        box.addView(row)
    }

    // =========================================================================
    // 1. FITUR STOCK OPNAME (SO) GUDANG + EKSPOR LAPORAN JPG / PDF
    // =========================================================================
    fun showStockOpnameDialog() {
        val balances = repo.computeItemBalances()
        if (balances.isEmpty()) {
            Toast.makeText(context, "Belum ada master produk untuk di-opname", Toast.LENGTH_SHORT).show()
            return
        }

        val box = createFormBody()

        val kpiCard = freshCard("#F8FAFC", "#CBD5E1").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 14 }
        }
        val kpiHeaderRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val tvKpiTitle = TextView(context).apply {
            text = "RINGKASAN HASIL OPNAME"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#475569"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val tvBadgeStatus = badgePill("0 ITEM SELISIH", "#DBEAFE", "#1D4ED8")
        kpiHeaderRow.addView(tvKpiTitle)
        kpiHeaderRow.addView(tvBadgeStatus)
        kpiCard.addView(kpiHeaderRow)

        val tvKpiDetail = TextView(context).apply {
            text = "Total Sistem: 0 • Total Fisik: 0 • Selisih Nilai: Rp 0"
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
            setPadding(0, 10, 0, 0)
        }
        kpiCard.addView(tvKpiDetail)
        box.addView(kpiCard)

        box.addView(label("Tanggal Stock Opname"))
        val etDate = input("Pilih tanggal")
        attachDatePicker(etDate)
        box.addView(etDate)

        box.addView(label("Catatan Opname (Opsional)"))
        val etGeneralNote = input("Contoh: Opname rutin akhir pekan")
        box.addView(etGeneralNote)

        val actionStrip = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 14; bottomMargin = 6 }
        }
        val btnResetAll = raisedButton("Samakan Sistem", primary = false).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = 8
            }
        }
        val btnShareJpg = raisedButton("JPG", primary = false).apply {
            setTextColor(Color.parseColor("#0D47A1"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = 8 }
        }
        val btnSharePdf = raisedButton("PDF", primary = false).apply {
            setTextColor(Color.parseColor("#DC2626"))
        }
        actionStrip.addView(btnResetAll)
        actionStrip.addView(btnShareJpg)
        actionStrip.addView(btnSharePdf)
        box.addView(actionStrip)

        box.addView(label("Daftar Produk Gudang (Sesuaikan Stok Fisik Aktual)"))

        val physicalMap = mutableMapOf<String, Int>()
        val diffViews = mutableMapOf<String, TextView>()
        val editViews = mutableMapOf<String, EditText>()
        var isUpdatingProgrammatically = false

        fun refreshOpnameSummary() {
            var totalSys = 0
            var totalPhys = 0
            var changedCount = 0
            var diffValueRp = 0L

            for (b in balances) {
                val phys = physicalMap[b.item.id] ?: b.warehouseStock
                val diff = phys - b.warehouseStock
                totalSys += b.warehouseStock
                totalPhys += phys
                if (diff != 0) {
                    changedCount++
                    diffValueRp += diff * b.item.defaultPrice
                }
                diffViews[b.item.id]?.apply {
                    when {
                        diff > 0 -> {
                            text = "+${numFmt.format(diff)}"
                            setTextColor(Color.parseColor("#16A34A"))
                        }
                        diff < 0 -> {
                            text = numFmt.format(diff)
                            setTextColor(Color.parseColor("#DC2626"))
                        }
                        else -> {
                            text = "0 (Pas)"
                            setTextColor(Color.parseColor("#64748B"))
                        }
                    }
                }
            }

            if (changedCount == 0) {
                tvBadgeStatus.text = "SEMUA COCOK"
                tvBadgeStatus.setTextColor(Color.parseColor("#16A34A"))
                (tvBadgeStatus.background as? GradientDrawable)?.setColor(Color.parseColor("#DCFCE7"))
            } else {
                tvBadgeStatus.text = "$changedCount ITEM SELISIH"
                tvBadgeStatus.setTextColor(Color.parseColor("#B45309"))
                (tvBadgeStatus.background as? GradientDrawable)?.setColor(Color.parseColor("#FEF3C7"))
            }

            val signRp = if (diffValueRp > 0) "+" else if (diffValueRp < 0) "-" else ""
            tvKpiDetail.text =
                "Sistem: ${numFmt.format(totalSys)} • Fisik: ${numFmt.format(totalPhys)} • Selisih: ${signRp}Rp ${numFmt.format(abs(diffValueRp))}"
        }

        for (b in balances) {
            physicalMap[b.item.id] = b.warehouseStock

            val itemCard = freshCard("#FFFFFF", "#E2E8F0").apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = 10 }
            }

            val topRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val tvProdName = TextView(context).apply {
                text = "${b.item.code} • ${b.item.name}"
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#0F172A"))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val tvDiff = TextView(context).apply {
                text = "0 (Pas)"
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#64748B"))
            }
            diffViews[b.item.id] = tvDiff
            topRow.addView(tvProdName)
            topRow.addView(tvDiff)
            itemCard.addView(topRow)

            val controlRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, 10, 0, 0)
            }
            val tvSys = TextView(context).apply {
                text = "Sistem: ${numFmt.format(b.warehouseStock)} ${b.item.baseUnit}"
                textSize = 11.5f
                setTextColor(Color.parseColor("#475569"))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val btnMinus = raisedButton("−", primary = false).apply {
                setPadding(22, 8, 22, 8)
            }
            val etPhys = EditText(context).apply {
                setText(b.warehouseStock.toString())
                inputType = InputType.TYPE_CLASS_NUMBER
                gravity = Gravity.CENTER
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#0F172A"))
                background = ContextCompat.getDrawable(context, R.drawable.bg_otomax_input)
                setPadding(12, 10, 12, 10)
                layoutParams = LinearLayout.LayoutParams(130, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    marginStart = 8
                    marginEnd = 8
                }
            }
            val btnPlus = raisedButton("+", primary = false).apply {
                setPadding(22, 8, 22, 8)
            }

            editViews[b.item.id] = etPhys

            btnMinus.setOnClickListener {
                val cur = (physicalMap[b.item.id] ?: 0).coerceAtLeast(1)
                val next = cur - 1
                physicalMap[b.item.id] = next
                isUpdatingProgrammatically = true
                etPhys.setText(next.toString())
                isUpdatingProgrammatically = false
                refreshOpnameSummary()
            }

            btnPlus.setOnClickListener {
                val cur = (physicalMap[b.item.id] ?: 0)
                val next = cur + 1
                physicalMap[b.item.id] = next
                isUpdatingProgrammatically = true
                etPhys.setText(next.toString())
                isUpdatingProgrammatically = false
                refreshOpnameSummary()
            }

            etPhys.addTextChangedListener(SimpleTextWatcher {
                if (isUpdatingProgrammatically) return@SimpleTextWatcher
                val v = etPhys.text.toString().toIntOrNull() ?: 0
                physicalMap[b.item.id] = v
                refreshOpnameSummary()
            })

            controlRow.addView(tvSys)
            controlRow.addView(btnMinus)
            controlRow.addView(etPhys)
            controlRow.addView(btnPlus)
            itemCard.addView(controlRow)

            box.addView(itemCard)
        }

        refreshOpnameSummary()

        btnResetAll.setOnClickListener {
            isUpdatingProgrammatically = true
            for (b in balances) {
                physicalMap[b.item.id] = b.warehouseStock
                editViews[b.item.id]?.setText(b.warehouseStock.toString())
            }
            isUpdatingProgrammatically = false
            refreshOpnameSummary()
            Toast.makeText(context, "Stok fisik disamakan dengan sistem", Toast.LENGTH_SHORT).show()
        }

        fun exportOpnameReport(asPdf: Boolean) {
            val cols = listOf(
                OtomaxGridAdapter.ColumnSpec("Kode", 76, Gravity.START or Gravity.CENTER_VERTICAL),
                OtomaxGridAdapter.ColumnSpec("Nama Produk", 164, Gravity.START or Gravity.CENTER_VERTICAL),
                OtomaxGridAdapter.ColumnSpec("Sistem", 74, Gravity.END or Gravity.CENTER_VERTICAL),
                OtomaxGridAdapter.ColumnSpec("Fisik", 74, Gravity.END or Gravity.CENTER_VERTICAL),
                OtomaxGridAdapter.ColumnSpec("Selisih", 74, Gravity.END or Gravity.CENTER_VERTICAL),
                OtomaxGridAdapter.ColumnSpec("Nilai Selisih", 108, Gravity.END or Gravity.CENTER_VERTICAL)
            )
            val rows = balances.map { b ->
                val phys = physicalMap[b.item.id] ?: b.warehouseStock
                val diff = phys - b.warehouseStock
                val diffRp = diff * b.item.defaultPrice
                val diffStr = when {
                    diff > 0 -> "+${numFmt.format(diff)}"
                    diff < 0 -> numFmt.format(diff)
                    else -> "0"
                }
                val diffColor = when {
                    diff > 0 -> Color.parseColor("#16A34A")
                    diff < 0 -> Color.parseColor("#DC2626")
                    else -> Color.parseColor("#475569")
                }
                val rpStr = when {
                    diffRp > 0 -> "+Rp ${numFmt.format(diffRp)}"
                    diffRp < 0 -> "-Rp ${numFmt.format(abs(diffRp))}"
                    else -> "Rp 0"
                }
                OtomaxGridAdapter.GridRow(
                    cells = listOf(
                        b.item.code,
                        b.item.name,
                        numFmt.format(b.warehouseStock),
                        numFmt.format(phys),
                        diffStr,
                        rpStr
                    ),
                    textColors = listOf(
                        Color.parseColor("#0F172A"),
                        Color.parseColor("#0F172A"),
                        Color.parseColor("#475569"),
                        Color.parseColor("#0D47A1"),
                        diffColor,
                        diffColor
                    )
                )
            }
            val dateVal = etDate.text.toString().trim().ifBlank { todayText() }
            val sub = "Tgl SO: $dateVal • ${tvKpiDetail.text}"
            if (asPdf) {
                TableExportHelper.exportAndSharePdf(context, "Laporan Stock Opname Gudang", sub, cols, rows)
            } else {
                TableExportHelper.exportAndShareJpg(context, "Laporan Stock Opname Gudang", sub, cols, rows)
            }
        }

        btnShareJpg.setOnClickListener { exportOpnameReport(asPdf = false) }
        btnSharePdf.setOnClickListener { exportOpnameReport(asPdf = true) }

        showOtomaxDialog(
            title = "Stock Opname (SO) Gudang",
            bannerHint = "- Sesuaikan jumlah fisik aktual tiap produk di gudang.\n- Simpan akan mencatat mutasi [OPNAME] otomatis, atau ekspor laporan SO ke JPG/PDF.",
            bodyContent = box,
            primaryBtnText = "Simpan Penyesuaian",
            onPrimaryClick = {
                val dateVal = etDate.text.toString().trim().ifBlank { todayText() }
                val adjustments = balances.map { b ->
                    Triple(b.item, b.warehouseStock, physicalMap[b.item.id] ?: b.warehouseStock)
                }
                val adjustedCount = repo.recordStockOpnameAdjustments(
                    date = dateVal,
                    adjustments = adjustments,
                    generalNote = etGeneralNote.text.toString().trim()
                )
                if (adjustedCount == 0) {
                    Toast.makeText(context, "Tidak ada selisih stok untuk disimpan", Toast.LENGTH_SHORT).show()
                    false
                } else {
                    onDataChanged()
                    Toast.makeText(context, "$adjustedCount produk berhasil disesuaikan stoknya", Toast.LENGTH_LONG).show()
                    true
                }
            }
        )
    }

    // =========================================================================
    // 2. FITUR KALKULATOR PECAHAN & TUTUP BUKU KAS + EKSPOR LAPORAN JPG / PDF
    // =========================================================================
    fun showCashCalculatorDialog() {
        val box = createFormBody()

        val kpiCard = freshCard("#F8FAFC", "#CBD5E1").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        val topKpiRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val tvKpiTitle = TextView(context).apply {
            text = "TOTAL UANG FISIK DI TANGAN"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#475569"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val tvMatchBadge = badgePill("BELUM DIHITUNG", "#E2E8F0", "#475569")
        topKpiRow.addView(tvKpiTitle)
        topKpiRow.addView(tvMatchBadge)
        kpiCard.addView(topKpiRow)

        val tvGrandCash = TextView(context).apply {
            text = "Rp 0"
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0D47A1"))
            setPadding(0, dp(4), 0, dp(4))
        }
        kpiCard.addView(tvGrandCash)

        val tvCompareSystem = TextView(context).apply {
            text = "Setoran Sistem: Rp 0 • Selisih: Rp 0"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#334155"))
        }
        kpiCard.addView(tvCompareSystem)
        box.addView(kpiCard)

        box.addView(label("Tanggal Tutup Buku (Pembanding Setoran Aplikasi)"))
        val etDate = input("Pilih tanggal")
        box.addView(etDate)

        box.addView(label("Tambahan Transfer / Non-Tunai Hari Ini (Rp)"))
        val etTransfer = input("0", "0", InputType.TYPE_CLASS_NUMBER)
        box.addView(etTransfer)

        val actionStrip = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10); bottomMargin = dp(4) }
        }
        val btnResetCash = raisedButton("Reset Hitungan", primary = false).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
        }
        val btnShareJpg = raisedButton("JPG", primary = false).apply {
            setTextColor(Color.parseColor("#0D47A1"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(6) }
        }
        val btnSharePdf = raisedButton("PDF", primary = false).apply {
            setTextColor(Color.parseColor("#DC2626"))
        }
        actionStrip.addView(btnResetCash)
        actionStrip.addView(btnShareJpg)
        actionStrip.addView(btnSharePdf)
        box.addView(actionStrip)

        box.addView(label("Rincian Pecahan Uang Kertas & Koin"))

        val denoms = listOf(100000L, 50000L, 20000L, 10000L, 5000L, 2000L, 1000L, 500L)
        val qtyMap = mutableMapOf<Long, Int>()
        val subTotalViews = mutableMapOf<Long, TextView>()
        val qtyEditViews = mutableMapOf<Long, EditText>()
        var isUpdatingProgrammatically = false

        fun recalculateCash() {
            var cashPhysical = 0L
            for (d in denoms) {
                val q = qtyMap[d] ?: 0
                val sub = d * q
                cashPhysical += sub
                subTotalViews[d]?.text = "Rp ${numFmt.format(sub)}"
            }
            val transferVal = etTransfer.text.toString().toLongOrNull() ?: 0L
            val totalActual = cashPhysical + transferVal

            val dateStr = etDate.text.toString().trim().ifBlank { todayText() }
            val systemDeposit = repo.getTodayDepositTotal(dateStr)
            val diff = totalActual - systemDeposit

            tvGrandCash.text = "Rp ${numFmt.format(totalActual)}"
            val diffSign = if (diff > 0) "+" else if (diff < 0) "-" else ""
            tvCompareSystem.text =
                "Tunai: Rp ${numFmt.format(cashPhysical)} | Sistem ($dateStr): Rp ${numFmt.format(systemDeposit)} | Selisih: ${diffSign}Rp ${numFmt.format(abs(diff))}"

            when {
                totalActual == 0L && systemDeposit == 0L -> {
                    tvMatchBadge.text = "SIAP HITUNG"
                    tvMatchBadge.setTextColor(Color.parseColor("#475569"))
                    (tvMatchBadge.background as? GradientDrawable)?.setColor(Color.parseColor("#E2E8F0"))
                }
                diff == 0L -> {
                    tvMatchBadge.text = "KLOP / PAS ✓"
                    tvMatchBadge.setTextColor(Color.parseColor("#16A34A"))
                    (tvMatchBadge.background as? GradientDrawable)?.setColor(Color.parseColor("#DCFCE7"))
                }
                diff > 0L -> {
                    tvMatchBadge.text = "LEBIH +Rp ${numFmt.format(diff)}"
                    tvMatchBadge.setTextColor(Color.parseColor("#1D4ED8"))
                    (tvMatchBadge.background as? GradientDrawable)?.setColor(Color.parseColor("#DBEAFE"))
                }
                else -> {
                    tvMatchBadge.text = "KURANG -Rp ${numFmt.format(abs(diff))}"
                    tvMatchBadge.setTextColor(Color.parseColor("#DC2626"))
                    (tvMatchBadge.background as? GradientDrawable)?.setColor(Color.parseColor("#FEE2E2"))
                }
            }
        }

        attachDatePicker(etDate) { recalculateCash() }
        etTransfer.addTextChangedListener(SimpleTextWatcher { recalculateCash() })

        for (d in denoms) {
            qtyMap[d] = 0

            val rowCard = freshCard("#FFFFFF", "#E2E8F0").apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(6) }
                setPadding(dp(10), dp(8), dp(10), dp(8))
            }

            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val tvDenom = TextView(context).apply {
                text = "Rp ${numFmt.format(d)}"
                textSize = 12.5f
                maxLines = 1
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#0F172A"))
                layoutParams = LinearLayout.LayoutParams(dp(82), LinearLayout.LayoutParams.WRAP_CONTENT)
            }

            val btnMinus = raisedButton("−", primary = false).apply {
                minWidth = 0
                minimumWidth = 0
                setPadding(dp(10), dp(4), dp(10), dp(4))
                layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
            }
            val etQty = EditText(context).apply {
                setText("0")
                inputType = InputType.TYPE_CLASS_NUMBER
                gravity = Gravity.CENTER
                textSize = 12.5f
                maxLines = 1
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#0F172A"))
                background = ContextCompat.getDrawable(context, R.drawable.bg_otomax_input)
                setPadding(dp(4), dp(4), dp(4), dp(4))
                layoutParams = LinearLayout.LayoutParams(dp(46), dp(34)).apply {
                    marginStart = dp(4)
                    marginEnd = dp(4)
                }
            }
            val btnPlus = raisedButton("+", primary = false).apply {
                minWidth = 0
                minimumWidth = 0
                setPadding(dp(10), dp(4), dp(10), dp(4))
                layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
            }

            val tvSub = TextView(context).apply {
                text = "Rp 0"
                textSize = 12f
                maxLines = 1
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#16A34A"))
                gravity = Gravity.END or Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(6)
                }
            }

            qtyEditViews[d] = etQty
            subTotalViews[d] = tvSub

            btnMinus.setOnClickListener {
                val cur = (qtyMap[d] ?: 0).coerceAtLeast(1)
                val next = cur - 1
                qtyMap[d] = next
                isUpdatingProgrammatically = true
                etQty.setText(next.toString())
                isUpdatingProgrammatically = false
                recalculateCash()
            }

            btnPlus.setOnClickListener {
                val cur = qtyMap[d] ?: 0
                val next = cur + 1
                qtyMap[d] = next
                isUpdatingProgrammatically = true
                etQty.setText(next.toString())
                isUpdatingProgrammatically = false
                recalculateCash()
            }

            etQty.addTextChangedListener(SimpleTextWatcher {
                if (isUpdatingProgrammatically) return@SimpleTextWatcher
                val v = etQty.text.toString().toIntOrNull() ?: 0
                qtyMap[d] = v
                recalculateCash()
            })

            row.addView(tvDenom)
            row.addView(btnMinus)
            row.addView(etQty)
            row.addView(btnPlus)
            row.addView(tvSub)
            rowCard.addView(row)
            box.addView(rowCard)
        }

        recalculateCash()

        btnResetCash.setOnClickListener {
            isUpdatingProgrammatically = true
            for (d in denoms) {
                qtyMap[d] = 0
                qtyEditViews[d]?.setText("0")
            }
            etTransfer.setText("0")
            isUpdatingProgrammatically = false
            recalculateCash()
            Toast.makeText(context, "Hitungan kas di-reset ke 0", Toast.LENGTH_SHORT).show()
        }

        fun exportCashReport(asPdf: Boolean) {
            val cols = listOf(
                OtomaxGridAdapter.ColumnSpec("Pecahan / Keterangan", 180, Gravity.START or Gravity.CENTER_VERTICAL),
                OtomaxGridAdapter.ColumnSpec("Jumlah", 90, Gravity.END or Gravity.CENTER_VERTICAL),
                OtomaxGridAdapter.ColumnSpec("Subtotal (Rp)", 150, Gravity.END or Gravity.CENTER_VERTICAL)
            )
            val rows = mutableListOf<OtomaxGridAdapter.GridRow>()
            var cashPhysical = 0L
            for (d in denoms) {
                val q = qtyMap[d] ?: 0
                val sub = d * q
                cashPhysical += sub
                rows.add(
                    OtomaxGridAdapter.GridRow(
                        cells = listOf(
                            "Pecahan Rp ${numFmt.format(d)}",
                            "${numFmt.format(q)} lbr/kpg",
                            "Rp ${numFmt.format(sub)}"
                        )
                    )
                )
            }
            val transferVal = etTransfer.text.toString().toLongOrNull() ?: 0L
            val totalActual = cashPhysical + transferVal
            val dateStr = etDate.text.toString().trim().ifBlank { todayText() }
            val systemDeposit = repo.getTodayDepositTotal(dateStr)
            val diff = totalActual - systemDeposit

            rows.add(
                OtomaxGridAdapter.GridRow(
                    cells = listOf("Transfer / Non-Tunai", "-", "Rp ${numFmt.format(transferVal)}"),
                    textColors = listOf(Color.parseColor("#0F172A"), Color.parseColor("#64748B"), Color.parseColor("#0D47A1"))
                )
            )
            rows.add(
                OtomaxGridAdapter.GridRow(
                    cells = listOf("TOTAL FISIK + TRANSFER", "-", "Rp ${numFmt.format(totalActual)}"),
                    textColors = listOf(Color.parseColor("#0D47A1"), Color.parseColor("#64748B"), Color.parseColor("#0D47A1"))
                )
            )
            rows.add(
                OtomaxGridAdapter.GridRow(
                    cells = listOf("SETORAN SISTEM ($dateStr)", "-", "Rp ${numFmt.format(systemDeposit)}"),
                    textColors = listOf(Color.parseColor("#334155"), Color.parseColor("#64748B"), Color.parseColor("#334155"))
                )
            )
            val diffSign = if (diff > 0) "+" else if (diff < 0) "-" else ""
            val diffColor = when {
                diff == 0L -> Color.parseColor("#16A34A")
                diff > 0L -> Color.parseColor("#1D4ED8")
                else -> Color.parseColor("#DC2626")
            }
            rows.add(
                OtomaxGridAdapter.GridRow(
                    cells = listOf("SELISIH KAS (${tvMatchBadge.text})", "-", "${diffSign}Rp ${numFmt.format(abs(diff))}"),
                    textColors = listOf(diffColor, Color.parseColor("#64748B"), diffColor)
                )
            )

            val sub = "Tgl: $dateStr • Status: ${tvMatchBadge.text}"
            if (asPdf) {
                TableExportHelper.exportAndSharePdf(context, "Laporan Tutup Buku Kas Stocker", sub, cols, rows)
            } else {
                TableExportHelper.exportAndShareJpg(context, "Laporan Tutup Buku Kas Stocker", sub, cols, rows)
            }
        }

        btnShareJpg.setOnClickListener { exportCashReport(asPdf = false) }
        btnSharePdf.setOnClickListener { exportCashReport(asPdf = true) }

        showOtomaxDialog(
            title = "Kalkulator Pecahan & Tutup Buku",
            bannerHint = "- Hitung lembar uang fisik & cocokkan otomatis dengan total setoran tanggal terpilih.\n- Ketuk JPG atau PDF untuk menyimpan/membagikan laporan tutup buku.",
            bodyContent = box,
            primaryBtnText = null,
            onPrimaryClick = null
        )
    }

    // =========================================================================
    // 3. FITUR ABSENSI (ABS) — TABEL CEKLIS, DATEPICKER HIJAU & SHARE IMAGE
    // =========================================================================
    fun showAttendanceDialog() {
        val prefs = context.getSharedPreferences("stocker_absensi_prefs", Context.MODE_PRIVATE)
        val defaultNames = listOf(
            "RAPI", "YOPI", "DAYAT", "YONO", "ZAI",
            "AGUS", "TRI", "RAMLI", "ADI", "BABEH",
            "HERU", "TATANG", "AZIZ", "EKO", "GHANI"
        )

        fun loadNames(): MutableList<String> {
            val raw = prefs.getString("names", null) ?: return defaultNames.toMutableList()
            return runCatching {
                val arr = JSONArray(raw)
                MutableList(arr.length()) { arr.getString(it) }
            }.getOrDefault(defaultNames.toMutableList())
        }

        data class AbsRow(var date: String, val marks: MutableMap<String, Int>)

        fun loadRows(): MutableList<AbsRow> {
            val raw = prefs.getString("rows", null)
            if (raw.isNullOrBlank()) {
                return MutableList(5) { AbsRow("", mutableMapOf()) }
            }
            return runCatching {
                val arr = JSONArray(raw)
                val list = mutableListOf<AbsRow>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val date = obj.optString("date", "")
                    val mObj = obj.optJSONObject("marks") ?: JSONObject()
                    val map = mutableMapOf<String, Int>()
                    mObj.keys().forEach { k -> map[k] = mObj.optInt(k, 0) }
                    list.add(AbsRow(date, map))
                }
                list
            }.getOrDefault(MutableList(5) { AbsRow("", mutableMapOf()) })
        }

        val names = loadNames()
        val absRows = loadRows()

        fun saveAll() {
            val nArr = JSONArray()
            names.forEach { nArr.put(it) }

            val rArr = JSONArray()
            absRows.forEach { r ->
                val mObj = JSONObject()
                r.marks.forEach { (k, v) -> if (v != 0) mObj.put(k, v) }
                rArr.put(JSONObject().apply {
                    put("date", r.date)
                    put("marks", mObj)
                })
            }
            prefs.edit()
                .putString("names", nArr.toString())
                .putString("rows", rArr.toString())
                .apply()
        }

        val box = createFormBody()

        val actionStrip = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        val btnAddRow = raisedButton("+ Tgl", primary = true).apply {
            minWidth = 0
            setPadding(dp(10), dp(6), dp(10), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(6) }
        }
        val btnAddName = raisedButton("+ Nama", primary = false).apply {
            minWidth = 0
            setPadding(dp(10), dp(6), dp(10), dp(6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(6) }
        }
        val btnShareJpg = raisedButton("Share Image", primary = false).apply {
            minWidth = 0
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setTextColor(Color.parseColor("#0D47A1"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(6) }
        }
        val btnSharePdf = raisedButton("PDF", primary = false).apply {
            minWidth = 0
            setPadding(dp(10), dp(6), dp(10), dp(6))
            setTextColor(Color.parseColor("#DC2626"))
        }
        actionStrip.addView(btnAddRow)
        actionStrip.addView(btnAddName)
        actionStrip.addView(btnShareJpg)
        actionStrip.addView(btnSharePdf)
        box.addView(actionStrip)

        val hScroll = HorizontalScrollView(context).apply {
            isFillViewport = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val tableContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                setStroke(2, Color.parseColor("#94A3B8"))
                cornerRadius = 8f
            }
        }
        hScroll.addView(tableContainer)
        box.addView(hScroll)

        box.addView(label("Note / Keterangan (tampil di sebelah kanan gambar)"))
        val savedNote = prefs.getString("abs_note", "") ?: ""
        val etAbsNote = input("Contoh: Rekap mingguan shift pagi", savedNote).apply {
            maxLines = 3
            addTextChangedListener(SimpleTextWatcher {
                prefs.edit().putString("abs_note", text.toString()).apply()
            })
        }
        box.addView(etAbsNote)

        val bottomStrip = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        val btnRemoveLastRow = raisedButton("Hapus Tgl Terakhir", primary = false).apply {
            setTextColor(Color.parseColor("#DC2626"))
        }
        bottomStrip.addView(btnRemoveLastRow)
        box.addView(bottomStrip)

        val dateColW = dp(68)
        val cellColW = dp(62)
        val cellH = dp(38)
        val shortFmt = SimpleDateFormat("dd-MM", Locale("id", "ID"))

        fun cellBg(colorHex: String): GradientDrawable = GradientDrawable().apply {
            setColor(Color.parseColor(colorHex))
            setStroke(1, Color.parseColor("#CBD5E1"))
        }

        fun openGreenDatePicker(onPicked: (String) -> Unit) {
            val cal = Calendar.getInstance()
            val themeRes = context.resources.getIdentifier(
                "StockerGreenDatePicker",
                "style",
                context.packageName
            )
            val dlg = if (themeRes != 0) {
                DatePickerDialog(
                    context,
                    themeRes,
                    { _, year, month, day ->
                        cal.set(year, month, day)
                        onPicked(shortFmt.format(cal.time))
                    },
                    cal.get(Calendar.YEAR),
                    cal.get(Calendar.MONTH),
                    cal.get(Calendar.DAY_OF_MONTH)
                )
            } else {
                DatePickerDialog(
                    context,
                    { _, year, month, day ->
                        cal.set(year, month, day)
                        onPicked(shortFmt.format(cal.time))
                    },
                    cal.get(Calendar.YEAR),
                    cal.get(Calendar.MONTH),
                    cal.get(Calendar.DAY_OF_MONTH)
                )
            }
            dlg.show()
            dlg.getButton(AlertDialog.BUTTON_POSITIVE)?.setTextColor(Color.parseColor("#16A34A"))
            dlg.getButton(AlertDialog.BUTTON_NEGATIVE)?.setTextColor(Color.parseColor("#475569"))
        }

        fun renderTable() {
            tableContainer.removeAllViews()

            // Header: NAMA | Tgl 1 | Tgl 2 | ...
            val headerRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            headerRow.addView(TextView(context).apply {
                text = "NAMA"
                textSize = 11f
                maxLines = 1
                isSingleLine = true
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#0F172A"))
                gravity = Gravity.CENTER_VERTICAL or Gravity.START
                setPadding(dp(10), 0, dp(6), 0)
                background = cellBg("#DCE4F0")
                layoutParams = LinearLayout.LayoutParams(dp(86), dp(38))
            })
            absRows.forEach { rowData ->
                val tvDateHeader = TextView(context).apply {
                    text = if (rowData.date.isBlank()) "—" else rowData.date
                    textSize = 11f
                    maxLines = 1
                    isSingleLine = true
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(
                        if (rowData.date.isBlank()) Color.parseColor("#64748B")
                        else Color.parseColor("#0D47A1")
                    )
                    gravity = Gravity.CENTER
                    background = cellBg("#DCE4F0")
                    layoutParams = LinearLayout.LayoutParams(dateColW, dp(38))
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        openGreenDatePicker { pickedDate ->
                            rowData.date = pickedDate
                            text = pickedDate
                            setTextColor(Color.parseColor("#0D47A1"))
                            saveAll()
                        }
                    }
                }
                headerRow.addView(tvDateHeader)
            }
            tableContainer.addView(headerRow)

            // Baris memanjang ke bawah per Nama
            names.forEachIndexed { nIdx, name ->
                val rowView = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                }
                val bgHex = if (nIdx % 2 == 0) "#FFFFFF" else "#F8FAFC"

                rowView.addView(TextView(context).apply {
                    text = name
                    textSize = 11.5f
                    maxLines = 1
                    isSingleLine = true
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.parseColor("#0F172A"))
                    gravity = Gravity.CENTER_VERTICAL or Gravity.START
                    setPadding(dp(10), 0, dp(6), 0)
                    background = cellBg(bgHex)
                    layoutParams = LinearLayout.LayoutParams(dp(86), cellH)
                })

                absRows.forEach { rowData ->
                    val status = rowData.marks[name] ?: 0
                    val tvCell = TextView(context).apply {
                        text = when (status) {
                            1 -> "✓"
                            2 -> "✕"
                            else -> ""
                        }
                        textSize = 14.5f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(
                            when (status) {
                                1 -> Color.parseColor("#16A34A")
                                2 -> Color.parseColor("#DC2626")
                                else -> Color.parseColor("#64748B")
                            }
                        )
                        gravity = Gravity.CENTER
                        background = cellBg(bgHex)
                        layoutParams = LinearLayout.LayoutParams(dateColW, cellH)
                        isClickable = true
                        isFocusable = true
                        setOnClickListener {
                            val next = ((rowData.marks[name] ?: 0) + 1) % 3
                            rowData.marks[name] = next
                            text = when (next) {
                                1 -> "✓"
                                2 -> "✕"
                                else -> ""
                            }
                            setTextColor(
                                when (next) {
                                    1 -> Color.parseColor("#16A34A")
                                    2 -> Color.parseColor("#DC2626")
                                    else -> Color.parseColor("#64748B")
                                }
                            )
                            saveAll()
                        }
                    }
                    rowView.addView(tvCell)
                }
                tableContainer.addView(rowView)
            }
        }

        renderTable()

        btnAddRow.setOnClickListener {
            absRows.add(AbsRow("", mutableMapOf()))
            saveAll()
            renderTable()
        }

        btnRemoveLastRow.setOnClickListener {
            if (absRows.isNotEmpty()) {
                absRows.removeAt(absRows.lastIndex)
                saveAll()
                renderTable()
            }
        }

        btnAddName.setOnClickListener {
            val etNewName = input("Contoh: BUDI")
            AlertDialog.Builder(context)
                .setTitle("Tambah Nama Absensi")
                .setView(etNewName)
                .setPositiveButton("Tambah") { _, _ ->
                    val clean = etNewName.text.toString().trim().uppercase(Locale.getDefault())
                    if (clean.isNotBlank() && !names.contains(clean)) {
                        names.add(clean)
                        saveAll()
                        renderTable()
                    }
                }
                .setNegativeButton("Batal", null)
                .show()
        }

        fun exportAttendance(asPdf: Boolean) {
            val cols = mutableListOf(
                OtomaxGridAdapter.ColumnSpec("NAMA", 96, Gravity.START or Gravity.CENTER_VERTICAL)
            )
            absRows.forEach { r ->
                cols.add(OtomaxGridAdapter.ColumnSpec(r.date.ifBlank { "-" }, 68, Gravity.CENTER))
            }
            val rows = names.map { n ->
                val cells = mutableListOf(n)
                val colors = mutableListOf(Color.parseColor("#0F172A"))
                absRows.forEach { r ->
                    when (r.marks[n] ?: 0) {
                        1 -> {
                            cells.add("✓")
                            colors.add(Color.parseColor("#16A34A"))
                        }
                        2 -> {
                            cells.add("✕")
                            colors.add(Color.parseColor("#DC2626"))
                        }
                        else -> {
                            cells.add("")
                            colors.add(Color.parseColor("#64748B"))
                        }
                    }
                }
                OtomaxGridAdapter.GridRow(cells = cells, textColors = colors)
            }
            val customNote = etAbsNote.text.toString().trim()
            val sideNotes = mutableListOf(
                "✓  = Hadir",
                "✕  = Tidak Hadir",
                "-   = Belum diisi"
            )
            if (customNote.isNotBlank()) {
                sideNotes.add("")
                sideNotes.add("Catatan:")
                sideNotes.add(customNote)
            }
            val sub = "Total Nama: ${names.size} • Total Tgl: ${absRows.size}"
            if (asPdf) {
                TableExportHelper.exportAndSharePdf(
                    context,
                    "LAPORAN ABSENSI",
                    sub,
                    cols,
                    rows,
                    chooserTitle = "Bagikan Absensi PDF",
                    sideNoteTitle = "KETERANGAN",
                    sideNoteLines = sideNotes
                )
            } else {
                TableExportHelper.exportAndShareJpg(
                    context,
                    "LAPORAN ABSENSI",
                    sub,
                    cols,
                    rows,
                    chooserTitle = "Bagikan Gambar Absensi",
                    sideNoteTitle = "KETERANGAN",
                    sideNoteLines = sideNotes
                )
            }
        }

        btnShareJpg.setOnClickListener { exportAttendance(asPdf = false) }
        btnSharePdf.setOnClickListener { exportAttendance(asPdf = true) }

        showOtomaxDialog(
            title = "Absensi (ABS)",
            bannerHint = "- Ketuk header tanggal (—) di bagian atas untuk memilih tanggal dari kalender.\n- Ketuk kotak di samping nama untuk ganti status: Kosong → ✓ → ✕ (tersimpan otomatis).",
            bodyContent = box,
            primaryBtnText = null,
            onPrimaryClick = null
        )
    }

    fun showPickupDialog(preselectedPartyId: String? = null, preselectedItemId: String? = null) {
        if (repo.parties.isEmpty() || repo.items.isEmpty()) {
            Toast.makeText(context, "Isi Master Produk & Reseller terlebih dahulu", Toast.LENGTH_SHORT).show()
            return
        }

        val box = createFormBody()
        var photoPath = ""

        box.addView(label("Tanggal Pengambilan (Ketuk untuk Kalender)"))
        val etDate = input("Pilih tanggal")
        attachDatePicker(etDate)
        box.addView(etDate)

        box.addView(label("Reseller / Pelanggan"))
        val partyIdx = repo.parties.indexOfFirst { it.id == preselectedPartyId }.coerceAtLeast(0)
        val spParty = styledSpinner(
            repo.parties.map { "${it.code} - ${it.name}" },
            partyIdx
        )
        box.addView(spParty)

        box.addView(label("Pilih Produk"))
        val itemBalances = repo.computeItemBalances()
        val itemIdx = repo.items.indexOfFirst { it.id == preselectedItemId }.coerceAtLeast(0)
        val spItem = styledSpinner(
            itemBalances.map { "${it.item.code} - ${it.item.name} (Gudang: ${numFmt.format(it.warehouseStock)} ${it.item.baseUnit})" },
            itemIdx
        )
        box.addView(spItem)

        val tvPackLabel = label("Jumlah Kemasan (Lusin / Box)")
        box.addView(tvPackLabel)
        val etPack = input("0", "", InputType.TYPE_CLASS_NUMBER)
        box.addView(etPack)

        val tvBaseLabel = label("Tambahan Satuan Dasar (Pcs / Unit)")
        box.addView(tvBaseLabel)
        val etBase = input("0", "", InputType.TYPE_CLASS_NUMBER)
        box.addView(etBase)

        box.addView(label("Harga Satuan (Rp)"))
        val initialItem = repo.items.getOrNull(spItem.selectedItemPosition) ?: repo.items.first()
        val etPrice = input("Harga satuan", initialItem.defaultPrice.toString(), InputType.TYPE_CLASS_NUMBER)
        box.addView(etPrice)

        box.addView(label("Ringkasan Tagihan Otomatis"))
        val tvPreview = sunkenReadout("Total Ambil: 0 • Tagihan: Rp 0")
        box.addView(tvPreview)

        box.addView(label("Catatan (Opsional)"))
        val etNote = input("Keterangan pengambilan")
        box.addView(etNote)

        addPhotoSelector(box, "ambil") { photoPath = it }

        fun updatePreview() {
            val item = repo.items.getOrNull(spItem.selectedItemPosition) ?: return
            tvPackLabel.text = "Jumlah ${item.packUnit} (1 ${item.packUnit} = ${item.unitsPerPack} ${item.baseUnit})"
            tvBaseLabel.text = "Tambahan ${item.baseUnit} langsung"
            val qPack = etPack.text.toString().toIntOrNull() ?: 0
            val qBase = etBase.text.toString().toIntOrNull() ?: 0
            val totalUnits = (qPack * item.unitsPerPack) + qBase
            val price = etPrice.text.toString().toLongOrNull() ?: 0L
            val totalBill = totalUnits * price
            tvPreview.text = "Total Ambil: ${numFmt.format(totalUnits)} ${item.baseUnit}  |  Rp ${numFmt.format(totalBill)}"
        }

        updatePreview()

        spItem.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                val item = repo.items.getOrNull(pos) ?: return
                etPrice.setText(item.defaultPrice.toString())
                updatePreview()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        val watcher = SimpleTextWatcher { updatePreview() }
        etPack.addTextChangedListener(watcher)
        etBase.addTextChangedListener(watcher)
        etPrice.addTextChangedListener(watcher)

        showOtomaxDialog(
            title = "Catat Pengambilan Barang",
            bannerHint = "- Gunakan form ini untuk mencatat barang keluar ke reseller/pelanggan.\n- Setelah disimpan, struk pengambilan dapat langsung dicetak atau dikirim PDF.",
            bodyContent = box,
            primaryBtnText = "Simpan",
            onPrimaryClick = {
                val party = repo.parties[spParty.selectedItemPosition]
                val item = repo.items[spItem.selectedItemPosition]
                val qPack = etPack.text.toString().toIntOrNull() ?: 0
                val qBaseExtra = etBase.text.toString().toIntOrNull() ?: 0
                val totalUnits = (qPack * item.unitsPerPack) + qBaseExtra
                val price = etPrice.text.toString().toLongOrNull() ?: 0L

                if (totalUnits <= 0) {
                    Toast.makeText(context, "Jumlah pengambilan harus lebih dari 0", Toast.LENGTH_SHORT).show()
                    false
                } else {
                    val newId = repo.newId("PK")
                    repo.pickups.add(
                        PickupEntry(
                            id = newId,
                            date = etDate.text.toString().trim().ifBlank { todayText() },
                            partyId = party.id,
                            itemId = item.id,
                            qtyPack = qPack,
                            qtyBase = totalUnits,
                            unitPrice = price,
                            totalBill = totalUnits * price,
                            note = etNote.text.toString().trim(),
                            photoPath = photoPath
                        )
                    )
                    repo.save()
                    onDataChanged()
                    Toast.makeText(context, "Pengambilan tersimpan", Toast.LENGTH_SHORT).show()
                    repo.computeTransactionLedger().find { it.entryId == newId }?.let { savedRow ->
                        onPrintReceiptRequested(savedRow)
                    }
                    true
                }
            }
        )
    }

    fun showDepositDialog(preselectedPartyId: String? = null) {
        if (repo.parties.isEmpty()) {
            Toast.makeText(context, "Belum ada data reseller / pelanggan", Toast.LENGTH_SHORT).show()
            return
        }

        val box = createFormBody()
        var photoPath = ""
        val partySummaries = repo.computePartyBalances()

        box.addView(label("Tanggal Setoran (Ketuk untuk Kalender)"))
        val etDate = input("Pilih tanggal")
        attachDatePicker(etDate)
        box.addView(etDate)

        box.addView(label("Reseller / Pelanggan Penyetor"))
        val partyIdx = repo.parties.indexOfFirst { it.id == preselectedPartyId }.coerceAtLeast(0)
        val spParty = styledSpinner(
            partySummaries.map { "${it.party.code} - ${it.party.name} (Utang: Rp ${numFmt.format(it.remainingDebt)})" },
            partyIdx
        )
        box.addView(spParty)

        box.addView(label("Produk Patokan Konversi Unit (Opsional)"))
        val spItem = styledSpinner(
            repo.items.map { "${it.code} - ${it.name} (@ Rp ${numFmt.format(it.defaultPrice)})" }
        )
        box.addView(spItem)

        box.addView(label("Nominal Setoran (Rp)"))
        val amountRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val etAmount = input("Contoh: 204000", "", InputType.TYPE_CLASS_NUMBER).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = 12
            }
        }
        val btnFillFull = raisedButton("Isi Lunas", primary = false).apply {
            setOnClickListener {
                val debt = partySummaries.getOrNull(spParty.selectedItemPosition)?.remainingDebt ?: 0L
                if (debt > 0) etAmount.setText(debt.toString())
            }
        }
        amountRow.addView(etAmount)
        amountRow.addView(btnFillFull)
        box.addView(amountRow)

        box.addView(label("Konversi Setara Unit"))
        val tvEquiv = sunkenReadout("Setara: 0.00 unit", "#16A34A")
        box.addView(tvEquiv)

        box.addView(label("Keterangan / Bukti Transfer (Opsional)"))
        val etNote = input("Tunai / Transfer BCA / dll")
        box.addView(etNote)

        addPhotoSelector(box, "setor") { photoPath = it }

        fun updateEquiv() {
            val amt = etAmount.text.toString().toLongOrNull() ?: 0L
            val item = repo.items.getOrNull(spItem.selectedItemPosition)
            val eq = if (item != null && item.defaultPrice > 0L) amt.toDouble() / item.defaultPrice else 0.0
            tvEquiv.text = "Setara: ${String.format(Locale.US, "%.2f", eq)} ${item?.baseUnit ?: "unit"}"
        }

        etAmount.addTextChangedListener(SimpleTextWatcher { updateEquiv() })
        spItem.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) = updateEquiv()
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        showOtomaxDialog(
            title = "Catat Setoran / Pembayaran",
            bannerHint = "- Gunakan form ini untuk mencatat uang setoran masuk dari reseller/pelanggan.\n- Ketuk tombol 'Isi Lunas' untuk mengisi otomatis sesuai sisa utang.",
            bodyContent = box,
            primaryBtnText = "Simpan",
            onPrimaryClick = {
                val party = repo.parties[spParty.selectedItemPosition]
                val item = repo.items.getOrNull(spItem.selectedItemPosition)
                val amt = etAmount.text.toString().toLongOrNull() ?: 0L
                if (amt <= 0L) {
                    Toast.makeText(context, "Nominal setoran harus lebih dari 0", Toast.LENGTH_SHORT).show()
                    false
                } else {
                    val eq = if (item != null && item.defaultPrice > 0L) amt.toDouble() / item.defaultPrice else 0.0
                    val newId = repo.newId("DP")
                    repo.deposits.add(
                        DepositEntry(
                            id = newId,
                            date = etDate.text.toString().trim().ifBlank { todayText() },
                            partyId = party.id,
                            itemId = item?.id ?: "",
                            amount = amt,
                            equivalentBaseUnits = eq,
                            note = etNote.text.toString().trim(),
                            photoPath = photoPath
                        )
                    )
                    repo.save()
                    onDataChanged()
                    Toast.makeText(context, "Setoran tersimpan", Toast.LENGTH_SHORT).show()
                    repo.computeTransactionLedger().find { it.entryId == newId }?.let { savedRow ->
                        onPrintReceiptRequested(savedRow)
                    }
                    true
                }
            }
        )
    }

    fun showReturnDialog(preselectedPartyId: String? = null, preselectedItemId: String? = null) {
        if (repo.parties.isEmpty() || repo.items.isEmpty()) {
            Toast.makeText(context, "Master Produk & Reseller belum tersedia", Toast.LENGTH_SHORT).show()
            return
        }

        val box = createFormBody()
        var photoPath = ""

        box.addView(label("Tanggal Retur (Ketuk untuk Kalender)"))
        val etDate = input("Pilih tanggal")
        attachDatePicker(etDate)
        box.addView(etDate)

        box.addView(label("Reseller / Pelanggan yang Meretur"))
        val partyIdx = repo.parties.indexOfFirst { it.id == preselectedPartyId }.coerceAtLeast(0)
        val spParty = styledSpinner(repo.parties.map { "${it.code} - ${it.name}" }, partyIdx)
        box.addView(spParty)

        box.addView(label("Produk Diretur"))
        val itemIdx = repo.items.indexOfFirst { it.id == preselectedItemId }.coerceAtLeast(0)
        val spItem = styledSpinner(repo.items.map { "${it.code} - ${it.name} (${it.baseUnit})" }, itemIdx)
        box.addView(spItem)

        box.addView(label("Jumlah Retur (Satuan Dasar)"))
        val etQty = input("Contoh: 23", "", InputType.TYPE_CLASS_NUMBER)
        box.addView(etQty)

        box.addView(label("Harga Satuan Potongan Utang (Rp)"))
        val initialItem = repo.items.getOrNull(spItem.selectedItemPosition) ?: repo.items.first()
        val etPrice = input("Harga satuan", initialItem.defaultPrice.toString(), InputType.TYPE_CLASS_NUMBER)
        box.addView(etPrice)

        box.addView(label("Dampak Stok & Potongan Utang"))
        val tvPreview = sunkenReadout("Stok Gudang +0 | Potong Utang: Rp 0", "#DC2626")
        box.addView(tvPreview)

        box.addView(label("Alasan / Keterangan Retur"))
        val etNote = input("Sisa barang kembali ke gudang")
        box.addView(etNote)

        addPhotoSelector(box, "retur") { photoPath = it }

        fun updatePreview() {
            val qty = etQty.text.toString().toIntOrNull() ?: 0
            val price = etPrice.text.toString().toLongOrNull() ?: 0L
            tvPreview.text = "Stok Gudang +$qty  |  Potong Utang: Rp ${numFmt.format(qty * price)}"
        }

        updatePreview()

        spItem.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) {
                val item = repo.items.getOrNull(pos) ?: return
                etPrice.setText(item.defaultPrice.toString())
                updatePreview()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        val watcher = SimpleTextWatcher { updatePreview() }
        etQty.addTextChangedListener(watcher)
        etPrice.addTextChangedListener(watcher)

        showOtomaxDialog(
            title = "Catat Retur Barang",
            bannerHint = "- Barang retur otomatis dikembalikan ke stok gudang.\n- Nilai retur otomatis memotong sisa utang reseller/pelanggan.",
            bodyContent = box,
            primaryBtnText = "Simpan",
            onPrimaryClick = {
                val party = repo.parties[spParty.selectedItemPosition]
                val item = repo.items[spItem.selectedItemPosition]
                val qty = etQty.text.toString().toIntOrNull() ?: 0
                val price = etPrice.text.toString().toLongOrNull() ?: 0L
                if (qty <= 0) {
                    Toast.makeText(context, "Jumlah retur harus lebih dari 0", Toast.LENGTH_SHORT).show()
                    false
                } else {
                    val newId = repo.newId("RT")
                    repo.returns.add(
                        ReturnEntry(
                            id = newId,
                            date = etDate.text.toString().trim().ifBlank { todayText() },
                            partyId = party.id,
                            itemId = item.id,
                            qtyBase = qty,
                            unitPrice = price,
                            totalDeduction = qty * price,
                            note = etNote.text.toString().trim(),
                            photoPath = photoPath
                        )
                    )
                    repo.save()
                    onDataChanged()
                    Toast.makeText(context, "Retur tersimpan & utang terpotong", Toast.LENGTH_SHORT).show()
                    repo.computeTransactionLedger().find { it.entryId == newId }?.let { savedRow ->
                        onPrintReceiptRequested(savedRow)
                    }
                    true
                }
            }
        )
    }

    fun showStockInDialog(preselectedItemId: String? = null) {
        if (repo.items.isEmpty()) {
            Toast.makeText(context, "Tambahkan produk terlebih dahulu", Toast.LENGTH_SHORT).show()
            return
        }

        val box = createFormBody()
        var photoPath = ""

        box.addView(label("Tanggal Masuk Gudang (Ketuk untuk Kalender)"))
        val etDate = input("Pilih tanggal")
        attachDatePicker(etDate)
        box.addView(etDate)

        box.addView(label("Pilih Produk"))
        val itemIdx = repo.items.indexOfFirst { it.id == preselectedItemId }.coerceAtLeast(0)
        val spItem = styledSpinner(repo.items.map { "${it.code} - ${it.name}" }, itemIdx)
        box.addView(spItem)

        val tvPackLabel = label("Jumlah Kemasan")
        box.addView(tvPackLabel)
        val etPack = input("0", "", InputType.TYPE_CLASS_NUMBER)
        box.addView(etPack)

        val tvBaseLabel = label("Tambahan Satuan Dasar")
        box.addView(tvBaseLabel)
        val etBase = input("0", "", InputType.TYPE_CLASS_NUMBER)
        box.addView(etBase)

        box.addView(label("Total Penambahan Stok"))
        val tvTotal = sunkenReadout("Total Masuk Gudang: 0")
        box.addView(tvTotal)

        box.addView(label("Keterangan"))
        val etNote = input("Stok Awal / Restock Gudang")
        box.addView(etNote)

        addPhotoSelector(box, "masuk") { photoPath = it }

        fun updateTotal() {
            val item = repo.items.getOrNull(spItem.selectedItemPosition) ?: return
            tvPackLabel.text = "Jumlah ${item.packUnit} (1 ${item.packUnit} = ${item.unitsPerPack} ${item.baseUnit})"
            tvBaseLabel.text = "Tambahan ${item.baseUnit}"
            val qPack = etPack.text.toString().toIntOrNull() ?: 0
            val qBase = etBase.text.toString().toIntOrNull() ?: 0
            val total = (qPack * item.unitsPerPack) + qBase
            tvTotal.text = "Total Masuk Gudang: +${numFmt.format(total)} ${item.baseUnit}"
        }

        updateTotal()

        spItem.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) = updateTotal()
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        val watcher = SimpleTextWatcher { updateTotal() }
        etPack.addTextChangedListener(watcher)
        etBase.addTextChangedListener(watcher)

        showOtomaxDialog(
            title = "Tambah Stok Masuk Gudang",
            bannerHint = "- Gunakan halaman ini untuk menambah stok awal atau barang masuk supplier ke gudang.",
            bodyContent = box,
            primaryBtnText = "Simpan",
            onPrimaryClick = {
                val item = repo.items[spItem.selectedItemPosition]
                val qPack = etPack.text.toString().toIntOrNull() ?: 0
                val qBase = etBase.text.toString().toIntOrNull() ?: 0
                val total = (qPack * item.unitsPerPack) + qBase
                if (total <= 0) {
                    Toast.makeText(context, "Jumlah stok masuk harus lebih dari 0", Toast.LENGTH_SHORT).show()
                    false
                } else {
                    repo.stockIns.add(
                        StockInEntry(
                            id = repo.newId("IN"),
                            date = etDate.text.toString().trim().ifBlank { todayText() },
                            itemId = item.id,
                            qtyBase = total,
                            note = etNote.text.toString().trim(),
                            photoPath = photoPath
                        )
                    )
                    repo.save()
                    onDataChanged()
                    Toast.makeText(context, "Stok gudang bertambah +$total", Toast.LENGTH_SHORT).show()
                    true
                }
            }
        )
    }

    fun showExportImportDialog() {
        val box = createFormBody()

        val btnExcelOut = raisedButton("Ekspor Laporan Excel (.xlsx)", primary = true).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, 12) }
        }

        val btnJsonOut = raisedButton("Ekspor Backup Penuh (.json)", primary = false).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, 12) }
        }

        val btnImport = raisedButton("Impor / Pulihkan Data (.xlsx / .json)", primary = false).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        box.addView(btnExcelOut)
        box.addView(btnJsonOut)
        box.addView(btnImport)

        val dialogHolder = arrayOfNulls<AlertDialog>(1)
        val windowRoot = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(context, R.drawable.bg_otomax_window)
        }
        val titleBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#DCE4F0"))
            setPadding(24, 14, 16, 14)
        }
        val tvTitle = TextView(context).apply {
            text = "Ekspor & Impor Data - Stocker"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnCloseX = raisedButton("✕", primary = false).apply {
            setPadding(20, 6, 20, 6)
            setOnClickListener { dialogHolder[0]?.dismiss() }
        }
        titleBar.addView(tvTitle)
        titleBar.addView(btnCloseX)
        windowRoot.addView(titleBar)

        val tvBanner = TextView(context).apply {
            text = "- Ekspor Excel (.xlsx) berisi 4 sheet (Transaksi, Master_Produk, Master_Reseller, Raw_Backup).\n- Pilih Impor untuk memulihkan data dari file .xlsx atau .json."
            textSize = 11.5f
            setTextColor(Color.parseColor("#334155"))
            background = ContextCompat.getDrawable(context, R.drawable.bg_otomax_info_banner)
            setPadding(20, 14, 20, 14)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(20, 16, 20, 4) }
        }
        windowRoot.addView(tvBanner)
        windowRoot.addView(box)

        val d = AlertDialog.Builder(context).setView(windowRoot).create()
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialogHolder[0] = d

        btnExcelOut.setOnClickListener {
            d.dismiss()
            onExportExcelRequested()
        }
        btnJsonOut.setOnClickListener {
            d.dismiss()
            onExportJsonRequested()
        }
        btnImport.setOnClickListener {
            d.dismiss()
            onImportFileRequested()
        }

        d.show()
    }

    fun showMaintenanceDialog() {
        val box = createFormBody()

        val statCard = freshCard("#F8FAFC", "#CBD5E1").apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = 14 }
        }
        val tvStatHeader = TextView(context).apply {
            text = "STATUS PENYIMPANAN & DATABASE"
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0D47A1"))
        }
        val tvStatBody = TextView(context).apply {
            text = repo.getDatabaseStatsSummary()
            textSize = 12f
            setTextColor(Color.parseColor("#1E293B"))
            setPadding(0, 6, 0, 0)
        }
        statCard.addView(tvStatHeader)
        statCard.addView(tvStatBody)
        box.addView(statCard)

        val btnBackupFirst = raisedButton("0. Backup JSON Dulu Sebelum Hapus Data", primary = true).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, 12) }
        }

        val btnCleanPhotos = raisedButton("1. Bersihkan File Foto Tidak Terpakai", primary = false).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setTextColor(Color.parseColor("#0D47A1"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, 12) }
        }

        val btnDeleteOneTx = raisedButton("2. Hapus Satu Histori Transaksi...", primary = false).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, 12) }
        }

        val btnDeleteParty = raisedButton("3. Hapus Reseller + Semua Transaksinya...", primary = false).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, 12) }
        }

        val btnDeleteItem = raisedButton("4. Hapus Produk + Semua Transaksinya...", primary = false).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, 12) }
        }

        val btnClearAllTx = raisedButton("5. Kosongkan Semua Histori Transaksi (Reset Saldo)", primary = false).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setTextColor(Color.parseColor("#DC2626"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

        box.addView(btnBackupFirst)
        box.addView(btnCleanPhotos)
        box.addView(btnDeleteOneTx)
        box.addView(btnDeleteParty)
        box.addView(btnDeleteItem)
        box.addView(btnClearAllTx)

        val dialogHolder = arrayOfNulls<AlertDialog>(1)
        val windowRoot = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(context, R.drawable.bg_otomax_window)
        }
        val titleBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#DCE4F0"))
            setPadding(24, 14, 16, 14)
        }
        val tvTitle = TextView(context).apply {
            text = "Maintenance & Optimisasi - Stocker"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnCloseX = raisedButton("✕", primary = false).apply {
            setPadding(20, 6, 20, 6)
            setOnClickListener { dialogHolder[0]?.dismiss() }
        }
        titleBar.addView(tvTitle)
        titleBar.addView(btnCloseX)
        windowRoot.addView(titleBar)

        val tvBanner = TextView(context).apply {
            text = "- Disarankan membuat Backup JSON terlebih dahulu sebelum menghapus riwayat.\n- Pembersihan foto yatim menghemat ruang HP tanpa menghapus lampiran aktif."
            textSize = 11.5f
            setTextColor(Color.parseColor("#334155"))
            background = ContextCompat.getDrawable(context, R.drawable.bg_otomax_info_banner)
            setPadding(20, 14, 20, 14)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(20, 16, 20, 4) }
        }
        windowRoot.addView(tvBanner)

        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }
        scroll.addView(box)
        windowRoot.addView(scroll)

        val d = AlertDialog.Builder(context).setView(windowRoot).create()
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialogHolder[0] = d

        btnBackupFirst.setOnClickListener {
            d.dismiss()
            onExportJsonRequested()
        }
        btnCleanPhotos.setOnClickListener {
            val removed = repo.cleanupOrphanPhotos()
            tvStatBody.text = repo.getDatabaseStatsSummary()
            Toast.makeText(
                context,
                if (removed > 0) "$removed file foto yatim berhasil dibersihkan" else "Tidak ada file foto sisa yang menumpuk",
                Toast.LENGTH_SHORT
            ).show()
        }
        btnDeleteOneTx.setOnClickListener {
            d.dismiss()
            pickSingleTransactionToDelete()
        }
        btnDeleteParty.setOnClickListener {
            d.dismiss()
            pickPartyToPurge()
        }
        btnDeleteItem.setOnClickListener {
            d.dismiss()
            pickItemToPurge()
        }
        btnClearAllTx.setOnClickListener {
            d.dismiss()
            AlertDialog.Builder(context)
                .setTitle("Kosongkan Semua Histori?")
                .setMessage("Semua catatan Pengambilan, Setoran, Retur, Stok Masuk, dan Opname akan dihapus. Data Master Produk dan Reseller tetap ada.")
                .setPositiveButton("Ya, Kosongkan") { _, _ ->
                    val count = repo.clearAllTransactionHistory()
                    repo.cleanupOrphanPhotos()
                    onDataChanged()
                    Toast.makeText(context, "$count histori transaksi berhasil dikosongkan", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Batal", null)
                .show()
        }

        d.show()
    }

    private fun pickSingleTransactionToDelete() {
        val ledger = repo.computeTransactionLedger()
        if (ledger.isEmpty()) {
            Toast.makeText(context, "Belum ada histori transaksi", Toast.LENGTH_SHORT).show()
            return
        }
        val labels = ledger.map {
            "${it.date} | [${it.kind}] ${it.partyCode} ${it.partyName} (${it.itemName} ${it.pcsText})"
        }.toTypedArray()

        AlertDialog.Builder(context)
            .setTitle("Pilih Histori Transaksi untuk Dihapus")
            .setItems(labels) { _, idx ->
                val target = ledger[idx]
                AlertDialog.Builder(context)
                    .setTitle("Konfirmasi Hapus Transaksi")
                    .setMessage("Hapus transaksi ini?\n\n${target.detailText}")
                    .setPositiveButton("Ya, Hapus") { _, _ ->
                        repo.deleteTransactionByKindAndId(target.kind, target.entryId)
                        onDataChanged()
                        Toast.makeText(context, "Histori transaksi dihapus", Toast.LENGTH_SHORT).show()
                    }
                    .setNegativeButton("Batal", null)
                    .show()
            }
            .show()
    }

    private fun pickPartyToPurge() {
        if (repo.parties.isEmpty()) return
        val names = repo.parties.map { "${it.code} - ${it.name}" }.toTypedArray()
        AlertDialog.Builder(context)
            .setTitle("Pilih Reseller yang Akan Dihapus")
            .setItems(names) { _, idx ->
                val p = repo.parties[idx]
                AlertDialog.Builder(context)
                    .setTitle("Hapus Reseller & Riwayatnya?")
                    .setMessage("Hapus ${p.code} - ${p.name} beserta seluruh riwayat pengambilan, setoran, dan returnya?")
                    .setPositiveButton("Ya, Hapus Semua") { _, _ ->
                        repo.deletePartyAndItsHistory(p.id)
                        onDataChanged()
                        Toast.makeText(context, "${p.code} & riwayatnya dihapus", Toast.LENGTH_SHORT).show()
                    }
                    .setNegativeButton("Batal", null)
                    .show()
            }
            .show()
    }

    private fun pickItemToPurge() {
        if (repo.items.isEmpty()) return
        val names = repo.items.map { "${it.code} - ${it.name}" }.toTypedArray()
        AlertDialog.Builder(context)
            .setTitle("Pilih Produk yang Akan Dihapus")
            .setItems(names) { _, idx ->
                val it = repo.items[idx]
                AlertDialog.Builder(context)
                    .setTitle("Hapus Produk & Riwayatnya?")
                    .setMessage("Hapus ${it.code} - ${it.name} beserta seluruh riwayat stok masuk, pengambilan, dan returnya?")
                    .setPositiveButton("Ya, Hapus Semua") { _, _ ->
                        repo.deleteItemAndItsHistory(it.id)
                        onDataChanged()
                        Toast.makeText(context, "${it.code} & riwayatnya dihapus", Toast.LENGTH_SHORT).show()
                    }
                    .setNegativeButton("Batal", null)
                    .show()
            }
            .show()
    }

    fun showMasterManagerDialog() {
        val box = createFormBody()
        val menuItems = listOf(
            "+ Tambah Produk Baru" to { showAddOrEditItemDialog(null) },
            "Edit Produk" to { pickItemToEdit() },
            "+ Tambah Reseller / Pelanggan Baru" to { showAddOrEditPartyDialog(null) },
            "Edit Reseller / Pelanggan" to { pickPartyToEdit() },
            "Ubah PIN Login Admin" to { showChangePinDialog() },
            "Maintenance / Hapus Data..." to { showMaintenanceDialog() }
        )

        val dialogHolder = arrayOfNulls<AlertDialog>(1)
        val windowRoot = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = ContextCompat.getDrawable(context, R.drawable.bg_otomax_window)
        }
        val titleBar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#DCE4F0"))
            setPadding(24, 14, 16, 14)
        }
        val tvTitle = TextView(context).apply {
            text = "Kelola Master & Pengaturan - Stocker"
            textSize = 13.5f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnCloseX = raisedButton("✕", primary = false).apply {
            setPadding(20, 6, 20, 6)
            setOnClickListener { dialogHolder[0]?.dismiss() }
        }
        titleBar.addView(tvTitle)
        titleBar.addView(btnCloseX)
        windowRoot.addView(titleBar)

        for ((labelTxt, action) in menuItems) {
            val btn = raisedButton(labelTxt, primary = false).apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 0, 12) }
                setOnClickListener {
                    dialogHolder[0]?.dismiss()
                    action()
                }
            }
            box.addView(btn)
        }
        windowRoot.addView(box)

        val d = AlertDialog.Builder(context).setView(windowRoot).create()
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialogHolder[0] = d
        d.show()
    }

    private fun pickItemToEdit() {
        if (repo.items.isEmpty()) return
        val names = repo.items.map { "${it.code} - ${it.name} (Rp ${numFmt.format(it.defaultPrice)})" }.toTypedArray()
        AlertDialog.Builder(context)
            .setTitle("Pilih Produk")
            .setItems(names) { _, idx -> showAddOrEditItemDialog(repo.items[idx]) }
            .show()
    }

    fun showAddOrEditItemDialog(existing: StockItem?) {
        val box = createFormBody()

        box.addView(label("Kode Produk (Otomatis Tanpa '-' / Bisa Isi Manual)"))
        val etCode = input("BRG02", existing?.code ?: repo.nextItemCode())
        box.addView(etCode)

        box.addView(label("Nama Produk (Bebas)"))
        val etName = input("Contoh: Parfum / Sabun / Sembako", existing?.name ?: "")
        box.addView(etName)

        box.addView(label("Satuan Dasar (Contoh: pcs, botol, kg)"))
        val etBaseUnit = input("pcs", existing?.baseUnit ?: "pcs")
        box.addView(etBaseUnit)

        box.addView(label("Satuan Kemasan / Kelipatan (Contoh: lusin, dus, pack)"))
        val etPackUnit = input("lusin", existing?.packUnit ?: "lusin")
        box.addView(etPackUnit)

        box.addView(label("Isi per Kemasan (Isi 1 jika tanpa kelipatan)"))
        val etPerPack = input("12", (existing?.unitsPerPack ?: 12).toString(), InputType.TYPE_CLASS_NUMBER)
        box.addView(etPerPack)

        box.addView(label("Harga Satuan Default (Rp)"))
        val etPrice = input("17000", (existing?.defaultPrice ?: 0L).toString(), InputType.TYPE_CLASS_NUMBER)
        box.addView(etPrice)

        box.addView(label("Batas Peringatan Stok Tipis"))
        val etMin = input("12", (existing?.minStockAlert ?: 12).toString(), InputType.TYPE_CLASS_NUMBER)
        box.addView(etMin)

        val hasHistory = existing != null && (
            repo.stockIns.any { it.itemId == existing.id } ||
                repo.pickups.any { it.itemId == existing.id } ||
                repo.returns.any { it.itemId == existing.id }
            )

        showOtomaxDialog(
            title = if (existing == null) "Tambah Produk Baru" else "Edit Produk",
            bannerHint = "- Kode otomatis tanpa tanda '-' (misal BRG01, BRG02) agar mudah difilter.",
            bodyContent = box,
            primaryBtnText = "Simpan",
            onPrimaryClick = {
                val name = etName.text.toString().trim()
                if (name.isBlank()) {
                    Toast.makeText(context, "Nama produk wajib diisi", Toast.LENGTH_SHORT).show()
                    false
                } else {
                    val codeVal = etCode.text.toString().replace("-", "").trim().ifBlank { repo.nextItemCode() }
                    val itemObj = StockItem(
                        id = existing?.id ?: repo.newId("ITM"),
                        code = codeVal,
                        name = name,
                        baseUnit = etBaseUnit.text.toString().trim().ifBlank { "pcs" },
                        packUnit = etPackUnit.text.toString().trim().ifBlank { "lusin" },
                        unitsPerPack = (etPerPack.text.toString().toIntOrNull() ?: 1).coerceAtLeast(1),
                        defaultPrice = etPrice.text.toString().toLongOrNull() ?: 0L,
                        minStockAlert = etMin.text.toString().toIntOrNull() ?: 10
                    )
                    if (existing == null) {
                        repo.items.add(itemObj)
                    } else {
                        val idx = repo.items.indexOfFirst { it.id == existing.id }
                        if (idx >= 0) repo.items[idx] = itemObj
                    }
                    repo.save()
                    onDataChanged()
                    Toast.makeText(context, "Data produk tersimpan", Toast.LENGTH_SHORT).show()
                    true
                }
            },
            neutralBtnText = if (existing != null && !hasHistory) "Hapus" else null,
            onNeutralClick = if (existing != null && !hasHistory) {
                {
                    repo.items.removeAll { it.id == existing.id }
                    repo.save()
                    onDataChanged()
                    Toast.makeText(context, "Produk dihapus", Toast.LENGTH_SHORT).show()
                }
            } else null
        )
    }

    private fun pickPartyToEdit() {
        if (repo.parties.isEmpty()) return
        val names = repo.parties.map { "${it.code} - ${it.name} [${it.type.name}]" }.toTypedArray()
        AlertDialog.Builder(context)
            .setTitle("Pilih Reseller / Pelanggan")
            .setItems(names) { _, idx -> showAddOrEditPartyDialog(repo.parties[idx]) }
            .show()
    }

    fun showAddOrEditPartyDialog(existing: PartyAccount?) {
        val box = createFormBody()

        box.addView(label("ID Reseller (Otomatis RS01, RS02... / Bisa Isi Manual)"))
        val etCode = input("Contoh: RS02 atau BEP5411", existing?.code ?: repo.nextPartyCode())
        box.addView(etCode)

        box.addView(label("Nama Reseller / Sales / Pelanggan"))
        val etName = input("Contoh: ADI CTRS / TOKO PAS", existing?.name ?: "")
        box.addView(etName)

        box.addView(label("Kategori"))
        val spType = styledSpinner(
            listOf("SALES / RESELLER", "NON_SALES (Toko / Pelanggan / Lainnya)"),
            if (existing?.type == PartyType.NON_SALES) 1 else 0
        )
        box.addView(spType)

        box.addView(label("No. HP / WA (Opsional)"))
        val etPhone = input("08...", existing?.phone ?: "", InputType.TYPE_CLASS_PHONE)
        box.addView(etPhone)

        box.addView(label("Catatan (Opsional)"))
        val etNote = input("Area / Keterangan", existing?.note ?: "")
        box.addView(etNote)

        val hasHistory = existing != null && (
            repo.pickups.any { it.partyId == existing.id } ||
                repo.deposits.any { it.partyId == existing.id } ||
                repo.returns.any { it.partyId == existing.id }
            )

        showOtomaxDialog(
            title = if (existing == null) "Tambah Reseller / Pelanggan" else "Edit Reseller / Pelanggan",
            bannerHint = "- ID Reseller otomatis tanpa tanda '-' (misal RS01, RS02) agar mudah difilter.",
            bodyContent = box,
            primaryBtnText = "Simpan",
            onPrimaryClick = {
                val name = etName.text.toString().trim()
                if (name.isBlank()) {
                    Toast.makeText(context, "Nama wajib diisi", Toast.LENGTH_SHORT).show()
                    false
                } else {
                    val codeVal = etCode.text.toString().replace("-", "").trim().ifBlank { repo.nextPartyCode() }
                    val type = if (spType.selectedItemPosition == 1) PartyType.NON_SALES else PartyType.SALES
                    val pObj = PartyAccount(
                        id = existing?.id ?: repo.newId("PTY"),
                        code = codeVal,
                        name = name,
                        type = type,
                        phone = etPhone.text.toString().trim(),
                        note = etNote.text.toString().trim()
                    )
                    if (existing == null) {
                        repo.parties.add(pObj)
                    } else {
                        val idx = repo.parties.indexOfFirst { it.id == existing.id }
                        if (idx >= 0) repo.parties[idx] = pObj
                    }
                    repo.save()
                    onDataChanged()
                    Toast.makeText(context, "Data reseller / pelanggan tersimpan", Toast.LENGTH_SHORT).show()
                    true
                }
            },
            neutralBtnText = if (existing != null && !hasHistory) "Hapus" else null,
            onNeutralClick = if (existing != null && !hasHistory) {
                {
                    repo.parties.removeAll { it.id == existing.id }
                    repo.save()
                    onDataChanged()
                    Toast.makeText(context, "Data dihapus", Toast.LENGTH_SHORT).show()
                }
            } else null
        )
    }

    private fun showChangePinDialog() {
        val box = createFormBody()
        box.addView(label("PIN Admin Baru (4 - 8 angka)"))
        val etNewPin = input(
            "Masukkan PIN baru",
            "",
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        )
        box.addView(etNewPin)

        showOtomaxDialog(
            title = "Ubah PIN Login Admin",
            bannerHint = "- PIN digunakan untuk mengunci akses aplikasi pada layar awal.",
            bodyContent = box,
            primaryBtnText = "Simpan PIN",
            onPrimaryClick = {
                val pin = etNewPin.text.toString().trim()
                if (pin.length < 4) {
                    Toast.makeText(context, "PIN minimal 4 angka", Toast.LENGTH_SHORT).show()
                    false
                } else {
                    repo.setAdminPin(pin)
                    Toast.makeText(context, "PIN admin berhasil diperbarui", Toast.LENGTH_SHORT).show()
                    true
                }
            }
        )
    }

    fun showDetailAndPhotoDialog(
        title: String,
        detailText: String,
        photoPath: String,
        printableTx: TransactionLedgerRow? = null
    ) {
        val box = createFormBody()
        val tv = TextView(context).apply {
            text = detailText
            textSize = 13f
            setTextColor(Color.parseColor("#0F172A"))
            background = ContextCompat.getDrawable(context, R.drawable.bg_otomax_input)
            setPadding(24, 20, 24, 20)
        }
        box.addView(tv)

        val photoFile = repo.getPhotoFile(photoPath)
        if (photoFile != null) {
            box.addView(label("Foto Dokumentasi:"))
            val bmp = BitmapFactory.decodeFile(photoFile.absolutePath)
            if (bmp != null) {
                val iv = ImageView(context).apply {
                    setImageBitmap(bmp)
                    adjustViewBounds = true
                    maxHeight = 900
                    background = ContextCompat.getDrawable(context, R.drawable.bg_otomax_input)
                    setPadding(8, 8, 8, 8)
                }
                box.addView(iv)
            }
        }

        showOtomaxDialog(
            title = title,
            bannerHint = "",
            bodyContent = box,
            primaryBtnText = null,
            onPrimaryClick = null,
            neutralBtnText = if (printableTx != null) "Cetak / Kirim Struk" else null,
            onNeutralClick = if (printableTx != null) {
                { onPrintReceiptRequested(printableTx) }
            } else null
        )
    }

    private class SimpleTextWatcher(private val onChanged: () -> Unit) : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = onChanged()
        override fun afterTextChanged(s: Editable?) {}
    }
}
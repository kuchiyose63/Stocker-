package com.mastiwul.stocker.ui

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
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
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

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
            setPadding(28, 14, 28, 14)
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

    private fun attachDatePicker(etDate: EditText) {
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

        val btnDeleteOneTx = raisedButton("1. Hapus Satu Histori Transaksi...", primary = false).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, 12) }
        }

        val btnDeleteParty = raisedButton("2. Hapus Reseller + Semua Transaksinya...", primary = false).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, 12) }
        }

        val btnDeleteItem = raisedButton("3. Hapus Produk + Semua Transaksinya...", primary = false).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, 12) }
        }

        val btnClearAllTx = raisedButton("4. Kosongkan Semua Histori Transaksi (Reset Saldo)", primary = false).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setTextColor(Color.parseColor("#DC2626"))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }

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
            text = "Maintenance / Hapus Data - Stocker"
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
            text = "- Histori transaksi terkunci di tabel utama agar aman dari salah sentuh.\n- Gunakan menu di bawah ini jika perlu menghapus transaksi atau membersihkan data."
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
                .setMessage("Semua catatan Pengambilan, Setoran, Retur, dan Stok Masuk akan dihapus. Data Master Produk dan Reseller tetap ada.")
                .setPositiveButton("Ya, Kosongkan") { _, _ ->
                    val count = repo.clearAllTransactionHistory()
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

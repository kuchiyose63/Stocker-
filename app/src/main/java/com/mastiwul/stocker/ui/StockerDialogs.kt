package com.mastiwul.stocker.ui

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import com.mastiwul.stocker.data.StockerRepository
import com.mastiwul.stocker.model.DepositEntry
import com.mastiwul.stocker.model.PartyAccount
import com.mastiwul.stocker.model.PartyType
import com.mastiwul.stocker.model.PickupEntry
import com.mastiwul.stocker.model.ReturnEntry
import com.mastiwul.stocker.model.StockInEntry
import com.mastiwul.stocker.model.StockItem
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class StockerDialogs(
    private val context: Context,
    private val repo: StockerRepository,
    private val requestPhotoCapture: (prefix: String, onSaved: (String) -> Unit) -> Unit,
    private val onDataChanged: () -> Unit
) {

    private val numFmt = NumberFormat.getNumberInstance(Locale("id", "ID"))

    private fun todayText(): String =
        SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")).format(Date())

    private fun createContainer(): Pair<ScrollView, LinearLayout> {
        val scroll = ScrollView(context)
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(44, 28, 44, 16)
        }
        scroll.addView(box)
        return scroll to box
    }

    private fun label(text: String): TextView = TextView(context).apply {
        this.text = text
        textSize = 12f
        setTextColor(Color.parseColor("#334155"))
        setPadding(0, 14, 0, 4)
    }

    private fun input(hint: String, prefill: String = "", inputType: Int = InputType.TYPE_CLASS_TEXT): EditText =
        EditText(context).apply {
            this.hint = hint
            setText(prefill)
            this.inputType = inputType
            textSize = 14f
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
        val tvStatus = TextView(context).apply {
            text = "Belum ada foto dilampirkan"
            textSize = 12f
            setTextColor(Color.parseColor("#64748B"))
        }
        val btnAttach = Button(context).apply {
            text = "Lampirkan Foto (Kamera / Galeri)"
            setOnClickListener {
                requestPhotoCapture(prefix) { savedPath ->
                    if (savedPath.isNotBlank()) {
                        onPathChanged(savedPath)
                        tvStatus.text = "Foto terlampir ✓"
                        tvStatus.setTextColor(Color.parseColor("#16A34A"))
                    }
                }
            }
        }
        box.addView(btnAttach)
        box.addView(tvStatus)
    }

    fun showPickupDialog(preselectedPartyId: String? = null, preselectedItemId: String? = null) {
        if (repo.parties.isEmpty() || repo.items.isEmpty()) {
            Toast.makeText(context, "Isi Master Produk & Reseller terlebih dahulu", Toast.LENGTH_SHORT).show()
            return
        }

        val (scroll, box) = createContainer()
        var photoPath = ""

        box.addView(label("Tanggal Pengambilan (Ketuk untuk Kalender)"))
        val etDate = input("Pilih tanggal")
        attachDatePicker(etDate)
        box.addView(etDate)

        box.addView(label("Reseller / Pelanggan"))
        val spParty = Spinner(context).apply {
            adapter = ArrayAdapter(
                context,
                android.R.layout.simple_spinner_dropdown_item,
                repo.parties.map { "${it.name} [${if (it.type == PartyType.SALES) "SALES" else "NON-SALES"}]" }
            )
            val idx = repo.parties.indexOfFirst { it.id == preselectedPartyId }
            if (idx >= 0) setSelection(idx)
        }
        box.addView(spParty)

        box.addView(label("Pilih Produk"))
        val itemBalances = repo.computeItemBalances()
        val spItem = Spinner(context).apply {
            adapter = ArrayAdapter(
                context,
                android.R.layout.simple_spinner_dropdown_item,
                itemBalances.map { "${it.item.name} (Gudang: ${numFmt.format(it.warehouseStock)} ${it.item.baseUnit})" }
            )
            val idx = repo.items.indexOfFirst { it.id == preselectedItemId }
            if (idx >= 0) setSelection(idx)
        }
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

        val tvPreview = TextView(context).apply {
            textSize = 13f
            setTextColor(Color.parseColor("#0D47A1"))
            setPadding(0, 14, 0, 6)
        }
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
            tvPreview.text = "Total Ambil: ${numFmt.format(totalUnits)} ${item.baseUnit} • Tagihan: Rp ${numFmt.format(totalBill)}"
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

        AlertDialog.Builder(context)
            .setTitle("Catat Pengambilan Barang")
            .setView(scroll)
            .setPositiveButton("Simpan") { _, _ ->
                val party = repo.parties[spParty.selectedItemPosition]
                val item = repo.items[spItem.selectedItemPosition]
                val qPack = etPack.text.toString().toIntOrNull() ?: 0
                val qBaseExtra = etBase.text.toString().toIntOrNull() ?: 0
                val totalUnits = (qPack * item.unitsPerPack) + qBaseExtra
                val price = etPrice.text.toString().toLongOrNull() ?: 0L

                if (totalUnits <= 0) {
                    Toast.makeText(context, "Jumlah pengambilan harus lebih dari 0", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                repo.pickups.add(
                    PickupEntry(
                        id = repo.newId("PK"),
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
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    fun showDepositDialog(preselectedPartyId: String? = null) {
        if (repo.parties.isEmpty()) {
            Toast.makeText(context, "Belum ada data reseller / pelanggan", Toast.LENGTH_SHORT).show()
            return
        }

        val (scroll, box) = createContainer()
        var photoPath = ""
        val partySummaries = repo.computePartyBalances()

        box.addView(label("Tanggal Setoran (Ketuk untuk Kalender)"))
        val etDate = input("Pilih tanggal")
        attachDatePicker(etDate)
        box.addView(etDate)

        box.addView(label("Reseller / Pelanggan Penyetor"))
        val spParty = Spinner(context).apply {
            adapter = ArrayAdapter(
                context,
                android.R.layout.simple_spinner_dropdown_item,
                partySummaries.map { "${it.party.name} (Piutang: Rp ${numFmt.format(it.remainingDebt)})" }
            )
            val idx = repo.parties.indexOfFirst { it.id == preselectedPartyId }
            if (idx >= 0) setSelection(idx)
        }
        box.addView(spParty)

        box.addView(label("Produk Patokan Konversi Unit (Opsional)"))
        val spItem = Spinner(context).apply {
            adapter = ArrayAdapter(
                context,
                android.R.layout.simple_spinner_dropdown_item,
                repo.items.map { "${it.name} (@ Rp ${numFmt.format(it.defaultPrice)})" }
            )
        }
        box.addView(spItem)

        box.addView(label("Nominal Setoran (Rp)"))
        val etAmount = input("Contoh: 204000", "", InputType.TYPE_CLASS_NUMBER)
        box.addView(etAmount)

        val btnFillFull = Button(context).apply {
            text = "Isi Sesuai Sisa Piutang"
            setOnClickListener {
                val debt = partySummaries.getOrNull(spParty.selectedItemPosition)?.remainingDebt ?: 0L
                if (debt > 0) etAmount.setText(debt.toString())
            }
        }
        box.addView(btnFillFull)

        val tvEquiv = TextView(context).apply {
            textSize = 13f
            setTextColor(Color.parseColor("#16A34A"))
            setPadding(0, 10, 0, 6)
        }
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

        AlertDialog.Builder(context)
            .setTitle("Catat Setoran / Pembayaran")
            .setView(scroll)
            .setPositiveButton("Simpan") { _, _ ->
                val party = repo.parties[spParty.selectedItemPosition]
                val item = repo.items.getOrNull(spItem.selectedItemPosition)
                val amt = etAmount.text.toString().toLongOrNull() ?: 0L
                if (amt <= 0L) {
                    Toast.makeText(context, "Nominal setoran harus lebih dari 0", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val eq = if (item != null && item.defaultPrice > 0L) amt.toDouble() / item.defaultPrice else 0.0

                repo.deposits.add(
                    DepositEntry(
                        id = repo.newId("DP"),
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
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    fun showReturnDialog(preselectedPartyId: String? = null, preselectedItemId: String? = null) {
        if (repo.parties.isEmpty() || repo.items.isEmpty()) {
            Toast.makeText(context, "Master Produk & Reseller belum tersedia", Toast.LENGTH_SHORT).show()
            return
        }

        val (scroll, box) = createContainer()
        var photoPath = ""

        box.addView(label("Tanggal Retur (Ketuk untuk Kalender)"))
        val etDate = input("Pilih tanggal")
        attachDatePicker(etDate)
        box.addView(etDate)

        box.addView(label("Reseller / Pelanggan yang Meretur"))
        val spParty = Spinner(context).apply {
            adapter = ArrayAdapter(
                context,
                android.R.layout.simple_spinner_dropdown_item,
                repo.parties.map { it.name }
            )
            val idx = repo.parties.indexOfFirst { it.id == preselectedPartyId }
            if (idx >= 0) setSelection(idx)
        }
        box.addView(spParty)

        box.addView(label("Produk Diretur"))
        val spItem = Spinner(context).apply {
            adapter = ArrayAdapter(
                context,
                android.R.layout.simple_spinner_dropdown_item,
                repo.items.map { "${it.name} (${it.baseUnit})" }
            )
            val idx = repo.items.indexOfFirst { it.id == preselectedItemId }
            if (idx >= 0) setSelection(idx)
        }
        box.addView(spItem)

        box.addView(label("Jumlah Retur (Satuan Dasar)"))
        val etQty = input("Contoh: 23", "", InputType.TYPE_CLASS_NUMBER)
        box.addView(etQty)

        box.addView(label("Harga Satuan Potongan Piutang (Rp)"))
        val initialItem = repo.items.getOrNull(spItem.selectedItemPosition) ?: repo.items.first()
        val etPrice = input("Harga satuan", initialItem.defaultPrice.toString(), InputType.TYPE_CLASS_NUMBER)
        box.addView(etPrice)

        val tvPreview = TextView(context).apply {
            textSize = 13f
            setTextColor(Color.parseColor("#DC2626"))
            setPadding(0, 12, 0, 6)
        }
        box.addView(tvPreview)

        box.addView(label("Alasan / Keterangan Retur"))
        val etNote = input("Sisa barang kembali ke gudang")
        box.addView(etNote)

        addPhotoSelector(box, "retur") { photoPath = it }

        fun updatePreview() {
            val qty = etQty.text.toString().toIntOrNull() ?: 0
            val price = etPrice.text.toString().toLongOrNull() ?: 0L
            tvPreview.text = "Stok Gudang +$qty • Potongan Piutang: Rp ${numFmt.format(qty * price)}"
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

        AlertDialog.Builder(context)
            .setTitle("Catat Retur Barang")
            .setView(scroll)
            .setPositiveButton("Simpan") { _, _ ->
                val party = repo.parties[spParty.selectedItemPosition]
                val item = repo.items[spItem.selectedItemPosition]
                val qty = etQty.text.toString().toIntOrNull() ?: 0
                val price = etPrice.text.toString().toLongOrNull() ?: 0L
                if (qty <= 0) {
                    Toast.makeText(context, "Jumlah retur harus lebih dari 0", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                repo.returns.add(
                    ReturnEntry(
                        id = repo.newId("RT"),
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
                Toast.makeText(context, "Retur tersimpan & piutang terpotong", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    fun showStockInDialog(preselectedItemId: String? = null) {
        if (repo.items.isEmpty()) {
            Toast.makeText(context, "Tambahkan produk terlebih dahulu", Toast.LENGTH_SHORT).show()
            return
        }

        val (scroll, box) = createContainer()
        var photoPath = ""

        box.addView(label("Tanggal Masuk Gudang (Ketuk untuk Kalender)"))
        val etDate = input("Pilih tanggal")
        attachDatePicker(etDate)
        box.addView(etDate)

        box.addView(label("Pilih Produk"))
        val spItem = Spinner(context).apply {
            adapter = ArrayAdapter(
                context,
                android.R.layout.simple_spinner_dropdown_item,
                repo.items.map { "${it.name} (${it.code})" }
            )
            val idx = repo.items.indexOfFirst { it.id == preselectedItemId }
            if (idx >= 0) setSelection(idx)
        }
        box.addView(spItem)

        val tvPackLabel = label("Jumlah Kemasan")
        box.addView(tvPackLabel)
        val etPack = input("0", "", InputType.TYPE_CLASS_NUMBER)
        box.addView(etPack)

        val tvBaseLabel = label("Tambahan Satuan Dasar")
        box.addView(tvBaseLabel)
        val etBase = input("0", "", InputType.TYPE_CLASS_NUMBER)
        box.addView(etBase)

        val tvTotal = TextView(context).apply {
            textSize = 13f
            setTextColor(Color.parseColor("#0D47A1"))
            setPadding(0, 10, 0, 6)
        }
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
            tvTotal.text = "Total Masuk Gudang: ${numFmt.format(total)} ${item.baseUnit}"
        }

        updateTotal()

        spItem.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, pos: Int, id: Long) = updateTotal()
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }
        val watcher = SimpleTextWatcher { updateTotal() }
        etPack.addTextChangedListener(watcher)
        etBase.addTextChangedListener(watcher)

        AlertDialog.Builder(context)
            .setTitle("Tambah Stok Masuk Gudang")
            .setView(scroll)
            .setPositiveButton("Simpan") { _, _ ->
                val item = repo.items[spItem.selectedItemPosition]
                val qPack = etPack.text.toString().toIntOrNull() ?: 0
                val qBase = etBase.text.toString().toIntOrNull() ?: 0
                val total = (qPack * item.unitsPerPack) + qBase
                if (total <= 0) {
                    Toast.makeText(context, "Jumlah stok masuk harus lebih dari 0", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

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
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    fun showMasterManagerDialog() {
        val options = arrayOf(
            "+ Tambah Produk Baru",
            "Edit / Hapus Produk",
            "+ Tambah Reseller / Pelanggan Baru",
            "Edit / Hapus Reseller / Pelanggan",
            "Ubah PIN Login Admin"
        )
        AlertDialog.Builder(context)
            .setTitle("Kelola Master & Pengaturan")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showAddOrEditItemDialog(null)
                    1 -> pickItemToEdit()
                    2 -> showAddOrEditPartyDialog(null)
                    3 -> pickPartyToEdit()
                    4 -> showChangePinDialog()
                }
            }
            .setNegativeButton("Tutup", null)
            .show()
    }

    private fun pickItemToEdit() {
        if (repo.items.isEmpty()) return
        val names = repo.items.map { "${it.name} (${it.code}) - Rp ${numFmt.format(it.defaultPrice)}" }.toTypedArray()
        AlertDialog.Builder(context)
            .setTitle("Pilih Produk")
            .setItems(names) { _, idx -> showAddOrEditItemDialog(repo.items[idx]) }
            .show()
    }

    fun showAddOrEditItemDialog(existing: StockItem?) {
        val (scroll, box) = createContainer()

        box.addView(label("Kode Produk"))
        val etCode = input("BRG-02", existing?.code ?: "BRG-0${repo.items.size + 1}")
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

        val builder = AlertDialog.Builder(context)
            .setTitle(if (existing == null) "Tambah Produk Baru" else "Edit Produk")
            .setView(scroll)
            .setPositiveButton("Simpan") { _, _ ->
                val name = etName.text.toString().trim()
                if (name.isBlank()) {
                    Toast.makeText(context, "Nama produk wajib diisi", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val itemObj = StockItem(
                    id = existing?.id ?: repo.newId("ITM"),
                    code = etCode.text.toString().trim().ifBlank { "BRG" },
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
            }
            .setNegativeButton("Batal", null)

        if (existing != null) {
            builder.setNeutralButton("Hapus") { _, _ ->
                repo.items.removeAll { it.id == existing.id }
                repo.save()
                onDataChanged()
                Toast.makeText(context, "Produk dihapus", Toast.LENGTH_SHORT).show()
            }
        }
        builder.show()
    }

    private fun pickPartyToEdit() {
        if (repo.parties.isEmpty()) return
        val names = repo.parties.map { "${it.name} [${it.type.name}]" }.toTypedArray()
        AlertDialog.Builder(context)
            .setTitle("Pilih Reseller / Pelanggan")
            .setItems(names) { _, idx -> showAddOrEditPartyDialog(repo.parties[idx]) }
            .show()
    }

    fun showAddOrEditPartyDialog(existing: PartyAccount?) {
        val (scroll, box) = createContainer()

        box.addView(label("Nama Reseller / Sales / Pelanggan"))
        val etName = input("Contoh: ADI CTRS / TOKO PAS", existing?.name ?: "")
        box.addView(etName)

        box.addView(label("Kategori"))
        val spType = Spinner(context).apply {
            adapter = ArrayAdapter(
                context,
                android.R.layout.simple_spinner_dropdown_item,
                listOf("SALES / RESELLER", "NON_SALES (Toko / Pelanggan / Lainnya)")
            )
            setSelection(if (existing?.type == PartyType.NON_SALES) 1 else 0)
        }
        box.addView(spType)

        box.addView(label("No. HP / WA (Opsional)"))
        val etPhone = input("08...", existing?.phone ?: "", InputType.TYPE_CLASS_PHONE)
        box.addView(etPhone)

        box.addView(label("Catatan (Opsional)"))
        val etNote = input("Area / Keterangan", existing?.note ?: "")
        box.addView(etNote)

        val builder = AlertDialog.Builder(context)
            .setTitle(if (existing == null) "Tambah Reseller / Pelanggan" else "Edit Reseller / Pelanggan")
            .setView(scroll)
            .setPositiveButton("Simpan") { _, _ ->
                val name = etName.text.toString().trim()
                if (name.isBlank()) {
                    Toast.makeText(context, "Nama wajib diisi", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val type = if (spType.selectedItemPosition == 1) PartyType.NON_SALES else PartyType.SALES
                val pObj = PartyAccount(
                    id = existing?.id ?: repo.newId("PTY"),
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
            }
            .setNegativeButton("Batal", null)

        if (existing != null) {
            builder.setNeutralButton("Hapus") { _, _ ->
                repo.parties.removeAll { it.id == existing.id }
                repo.save()
                onDataChanged()
                Toast.makeText(context, "Data dihapus", Toast.LENGTH_SHORT).show()
            }
        }
        builder.show()
    }

    private fun showChangePinDialog() {
        val (scroll, box) = createContainer()
        box.addView(label("PIN Admin Baru (4 - 8 angka)"))
        val etNewPin = input("Masukkan PIN baru", "", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        box.addView(etNewPin)

        AlertDialog.Builder(context)
            .setTitle("Ubah PIN Login Admin")
            .setView(scroll)
            .setPositiveButton("Simpan PIN") { _, _ ->
                val pin = etNewPin.text.toString().trim()
                if (pin.length < 4) {
                    Toast.makeText(context, "PIN minimal 4 angka", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                repo.setAdminPin(pin)
                Toast.makeText(context, "PIN admin berhasil diperbarui", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    fun showDetailAndPhotoDialog(
        title: String,
        detailText: String,
        photoPath: String,
        onDelete: (() -> Unit)? = null
    ) {
        val (scroll, box) = createContainer()
        val tv = TextView(context).apply {
            text = detailText
            textSize = 13.5f
            setTextColor(Color.parseColor("#0F172A"))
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
                }
                box.addView(iv)
            }
        }

        val builder = AlertDialog.Builder(context)
            .setTitle(title)
            .setView(scroll)
            .setPositiveButton("Tutup", null)

        if (onDelete != null) {
            builder.setNeutralButton("Hapus Transaksi") { _, _ ->
                AlertDialog.Builder(context)
                    .setTitle("Konfirmasi Hapus")
                    .setMessage("Hapus catatan ini? Stok dan piutang akan otomatis dihitung ulang.")
                    .setPositiveButton("Ya, Hapus") { _, _ ->
                        onDelete()
                        repo.save()
                        onDataChanged()
                        Toast.makeText(context, "Transaksi dihapus", Toast.LENGTH_SHORT).show()
                    }
                    .setNegativeButton("Batal", null)
                    .show()
            }
        }
        builder.show()
    }

    private class SimpleTextWatcher(private val onChanged: () -> Unit) : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = onChanged()
        override fun afterTextChanged(s: Editable?) {}
    }
}

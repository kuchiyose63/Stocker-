package com.mastiwul.stocker

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.tabs.TabLayout
import com.mastiwul.stocker.about.AboutActivity
import com.mastiwul.stocker.auth.PinLoginActivity
import com.mastiwul.stocker.data.StockerRepository
import com.mastiwul.stocker.databinding.ActivityMainBinding
import com.mastiwul.stocker.model.PartyBalanceSummary
import com.mastiwul.stocker.model.PartyType
import com.mastiwul.stocker.print.ReceiptPrinterHelper
import com.mastiwul.stocker.print.TableExportHelper
import com.mastiwul.stocker.ui.OtomaxGridAdapter
import com.mastiwul.stocker.ui.StockerDialogs
import java.io.File
import java.security.MessageDigest
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    companion object {
        // Sidik jari SHA-256 sertifikat keystore rilis Stocker
        private const val EXPECTED_SIGNATURE_SHA256 =
            "16197B8681728A38CE2C75C2CD87175F306FF4C6F30E16DA40396435D58335EA"
    }

    private lateinit var binding: ActivityMainBinding
    private lateinit var repo: StockerRepository
    private lateinit var gridAdapter: OtomaxGridAdapter
    private lateinit var dialogs: StockerDialogs
    private lateinit var printerHelper: ReceiptPrinterHelper
    private lateinit var btnDateRangeFilter: TextView

    private enum class ViewTab {
        TRANSAKSI,
        PRODUK,
        RESELLER
    }

    private enum class ProductSubTab {
        LIST_PRODUK,
        REKAP_STOK
    }

    private var currentTab = ViewTab.TRANSAKSI
    private var productSubTab = ProductSubTab.LIST_PRODUK
    private var filterQuery = ""
    private var noteFilterQuery = ""
    private var filterStartMillis: Long? = null
    private var filterEndMillis: Long? = null

    // Sorting state per tab (-1 = urutan default)
    private var trxSortCol = -1
    private var trxSortAsc = true
    private var prodListSortCol = -1
    private var prodListSortAsc = true
    private var prodStockSortCol = -1
    private var prodStockSortAsc = true
    private var resSortCol = -1
    private var resSortAsc = true

    // Cache kolom & baris terfilter untuk Save / Share JPG & PDF
    private var lastRenderedCols: List<OtomaxGridAdapter.ColumnSpec> = emptyList()
    private var lastRenderedRows: List<OtomaxGridAdapter.GridRow> = emptyList()

    private val rupiahFmt = NumberFormat.getNumberInstance(Locale("id", "ID"))
    private val ledgerDateFmt = SimpleDateFormat("dd MMM yyyy", Locale("id", "ID"))
    private val shortDateFmt = SimpleDateFormat("dd MMM yy", Locale("id", "ID"))

    private var pendingPrefix = "doc"
    private var pendingCameraUri: Uri? = null
    private var onPhotoResultCallback: ((String) -> Unit)? = null

    private val pickGalleryLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) {
                val saved = repo.savePhotoFromUri(uri, pendingPrefix)
                onPhotoResultCallback?.invoke(saved)
            }
        }

    private val takeCameraLauncher =
        registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
            val uri = pendingCameraUri
            if (success && uri != null) {
                val saved = repo.savePhotoFromUri(uri, pendingPrefix)
                onPhotoResultCallback?.invoke(saved)
            }
        }

    private val exportExcelLauncher =
        registerForActivityResult(
            ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
        ) { uri ->
            if (uri != null) {
                val ok = repo.exportToExcelUri(uri)
                Toast.makeText(
                    this,
                    if (ok) "Ekspor Excel (.xlsx) berhasil disimpan" else "Gagal mengekspor Excel",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

    private val exportJsonLauncher =
        registerForActivityResult(
            ActivityResultContracts.CreateDocument("application/json")
        ) { uri ->
            if (uri != null) {
                val ok = repo.exportToJsonUri(uri)
                Toast.makeText(
                    this,
                    if (ok) "Backup JSON berhasil disimpan" else "Gagal menyimpan Backup JSON",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

    private val importDocumentLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                val (ok, msg) = repo.importFromUri(uri)
                if (ok) refreshDashboard()
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Proteksi integritas tanda tangan APK
        verifyAppSignature()

        repo = StockerRepository(this)
        printerHelper = ReceiptPrinterHelper(this)
        dialogs = StockerDialogs(
            context = this,
            repo = repo,
            requestPhotoCapture = { prefix, onSaved ->
                launchPhotoChooser(prefix, onSaved)
            },
            onExportExcelRequested = {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                exportExcelLauncher.launch("Stocker_Laporan_$stamp.xlsx")
            },
            onExportJsonRequested = {
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                exportJsonLauncher.launch("Stocker_Backup_$stamp.json")
            },
            onImportFileRequested = {
                importDocumentLauncher.launch(
                    arrayOf(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        "application/json",
                        "application/octet-stream",
                        "*/*"
                    )
                )
            },
            onPrintReceiptRequested = { txRow ->
                printerHelper.showPrintOptionsDialog(txRow)
            },
            onDataChanged = {
                refreshDashboard()
            }
        )

        binding.tvHeaderStatus.text = "v${BuildConfig.VERSION_NAME} • Offline Ready"

        injectDateRangeFilterButton()

        gridAdapter = OtomaxGridAdapter(
            context = this,
            onCellClick = { _, _ ->
                // Highlight sel spesifik saja gaya OtoMax tanpa auto-copy
            },
            onRowLongClick = { view, row ->
                row.onLongClick?.invoke(view)
            }
        )
        binding.rvLedger.layoutManager = LinearLayoutManager(this)
        binding.rvLedger.adapter = gridAdapter

        binding.btnInfo.setOnClickListener {
            startActivity(Intent(this, AboutActivity::class.java))
        }

        binding.btnLock.setOnClickListener {
            startActivity(Intent(this, PinLoginActivity::class.java))
            finish()
        }

        binding.tabMain.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab?) {
                currentTab = when (tab?.position) {
                    0 -> ViewTab.TRANSAKSI
                    1 -> ViewTab.PRODUK
                    2 -> ViewTab.RESELLER
                    else -> ViewTab.TRANSAKSI
                }
                gridAdapter.clearSelection()
                binding.llProductSubMenu.visibility =
                    if (currentTab == ViewTab.PRODUK) View.VISIBLE else View.GONE
                binding.etFilterNote.visibility =
                    if (currentTab == ViewTab.RESELLER) View.VISIBLE else View.GONE
                btnDateRangeFilter.visibility =
                    if (currentTab == ViewTab.TRANSAKSI) View.VISIBLE else View.GONE
                refreshDashboard()
            }

            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })

        binding.btnSubProductList.setOnClickListener {
            productSubTab = ProductSubTab.LIST_PRODUK
            gridAdapter.clearSelection()
            updateProductSubButtons()
            refreshDashboard()
        }

        binding.btnSubProductStock.setOnClickListener {
            productSubTab = ProductSubTab.REKAP_STOK
            gridAdapter.clearSelection()
            updateProductSubButtons()
            refreshDashboard()
        }

        binding.etFilter.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filterQuery = s?.toString()?.trim().orEmpty()
                refreshDashboard()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        binding.etFilterNote.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                noteFilterQuery = s?.toString()?.trim().orEmpty()
                refreshDashboard()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        binding.btnClearFilter.setOnClickListener {
            binding.etFilter.setText("")
            binding.etFilterNote.setText("")
            filterStartMillis = null
            filterEndMillis = null
            updateDateRangeLabel()
            gridAdapter.clearSelection()
            refreshDashboard()
        }

        binding.btnPopupAction.setOnClickListener { anchor ->
            showCompactActionMenu(anchor)
        }

        updateProductSubButtons()
        refreshDashboard()
    }

    /**
     * Memverifikasi sidik jari SHA-256 sertifikat penandatangan APK.
     * Jika APK dibongkar dan ditandatangani ulang dengan keystore berbeda, aplikasi otomatis ditutup.
     */
    private fun verifyAppSignature() {
        val targetHash = EXPECTED_SIGNATURE_SHA256.replace(":", "").trim()
        if (targetHash.isBlank()) return

        try {
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = packageManager.getPackageInfo(
                    packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
                info.signingInfo?.apkContentsSigners
            } else {
                @Suppress("DEPRECATION")
                val info = packageManager.getPackageInfo(
                    packageName,
                    PackageManager.GET_SIGNATURES
                )
                @Suppress("DEPRECATION")
                info.signatures
            }

            val digest = MessageDigest.getInstance("SHA-256")
            val isValid = signatures?.any { sig ->
                val hashBytes = digest.digest(sig.toByteArray())
                val hexString = hashBytes.joinToString("") { "%02X".format(it) }
                hexString.equals(targetHash, ignoreCase = true)
            } == true

            if (!isValid) {
                Toast.makeText(this, "Tanda tangan aplikasi tidak sah!", Toast.LENGTH_LONG).show()
                finishAffinity()
            }
        } catch (_: Exception) {
            finishAffinity()
        }
    }

    /**
     * Menyisipkan kotak filter rentang tanggal tepat di sebelah etFilter
     * tanpa mengubah struktur ID di activity_main.xml.
     */
    private fun injectDateRangeFilterButton() {
        val parentRow = binding.etFilter.parent as? LinearLayout
        val density = resources.displayMetrics.density

        btnDateRangeFilter = TextView(this).apply {
            text = "Semua Tanggal"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            setTextColor(Color.parseColor("#0F172A"))
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            background = ContextCompat.getDrawable(this@MainActivity, R.drawable.bg_otomax_input)
            setPadding((8 * density).toInt(), 0, (8 * density).toInt(), 0)
            isClickable = true
            isFocusable = true
            setOnClickListener { showDateRangePickerDialog() }
        }

        if (parentRow != null) {
            val etIndex = parentRow.indexOfChild(binding.etFilter)
            val lp = LinearLayout.LayoutParams(
                0,
                binding.etFilter.layoutParams?.height ?: ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {
                marginStart = (6 * density).toInt()
            }
            parentRow.addView(btnDateRangeFilter, etIndex + 1, lp)
        }
    }

    private fun showCompactActionMenu(anchor: View) {
        val popup = PopupMenu(this, anchor)

        // Grup 0: Transaksi & Master
        popup.menu.add(0, 10, 0, "Catat Pengambilan Barang")
        popup.menu.add(0, 11, 1, "Catat Setoran / Pembayaran")
        popup.menu.add(0, 12, 2, "Catat Retur Barang")
        popup.menu.add(0, 13, 3, "Tambah Stok Masuk Gudang")
        popup.menu.add(0, 14, 4, "+ Tambah Produk Baru")
        popup.menu.add(0, 15, 5, "+ Tambah Reseller / Pelanggan")

        // Grup 1: Alat Operasional Baru (Stock Opname & Kalkulator Kas)
        popup.menu.add(1, 30, 6, "Stock Opname (SO) Gudang")
        popup.menu.add(1, 31, 7, "Kalkulator Pecahan & Tutup Buku")

        // Grup 2: Save / Share Tabel Aktif ke JPG & PDF
        popup.menu.add(2, 20, 8, "Save / Share JPG")
        popup.menu.add(2, 21, 9, "Save / Share PDF")

        // Grup 3: Backup & Pengaturan Master
        popup.menu.add(3, 16, 10, "Ekspor / Impor Data (Excel & JSON)")
        popup.menu.add(3, 18, 11, "Kelola Master & Maintenance")

        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                10 -> dialogs.showPickupDialog()
                11 -> dialogs.showDepositDialog()
                12 -> dialogs.showReturnDialog()
                13 -> dialogs.showStockInDialog()
                14 -> dialogs.showAddOrEditItemDialog(null)
                15 -> dialogs.showAddOrEditPartyDialog(null)
                30 -> dialogs.showStockOpnameDialog()
                31 -> dialogs.showCashCalculatorDialog()
                20 -> exportActiveTable(asPdf = false)
                21 -> exportActiveTable(asPdf = true)
                16 -> dialogs.showExportImportDialog()
                18 -> dialogs.showMasterManagerDialog()
            }
            true
        }
        popup.show()
    }

    private fun exportActiveTable(asPdf: Boolean) {
        val (title, subtitle) = when (currentTab) {
            ViewTab.TRANSAKSI -> {
                val periode = if (filterStartMillis != null || filterEndMillis != null) {
                    "Periode: ${btnDateRangeFilter.text}"
                } else {
                    "Semua Tanggal"
                }
                "Laporan Transaksi Stocker" to "$periode • ${binding.tvBottomStatus.text}"
            }
            ViewTab.PRODUK -> {
                val subName = if (productSubTab == ProductSubTab.LIST_PRODUK) "List Produk" else "Rekap Stok Gudang"
                "Laporan $subName Stocker" to binding.tvBottomStatus.text.toString()
            }
            ViewTab.RESELLER -> {
                "Laporan Reseller Stocker" to binding.tvBottomStatus.text.toString()
            }
        }

        if (asPdf) {
            TableExportHelper.exportAndSharePdf(this, title, subtitle, lastRenderedCols, lastRenderedRows)
        } else {
            TableExportHelper.exportAndShareJpg(this, title, subtitle, lastRenderedCols, lastRenderedRows)
        }
    }

    private fun showDateRangePickerDialog() {
        val calStart = Calendar.getInstance().apply {
            timeInMillis = filterStartMillis ?: System.currentTimeMillis()
        }
        val calEnd = Calendar.getInstance().apply {
            timeInMillis = filterEndMillis ?: System.currentTimeMillis()
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 32, 48, 16)
        }

        var tempStart = filterStartMillis
        var tempEnd = filterEndMillis

        val btnStart = Button(this).apply {
            text = if (tempStart != null) {
                "Dari Tanggal: ${ledgerDateFmt.format(Date(tempStart!!))}"
            } else {
                "Pilih Dari Tanggal..."
            }
        }

        val btnEnd = Button(this).apply {
            text = if (tempEnd != null) {
                "Sampai Tanggal: ${ledgerDateFmt.format(Date(tempEnd!!))}"
            } else {
                "Pilih Sampai Tanggal..."
            }
        }

        btnStart.setOnClickListener {
            DatePickerDialog(
                this,
                { _, year, month, dayOfMonth ->
                    calStart.set(year, month, dayOfMonth, 0, 0, 0)
                    calStart.set(Calendar.MILLISECOND, 0)
                    tempStart = calStart.timeInMillis
                    btnStart.text = "Dari Tanggal: ${ledgerDateFmt.format(Date(tempStart!!))}"
                },
                calStart.get(Calendar.YEAR),
                calStart.get(Calendar.MONTH),
                calStart.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        btnEnd.setOnClickListener {
            DatePickerDialog(
                this,
                { _, year, month, dayOfMonth ->
                    calEnd.set(year, month, dayOfMonth, 23, 59, 59)
                    calEnd.set(Calendar.MILLISECOND, 999)
                    tempEnd = calEnd.timeInMillis
                    btnEnd.text = "Sampai Tanggal: ${ledgerDateFmt.format(Date(tempEnd!!))}"
                },
                calEnd.get(Calendar.YEAR),
                calEnd.get(Calendar.MONTH),
                calEnd.get(Calendar.DAY_OF_MONTH)
            ).show()
        }

        container.addView(btnStart)
        container.addView(btnEnd)

        AlertDialog.Builder(this)
            .setTitle("Filter Rentang Tanggal")
            .setView(container)
            .setPositiveButton("Terapkan") { _, _ ->
                if (tempStart != null && tempEnd != null && tempStart!! > tempEnd!!) {
                    Toast.makeText(this, "Tanggal awal tidak boleh lebih besar dari tanggal akhir", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                filterStartMillis = tempStart
                filterEndMillis = tempEnd
                updateDateRangeLabel()
                refreshDashboard()
            }
            .setNeutralButton("Reset") { _, _ ->
                filterStartMillis = null
                filterEndMillis = null
                updateDateRangeLabel()
                refreshDashboard()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun updateDateRangeLabel() {
        btnDateRangeFilter.text = when {
            filterStartMillis != null && filterEndMillis != null ->
                "${shortDateFmt.format(Date(filterStartMillis!!))} - ${shortDateFmt.format(Date(filterEndMillis!!))}"
            filterStartMillis != null ->
                "Mulai ${shortDateFmt.format(Date(filterStartMillis!!))}"
            filterEndMillis != null ->
                "s/d ${shortDateFmt.format(Date(filterEndMillis!!))}"
            else -> "Semua Tanggal"
        }
    }

    private fun parseDateMillis(dateStr: String): Long {
        return runCatching { ledgerDateFmt.parse(dateStr)?.time ?: 0L }.getOrDefault(0L)
    }

    private fun parseNumericValue(text: String): Double {
        val cleaned = text
            .replace("Rp", "", ignoreCase = true)
            .replace("pcs", "", ignoreCase = true)
            .replace(".", "")
            .replace(",", ".")
            .replace("+", "")
            .trim()
        return cleaned.toDoubleOrNull() ?: 0.0
    }

    private fun updateProductSubButtons() {
        val isList = productSubTab == ProductSubTab.LIST_PRODUK
        binding.btnSubProductList.background = ContextCompat.getDrawable(
            this,
            if (isList) R.drawable.bg_otomax_button_primary else R.drawable.bg_otomax_button
        )
        binding.btnSubProductList.setTextColor(if (isList) Color.WHITE else Color.parseColor("#0F172A"))

        binding.btnSubProductStock.background = ContextCompat.getDrawable(
            this,
            if (!isList) R.drawable.bg_otomax_button_primary else R.drawable.bg_otomax_button
        )
        binding.btnSubProductStock.setTextColor(if (!isList) Color.WHITE else Color.parseColor("#0F172A"))
    }

    private fun formatStockNumber(value: Double): String {
        val clean = if (kotlin.math.abs(value) < 0.001) 0.0 else value
        return if (clean % 1.0 == 0.0) {
            rupiahFmt.format(clean.toLong())
        } else {
            String.format(Locale.US, "%.1f", clean)
        }
    }

    private fun launchPhotoChooser(prefix: String, onSaved: (String) -> Unit) {
        pendingPrefix = prefix
        onPhotoResultCallback = onSaved
        val choices = arrayOf("Ambil Foto Kamera", "Pilih dari Galeri")
        AlertDialog.Builder(this)
            .setTitle("Lampiran Foto Dokumentasi")
            .setItems(choices) { _, which ->
                if (which == 0) {
                    val tempFile = File(cacheDir, "cam_${System.currentTimeMillis()}.jpg")
                    val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", tempFile)
                    pendingCameraUri = uri
                    takeCameraLauncher.launch(uri)
                } else {
                    pickGalleryLauncher.launch("image/*")
                }
            }
            .show()
    }

    private fun refreshDashboard() {
        val itemSummaries = repo.computeItemBalances()
        val partySummaries = repo.computePartyBalances()

        val totalGudang = itemSummaries.sumOf { it.warehouseStock }
        val totalDiLuar = partySummaries.sumOf { it.remainingUnitsHeld.coerceAtLeast(0.0) }
        val totalSetoranRp = partySummaries.sumOf { it.totalDeposit }
        val totalPiutangRp = partySummaries.sumOf { it.remainingDebt }.coerceAtLeast(0L)

        binding.tvSummaryTop.text = "Gudang: ${rupiahFmt.format(totalGudang)} • Di Luar: ${formatStockNumber(totalDiLuar)}"
        binding.tvSummaryBottom.text = "Setoran: Rp ${rupiahFmt.format(totalSetoranRp)} • Piutang: Rp ${rupiahFmt.format(totalPiutangRp)}"

        val q = filterQuery.lowercase(Locale.getDefault())
        val qNote = noteFilterQuery.lowercase(Locale.getDefault())

        when (currentTab) {
            ViewTab.TRANSAKSI -> {
                val cols = listOf(
                    OtomaxGridAdapter.ColumnSpec("Tgl", 92, Gravity.START or Gravity.CENTER_VERTICAL),
                    OtomaxGridAdapter.ColumnSpec("ID / Pelanggan", 148, Gravity.START or Gravity.CENTER_VERTICAL),
                    OtomaxGridAdapter.ColumnSpec("Produk", 132, Gravity.START or Gravity.CENTER_VERTICAL),
                    OtomaxGridAdapter.ColumnSpec("Pcs", 66, Gravity.END or Gravity.CENTER_VERTICAL),
                    OtomaxGridAdapter.ColumnSpec("Bayar (Rp)", 92, Gravity.END or Gravity.CENTER_VERTICAL),
                    OtomaxGridAdapter.ColumnSpec("Sisa Stok", 78, Gravity.END or Gravity.CENTER_VERTICAL),
                    OtomaxGridAdapter.ColumnSpec("Sisa Utang", 98, Gravity.END or Gravity.CENTER_VERTICAL)
                )
                gridAdapter.buildHeaderInto(
                    container = binding.llTableHeader,
                    cols = cols,
                    sortColIndex = trxSortCol,
                    sortAscending = trxSortAsc
                ) { clickedCol ->
                    if (trxSortCol == clickedCol) {
                        trxSortAsc = !trxSortAsc
                    } else {
                        trxSortCol = clickedCol
                        trxSortAsc = true
                    }
                    refreshDashboard()
                }

                val allLedger = repo.computeTransactionLedger()
                var filtered = allLedger.filter { tx ->
                    val matchText = q.isBlank() ||
                        tx.partyCode.lowercase().contains(q) ||
                        tx.partyName.lowercase().contains(q) ||
                        tx.itemCode.lowercase().contains(q) ||
                        tx.itemName.lowercase().contains(q) ||
                        tx.date.lowercase().contains(q) ||
                        tx.kind.lowercase().contains(q)

                    val txMillis = parseDateMillis(tx.date)
                    val matchStart = filterStartMillis == null || (txMillis > 0L && txMillis >= filterStartMillis!!)
                    val matchEnd = filterEndMillis == null || (txMillis > 0L && txMillis <= filterEndMillis!!)

                    matchText && matchStart && matchEnd
                }

                filtered = when (trxSortCol) {
                    0 -> if (trxSortAsc) filtered.sortedBy { parseDateMillis(it.date) }
                         else filtered.sortedByDescending { parseDateMillis(it.date) }
                    1 -> if (trxSortAsc) filtered.sortedBy { "${it.partyCode} ${it.partyName}".lowercase() }
                         else filtered.sortedByDescending { "${it.partyCode} ${it.partyName}".lowercase() }
                    2 -> if (trxSortAsc) filtered.sortedBy { "[${it.kind}] ${it.itemName}".lowercase() }
                         else filtered.sortedByDescending { "[${it.kind}] ${it.itemName}".lowercase() }
                    3 -> if (trxSortAsc) filtered.sortedBy { parseNumericValue(it.pcsText) }
                         else filtered.sortedByDescending { parseNumericValue(it.pcsText) }
                    4 -> if (trxSortAsc) filtered.sortedBy { it.paidAmount }
                         else filtered.sortedByDescending { it.paidAmount }
                    5 -> if (trxSortAsc) filtered.sortedBy { parseNumericValue(it.remainingCustomerStockText) }
                         else filtered.sortedByDescending { parseNumericValue(it.remainingCustomerStockText) }
                    6 -> if (trxSortAsc) filtered.sortedBy { it.remainingCustomerDebt }
                         else filtered.sortedByDescending { it.remainingCustomerDebt }
                    else -> filtered
                }

                val rows = filtered.map { tx ->
                    val photoBadge = if (tx.photoPath.isNotBlank()) " [F]" else ""
                    val kindColor = when (tx.kind) {
                        "AMBIL" -> Color.parseColor("#1D4ED8")
                        "SETOR" -> Color.parseColor("#16A34A")
                        "RETUR" -> Color.parseColor("#DC2626")
                        "OPNAME" -> Color.parseColor("#7C3AED")
                        else -> Color.parseColor("#0F172A")
                    }
                    val debtColor = if (tx.isCustomerTx && tx.remainingCustomerDebt > 0L) {
                        Color.parseColor("#D97706")
                    } else {
                        Color.parseColor("#16A34A")
                    }

                    OtomaxGridAdapter.GridRow(
                        cells = listOf(
                            tx.date,
                            "${tx.partyCode} • ${tx.partyName}",
                            "[${tx.kind}] ${tx.itemName}$photoBadge",
                            tx.pcsText,
                            if (tx.paidAmount > 0L) rupiahFmt.format(tx.paidAmount) else "0",
                            tx.remainingCustomerStockText,
                            if (tx.isCustomerTx) rupiahFmt.format(tx.remainingCustomerDebt) else "-"
                        ),
                        textColors = listOf(
                            Color.parseColor("#0F172A"),
                            Color.parseColor("#0F172A"),
                            kindColor,
                            kindColor,
                            if (tx.paidAmount > 0L) Color.parseColor("#16A34A") else Color.parseColor("#64748B"),
                            Color.parseColor("#0F172A"),
                            debtColor
                        ),
                        onLongClick = { anchorView ->
                            val popup = PopupMenu(this, anchorView)
                            popup.menu.add(0, 1, 0, "📄 Rincian & Foto Transaksi")
                            popup.menu.add(0, 2, 1, "🖨️ Cetak / Kirim Struk")
                            popup.menu.add(0, 3, 2, "🗑️ Hapus Transaksi Ini")
                            popup.setOnMenuItemClickListener { m ->
                                when (m.itemId) {
                                    1 -> dialogs.showDetailAndPhotoDialog(
                                        title = tx.detailTitle,
                                        detailText = tx.detailText,
                                        photoPath = tx.photoPath,
                                        printableTx = tx
                                    )
                                    2 -> printerHelper.showPrintOptionsDialog(tx)
                                    3 -> {
                                        AlertDialog.Builder(this)
                                            .setTitle("Hapus Transaksi?")
                                            .setMessage("Yakin menghapus transaksi [${tx.kind}] ${tx.partyCode} - ${tx.itemName}?")
                                            .setPositiveButton("Ya, Hapus") { _, _ ->
                                                repo.deleteTransactionByKindAndId(tx.kind, tx.entryId)
                                                refreshDashboard()
                                                Toast.makeText(this, "Transaksi dihapus", Toast.LENGTH_SHORT).show()
                                            }
                                            .setNegativeButton("Batal", null)
                                            .show()
                                    }
                                }
                                true
                            }
                            popup.show()
                        }
                    )
                }

                lastRenderedCols = cols
                lastRenderedRows = rows
                gridAdapter.submitTable(cols, rows, keepSelection = true)
                val sumBayar = filtered.sumOf { it.paidAmount }
                binding.tvBottomStatus.text = "Jumlah data: ${rows.size} • Total Bayar: Rp ${rupiahFmt.format(sumBayar)}"
            }

            ViewTab.PRODUK -> {
                var filteredItems = if (q.isBlank()) {
                    itemSummaries
                } else {
                    itemSummaries.filter {
                        it.item.code.lowercase().contains(q) ||
                            it.item.name.lowercase().contains(q)
                    }
                }

                if (productSubTab == ProductSubTab.LIST_PRODUK) {
                    val cols = listOf(
                        OtomaxGridAdapter.ColumnSpec("Kode", 78, Gravity.START or Gravity.CENTER_VERTICAL),
                        OtomaxGridAdapter.ColumnSpec("Nama Produk", 162, Gravity.START or Gravity.CENTER_VERTICAL),
                        OtomaxGridAdapter.ColumnSpec("Kemasan", 116, Gravity.START or Gravity.CENTER_VERTICAL),
                        OtomaxGridAdapter.ColumnSpec("Harga (Rp)", 98, Gravity.END or Gravity.CENTER_VERTICAL)
                    )
                    gridAdapter.buildHeaderInto(
                        container = binding.llTableHeader,
                        cols = cols,
                        sortColIndex = prodListSortCol,
                        sortAscending = prodListSortAsc
                    ) { clickedCol ->
                        if (prodListSortCol == clickedCol) {
                            prodListSortAsc = !prodListSortAsc
                        } else {
                            prodListSortCol = clickedCol
                            prodListSortAsc = true
                        }
                        refreshDashboard()
                    }

                    filteredItems = when (prodListSortCol) {
                        0 -> if (prodListSortAsc) filteredItems.sortedBy { it.item.code.lowercase() }
                             else filteredItems.sortedByDescending { it.item.code.lowercase() }
                        1 -> if (prodListSortAsc) filteredItems.sortedBy { it.item.name.lowercase() }
                             else filteredItems.sortedByDescending { it.item.name.lowercase() }
                        2 -> if (prodListSortAsc) filteredItems.sortedBy { it.item.unitsPerPack }
                             else filteredItems.sortedByDescending { it.item.unitsPerPack }
                        3 -> if (prodListSortAsc) filteredItems.sortedBy { it.item.defaultPrice }
                             else filteredItems.sortedByDescending { it.item.defaultPrice }
                        else -> filteredItems
                    }

                    val rows = filteredItems.mapIndexed { idx, isum ->
                        OtomaxGridAdapter.GridRow(
                            cells = listOf(
                                isum.item.code,
                                isum.item.name,
                                "1 ${isum.item.packUnit} = ${isum.item.unitsPerPack} ${isum.item.baseUnit}",
                                rupiahFmt.format(isum.item.defaultPrice)
                            ),
                            onLongClick = { anchorView ->
                                showProductContextMenu(anchorView, isum.item.id, isum.item.name, idx)
                            }
                        )
                    }
                    lastRenderedCols = cols
                    lastRenderedRows = rows
                    gridAdapter.submitTable(cols, rows, keepSelection = true)
                    binding.tvBottomStatus.text = "List Produk: ${rows.size} item (Tahan baris utk aksi)"
                } else {
                    val cols = listOf(
                        OtomaxGridAdapter.ColumnSpec("Kode", 74, Gravity.START or Gravity.CENTER_VERTICAL),
                        OtomaxGridAdapter.ColumnSpec("Nama Produk", 150, Gravity.START or Gravity.CENTER_VERTICAL),
                        OtomaxGridAdapter.ColumnSpec("Masuk", 68, Gravity.END or Gravity.CENTER_VERTICAL),
                        OtomaxGridAdapter.ColumnSpec("Keluar", 68, Gravity.END or Gravity.CENTER_VERTICAL),
                        OtomaxGridAdapter.ColumnSpec("Retur", 64, Gravity.END or Gravity.CENTER_VERTICAL),
                        OtomaxGridAdapter.ColumnSpec("Sisa Gudang", 88, Gravity.END or Gravity.CENTER_VERTICAL)
                    )
                    gridAdapter.buildHeaderInto(
                        container = binding.llTableHeader,
                        cols = cols,
                        sortColIndex = prodStockSortCol,
                        sortAscending = prodStockSortAsc
                    ) { clickedCol ->
                        if (prodStockSortCol == clickedCol) {
                            prodStockSortAsc = !prodStockSortAsc
                        } else {
                            prodStockSortCol = clickedCol
                            prodStockSortAsc = true
                        }
                        refreshDashboard()
                    }

                    filteredItems = when (prodStockSortCol) {
                        0 -> if (prodStockSortAsc) filteredItems.sortedBy { it.item.code.lowercase() }
                             else filteredItems.sortedByDescending { it.item.code.lowercase() }
                        1 -> if (prodStockSortAsc) filteredItems.sortedBy { it.item.name.lowercase() }
                             else filteredItems.sortedByDescending { it.item.name.lowercase() }
                        2 -> if (prodStockSortAsc) filteredItems.sortedBy { it.totalStockIn }
                             else filteredItems.sortedByDescending { it.totalStockIn }
                        3 -> if (prodStockSortAsc) filteredItems.sortedBy { it.totalPickedUp }
                             else filteredItems.sortedByDescending { it.totalPickedUp }
                        4 -> if (prodStockSortAsc) filteredItems.sortedBy { it.totalReturned }
                             else filteredItems.sortedByDescending { it.totalReturned }
                        5 -> if (prodStockSortAsc) filteredItems.sortedBy { it.warehouseStock }
                             else filteredItems.sortedByDescending { it.warehouseStock }
                        else -> filteredItems
                    }

                    val rows = filteredItems.mapIndexed { idx, isum ->
                        val isLow = isum.warehouseStock <= isum.item.minStockAlert
                        OtomaxGridAdapter.GridRow(
                            cells = listOf(
                                isum.item.code,
                                isum.item.name,
                                rupiahFmt.format(isum.totalStockIn),
                                rupiahFmt.format(isum.totalPickedUp),
                                rupiahFmt.format(isum.totalReturned),
                                "${rupiahFmt.format(isum.warehouseStock)} ${isum.item.baseUnit}"
                            ),
                            textColors = listOf(
                                Color.parseColor("#0F172A"),
                                Color.parseColor("#0F172A"),
                                Color.parseColor("#1D4ED8"),
                                Color.parseColor("#D97706"),
                                Color.parseColor("#16A34A"),
                                if (isLow) Color.parseColor("#DC2626") else Color.parseColor("#16A34A")
                            ),
                            onLongClick = { anchorView ->
                                showProductContextMenu(anchorView, isum.item.id, isum.item.name, idx)
                            }
                        )
                    }
                    lastRenderedCols = cols
                    lastRenderedRows = rows
                    gridAdapter.submitTable(cols, rows, keepSelection = true)
                    val sumStok = filteredItems.sumOf { it.warehouseStock }
                    binding.tvBottomStatus.text = "Jumlah produk: ${rows.size} • Total Sisa Gudang: ${rupiahFmt.format(sumStok)}"
                }
            }

            ViewTab.RESELLER -> {
                val cols = listOf(
                    OtomaxGridAdapter.ColumnSpec("ID", 74, Gravity.START or Gravity.CENTER_VERTICAL),
                    OtomaxGridAdapter.ColumnSpec("Nama", 150, Gravity.START or Gravity.CENTER_VERTICAL),
                    OtomaxGridAdapter.ColumnSpec("Jumlah Stok", 90, Gravity.END or Gravity.CENTER_VERTICAL),
                    OtomaxGridAdapter.ColumnSpec("Sisa Utang", 104, Gravity.END or Gravity.CENTER_VERTICAL),
                    OtomaxGridAdapter.ColumnSpec("Catatan", 132, Gravity.START or Gravity.CENTER_VERTICAL)
                )
                gridAdapter.buildHeaderInto(
                    container = binding.llTableHeader,
                    cols = cols,
                    sortColIndex = resSortCol,
                    sortAscending = resSortAsc
                ) { clickedCol ->
                    if (resSortCol == clickedCol) {
                        resSortAsc = !resSortAsc
                    } else {
                        resSortCol = clickedCol
                        resSortAsc = true
                    }
                    refreshDashboard()
                }

                var filteredParties = partySummaries.filter { ps ->
                    val matchIdOrName = q.isBlank() ||
                        ps.party.code.lowercase().contains(q) ||
                        ps.party.name.lowercase().contains(q)
                    val matchNote = qNote.isBlank() ||
                        ps.party.note.lowercase().contains(qNote)
                    matchIdOrName && matchNote
                }

                filteredParties = when (resSortCol) {
                    0 -> if (resSortAsc) filteredParties.sortedBy { it.party.code.lowercase() }
                         else filteredParties.sortedByDescending { it.party.code.lowercase() }
                    1 -> if (resSortAsc) filteredParties.sortedBy { it.party.name.lowercase() }
                         else filteredParties.sortedByDescending { it.party.name.lowercase() }
                    2 -> if (resSortAsc) filteredParties.sortedBy { it.remainingUnitsHeld }
                         else filteredParties.sortedByDescending { it.remainingUnitsHeld }
                    3 -> if (resSortAsc) filteredParties.sortedBy { it.remainingDebt }
                         else filteredParties.sortedByDescending { it.remainingDebt }
                    4 -> if (resSortAsc) filteredParties.sortedBy { it.party.note.lowercase() }
                         else filteredParties.sortedByDescending { it.party.note.lowercase() }
                    else -> filteredParties
                }

                val rows = filteredParties.map { ps ->
                    val tag = if (ps.party.type == PartyType.SALES) "" else " [NON-SALES]"
                    val stokStr = formatStockNumber(ps.remainingUnitsHeld)
                    val debtColor = if (ps.remainingDebt > 0L) {
                        Color.parseColor("#D97706")
                    } else {
                        Color.parseColor("#16A34A")
                    }

                    OtomaxGridAdapter.GridRow(
                        cells = listOf(
                            ps.party.code,
                            "${ps.party.name}$tag",
                            "$stokStr pcs",
                            "Rp ${rupiahFmt.format(ps.remainingDebt)}",
                            ps.party.note.ifBlank { "-" }
                        ),
                        textColors = listOf(
                            Color.parseColor("#0D47A1"),
                            Color.parseColor("#0F172A"),
                            Color.parseColor("#0F172A"),
                            debtColor,
                            Color.parseColor("#475569")
                        ),
                        onLongClick = { anchorView ->
                            val popup = PopupMenu(this, anchorView)
                            popup.menu.add(0, 0, 0, "📄 Rincian Sales (${ps.party.code})")
                            popup.menu.add(0, 1, 1, "Catat Pengambilan (${ps.party.code})")
                            popup.menu.add(0, 2, 2, "Catat Setoran (${ps.party.code})")
                            popup.menu.add(0, 3, 3, "Catat Retur (${ps.party.code})")
                            popup.menu.add(0, 4, 4, "Edit Reseller")
                            popup.setOnMenuItemClickListener { m ->
                                when (m.itemId) {
                                    0 -> showResellerDetailPopup(ps)
                                    1 -> dialogs.showPickupDialog(preselectedPartyId = ps.party.id)
                                    2 -> dialogs.showDepositDialog(preselectedPartyId = ps.party.id)
                                    3 -> dialogs.showReturnDialog(preselectedPartyId = ps.party.id)
                                    4 -> dialogs.showAddOrEditPartyDialog(ps.party)
                                }
                                true
                            }
                            popup.show()
                        }
                    )
                }

                lastRenderedCols = cols
                lastRenderedRows = rows
                gridAdapter.submitTable(cols, rows, keepSelection = true)
                val sumStokRs = filteredParties.sumOf { it.remainingUnitsHeld.coerceAtLeast(0.0) }
                val sumUtangRs = filteredParties.sumOf { it.remainingDebt }.coerceAtLeast(0L)
                binding.tvBottomStatus.text =
                    "RS: ${rows.size} • Stok: ${formatStockNumber(sumStokRs)} pcs • Utang: Rp ${rupiahFmt.format(sumUtangRs)}"
            }
        }
    }

    private fun showResellerDetailPopup(ps: PartyBalanceSummary) {
        val stokStr = formatStockNumber(ps.remainingUnitsHeld)
        dialogs.showDetailAndPhotoDialog(
            title = "${ps.party.code} - ${ps.party.name}",
            detailText = """
                ID Reseller: ${ps.party.code}
                Kategori: ${ps.party.type.name}
                Catatan: ${ps.party.note.ifBlank { "-" }}
                Total Ambil: ${rupiahFmt.format(ps.totalPickedUnits)} unit
                Total Setor (Setara): ${String.format(Locale.US, "%.2f", ps.totalDepositedUnits)} unit
                Total Retur: ${rupiahFmt.format(ps.totalReturnedUnits)} unit
                Jumlah Stok Dipegang: $stokStr unit
                
                Tagihan Kotor: Rp ${rupiahFmt.format(ps.grossBill)}
                Potongan Retur: -Rp ${rupiahFmt.format(ps.returnDeduction)}
                Tagihan Bersih: Rp ${rupiahFmt.format(ps.netBill)}
                Total Setoran: Rp ${rupiahFmt.format(ps.totalDeposit)}
                Sisa Utang: Rp ${rupiahFmt.format(ps.remainingDebt)} (${ps.statusLabel})
            """.trimIndent(),
            photoPath = ""
        )
    }

    private fun showProductContextMenu(anchorView: View, itemId: String, itemName: String, filteredIndex: Int) {
        val itemObj = repo.items.find { it.id == itemId } ?: repo.items.getOrNull(filteredIndex) ?: return
        val popup = PopupMenu(this, anchorView)
        popup.menu.add(0, 1, 0, "Tambah Stok Masuk ($itemName)")
        popup.menu.add(0, 2, 1, "Catat Pengambilan ($itemName)")
        popup.menu.add(0, 3, 2, "Catat Retur ($itemName)")
        popup.menu.add(0, 4, 3, "Edit Produk")
        popup.setOnMenuItemClickListener { m ->
            when (m.itemId) {
                1 -> dialogs.showStockInDialog(preselectedItemId = itemObj.id)
                2 -> dialogs.showPickupDialog(preselectedItemId = itemObj.id)
                3 -> dialogs.showReturnDialog(preselectedItemId = itemObj.id)
                4 -> dialogs.showAddOrEditItemDialog(itemObj)
            }
            true
        }
        popup.show()
    }
}

package com.mastiwul.stocker

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.mastiwul.stocker.about.AboutActivity
import com.mastiwul.stocker.auth.PinLoginActivity
import com.mastiwul.stocker.data.StockerRepository
import com.mastiwul.stocker.model.ProductItem
import com.mastiwul.stocker.model.ResellerItem
import com.mastiwul.stocker.model.TransactionItem
import com.mastiwul.stocker.print.ReceiptPrinterHelper
import com.mastiwul.stocker.print.TableExportHelper
import com.mastiwul.stocker.ui.GridColumn
import com.mastiwul.stocker.ui.GridRow
import com.mastiwul.stocker.ui.OtomaxGridAdapter
import com.mastiwul.stocker.ui.StockerDialogs
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private enum class ActiveTab { TRANSAKSI, PRODUK, RESELLER }

    private lateinit var repo: StockerRepository
    private lateinit var gridAdapter: OtomaxGridAdapter

    // Header & Summary Views
    private lateinit var tvAppVersion: TextView
    private lateinit var btnInfo: Button
    private lateinit var btnLock: Button
    private lateinit var tvStockSummary: TextView
    private lateinit var tvFinanceSummary: TextView

    // Tabs
    private lateinit var tabTransaksi: LinearLayout
    private lateinit var tabProduk: LinearLayout
    private lateinit var tabReseller: LinearLayout
    private lateinit var tvTabTransaksi: TextView
    private lateinit var tvTabProduk: TextView
    private lateinit var tvTabReseller: TextView
    private lateinit var indTabTransaksi: View
    private lateinit var indTabProduk: View
    private lateinit var indTabReseller: View

    // Filters
    private lateinit var etFilterPrimary: EditText
    private lateinit var btnFilterDateRange: TextView
    private lateinit var etFilterNote: EditText
    private lateinit var btnClearFilter: Button

    // Grid & Footer
    private lateinit var gridHeaderContainer: LinearLayout
    private lateinit var rvGrid: RecyclerView
    private lateinit var tvFooterSummary: TextView
    private lateinit var btnActionMenu: Button

    // State
    private var currentTab = ActiveTab.TRANSAKSI
    private var filterStartMillis: Long? = null
    private var filterEndMillis: Long? = null

    // Sorting state per tab (-1 = default order)
    private var trxSortCol = -1
    private var trxSortAsc = true
    private var prodSortCol = -1
    private var prodSortAsc = true
    private var resSortCol = -1
    private var resSortAsc = true

    // Cached current filtered & sorted items for export/clicks
    private var displayedTransactions: List<TransactionItem> = emptyList()
    private var displayedProducts: List<ProductItem> = emptyList()
    private var displayedResellers: List<ResellerItem> = emptyList()

    private val currencyFormat = NumberFormat.getInstance(Locale("id", "ID"))
    private val shortDateFormat = SimpleDateFormat("dd MMM yy", Locale("id", "ID"))
    private val fullDateFormat = SimpleDateFormat("dd MMM yyyy", Locale("id", "ID"))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        repo = StockerRepository(this)
        bindViews()
        setupGrid()
        setupListeners()
        switchTab(ActiveTab.TRANSAKSI)
    }

    override fun onResume() {
        super.onResume()
        refreshAll()
    }

    private fun bindViews() {
        tvAppVersion = findViewById(R.id.tvAppVersion)
        btnInfo = findViewById(R.id.btnInfo)
        btnLock = findViewById(R.id.btnLock)
        tvStockSummary = findViewById(R.id.tvStockSummary)
        tvFinanceSummary = findViewById(R.id.tvFinanceSummary)

        tabTransaksi = findViewById(R.id.tabTransaksi)
        tabProduk = findViewById(R.id.tabProduk)
        tabReseller = findViewById(R.id.tabReseller)
        tvTabTransaksi = findViewById(R.id.tvTabTransaksi)
        tvTabProduk = findViewById(R.id.tvTabProduk)
        tvTabReseller = findViewById(R.id.tvTabReseller)
        indTabTransaksi = findViewById(R.id.indTabTransaksi)
        indTabProduk = findViewById(R.id.indTabProduk)
        indTabReseller = findViewById(R.id.indTabReseller)

        etFilterPrimary = findViewById(R.id.etFilterPrimary)
        btnFilterDateRange = findViewById(R.id.btnFilterDateRange)
        etFilterNote = findViewById(R.id.etFilterNote)
        btnClearFilter = findViewById(R.id.btnClearFilter)

        gridHeaderContainer = findViewById(R.id.gridHeaderContainer)
        rvGrid = findViewById(R.id.rvGrid)
        tvFooterSummary = findViewById(R.id.tvFooterSummary)
        btnActionMenu = findViewById(R.id.btnActionMenu)

        try {
            val pInfo = packageManager.getPackageInfo(packageName, 0)
            tvAppVersion.text = "v${pInfo.versionName} • Offline Ready"
        } catch (_: Exception) {
        }
    }

    private fun setupGrid() {
        gridAdapter = OtomaxGridAdapter(
            columns = emptyList(),
            onCellClick = { _, _, _ ->
                // Sesuai permintaan: highlight sel spesifik saja tanpa auto-copy
            },
            onRowLongClick = { rowIndex, _ ->
                handleRowLongPress(rowIndex)
            }
        )
        rvGrid.layoutManager = LinearLayoutManager(this)
        rvGrid.adapter = gridAdapter
    }

    private fun setupListeners() {
        btnInfo.setOnClickListener {
            startActivity(Intent(this, AboutActivity::class.java))
        }

        btnLock.setOnClickListener {
            val intent = Intent(this, PinLoginActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            startActivity(intent)
        }

        tabTransaksi.setOnClickListener { switchTab(ActiveTab.TRANSAKSI) }
        tabProduk.setOnClickListener { switchTab(ActiveTab.PRODUK) }
        tabReseller.setOnClickListener { switchTab(ActiveTab.RESELLER) }

        etFilterPrimary.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                renderCurrentTab()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        etFilterNote.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                renderCurrentTab()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        btnFilterDateRange.setOnClickListener {
            showDateRangeDialog()
        }

        btnClearFilter.setOnClickListener {
            etFilterPrimary.setText("")
            etFilterNote.setText("")
            filterStartMillis = null
            filterEndMillis = null
            updateDateRangeButtonLabel()
            gridAdapter.clearSelection()
            renderCurrentTab()
        }

        btnActionMenu.setOnClickListener { view ->
            showActionPopupMenu(view)
        }
    }

    private fun switchTab(tab: ActiveTab) {
        currentTab = tab
        gridAdapter.clearSelection()

        val activeColor = Color.parseColor("#0A3D91")
        val inactiveColor = Color.parseColor("#444444")

        tvTabTransaksi.setTextColor(if (tab == ActiveTab.TRANSAKSI) activeColor else inactiveColor)
        tvTabProduk.setTextColor(if (tab == ActiveTab.PRODUK) activeColor else inactiveColor)
        tvTabReseller.setTextColor(if (tab == ActiveTab.RESELLER) activeColor else inactiveColor)

        indTabTransaksi.visibility = if (tab == ActiveTab.TRANSAKSI) View.VISIBLE else View.INVISIBLE
        indTabProduk.visibility = if (tab == ActiveTab.PRODUK) View.VISIBLE else View.INVISIBLE
        indTabReseller.visibility = if (tab == ActiveTab.RESELLER) View.VISIBLE else View.INVISIBLE

        when (tab) {
            ActiveTab.TRANSAKSI -> {
                etFilterPrimary.hint = "Filter ID / Nama / Produk..."
                btnFilterDateRange.visibility = View.VISIBLE
                etFilterNote.visibility = View.GONE
            }
            ActiveTab.PRODUK -> {
                etFilterPrimary.hint = "Filter Kode / Nama Produk..."
                btnFilterDateRange.visibility = View.GONE
                etFilterNote.visibility = View.GONE
            }
            ActiveTab.RESELLER -> {
                etFilterPrimary.hint = "Filter ID / Nama..."
                btnFilterDateRange.visibility = View.GONE
                etFilterNote.visibility = View.VISIBLE
            }
        }

        refreshAll()
    }

    private fun refreshAll() {
        updateTopSummaryBanner()
        renderCurrentTab()
    }

    private fun updateTopSummaryBanner() {
        val products = repo.getAllProducts()
        val resellers = repo.getAllResellers()
        val transactions = repo.getAllTransactions()

        val gudangStock = products.sumOf { it.stockWarehouse }
        val outsideStock = resellers.sumOf { repo.getResellerHeldStock(it.id) }
        val totalSetoran = transactions
            .filter { it.type.equals("SETOR", ignoreCase = true) }
            .sumOf { it.amount }
        val totalPiutang = resellers.sumOf { repo.getResellerDebt(it.id) }

        tvStockSummary.text = "Gudang: ${currencyFormat.format(gudangStock)} • Di Luar: ${currencyFormat.format(outsideStock)}"
        tvFinanceSummary.text = "Setoran: Rp ${currencyFormat.format(totalSetoran)} • Piutang: Rp ${currencyFormat.format(totalPiutang)}"
    }

    private fun renderCurrentTab() {
        when (currentTab) {
            ActiveTab.TRANSAKSI -> renderTransaksiTab()
            ActiveTab.PRODUK -> renderProdukTab()
            ActiveTab.RESELLER -> renderResellerTab()
        }
    }

    // =========================================================================
    // TAB 1: TRANSAKSI (Tanpa Kolom No + Sortir Header + Filter Rentang Tgl)
    // =========================================================================
    private fun getTransaksiColumns(): List<GridColumn> = listOf(
        GridColumn("Tgl", widthDp = 92, gravity = Gravity.START or Gravity.CENTER_VERTICAL),
        GridColumn("ID / Pelanggan", widthDp = 148, gravity = Gravity.START or Gravity.CENTER_VERTICAL),
        GridColumn("Produk", widthDp = 152, gravity = Gravity.START or Gravity.CENTER_VERTICAL),
        GridColumn("Qty", widthDp = 64, gravity = Gravity.END or Gravity.CENTER_VERTICAL),
        GridColumn("Nominal", widthDp = 104, gravity = Gravity.END or Gravity.CENTER_VERTICAL),
        GridColumn("Ket", widthDp = 120, gravity = Gravity.START or Gravity.CENTER_VERTICAL)
    )

    private fun renderTransaksiTab() {
        val columns = getTransaksiColumns()
        OtomaxGridAdapter.buildHeaderView(
            container = gridHeaderContainer,
            columns = columns,
            sortColIndex = trxSortCol,
            sortAscending = trxSortAsc
        ) { clickedCol ->
            if (trxSortCol == clickedCol) {
                trxSortAsc = !trxSortAsc
            } else {
                trxSortCol = clickedCol
                trxSortAsc = true
            }
            renderTransaksiTab()
        }

        val query = etFilterPrimary.text.toString().trim().lowercase(Locale.getDefault())
        var list = repo.getAllTransactions().filter { trx ->
            val matchText = query.isEmpty() ||
                trx.resellerId.lowercase(Locale.getDefault()).contains(query) ||
                trx.resellerName.lowercase(Locale.getDefault()).contains(query) ||
                trx.productName.lowercase(Locale.getDefault()).contains(query) ||
                trx.type.lowercase(Locale.getDefault()).contains(query) ||
                trx.note.lowercase(Locale.getDefault()).contains(query)

            val matchStart = filterStartMillis == null || trx.timestamp >= filterStartMillis!!
            val matchEnd = filterEndMillis == null || trx.timestamp <= filterEndMillis!!

            matchText && matchStart && matchEnd
        }

        // Default: transaksi terbaru di atas; jika header diklik: urutkan sesuai kolom
        list = when (trxSortCol) {
            0 -> if (trxSortAsc) list.sortedBy { it.timestamp } else list.sortedByDescending { it.timestamp }
            1 -> if (trxSortAsc) list.sortedBy { "${it.resellerId} ${it.resellerName}".lowercase() }
                 else list.sortedByDescending { "${it.resellerId} ${it.resellerName}".lowercase() }
            2 -> if (trxSortAsc) list.sortedBy { "[${it.type}] ${it.productName}".lowercase() }
                 else list.sortedByDescending { "[${it.type}] ${it.productName}".lowercase() }
            3 -> if (trxSortAsc) list.sortedBy { it.qty } else list.sortedByDescending { it.qty }
            4 -> if (trxSortAsc) list.sortedBy { it.amount } else list.sortedByDescending { it.amount }
            5 -> if (trxSortAsc) list.sortedBy { it.note.lowercase() } else list.sortedByDescending { it.note.lowercase() }
            else -> list.sortedByDescending { it.timestamp }
        }

        displayedTransactions = list

        val rows = list.map { trx ->
            val dateStr = fullDateFormat.format(Date(trx.timestamp))
            val targetStr = if (trx.resellerId.equals("GUDANG", ignoreCase = true)) {
                "GUDANG • ${trx.resellerName}"
            } else {
                "${trx.resellerId} • ${trx.resellerName}"
            }
            val prodStr = "[${trx.type.uppercase()}] ${trx.productName}"
            val qtyPrefix = when (trx.type.uppercase()) {
                "MASUK", "AMBIL" -> "+"
                "SETOR", "RETUR" -> "-"
                else -> ""
            }
            val qtyStr = if (trx.qty != 0) "$qtyPrefix${currencyFormat.format(trx.qty)}" else "-"
            val amountStr = if (trx.amount > 0L) "Rp ${currencyFormat.format(trx.amount)}" else "-"

            val typeColor = when (trx.type.uppercase()) {
                "SETOR" -> Color.parseColor("#0A3D91")
                "MASUK" -> Color.parseColor("#1B5E20")
                "RETUR" -> Color.parseColor("#B71C1C")
                "AMBIL" -> Color.parseColor("#E65100")
                else -> Color.parseColor("#111111")
            }

            GridRow(
                id = trx.id,
                cells = listOf(dateStr, targetStr, prodStr, qtyStr, amountStr, trx.note),
                cellColors = listOf(null, null, typeColor, typeColor, null, Color.parseColor("#555555")),
                cellBold = listOf(false, true, true, true, false, false)
            )
        }

        gridAdapter.submitData(columns, rows, keepSelection = true)

        val totalBayarFiltered = list
            .filter { it.type.equals("SETOR", ignoreCase = true) }
            .sumOf { it.amount }
        tvFooterSummary.text = "Jumlah data: ${list.size} • Total Bayar: Rp ${currencyFormat.format(totalBayarFiltered)}"
    }

    // =========================================================================
    // TAB 2: PRODUK (Sortir Header Kolom)
    // =========================================================================
    private fun getProdukColumns(): List<GridColumn> = listOf(
        GridColumn("Kode", widthDp = 76, gravity = Gravity.START or Gravity.CENTER_VERTICAL),
        GridColumn("Nama Produk", widthDp = 156, gravity = Gravity.START or Gravity.CENTER_VERTICAL),
        GridColumn("Harga", widthDp = 96, gravity = Gravity.END or Gravity.CENTER_VERTICAL),
        GridColumn("Gudang", widthDp = 76, gravity = Gravity.END or Gravity.CENTER_VERTICAL),
        GridColumn("Di Luar", widthDp = 76, gravity = Gravity.END or Gravity.CENTER_VERTICAL)
    )

    private fun renderProdukTab() {
        val columns = getProdukColumns()
        OtomaxGridAdapter.buildHeaderView(
            container = gridHeaderContainer,
            columns = columns,
            sortColIndex = prodSortCol,
            sortAscending = prodSortAsc
        ) { clickedCol ->
            if (prodSortCol == clickedCol) {
                prodSortAsc = !prodSortAsc
            } else {
                prodSortCol = clickedCol
                prodSortAsc = true
            }
            renderProdukTab()
        }

        val query = etFilterPrimary.text.toString().trim().lowercase(Locale.getDefault())
        var list = repo.getAllProducts().filter { prod ->
            query.isEmpty() ||
                prod.code.lowercase(Locale.getDefault()).contains(query) ||
                prod.name.lowercase(Locale.getDefault()).contains(query)
        }

        list = when (prodSortCol) {
            0 -> if (prodSortAsc) list.sortedBy { it.code.lowercase() } else list.sortedByDescending { it.code.lowercase() }
            1 -> if (prodSortAsc) list.sortedBy { it.name.lowercase() } else list.sortedByDescending { it.name.lowercase() }
            2 -> if (prodSortAsc) list.sortedBy { it.price } else list.sortedByDescending { it.price }
            3 -> if (prodSortAsc) list.sortedBy { it.stockWarehouse } else list.sortedByDescending { it.stockWarehouse }
            4 -> if (prodSortAsc) list.sortedBy { repo.getProductOutsideStock(it.id) }
                 else list.sortedByDescending { repo.getProductOutsideStock(it.id) }
            else -> list
        }

        displayedProducts = list

        val rows = list.map { prod ->
            val outsideQty = repo.getProductOutsideStock(prod.id)
            GridRow(
                id = prod.id,
                cells = listOf(
                    prod.code,
                    prod.name,
                    "Rp ${currencyFormat.format(prod.price)}",
                    "${currencyFormat.format(prod.stockWarehouse)} pcs",
                    "${currencyFormat.format(outsideQty)} pcs"
                ),
                cellColors = listOf(
                    Color.parseColor("#0A3D91"),
                    null,
                    null,
                    if (prod.stockWarehouse <= 5) Color.parseColor("#B71C1C") else Color.parseColor("#1B5E20"),
                    null
                ),
                cellBold = listOf(true, true, false, true, false),
                isWarning = prod.stockWarehouse <= 0
            )
        }

        gridAdapter.submitData(columns, rows, keepSelection = true)
        val totalGudang = list.sumOf { it.stockWarehouse }
        tvFooterSummary.text = "Jumlah produk: ${list.size} • Total Gudang: ${currencyFormat.format(totalGudang)} pcs"
    }

    // =========================================================================
    // TAB 3: RESELLER (Tanpa Kolom No + Sortir Header + Long-Press Rincian)
    // =========================================================================
    private fun getResellerColumns(): List<GridColumn> = listOf(
        GridColumn("ID", widthDp = 68, gravity = Gravity.START or Gravity.CENTER_VERTICAL),
        GridColumn("Nama", widthDp = 158, gravity = Gravity.START or Gravity.CENTER_VERTICAL),
        GridColumn("Jumlah Stok", widthDp = 96, gravity = Gravity.END or Gravity.CENTER_VERTICAL),
        GridColumn("Sisa Utang", widthDp = 112, gravity = Gravity.END or Gravity.CENTER_VERTICAL),
        GridColumn("Catatan", widthDp = 110, gravity = Gravity.START or Gravity.CENTER_VERTICAL)
    )

    private fun renderResellerTab() {
        val columns = getResellerColumns()
        OtomaxGridAdapter.buildHeaderView(
            container = gridHeaderContainer,
            columns = columns,
            sortColIndex = resSortCol,
            sortAscending = resSortAsc
        ) { clickedCol ->
            if (resSortCol == clickedCol) {
                resSortAsc = !resSortAsc
            } else {
                resSortCol = clickedCol
                resSortAsc = true
            }
            renderResellerTab()
        }

        val queryPrimary = etFilterPrimary.text.toString().trim().lowercase(Locale.getDefault())
        val queryNote = etFilterNote.text.toString().trim().lowercase(Locale.getDefault())

        var list = repo.getAllResellers().filter { res ->
            val displayName = "${res.name} [${res.category}]".lowercase(Locale.getDefault())
            val matchPrimary = queryPrimary.isEmpty() ||
                res.id.lowercase(Locale.getDefault()).contains(queryPrimary) ||
                displayName.contains(queryPrimary)
            val matchNote = queryNote.isEmpty() ||
                res.note.lowercase(Locale.getDefault()).contains(queryNote)
            matchPrimary && matchNote
        }

        list = when (resSortCol) {
            0 -> if (resSortAsc) list.sortedBy { it.id.lowercase() } else list.sortedByDescending { it.id.lowercase() }
            1 -> if (resSortAsc) list.sortedBy { it.name.lowercase() } else list.sortedByDescending { it.name.lowercase() }
            2 -> if (resSortAsc) list.sortedBy { repo.getResellerHeldStock(it.id) }
                 else list.sortedByDescending { repo.getResellerHeldStock(it.id) }
            3 -> if (resSortAsc) list.sortedBy { repo.getResellerDebt(it.id) }
                 else list.sortedByDescending { repo.getResellerDebt(it.id) }
            4 -> if (resSortAsc) list.sortedBy { it.note.lowercase() } else list.sortedByDescending { it.note.lowercase() }
            else -> list
        }

        displayedResellers = list

        val rows = list.map { res ->
            val heldStock = repo.getResellerHeldStock(res.id)
            val debt = repo.getResellerDebt(res.id)
            val nameWithCat = if (res.category.isNotBlank()) "${res.name} [${res.category}]" else res.name

            GridRow(
                id = res.id,
                cells = listOf(
                    res.id,
                    nameWithCat,
                    "${currencyFormat.format(heldStock)} pcs",
                    "Rp ${currencyFormat.format(debt)}",
                    res.note
                ),
                cellColors = listOf(
                    Color.parseColor("#0A3D91"),
                    null,
                    null,
                    if (debt > 0L) Color.parseColor("#B71C1C") else Color.parseColor("#1B5E20"),
                    Color.parseColor("#555555")
                ),
                cellBold = listOf(true, true, true, true, false)
            )
        }

        gridAdapter.submitData(columns, rows, keepSelection = true)
        val totalDebtFiltered = list.sumOf { repo.getResellerDebt(it.id) }
        tvFooterSummary.text = "Jumlah reseller: ${list.size} • Total Piutang: Rp ${currencyFormat.format(totalDebtFiltered)}"
    }

    // =========================================================================
    // LONG-PRESS CONTEXT MENU (Reseller: Rincian Sales di Urutan Teratas)
    // =========================================================================
    private fun handleRowLongPress(rowIndex: Int) {
        when (currentTab) {
            ActiveTab.TRANSAKSI -> {
                val trx = displayedTransactions.getOrNull(rowIndex) ?: return
                val options = arrayOf(
                    "🖨️ Cetak / Share Struk",
                    "🗑️ Hapus Transaksi"
                )
                AlertDialog.Builder(this)
                    .setTitle("${trx.resellerId} • ${trx.productName}")
                    .setItems(options) { _, which ->
                        when (which) {
                            0 -> ReceiptPrinterHelper.showReceiptDialog(this, repo, trx)
                            1 -> confirmDeleteTransaction(trx)
                        }
                    }
                    .show()
            }

            ActiveTab.PRODUK -> {
                val prod = displayedProducts.getOrNull(rowIndex) ?: return
                val options = arrayOf(
                    "📦 Tambah Stok Masuk Gudang",
                    "✏️ Edit Produk",
                    "🗑️ Hapus Produk"
                )
                AlertDialog.Builder(this)
                    .setTitle("${prod.code} - ${prod.name}")
                    .setItems(options) { _, which ->
                        when (which) {
                            0 -> StockerDialogs.showStockInDialog(this, repo, prod) { refreshAll() }
                            1 -> StockerDialogs.showEditProductDialog(this, repo, prod) { refreshAll() }
                            2 -> confirmDeleteProduct(prod)
                        }
                    }
                    .show()
            }

            ActiveTab.RESELLER -> {
                val res = displayedResellers.getOrNull(rowIndex) ?: return
                // Rincian Sales ditaruh di paling atas sesuai kesepakatan
                val options = arrayOf(
                    "📄 Rincian Sales",
                    "📤 Ambil Barang (Stok Keluar)",
                    "💰 Input Setoran",
                    "↩️ Input Retur Barang",
                    "✏️ Edit Data Reseller",
                    "🗑️ Hapus Reseller"
                )
                AlertDialog.Builder(this)
                    .setTitle("${res.id} - ${res.name}")
                    .setItems(options) { _, which ->
                        when (which) {
                            0 -> StockerDialogs.showResellerDetailDialog(this, repo, res)
                            1 -> StockerDialogs.showTransactionDialog(this, repo, "AMBIL", res) { refreshAll() }
                            2 -> StockerDialogs.showTransactionDialog(this, repo, "SETOR", res) { refreshAll() }
                            3 -> StockerDialogs.showTransactionDialog(this, repo, "RETUR", res) { refreshAll() }
                            4 -> StockerDialogs.showEditResellerDialog(this, repo, res) { refreshAll() }
                            5 -> confirmDeleteReseller(res)
                        }
                    }
                    .show()
            }
        }
    }

    // =========================================================================
    // TOMBOL + AKSI (Ringkas tanpa duplikat Long-Press + Export JPG & PDF)
    // =========================================================================
    private fun showActionPopupMenu(anchor: View) {
        val popup = PopupMenu(this, anchor)

        when (currentTab) {
            ActiveTab.TRANSAKSI -> {
                popup.menu.add(0, 101, 1, "📤 Input Ambil Barang")
                popup.menu.add(0, 102, 2, "💰 Input Setoran")
                popup.menu.add(0, 103, 3, "↩️ Input Retur")
                popup.menu.add(0, 104, 4, "📦 Stok Masuk Gudang")
            }
            ActiveTab.PRODUK -> {
                popup.menu.add(0, 201, 1, "➕ Tambah Produk Baru")
                popup.menu.add(0, 202, 2, "📦 Stok Masuk Gudang")
            }
            ActiveTab.RESELLER -> {
                popup.menu.add(0, 301, 1, "➕ Tambah Reseller Baru")
            }
        }

        // Opsi Export JPG & PDF sesuai data terfilter aktif di semua tab
        popup.menu.add(1, 901, 10, "🖼️ Save / Share JPG")
        popup.menu.add(1, 902, 11, "📑 Save / Share PDF")
        popup.menu.add(2, 903, 12, "💾 Backup / Restore Data")

        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                101 -> StockerDialogs.showTransactionDialog(this, repo, "AMBIL", null) { refreshAll() }
                102 -> StockerDialogs.showTransactionDialog(this, repo, "SETOR", null) { refreshAll() }
                103 -> StockerDialogs.showTransactionDialog(this, repo, "RETUR", null) { refreshAll() }
                104, 202 -> StockerDialogs.showStockInDialog(this, repo, null) { refreshAll() }
                201 -> StockerDialogs.showAddProductDialog(this, repo) { refreshAll() }
                301 -> StockerDialogs.showAddResellerDialog(this, repo) { refreshAll() }
                901 -> exportCurrentTab(asPdf = false)
                902 -> exportCurrentTab(asPdf = true)
                903 -> StockerDialogs.showBackupRestoreDialog(this, repo) { refreshAll() }
            }
            true
        }
        popup.show()
    }

    private fun exportCurrentTab(asPdf: Boolean) {
        when (currentTab) {
            ActiveTab.TRANSAKSI -> {
                val cols = getTransaksiColumns()
                val rows = displayedTransactions.map { trx ->
                    val dateStr = fullDateFormat.format(Date(trx.timestamp))
                    val targetStr = if (trx.resellerId.equals("GUDANG", ignoreCase = true)) {
                        "GUDANG • ${trx.resellerName}"
                    } else {
                        "${trx.resellerId} • ${trx.resellerName}"
                    }
                    val prodStr = "[${trx.type.uppercase()}] ${trx.productName}"
                    val qtyPrefix = when (trx.type.uppercase()) {
                        "MASUK", "AMBIL" -> "+"
                        "SETOR", "RETUR" -> "-"
                        else -> ""
                    }
                    val qtyStr = if (trx.qty != 0) "$qtyPrefix${currencyFormat.format(trx.qty)}" else "-"
                    val amountStr = if (trx.amount > 0L) "Rp ${currencyFormat.format(trx.amount)}" else "-"
                    GridRow(trx.id, listOf(dateStr, targetStr, prodStr, qtyStr, amountStr, trx.note))
                }
                val dateInfo = if (filterStartMillis != null || filterEndMillis != null) {
                    "Periode: ${btnFilterDateRange.text}"
                } else {
                    "Semua Tanggal"
                }
                val sub = "$dateInfo • ${tvFooterSummary.text}"
                if (asPdf) {
                    TableExportHelper.exportAndSharePdf(this, "Laporan Transaksi Stocker", sub, cols, rows)
                } else {
                    TableExportHelper.exportAndShareJpg(this, "Laporan Transaksi Stocker", sub, cols, rows)
                }
            }

            ActiveTab.PRODUK -> {
                val cols = getProdukColumns()
                val rows = displayedProducts.map { prod ->
                    val outsideQty = repo.getProductOutsideStock(prod.id)
                    GridRow(
                        prod.id,
                        listOf(
                            prod.code,
                            prod.name,
                            "Rp ${currencyFormat.format(prod.price)}",
                            "${currencyFormat.format(prod.stockWarehouse)} pcs",
                            "${currencyFormat.format(outsideQty)} pcs"
                        )
                    )
                }
                val sub = tvFooterSummary.text.toString()
                if (asPdf) {
                    TableExportHelper.exportAndSharePdf(this, "Laporan Stok Produk Stocker", sub, cols, rows)
                } else {
                    TableExportHelper.exportAndShareJpg(this, "Laporan Stok Produk Stocker", sub, cols, rows)
                }
            }

            ActiveTab.RESELLER -> {
                val cols = getResellerColumns()
                val rows = displayedResellers.map { res ->
                    val heldStock = repo.getResellerHeldStock(res.id)
                    val debt = repo.getResellerDebt(res.id)
                    val nameWithCat = if (res.category.isNotBlank()) "${res.name} [${res.category}]" else res.name
                    GridRow(
                        res.id,
                        listOf(
                            res.id,
                            nameWithCat,
                            "${currencyFormat.format(heldStock)} pcs",
                            "Rp ${currencyFormat.format(debt)}",
                            res.note
                        )
                    )
                }
                val sub = tvFooterSummary.text.toString()
                if (asPdf) {
                    TableExportHelper.exportAndSharePdf(this, "Laporan Reseller Stocker", sub, cols, rows)
                } else {
                    TableExportHelper.exportAndShareJpg(this, "Laporan Reseller Stocker", sub, cols, rows)
                }
            }
        }
    }

    // =========================================================================
    // DIALOG FILTER RENTANG TANGGAL (Dari X sampai Y)
    // =========================================================================
    private fun showDateRangeDialog() {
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

        val btnStart = Button(this).apply {
            text = if (filterStartMillis != null) {
                "Dari Tanggal: ${fullDateFormat.format(Date(filterStartMillis!!))}"
            } else {
                "Pilih Dari Tanggal..."
            }
        }

        val btnEnd = Button(this).apply {
            text = if (filterEndMillis != null) {
                "Sampai Tanggal: ${fullDateFormat.format(Date(filterEndMillis!!))}"
            } else {
                "Pilih Sampai Tanggal..."
            }
        }

        var tempStart = filterStartMillis
        var tempEnd = filterEndMillis

        btnStart.setOnClickListener {
            DatePickerDialog(
                this,
                { _, year, month, dayOfMonth ->
                    calStart.set(year, month, dayOfMonth, 0, 0, 0)
                    calStart.set(Calendar.MILLISECOND, 0)
                    tempStart = calStart.timeInMillis
                    btnStart.text = "Dari Tanggal: ${fullDateFormat.format(Date(tempStart!!))}"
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
                    btnEnd.text = "Sampai Tanggal: ${fullDateFormat.format(Date(tempEnd!!))}"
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
                updateDateRangeButtonLabel()
                renderTransaksiTab()
            }
            .setNeutralButton("Reset") { _, _ ->
                filterStartMillis = null
                filterEndMillis = null
                updateDateRangeButtonLabel()
                renderTransaksiTab()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun updateDateRangeButtonLabel() {
        btnFilterDateRange.text = when {
            filterStartMillis != null && filterEndMillis != null ->
                "${shortDateFormat.format(Date(filterStartMillis!!))} - ${shortDateFormat.format(Date(filterEndMillis!!))}"
            filterStartMillis != null ->
                "Mulai ${shortDateFormat.format(Date(filterStartMillis!!))}"
            filterEndMillis != null ->
                "s/d ${shortDateFormat.format(Date(filterEndMillis!!))}"
            else -> "Semua Tanggal"
        }
    }

    // =========================================================================
    // KONFIRMASI HAPUS ITEM
    // =========================================================================
    private fun confirmDeleteTransaction(trx: TransactionItem) {
        AlertDialog.Builder(this)
            .setTitle("Hapus Transaksi?")
            .setMessage("Yakin menghapus transaksi ${trx.resellerId} (${trx.productName})?")
            .setPositiveButton("Hapus") { _, _ ->
                repo.deleteTransaction(trx.id)
                refreshAll()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun confirmDeleteProduct(prod: ProductItem) {
        AlertDialog.Builder(this)
            .setTitle("Hapus Produk?")
            .setMessage("Yakin menghapus produk ${prod.code} - ${prod.name}?")
            .setPositiveButton("Hapus") { _, _ ->
                repo.deleteProduct(prod.id)
                refreshAll()
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun confirmDeleteReseller(res: ResellerItem) {
        AlertDialog.Builder(this)
            .setTitle("Hapus Reseller?")
            .setMessage("Yakin menghapus reseller ${res.id} - ${res.name}?")
            .setPositiveButton("Hapus") { _, _ ->
                repo.deleteReseller(res.id)
                refreshAll()
            }
            .setNegativeButton("Batal", null)
            .show()
    }
}

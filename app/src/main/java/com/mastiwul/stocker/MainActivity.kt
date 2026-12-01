package com.mastiwul.stocker

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.PopupMenu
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
import com.mastiwul.stocker.model.PartyType
import com.mastiwul.stocker.print.ReceiptPrinterHelper
import com.mastiwul.stocker.ui.OtomaxGridAdapter
import com.mastiwul.stocker.ui.StockerDialogs
import java.io.File
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var repo: StockerRepository
    private lateinit var gridAdapter: OtomaxGridAdapter
    private lateinit var dialogs: StockerDialogs
    private lateinit var printerHelper: ReceiptPrinterHelper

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
    private val rupiahFmt = NumberFormat.getNumberInstance(Locale("id", "ID"))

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

        gridAdapter = OtomaxGridAdapter(
            context = this,
            onRowClick = { row -> row.onClick?.invoke() },
            onRowLongClick = { view, row -> row.onLongClick?.invoke(view) }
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
                binding.llProductSubMenu.visibility =
                    if (currentTab == ViewTab.PRODUK) View.VISIBLE else View.GONE
                binding.etFilterNote.visibility =
                    if (currentTab == ViewTab.RESELLER) View.VISIBLE else View.GONE
                refreshDashboard()
            }

            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })

        binding.btnSubProductList.setOnClickListener {
            productSubTab = ProductSubTab.LIST_PRODUK
            updateProductSubButtons()
            refreshDashboard()
        }

        binding.btnSubProductStock.setOnClickListener {
            productSubTab = ProductSubTab.REKAP_STOK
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
        }

        binding.btnPopupAction.setOnClickListener { anchor ->
            val popup = PopupMenu(this, anchor)
            popup.menu.add(0, 10, 0, "Catat Pengambilan Barang")
            popup.menu.add(0, 11, 1, "Catat Setoran / Pembayaran")
            popup.menu.add(0, 12, 2, "Catat Retur Barang (Potong Utang)")
            popup.menu.add(0, 13, 3, "Tambah Stok Masuk Gudang")
            popup.menu.add(0, 14, 4, "+ Tambah Produk Baru")
            popup.menu.add(0, 15, 5, "+ Tambah Reseller / Pelanggan")
            popup.menu.add(0, 16, 6, "Ekspor / Impor Data (Excel & JSON)")
            popup.menu.add(0, 17, 7, "Maintenance / Hapus Data")
            popup.menu.add(0, 18, 8, "Kelola Master & Ubah PIN")
            popup.setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    10 -> dialogs.showPickupDialog()
                    11 -> dialogs.showDepositDialog()
                    12 -> dialogs.showReturnDialog()
                    13 -> dialogs.showStockInDialog()
                    14 -> dialogs.showAddOrEditItemDialog(null)
                    15 -> dialogs.showAddOrEditPartyDialog(null)
                    16 -> dialogs.showExportImportDialog()
                    17 -> dialogs.showMaintenanceDialog()
                    18 -> dialogs.showMasterManagerDialog()
                }
                true
            }
            popup.show()
        }

        updateProductSubButtons()
        refreshDashboard()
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
                    OtomaxGridAdapter.ColumnSpec("No", 46, Gravity.CENTER),
                    OtomaxGridAdapter.ColumnSpec("Tgl", 92, Gravity.START or Gravity.CENTER_VERTICAL),
                    OtomaxGridAdapter.ColumnSpec("ID / Pelanggan", 145, Gravity.START or Gravity.CENTER_VERTICAL),
                    OtomaxGridAdapter.ColumnSpec("Produk", 125, Gravity.START or Gravity.CENTER_VERTICAL),
                    OtomaxGridAdapter.ColumnSpec("Pcs", 64, Gravity.END or Gravity.CENTER_VERTICAL),
                    OtomaxGridAdapter.ColumnSpec("Bayar (Rp)", 90, Gravity.END or Gravity.CENTER_VERTICAL),
                    OtomaxGridAdapter.ColumnSpec("Sisa Stok", 76, Gravity.END or Gravity.CENTER_VERTICAL),
                    OtomaxGridAdapter.ColumnSpec("Sisa Utang", 96, Gravity.END or Gravity.CENTER_VERTICAL)
                )
                gridAdapter.buildHeaderInto(binding.llTableHeader, cols)

                val allLedger = repo.computeTransactionLedger()
                val filtered = if (q.isBlank()) {
                    allLedger
                } else {
                    allLedger.filter {
                        it.partyCode.lowercase().contains(q) ||
                            it.partyName.lowercase().contains(q) ||
                            it.itemCode.lowercase().contains(q) ||
                            it.itemName.lowercase().contains(q) ||
                            it.date.lowercase().contains(q) ||
                            it.kind.lowercase().contains(q)
                    }
                }

                val rows = filtered.mapIndexed { idx, tx ->
                    val photoBadge = if (tx.photoPath.isNotBlank()) " [F]" else ""
                    val kindColor = when (tx.kind) {
                        "AMBIL" -> Color.parseColor("#1D4ED8")
                        "SETOR" -> Color.parseColor("#16A34A")
                        "RETUR" -> Color.parseColor("#DC2626")
                        else -> Color.parseColor("#0F172A")
                    }
                    val debtColor = if (tx.isCustomerTx && tx.remainingCustomerDebt > 0L) {
                        Color.parseColor("#D97706")
                    } else {
                        Color.parseColor("#16A34A")
                    }

                    OtomaxGridAdapter.GridRow(
                        cells = listOf(
                            "${idx + 1}",
                            tx.date,
                            "${tx.partyCode} • ${tx.partyName}",
                            "[${tx.kind}] ${tx.itemName}$photoBadge",
                            tx.pcsText,
                            if (tx.paidAmount > 0L) rupiahFmt.format(tx.paidAmount) else "0",
                            tx.remainingCustomerStockText,
                            if (tx.isCustomerTx) rupiahFmt.format(tx.remainingCustomerDebt) else "-"
                        ),
                        textColors = listOf(
                            Color.parseColor("#334155"),
                            Color.parseColor("#0F172A"),
                            Color.parseColor("#0F172A"),
                            kindColor,
                            kindColor,
                            if (tx.paidAmount > 0L) Color.parseColor("#16A34A") else Color.parseColor("#64748B"),
                            Color.parseColor("#0F172A"),
                            debtColor
                        ),
                        onClick = {
                            dialogs.showDetailAndPhotoDialog(
                                title = tx.detailTitle,
                                detailText = tx.detailText,
                                photoPath = tx.photoPath,
                                printableTx = tx
                            )
                        }
                    )
                }

                gridAdapter.submitTable(cols, rows)
                val sumBayar = filtered.sumOf { it.paidAmount }
                binding.tvBottomStatus.text = "Jumlah data: ${rows.size} • Total Bayar: Rp ${rupiahFmt.format(sumBayar)}"
            }

            ViewTab.PRODUK -> {
                val filteredItems = if (q.isBlank()) {
                    itemSummaries
                } else {
                    itemSummaries.filter {
                        it.item.code.lowercase().contains(q) ||
                            it.item.name.lowercase().contains(q)
                    }
                }

                if (productSubTab == ProductSubTab.LIST_PRODUK) {
                    val cols = listOf(
                        OtomaxGridAdapter.ColumnSpec("No", 44, Gravity.CENTER),
                        OtomaxGridAdapter.ColumnSpec("Kode", 76, Gravity.START or Gravity.CENTER_VERTICAL),
                        OtomaxGridAdapter.ColumnSpec("Nama Produk", 155, Gravity.START or Gravity.CENTER_VERTICAL),
                        OtomaxGridAdapter.ColumnSpec("Kemasan", 112, Gravity.START or Gravity.CENTER_VERTICAL),
                        OtomaxGridAdapter.ColumnSpec("Harga (Rp)", 95, Gravity.END or Gravity.CENTER_VERTICAL)
                    )
                    gridAdapter.buildHeaderInto(binding.llTableHeader, cols)

                    val rows = filteredItems.mapIndexed { idx, isum ->
                        OtomaxGridAdapter.GridRow(
                            cells = listOf(
                                "${idx + 1}",
                                isum.item.code,
                                isum.item.name,
                                "1 ${isum.item.packUnit} = ${isum.item.unitsPerPack} ${isum.item.baseUnit}",
                                rupiahFmt.format(isum.item.defaultPrice)
                            ),
                            onClick = {
                                dialogs.showAddOrEditItemDialog(isum.item)
                            },
                            onLongClick = { anchorView ->
                                showProductContextMenu(anchorView, isum.item.id, isum.item.name, idx)
                            }
                        )
                    }
                    gridAdapter.submitTable(cols, rows)
                    binding.tvBottomStatus.text = "List Produk: ${rows.size} item (Tahan baris utk aksi)"
                } else {
                    val cols = listOf(
                        OtomaxGridAdapter.ColumnSpec("No", 44, Gravity.CENTER),
                        OtomaxGridAdapter.ColumnSpec("Kode", 72, Gravity.START or Gravity.CENTER_VERTICAL),
                        OtomaxGridAdapter.ColumnSpec("Nama Produk", 145, Gravity.START or Gravity.CENTER_VERTICAL),
                        OtomaxGridAdapter.ColumnSpec("Masuk", 66, Gravity.END or Gravity.CENTER_VERTICAL),
                        OtomaxGridAdapter.ColumnSpec("Keluar", 66, Gravity.END or Gravity.CENTER_VERTICAL),
                        OtomaxGridAdapter.ColumnSpec("Retur", 62, Gravity.END or Gravity.CENTER_VERTICAL),
                        OtomaxGridAdapter.ColumnSpec("Sisa Gudang", 86, Gravity.END or Gravity.CENTER_VERTICAL)
                    )
                    gridAdapter.buildHeaderInto(binding.llTableHeader, cols)

                    val rows = filteredItems.mapIndexed { idx, isum ->
                        val isLow = isum.warehouseStock <= isum.item.minStockAlert
                        OtomaxGridAdapter.GridRow(
                            cells = listOf(
                                "${idx + 1}",
                                isum.item.code,
                                isum.item.name,
                                rupiahFmt.format(isum.totalStockIn),
                                rupiahFmt.format(isum.totalPickedUp),
                                rupiahFmt.format(isum.totalReturned),
                                "${rupiahFmt.format(isum.warehouseStock)} ${isum.item.baseUnit}"
                            ),
                            textColors = listOf(
                                Color.parseColor("#334155"),
                                Color.parseColor("#0F172A"),
                                Color.parseColor("#0F172A"),
                                Color.parseColor("#1D4ED8"),
                                Color.parseColor("#D97706"),
                                Color.parseColor("#16A34A"),
                                if (isLow) Color.parseColor("#DC2626") else Color.parseColor("#16A34A")
                            ),
                            onClick = {
                                dialogs.showDetailAndPhotoDialog(
                                    title = "Rekap Stok: ${isum.item.code} - ${isum.item.name}",
                                    detailText = """
                                        Total Masuk Gudang: ${rupiahFmt.format(isum.totalStockIn)} ${isum.item.baseUnit}
                                        Total Keluar / Diambil: ${rupiahFmt.format(isum.totalPickedUp)} ${isum.item.baseUnit}
                                        Total Retur Kembali: ${rupiahFmt.format(isum.totalReturned)} ${isum.item.baseUnit}
                                        Sisa Stok Gudang: ${rupiahFmt.format(isum.warehouseStock)} ${isum.item.baseUnit}
                                        Estimasi Nilai Gudang: Rp ${rupiahFmt.format(isum.warehouseValue)}
                                    """.trimIndent(),
                                    photoPath = ""
                                )
                            },
                            onLongClick = { anchorView ->
                                showProductContextMenu(anchorView, isum.item.id, isum.item.name, idx)
                            }
                        )
                    }
                    gridAdapter.submitTable(cols, rows)
                    val sumStok = filteredItems.sumOf { it.warehouseStock }
                    binding.tvBottomStatus.text = "Jumlah produk: ${rows.size} • Total Sisa Gudang: ${rupiahFmt.format(sumStok)}"
                }
            }

            ViewTab.RESELLER -> {
                val cols = listOf(
                    OtomaxGridAdapter.ColumnSpec("No", 44, Gravity.CENTER),
                    OtomaxGridAdapter.ColumnSpec("ID", 72, Gravity.START or Gravity.CENTER_VERTICAL),
                    OtomaxGridAdapter.ColumnSpec("Nama", 145, Gravity.START or Gravity.CENTER_VERTICAL),
                    OtomaxGridAdapter.ColumnSpec("Jumlah Stok", 88, Gravity.END or Gravity.CENTER_VERTICAL),
                    OtomaxGridAdapter.ColumnSpec("Sisa Utang", 102, Gravity.END or Gravity.CENTER_VERTICAL),
                    OtomaxGridAdapter.ColumnSpec("Catatan", 130, Gravity.START or Gravity.CENTER_VERTICAL)
                )
                gridAdapter.buildHeaderInto(binding.llTableHeader, cols)

                val filteredParties = partySummaries.filter { ps ->
                    val matchIdOrName = q.isBlank() ||
                        ps.party.code.lowercase().contains(q) ||
                        ps.party.name.lowercase().contains(q)
                    val matchNote = qNote.isBlank() ||
                        ps.party.note.lowercase().contains(qNote)
                    matchIdOrName && matchNote
                }

                val rows = filteredParties.mapIndexed { idx, ps ->
                    val tag = if (ps.party.type == PartyType.SALES) "" else " [NON-SALES]"
                    val stokStr = formatStockNumber(ps.remainingUnitsHeld)
                    val debtColor = if (ps.remainingDebt > 0L) {
                        Color.parseColor("#D97706")
                    } else {
                        Color.parseColor("#16A34A")
                    }

                    OtomaxGridAdapter.GridRow(
                        cells = listOf(
                            "${idx + 1}",
                            ps.party.code,
                            "${ps.party.name}$tag",
                            "$stokStr pcs",
                            "Rp ${rupiahFmt.format(ps.remainingDebt)}",
                            ps.party.note.ifBlank { "-" }
                        ),
                        textColors = listOf(
                            Color.parseColor("#334155"),
                            Color.parseColor("#0D47A1"),
                            Color.parseColor("#0F172A"),
                            Color.parseColor("#0F172A"),
                            debtColor,
                            Color.parseColor("#475569")
                        ),
                        onClick = {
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
                        },
                        onLongClick = { anchorView ->
                            val popup = PopupMenu(this, anchorView)
                            popup.menu.add(0, 1, 0, "Catat Pengambilan (${ps.party.code})")
                            popup.menu.add(0, 2, 1, "Catat Setoran (${ps.party.code})")
                            popup.menu.add(0, 3, 2, "Catat Retur (${ps.party.code})")
                            popup.menu.add(0, 4, 3, "Edit Reseller")
                            popup.setOnMenuItemClickListener { m ->
                                when (m.itemId) {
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

                gridAdapter.submitTable(cols, rows)
                val sumStokRs = filteredParties.sumOf { it.remainingUnitsHeld.coerceAtLeast(0.0) }
                val sumUtangRs = filteredParties.sumOf { it.remainingDebt }.coerceAtLeast(0L)
                binding.tvBottomStatus.text =
                    "RS: ${rows.size} • Stok: ${formatStockNumber(sumStokRs)} pcs • Utang: Rp ${rupiahFmt.format(sumUtangRs)}"
            }
        }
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

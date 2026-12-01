package com.mastiwul.stocker

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.tabs.TabLayout
import com.mastiwul.stocker.about.AboutActivity
import com.mastiwul.stocker.auth.PinLoginActivity
import com.mastiwul.stocker.data.StockerRepository
import com.mastiwul.stocker.databinding.ActivityMainBinding
import com.mastiwul.stocker.model.PartyType
import com.mastiwul.stocker.ui.StockerDialogs
import java.io.File
import java.text.NumberFormat
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var repo: StockerRepository
    private lateinit var adapter: LedgerRowAdapter
    private lateinit var dialogs: StockerDialogs

    private enum class ViewTab {
        TRANSAKSI,
        PRODUK,
        RESELLER
    }

    private var currentTab = ViewTab.TRANSAKSI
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        repo = StockerRepository(this)
        dialogs = StockerDialogs(
            context = this,
            repo = repo,
            requestPhotoCapture = { prefix, onSaved ->
                launchPhotoChooser(prefix, onSaved)
            },
            onDataChanged = {
                refreshDashboard()
            }
        )

        binding.tvHeaderStatus.text = "v${BuildConfig.VERSION_NAME} • Offline Ready"

        adapter = LedgerRowAdapter(
            rows = emptyList(),
            onRowClick = { row -> row.onClick?.invoke() },
            onRowLongClick = { view, row -> row.onLongClick?.invoke(view) }
        )
        val layoutManager = LinearLayoutManager(this)
        binding.rvLedger.layoutManager = layoutManager
        binding.rvLedger.adapter = adapter
        binding.rvLedger.addItemDecoration(DividerItemDecoration(this, layoutManager.orientation))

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
                refreshDashboard()
            }

            override fun onTabUnselected(tab: TabLayout.Tab?) {}
            override fun onTabReselected(tab: TabLayout.Tab?) {}
        })

        binding.btnPopupAction.setOnClickListener { anchor ->
            val popup = PopupMenu(this, anchor)
            popup.menu.add(0, 10, 0, "Catat Pengambilan Barang")
            popup.menu.add(0, 11, 1, "Catat Setoran / Pembayaran")
            popup.menu.add(0, 12, 2, "Catat Retur Barang (Potong Piutang)")
            popup.menu.add(0, 13, 3, "Tambah Stok Masuk Gudang")
            popup.menu.add(0, 14, 4, "+ Tambah Produk Baru")
            popup.menu.add(0, 15, 5, "+ Tambah Reseller / Pelanggan")
            popup.menu.add(0, 16, 6, "Kelola Master & Ubah PIN")
            popup.setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    10 -> dialogs.showPickupDialog()
                    11 -> dialogs.showDepositDialog()
                    12 -> dialogs.showReturnDialog()
                    13 -> dialogs.showStockInDialog()
                    14 -> dialogs.showAddOrEditItemDialog(null)
                    15 -> dialogs.showAddOrEditPartyDialog(null)
                    16 -> dialogs.showMasterManagerDialog()
                }
                true
            }
            popup.show()
        }

        refreshDashboard()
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
        val totalDiLuar = itemSummaries.sumOf { it.distributedStock }
        val totalSetoranRp = partySummaries.sumOf { it.totalDeposit }
        val totalPiutangRp = partySummaries.sumOf { it.remainingDebt }.coerceAtLeast(0L)

        binding.tvSummaryTop.text = "Gudang: ${rupiahFmt.format(totalGudang)} • Di Luar: ${rupiahFmt.format(totalDiLuar)}"
        binding.tvSummaryBottom.text = "Setoran: Rp ${rupiahFmt.format(totalSetoranRp)} • Piutang: Rp ${rupiahFmt.format(totalPiutangRp)}"

        val rows = when (currentTab) {
            ViewTab.TRANSAKSI -> {
                val list = mutableListOf<LedgerRow>()
                repo.pickups.reversed().forEach { pk ->
                    val pName = repo.parties.find { it.id == pk.partyId }?.name ?: pk.partyId
                    val iName = repo.items.find { it.id == pk.itemId }?.name ?: pk.itemId
                    val photoTag = if (pk.photoPath.isNotBlank()) " [FOTO]" else ""
                    list.add(
                        LedgerRow(
                            title = "[AMBIL] ${pk.date} • $pName$photoTag",
                            subtitle = "$iName (${pk.qtyBase} unit @ Rp ${rupiahFmt.format(pk.unitPrice)})",
                            rightMain = "Rp ${rupiahFmt.format(pk.totalBill)}",
                            rightBadge = "TAGIHAN",
                            badgeColor = Color.parseColor("#1565C0"),
                            onClick = {
                                dialogs.showDetailAndPhotoDialog(
                                    title = "Detail Pengambilan",
                                    detailText = "Tanggal: ${pk.date}\nReseller/Pelanggan: $pName\nProduk: $iName\nJumlah: ${pk.qtyBase} unit\nHarga Satuan: Rp ${rupiahFmt.format(pk.unitPrice)}\nTotal Tagihan: Rp ${rupiahFmt.format(pk.totalBill)}\nCatatan: ${pk.note.ifBlank { "-" }}",
                                    photoPath = pk.photoPath,
                                    onDelete = { repo.pickups.removeAll { it.id == pk.id } }
                                )
                            }
                        )
                    )
                }
                repo.deposits.reversed().forEach { dp ->
                    val pName = repo.parties.find { it.id == dp.partyId }?.name ?: dp.partyId
                    val photoTag = if (dp.photoPath.isNotBlank()) " [FOTO]" else ""
                    list.add(
                        LedgerRow(
                            title = "[SETOR] ${dp.date} • $pName$photoTag",
                            subtitle = dp.note.ifBlank { "Setoran uang masuk" },
                            rightMain = "Rp ${rupiahFmt.format(dp.amount)}",
                            rightBadge = "MASUK",
                            badgeColor = Color.parseColor("#16A34A"),
                            onClick = {
                                dialogs.showDetailAndPhotoDialog(
                                    title = "Detail Setoran",
                                    detailText = "Tanggal: ${dp.date}\nReseller/Pelanggan: $pName\nNominal: Rp ${rupiahFmt.format(dp.amount)}\nSetara: ${String.format(Locale.US, "%.2f", dp.equivalentBaseUnits)} unit\nCatatan: ${dp.note.ifBlank { "-" }}",
                                    photoPath = dp.photoPath,
                                    onDelete = { repo.deposits.removeAll { it.id == dp.id } }
                                )
                            }
                        )
                    )
                }
                repo.returns.reversed().forEach { rt ->
                    val pName = repo.parties.find { it.id == rt.partyId }?.name ?: rt.partyId
                    val iName = repo.items.find { it.id == rt.itemId }?.name ?: rt.itemId
                    val photoTag = if (rt.photoPath.isNotBlank()) " [FOTO]" else ""
                    list.add(
                        LedgerRow(
                            title = "[RETUR] ${rt.date} • $pName$photoTag",
                            subtitle = "$iName (${rt.qtyBase} unit kembali ke gudang)",
                            rightMain = "-Rp ${rupiahFmt.format(rt.totalDeduction)}",
                            rightBadge = "POTONG",
                            badgeColor = Color.parseColor("#DC2626"),
                            onClick = {
                                dialogs.showDetailAndPhotoDialog(
                                    title = "Detail Retur Barang",
                                    detailText = "Tanggal: ${rt.date}\nReseller/Pelanggan: $pName\nProduk: $iName\nJumlah Retur: ${rt.qtyBase} unit\nPotongan Piutang: Rp ${rupiahFmt.format(rt.totalDeduction)}\nCatatan: ${rt.note.ifBlank { "-" }}",
                                    photoPath = rt.photoPath,
                                    onDelete = { repo.returns.removeAll { it.id == rt.id } }
                                )
                            }
                        )
                    )
                }
                repo.stockIns.reversed().forEach { st ->
                    val iName = repo.items.find { it.id == st.itemId }?.name ?: st.itemId
                    val photoTag = if (st.photoPath.isNotBlank()) " [FOTO]" else ""
                    list.add(
                        LedgerRow(
                            title = "[MASUK GUDANG] ${st.date} • $iName$photoTag",
                            subtitle = st.note.ifBlank { "Penambahan stok gudang" },
                            rightMain = "+${rupiahFmt.format(st.qtyBase)}",
                            rightBadge = "STOK+",
                            badgeColor = Color.parseColor("#0D47A1"),
                            onClick = {
                                dialogs.showDetailAndPhotoDialog(
                                    title = "Detail Stok Masuk Gudang",
                                    detailText = "Tanggal: ${st.date}\nProduk: $iName\nJumlah Masuk: ${st.qtyBase} unit\nCatatan: ${st.note.ifBlank { "-" }}",
                                    photoPath = st.photoPath,
                                    onDelete = { repo.stockIns.removeAll { it.id == st.id } }
                                )
                            }
                        )
                    )
                }
                if (list.isEmpty()) {
                    list.add(
                        LedgerRow(
                            title = "Belum ada transaksi tercatat",
                            subtitle = "Tekan + Aksi atau tahan item di tab Produk / Reseller",
                            rightMain = "-",
                            rightBadge = "KOSONG",
                            badgeColor = Color.parseColor("#64748B")
                        )
                    )
                }
                list
            }

            ViewTab.PRODUK -> itemSummaries.map { isum ->
                val alert = isum.warehouseStock <= isum.item.minStockAlert
                LedgerRow(
                    title = "${isum.item.name} (${isum.item.code})",
                    subtitle = "1 ${isum.item.packUnit} = ${isum.item.unitsPerPack} ${isum.item.baseUnit} • Rp ${rupiahFmt.format(isum.item.defaultPrice)} • Tahan utk Aksi",
                    rightMain = "Stok: ${rupiahFmt.format(isum.warehouseStock)} ${isum.item.baseUnit}",
                    rightBadge = if (alert) "STOK RENDAH" else "AMAN",
                    badgeColor = if (alert) Color.parseColor("#DC2626") else Color.parseColor("#16A34A"),
                    onClick = {
                        dialogs.showDetailAndPhotoDialog(
                            title = "${isum.item.name} (${isum.item.code})",
                            detailText = """
                                Satuan Dasar: ${isum.item.baseUnit}
                                Satuan Kemasan: 1 ${isum.item.packUnit} = ${isum.item.unitsPerPack} ${isum.item.baseUnit}
                                Harga Default: Rp ${rupiahFmt.format(isum.item.defaultPrice)}
                                
                                Total Masuk Gudang: ${rupiahFmt.format(isum.totalStockIn)} ${isum.item.baseUnit}
                                Total Diambil: ${rupiahFmt.format(isum.totalPickedUp)} ${isum.item.baseUnit}
                                Total Retur: ${rupiahFmt.format(isum.totalReturned)} ${isum.item.baseUnit}
                                Sisa Fisik di Gudang: ${rupiahFmt.format(isum.warehouseStock)} ${isum.item.baseUnit}
                                Estimasi Nilai Stok Gudang: Rp ${rupiahFmt.format(isum.warehouseValue)}
                            """.trimIndent(),
                            photoPath = ""
                        )
                    },
                    onLongClick = { anchorView ->
                        val popup = PopupMenu(this, anchorView)
                        popup.menu.add(0, 1, 0, "Tambah Stok Masuk (${isum.item.name})")
                        popup.menu.add(0, 2, 1, "Catat Pengambilan (${isum.item.name})")
                        popup.menu.add(0, 3, 2, "Catat Retur (${isum.item.name})")
                        popup.menu.add(0, 4, 3, "Edit / Hapus Produk")
                        popup.setOnMenuItemClickListener { m ->
                            when (m.itemId) {
                                1 -> dialogs.showStockInDialog(preselectedItemId = isum.item.id)
                                2 -> dialogs.showPickupDialog(preselectedItemId = isum.item.id)
                                3 -> dialogs.showReturnDialog(preselectedItemId = isum.item.id)
                                4 -> dialogs.showAddOrEditItemDialog(isum.item)
                            }
                            true
                        }
                        popup.show()
                    }
                )
            }

            ViewTab.RESELLER -> partySummaries.map { ps ->
                val tag = if (ps.party.type == PartyType.SALES) "SALES" else "NON-SALES"
                LedgerRow(
                    title = "${ps.party.name}  [$tag]",
                    subtitle = "Ambil: ${ps.totalPickedUnits} • Setor: ${String.format(Locale.US, "%.1f", ps.totalDepositedUnits)} • Retur: ${ps.totalReturnedUnits} • Tahan utk Aksi",
                    rightMain = "Piutang: Rp ${rupiahFmt.format(ps.remainingDebt)}",
                    rightBadge = ps.statusLabel,
                    badgeColor = when (ps.statusLabel) {
                        "LUNAS" -> Color.parseColor("#16A34A")
                        "BELUM LUNAS" -> Color.parseColor("#D97706")
                        else -> Color.parseColor("#64748B")
                    },
                    onClick = {
                        dialogs.showDetailAndPhotoDialog(
                            title = ps.party.name,
                            detailText = """
                                Kategori: $tag
                                Total Ambil: ${rupiahFmt.format(ps.totalPickedUnits)} unit
                                Total Setor (Setara): ${String.format(Locale.US, "%.2f", ps.totalDepositedUnits)} unit
                                Total Retur: ${rupiahFmt.format(ps.totalReturnedUnits)} unit
                                Sisa Barang Dipegang: ${String.format(Locale.US, "%.2f", ps.remainingUnitsHeld)} unit
                                
                                Tagihan Kotor: Rp ${rupiahFmt.format(ps.grossBill)}
                                Potongan Retur: -Rp ${rupiahFmt.format(ps.returnDeduction)}
                                Tagihan Bersih: Rp ${rupiahFmt.format(ps.netBill)}
                                Total Setoran Masuk: Rp ${rupiahFmt.format(ps.totalDeposit)}
                                Sisa Piutang: Rp ${rupiahFmt.format(ps.remainingDebt)} (${ps.statusLabel})
                            """.trimIndent(),
                            photoPath = ""
                        )
                    },
                    onLongClick = { anchorView ->
                        val popup = PopupMenu(this, anchorView)
                        popup.menu.add(0, 1, 0, "Catat Pengambilan (${ps.party.name})")
                        popup.menu.add(0, 2, 1, "Catat Setoran (${ps.party.name})")
                        popup.menu.add(0, 3, 2, "Catat Retur (${ps.party.name})")
                        popup.menu.add(0, 4, 3, "Edit / Hapus Reseller")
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
        }

        adapter.submitRows(rows)
    }

    private data class LedgerRow(
        val title: String,
        val subtitle: String,
        val rightMain: String,
        val rightBadge: String,
        val badgeColor: Int,
        val onClick: (() -> Unit)? = null,
        val onLongClick: ((View) -> Unit)? = null
    )

    private class LedgerRowAdapter(
        private var rows: List<LedgerRow>,
        private val onRowClick: (LedgerRow) -> Unit,
        private val onRowLongClick: (View, LedgerRow) -> Unit
    ) : RecyclerView.Adapter<LedgerRowAdapter.VH>() {

        class VH(itemView: View) : RecyclerView.ViewHolder(itemView) {
            val tvTitle: TextView = itemView.findViewById(android.R.id.text1)
            val tvSubtitle: TextView = itemView.findViewById(android.R.id.text2)
        }

        fun submitRows(newRows: List<LedgerRow>) {
            rows = newRows
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
            val view = LayoutInflater.from(parent.context)
                .inflate(android.R.layout.simple_list_item_2, parent, false)
            view.setPadding(32, 24, 32, 24)
            return VH(view)
        }

        override fun getItemCount(): Int = rows.size

        override fun onBindViewHolder(holder: VH, position: Int) {
            val r = rows[position]
            holder.tvTitle.text = "${r.title}   •   ${r.rightMain} [${r.rightBadge}]"
            holder.tvTitle.setTextColor(Color.parseColor("#0F172A"))
            holder.tvTitle.textSize = 13f

            holder.tvSubtitle.text = r.subtitle
            holder.tvSubtitle.setTextColor(r.badgeColor)
            holder.tvSubtitle.textSize = 11.5f

            holder.itemView.setOnClickListener { onRowClick(r) }
            holder.itemView.setOnLongClickListener { view ->
                if (r.onLongClick != null) {
                    onRowLongClick(view, r)
                    true
                } else {
                    false
                }
            }
        }
    }
}

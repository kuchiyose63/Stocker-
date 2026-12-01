package com.mastiwul.stocker

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.mastiwul.stocker.about.AboutActivity
import com.mastiwul.stocker.auth.PinLoginActivity
import com.mastiwul.stocker.data.StockerRepository
import com.mastiwul.stocker.databinding.ActivityMainBinding
import com.mastiwul.stocker.model.PartyType
import java.text.NumberFormat
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var repo: StockerRepository
    private lateinit var adapter: LedgerRowAdapter

    private enum class ViewTab {
        REKAP_PIHAK,
        STOK_BARANG,
        HISTORI_ALL
    }

    private var currentTab = ViewTab.REKAP_PIHAK
    private val rupiahFmt = NumberFormat.getNumberInstance(Locale("id", "ID"))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        repo = StockerRepository(this)
        binding.tvHeaderStatus.text = "v${BuildConfig.VERSION_NAME} • Offline Ready"

        adapter = LedgerRowAdapter(emptyList())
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

        binding.btnViewMode.setOnClickListener { anchor ->
            val popup = PopupMenu(this, anchor)
            popup.menu.add(0, 1, 0, "Rekap Pihak (Sales & Non-Sales)")
            popup.menu.add(0, 2, 1, "Cek Stok Gudang & Barang")
            popup.menu.add(0, 3, 2, "Histori (Ambil / Setor / Retur / Masuk)")
            popup.setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    1 -> {
                        currentTab = ViewTab.REKAP_PIHAK
                        binding.btnViewMode.text = "Rekap Pihak ▾"
                    }
                    2 -> {
                        currentTab = ViewTab.STOK_BARANG
                        binding.btnViewMode.text = "Stok Barang ▾"
                    }
                    3 -> {
                        currentTab = ViewTab.HISTORI_ALL
                        binding.btnViewMode.text = "Histori ▾"
                    }
                }
                refreshDashboard()
                true
            }
            popup.show()
        }

        binding.btnPopupAction.setOnClickListener { anchor ->
            val popup = PopupMenu(this, anchor)
            popup.menu.add(0, 10, 0, "Catat Pengambilan Barang")
            popup.menu.add(0, 11, 1, "Catat Setoran / Pembayaran")
            popup.menu.add(0, 12, 2, "Catat Retur Barang (Potong Piutang)")
            popup.menu.add(0, 13, 3, "Tambah Stok Masuk Gudang")
            popup.menu.add(0, 14, 4, "Kelola Master Barang & Pihak")
            popup.setOnMenuItemClickListener { item ->
                Toast.makeText(
                    this,
                    "Form '${item.title}' akan diaktifkan pada tahap berikutnya",
                    Toast.LENGTH_SHORT
                ).show()
                true
            }
            popup.show()
        }

        refreshDashboard()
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
            ViewTab.REKAP_PIHAK -> partySummaries.map { ps ->
                val tag = if (ps.party.type == PartyType.SALES) "SALES" else "NON-SALES"
                LedgerRow(
                    title = "${ps.party.name}  [$tag]",
                    subtitle = "Ambil: ${ps.totalPickedUnits} • Setor: ${rupiahFmt.format(ps.totalDepositedUnits)} • Retur: ${ps.totalReturnedUnits}",
                    rightMain = "Piutang: Rp ${rupiahFmt.format(ps.remainingDebt)}",
                    rightBadge = ps.statusLabel,
                    badgeColor = when (ps.statusLabel) {
                        "LUNAS" -> Color.parseColor("#16A34A")
                        "BELUM LUNAS" -> Color.parseColor("#D97706")
                        else -> Color.parseColor("#64748B")
                    }
                )
            }
            ViewTab.STOK_BARANG -> itemSummaries.map { isum ->
                val alert = isum.warehouseStock <= isum.item.minStockAlert
                LedgerRow(
                    title = "${isum.item.name} (${isum.item.code})",
                    subtitle = "Satuan: ${isum.item.baseUnit} (${isum.item.packUnit} = ${isum.item.unitsPerPack} ${isum.item.baseUnit}) • Keluar: ${isum.totalPickedUp} • Retur: ${isum.totalReturned}",
                    rightMain = "Stok: ${rupiahFmt.format(isum.warehouseStock)} ${isum.item.baseUnit}",
                    rightBadge = if (alert) "STOK RENDAH" else "AMAN",
                    badgeColor = if (alert) Color.parseColor("#DC2626") else Color.parseColor("#16A34A")
                )
            }
            ViewTab.HISTORI_ALL -> {
                val list = mutableListOf<LedgerRow>()
                repo.pickups.reversed().forEach { pk ->
                    val pName = repo.parties.find { it.id == pk.partyId }?.name ?: pk.partyId
                    val iName = repo.items.find { it.id == pk.itemId }?.name ?: pk.itemId
                    list.add(
                        LedgerRow(
                            title = "[AMBIL] ${pk.date} • $pName",
                            subtitle = "$iName (${pk.qtyBase} unit @ Rp ${rupiahFmt.format(pk.unitPrice)})",
                            rightMain = "Rp ${rupiahFmt.format(pk.totalBill)}",
                            rightBadge = "TAGIHAN",
                            badgeColor = Color.parseColor("#1565C0")
                        )
                    )
                }
                repo.deposits.reversed().forEach { dp ->
                    val pName = repo.parties.find { it.id == dp.partyId }?.name ?: dp.partyId
                    list.add(
                        LedgerRow(
                            title = "[SETOR] ${dp.date} • $pName",
                            subtitle = dp.note.ifBlank { "Setoran uang masuk" },
                            rightMain = "Rp ${rupiahFmt.format(dp.amount)}",
                            rightBadge = "MASUK",
                            badgeColor = Color.parseColor("#16A34A")
                        )
                    )
                }
                repo.returns.reversed().forEach { rt ->
                    val pName = repo.parties.find { it.id == rt.partyId }?.name ?: rt.partyId
                    val iName = repo.items.find { it.id == rt.itemId }?.name ?: rt.itemId
                    list.add(
                        LedgerRow(
                            title = "[RETUR] ${rt.date} • $pName",
                            subtitle = "$iName (${rt.qtyBase} unit kembali ke gudang)",
                            rightMain = "-Rp ${rupiahFmt.format(rt.totalDeduction)}",
                            rightBadge = "POTONG",
                            badgeColor = Color.parseColor("#DC2626")
                        )
                    )
                }
                repo.stockIns.reversed().forEach { st ->
                    val iName = repo.items.find { it.id == st.itemId }?.name ?: st.itemId
                    list.add(
                        LedgerRow(
                            title = "[MASUK GUDANG] ${st.date} • $iName",
                            subtitle = st.note.ifBlank { "Penambahan stok gudang" },
                            rightMain = "+${rupiahFmt.format(st.qtyBase)}",
                            rightBadge = "STOK+",
                            badgeColor = Color.parseColor("#0D47A1")
                        )
                    )
                }
                if (list.isEmpty()) {
                    list.add(
                        LedgerRow(
                            title = "Belum ada transaksi tercatat",
                            subtitle = "Tekan tombol + Aksi di atas untuk mulai input data",
                            rightMain = "-",
                            rightBadge = "KOSONG",
                            badgeColor = Color.parseColor("#64748B")
                        )
                    )
                }
                list
            }
        }

        adapter.submitRows(rows)
    }

    private data class LedgerRow(
        val title: String,
        val subtitle: String,
        val rightMain: String,
        val rightBadge: String,
        val badgeColor: Int
    )

    private class LedgerRowAdapter(private var rows: List<LedgerRow>) : RecyclerView.Adapter<LedgerRowAdapter.VH>() {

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
        }
    }
}

package com.mastiwul.stocker.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import com.mastiwul.stocker.model.DepositEntry
import com.mastiwul.stocker.model.ItemBalanceSummary
import com.mastiwul.stocker.model.PartyAccount
import com.mastiwul.stocker.model.PartyBalanceSummary
import com.mastiwul.stocker.model.PartyType
import com.mastiwul.stocker.model.PickupEntry
import com.mastiwul.stocker.model.ReturnEntry
import com.mastiwul.stocker.model.StockInEntry
import com.mastiwul.stocker.model.StockItem
import com.mastiwul.stocker.model.TransactionLedgerRow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID

class StockerRepository(private val context: Context) {

    private val dbFile = File(context.filesDir, "stocker_db_v1.json")
    private val photoDir = File(context.filesDir, "photos").apply { if (!exists()) mkdirs() }
    private val authPrefs = context.getSharedPreferences("stocker_auth", Context.MODE_PRIVATE)
    private val numFmt = NumberFormat.getNumberInstance(Locale("id", "ID"))

    val items = mutableListOf<StockItem>()
    val parties = mutableListOf<PartyAccount>()
    val stockIns = mutableListOf<StockInEntry>()
    val pickups = mutableListOf<PickupEntry>()
    val deposits = mutableListOf<DepositEntry>()
    val returns = mutableListOf<ReturnEntry>()

    init {
        load()
    }

    fun getAdminPin(): String = authPrefs.getString("admin_pin", "1234") ?: "1234"

    fun setAdminPin(newPin: String) {
        authPrefs.edit().putString("admin_pin", newPin.trim()).apply()
    }

    fun newId(prefix: String): String = "${prefix}_${UUID.randomUUID().toString().take(8)}"

    fun nextPartyCode(): String {
        var maxNum = 0
        for (p in parties) {
            val digits = Regex("(\\d+)").findAll(p.code).lastOrNull()?.value?.toIntOrNull() ?: 0
            if (digits > maxNum) maxNum = digits
        }
        return String.format(Locale.US, "RS-%02d", maxNum + 1)
    }

    fun savePhotoFromUri(uri: Uri, prefix: String): String {
        return try {
            val orig = context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input)
            } ?: return ""

            val maxDim = 1280
            val ratio = minOf(maxDim.toFloat() / orig.width, maxDim.toFloat() / orig.height, 1.0f)
            val targetW = (orig.width * ratio).toInt().coerceAtLeast(1)
            val targetH = (orig.height * ratio).toInt().coerceAtLeast(1)
            val finalBmp = if (ratio < 1.0f) {
                Bitmap.createScaledBitmap(orig, targetW, targetH, true)
            } else {
                orig
            }

            if (!photoDir.exists()) photoDir.mkdirs()
            val outFile = File(photoDir, "${prefix}_${System.currentTimeMillis()}.jpg")
            FileOutputStream(outFile).use { fos ->
                finalBmp.compress(Bitmap.CompressFormat.JPEG, 82, fos)
            }
            if (finalBmp !== orig) orig.recycle()
            outFile.absolutePath
        } catch (_: Exception) {
            ""
        }
    }

    fun getPhotoFile(photoPath: String): File? {
        if (photoPath.isBlank()) return null
        val f = File(photoPath)
        return if (f.exists() && f.length() > 0L) f else null
    }

    fun load() {
        items.clear()
        parties.clear()
        stockIns.clear()
        pickups.clear()
        deposits.clear()
        returns.clear()

        if (!dbFile.exists() || dbFile.length() == 0L) {
            seedDefaultTemplateIfEmpty()
            save()
            return
        }

        try {
            val root = JSONObject(dbFile.readText())

            val itemArr = root.optJSONArray("items") ?: JSONArray()
            for (i in 0 until itemArr.length()) {
                val o = itemArr.getJSONObject(i)
                items.add(
                    StockItem(
                        id = o.getString("id"),
                        code = o.optString("code", "BRG-0${i + 1}"),
                        name = o.getString("name"),
                        baseUnit = o.optString("baseUnit", "pcs"),
                        packUnit = o.optString("packUnit", "lusin"),
                        unitsPerPack = o.optInt("unitsPerPack", 1).coerceAtLeast(1),
                        defaultPrice = o.optLong("defaultPrice", 0L),
                        minStockAlert = o.optInt("minStockAlert", 10)
                    )
                )
            }

            val partyArr = root.optJSONArray("parties") ?: JSONArray()
            for (i in 0 until partyArr.length()) {
                val o = partyArr.getJSONObject(i)
                val typeStr = o.optString("type", PartyType.SALES.name)
                val savedCode = o.optString("code", "").trim()
                val resolvedCode = savedCode.ifBlank { String.format(Locale.US, "RS-%02d", i + 1) }
                parties.add(
                    PartyAccount(
                        id = o.getString("id"),
                        code = resolvedCode,
                        name = o.getString("name"),
                        type = runCatching { PartyType.valueOf(typeStr) }.getOrDefault(PartyType.SALES),
                        phone = o.optString("phone", ""),
                        note = o.optString("note", "")
                    )
                )
            }

            val inArr = root.optJSONArray("stockIns") ?: JSONArray()
            for (i in 0 until inArr.length()) {
                val o = inArr.getJSONObject(i)
                stockIns.add(
                    StockInEntry(
                        id = o.getString("id"),
                        date = o.getString("date"),
                        itemId = o.getString("itemId"),
                        qtyBase = o.getInt("qtyBase"),
                        note = o.optString("note", ""),
                        photoPath = o.optString("photoPath", "")
                    )
                )
            }

            val pickArr = root.optJSONArray("pickups") ?: JSONArray()
            for (i in 0 until pickArr.length()) {
                val o = pickArr.getJSONObject(i)
                pickups.add(
                    PickupEntry(
                        id = o.getString("id"),
                        date = o.getString("date"),
                        partyId = o.getString("partyId"),
                        itemId = o.getString("itemId"),
                        qtyPack = o.optInt("qtyPack", 0),
                        qtyBase = o.getInt("qtyBase"),
                        unitPrice = o.getLong("unitPrice"),
                        totalBill = o.getLong("totalBill"),
                        note = o.optString("note", ""),
                        photoPath = o.optString("photoPath", "")
                    )
                )
            }

            val depArr = root.optJSONArray("deposits") ?: JSONArray()
            for (i in 0 until depArr.length()) {
                val o = depArr.getJSONObject(i)
                deposits.add(
                    DepositEntry(
                        id = o.getString("id"),
                        date = o.getString("date"),
                        partyId = o.getString("partyId"),
                        itemId = o.optString("itemId", ""),
                        amount = o.getLong("amount"),
                        equivalentBaseUnits = o.optDouble("equivalentBaseUnits", 0.0),
                        note = o.optString("note", ""),
                        photoPath = o.optString("photoPath", "")
                    )
                )
            }

            val retArr = root.optJSONArray("returns") ?: JSONArray()
            for (i in 0 until retArr.length()) {
                val o = retArr.getJSONObject(i)
                returns.add(
                    ReturnEntry(
                        id = o.getString("id"),
                        date = o.getString("date"),
                        partyId = o.getString("partyId"),
                        itemId = o.getString("itemId"),
                        qtyBase = o.getInt("qtyBase"),
                        unitPrice = o.getLong("unitPrice"),
                        totalDeduction = o.getLong("totalDeduction"),
                        note = o.optString("note", ""),
                        photoPath = o.optString("photoPath", "")
                    )
                )
            }
        } catch (_: Exception) {
        }
    }

    fun save() {
        val root = JSONObject()

        val itemArr = JSONArray()
        for (it in items) {
            itemArr.put(
                JSONObject().apply {
                    put("id", it.id)
                    put("code", it.code)
                    put("name", it.name)
                    put("baseUnit", it.baseUnit)
                    put("packUnit", it.packUnit)
                    put("unitsPerPack", it.unitsPerPack)
                    put("defaultPrice", it.defaultPrice)
                    put("minStockAlert", it.minStockAlert)
                }
            )
        }
        root.put("items", itemArr)

        val partyArr = JSONArray()
        for (p in parties) {
            partyArr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("code", p.code)
                    put("name", p.name)
                    put("type", p.type.name)
                    put("phone", p.phone)
                    put("note", p.note)
                }
            )
        }
        root.put("parties", partyArr)

        val inArr = JSONArray()
        for (s in stockIns) {
            inArr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("date", s.date)
                    put("itemId", s.itemId)
                    put("qtyBase", s.qtyBase)
                    put("note", s.note)
                    put("photoPath", s.photoPath)
                }
            )
        }
        root.put("stockIns", inArr)

        val pickArr = JSONArray()
        for (pk in pickups) {
            pickArr.put(
                JSONObject().apply {
                    put("id", pk.id)
                    put("date", pk.date)
                    put("partyId", pk.partyId)
                    put("itemId", pk.itemId)
                    put("qtyPack", pk.qtyPack)
                    put("qtyBase", pk.qtyBase)
                    put("unitPrice", pk.unitPrice)
                    put("totalBill", pk.totalBill)
                    put("note", pk.note)
                    put("photoPath", pk.photoPath)
                }
            )
        }
        root.put("pickups", pickArr)

        val depArr = JSONArray()
        for (dp in deposits) {
            depArr.put(
                JSONObject().apply {
                    put("id", dp.id)
                    put("date", dp.date)
                    put("partyId", dp.partyId)
                    put("itemId", dp.itemId)
                    put("amount", dp.amount)
                    put("equivalentBaseUnits", dp.equivalentBaseUnits)
                    put("note", dp.note)
                    put("photoPath", dp.photoPath)
                }
            )
        }
        root.put("deposits", depArr)

        val retArr = JSONArray()
        for (rt in returns) {
            retArr.put(
                JSONObject().apply {
                    put("id", rt.id)
                    put("date", rt.date)
                    put("partyId", rt.partyId)
                    put("itemId", rt.itemId)
                    put("qtyBase", rt.qtyBase)
                    put("unitPrice", rt.unitPrice)
                    put("totalDeduction", rt.totalDeduction)
                    put("note", rt.note)
                    put("photoPath", rt.photoPath)
                }
            )
        }
        root.put("returns", retArr)

        dbFile.writeText(root.toString())
    }

    private fun seedDefaultTemplateIfEmpty() {
        items.add(
            StockItem(
                id = "ITEM_DEFAULT",
                code = "BRG-01",
                name = "Barang Umum (Contoh)",
                baseUnit = "pcs",
                packUnit = "lusin",
                unitsPerPack = 12,
                defaultPrice = 17000L,
                minStockAlert = 24
            )
        )
        parties.add(
            PartyAccount(
                id = "PARTY_UMUM",
                code = "RS-01",
                name = "Pelanggan / Toko Umum",
                type = PartyType.NON_SALES,
                note = "Pengambil non-sales"
            )
        )
    }

    fun computeItemBalances(): List<ItemBalanceSummary> {
        return items.map { item ->
            val totalIn = stockIns.filter { it.itemId == item.id }.sumOf { it.qtyBase }
            val totalPick = pickups.filter { it.itemId == item.id }.sumOf { it.qtyBase }
            val totalRet = returns.filter { it.itemId == item.id }.sumOf { it.qtyBase }
            val gudang = totalIn - totalPick + totalRet
            val nilai = gudang * item.defaultPrice
            val diLuar = (totalPick - totalRet).coerceAtLeast(0)

            ItemBalanceSummary(
                item = item,
                totalStockIn = totalIn,
                totalPickedUp = totalPick,
                totalReturned = totalRet,
                warehouseStock = gudang,
                warehouseValue = nilai,
                distributedStock = diLuar
            )
        }
    }

    fun computePartyBalances(): List<PartyBalanceSummary> {
        return parties.map { party ->
            val myPickups = pickups.filter { it.partyId == party.id }
            val myDeposits = deposits.filter { it.partyId == party.id }
            val myReturns = returns.filter { it.partyId == party.id }

            val ambilUnits = myPickups.sumOf { it.qtyBase }
            val returUnits = myReturns.sumOf { it.qtyBase }
            val setorUnits = myDeposits.sumOf { it.equivalentBaseUnits }
            val sisaUnits = ambilUnits - setorUnits - returUnits

            val grossBill = myPickups.sumOf { it.totalBill }
            val returnDeduct = myReturns.sumOf { it.totalDeduction }
            val netBill = (grossBill - returnDeduct).coerceAtLeast(0L)
            val totalSetor = myDeposits.sumOf { it.amount }
            val piutang = netBill - totalSetor

            val status = when {
                ambilUnits == 0 && returUnits == 0 && totalSetor == 0L -> "-"
                piutang <= 0L -> "LUNAS"
                else -> "BELUM LUNAS"
            }

            PartyBalanceSummary(
                party = party,
                totalPickedUnits = ambilUnits,
                totalDepositedUnits = setorUnits,
                totalReturnedUnits = returUnits,
                remainingUnitsHeld = sisaUnits,
                grossBill = grossBill,
                returnDeduction = returnDeduct,
                netBill = netBill,
                totalDeposit = totalSetor,
                remainingDebt = piutang,
                statusLabel = status
            )
        }
    }

    private data class RawTx(
        val sortTime: Long,
        val orderIdx: Int,
        val kind: String,
        val entryId: String,
        val date: String,
        val partyId: String,
        val itemId: String,
        val stockDeltaCustomer: Double,
        val debtDeltaCustomer: Long,
        val paidAmount: Long,
        val pcsDisplay: String,
        val note: String,
        val photoPath: String,
        val unitPrice: Long,
        val totalBillOrDeduct: Long
    )

    fun computeTransactionLedger(): List<TransactionLedgerRow> {
        val dateFmt = SimpleDateFormat("dd MMM yyyy", Locale("id", "ID"))
        fun parseMillis(d: String): Long = runCatching { dateFmt.parse(d)?.time ?: 0L }.getOrDefault(0L)

        val rawList = mutableListOf<RawTx>()
        var seq = 0

        for (pk in pickups) {
            rawList.add(
                RawTx(
                    sortTime = parseMillis(pk.date),
                    orderIdx = seq++,
                    kind = "AMBIL",
                    entryId = pk.id,
                    date = pk.date,
                    partyId = pk.partyId,
                    itemId = pk.itemId,
                    stockDeltaCustomer = pk.qtyBase.toDouble(),
                    debtDeltaCustomer = pk.totalBill,
                    paidAmount = 0L,
                    pcsDisplay = "+${numFmt.format(pk.qtyBase)}",
                    note = pk.note,
                    photoPath = pk.photoPath,
                    unitPrice = pk.unitPrice,
                    totalBillOrDeduct = pk.totalBill
                )
            )
        }

        for (dp in deposits) {
            rawList.add(
                RawTx(
                    sortTime = parseMillis(dp.date),
                    orderIdx = seq++,
                    kind = "SETOR",
                    entryId = dp.id,
                    date = dp.date,
                    partyId = dp.partyId,
                    itemId = dp.itemId,
                    stockDeltaCustomer = -dp.equivalentBaseUnits,
                    debtDeltaCustomer = -dp.amount,
                    paidAmount = dp.amount,
                    pcsDisplay = if (dp.equivalentBaseUnits > 0.0) "-${String.format(Locale.US, "%.1f", dp.equivalentBaseUnits)}" else "0",
                    note = dp.note,
                    photoPath = dp.photoPath,
                    unitPrice = 0L,
                    totalBillOrDeduct = dp.amount
                )
            )
        }

        for (rt in returns) {
            rawList.add(
                RawTx(
                    sortTime = parseMillis(rt.date),
                    orderIdx = seq++,
                    kind = "RETUR",
                    entryId = rt.id,
                    date = rt.date,
                    partyId = rt.partyId,
                    itemId = rt.itemId,
                    stockDeltaCustomer = -rt.qtyBase.toDouble(),
                    debtDeltaCustomer = -rt.totalDeduction,
                    paidAmount = 0L,
                    pcsDisplay = "-${numFmt.format(rt.qtyBase)}",
                    note = rt.note,
                    photoPath = rt.photoPath,
                    unitPrice = rt.unitPrice,
                    totalBillOrDeduct = rt.totalDeduction
                )
            )
        }

        for (st in stockIns) {
            rawList.add(
                RawTx(
                    sortTime = parseMillis(st.date),
                    orderIdx = seq++,
                    kind = "MASUK",
                    entryId = st.id,
                    date = st.date,
                    partyId = "",
                    itemId = st.itemId,
                    stockDeltaCustomer = 0.0,
                    debtDeltaCustomer = 0L,
                    paidAmount = 0L,
                    pcsDisplay = "+${numFmt.format(st.qtyBase)}",
                    note = st.note,
                    photoPath = st.photoPath,
                    unitPrice = 0L,
                    totalBillOrDeduct = 0L
                )
            )
        }

        val sortedAsc = rawList.sortedWith(compareBy<RawTx> { it.sortTime }.thenBy { it.orderIdx })
        val runningStockByParty = mutableMapOf<String, Double>()
        val runningDebtByParty = mutableMapOf<String, Long>()

        val resultAsc = sortedAsc.map { tx ->
            val item = items.find { it.id == tx.itemId }
            val iCode = item?.code ?: "-"
            val iName = item?.name ?: if (tx.kind == "SETOR") "Setoran Tunai/TF" else "-"

            if (tx.partyId.isBlank()) {
                TransactionLedgerRow(
                    entryId = tx.entryId,
                    kind = tx.kind,
                    date = tx.date,
                    partyCode = "GUDANG",
                    partyName = "Stok Masuk Gudang",
                    itemCode = iCode,
                    itemName = iName,
                    pcsText = tx.pcsDisplay,
                    paidAmount = 0L,
                    remainingCustomerStockText = "-",
                    remainingCustomerDebt = 0L,
                    isCustomerTx = false,
                    detailTitle = "Detail Stok Masuk Gudang",
                    detailText = "Tanggal: ${tx.date}\nProduk: $iCode - $iName\nJumlah Masuk: ${tx.pcsDisplay} unit\nCatatan: ${tx.note.ifBlank { "-" }}",
                    photoPath = tx.photoPath
                )
            } else {
                val party = parties.find { it.id == tx.partyId }
                val pCode = party?.code ?: "-"
                val pName = party?.name ?: tx.partyId

                val nextStock = (runningStockByParty[tx.partyId] ?: 0.0) + tx.stockDeltaCustomer
                val nextDebt = (runningDebtByParty[tx.partyId] ?: 0L) + tx.debtDeltaCustomer
                runningStockByParty[tx.partyId] = nextStock
                runningDebtByParty[tx.partyId] = nextDebt

                val stockStr = if (nextStock % 1.0 == 0.0) {
                    numFmt.format(nextStock.toLong())
                } else {
                    String.format(Locale.US, "%.1f", nextStock)
                }

                val (title, detail) = when (tx.kind) {
                    "AMBIL" -> "Detail Pengambilan" to "Tanggal: ${tx.date}\nReseller: $pCode - $pName\nProduk: $iCode - $iName\nJumlah Ambil: ${tx.pcsDisplay} unit\nHarga Satuan: Rp ${numFmt.format(tx.unitPrice)}\nTotal Tagihan: Rp ${numFmt.format(tx.totalBillOrDeduct)}\nSisa Stok Pelanggan: $stockStr\nSisa Utang Pelanggan: Rp ${numFmt.format(nextDebt)}\nCatatan: ${tx.note.ifBlank { "-" }}"
                    "SETOR" -> "Detail Setoran" to "Tanggal: ${tx.date}\nReseller: $pCode - $pName\nNominal Bayar: Rp ${numFmt.format(tx.paidAmount)}\nSetara Unit: ${tx.pcsDisplay}\nSisa Stok Pelanggan: $stockStr\nSisa Utang Pelanggan: Rp ${numFmt.format(nextDebt)}\nCatatan: ${tx.note.ifBlank { "-" }}"
                    else -> "Detail Retur Barang" to "Tanggal: ${tx.date}\nReseller: $pCode - $pName\nProduk: $iCode - $iName\nJumlah Retur: ${tx.pcsDisplay} unit\nPotongan Utang: Rp ${numFmt.format(tx.totalBillOrDeduct)}\nSisa Stok Pelanggan: $stockStr\nSisa Utang Pelanggan: Rp ${numFmt.format(nextDebt)}\nCatatan: ${tx.note.ifBlank { "-" }}"
                }

                TransactionLedgerRow(
                    entryId = tx.entryId,
                    kind = tx.kind,
                    date = tx.date,
                    partyCode = pCode,
                    partyName = pName,
                    itemCode = iCode,
                    itemName = iName,
                    pcsText = tx.pcsDisplay,
                    paidAmount = tx.paidAmount,
                    remainingCustomerStockText = stockStr,
                    remainingCustomerDebt = nextDebt,
                    isCustomerTx = true,
                    detailTitle = title,
                    detailText = detail,
                    photoPath = tx.photoPath
                )
            }
        }

        return resultAsc.reversed()
    }
}

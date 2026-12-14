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
import org.apache.poi.ss.usermodel.DataFormatter
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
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
        return String.format(Locale.US, "RS%02d", maxNum + 1)
    }

    fun nextItemCode(): String {
        var maxNum = 0
        for (it in items) {
            val digits = Regex("(\\d+)").findAll(it.code).lastOrNull()?.value?.toIntOrNull() ?: 0
            if (digits > maxNum) maxNum = digits
        }
        return String.format(Locale.US, "BRG%02d", maxNum + 1)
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

    fun getDatabaseStatsSummary(): String {
        val dbKb = if (dbFile.exists()) (dbFile.length() / 1024.0) else 0.0
        val photoFiles = photoDir.listFiles()?.filter { it.isFile } ?: emptyList()
        val photoMb = photoFiles.sumOf { it.length() } / (1024.0 * 1024.0)
        val totalTx = pickups.size + deposits.size + returns.size + stockIns.size
        return String.format(
            Locale.US,
            "Produk: %d • Reseller: %d • Total Transaksi: %d\nUkuran DB: %.1f KB • Foto Tersimpan: %d file (%.2f MB)",
            items.size,
            parties.size,
            totalTx,
            dbKb,
            photoFiles.size,
            photoMb
        )
    }

    fun cleanupOrphanPhotos(): Int {
        val referenced = mutableSetOf<String>()
        stockIns.forEach { if (it.photoPath.isNotBlank()) referenced.add(File(it.photoPath).name) }
        pickups.forEach { if (it.photoPath.isNotBlank()) referenced.add(File(it.photoPath).name) }
        deposits.forEach { if (it.photoPath.isNotBlank()) referenced.add(File(it.photoPath).name) }
        returns.forEach { if (it.photoPath.isNotBlank()) referenced.add(File(it.photoPath).name) }

        var deleted = 0
        photoDir.listFiles()?.forEach { file ->
            if (file.isFile && file.name !in referenced) {
                if (file.delete()) deleted++
            }
        }
        return deleted
    }

    fun recordStockOpnameAdjustments(
        date: String,
        adjustments: List<Triple<StockItem, Int, Int>>, // Triple(item, systemStock, physicalStock)
        generalNote: String
    ): Int {
        var count = 0
        val noteSuffix = if (generalNote.isNotBlank()) " • $generalNote" else ""
        for ((item, sysStock, physStock) in adjustments) {
            val diff = physStock - sysStock
            if (diff == 0) continue
            val signStr = if (diff > 0) "+$diff" else "$diff"
            stockIns.add(
                StockInEntry(
                    id = newId("SO"),
                    date = date,
                    itemId = item.id,
                    qtyBase = diff,
                    note = "[SO] Fisik: $physStock (Sistem: $sysStock, Selisih: $signStr)$noteSuffix",
                    photoPath = ""
                )
            )
            count++
        }
        if (count > 0) save()
        return count
    }

    fun getTodayDepositTotal(dateStr: String): Long {
        return deposits.filter { it.date.equals(dateStr, ignoreCase = true) }.sumOf { it.amount }
    }

    fun load() {
        if (!dbFile.exists() || dbFile.length() == 0L) {
            items.clear()
            parties.clear()
            stockIns.clear()
            pickups.clear()
            deposits.clear()
            returns.clear()
            seedDefaultTemplateIfEmpty()
            save()
            return
        }
        parseJsonIntoMemory(dbFile.readText())
    }

    private fun parseJsonIntoMemory(rawJson: String): Boolean {
        return try {
            val root = JSONObject(rawJson)
            val newItems = mutableListOf<StockItem>()
            val newParties = mutableListOf<PartyAccount>()
            val newStockIns = mutableListOf<StockInEntry>()
            val newPickups = mutableListOf<PickupEntry>()
            val newDeposits = mutableListOf<DepositEntry>()
            val newReturns = mutableListOf<ReturnEntry>()

            val itemArr = root.optJSONArray("items") ?: JSONArray()
            for (i in 0 until itemArr.length()) {
                val o = itemArr.getJSONObject(i)
                val rawCode = o.optString("code", String.format(Locale.US, "BRG%02d", i + 1))
                val cleanCode = rawCode.replace("-", "").trim().ifBlank { String.format(Locale.US, "BRG%02d", i + 1) }
                newItems.add(
                    StockItem(
                        id = o.getString("id"),
                        code = cleanCode,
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
                val savedCode = o.optString("code", "").replace("-", "").trim()
                val resolvedCode = savedCode.ifBlank { String.format(Locale.US, "RS%02d", i + 1) }
                newParties.add(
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
                newStockIns.add(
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
                newPickups.add(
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
                newDeposits.add(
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
                newReturns.add(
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

            items.clear()
            items.addAll(newItems)
            parties.clear()
            parties.addAll(newParties)
            stockIns.clear()
            stockIns.addAll(newStockIns)
            pickups.clear()
            pickups.addAll(newPickups)
            deposits.clear()
            deposits.addAll(newDeposits)
            returns.clear()
            returns.addAll(newReturns)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun exportToJsonString(): String {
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

        return root.toString(2)
    }

    fun save() {
        dbFile.writeText(exportToJsonString())
    }

    private fun seedDefaultTemplateIfEmpty() {
        items.add(
            StockItem(
                id = "ITEM_DEFAULT",
                code = "BRG01",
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
                code = "RS01",
                name = "Pelanggan / Toko Umum",
                type = PartyType.NON_SALES,
                note = "Pengambil non-sales"
            )
        )
    }

    fun deleteTransactionByKindAndId(kind: String, entryId: String) {
        when (kind) {
            "AMBIL" -> pickups.removeAll { it.id == entryId }
            "SETOR" -> deposits.removeAll { it.id == entryId }
            "RETUR" -> returns.removeAll { it.id == entryId }
            "MASUK", "OPNAME" -> stockIns.removeAll { it.id == entryId }
        }
        save()
    }

    fun clearAllTransactionHistory(): Int {
        val total = pickups.size + deposits.size + returns.size + stockIns.size
        pickups.clear()
        deposits.clear()
        returns.clear()
        stockIns.clear()
        save()
        return total
    }

    fun deletePartyAndItsHistory(partyId: String) {
        parties.removeAll { it.id == partyId }
        pickups.removeAll { it.partyId == partyId }
        deposits.removeAll { it.partyId == partyId }
        returns.removeAll { it.partyId == partyId }
        save()
    }

    fun deleteItemAndItsHistory(itemId: String) {
        items.removeAll { it.id == itemId }
        stockIns.removeAll { it.itemId == itemId }
        pickups.removeAll { it.itemId == itemId }
        returns.removeAll { it.itemId == itemId }
        save()
    }

    fun exportToExcelUri(uri: Uri): Boolean {
        return try {
            val wb = XSSFWorkbook()

            val sTx = wb.createSheet("Transaksi")
            val txHeaders = listOf("No", "Jenis", "Tanggal", "ID_RS", "Nama_RS", "Kode_Brg", "Nama_Brg", "Pcs", "Bayar_Rp", "Sisa_Stok", "Sisa_Utang_Rp")
            val rHeadTx = sTx.createRow(0)
            txHeaders.forEachIndexed { idx, h -> rHeadTx.createCell(idx).setCellValue(h) }
            val ledger = computeTransactionLedger()
            ledger.forEachIndexed { idx, row ->
                val r = sTx.createRow(idx + 1)
                r.createCell(0).setCellValue((idx + 1).toDouble())
                r.createCell(1).setCellValue(row.kind)
                r.createCell(2).setCellValue(row.date)
                r.createCell(3).setCellValue(row.partyCode)
                r.createCell(4).setCellValue(row.partyName)
                r.createCell(5).setCellValue(row.itemCode)
                r.createCell(6).setCellValue(row.itemName)
                r.createCell(7).setCellValue(row.pcsText)
                r.createCell(8).setCellValue(row.paidAmount.toDouble())
                r.createCell(9).setCellValue(row.remainingCustomerStockText)
                r.createCell(10).setCellValue(if (row.isCustomerTx) row.remainingCustomerDebt.toDouble() else 0.0)
            }

            val sProd = wb.createSheet("Master_Produk")
            val prodHeaders = listOf("Kode", "Nama_Produk", "Satuan_Dasar", "Satuan_Kemasan", "Isi_Per_Kemasan", "Harga_Satuan", "Min_Stok", "Stok_Gudang")
            val rHeadProd = sProd.createRow(0)
            prodHeaders.forEachIndexed { idx, h -> rHeadProd.createCell(idx).setCellValue(h) }
            computeItemBalances().forEachIndexed { idx, b ->
                val r = sProd.createRow(idx + 1)
                r.createCell(0).setCellValue(b.item.code)
                r.createCell(1).setCellValue(b.item.name)
                r.createCell(2).setCellValue(b.item.baseUnit)
                r.createCell(3).setCellValue(b.item.packUnit)
                r.createCell(4).setCellValue(b.item.unitsPerPack.toDouble())
                r.createCell(5).setCellValue(b.item.defaultPrice.toDouble())
                r.createCell(6).setCellValue(b.item.minStockAlert.toDouble())
                r.createCell(7).setCellValue(b.warehouseStock.toDouble())
            }

            val sRs = wb.createSheet("Master_Reseller")
            val rsHeaders = listOf("ID_Reseller", "Nama", "Kategori", "No_HP", "Catatan", "Stok_Dipegang", "Sisa_Utang_Rp")
            val rHeadRs = sRs.createRow(0)
            rsHeaders.forEachIndexed { idx, h -> rHeadRs.createCell(idx).setCellValue(h) }
            computePartyBalances().forEachIndexed { idx, pb ->
                val r = sRs.createRow(idx + 1)
                r.createCell(0).setCellValue(pb.party.code)
                r.createCell(1).setCellValue(pb.party.name)
                r.createCell(2).setCellValue(pb.party.type.name)
                r.createCell(3).setCellValue(pb.party.phone)
                r.createCell(4).setCellValue(pb.party.note)
                r.createCell(5).setCellValue(pb.remainingUnitsHeld)
                r.createCell(6).setCellValue(pb.remainingDebt.toDouble())
            }

            val sRaw = wb.createSheet("Raw_Backup")
            val rawJson = exportToJsonString()
            val chunks = rawJson.chunked(30000)
            chunks.forEachIndexed { idx, chunk ->
                val r = sRaw.createRow(idx)
                r.createCell(0).setCellValue(chunk)
            }

            context.contentResolver.openOutputStream(uri)?.use { out ->
                wb.write(out)
            }
            wb.close()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun exportToJsonUri(uri: Uri): Boolean {
        return try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(exportToJsonString().toByteArray(Charsets.UTF_8))
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun importFromUri(uri: Uri): Pair<Boolean, String> {
        return try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return false to "File tidak dapat dibaca"

            val textHead = bytes.take(100).toByteArray().toString(Charsets.UTF_8).trim()
            if (textHead.startsWith("{")) {
                val ok = parseJsonIntoMemory(bytes.toString(Charsets.UTF_8))
                if (ok) {
                    save()
                    return true to "Impor Backup JSON berhasil (${parties.size} RS, ${items.size} Produk)"
                } else {
                    return false to "Format file JSON tidak valid"
                }
            }

            val wb = XSSFWorkbook(bytes.inputStream())
            val fmt = DataFormatter()

            val rawSheet = wb.getSheet("Raw_Backup")
            if (rawSheet != null) {
                val sb = StringBuilder()
                for (rIdx in 0..rawSheet.lastRowNum) {
                    val cellVal = rawSheet.getRow(rIdx)?.getCell(0)?.stringCellValue.orEmpty()
                    sb.append(cellVal)
                }
                val fullJson = sb.toString()
                if (fullJson.trim().startsWith("{") && parseJsonIntoMemory(fullJson)) {
                    wb.close()
                    save()
                    return true to "Impor penuh dari Excel Backup berhasil (${parties.size} RS, ${items.size} Produk)"
                }
            }

            var importedProducts = 0
            var importedParties = 0

            val prodSheet = wb.getSheet("Master_Produk")
            if (prodSheet != null) {
                for (rIdx in 1..prodSheet.lastRowNum) {
                    val row = prodSheet.getRow(rIdx) ?: continue
                    val code = fmt.formatCellValue(row.getCell(0)).replace("-", "").trim()
                    val name = fmt.formatCellValue(row.getCell(1)).trim()
                    if (name.isBlank()) continue
                    val baseUnit = fmt.formatCellValue(row.getCell(2)).trim().ifBlank { "pcs" }
                    val packUnit = fmt.formatCellValue(row.getCell(3)).trim().ifBlank { "lusin" }
                    val perPack = fmt.formatCellValue(row.getCell(4)).replace(",", "").toIntOrNull()?.coerceAtLeast(1) ?: 12
                    val price = fmt.formatCellValue(row.getCell(5)).replace(",", "").replace(".", "").toLongOrNull() ?: 0L
                    val minAlert = fmt.formatCellValue(row.getCell(6)).replace(",", "").toIntOrNull() ?: 10
                    val initStock = fmt.formatCellValue(row.getCell(7)).replace(",", "").toIntOrNull() ?: 0

                    val resolvedCode = code.ifBlank { nextItemCode() }
                    val existingIdx = items.indexOfFirst { it.code.equals(resolvedCode, ignoreCase = true) }
                    if (existingIdx >= 0) {
                        val old = items[existingIdx]
                        items[existingIdx] = old.copy(
                            name = name,
                            baseUnit = baseUnit,
                            packUnit = packUnit,
                            unitsPerPack = perPack,
                            defaultPrice = price,
                            minStockAlert = minAlert
                        )
                    } else {
                        val newItem = StockItem(
                            id = newId("ITM"),
                            code = resolvedCode,
                            name = name,
                            baseUnit = baseUnit,
                            packUnit = packUnit,
                            unitsPerPack = perPack,
                            defaultPrice = price,
                            minStockAlert = minAlert
                        )
                        items.add(newItem)
                        if (initStock > 0) {
                            stockIns.add(
                                StockInEntry(
                                    id = newId("IN"),
                                    date = SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")).format(Date()),
                                    itemId = newItem.id,
                                    qtyBase = initStock,
                                    note = "Stok Awal Impor Excel"
                                )
                            )
                        }
                    }
                    importedProducts++
                }
            }

            val rsSheet = wb.getSheet("Master_Reseller")
            if (rsSheet != null) {
                for (rIdx in 1..rsSheet.lastRowNum) {
                    val row = rsSheet.getRow(rIdx) ?: continue
                    val code = fmt.formatCellValue(row.getCell(0)).replace("-", "").trim()
                    val name = fmt.formatCellValue(row.getCell(1)).trim()
                    if (name.isBlank()) continue
                    val catRaw = fmt.formatCellValue(row.getCell(2)).trim().uppercase(Locale.US)
                    val type = if (catRaw.contains("NON")) PartyType.NON_SALES else PartyType.SALES
                    val phone = fmt.formatCellValue(row.getCell(3)).trim()
                    val note = fmt.formatCellValue(row.getCell(4)).trim()

                    val resolvedCode = code.ifBlank { nextPartyCode() }
                    val existingIdx = parties.indexOfFirst { it.code.equals(resolvedCode, ignoreCase = true) }
                    if (existingIdx >= 0) {
                        val old = parties[existingIdx]
                        parties[existingIdx] = old.copy(name = name, type = type, phone = phone, note = note)
                    } else {
                        parties.add(
                            PartyAccount(
                                id = newId("PTY"),
                                code = resolvedCode,
                                name = name,
                                type = type,
                                phone = phone,
                                note = note
                            )
                        )
                    }
                    importedParties++
                }
            }

            wb.close()
            if (importedProducts > 0 || importedParties > 0) {
                save()
                true to "Impor Excel berhasil: $importedProducts produk, $importedParties reseller"
            } else {
                false to "Sheet tidak ditemukan. Gunakan file hasil Ekspor Stocker"
            }
        } catch (e: Exception) {
            false to "Gagal impor file: ${e.message ?: "format tidak didukung"}"
        }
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
            val isOpname = st.id.startsWith("SO_") || st.note.startsWith("[SO]")
            val pcsLabel = if (st.qtyBase >= 0) "+${numFmt.format(st.qtyBase)}" else numFmt.format(st.qtyBase)
            rawList.add(
                RawTx(
                    sortTime = parseMillis(st.date),
                    orderIdx = seq++,
                    kind = if (isOpname) "OPNAME" else "MASUK",
                    entryId = st.id,
                    date = st.date,
                    partyId = "",
                    itemId = st.itemId,
                    stockDeltaCustomer = 0.0,
                    debtDeltaCustomer = 0L,
                    paidAmount = 0L,
                    pcsDisplay = pcsLabel,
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
                val isOpname = tx.kind == "OPNAME"
                TransactionLedgerRow(
                    entryId = tx.entryId,
                    kind = tx.kind,
                    date = tx.date,
                    partyCode = "GUDANG",
                    partyName = if (isOpname) "Stock Opname Gudang" else "Stok Masuk Gudang",
                    itemCode = iCode,
                    itemName = iName,
                    pcsText = tx.pcsDisplay,
                    paidAmount = 0L,
                    remainingCustomerStockText = "-",
                    remainingCustomerDebt = 0L,
                    isCustomerTx = false,
                    detailTitle = if (isOpname) "Detail Penyesuaian Stock Opname" else "Detail Stok Masuk Gudang",
                    detailText = "Tanggal: ${tx.date}\nProduk: $iCode - $iName\nSelisih Penyesuaian: ${tx.pcsDisplay} unit\nCatatan: ${tx.note.ifBlank { "-" }}",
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

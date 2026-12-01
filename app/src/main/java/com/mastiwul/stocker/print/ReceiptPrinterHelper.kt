package com.mastiwul.stocker.print

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.mastiwul.stocker.model.TransactionLedgerRow
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class ReceiptPrinterHelper(private val context: Context) {

    private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private val rupiahFmt = NumberFormat.getNumberInstance(Locale("id", "ID"))

    fun showPrintOptionsDialog(tx: TransactionLedgerRow) {
        val options = arrayOf(
            "Cetak Printer Thermal Bluetooth (58mm)",
            "Simpan PDF & Kirim File Struk"
        )
        AlertDialog.Builder(context)
            .setTitle("Cetak Struk [${tx.kind}]")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> printViaBluetoothThermal(tx)
                    1 -> generatePdfAndShare(tx)
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    fun buildPlainReceipt58mm(tx: TransactionLedgerRow): String {
        val nowTime = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("id", "ID")).format(Date())
        val titleJenis = when (tx.kind) {
            "AMBIL" -> "STRUK PENGAMBILAN BARANG"
            "SETOR" -> "STRUK SETORAN / PEMBAYARAN"
            "RETUR" -> "STRUK RETUR BARANG"
            else -> "BUKTI STOK MASUK"
        }

        val sb = StringBuilder()
        sb.appendLine("================================")
        sb.appendLine("            STOCKER             ")
        sb.appendLine("    Nota Transaksi & Piutang    ")
        sb.appendLine("================================")
        sb.appendLine(titleJenis)
        sb.appendLine("No Ref  : ${tx.entryId}")
        sb.appendLine("Tanggal : ${tx.date}")
        sb.appendLine("Cetak   : $nowTime")
        sb.appendLine("--------------------------------")
        sb.appendLine("ID RS   : ${tx.partyCode}")
        sb.appendLine("Nama    : ${tx.partyName}")
        sb.appendLine("--------------------------------")

        when (tx.kind) {
            "AMBIL" -> {
                sb.appendLine("Produk  : ${tx.itemCode} - ${tx.itemName}")
                sb.appendLine("Jumlah  : ${tx.pcsText} unit")
            }
            "SETOR" -> {
                sb.appendLine("Setoran : Rp ${rupiahFmt.format(tx.paidAmount)}")
                if (tx.pcsText != "0") {
                    sb.appendLine("Setara  : ${tx.pcsText} unit")
                }
            }
            "RETUR" -> {
                sb.appendLine("Produk  : ${tx.itemCode} - ${tx.itemName}")
                sb.appendLine("Retur   : ${tx.pcsText} unit")
            }
            else -> {
                sb.appendLine("Produk  : ${tx.itemCode} - ${tx.itemName}")
                sb.appendLine("Masuk   : ${tx.pcsText} unit")
            }
        }

        val noteLine = tx.detailText.lines()
            .firstOrNull { it.startsWith("Catatan:") }
            ?.removePrefix("Catatan:")
            ?.trim()
            .orEmpty()
        if (noteLine.isNotBlank() && noteLine != "-") {
            sb.appendLine("Catatan : $noteLine")
        }

        if (tx.isCustomerTx) {
            sb.appendLine("--------------------------------")
            sb.appendLine("Sisa Stok RS : ${tx.remainingCustomerStockText} unit")
            sb.appendLine("Sisa Utang   : Rp ${rupiahFmt.format(tx.remainingCustomerDebt)}")
        }

        sb.appendLine("================================")
        sb.appendLine("   Terima Kasih - Simpan Struk  ")
        return sb.toString()
    }

    @SuppressLint("MissingPermission")
    private fun printViaBluetoothThermal(tx: TransactionLedgerRow) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                Toast.makeText(
                    context,
                    "Izinkan akses Perangkat Terdekat (Bluetooth) di Pengaturan Aplikasi HP",
                    Toast.LENGTH_LONG
                ).show()
                return
            }
        }

        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter: BluetoothAdapter? = btManager?.adapter
        if (adapter == null || !adapter.isEnabled) {
            Toast.makeText(context, "Aktifkan Bluetooth terlebih dahulu", Toast.LENGTH_SHORT).show()
            return
        }

        val pairedDevices: List<BluetoothDevice> = adapter.bondedDevices?.toList().orEmpty()
        if (pairedDevices.isEmpty()) {
            Toast.makeText(
                context,
                "Belum ada printer Bluetooth yang dipasangkan (Pair) di pengaturan HP",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val deviceNames = pairedDevices.map { "${it.name ?: "Printer"} (${it.address})" }.toTypedArray()
        AlertDialog.Builder(context)
            .setTitle("Pilih Printer Bluetooth")
            .setItems(deviceNames) { _, idx ->
                sendEscPosToDevice(pairedDevices[idx], buildPlainReceipt58mm(tx) + "\n\n\n")
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    @SuppressLint("MissingPermission")
    private fun sendEscPosToDevice(device: BluetoothDevice, receiptText: String) {
        Toast.makeText(context, "Mengirim struk ke ${device.name ?: "Printer"}...", Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val socket = device.createRfcommSocketToServiceRecord(sppUuid)
                socket.connect()
                val out = socket.outputStream
                val initPrinter = byteArrayOf(0x1B, 0x40)
                val alignLeft = byteArrayOf(0x1B, 0x61, 0x00)
                val paperFeed = byteArrayOf(0x1B, 0x64, 0x03)

                out.write(initPrinter)
                out.write(alignLeft)
                out.write(receiptText.toByteArray(Charsets.UTF_8))
                out.write(paperFeed)
                out.flush()
                Thread.sleep(350)
                socket.close()

                Handler(Looper.getMainLooper()).post {
                    Toast.makeText(context, "Struk berhasil dicetak ✓", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Handler(Looper.getMainLooper()).post {
                    Toast.makeText(
                        context,
                        "Gagal terhubung ke printer: ${e.message ?: "Pastikan printer menyala"}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }.start()
    }

    private fun generatePdfAndShare(tx: TransactionLedgerRow) {
        try {
            val rawLines = buildPlainReceipt58mm(tx).lines()
            val wrappedLines = mutableListOf<String>()
            for (line in rawLines) {
                if (line.length <= 34) {
                    wrappedLines.add(line)
                } else {
                    line.chunked(34).forEach { wrappedLines.add(it) }
                }
            }

            val pageWidth = 240
            val lineHeight = 14
            val marginTop = 24
            val marginBottom = 24
            val pageHeight = (marginTop + marginBottom + (wrappedLines.size * lineHeight)).coerceAtLeast(220)

            val pdfDocument = PdfDocument()
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas = page.canvas

            canvas.drawColor(Color.WHITE)

            val paint = Paint().apply {
                color = Color.BLACK
                textSize = 9.5f
                typeface = Typeface.MONOSPACE
                isAntiAlias = true
            }

            var y = marginTop.toFloat()
            for (line in wrappedLines) {
                canvas.drawText(line, 14f, y, paint)
                y += lineHeight
            }

            pdfDocument.finishPage(page)

            val cleanCode = tx.partyCode.replace(Regex("[^A-Za-z0-9]"), "")
            val fileName = "Struk_${tx.kind}_${cleanCode}_${tx.entryId}.pdf"
            val pdfFile = File(context.cacheDir, fileName)
            FileOutputStream(pdfFile).use { fos ->
                pdfDocument.writeTo(fos)
            }
            pdfDocument.close()

            val pdfUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                pdfFile
            )

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, pdfUri)
                putExtra(Intent.EXTRA_SUBJECT, "Struk ${tx.kind} - ${tx.partyCode} ${tx.partyName}")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Struk ${tx.kind} (${tx.date}) - ${tx.partyCode} ${tx.partyName}"
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val chooser = Intent.createChooser(shareIntent, "Kirim File Struk PDF")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        } catch (e: Exception) {
            Toast.makeText(
                context,
                "Gagal membuat PDF struk: ${e.message ?: "kesalahan sistem"}",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}

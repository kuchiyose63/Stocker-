package com.mastiwul.stocker.print

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.TextPaint
import android.text.TextUtils
import android.view.Gravity
import android.widget.Toast
import androidx.core.content.FileProvider
import com.mastiwul.stocker.ui.OtomaxGridAdapter
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object TableExportHelper {

    fun exportAndShareJpg(
        context: Context,
        reportTitle: String,
        subtitleInfo: String,
        columns: List<OtomaxGridAdapter.ColumnSpec>,
        rows: List<OtomaxGridAdapter.GridRow>,
        chooserTitle: String = "Bagikan Laporan JPG"
    ) {
        if (rows.isEmpty()) {
            Toast.makeText(context, "Tidak ada data untuk diexport", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val bitmap = renderTableToBitmap(reportTitle, subtitleInfo, columns, rows)
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val safeTitle = reportTitle.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val file = File(exportDir, "${safeTitle}_$timestamp.jpg")

            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            bitmap.recycle()

            shareFile(context, file, "image/jpeg", chooserTitle)
        } catch (e: Exception) {
            Toast.makeText(context, "Gagal membuat JPG: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun exportAndSharePdf(
        context: Context,
        reportTitle: String,
        subtitleInfo: String,
        columns: List<OtomaxGridAdapter.ColumnSpec>,
        rows: List<OtomaxGridAdapter.GridRow>,
        chooserTitle: String = "Bagikan Laporan PDF"
    ) {
        if (rows.isEmpty()) {
            Toast.makeText(context, "Tidak ada data untuk diexport", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val pdfDocument = PdfDocument()
            val colWidths = calculateColumnWidthsPx(columns)
            val tableWidth = colWidths.sum()
            val margin = 28
            val pageWidth = maxOf(tableWidth + (margin * 2), 680)
            val pageHeight = 1120
            val headerBannerHeight = 76
            val tableHeaderHeight = 36
            val rowHeight = 32

            var pageNum = 1
            var yPos = margin
            var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
            var page = pdfDocument.startPage(pageInfo)
            var canvas = page.canvas

            drawReportBanner(canvas, margin, yPos, pageWidth - (margin * 2), reportTitle, subtitleInfo)
            yPos += headerBannerHeight
            drawTableHeader(canvas, margin, yPos, tableHeaderHeight, columns, colWidths)
            yPos += tableHeaderHeight

            rows.forEachIndexed { index, row ->
                if (yPos + rowHeight > pageHeight - margin) {
                    pdfDocument.finishPage(page)
                    pageNum++
                    pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                    page = pdfDocument.startPage(pageInfo)
                    canvas = page.canvas
                    yPos = margin
                    drawTableHeader(canvas, margin, yPos, tableHeaderHeight, columns, colWidths)
                    yPos += tableHeaderHeight
                }
                drawTableRow(canvas, margin, yPos, rowHeight, index, row, columns, colWidths)
                yPos += rowHeight
            }

            pdfDocument.finishPage(page)

            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val safeTitle = reportTitle.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val file = File(exportDir, "${safeTitle}_$timestamp.pdf")

            FileOutputStream(file).use { out ->
                pdfDocument.writeTo(out)
            }
            pdfDocument.close()

            shareFile(context, file, "application/pdf", chooserTitle)
        } catch (e: Exception) {
            Toast.makeText(context, "Gagal membuat PDF: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun renderTableToBitmap(
        reportTitle: String,
        subtitleInfo: String,
        columns: List<OtomaxGridAdapter.ColumnSpec>,
        rows: List<OtomaxGridAdapter.GridRow>
    ): Bitmap {
        val colWidths = calculateColumnWidthsPx(columns)
        val tableWidth = colWidths.sum()
        val margin = 24
        val width = maxOf(tableWidth + (margin * 2), 640)
        val bannerHeight = 76
        val headerHeight = 38
        val rowHeight = 34
        val height = margin + bannerHeight + headerHeight + (rows.size * rowHeight) + margin

        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        var yPos = margin
        drawReportBanner(canvas, margin, yPos, width - (margin * 2), reportTitle, subtitleInfo)
        yPos += bannerHeight

        drawTableHeader(canvas, margin, yPos, headerHeight, columns, colWidths)
        yPos += headerHeight

        rows.forEachIndexed { index, row ->
            drawTableRow(canvas, margin, yPos, rowHeight, index, row, columns, colWidths)
            yPos += rowHeight
        }

        return bitmap
    }

    private fun calculateColumnWidthsPx(columns: List<OtomaxGridAdapter.ColumnSpec>): List<Int> {
        return columns.map { col ->
            (col.widthDp * 1.45f).toInt().coerceAtLeast(80)
        }
    }

    private fun drawReportBanner(
        canvas: Canvas,
        x: Int,
        y: Int,
        width: Int,
        title: String,
        subtitle: String
    ) {
        val bgPaint = Paint().apply { color = Color.parseColor("#0A3D91") }
        canvas.drawRect(x.toFloat(), y.toFloat(), (x + width).toFloat(), (y + 66).toFloat(), bgPaint)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#DCE8FA")
            textSize = 13f
        }

        val printDate = SimpleDateFormat("dd MMM yyyy HH:mm", Locale("id", "ID")).format(Date())
        canvas.drawText(title, (x + 14).toFloat(), (y + 28).toFloat(), titlePaint)
        val fullSub = if (subtitle.isNotBlank()) "$subtitle • Dicetak: $printDate" else "Dicetak: $printDate"
        val ellipsizedSub = TextUtils.ellipsize(fullSub, subPaint, (width - 28).toFloat(), TextUtils.TruncateAt.END).toString()
        canvas.drawText(ellipsizedSub, (x + 14).toFloat(), (y + 50).toFloat(), subPaint)
    }

    private fun drawTableHeader(
        canvas: Canvas,
        startX: Int,
        y: Int,
        height: Int,
        columns: List<OtomaxGridAdapter.ColumnSpec>,
        colWidths: List<Int>
    ) {
        val totalW = colWidths.sum()
        val bgPaint = Paint().apply { color = Color.parseColor("#E3ECF8") }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#B0C4DE")
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        canvas.drawRect(startX.toFloat(), y.toFloat(), (startX + totalW).toFloat(), (y + height).toFloat(), bgPaint)
        canvas.drawRect(startX.toFloat(), y.toFloat(), (startX + totalW).toFloat(), (y + height).toFloat(), borderPaint)

        var curX = startX
        columns.forEachIndexed { idx, col ->
            val w = colWidths[idx]
            val cleanTitle = col.title.replace(" ▲", "").replace(" ▼", "")
            val text = TextUtils.ellipsize(cleanTitle, textPaint, (w - 14).toFloat(), TextUtils.TruncateAt.END).toString()
            val textWidth = textPaint.measureText(text)
            val drawX = when {
                (col.gravity and Gravity.END) == Gravity.END -> (curX + w - 8 - textWidth)
                (col.gravity and Gravity.CENTER_HORIZONTAL) == Gravity.CENTER_HORIZONTAL -> (curX + (w - textWidth) / 2f)
                else -> (curX + 8).toFloat()
            }
            val drawY = y + (height / 2f) + 5f
            canvas.drawText(text, drawX, drawY, textPaint)
            curX += w
            canvas.drawLine(curX.toFloat(), y.toFloat(), curX.toFloat(), (y + height).toFloat(), borderPaint)
        }
    }

    private fun drawTableRow(
        canvas: Canvas,
        startX: Int,
        y: Int,
        height: Int,
        rowIndex: Int,
        row: OtomaxGridAdapter.GridRow,
        columns: List<OtomaxGridAdapter.ColumnSpec>,
        colWidths: List<Int>
    ) {
        val totalW = colWidths.sum()
        val bgPaint = Paint().apply {
            color = if (rowIndex % 2 == 0) Color.WHITE else Color.parseColor("#F8FAFC")
        }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }

        canvas.drawRect(startX.toFloat(), y.toFloat(), (startX + totalW).toFloat(), (y + height).toFloat(), bgPaint)
        canvas.drawRect(startX.toFloat(), y.toFloat(), (startX + totalW).toFloat(), (y + height).toFloat(), borderPaint)

        var curX = startX
        columns.forEachIndexed { idx, col ->
            val w = colWidths[idx]
            val rawText = row.cells.getOrElse(idx) { "" }.replace("\n", " ")
            val textColor = row.textColors.getOrNull(idx) ?: Color.parseColor("#0F172A")

            val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = textColor
                textSize = if (rawText == "✓" || rawText == "✕") 17f else 13.5f
                typeface = if (row.textColors.getOrNull(idx) != null) {
                    Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                } else {
                    Typeface.DEFAULT
                }
            }

            val text = TextUtils.ellipsize(rawText, textPaint, (w - 14).toFloat(), TextUtils.TruncateAt.END).toString()
            val textWidth = textPaint.measureText(text)
            val drawX = when {
                (col.gravity and Gravity.END) == Gravity.END -> (curX + w - 8 - textWidth)
                (col.gravity and Gravity.CENTER_HORIZONTAL) == Gravity.CENTER_HORIZONTAL -> (curX + (w - textWidth) / 2f)
                else -> (curX + 8).toFloat()
            }
            val drawY = y + (height / 2f) + 5f
            canvas.drawText(text, drawX, drawY, textPaint)
            curX += w
            canvas.drawLine(curX.toFloat(), y.toFloat(), curX.toFloat(), (y + height).toFloat(), borderPaint)
        }
    }

    private fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }
}

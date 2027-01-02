package com.mastiwul.stocker.print

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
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
        chooserTitle: String = "Bagikan Laporan JPG",
        sideNoteTitle: String = "KETERANGAN",
        sideNoteLines: List<String> = emptyList()
    ) {
        if (rows.isEmpty()) {
            Toast.makeText(context, "Tidak ada data untuk diexport", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val bitmap = renderTableToBitmap(
                reportTitle = reportTitle,
                subtitleInfo = subtitleInfo,
                columns = columns,
                rows = rows,
                sideNoteTitle = sideNoteTitle,
                sideNoteLines = sideNoteLines
            )
            val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val safeTitle = reportTitle.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val file = File(exportDir, "${safeTitle}_$timestamp.png")

            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bitmap.recycle()

            shareFile(context, file, "image/png", chooserTitle)
        } catch (e: Exception) {
            Toast.makeText(context, "Gagal membuat Gambar HD: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun exportAndSharePdf(
        context: Context,
        reportTitle: String,
        subtitleInfo: String,
        columns: List<OtomaxGridAdapter.ColumnSpec>,
        rows: List<OtomaxGridAdapter.GridRow>,
        chooserTitle: String = "Bagikan Laporan PDF",
        sideNoteTitle: String = "KETERANGAN",
        sideNoteLines: List<String> = emptyList()
    ) {
        if (rows.isEmpty()) {
            Toast.makeText(context, "Tidak ada data untuk diexport", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val pdfDocument = PdfDocument()
            val colWidths = calculateColumnWidthsPx(columns)
            val tableWidth = colWidths.sum()
            val hasSideNote = sideNoteLines.isNotEmpty()
            val sideNoteGap = if (hasSideNote) 18 else 0
            val sideNoteWidth = if (hasSideNote) 260 else 0
            val margin = 28
            val contentWidth = tableWidth + sideNoteGap + sideNoteWidth
            val pageWidth = maxOf(contentWidth + (margin * 2), 680)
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

            val tableStartY = yPos
            drawTableHeader(canvas, margin, yPos, tableHeaderHeight, columns, colWidths)
            if (hasSideNote) {
                drawSideNoteBox(
                    canvas = canvas,
                    startX = margin + tableWidth + sideNoteGap,
                    startY = tableStartY,
                    width = sideNoteWidth,
                    minHeight = tableHeaderHeight + (rows.size * rowHeight).coerceAtMost(pageHeight - margin - tableStartY - tableHeaderHeight),
                    title = sideNoteTitle,
                    lines = sideNoteLines
                )
            }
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
        rows: List<OtomaxGridAdapter.GridRow>,
        sideNoteTitle: String,
        sideNoteLines: List<String>
    ): Bitmap {
        val colWidths = calculateColumnWidthsPx(columns)
        val tableWidth = colWidths.sum()
        val hasSideNote = sideNoteLines.isNotEmpty()
        val sideNoteGap = if (hasSideNote) 18 else 0
        val sideNoteWidth = if (hasSideNote) 260 else 0
        val margin = 24
        val contentWidth = tableWidth + sideNoteGap + sideNoteWidth
        val width = maxOf(contentWidth + (margin * 2), 640)
        val bannerHeight = 76
        val headerHeight = 38
        val rowHeight = 34
        val tableHeight = headerHeight + (rows.size * rowHeight)
        val sideNoteNeededHeight = if (hasSideNote) measureSideNoteHeight(sideNoteLines, sideNoteWidth) else 0
        val bodyHeight = maxOf(tableHeight, sideNoteNeededHeight)
        val height = margin + bannerHeight + bodyHeight + margin

        // Render HD 2.5x dengan batas aman memori (maks sisi 4096px)
        val desiredScale = 2.5f
        val maxDimPx = 4096f
        val safeScale = minOf(
            desiredScale,
            maxDimPx / width.coerceAtLeast(1),
            maxDimPx / height.coerceAtLeast(1)
        ).coerceAtLeast(1f)
        val scaledW = (width * safeScale).toInt().coerceAtLeast(1)
        val scaledH = (height * safeScale).toInt().coerceAtLeast(1)

        val bitmap = Bitmap.createBitmap(scaledW, scaledH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(safeScale, safeScale)
        canvas.drawColor(Color.WHITE)

        var yPos = margin
        drawReportBanner(canvas, margin, yPos, width - (margin * 2), reportTitle, subtitleInfo)
        yPos += bannerHeight

        val tableStartY = yPos
        drawTableHeader(canvas, margin, yPos, headerHeight, columns, colWidths)
        yPos += headerHeight

        rows.forEachIndexed { index, row ->
            drawTableRow(canvas, margin, yPos, rowHeight, index, row, columns, colWidths)
            yPos += rowHeight
        }

        if (hasSideNote) {
            drawSideNoteBox(
                canvas = canvas,
                startX = margin + tableWidth + sideNoteGap,
                startY = tableStartY,
                width = sideNoteWidth,
                minHeight = bodyHeight,
                title = sideNoteTitle,
                lines = sideNoteLines
            )
        }

        return bitmap
    }

    private fun wrapTextLines(text: String, paint: TextPaint, maxWidth: Float): List<String> {
        if (text.isBlank()) return listOf("")
        val result = mutableListOf<String>()
        text.split("\n").forEach { paragraph ->
            val words = paragraph.trim().split(Regex("\\s+"))
            if (words.isEmpty() || (words.size == 1 && words[0].isEmpty())) {
                result.add("")
                return@forEach
            }
            var currentLine = words[0]
            for (i in 1 until words.size) {
                val candidate = "$currentLine ${words[i]}"
                if (paint.measureText(candidate) <= maxWidth) {
                    currentLine = candidate
                } else {
                    result.add(currentLine)
                    currentLine = words[i]
                }
            }
            result.add(currentLine)
        }
        return result
    }

    private fun measureSideNoteHeight(lines: List<String>, width: Int): Int {
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 13.5f
        }
        val maxTextWidth = (width - 28).toFloat().coerceAtLeast(80f)
        var totalLines = 0
        lines.forEach { line ->
            totalLines += wrapTextLines(line, textPaint, maxTextWidth).size
        }
        return 52 + (totalLines * 22) + 18
    }

    private fun drawSideNoteBox(
        canvas: Canvas,
        startX: Int,
        startY: Int,
        width: Int,
        minHeight: Int,
        title: String,
        lines: List<String>
    ) {
        val boxHeight = maxOf(minHeight, measureSideNoteHeight(lines, width))
        val boxRect = RectF(
            startX.toFloat(),
            startY.toFloat(),
            (startX + width).toFloat(),
            (startY + boxHeight).toFloat()
        )
        val headerRect = RectF(
            startX.toFloat(),
            startY.toFloat(),
            (startX + width).toFloat(),
            (startY + 38).toFloat()
        )

        val bgPaint = Paint().apply { color = Color.parseColor("#F8FAFC") }
        val headerPaint = Paint().apply { color = Color.parseColor("#E3ECF8") }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#B0C4DE")
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0A3D91")
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        canvas.drawRect(boxRect, bgPaint)
        canvas.drawRect(headerRect, headerPaint)
        canvas.drawRect(boxRect, borderPaint)
        canvas.drawLine(
            startX.toFloat(),
            (startY + 38).toFloat(),
            (startX + width).toFloat(),
            (startY + 38).toFloat(),
            borderPaint
        )

        val titleWidth = titlePaint.measureText(title)
        canvas.drawText(
            title,
            startX + ((width - titleWidth) / 2f).coerceAtLeast(12f),
            startY + 24f,
            titlePaint
        )

        val maxTextWidth = (width - 28).toFloat().coerceAtLeast(80f)
        var cursorY = startY + 62f

        lines.forEach { rawLine ->
            val colorHex = when {
                rawLine.trimStart().startsWith("✓") -> "#16A34A"
                rawLine.trimStart().startsWith("✕") -> "#DC2626"
                else -> "#1E293B"
            }
            val isBold = rawLine.trimStart().startsWith("✓") ||
                rawLine.trimStart().startsWith("✕") ||
                rawLine.trimStart().startsWith("Catatan:")
            val linePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor(colorHex)
                textSize = 13.5f
                typeface = if (isBold) {
                    Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                } else {
                    Typeface.DEFAULT
                }
            }
            val wrapped = wrapTextLines(rawLine, linePaint, maxTextWidth)
            wrapped.forEach { lineText ->
                canvas.drawText(lineText, (startX + 14).toFloat(), cursorY, linePaint)
                cursorY += 22f
            }
        }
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
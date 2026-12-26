package com.example.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.ComparisonState
import com.example.data.InspectionPhoto
import com.example.data.ItemCondition
import com.example.data.Tenancy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object PdfReportGenerator {
    // A4 dimensions in points (72 dpi)
    private const val PAGE_W = 595
    private const val PAGE_H = 842
    private const val MARGIN = 32f
    private const val CONTENT_W = PAGE_W - MARGIN * 2

    private val colorNavy = Color.parseColor("#16324F")
    private val colorIce = Color.parseColor("#EDF4F9")
    private val colorBorder = Color.parseColor("#C2D2E0")
    private val colorInk = Color.parseColor("#102030")
    private val colorMuted = Color.parseColor("#54687B")
    private val colorGood = Color.parseColor("#15803D")
    private val colorBad = Color.parseColor("#B91C1C")
    private val colorAmber = Color.parseColor("#B45309")

    suspend fun generateTenancyReport(
        context: Context,
        tenancy: Tenancy,
        photos: List<InspectionPhoto>
    ): Result<Uri> = withContext(Dispatchers.IO) {
        try {
            val pdf = PdfDocument()
            var pageNum = 1
            var pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create()
            var page = pdf.startPage(pageInfo)
            var canvas = page.canvas
            var y = MARGIN

            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 0.7f
                color = colorBorder
            }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colorInk
                textSize = 9f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colorInk
                textSize = 9f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }

            fun finishAndStartNextPage() {
                drawFooter(canvas, pageNum, textPaint)
                pdf.finishPage(page)
                pageNum++
                pageInfo = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create()
                page = pdf.startPage(pageInfo)
                canvas = page.canvas
                y = MARGIN
            }

            // Header banner mirroring the user's original PDF
            fillPaint.color = colorNavy
            canvas.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 36f, fillPaint)
            boldPaint.color = Color.WHITE
            boldPaint.textSize = 13.5f
            boldPaint.textAlign = Paint.Align.CENTER
            canvas.drawText(
                "MOVE IN / MOVE OUT CHECKING LIST",
                PAGE_W / 2f,
                y + 23f,
                boldPaint
            )
            boldPaint.textAlign = Paint.Align.LEFT
            boldPaint.color = colorInk
            boldPaint.textSize = 9f
            y += 46f

            // Metadata row
            textPaint.color = colorInk
            textPaint.textSize = 9.5f
            boldPaint.textSize = 9.5f
            canvas.drawText("Property / Unit: ", MARGIN, y, boldPaint)
            canvas.drawText(tenancy.propertyUnit, MARGIN + 78f, y, textPaint)
            canvas.drawText("Tenant: ", MARGIN + 275f, y, boldPaint)
            canvas.drawText(tenancy.tenantName.ifBlank { "—" }, MARGIN + 318f, y, textPaint)
            y += 15f

            textPaint.color = colorMuted
            textPaint.textSize = 8f
            canvas.drawText(
                "Status: ${tenancy.statusEnum.label}    •    Generated: ${DateUtils.formatDateTimeForReport()}    •    Photos: ${photos.size}",
                MARGIN,
                y,
                textPaint
            )
            y += 14f

            // Comparison summary strip
            val items = tenancy.sortedItems
            val newDmg = items.count { it.compare() == ComparisonState.NEW_DAMAGE }
            val existing = items.count { it.compare() == ComparisonState.EXISTING_ISSUE }
            val resolved = items.count { it.compare() == ComparisonState.RESOLVED }
            val goodCount = items.count { it.compare() == ComparisonState.GOOD_UNCHANGED }

            fillPaint.color = colorIce
            canvas.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 22f, fillPaint)
            canvas.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 22f, strokePaint)
            boldPaint.textSize = 8f
            boldPaint.color = if (newDmg > 0) colorBad else colorInk
            canvas.drawText("New Damage: $newDmg", MARGIN + 10f, y + 14f, boldPaint)
            boldPaint.color = colorAmber
            canvas.drawText("Existing Issue: $existing", MARGIN + 125f, y + 14f, boldPaint)
            boldPaint.color = colorGood
            canvas.drawText("Fixed: $resolved", MARGIN + 250f, y + 14f, boldPaint)
            boldPaint.color = colorGood
            canvas.drawText("OK / Unchanged: $goodCount", MARGIN + 335f, y + 14f, boldPaint)
            boldPaint.color = colorInk
            y += 30f

            // Column widths summing to CONTENT_W (531)
            val colItem = 148f
            val colMI = 54f
            val colMO = 54f
            val colDate = 68f
            val colRemarks = CONTENT_W - (colItem + colMI + colMO + colDate)

            fun drawTableHeader() {
                fillPaint.color = colorNavy
                canvas.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 22f, fillPaint)
                boldPaint.color = Color.WHITE
                boldPaint.textSize = 8f
                var cx = MARGIN
                canvas.drawText("Items", cx + 6f, y + 14f, boldPaint)
                cx += colItem
                canvas.drawText("Move-In", cx + 6f, y + 14f, boldPaint)
                cx += colMI
                canvas.drawText("Move-Out", cx + 6f, y + 14f, boldPaint)
                cx += colMO
                canvas.drawText("Date", cx + 6f, y + 14f, boldPaint)
                cx += colDate
                canvas.drawText("Remarks / Change", cx + 6f, y + 14f, boldPaint)
                boldPaint.color = colorInk
                y += 22f
            }

            drawTableHeader()

            items.forEachIndexed { idx, item ->
                val cmp = item.compare()
                val remarkLines = buildList {
                    if (cmp == ComparisonState.NEW_DAMAGE) add("[NEW DAMAGE]")
                    else if (cmp == ComparisonState.RESOLVED) add("[FIXED]")
                    if (item.moveInRemarks.isNotBlank()) add("In: ${item.moveInRemarks}")
                    if (item.moveOutRemarks.isNotBlank()) add("Out: ${item.moveOutRemarks}")
                }.joinToString(" • ")

                val rowH = if (remarkLines.length > 36) 27f else 19f
                if (y + rowH > PAGE_H - 56f) {
                    finishAndStartNextPage()
                    drawTableHeader()
                }

                fillPaint.color = if (idx % 2 == 1) colorIce else Color.WHITE
                canvas.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + rowH, fillPaint)

                // Draw cell borders
                var cx = MARGIN
                canvas.drawRect(cx, y, cx + colItem, y + rowH, strokePaint)
                textPaint.color = colorInk
                textPaint.textSize = 7.8f
                canvas.drawText(
                    truncate("${idx + 1}. ${item.name}", 28),
                    cx + 5f,
                    y + 12.5f,
                    textPaint
                )
                cx += colItem

                canvas.drawRect(cx, y, cx + colMI, y + rowH, strokePaint)
                drawConditionLabel(canvas, item.moveInEnum, cx + 6f, y + 12.5f, boldPaint)
                cx += colMI

                canvas.drawRect(cx, y, cx + colMO, y + rowH, strokePaint)
                drawConditionLabel(canvas, item.moveOutEnum, cx + 6f, y + 12.5f, boldPaint)
                cx += colMO

                val dateText = item.moveOutDate.ifBlank { item.moveInDate }
                canvas.drawRect(cx, y, cx + colDate, y + rowH, strokePaint)
                textPaint.color = colorMuted
                textPaint.textSize = 7.2f
                canvas.drawText(truncate(dateText, 12), cx + 5f, y + 12.5f, textPaint)
                cx += colDate

                canvas.drawRect(cx, y, cx + colRemarks, y + rowH, strokePaint)
                textPaint.color = if (cmp == ComparisonState.NEW_DAMAGE) colorBad else colorInk
                textPaint.textSize = 7.2f
                drawWrappedText(canvas, remarkLines, cx + 5f, y + 11f, colRemarks - 10f, 10f, 2, textPaint)

                y += rowH
            }

            // NOTES section
            y += 14f
            if (y + 150f > PAGE_H - 46f) {
                finishAndStartNextPage()
            }

            fillPaint.color = colorNavy
            canvas.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 18f, fillPaint)
            boldPaint.color = Color.WHITE
            boldPaint.textSize = 8f
            canvas.drawText("NOTES", MARGIN + 6f, y + 12f, boldPaint)
            boldPaint.color = colorInk
            y += 18f

            val notesCombined = buildString {
                if (tenancy.moveInNotes.isNotBlank()) append("Move-In: ${tenancy.moveInNotes}")
                if (tenancy.moveOutNotes.isNotBlank()) {
                    if (isNotEmpty()) append("\n")
                    append("Move-Out: ${tenancy.moveOutNotes}")
                }
                if (isEmpty()) append("—")
            }
            val notesBoxH = 52f
            fillPaint.color = Color.WHITE
            canvas.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + notesBoxH, fillPaint)
            canvas.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + notesBoxH, strokePaint)
            textPaint.color = colorInk
            textPaint.textSize = 8f
            drawWrappedText(canvas, notesCombined, MARGIN + 6f, y + 13f, CONTENT_W - 12f, 11f, 4, textPaint)
            y += notesBoxH + 18f

            // Signature grid (2x2: Move-In Inspector, Move-In Tenant, Move-Out Inspector, Move-Out Tenant)
            if (y + 145f > PAGE_H - 46f) {
                finishAndStartNextPage()
            }
            val sigW = (CONTENT_W - 18f) / 2f
            val sigH = 62f

            drawSignatureBox(
                canvas, MARGIN, y, sigW, sigH,
                label = "Move-in inspection by:",
                signerName = tenancy.moveInInspectorName,
                encodedSig = tenancy.moveInInspectorSig,
                strokePaint = strokePaint, boldPaint = boldPaint, textPaint = textPaint
            )
            drawSignatureBox(
                canvas, MARGIN + sigW + 18f, y, sigW, sigH,
                label = "Move-in tenant signature:",
                signerName = tenancy.moveInTenantSignerName,
                encodedSig = tenancy.moveInTenantSig,
                strokePaint = strokePaint, boldPaint = boldPaint, textPaint = textPaint
            )
            y += sigH + 12f
            drawSignatureBox(
                canvas, MARGIN, y, sigW, sigH,
                label = "Move-out inspection by:",
                signerName = tenancy.moveOutInspectorName,
                encodedSig = tenancy.moveOutInspectorSig,
                strokePaint = strokePaint, boldPaint = boldPaint, textPaint = textPaint
            )
            drawSignatureBox(
                canvas, MARGIN + sigW + 18f, y, sigW, sigH,
                label = "Move-out tenant signature:",
                signerName = tenancy.moveOutTenantSignerName,
                encodedSig = tenancy.moveOutTenantSig,
                strokePaint = strokePaint, boldPaint = boldPaint, textPaint = textPaint
            )

            // Photo evidence appendix
            if (photos.isNotEmpty()) {
                val itemNames = items.associate { it.id to it.name }
                finishAndStartNextPage()
                fillPaint.color = colorNavy
                canvas.drawRect(MARGIN, y, MARGIN + CONTENT_W, y + 26f, fillPaint)
                boldPaint.color = Color.WHITE
                boldPaint.textSize = 11f
                canvas.drawText("PHOTO EVIDENCE APPENDIX (${photos.size})", MARGIN + 10f, y + 17f, boldPaint)
                boldPaint.color = colorInk
                y += 38f

                val cardW = (CONTENT_W - 14f) / 2f
                val cardH = 185f
                photos.chunked(2).forEach { row ->
                    if (y + cardH > PAGE_H - 50f) {
                        finishAndStartNextPage()
                    }
                    row.forEachIndexed { colIdx, photo ->
                        val px = MARGIN + colIdx * (cardW + 14f)
                        drawPhotoCard(
                            canvas, px, y, cardW, cardH,
                            title = itemNames[photo.itemId] ?: "Item",
                            subtitle = "${photo.phaseEnum.label}${if (photo.caption.isNotBlank()) " • ${photo.caption}" else ""}",
                            base64 = photo.jpegBase64,
                            strokePaint = strokePaint, boldPaint = boldPaint, textPaint = textPaint
                        )
                    }
                    y += cardH + 14f
                }
            }

            drawFooter(canvas, pageNum, textPaint)
            pdf.finishPage(page)

            val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
            val safeName = tenancy.propertyUnit.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32)
            val file = File(reportsDir, "UnitCheck_${safeName}_${System.currentTimeMillis()}.pdf")
            FileOutputStream(file).use { pdf.writeTo(it) }
            pdf.close()

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            Result.success(uri)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun drawConditionLabel(
        canvas: Canvas,
        condition: ItemCondition,
        x: Float,
        y: Float,
        paint: Paint
    ) {
        paint.textSize = 7.4f
        when (condition) {
            ItemCondition.GOOD -> {
                paint.color = colorGood
                canvas.drawText("✓ Good", x, y, paint)
            }
            ItemCondition.BAD -> {
                paint.color = colorBad
                canvas.drawText("✕ Bad", x, y, paint)
            }
            ItemCondition.UNCHECKED -> {
                paint.color = colorMuted
                canvas.drawText("—", x, y, paint)
            }
        }
        paint.color = colorInk
    }

    private fun drawSignatureBox(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        label: String,
        signerName: String,
        encodedSig: String,
        strokePaint: Paint,
        boldPaint: Paint,
        textPaint: Paint
    ) {
        canvas.drawRect(x, y, x + w, y + h, strokePaint)
        boldPaint.textSize = 7.6f
        boldPaint.color = colorNavy
        canvas.drawText(label, x + 6f, y + 12f, boldPaint)

        val strokes = SignatureCodec.decode(encodedSig)
        if (strokes.isNotEmpty()) {
            val sigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 1.6f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                color = colorNavy
            }
            val boxLeft = x + 10f
            val boxTop = y + 16f
            val boxW = w - 20f
            val boxH = h - 32f
            strokes.forEach { pts ->
                val path = Path()
                pts.forEachIndexed { idx, p ->
                    val px = boxLeft + p.x * boxW
                    val py = boxTop + p.y * boxH
                    if (idx == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                canvas.drawPath(path, sigPaint)
            }
        }

        textPaint.color = colorInk
        textPaint.textSize = 7.5f
        canvas.drawText(
            signerName.ifBlank { "________________________" },
            x + 6f,
            y + h - 5f,
            textPaint
        )
    }

    private fun drawPhotoCard(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        title: String,
        subtitle: String,
        base64: String,
        strokePaint: Paint,
        boldPaint: Paint,
        textPaint: Paint
    ) {
        canvas.drawRect(x, y, x + w, y + h, strokePaint)
        val bmp = ImageHelper.decodeBase64ToBitmap(base64)
        val imgRect = RectF(x + 6f, y + 6f, x + w - 6f, y + h - 36f)
        if (bmp != null) {
            val src = Rect(0, 0, bmp.width, bmp.height)
            // Preserve aspect ratio centered inside imgRect
            val scale = minOf(imgRect.width() / bmp.width, imgRect.height() / bmp.height)
            val dw = bmp.width * scale
            val dh = bmp.height * scale
            val dst = RectF(
                imgRect.centerX() - dw / 2f,
                imgRect.centerY() - dh / 2f,
                imgRect.centerX() + dw / 2f,
                imgRect.centerY() + dh / 2f
            )
            canvas.drawBitmap(bmp, src, dst, null)
            bmp.recycle()
        }
        boldPaint.color = colorInk
        boldPaint.textSize = 8f
        canvas.drawText(truncate(title, 34), x + 8f, y + h - 20f, boldPaint)
        textPaint.color = colorMuted
        textPaint.textSize = 7.2f
        canvas.drawText(truncate(subtitle, 42), x + 8f, y + h - 8f, textPaint)
    }

    private fun drawFooter(canvas: Canvas, pageNum: Int, textPaint: Paint) {
        textPaint.color = colorMuted
        textPaint.textSize = 7.5f
        canvas.drawText("UnitCheck — Move In / Move Out Checking List", MARGIN, PAGE_H - 18f, textPaint)
        textPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("Page $pageNum", PAGE_W - MARGIN, PAGE_H - 18f, textPaint)
        textPaint.textAlign = Paint.Align.LEFT
    }

    private fun truncate(text: String, maxChars: Int): String =
        if (text.length <= maxChars) text else text.take(maxChars - 1) + "…"

    private fun drawWrappedText(
        canvas: Canvas,
        text: String,
        x: Float,
        startY: Float,
        maxW: Float,
        lineH: Float,
        maxLines: Int,
        paint: Paint
    ) {
        if (text.isBlank()) return
        val lines = mutableListOf<String>()
        for (para in text.split('\n')) {
            var current = ""
            for (word in para.split(' ')) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxW) {
                    current = candidate
                } else {
                    if (current.isNotEmpty()) lines.add(current)
                    current = word
                }
            }
            if (current.isNotEmpty()) lines.add(current)
        }
        lines.take(maxLines).forEachIndexed { idx, line ->
            val shown = if (idx == maxLines - 1 && lines.size > maxLines) {
                truncate(line, (line.length - 2).coerceAtLeast(1))
            } else line
            canvas.drawText(shown, x, startY + idx * lineH, paint)
        }
    }
}

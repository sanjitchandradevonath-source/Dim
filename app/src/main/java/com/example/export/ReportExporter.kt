package com.example.export

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.local.ClientPaymentEntity
import com.example.data.local.EggSector
import com.example.data.local.PaymentMethod
import com.example.data.model.ClientSummary
import com.example.data.model.RawLedgerData
import com.example.data.model.ReportSummary
import com.example.data.model.SaleWithItems
import com.example.util.BanglaFormat
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale

object ReportExporter {

    private fun getExportsDir(context: Context): File {
        return File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
            .trim('_')
        return cleaned.ifBlank { "client" }.take(36)
    }

    /**
     * Generates a dedicated multi-page Bengali PDF statement for a single client account,
     * including regular/hatching breakdown, labor bills, due vs advance balance, all sales,
     * and all payments.
     */
    fun generateClientStatementPdf(
        context: Context,
        raw: RawLedgerData,
        summary: ClientSummary,
        sales: List<SaleWithItems>,
        payments: List<ClientPaymentEntity>,
        periodLabel: String,
    ): File {
        val dir = getExportsDir(context)
        val safeName = sanitizeFileName(summary.client.name)
        val fileName = "client_${safeName}_${BanglaFormat.todayKey()}.pdf"
        val outFile = File(dir, fileName)

        val typeface: Typeface = ResourcesCompat.getFont(context, R.font.hind_siliguri)
            ?: Typeface.DEFAULT

        val pdf = PdfDocument()
        val pageWidth = 595 // A4 width pt
        val pageHeight = 842 // A4 height pt
        val margin = 32f
        val contentWidth = (pageWidth - margin * 2).toInt()
        val footerReserve = 36f

        var pageNumber = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas = page.canvas
        var y = margin

        fun drawFooter() {
            val fPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = typeface
                textSize = 9f
                color = Color.parseColor("#6C7570")
            }
            val footerText = "${raw.businessName} • পৃষ্ঠা ${BanglaFormat.formatInteger(pageNumber)} • তৈরি: ${BanglaFormat.formatDateTime(System.currentTimeMillis())}"
            canvas.drawText(footerText, margin, pageHeight - 16f, fPaint)
        }

        fun newPage() {
            drawFooter()
            pdf.finishPage(page)
            pageNumber++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            canvas = page.canvas
            y = margin
        }

        fun drawTextBlock(
            text: String,
            sizeSp: Float,
            colorInt: Int,
            bold: Boolean = false,
            spacingAfter: Float = 5f,
        ) {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = if (bold) Typeface.create(typeface, Typeface.BOLD) else typeface
                textSize = sizeSp
                color = colorInt
            }
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2f, 1.0f)
                .build()
            if (y + layout.height > pageHeight - footerReserve) {
                newPage()
            }
            canvas.save()
            canvas.translate(margin, y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height + spacingAfter
        }

        fun drawDivider(colorInt: Int = Color.parseColor("#D5CCBE")) {
            if (y + 12f > pageHeight - footerReserve) newPage()
            val linePaint = Paint().apply {
                color = colorInt
                strokeWidth = 1f
            }
            canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            y += 10f
        }

        fun drawTwoColRow(label: String, value: String, valueColor: Int, bold: Boolean = false) {
            val leftW = (contentWidth * 0.62f).toInt()
            val rightW = contentWidth - leftW
            val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = if (bold) Typeface.create(typeface, Typeface.BOLD) else typeface
                textSize = if (bold) 11.5f else 10.5f
                color = Color.parseColor("#2A3630")
            }
            val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = if (bold) Typeface.create(typeface, Typeface.BOLD) else typeface
                textSize = if (bold) 11.5f else 10.5f
                color = valueColor
            }
            val lLayout = StaticLayout.Builder.obtain(label, 0, label.length, labelPaint, leftW).build()
            val vLayout = StaticLayout.Builder.obtain(value, 0, value.length, valuePaint, rightW)
                .setAlignment(Layout.Alignment.ALIGN_OPPOSITE)
                .build()
            val rowH = maxOf(lLayout.height, vLayout.height)
            if (y + rowH > pageHeight - footerReserve) newPage()
            canvas.save()
            canvas.translate(margin, y)
            lLayout.draw(canvas)
            canvas.restore()
            canvas.save()
            canvas.translate(margin + leftW, y)
            vLayout.draw(canvas)
            canvas.restore()
            y += rowH + 4f
        }

        // Emerald Header Banner
        val headerPaint = Paint().apply { color = Color.parseColor("#0A6648") }
        canvas.drawRoundRect(margin, y, pageWidth - margin, y + 72f, 10f, 10f, headerPaint)

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            textSize = 17f
            color = Color.WHITE
        }
        val titleLayout = StaticLayout.Builder.obtain(raw.businessName, 0, raw.businessName.length, titlePaint, contentWidth - 28).build()
        canvas.save()
        canvas.translate(margin + 14f, y + 10f)
        titleLayout.draw(canvas)
        canvas.restore()

        val bizMeta = listOfNotNull(
            "ক্লায়েন্ট হিসাব স্টেটমেন্ট",
            raw.businessPhone.takeIf { it.isNotBlank() },
            raw.businessAddress.takeIf { it.isNotBlank() },
        ).joinToString(" • ")
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = 10.5f
            color = Color.parseColor("#D0F0E2")
        }
        val subLayout = StaticLayout.Builder.obtain(bizMeta, 0, bizMeta.length, subPaint, contentWidth - 28).build()
        canvas.save()
        canvas.translate(margin + 14f, y + 36f)
        subLayout.draw(canvas)
        canvas.restore()

        val periodPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = 9.5f
            color = Color.parseColor("#FEECC9")
        }
        canvas.drawText("সময়কাল: $periodLabel", margin + 14f, y + 62f, periodPaint)
        y += 86f

        // Client Info Card
        val cardBg = Paint().apply { color = Color.parseColor("#F4F0E8") }
        val cardH = 66f
        canvas.drawRoundRect(margin, y, pageWidth - margin, y + cardH, 8f, 8f, cardBg)
        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            textSize = 14f
            color = Color.parseColor("#18221D")
        }
        canvas.drawText("ক্লায়েন্ট: ${summary.client.name}", margin + 12f, y + 24f, namePaint)

        val contactLine = listOfNotNull(
            summary.client.phone.takeIf { it.isNotBlank() }?.let { "মোবাইল: $it" },
            summary.client.address.takeIf { it.isNotBlank() }?.let { "ঠিকানা: $it" },
        ).joinToString(" • ").ifBlank { "আইডি: ${summary.client.id.take(12)}" }
        val contactPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = 10f
            color = Color.parseColor("#4D5B53")
        }
        canvas.drawText(contactLine, margin + 12f, y + 42f, contactPaint)

        val (statusText, statusColor) = when {
            summary.hasDue -> "অবস্থা: বাকি (কম দিয়েছে) ${BanglaFormat.formatTaka(summary.dueAmount)}" to Color.parseColor("#B3261E")
            summary.hasAdvance -> "অবস্থা: অগ্রিম জমা (বেশি দিয়েছে) ${BanglaFormat.formatTaka(summary.advanceAmount)}" to Color.parseColor("#0A6648")
            else -> "অবস্থা: সম্পূর্ণ পরিশোধিত (৳০)" to Color.parseColor("#0A6648")
        }
        val statusPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            textSize = 10.5f
            color = statusColor
        }
        canvas.drawText(statusText, margin + 12f, y + 58f, statusPaint)
        y += cardH + 14f

        // Overall Client Summary
        drawTextBlock("হিসাবের সারসংক্ষেপ (সর্বমোট)", 13f, Color.parseColor("#0A6648"), bold = true, spacingAfter = 6f)
        drawTwoColRow("সাধারণ ডিম বিক্রি", BanglaFormat.formatTaka(summary.regularSalesTotal), Color.parseColor("#B86E10"))
        drawTwoColRow("হ্যাচিং ডিম বিক্রি", BanglaFormat.formatTaka(summary.hatchingSalesTotal), Color.parseColor("#1A5E7A"))
        if (summary.totalLaborBill > 0.0) {
            drawTwoColRow("মোট লেবার বিল (অন্তর্ভুক্ত)", BanglaFormat.formatTaka(summary.totalLaborBill), Color.parseColor("#B86E10"))
        }
        drawTwoColRow("মোট বিক্রি (ডিম + লেবার)", BanglaFormat.formatTaka(summary.totalSales), Color.parseColor("#18221D"), bold = true)
        drawTwoColRow("মোট টাকা জমা", BanglaFormat.formatTaka(summary.totalPaid), Color.parseColor("#0A6648"))
        drawTwoColRow("মোট কেনা ডিমের সংখ্যা", "${BanglaFormat.formatInteger(summary.totalEggsBought)} পিস", Color.parseColor("#18221D"))
        drawDivider()
        when {
            summary.hasDue -> drawTwoColRow("সর্বমোট বকেয়া (কম দিয়েছে)", BanglaFormat.formatTaka(summary.dueAmount), Color.parseColor("#B3261E"), bold = true)
            summary.hasAdvance -> drawTwoColRow("সর্বমোট অগ্রিম জমা (বেশি দিয়েছে)", BanglaFormat.formatTaka(summary.advanceAmount), Color.parseColor("#0A6648"), bold = true)
            else -> drawTwoColRow("সর্বমোট হিসাব", "পরিশোধিত (৳০)", Color.parseColor("#0A6648"), bold = true)
        }
        y += 8f

        // Sales History
        val activeSales = sales.filter { !it.sale.isCancelled }
        drawTextBlock("বিক্রির বিস্তারিত তালিকা (${BanglaFormat.formatInteger(activeSales.size)}টি)", 13f, Color.parseColor("#0A6648"), bold = true, spacingAfter = 6f)
        if (activeSales.isEmpty()) {
            drawTextBlock("এই সময়ে কোনো বিক্রি নেই।", 10f, Color.GRAY, spacingAfter = 8f)
        } else {
            activeSales.forEach { sItem ->
                val s = sItem.sale
                val itemsText = sItem.items.joinToString(" • ") {
                    "${it.categoryNameSnapshot}: ${BanglaFormat.formatInteger(it.quantity)}×${BanglaFormat.formatUnitPrice(it.unitSellPrice)}"
                }
                val laborPart = if (s.laborBill > 0.0) " | লেবার বিল: ${BanglaFormat.formatTaka(s.laborBill)}" else ""
                val notePart = if (s.note.isNotBlank()) " | মন্তব্য: ${s.note}" else ""
                drawTextBlock(
                    text = "${BanglaFormat.formatDateKey(s.dateKey)} [${s.txCode}] • ${EggSector.labelBn(s.sector)} — মোট: ${BanglaFormat.formatTaka(s.totalAmount)}$laborPart",
                    sizeSp = 10f,
                    colorInt = Color.parseColor("#18221D"),
                    bold = true,
                    spacingAfter = 1f,
                )
                drawTextBlock(
                    text = "$itemsText$notePart",
                    sizeSp = 9.2f,
                    colorInt = Color.parseColor("#4D5B53"),
                    spacingAfter = 5f,
                )
            }
        }
        y += 6f
        drawDivider()

        // Payment History
        val activePayments = payments.filter { !it.isCancelled }
        drawTextBlock("টাকা জমার তালিকা (${BanglaFormat.formatInteger(activePayments.size)}টি)", 13f, Color.parseColor("#0A6648"), bold = true, spacingAfter = 6f)
        if (activePayments.isEmpty()) {
            drawTextBlock("এই সময়ে কোনো টাকা জমা নেই।", 10f, Color.GRAY, spacingAfter = 8f)
        } else {
            activePayments.forEach { pay ->
                val notePart = if (pay.note.isNotBlank()) " • ${pay.note}" else ""
                val fwdPart = if (pay.autoForwardedToCompany) " [কোম্পানিতে যুক্ত]" else ""
                drawTwoColRow(
                    label = "${BanglaFormat.formatDateKey(pay.dateKey)} [${pay.txCode}] • ${PaymentMethod.labelBn(pay.method)}$fwdPart$notePart",
                    value = BanglaFormat.formatTaka(pay.amount),
                    valueColor = Color.parseColor("#0A6648"),
                    bold = false,
                )
            }
        }

        drawFooter()
        pdf.finishPage(page)
        FileOutputStream(outFile).use { pdf.writeTo(it) }
        pdf.close()
        return outFile
    }

    /** Generates UTF-8 BOM CSV for a single client statement that renders Bengali cleanly in Excel/Sheets. */
    fun generateClientStatementCsv(
        raw: RawLedgerData,
        summary: ClientSummary,
        sales: List<SaleWithItems>,
        payments: List<ClientPaymentEntity>,
        periodLabel: String,
    ): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.appendLine(csvRow(raw.businessName, "ক্লায়েন্ট হিসাব স্টেটমেন্ট", periodLabel))
        sb.appendLine(csvRow("ক্লায়েন্টের নাম", summary.client.name))
        sb.appendLine(csvRow("মোবাইল", summary.client.phone))
        sb.appendLine(csvRow("ঠিকানা", summary.client.address))
        sb.appendLine()
        sb.appendLine(csvRow("সারসংক্ষেপ", "টাকা (৳)"))
        sb.appendLine(csvRow("সাধারণ ডিম বিক্রি", fmtNum(summary.regularSalesTotal)))
        sb.appendLine(csvRow("হ্যাচিং ডিম বিক্রি", fmtNum(summary.hatchingSalesTotal)))
        sb.appendLine(csvRow("মোট লেবার বিল", fmtNum(summary.totalLaborBill)))
        sb.appendLine(csvRow("মোট বিক্রি (ডিম + লেবার)", fmtNum(summary.totalSales)))
        sb.appendLine(csvRow("মোট টাকা জমা", fmtNum(summary.totalPaid)))
        when {
            summary.hasDue -> sb.appendLine(csvRow("সর্বমোট বকেয়া (কম দিয়েছে)", fmtNum(summary.dueAmount)))
            summary.hasAdvance -> sb.appendLine(csvRow("সর্বমোট অগ্রিম জমা (বেশি দিয়েছে)", fmtNum(summary.advanceAmount)))
            else -> sb.appendLine(csvRow("সর্বমোট হিসাব", "0.00 (পরিশোধিত)"))
        }
        sb.appendLine()
        sb.appendLine(csvRow("বিক্রির তালিকা"))
        sb.appendLine(csvRow("তারিখ", "লেনদেন আইডি", "সেক্টর", "ডিমের বিবরণ", "লেবার বিল (৳)", "মোট বিল (৳)", "মন্তব্য"))
        sales.filter { !it.sale.isCancelled }.forEach { sItem ->
            val s = sItem.sale
            val detail = sItem.items.joinToString(" | ") {
                "${it.categoryNameSnapshot}: ${it.quantity}x${fmtNum(it.unitSellPrice)}"
            }
            sb.appendLine(
                csvRow(
                    s.dateKey,
                    s.txCode,
                    EggSector.labelBn(s.sector),
                    detail,
                    fmtNum(s.laborBill),
                    fmtNum(s.totalAmount),
                    s.note,
                )
            )
        }
        sb.appendLine()
        sb.appendLine(csvRow("টাকা জমার তালিকা"))
        sb.appendLine(csvRow("তারিখ", "লেনদেন আইডি", "মাধ্যম", "জমা টাকা (৳)", "মন্তব্য"))
        payments.filter { !it.isCancelled }.forEach { p ->
            sb.appendLine(
                csvRow(
                    p.dateKey,
                    p.txCode,
                    PaymentMethod.labelBn(p.method),
                    fmtNum(p.amount),
                    p.note,
                )
            )
        }
        return sb.toString()
    }

    fun writeClientStatementCsvFile(
        context: Context,
        raw: RawLedgerData,
        summary: ClientSummary,
        sales: List<SaleWithItems>,
        payments: List<ClientPaymentEntity>,
        periodLabel: String,
    ): File {
        val dir = getExportsDir(context)
        val safeName = sanitizeFileName(summary.client.name)
        val file = File(dir, "client_${safeName}_${BanglaFormat.todayKey()}.csv")
        file.writeText(generateClientStatementCsv(raw, summary, sales, payments, periodLabel), Charsets.UTF_8)
        return file
    }

    /** Generates a real multi-page Bengali PDF report using Android PdfDocument + StaticLayout. */
    fun generatePdfFile(
        context: Context,
        businessName: String,
        report: ReportSummary,
    ): File {
        val dir = getExportsDir(context)
        val fileName = "dim_hisab_report_${report.startDateKey}_to_${report.endDateKey}.pdf"
        val outFile = File(dir, fileName)

        val typeface: Typeface = ResourcesCompat.getFont(context, R.font.hind_siliguri)
            ?: Typeface.DEFAULT

        val pdf = PdfDocument()
        val pageWidth = 595 // A4 width pt
        val pageHeight = 842 // A4 height pt
        val margin = 32f
        val contentWidth = (pageWidth - margin * 2).toInt()

        var pageNumber = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas = page.canvas
        var y = margin

        fun newPage() {
            pdf.finishPage(page)
            pageNumber++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            canvas = page.canvas
            y = margin
        }

        fun drawTextBlock(text: String, sizeSp: Float, colorInt: Int, bold: Boolean = false, spacingAfter: Float = 8f) {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = if (bold) Typeface.create(typeface, Typeface.BOLD) else typeface
                textSize = sizeSp
                color = colorInt
            }
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2f, 1.0f)
                .build()
            if (y + layout.height > pageHeight - margin) {
                newPage()
            }
            canvas.save()
            canvas.translate(margin, y)
            layout.draw(canvas)
            canvas.restore()
            y += layout.height + spacingAfter
        }

        fun drawDivider(colorInt: Int = Color.parseColor("#D5CCBE")) {
            val linePaint = Paint().apply {
                color = colorInt
                strokeWidth = 1f
            }
            canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            y += 10f
        }

        // Header Banner
        val headerPaint = Paint().apply { color = Color.parseColor("#0A6648") }
        canvas.drawRoundRect(margin, y, pageWidth - margin, y + 66f, 10f, 10f, headerPaint)
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            textSize = 18f
            color = Color.WHITE
        }
        val titleLayout = StaticLayout.Builder.obtain(businessName, 0, businessName.length, titlePaint, contentWidth - 28)
            .build()
        canvas.save()
        canvas.translate(margin + 14f, y + 10f)
        titleLayout.draw(canvas)
        canvas.restore()

        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = 11f
            color = Color.parseColor("#D0F0E2")
        }
        val periodText = "${report.titleBn} • ${BanglaFormat.formatDateKey(report.startDateKey)} থেকে ${BanglaFormat.formatDateKey(report.endDateKey)}"
        val subLayout = StaticLayout.Builder.obtain(periodText, 0, periodText.length, subPaint, contentWidth - 28)
            .build()
        canvas.save()
        canvas.translate(margin + 14f, y + 40f)
        subLayout.draw(canvas)
        canvas.restore()
        y += 80f

        val totalSaleLabor = report.filteredSales.sumOf { it.sale.laborBill }
        val totalPurchaseLabor = report.filteredCompanyPurchases.sumOf { it.laborBill }

        // Key Summary Grid
        drawTextBlock("সারসংক্ষেপ", 14f, Color.parseColor("#0A6648"), bold = true, spacingAfter = 6f)
        val summaryLines = buildList {
            add("মোট কেনা ডিম: ${BanglaFormat.formatInteger(report.totalPurchasedEggs)} পিস (${BanglaFormat.formatTaka(report.totalPurchasedAmount)})")
            add("মোট বিক্রি হওয়া ডিম: ${BanglaFormat.formatInteger(report.totalSoldEggs)} পিস (${BanglaFormat.formatTaka(report.totalSalesAmount)})")
            if (totalSaleLabor > 0 || totalPurchaseLabor > 0) {
                add("লেবার বিল (বিক্রি): ${BanglaFormat.formatTaka(totalSaleLabor)}  |  লেবার বিল (ক্রয়): ${BanglaFormat.formatTaka(totalPurchaseLabor)}")
            }
            add("বর্তমান মোট স্টক: ${BanglaFormat.formatInteger(report.totalRemainingStockEggs)} পিস")
            add("মোট আদায় (ক্লায়েন্ট): ${BanglaFormat.formatTaka(report.totalCollectedFromClients)}")
            add("কোম্পানিকে পরিশোধ: ${BanglaFormat.formatTaka(report.totalPaidToCompany)}")
            add("সর্বমোট ক্লায়েন্ট বকেয়া: ${BanglaFormat.formatTaka(report.totalClientDueAllTime)}")
            add("সর্বমোট কোম্পানি বকেয়া: ${BanglaFormat.formatTaka(report.totalCompanyDueAllTime)}")
            add("বিক্রীত ডিমের ক্রয়মূল্য (WAC): ${BanglaFormat.formatTaka(report.totalCostOfSold)}")
            add("মোট লাভ (Gross Profit): ${BanglaFormat.formatTaka(report.totalGrossProfit)}")
            add("অন্যান্য খরচ: ${BanglaFormat.formatTaka(report.totalExpenses)}  |  ডিম নষ্টের ক্ষতি: ${BanglaFormat.formatTaka(report.totalDamageLoss)}")
            add("নিট লাভ (Net Profit): ${BanglaFormat.formatTaka(report.netProfit)}")
        }
        summaryLines.forEach { line ->
            val isNet = line.startsWith("নিট লাভ")
            drawTextBlock(
                text = line,
                sizeSp = if (isNet) 12.5f else 10.5f,
                colorInt = if (isNet) Color.parseColor("#0A6648") else Color.parseColor("#18221D"),
                bold = isNet,
                spacingAfter = 3f,
            )
        }
        y += 6f
        drawDivider()

        // Category breakdown
        drawTextBlock("ক্যাটাগরি অনুযায়ী হিসাব", 13.5f, Color.parseColor("#0A6648"), bold = true, spacingAfter = 6f)
        report.categoryRows.forEach { row ->
            val line = "${row.categoryName} (${EggSector.labelBn(row.sector)})  |  কেনা: ${BanglaFormat.formatInteger(row.purchasedQty)}  |  বিক্রি: ${BanglaFormat.formatInteger(row.soldQty)}  |  স্টক: ${BanglaFormat.formatInteger(row.remainingStockQty)}  |  বিক্রি মূল্য: ${BanglaFormat.formatTaka(row.salesRevenue)}  |  লাভ: ${BanglaFormat.formatTaka(row.grossProfit)}"
            drawTextBlock(line, 9.5f, Color.parseColor("#2A3630"), spacingAfter = 4f)
        }
        y += 6f
        drawDivider()

        // Sales ledger
        drawTextBlock("বিক্রির তালিকা (${BanglaFormat.formatInteger(report.filteredSales.size)} টি এন্ট্রি)", 13.5f, Color.parseColor("#0A6648"), bold = true, spacingAfter = 6f)
        if (report.filteredSales.isEmpty()) {
            drawTextBlock("এই সময়ে কোনো বিক্রি নেই।", 10f, Color.GRAY)
        } else {
            report.filteredSales.take(150).forEach { s ->
                val laborPart = if (s.sale.laborBill > 0.0) " | লেবার: ${BanglaFormat.formatTaka(s.sale.laborBill)}" else ""
                val line = "${BanglaFormat.formatDateKey(s.sale.dateKey)}  |  ${s.clientName} (${EggSector.labelBn(s.sale.sector)})  |  ${BanglaFormat.formatTaka(s.sale.totalAmount)}$laborPart  |  লাভ: ${BanglaFormat.formatTaka(s.calculatedProfit)}  [${s.sale.txCode}]"
                drawTextBlock(line, 9.2f, Color.parseColor("#18221D"), spacingAfter = 3f)
            }
        }

        pdf.finishPage(page)
        FileOutputStream(outFile).use { pdf.writeTo(it) }
        pdf.close()
        return outFile
    }

    /** Generates a UTF-8 BOM CSV file that opens cleanly in Microsoft Excel & Google Sheets with Bengali text. */
    fun generateExcelCsvContent(businessName: String, report: ReportSummary): String {
        val sb = StringBuilder()
        val totalSaleLabor = report.filteredSales.sumOf { it.sale.laborBill }
        sb.append('\uFEFF') // UTF-8 BOM for proper Bengali rendering in Excel
        sb.appendLine(csvRow(businessName, report.titleBn, "${report.startDateKey} to ${report.endDateKey}"))
        sb.appendLine()
        sb.appendLine(csvRow("সারসংক্ষেপ", "মান"))
        sb.appendLine(csvRow("মোট কেনা ডিম (পিস)", report.totalPurchasedEggs.toString()))
        sb.appendLine(csvRow("মোট ক্রয় মূল্য (৳)", fmtNum(report.totalPurchasedAmount)))
        sb.appendLine(csvRow("মোট বিক্রি ডিম (পিস)", report.totalSoldEggs.toString()))
        sb.appendLine(csvRow("মোট বিক্রি মূল্য (৳)", fmtNum(report.totalSalesAmount)))
        sb.appendLine(csvRow("লেবার বিল (বিক্রি, ৳)", fmtNum(totalSaleLabor)))
        sb.appendLine(csvRow("বর্তমান মোট স্টক (পিস)", report.totalRemainingStockEggs.toString()))
        sb.appendLine(csvRow("মোট আদায় (৳)", fmtNum(report.totalCollectedFromClients)))
        sb.appendLine(csvRow("কোম্পানিকে পরিশোধ (৳)", fmtNum(report.totalPaidToCompany)))
        sb.appendLine(csvRow("সর্বমোট ক্লায়েন্ট বকেয়া (৳)", fmtNum(report.totalClientDueAllTime)))
        sb.appendLine(csvRow("সর্বমোট কোম্পানি বকেয়া (৳)", fmtNum(report.totalCompanyDueAllTime)))
        sb.appendLine(csvRow("বিক্রীত ডিমের ক্রয়মূল্য (৳)", fmtNum(report.totalCostOfSold)))
        sb.appendLine(csvRow("মোট লাভ (৳)", fmtNum(report.totalGrossProfit)))
        sb.appendLine(csvRow("ডিম নষ্টের ক্ষতি (৳)", fmtNum(report.totalDamageLoss)))
        sb.appendLine(csvRow("অন্যান্য খরচ (৳)", fmtNum(report.totalExpenses)))
        sb.appendLine(csvRow("নিট লাভ (৳)", fmtNum(report.netProfit)))
        sb.appendLine()
        sb.appendLine(csvRow("ক্যাটাগরি", "সেক্টর", "কেনা", "বিক্রি", "সমন্বয়", "বর্তমান স্টক", "গড় ক্রয়মূল্য", "বিক্রি মূল্য", "ক্রয় খরচ", "মোট লাভ"))
        report.categoryRows.forEach { r ->
            sb.appendLine(
                csvRow(
                    r.categoryName,
                    EggSector.labelBn(r.sector),
                    r.purchasedQty.toString(),
                    r.soldQty.toString(),
                    r.adjustedQty.toString(),
                    r.remainingStockQty.toString(),
                    fmtNum(r.avgBuyCost),
                    fmtNum(r.salesRevenue),
                    fmtNum(r.costOfSold),
                    fmtNum(r.grossProfit),
                )
            )
        }
        sb.appendLine()
        sb.appendLine(csvRow("তারিখ", "লেনদেন আইডি", "ক্লায়েন্ট", "সেক্টর", "লেবার বিল (৳)", "মোট বিক্রি (৳)", "ক্রয় খরচ (৳)", "লাভ (৳)", "মন্তব্য"))
        report.filteredSales.forEach { s ->
            sb.appendLine(
                csvRow(
                    s.sale.dateKey,
                    s.sale.txCode,
                    s.clientName,
                    EggSector.labelBn(s.sale.sector),
                    fmtNum(s.sale.laborBill),
                    fmtNum(s.sale.totalAmount),
                    fmtNum(s.calculatedCost),
                    fmtNum(s.calculatedProfit),
                    s.sale.note,
                )
            )
        }
        return sb.toString()
    }

    fun writeCsvCacheFile(context: Context, report: ReportSummary, businessName: String): File {
        val dir = getExportsDir(context)
        val file = File(dir, "dim_hisab_report_${report.startDateKey}_to_${report.endDateKey}.csv")
        file.writeText(generateExcelCsvContent(businessName, report), Charsets.UTF_8)
        return file
    }

    /**
     * Saves a generated PDF/CSV directly into the device Downloads/DimHisab folder on Android 10+
     * with ZERO runtime permissions (MediaStore.Downloads).
     * Returns null on Android 7–9 so callers can launch ActivityResultContracts.CreateDocument().
     */
    fun saveToDownloadsIfSupported(
        context: Context,
        sourceFile: File,
        displayName: String,
        mimeType: String,
    ): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, displayName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/DimHisab")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("Downloads ফোল্ডারে ফাইল তৈরি করা যায়নি।")
        try {
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input -> input.copyTo(out) }
            } ?: throw IOException("ফাইল সেভ করা যায়নি।")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return "Downloads/DimHisab/$displayName"
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    fun copyFileToUri(context: Context, sourceFile: File, targetUri: Uri) {
        context.contentResolver.openOutputStream(targetUri)?.use { out ->
            FileInputStream(sourceFile).use { input -> input.copyTo(out) }
        } ?: throw IOException("ফাইল সেভ করা যায়নি।")
    }

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    private fun fmtNum(value: Double): String = String.format(Locale.US, "%.2f", value)

    private fun csvRow(vararg cells: String): String {
        return cells.joinToString(",") { cell ->
            val escaped = cell.replace("\"", "\"\"")
            "\"$escaped\""
        }
    }
}

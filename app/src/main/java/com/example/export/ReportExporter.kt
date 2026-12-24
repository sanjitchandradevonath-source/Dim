package com.example.export

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.local.EggSector
import com.example.data.model.ReportSummary
import com.example.util.BanglaFormat
import java.io.File
import java.io.FileOutputStream

object ReportExporter {

    private fun getExportsDir(context: Context): File {
        return File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }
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

        // Key Summary Grid
        drawTextBlock("সারসংক্ষেপ", 14f, Color.parseColor("#0A6648"), bold = true, spacingAfter = 6f)
        val summaryLines = listOf(
            "মোট কেনা ডিম: ${BanglaFormat.formatInteger(report.totalPurchasedEggs)} পিস (${BanglaFormat.formatTaka(report.totalPurchasedAmount)})",
            "মোট বিক্রি হওয়া ডিম: ${BanglaFormat.formatInteger(report.totalSoldEggs)} পিস (${BanglaFormat.formatTaka(report.totalSalesAmount)})",
            "বর্তমান মোট স্টক: ${BanglaFormat.formatInteger(report.totalRemainingStockEggs)} পিস",
            "মোট আদায় (ক্লায়েন্ট): ${BanglaFormat.formatTaka(report.totalCollectedFromClients)}",
            "কোম্পানিকে পরিশোধ: ${BanglaFormat.formatTaka(report.totalPaidToCompany)}",
            "সর্বমোট ক্লায়েন্ট বকেয়া: ${BanglaFormat.formatTaka(report.totalClientDueAllTime)}",
            "সর্বমোট কোম্পানি বকেয়া: ${BanglaFormat.formatTaka(report.totalCompanyDueAllTime)}",
            "বিক্রীত ডিমের ক্রয়মূল্য (WAC): ${BanglaFormat.formatTaka(report.totalCostOfSold)}",
            "মোট লাভ (Gross Profit): ${BanglaFormat.formatTaka(report.totalGrossProfit)}",
            "অন্যান্য খরচ: ${BanglaFormat.formatTaka(report.totalExpenses)}  |  ডিম নষ্টের ক্ষতি: ${BanglaFormat.formatTaka(report.totalDamageLoss)}",
            "নিট লাভ (Net Profit): ${BanglaFormat.formatTaka(report.netProfit)}",
        )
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
            report.filteredSales.take(120).forEach { s ->
                val line = "${BanglaFormat.formatDateKey(s.sale.dateKey)}  |  ${s.clientName} (${EggSector.labelBn(s.sale.sector)})  |  ${BanglaFormat.formatTaka(s.sale.totalAmount)}  |  লাভ: ${BanglaFormat.formatTaka(s.calculatedProfit)}  [${s.sale.txCode}]"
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
        sb.append('\uFEFF') // UTF-8 BOM for proper Bengali rendering in Excel
        sb.appendLine(csvRow(businessName, report.titleBn, "${report.startDateKey} to ${report.endDateKey}"))
        sb.appendLine()
        sb.appendLine(csvRow("সারসংক্ষেপ", "মান"))
        sb.appendLine(csvRow("মোট কেনা ডিম (পিস)", report.totalPurchasedEggs.toString()))
        sb.appendLine(csvRow("মোট ক্রয় মূল্য (৳)", report.totalPurchasedAmount.toString()))
        sb.appendLine(csvRow("মোট বিক্রি ডিম (পিস)", report.totalSoldEggs.toString()))
        sb.appendLine(csvRow("মোট বিক্রি মূল্য (৳)", report.totalSalesAmount.toString()))
        sb.appendLine(csvRow("বর্তমান মোট স্টক (পিস)", report.totalRemainingStockEggs.toString()))
        sb.appendLine(csvRow("মোট আদায় (৳)", report.totalCollectedFromClients.toString()))
        sb.appendLine(csvRow("কোম্পানিকে পরিশোধ (৳)", report.totalPaidToCompany.toString()))
        sb.appendLine(csvRow("সর্বমোট ক্লায়েন্ট বকেয়া (৳)", report.totalClientDueAllTime.toString()))
        sb.appendLine(csvRow("সর্বমোট কোম্পানি বকেয়া (৳)", report.totalCompanyDueAllTime.toString()))
        sb.appendLine(csvRow("বিক্রীত ডিমের ক্রয়মূল্য (৳)", report.totalCostOfSold.toString()))
        sb.appendLine(csvRow("মোট লাভ (৳)", report.totalGrossProfit.toString()))
        sb.appendLine(csvRow("ডিম নষ্টের ক্ষতি (৳)", report.totalDamageLoss.toString()))
        sb.appendLine(csvRow("অন্যান্য খরচ (৳)", report.totalExpenses.toString()))
        sb.appendLine(csvRow("নিট লাভ (৳)", report.netProfit.toString()))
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
                    String.format(java.util.Locale.US, "%.2f", r.avgBuyCost),
                    String.format(java.util.Locale.US, "%.2f", r.salesRevenue),
                    String.format(java.util.Locale.US, "%.2f", r.costOfSold),
                    String.format(java.util.Locale.US, "%.2f", r.grossProfit),
                )
            )
        }
        sb.appendLine()
        sb.appendLine(csvRow("তারিখ", "লেনদেন আইডি", "ক্লায়েন্ট", "সেক্টর", "মোট বিক্রি (৳)", "ক্রয় খরচ (৳)", "লাভ (৳)", "মন্তব্য"))
        report.filteredSales.forEach { s ->
            sb.appendLine(
                csvRow(
                    s.sale.dateKey,
                    s.sale.txCode,
                    s.clientName,
                    EggSector.labelBn(s.sale.sector),
                    String.format(java.util.Locale.US, "%.2f", s.sale.totalAmount),
                    String.format(java.util.Locale.US, "%.2f", s.calculatedCost),
                    String.format(java.util.Locale.US, "%.2f", s.calculatedProfit),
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

    private fun csvRow(vararg cells: String): String {
        return cells.joinToString(",") { cell ->
            val escaped = cell.replace("\"", "\"\"")
            "\"$escaped\""
        }
    }
}

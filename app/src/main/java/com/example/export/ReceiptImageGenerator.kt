package com.example.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.local.ClientPaymentEntity
import com.example.data.local.CompanyPaymentEntity
import com.example.data.local.CompanyPurchaseEntity
import com.example.data.local.EggSector
import com.example.data.local.PaymentMethod
import com.example.data.model.ClientSummary
import com.example.data.model.RawLedgerData
import com.example.data.model.SaleWithItems
import com.example.util.BanglaFormat
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException

enum class ReceiptTone {
    PROFIT,
    DUE,
    WARNING,
    NEUTRAL,
}

data class ReceiptLineItem(
    val title: String,
    val detail: String,
    val amount: String,
)

data class ReceiptSummaryRow(
    val label: String,
    val value: String,
    val bold: Boolean = false,
    val tone: ReceiptTone = ReceiptTone.NEUTRAL,
)

/** Unified model used by both the in-app ReceiptSlipDialog preview and the PNG image renderer. */
data class ReceiptSlipData(
    val fileBaseName: String,
    val businessName: String,
    val businessPhone: String,
    val businessAddress: String,
    val slipTitleBn: String,
    val statusBadgeBn: String,
    val statusTone: ReceiptTone,
    val partyLabelBn: String,
    val partyName: String,
    val partyMeta: String = "",
    val txCode: String,
    val dateLabel: String,
    val methodLabel: String = "",
    val lineItems: List<ReceiptLineItem> = emptyList(),
    val summaryRows: List<ReceiptSummaryRow> = emptyList(),
    val note: String = "",
    val footerMessage: String = "ধন্যবাদ, আবার আসবেন!",
)

object ReceiptImageGenerator {

    private fun getReceiptsDir(context: Context): File {
        return File(context.cacheDir, "exports").apply { if (!exists()) mkdirs() }
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw.trim()
            .replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
            .trim('_')
        return cleaned.ifBlank { "slip" }.take(40)
    }

    fun fromSale(
        raw: RawLedgerData,
        saleWithItems: SaleWithItems,
        clientSummary: ClientSummary? = null,
    ): ReceiptSlipData {
        val s = saleWithItems.sale
        val eggTotal = (s.totalAmount - s.laborBill).coerceAtLeast(0.0)
        val totalQty = saleWithItems.items.sumOf { it.quantity }
        val statusTone = when {
            saleWithItems.paidAtSale <= 0.5 -> ReceiptTone.DUE
            saleWithItems.dueAtSale > 0.5 -> ReceiptTone.WARNING
            else -> ReceiptTone.PROFIT
        }
        val methodText = saleWithItems.paymentMethodAtSale?.let { PaymentMethod.labelBn(it) }
            ?: if (saleWithItems.paidAtSale <= 0.5) "বাকি (ক্রেডিট)" else "নগদ"

        val clientMeta = clientSummary?.client?.let { c ->
            listOfNotNull(
                c.phone.takeIf { it.isNotBlank() }?.let { "মোবাইল: $it" },
                c.address.takeIf { it.isNotBlank() },
            ).joinToString(" • ")
        }.orEmpty()

        val summary = buildList {
            add(ReceiptSummaryRow("মোট ডিমের পরিমাণ", "${BanglaFormat.formatInteger(totalQty)} পিস"))
            add(ReceiptSummaryRow("ডিমের মোট মূল্য", BanglaFormat.formatTaka(eggTotal)))
            if (s.laborBill > 0.0) {
                add(ReceiptSummaryRow("লেবার বিল", BanglaFormat.formatTaka(s.laborBill), tone = ReceiptTone.WARNING))
            }
            add(ReceiptSummaryRow("সর্বমোট বিল", BanglaFormat.formatTaka(s.totalAmount), bold = true))
            if (saleWithItems.paidAtSale > 0.0) {
                add(ReceiptSummaryRow("নগদ জমা ($methodText)", BanglaFormat.formatTaka(saleWithItems.paidAtSale), tone = ReceiptTone.PROFIT))
            } else {
                add(ReceiptSummaryRow("নগদ জমা", "৳০", tone = ReceiptTone.DUE))
            }
            when {
                saleWithItems.dueAtSale > 0.5 -> add(
                    ReceiptSummaryRow("এই বিলে বাকি", BanglaFormat.formatTaka(saleWithItems.dueAtSale), bold = true, tone = ReceiptTone.DUE)
                )
                saleWithItems.advanceAtSale > 0.5 -> add(
                    ReceiptSummaryRow("অগ্রিম জমা", BanglaFormat.formatTaka(saleWithItems.advanceAtSale), bold = true, tone = ReceiptTone.PROFIT)
                )
                else -> add(
                    ReceiptSummaryRow("এই বিল", "সম্পূর্ণ পরিশোধিত", bold = true, tone = ReceiptTone.PROFIT)
                )
            }
            if (clientSummary != null) {
                when {
                    clientSummary.hasDue -> add(
                        ReceiptSummaryRow("ক্লায়েন্টের মোট বকেয়া", BanglaFormat.formatTaka(clientSummary.dueAmount), bold = true, tone = ReceiptTone.DUE)
                    )
                    clientSummary.hasAdvance -> add(
                        ReceiptSummaryRow("ক্লায়েন্টের মোট অগ্রিম", BanglaFormat.formatTaka(clientSummary.advanceAmount), bold = true, tone = ReceiptTone.PROFIT)
                    )
                    else -> add(
                        ReceiptSummaryRow("ক্লায়েন্টের মোট হিসাব", "পরিশোধিত (৳০)", bold = true, tone = ReceiptTone.PROFIT)
                    )
                }
            }
        }

        return ReceiptSlipData(
            fileBaseName = "sale_${sanitizeFileName(s.txCode)}",
            businessName = raw.businessName,
            businessPhone = raw.businessPhone,
            businessAddress = raw.businessAddress,
            slipTitleBn = "বিক্রির রসিদ (${EggSector.labelBn(s.sector)})",
            statusBadgeBn = if (s.isCancelled) "বাতিলকৃত" else saleWithItems.paymentStatusBn,
            statusTone = if (s.isCancelled) ReceiptTone.DUE else statusTone,
            partyLabelBn = "ক্লায়েন্ট",
            partyName = saleWithItems.clientName,
            partyMeta = clientMeta,
            txCode = s.txCode,
            dateLabel = BanglaFormat.formatDateKey(s.dateKey),
            methodLabel = methodText,
            lineItems = saleWithItems.items.map { item ->
                ReceiptLineItem(
                    title = item.categoryNameSnapshot,
                    detail = "${BanglaFormat.formatInteger(item.quantity)} পিস × ${BanglaFormat.formatUnitPrice(item.unitSellPrice)}",
                    amount = BanglaFormat.formatTaka(item.lineTotal),
                )
            },
            summaryRows = summary,
            note = s.note,
        )
    }

    fun fromClientPayment(
        raw: RawLedgerData,
        payment: ClientPaymentEntity,
        clientName: String,
        clientSummary: ClientSummary? = null,
    ): ReceiptSlipData {
        val clientMeta = clientSummary?.client?.let { c ->
            listOfNotNull(
                c.phone.takeIf { it.isNotBlank() }?.let { "মোবাইল: $it" },
                c.address.takeIf { it.isNotBlank() },
            ).joinToString(" • ")
        }.orEmpty()

        val summary = buildList {
            add(ReceiptSummaryRow("জমার পরিমাণ", BanglaFormat.formatTaka(payment.amount), bold = true, tone = ReceiptTone.PROFIT))
            add(ReceiptSummaryRow("পেমেন্টের মাধ্যম", PaymentMethod.labelBn(payment.method)))
            if (payment.autoForwardedToCompany) {
                add(ReceiptSummaryRow("হিসাব সমন্বয়", "সরাসরি কোম্পানিতে যুক্ত", tone = ReceiptTone.NEUTRAL))
            }
            if (clientSummary != null) {
                when {
                    clientSummary.hasDue -> add(
                        ReceiptSummaryRow("জমার পর মোট বকেয়া", BanglaFormat.formatTaka(clientSummary.dueAmount), bold = true, tone = ReceiptTone.DUE)
                    )
                    clientSummary.hasAdvance -> add(
                        ReceiptSummaryRow("জমার পর অগ্রিম জমা", BanglaFormat.formatTaka(clientSummary.advanceAmount), bold = true, tone = ReceiptTone.PROFIT)
                    )
                    else -> add(
                        ReceiptSummaryRow("মোট হিসাব", "সম্পূর্ণ পরিশোধিত (৳০)", bold = true, tone = ReceiptTone.PROFIT)
                    )
                }
            }
        }

        return ReceiptSlipData(
            fileBaseName = "payment_${sanitizeFileName(payment.txCode)}",
            businessName = raw.businessName,
            businessPhone = raw.businessPhone,
            businessAddress = raw.businessAddress,
            slipTitleBn = "টাকা জমার রসিদ",
            statusBadgeBn = if (payment.isCancelled) "বাতিলকৃত" else "টাকা গৃহীত",
            statusTone = if (payment.isCancelled) ReceiptTone.DUE else ReceiptTone.PROFIT,
            partyLabelBn = "ক্লায়েন্ট",
            partyName = clientName,
            partyMeta = clientMeta,
            txCode = payment.txCode,
            dateLabel = BanglaFormat.formatDateKey(payment.dateKey),
            methodLabel = PaymentMethod.labelBn(payment.method),
            summaryRows = summary,
            note = payment.note,
            footerMessage = "টাকা বুঝে পাওয়া গেলো। ধন্যবাদ!",
        )
    }

    fun fromCompanyPurchase(
        raw: RawLedgerData,
        purchase: CompanyPurchaseEntity,
        companyTotalDue: Double? = null,
    ): ReceiptSlipData {
        val eggTotal = (purchase.totalAmount - purchase.laborBill).coerceAtLeast(0.0)
        val rowDue = (purchase.totalAmount - purchase.paidAmount).coerceAtLeast(0.0)
        val statusBn = when {
            purchase.isCancelled -> "বাতিলকৃত"
            purchase.paidAmount <= 0.5 -> "বাকি ক্রয়"
            rowDue > 0.5 -> "নগদ + বাকি"
            else -> "নগদ পরিশোধ"
        }
        val statusTone = when {
            purchase.isCancelled || purchase.paidAmount <= 0.5 -> ReceiptTone.DUE
            rowDue > 0.5 -> ReceiptTone.WARNING
            else -> ReceiptTone.PROFIT
        }
        val summary = buildList {
            add(ReceiptSummaryRow("ডিমের মূল্য", BanglaFormat.formatTaka(eggTotal)))
            if (purchase.laborBill > 0.0) {
                add(ReceiptSummaryRow("লেবার বিল", BanglaFormat.formatTaka(purchase.laborBill), tone = ReceiptTone.WARNING))
            }
            add(ReceiptSummaryRow("মোট ক্রয় বিল", BanglaFormat.formatTaka(purchase.totalAmount), bold = true))
            add(ReceiptSummaryRow("তাৎক্ষণিক পরিশোধ", BanglaFormat.formatTaka(purchase.paidAmount), tone = ReceiptTone.PROFIT))
            add(
                ReceiptSummaryRow(
                    "এই চালানে বাকি",
                    BanglaFormat.formatTaka(rowDue),
                    bold = true,
                    tone = if (rowDue > 0.5) ReceiptTone.DUE else ReceiptTone.PROFIT,
                )
            )
            if (companyTotalDue != null) {
                add(
                    ReceiptSummaryRow(
                        "কোম্পানির মোট পাওনা",
                        BanglaFormat.formatTaka(companyTotalDue.coerceAtLeast(0.0)),
                        bold = true,
                        tone = if (companyTotalDue > 0.5) ReceiptTone.DUE else ReceiptTone.PROFIT,
                    )
                )
            }
        }
        return ReceiptSlipData(
            fileBaseName = "purchase_${sanitizeFileName(purchase.txCode)}",
            businessName = raw.businessName,
            businessPhone = raw.businessPhone,
            businessAddress = raw.businessAddress,
            slipTitleBn = "কোম্পানি ক্রয় স্লিপ (${EggSector.labelBn(purchase.sector)})",
            statusBadgeBn = statusBn,
            statusTone = statusTone,
            partyLabelBn = "কোম্পানি",
            partyName = purchase.companyName,
            txCode = purchase.txCode,
            dateLabel = BanglaFormat.formatDateKey(purchase.dateKey),
            lineItems = listOf(
                ReceiptLineItem(
                    title = purchase.categoryNameSnapshot,
                    detail = "${BanglaFormat.formatInteger(purchase.quantity)} পিস × ${BanglaFormat.formatUnitPrice(purchase.unitBuyPrice)}",
                    amount = BanglaFormat.formatTaka(eggTotal),
                )
            ),
            summaryRows = summary,
            note = purchase.note,
            footerMessage = "ক্রয় হিসাব সংরক্ষিত।",
        )
    }

    fun fromBulkCompanyPurchases(
        raw: RawLedgerData,
        purchases: List<CompanyPurchaseEntity>,
        companyTotalDue: Double,
    ): ReceiptSlipData {
        val first = purchases.first()
        val totalEggs = purchases.sumOf { it.quantity }
        val totalLabor = purchases.sumOf { it.laborBill }
        val grandTotal = purchases.sumOf { it.totalAmount }
        val eggTotal = (grandTotal - totalLabor).coerceAtLeast(0.0)
        val totalPaid = purchases.sumOf { it.paidAmount }
        val rowDue = (grandTotal - totalPaid).coerceAtLeast(0.0)
        val statusBn = when {
            totalPaid <= 0.5 -> "বাকি ক্রয়"
            rowDue > 0.5 -> "নগদ + বাকি"
            else -> "নগদ পরিশোধ"
        }
        val statusTone = when {
            totalPaid <= 0.5 -> ReceiptTone.DUE
            rowDue > 0.5 -> ReceiptTone.WARNING
            else -> ReceiptTone.PROFIT
        }
        return ReceiptSlipData(
            fileBaseName = "purchase_bulk_${sanitizeFileName(first.dateKey)}_${System.currentTimeMillis() % 10000}",
            businessName = raw.businessName,
            businessPhone = raw.businessPhone,
            businessAddress = raw.businessAddress,
            slipTitleBn = "কোম্পানি ক্রয় স্লিপ (${BanglaFormat.formatInteger(purchases.size)} ক্যাটাগরি)",
            statusBadgeBn = statusBn,
            statusTone = statusTone,
            partyLabelBn = "কোম্পানি",
            partyName = first.companyName,
            txCode = first.txCode,
            dateLabel = BanglaFormat.formatDateKey(first.dateKey),
            lineItems = purchases.map { p ->
                val lineEgg = (p.totalAmount - p.laborBill).coerceAtLeast(0.0)
                ReceiptLineItem(
                    title = "${p.categoryNameSnapshot} (${EggSector.labelBn(p.sector)})",
                    detail = "${BanglaFormat.formatInteger(p.quantity)} পিস × ${BanglaFormat.formatUnitPrice(p.unitBuyPrice)}",
                    amount = BanglaFormat.formatTaka(lineEgg),
                )
            },
            summaryRows = buildList {
                add(ReceiptSummaryRow("মোট ডিম", "${BanglaFormat.formatInteger(totalEggs)} পিস"))
                add(ReceiptSummaryRow("ডিমের মোট মূল্য", BanglaFormat.formatTaka(eggTotal)))
                if (totalLabor > 0.0) {
                    add(ReceiptSummaryRow("লেবার বিল", BanglaFormat.formatTaka(totalLabor), tone = ReceiptTone.WARNING))
                }
                add(ReceiptSummaryRow("সর্বমোট বিল", BanglaFormat.formatTaka(grandTotal), bold = true))
                add(ReceiptSummaryRow("এখন পরিশোধ", BanglaFormat.formatTaka(totalPaid), tone = ReceiptTone.PROFIT))
                add(ReceiptSummaryRow("এই চালানে বাকি", BanglaFormat.formatTaka(rowDue), bold = true, tone = if (rowDue > 0.5) ReceiptTone.DUE else ReceiptTone.PROFIT))
                add(ReceiptSummaryRow("কোম্পানির মোট পাওনা", BanglaFormat.formatTaka(companyTotalDue.coerceAtLeast(0.0)), bold = true, tone = if (companyTotalDue > 0.5) ReceiptTone.DUE else ReceiptTone.PROFIT))
            },
            note = first.note,
            footerMessage = "কোম্পানি ক্রয় হিসাব সংরক্ষিত।",
        )
    }

    fun fromCompanyPayment(
        raw: RawLedgerData,
        payment: CompanyPaymentEntity,
        companyTotalDue: Double? = null,
    ): ReceiptSlipData {
        return ReceiptSlipData(
            fileBaseName = "company_pay_${sanitizeFileName(payment.txCode)}",
            businessName = raw.businessName,
            businessPhone = raw.businessPhone,
            businessAddress = raw.businessAddress,
            slipTitleBn = "কোম্পানি পরিশোধ স্লিপ",
            statusBadgeBn = if (payment.isCancelled) "বাতিলকৃত" else "পরিশোধ সম্পন্ন",
            statusTone = if (payment.isCancelled) ReceiptTone.DUE else ReceiptTone.PROFIT,
            partyLabelBn = "কোম্পানি",
            partyName = raw.companyName,
            txCode = payment.txCode,
            dateLabel = BanglaFormat.formatDateKey(payment.dateKey),
            methodLabel = PaymentMethod.labelBn(payment.method),
            summaryRows = buildList {
                add(ReceiptSummaryRow("পরিশোধের পরিমাণ", BanglaFormat.formatTaka(payment.amount), bold = true, tone = ReceiptTone.PROFIT))
                add(ReceiptSummaryRow("মাধ্যম", PaymentMethod.labelBn(payment.method)))
                if (!payment.linkedClientPaymentId.isNullOrBlank()) {
                    add(ReceiptSummaryRow("উৎস", "ক্লায়েন্ট পেমেন্ট থেকে সরাসরি যুক্ত"))
                }
                if (companyTotalDue != null) {
                    add(
                        ReceiptSummaryRow(
                            "কোম্পানির বর্তমান বাকি",
                            BanglaFormat.formatTaka(companyTotalDue.coerceAtLeast(0.0)),
                            bold = true,
                            tone = if (companyTotalDue > 0.5) ReceiptTone.DUE else ReceiptTone.PROFIT,
                        )
                    )
                }
            },
            note = payment.note,
            footerMessage = "কোম্পানি পরিশোধের প্রমাণপত্র।",
        )
    }

    /**
     * Renders a crisp 1080px-wide PNG receipt image using Hind Siliguri + StaticLayout
     * so every Bengali conjunct renders perfectly on all Android devices.
     */
    fun generatePngFile(context: Context, slip: ReceiptSlipData): File {
        val typeface = ResourcesCompat.getFont(context, R.font.hind_siliguri) ?: Typeface.DEFAULT
        val boldTypeface = Typeface.create(typeface, Typeface.BOLD)

        val width = 1080
        val outerPad = 42f
        val cardPad = 44f
        val innerX = outerPad + cardPad
        val contentWidth = (width - innerX * 2).toInt()

        fun textPaint(sizePx: Float, colorInt: Int, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = if (bold) boldTypeface else typeface
            textSize = sizePx
            color = colorInt
        }

        fun layoutOf(text: String, paint: TextPaint, w: Int = contentWidth, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL): StaticLayout {
            val safeText = text.ifEmpty { " " }
            return StaticLayout.Builder.obtain(safeText, 0, safeText.length, paint, w.coerceAtLeast(10))
                .setAlignment(align)
                .setLineSpacing(4f, 1.0f)
                .build()
        }

        val toneBg: Int
        val toneFg: Int
        when (slip.statusTone) {
            ReceiptTone.PROFIT -> {
                toneBg = Color.parseColor("#DDF4E8")
                toneFg = Color.parseColor("#0A6648")
            }
            ReceiptTone.DUE -> {
                toneBg = Color.parseColor("#FBE2E0")
                toneFg = Color.parseColor("#B3261E")
            }
            ReceiptTone.WARNING -> {
                toneBg = Color.parseColor("#FCEFD7")
                toneFg = Color.parseColor("#9A5B0B")
            }
            ReceiptTone.NEUTRAL -> {
                toneBg = Color.parseColor("#EFECE6")
                toneFg = Color.parseColor("#3E4A44")
            }
        }

        fun toneColor(tone: ReceiptTone): Int = when (tone) {
            ReceiptTone.PROFIT -> Color.parseColor("#0A6648")
            ReceiptTone.DUE -> Color.parseColor("#B3261E")
            ReceiptTone.WARNING -> Color.parseColor("#9A5B0B")
            ReceiptTone.NEUTRAL -> Color.parseColor("#18221D")
        }

        // First pass: measure total height cleanly by running draw commands onto a null-safe recorder
        fun renderOn(canvas: Canvas?): Int {
            var y = outerPad

            // Header height
            val bizLayout = layoutOf(slip.businessName, textPaint(44f, Color.WHITE, bold = true), contentWidth - 40, Layout.Alignment.ALIGN_CENTER)
            val bizMeta = listOfNotNull(
                slip.businessPhone.takeIf { it.isNotBlank() }?.let { "মোবাইল: $it" },
                slip.businessAddress.takeIf { it.isNotBlank() },
            ).joinToString(" • ")
            val bizMetaLayout = if (bizMeta.isNotBlank()) {
                layoutOf(bizMeta, textPaint(24f, Color.parseColor("#D0F0E2")), contentWidth - 40, Layout.Alignment.ALIGN_CENTER)
            } else null
            val slipTitleLayout = layoutOf(slip.slipTitleBn, textPaint(30f, Color.parseColor("#FEECC9"), bold = true), contentWidth - 40, Layout.Alignment.ALIGN_CENTER)

            val headerHeight = 40f + bizLayout.height + (bizMetaLayout?.let { it.height + 8f } ?: 0f) + 14f + slipTitleLayout.height + 34f
            if (canvas != null) {
                val hdrPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0A6648") }
                canvas.drawRoundRect(RectF(outerPad, y, width - outerPad, y + headerHeight), 26f, 26f, hdrPaint)
                // Flat bottom overlap so card flows seamlessly into white body
                canvas.drawRect(outerPad, y + headerHeight - 26f, width - outerPad, y + headerHeight, hdrPaint)

                var hy = y + 36f
                canvas.save(); canvas.translate(innerX + 20f, hy); bizLayout.draw(canvas); canvas.restore()
                hy += bizLayout.height + 8f
                if (bizMetaLayout != null) {
                    canvas.save(); canvas.translate(innerX + 20f, hy); bizMetaLayout.draw(canvas); canvas.restore()
                    hy += bizMetaLayout.height + 14f
                } else {
                    hy += 6f
                }
                canvas.save(); canvas.translate(innerX + 20f, hy); slipTitleLayout.draw(canvas); canvas.restore()
            }
            y += headerHeight + 28f

            // Status Badge centered
            val badgePaint = textPaint(27f, toneFg, bold = true)
            val badgeTextW = badgePaint.measureText(slip.statusBadgeBn)
            val badgeW = (badgeTextW + 64f).coerceAtMost(contentWidth.toFloat())
            val badgeH = 56f
            if (canvas != null) {
                val bx = (width - badgeW) / 2f
                canvas.drawRoundRect(
                    RectF(bx, y, bx + badgeW, y + badgeH),
                    28f,
                    28f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { color = toneBg },
                )
                val baseline = y + (badgeH / 2f) - ((badgePaint.descent() + badgePaint.ascent()) / 2f)
                canvas.drawText(slip.statusBadgeBn, (width - badgeTextW) / 2f, baseline, badgePaint)
            }
            y += badgeH + 28f

            // Meta Box (txCode, date, party, method)
            val partyTitle = layoutOf("${slip.partyLabelBn}: ${slip.partyName}", textPaint(30f, Color.parseColor("#18221D"), bold = true), contentWidth - 40)
            val partyMetaLayout = if (slip.partyMeta.isNotBlank()) {
                layoutOf(slip.partyMeta, textPaint(23f, Color.parseColor("#54615A")), contentWidth - 40)
            } else null
            val metaLine = buildString {
                append("তারিখ: ${slip.dateLabel}   •   আইডি: ${slip.txCode}")
                if (slip.methodLabel.isNotBlank()) append("\nমাধ্যম: ${slip.methodLabel}")
            }
            val metaLayout = layoutOf(metaLine, textPaint(23f, Color.parseColor("#3E4A44")), contentWidth - 40)
            val metaBoxH = 26f + partyTitle.height + (partyMetaLayout?.let { it.height + 6f } ?: 0f) + 12f + metaLayout.height + 26f
            if (canvas != null) {
                canvas.drawRoundRect(
                    RectF(innerX, y, width - innerX, y + metaBoxH),
                    18f,
                    18f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F5F1E9") },
                )
                var my = y + 24f
                canvas.save(); canvas.translate(innerX + 20f, my); partyTitle.draw(canvas); canvas.restore()
                my += partyTitle.height + 6f
                if (partyMetaLayout != null) {
                    canvas.save(); canvas.translate(innerX + 20f, my); partyMetaLayout.draw(canvas); canvas.restore()
                    my += partyMetaLayout.height + 10f
                } else {
                    my += 4f
                }
                canvas.save(); canvas.translate(innerX + 20f, my); metaLayout.draw(canvas); canvas.restore()
            }
            y += metaBoxH + 26f

            fun drawDashedDivider() {
                if (canvas != null) {
                    val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.parseColor("#CEC4B4")
                        strokeWidth = 2.5f
                        pathEffect = DashPathEffect(floatArrayOf(12f, 8f), 0f)
                    }
                    canvas.drawLine(innerX, y, width - innerX, y, dashPaint)
                }
                y += 24f
            }

            // Line Items Table
            if (slip.lineItems.isNotEmpty()) {
                val leftW = (contentWidth * 0.68f).toInt()
                val rightW = contentWidth - leftW
                val colHeaderL = layoutOf("বিবরণ", textPaint(24f, Color.parseColor("#0A6648"), bold = true), leftW)
                val colHeaderR = layoutOf("মোট (৳)", textPaint(24f, Color.parseColor("#0A6648"), bold = true), rightW, Layout.Alignment.ALIGN_OPPOSITE)
                if (canvas != null) {
                    canvas.save(); canvas.translate(innerX, y); colHeaderL.draw(canvas); canvas.restore()
                    canvas.save(); canvas.translate(innerX + leftW, y); colHeaderR.draw(canvas); canvas.restore()
                }
                y += maxOf(colHeaderL.height, colHeaderR.height) + 12f
                drawDashedDivider()

                slip.lineItems.forEach { item ->
                    val titleL = layoutOf(item.title, textPaint(27f, Color.parseColor("#18221D"), bold = true), leftW)
                    val detailL = layoutOf(item.detail, textPaint(23f, Color.parseColor("#54615A")), leftW)
                    val amtL = layoutOf(item.amount, textPaint(27f, Color.parseColor("#18221D"), bold = true), rightW, Layout.Alignment.ALIGN_OPPOSITE)
                    val rowH = maxOf(titleL.height + detailL.height + 4f, amtL.height.toFloat())
                    if (canvas != null) {
                        canvas.save(); canvas.translate(innerX, y); titleL.draw(canvas); canvas.restore()
                        canvas.save(); canvas.translate(innerX, y + titleL.height + 4f); detailL.draw(canvas); canvas.restore()
                        canvas.save(); canvas.translate(innerX + leftW, y + 6f); amtL.draw(canvas); canvas.restore()
                    }
                    y += rowH + 18f
                }
                drawDashedDivider()
            }

            // Summary Rows
            val sumLeftW = (contentWidth * 0.60f).toInt()
            val sumRightW = contentWidth - sumLeftW
            slip.summaryRows.forEach { row ->
                val lPaint = textPaint(
                    sizePx = if (row.bold) 29f else 25f,
                    colorInt = if (row.bold) Color.parseColor("#18221D") else Color.parseColor("#47544D"),
                    bold = row.bold,
                )
                val vPaint = textPaint(
                    sizePx = if (row.bold) 31f else 26f,
                    colorInt = toneColor(row.tone),
                    bold = true,
                )
                val lLayout = layoutOf(row.label, lPaint, sumLeftW)
                val vLayout = layoutOf(row.value, vPaint, sumRightW, Layout.Alignment.ALIGN_OPPOSITE)
                val rowH = maxOf(lLayout.height, vLayout.height)
                if (canvas != null) {
                    canvas.save(); canvas.translate(innerX, y); lLayout.draw(canvas); canvas.restore()
                    canvas.save(); canvas.translate(innerX + sumLeftW, y); vLayout.draw(canvas); canvas.restore()
                }
                y += rowH + if (row.bold) 16f else 12f
            }

            if (slip.note.isNotBlank()) {
                y += 8f
                drawDashedDivider()
                val noteLayout = layoutOf("মন্তব্য: ${slip.note}", textPaint(23f, Color.parseColor("#4D5B53")), contentWidth)
                if (canvas != null) {
                    canvas.save(); canvas.translate(innerX, y); noteLayout.draw(canvas); canvas.restore()
                }
                y += noteLayout.height + 16f
            }

            // Footer
            y += 12f
            drawDashedDivider()
            val footerMain = layoutOf(slip.footerMessage, textPaint(25f, Color.parseColor("#0A6648"), bold = true), contentWidth, Layout.Alignment.ALIGN_CENTER)
            val footerTime = layoutOf("তৈরি: ${BanglaFormat.formatDateTime(System.currentTimeMillis())}", textPaint(20f, Color.parseColor("#6E7873")), contentWidth, Layout.Alignment.ALIGN_CENTER)
            if (canvas != null) {
                canvas.save(); canvas.translate(innerX, y); footerMain.draw(canvas); canvas.restore()
                canvas.save(); canvas.translate(innerX, y + footerMain.height + 6f); footerTime.draw(canvas); canvas.restore()
            }
            y += footerMain.height + footerTime.height + 54f
            return (y + outerPad).toInt()
        }

        val totalHeight = renderOn(null).coerceAtLeast(600)
        val bitmap = Bitmap.createBitmap(width, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // Subtle warm paper background + crisp white receipt card with border
        canvas.drawColor(Color.parseColor("#ECE6DB"))
        val cardRect = RectF(outerPad, outerPad, width - outerPad, totalHeight - outerPad)
        canvas.drawRoundRect(cardRect, 26f, 26f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        canvas.drawRoundRect(
            cardRect,
            26f,
            26f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#D6CCBC")
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
            },
        )
        renderOn(canvas)

        val outFile = File(getReceiptsDir(context), "${slip.fileBaseName}.png")
        FileOutputStream(outFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
        return outFile
    }

    /**
     * Saves the PNG receipt directly into the phone's Gallery (Pictures/DimHisab) on Android 10+
     * with ZERO runtime permissions so users can view/send it right away from Gallery/WhatsApp.
     * Returns null on Android 7–9 so callers can launch ActivityResultContracts.CreateDocument("image/png").
     */
    fun saveImageToGalleryIfSupported(
        context: Context,
        sourcePng: File,
        displayName: String = sourcePng.name,
    ): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/DimHisab")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IOException("গ্যালারিতে রসিদ ইমেজ তৈরি করা যায়নি।")
        try {
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourcePng).use { input -> input.copyTo(out) }
            } ?: throw IOException("রসিদ ইমেজ সেভ করা যায়নি।")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return "গ্যালারি → Pictures/DimHisab/$displayName"
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }
}

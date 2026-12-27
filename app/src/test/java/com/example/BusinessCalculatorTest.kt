package com.example

import com.example.data.engine.BusinessCalculator
import com.example.data.local.ClientEntity
import com.example.data.local.ClientPaymentEntity
import com.example.data.local.CompanyPaymentEntity
import com.example.data.local.CompanyPurchaseEntity
import com.example.data.local.DefaultCategories
import com.example.data.local.EggSector
import com.example.data.local.ExpenseEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.SaleEntity
import com.example.data.local.SaleItemEntity
import com.example.data.local.StockAdjustmentEntity
import com.example.data.model.RawLedgerData
import com.example.util.BanglaFormat
import org.junit.Assert.assertEquals
import org.junit.Test

class BusinessCalculatorTest {

    @Test
    fun bangladeshiTakaFormatting_usesLakhCroreGroupingAndBanglaDigits() {
        assertEquals("৳১,২৫,০০০", BanglaFormat.formatTaka(125000.0))
        assertEquals("৳৮,০০০", BanglaFormat.formatTaka(8000.0))
        assertEquals("৳৯৫০", BanglaFormat.formatTaka(950.0))
        assertEquals("৳১২,৩৪,৫৬৭", BanglaFormat.formatTaka(1234567.0))
        assertEquals("২৪-১২-২০২৬", BanglaFormat.formatDateKey("2026-12-24"))
    }

    @Test
    fun weightedAverageCostAndUnsoldStockProfit_areExact() {
        val raw = RawLedgerData(
            categories = DefaultCategories.all,
            clients = listOf(ClientEntity("c1", "রহিম")),
            companyPurchases = listOf(
                // Buy 100 @ 8 = 800
                CompanyPurchaseEntity("p1", "CP-1", "কোম্পানি", 1L, "2026-12-01", "reg_good", "গুড", EggSector.REGULAR, 100, 8.0, 800.0, 500.0, createdAt = 1L),
                // Buy 100 @ 10 = 1000 -> total 200 qty, WAC = 9.0
                CompanyPurchaseEntity("p2", "CP-2", "কোম্পানি", 2L, "2026-12-02", "reg_good", "গুড", EggSector.REGULAR, 100, 10.0, 1000.0, 0.0, createdAt = 2L),
            ),
            companyPayments = listOf(
                CompanyPaymentEntity("kp1", "KP-1", "p1", null, 1L, "2026-12-01", 500.0, PaymentMethod.CASH, createdAt = 1L),
            ),
            sales = listOf(
                // Sell 50 @ 12 = 600 -> cost = 50 * 9 = 450 -> gross profit = 150
                SaleEntity("s1", "SL-1", "c1", 3L, "2026-12-03", EggSector.REGULAR, 600.0, 450.0, createdAt = 3L),
                // Sell 10 hatching @ 15 = 150
                SaleEntity("s2", "SL-2", "c1", 3L, "2026-12-03", EggSector.HATCHING, 150.0, 0.0, createdAt = 4L),
            ),
            saleItems = listOf(
                SaleItemEntity(1L, "s1", "reg_good", "গুড", 50, 12.0, 9.0, 600.0, 450.0),
                SaleItemEntity(2L, "s2", "hat_big", "বিগ ডিম", 10, 15.0, 0.0, 150.0, 0.0),
            ),
            clientPayments = listOf(
                ClientPaymentEntity("pm1", "PM-1", "c1", 3L, "2026-12-03", 400.0, PaymentMethod.BKASH, createdAt = 5L),
            ),
            stockAdjustments = listOf(
                // 5 damaged regular good eggs -> loss = 5 * 9 = 45
                StockAdjustmentEntity("ad1", "AD-1", "reg_good", "গুড", 4L, "2026-12-04", -5, "ভাঙা ডিম", 45.0, createdAt = 6L),
            ),
            expenses = listOf(
                ExpenseEntity("ex1", "EX-1", 4L, "2026-12-04", "TRANSPORT", "ভ্যান ভাড়া", 50.0, createdAt = 7L),
            ),
        )

        val state = BusinessCalculator.compute(raw, todayKey = "2026-12-03")
        val good = state.categoryStateById("reg_good")!!

        assertEquals(200, good.totalPurchasedQty)
        assertEquals(50, good.totalSoldQty)
        assertEquals(-5, good.totalAdjustedQty)
        assertEquals(145, good.currentStockQty)
        assertEquals(9.0, good.weightedAvgBuyPrice, 0.001)
        assertEquals(1305.0, good.unsoldStockValue, 0.001)
        assertEquals(150.0, good.totalGrossProfit, 0.001)
        assertEquals(45.0, good.totalDamageLoss, 0.001)

        // Client combined due: (600 + 150) - 400 = 350
        val rahim = state.clientSummaryById("c1")!!
        assertEquals(600.0, rahim.regularSalesTotal, 0.001)
        assertEquals(150.0, rahim.hatchingSalesTotal, 0.001)
        assertEquals(350.0, rahim.totalDue, 0.001)

        // Company due: (800 + 1000) - 500 = 1300
        assertEquals(1300.0, state.companySummary.totalDueAmount, 0.001)

        // All time gross profit = 150 (reg_good) + 150 (hat_big with 0 cost) = 300
        // Net profit = 300 - 45 (damage) - 50 (expense) = 205
        assertEquals(300.0, state.dashboard.allTimeGrossProfit, 0.001)
        assertEquals(205.0, state.dashboard.allTimeNetProfit, 0.001)
    }

    @Test
    fun directClientPaymentForwardedToCompany_updatesCompanyPayableAndPaidBreakdown() {
        val raw = RawLedgerData(
            categories = DefaultCategories.all,
            clients = listOf(ClientEntity("c1", "রহিম")),
            companyPurchases = listOf(
                CompanyPurchaseEntity("p1", "CP-1", "কোম্পানি", 1L, "2026-12-01", "reg_good", "গুড", EggSector.REGULAR, 1000, 8.0, 8000.0, 2000.0, createdAt = 1L),
            ),
            sales = listOf(
                SaleEntity("s1", "SL-1", "c1", 2L, "2026-12-02", EggSector.REGULAR, 5000.0, 4000.0, createdAt = 2L),
            ),
            saleItems = listOf(
                SaleItemEntity(1L, "s1", "reg_good", "গুড", 500, 10.0, 8.0, 5000.0, 4000.0),
            ),
            clientPayments = listOf(
                ClientPaymentEntity("pm1", "PM-1", "c1", 3L, "2026-12-03", 3000.0, PaymentMethod.CASH, autoForwardedToCompany = true, createdAt = 3L),
            ),
            companyPayments = listOf(
                CompanyPaymentEntity("kp1", "KP-1", "p1", null, 1L, "2026-12-01", 2000.0, PaymentMethod.CASH, createdAt = 1L),
                CompanyPaymentEntity("kp2", "KP-2", null, "pm1", 3L, "2026-12-03", 3000.0, PaymentMethod.CASH, createdAt = 3L),
            ),
        )

        val state = BusinessCalculator.compute(raw, todayKey = "2026-12-03")
        assertEquals(8000.0, state.companySummary.totalPurchaseAmount, 0.001)
        assertEquals(5000.0, state.companySummary.totalPaidAmount, 0.001)
        assertEquals(3000.0, state.companySummary.paidFromClientsAmount, 0.001)
        assertEquals(2000.0, state.companySummary.paidDirectAmount, 0.001)
        assertEquals(3000.0, state.companySummary.totalDueAmount, 0.001)
        assertEquals(2000.0, state.clientSummaryById("c1")!!.totalDue, 0.001)
    }

    @Test
    fun laborBillAndClientAdvanceBalance_areTrackedAccurately() {
        val raw = RawLedgerData(
            categories = DefaultCategories.all,
            clients = listOf(
                ClientEntity("c1", "করিম"),
                ClientEntity("c2", "সেলিম"),
            ),
            companyPurchases = listOf(
                // 1000 eggs @ 8 = 8000 + labor 250 = 8250 payable
                CompanyPurchaseEntity(
                    id = "p1", txCode = "CP-1", companyName = "কোম্পানি",
                    dateMillis = 1L, dateKey = "2026-12-01", categoryId = "reg_good",
                    categoryNameSnapshot = "গুড", sector = EggSector.REGULAR,
                    quantity = 1000, unitBuyPrice = 8.0, totalAmount = 8250.0,
                    paidAmount = 0.0, laborBill = 250.0, createdAt = 1L,
                ),
            ),
            sales = listOf(
                // Karim buys 500 @ 10 = 5000 + labor 200 = 5200 bill, pays 6000 -> advance 800!
                SaleEntity(
                    id = "s1", txCode = "SL-1", clientId = "c1", dateMillis = 2L,
                    dateKey = "2026-12-02", sector = EggSector.REGULAR,
                    totalAmount = 5200.0, totalCostAmount = 4000.0, laborBill = 200.0, createdAt = 2L,
                ),
                // Selim buys 200 @ 10 = 2000 + labor 100 = 2100 bill, pays 1500 -> due 600!
                SaleEntity(
                    id = "s2", txCode = "SL-2", clientId = "c2", dateMillis = 2L,
                    dateKey = "2026-12-02", sector = EggSector.REGULAR,
                    totalAmount = 2100.0, totalCostAmount = 1600.0, laborBill = 100.0, createdAt = 3L,
                ),
            ),
            saleItems = listOf(
                SaleItemEntity(1L, "s1", "reg_good", "গুড", 500, 10.0, 8.0, 5000.0, 4000.0),
                SaleItemEntity(2L, "s2", "reg_good", "গুড", 200, 10.0, 8.0, 2000.0, 1600.0),
            ),
            clientPayments = listOf(
                ClientPaymentEntity("pm1", "PM-1", "c1", 2L, "2026-12-02", 6000.0, PaymentMethod.CASH, createdAt = 4L),
                ClientPaymentEntity("pm2", "PM-2", "c2", 2L, "2026-12-02", 1500.0, PaymentMethod.CASH, createdAt = 5L),
            ),
        )

        val state = BusinessCalculator.compute(raw, todayKey = "2026-12-02")
        val karim = state.clientSummaryById("c1")!!
        val selim = state.clientSummaryById("c2")!!

        // Karim paid 6000 on 5200 bill -> 800 advance
        assertEquals(true, karim.hasAdvance)
        assertEquals(false, karim.hasDue)
        assertEquals(800.0, karim.advanceAmount, 0.001)
        assertEquals(200.0, karim.totalLaborBill, 0.001)

        // Selim paid 1500 on 2100 bill -> 600 due
        assertEquals(true, selim.hasDue)
        assertEquals(false, selim.hasAdvance)
        assertEquals(600.0, selim.dueAmount, 0.001)
        assertEquals(100.0, selim.totalLaborBill, 0.001)

        // Company payable includes laborBill
        assertEquals(8250.0, state.companySummary.totalDueAmount, 0.001)
        assertEquals(250.0, state.companySummary.totalLaborBill, 0.001)

        // Dashboard tracks both total dues and total advances separately
        assertEquals(600.0, state.dashboard.totalClientDue, 0.001)
        assertEquals(800.0, state.dashboard.totalClientAdvance, 0.001)
        assertEquals(550.0, state.dashboard.totalLaborBillAllTime, 0.001)

        // Pass-through labor bill must NOT inflate egg profit: (5000-4000) + (2000-1600) = 1400
        assertEquals(1000.0, state.salesWithItems.first { it.sale.id == "s1" }.calculatedProfit, 0.001)
        assertEquals(1400.0, state.dashboard.todayProfit, 0.001)
    }

    @Test
    fun clientStatementCsv_includesUtf8BomLaborBillAndBalances() {
        val raw = RawLedgerData(
            categories = DefaultCategories.all,
            clients = listOf(ClientEntity("c1", "করিম")),
            sales = listOf(
                SaleEntity(
                    id = "s1", txCode = "SL-1", clientId = "c1", dateMillis = 2L,
                    dateKey = "2026-12-02", sector = EggSector.REGULAR,
                    totalAmount = 5200.0, totalCostAmount = 4000.0, laborBill = 200.0, createdAt = 2L,
                ),
            ),
            saleItems = listOf(
                SaleItemEntity(1L, "s1", "reg_good", "গুড", 500, 10.0, 8.0, 5000.0, 4000.0),
            ),
            clientPayments = listOf(
                ClientPaymentEntity("pm1", "PM-1", "c1", 2L, "2026-12-02", 6000.0, PaymentMethod.CASH, createdAt = 4L),
            ),
        )
        val state = BusinessCalculator.compute(raw, todayKey = "2026-12-02")
        val karim = state.clientSummaryById("c1")!!
        val csv = com.example.export.ReportExporter.generateClientStatementCsv(
            raw = raw,
            summary = karim,
            sales = state.salesWithItems,
            payments = raw.clientPayments,
            periodLabel = "সর্বমোট হিসাব",
        )
        org.junit.Assert.assertTrue(csv.startsWith('\uFEFF'))
        org.junit.Assert.assertTrue(csv.contains("করিম"))
        org.junit.Assert.assertTrue(csv.contains("মোট লেবার বিল"))
        org.junit.Assert.assertTrue(csv.contains("200.00"))
        org.junit.Assert.assertTrue(csv.contains("সর্বমোট অগ্রিম জমা"))
        org.junit.Assert.assertTrue(csv.contains("800.00"))
        org.junit.Assert.assertTrue(csv.contains("SL-1"))
        org.junit.Assert.assertTrue(csv.contains("PM-1"))
    }

    @Test
    fun verySmallCategoryAndCashDueAccountingAndReportProfit_areExact() {
        val verySmall = DefaultCategories.all.find { it.id == "reg_very_small" }
        org.junit.Assert.assertNotNull(verySmall)
        assertEquals(EggSector.REGULAR, verySmall!!.sector)
        assertEquals("ভেরি স্মল", verySmall.nameBn)

        val raw = RawLedgerData(
            categories = DefaultCategories.all,
            clients = listOf(ClientEntity("c1", "রফিক"), ClientEntity("c2", "হাসান")),
            companyPurchases = listOf(
                CompanyPurchaseEntity("p1", "CP-1", "কোম্পানি", 1L, "2026-12-25", "reg_very_small", "ভেরি স্মল", EggSector.REGULAR, 500, 5.0, 2500.0, 0.0, createdAt = 1L),
            ),
            sales = listOf(
                // Old credit sale on Dec 25: 1000
                SaleEntity("s0", "SL-OLD", "c1", 1L, "2026-12-25", EggSector.REGULAR, 1000.0, 500.0, createdAt = 2L),
                // Today cash sale: 200 eggs @ 7 = 1400 + labor 100 = 1500, paid 1500 in full
                SaleEntity("s1", "SL-CASH", "c1", 2L, "2026-12-26", EggSector.REGULAR, 1500.0, 1000.0, laborBill = 100.0, createdAt = 3L),
                // Today credit sale: 100 eggs @ 7 = 700, paid 200 -> 500 due
                SaleEntity("s2", "SL-DUE", "c2", 2L, "2026-12-26", EggSector.REGULAR, 700.0, 500.0, createdAt = 4L),
            ),
            saleItems = listOf(
                SaleItemEntity(1L, "s0", "reg_very_small", "ভেরি স্মল", 100, 10.0, 5.0, 1000.0, 500.0),
                SaleItemEntity(2L, "s1", "reg_very_small", "ভেরি স্মল", 200, 7.0, 5.0, 1400.0, 1000.0),
                SaleItemEntity(3L, "s2", "reg_very_small", "ভেরি স্মল", 100, 7.0, 5.0, 700.0, 500.0),
            ),
            clientPayments = listOf(
                // Old due collection today (1000) — must NOT erase today's 500 credit sale!
                ClientPaymentEntity("pm0", "PM-0", "c1", 2L, "2026-12-26", 1000.0, PaymentMethod.CASH, note = "আগের বাকি", createdAt = 5L),
                // Instant full cash payment for s1
                ClientPaymentEntity("pm1", "PM-1", "c1", 2L, "2026-12-26", 1500.0, PaymentMethod.CASH, note = "বিক্রির সাথে জমা (SL-CASH)", createdAt = 6L),
                // Instant partial payment for s2
                ClientPaymentEntity("pm2", "PM-2", "c2", 2L, "2026-12-26", 200.0, PaymentMethod.BKASH, note = "বিক্রির সাথে জমা (SL-DUE)", createdAt = 7L),
            ),
        )

        val state = BusinessCalculator.compute(raw, todayKey = "2026-12-26")
        assertEquals(2200.0, state.dashboard.todaySales, 0.001)
        assertEquals(2700.0, state.dashboard.todayCollected, 0.001)
        // Only s2's unpaid 500 is today's due!
        assertEquals(500.0, state.dashboard.todayDue, 0.001)

        val sCash = state.salesWithItems.first { it.sale.id == "s1" }
        assertEquals("নগদ পরিশোধ", sCash.paymentStatusBn)
        assertEquals(1500.0, sCash.paidAtSale, 0.001)
        assertEquals(0.0, sCash.dueAtSale, 0.001)

        val sDue = state.salesWithItems.first { it.sale.id == "s2" }
        assertEquals("নগদ + বাকি", sDue.paymentStatusBn)
        assertEquals(200.0, sDue.paidAtSale, 0.001)
        assertEquals(500.0, sDue.dueAtSale, 0.001)

        // Stock of reg_very_small: 500 - 100 - 200 - 100 = 100
        assertEquals(100, state.categoryStateById("reg_very_small")!!.currentStockQty)

        // Report gross profit for today MUST exclude laborBill (100): (1400-1000) + (700-500) = 600
        val report = BusinessCalculator.buildReport(state, "আজকের রিপোর্ট", "2026-12-26", "2026-12-26")
        assertEquals(600.0, report.totalGrossProfit, 0.001)
        assertEquals(600.0, report.netProfit, 0.001)
        assertEquals(state.dashboard.todayProfit, report.netProfit, 0.001)
    }

    @Test
    fun hatchingVerySmallAndMultiPriceSameCategoryInOneSale_areExact() {
        val hatVerySmall = DefaultCategories.all.find { it.id == "hat_very_small" }
        org.junit.Assert.assertNotNull(hatVerySmall)
        assertEquals(EggSector.HATCHING, hatVerySmall!!.sector)
        assertEquals("ভেরি স্মল ডিম", hatVerySmall.nameBn)

        val raw = RawLedgerData(
            categories = DefaultCategories.all,
            clients = listOf(ClientEntity("c1", "সাজিদ")),
            companyPurchases = listOf(
                // Buy 1000 hat_very_small @ 7.50 = 7500
                CompanyPurchaseEntity(
                    "p1", "CP-1", "কোম্পানি", 1L, "2026-12-26",
                    "hat_very_small", "ভেরি স্মল ডিম", EggSector.HATCHING,
                    1000, 7.5, 7500.0, 0.0, createdAt = 1L,
                ),
            ),
            sales = listOf(
                // Single sale slip containing TWO different prices for hat_very_small:
                // 300 @ 10.0 = 3000 + 200 @ 9.0 = 1800 -> total 4800, cost 500 * 7.5 = 3750, profit = 1050
                SaleEntity(
                    "s1", "SL-MULTI", "c1", 2L, "2026-12-26",
                    EggSector.HATCHING, 4800.0, 3750.0, createdAt = 2L,
                ),
            ),
            saleItems = listOf(
                SaleItemEntity(1L, "s1", "hat_very_small", "ভেরি স্মল ডিম", 300, 10.0, 7.5, 3000.0, 2250.0),
                SaleItemEntity(2L, "s1", "hat_very_small", "ভেরি স্মল ডিম", 200, 9.0, 7.5, 1800.0, 1500.0),
            ),
            clientPayments = listOf(
                ClientPaymentEntity("pm1", "PM-1", "c1", 2L, "2026-12-26", 3000.0, PaymentMethod.CASH, note = "বিক্রির সাথে জমা (SL-MULTI)", createdAt = 3L),
            ),
        )

        val state = BusinessCalculator.compute(raw, todayKey = "2026-12-26")
        val catState = state.categoryStateById("hat_very_small")!!
        assertEquals(1000, catState.totalPurchasedQty)
        assertEquals(500, catState.totalSoldQty)
        assertEquals(500, catState.currentStockQty)
        assertEquals(7.5, catState.weightedAvgBuyPrice, 0.001)
        assertEquals(1050.0, catState.totalGrossProfit, 0.001)

        val sale = state.salesWithItems.first { it.sale.id == "s1" }
        assertEquals(2, sale.items.size)
        assertEquals(4800.0, sale.sale.totalAmount, 0.001)
        assertEquals(1050.0, sale.calculatedProfit, 0.001)
        assertEquals(3000.0, sale.paidAtSale, 0.001)
        assertEquals(1800.0, sale.dueAtSale, 0.001)
        assertEquals(1800.0, state.clientSummaryById("c1")!!.dueAmount, 0.001)
    }

    @Test
    fun balanceAdjustment_clearsStuckAdvanceSetsExactDueAndPreservesRawBalance() {
        val baseRaw = RawLedgerData(
            categories = DefaultCategories.all,
            clients = listOf(ClientEntity("c1", "কামাল", balanceAdjustment = 0.0)),
            companyPurchases = listOf(
                CompanyPurchaseEntity(
                    "p1", "CP-1", "কোম্পানি", 1L, "2026-12-26",
                    "reg_good", "গুড", EggSector.REGULAR,
                    100, 10.0, 1000.0, 0.0, createdAt = 1L,
                ),
            ),
            companyPayments = listOf(
                // Overpaid company by 400 -> rawNetDue = -400 (advance 400)
                CompanyPaymentEntity("kp1", "KP-1", null, null, 1L, "2026-12-26", 1400.0, PaymentMethod.CASH, createdAt = 2L),
            ),
            sales = listOf(
                // Client bill 1000, paid 1500 -> rawNetDue = -500 (advance 500)
                SaleEntity("s1", "SL-1", "c1", 1L, "2026-12-26", EggSector.REGULAR, 1000.0, 800.0, createdAt = 3L),
            ),
            saleItems = listOf(
                SaleItemEntity(1L, "s1", "reg_good", "গুড", 100, 10.0, 8.0, 1000.0, 800.0),
            ),
            clientPayments = listOf(
                ClientPaymentEntity("pm1", "PM-1", "c1", 1L, "2026-12-26", 1500.0, PaymentMethod.CASH, createdAt = 4L),
            ),
        )

        val rawState = BusinessCalculator.compute(baseRaw, todayKey = "2026-12-26")
        assertEquals(-500.0, rawState.clientSummaryById("c1")!!.totalDue, 0.001)
        assertEquals(true, rawState.clientSummaryById("c1")!!.hasAdvance)
        assertEquals(-400.0, rawState.companySummary.totalDueAmount, 0.001)
        assertEquals(true, rawState.companySummary.hasAdvance)

        // Clear both stuck advances to 0 using balanceAdjustment (+500 client, +400 company)
        val clearedRaw = baseRaw.copy(
            clients = listOf(ClientEntity("c1", "কামাল", balanceAdjustment = 500.0)),
            settings = mapOf(com.example.data.local.SettingKeys.COMPANY_BALANCE_ADJUSTMENT to "400.0"),
        )
        val clearedState = BusinessCalculator.compute(clearedRaw, todayKey = "2026-12-26")
        val kamalCleared = clearedState.clientSummaryById("c1")!!
        assertEquals(-500.0, kamalCleared.rawNetDue, 0.001)
        assertEquals(0.0, kamalCleared.totalDue, 0.001)
        assertEquals(false, kamalCleared.hasAdvance)
        assertEquals(false, kamalCleared.hasDue)
        assertEquals(0.0, clearedState.dashboard.totalClientAdvance, 0.001)
        assertEquals(0.0, clearedState.dashboard.totalClientDue, 0.001)

        assertEquals(-400.0, clearedState.companySummary.rawNetDue, 0.001)
        assertEquals(0.0, clearedState.companySummary.totalDueAmount, 0.001)
        assertEquals(false, clearedState.companySummary.hasAdvance)
        assertEquals(false, clearedState.companySummary.hasDue)

        // Set exact custom due: client due = 750 (adj = 750 - (-500) = 1250), company due = 200 (adj = 200 - (-400) = 600)
        val customDueRaw = baseRaw.copy(
            clients = listOf(ClientEntity("c1", "কামাল", balanceAdjustment = 1250.0)),
            settings = mapOf(com.example.data.local.SettingKeys.COMPANY_BALANCE_ADJUSTMENT to "600.0"),
        )
        val customState = BusinessCalculator.compute(customDueRaw, todayKey = "2026-12-26")
        assertEquals(750.0, customState.clientSummaryById("c1")!!.dueAmount, 0.001)
        assertEquals(true, customState.clientSummaryById("c1")!!.hasDue)
        assertEquals(200.0, customState.companySummary.dueAmount, 0.001)
        assertEquals(true, customState.companySummary.hasDue)
    }
}

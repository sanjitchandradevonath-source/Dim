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
}

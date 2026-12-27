package com.example.data.engine

import com.example.data.local.EggSector
import com.example.data.model.CategoryReportRow
import com.example.data.model.CategoryStockState
import com.example.data.model.ClientSummary
import com.example.data.model.CompanySummary
import com.example.data.model.ComputedLedgerState
import com.example.data.model.DashboardMetrics
import com.example.data.model.RawLedgerData
import com.example.data.model.ReportSummary
import com.example.data.model.SaleWithItems
import com.example.util.BanglaFormat
import kotlin.math.abs

/**
 * Deterministic Moving Weighted Average Cost (MWAC) calculation engine.
 * Replays chronological purchases, sales, and stock adjustments per egg category so that
 * editing or cancelling ANY historical record automatically recalculates stock, WAC,
 * client dues, company dues, gross profit, and net profit with mathematical accuracy.
 */
object BusinessCalculator {

    private sealed class LedgerEvent(
        val dateKey: String,
        val createdAt: Long,
        val orderPriority: Int, // Purchase (0) -> Adjustment (1) -> Sale (2) on same day
    ) : Comparable<LedgerEvent> {
        override fun compareTo(other: LedgerEvent): Int {
            val dateCmp = dateKey.compareTo(other.dateKey)
            if (dateCmp != 0) return dateCmp
            val priCmp = orderPriority.compareTo(other.orderPriority)
            if (priCmp != 0) return priCmp
            return createdAt.compareTo(other.createdAt)
        }

        class Purchase(
            dateKey: String,
            createdAt: Long,
            val quantity: Int,
            val unitBuyPrice: Double,
        ) : LedgerEvent(dateKey, createdAt, 0)

        class Adjustment(
            dateKey: String,
            createdAt: Long,
            val adjustmentId: String,
            val quantityChange: Int,
        ) : LedgerEvent(dateKey, createdAt, 1)

        class SaleLine(
            dateKey: String,
            createdAt: Long,
            val saleItemId: Long,
            val saleId: String,
            val quantity: Int,
            val unitSellPrice: Double,
        ) : LedgerEvent(dateKey, createdAt, 2)
    }

    fun compute(
        raw: RawLedgerData,
        todayKey: String = BanglaFormat.todayKey(),
        monthPrefix: String = todayKey.take(7),
    ): ComputedLedgerState {
        val activeSales = raw.sales.filter { !it.isCancelled }
        val activeSaleMap = activeSales.associateBy { it.id }
        val activeSaleIds = activeSaleMap.keys
        val activePurchases = raw.companyPurchases.filter { !it.isCancelled }
        val activeAdjustments = raw.stockAdjustments.filter { !it.isCancelled }
        val activeClientPayments = raw.clientPayments.filter { !it.isCancelled }
        val activeCompanyPayments = raw.companyPayments.filter { !it.isCancelled }
        val activeExpenses = raw.expenses.filter { !it.isCancelled }
        val clientNameMap = raw.clients.associate { it.id to it.name }

        val itemsBySaleId = raw.saleItems.groupBy { it.saleId }

        // Per-category MWAC replay
        val saleItemCostMap = mutableMapOf<Long, Double>()
        val saleCostAccumulator = mutableMapOf<String, Double>()
        val categoryStates = mutableListOf<CategoryStockState>()
        val adjustmentLossByDate = mutableMapOf<String, Double>()
        val adjustmentLossById = mutableMapOf<String, Double>()
        var allTimeDamageLoss = 0.0

        for (category in raw.categories.sortedBy { it.sortOrder }) {
            val events = mutableListOf<LedgerEvent>()

            activePurchases
                .filter { it.categoryId == category.id }
                .forEach { p ->
                    events.add(LedgerEvent.Purchase(p.dateKey, p.createdAt, p.quantity, p.unitBuyPrice))
                }

            activeAdjustments
                .filter { it.categoryId == category.id }
                .forEach { a ->
                    events.add(LedgerEvent.Adjustment(a.dateKey, a.createdAt, a.id, a.quantityChange))
                }

            raw.saleItems
                .filter { it.categoryId == category.id && it.saleId in activeSaleIds }
                .forEach { item ->
                    val sale = activeSaleMap[item.saleId] ?: return@forEach
                    events.add(
                        LedgerEvent.SaleLine(
                            dateKey = sale.dateKey,
                            createdAt = sale.createdAt,
                            saleItemId = item.id,
                            saleId = item.saleId,
                            quantity = item.quantity,
                            unitSellPrice = item.unitSellPrice,
                        )
                    )
                }

            events.sort()

            var runningQty = 0
            var avgUnitCost = 0.0
            var totalPurchased = 0
            var totalSold = 0
            var totalAdjusted = 0
            var totalRevenue = 0.0
            var totalCostOfSold = 0.0
            var totalCategoryDamageLoss = 0.0

            for (ev in events) {
                when (ev) {
                    is LedgerEvent.Purchase -> {
                        if (ev.quantity > 0) {
                            avgUnitCost = if (runningQty <= 0) {
                                ev.unitBuyPrice
                            } else {
                                ((runningQty.toDouble() * avgUnitCost) + (ev.quantity.toDouble() * ev.unitBuyPrice)) /
                                    (runningQty + ev.quantity).toDouble()
                            }
                            runningQty += ev.quantity
                            totalPurchased += ev.quantity
                        }
                    }
                    is LedgerEvent.Adjustment -> {
                        if (ev.quantityChange < 0) {
                            val loss = abs(ev.quantityChange) * avgUnitCost
                            totalCategoryDamageLoss += loss
                            adjustmentLossByDate[ev.dateKey] = (adjustmentLossByDate[ev.dateKey] ?: 0.0) + loss
                            adjustmentLossById[ev.adjustmentId] = loss
                        }
                        runningQty += ev.quantityChange
                        totalAdjusted += ev.quantityChange
                    }
                    is LedgerEvent.SaleLine -> {
                        val lineCost = ev.quantity * avgUnitCost
                        val lineRevenue = ev.quantity * ev.unitSellPrice
                        saleItemCostMap[ev.saleItemId] = lineCost
                        saleCostAccumulator[ev.saleId] = (saleCostAccumulator[ev.saleId] ?: 0.0) + lineCost
                        runningQty -= ev.quantity
                        totalSold += ev.quantity
                        totalRevenue += lineRevenue
                        totalCostOfSold += lineCost
                    }
                }
            }

            allTimeDamageLoss += totalCategoryDamageLoss
            val unsoldValue = if (runningQty > 0) runningQty * avgUnitCost else 0.0
            categoryStates.add(
                CategoryStockState(
                    category = category,
                    totalPurchasedQty = totalPurchased,
                    totalSoldQty = totalSold,
                    totalAdjustedQty = totalAdjusted,
                    currentStockQty = runningQty,
                    weightedAvgBuyPrice = avgUnitCost,
                    unsoldStockValue = unsoldValue,
                    totalSalesRevenue = totalRevenue,
                    totalCostOfSold = totalCostOfSold,
                    totalGrossProfit = totalRevenue - totalCostOfSold,
                    totalDamageLoss = totalCategoryDamageLoss,
                    isLowStock = runningQty <= category.lowStockThreshold,
                )
            )
        }

        // Match instant cash/partial payments recorded with each sale ("বিক্রির সাথে জমা (SL-...)")
        val salePaymentAmountByTxCode = mutableMapOf<String, Double>()
        val salePaymentMethodByTxCode = mutableMapOf<String, String>()
        val saleTagRegex = Regex("""বিক্রির সাথে জমা \(([^)]+)\)""")
        for (pay in activeClientPayments) {
            val match = saleTagRegex.find(pay.note) ?: continue
            val txCode = match.groupValues[1]
            salePaymentAmountByTxCode[txCode] = (salePaymentAmountByTxCode[txCode] ?: 0.0) + pay.amount
            salePaymentMethodByTxCode[txCode] = pay.method
        }

        // Compose SaleWithItems (include cancelled ones too for audit trail display)
        val salesWithItems = raw.sales.map { sale ->
            val items = itemsBySaleId[sale.id].orEmpty()
            val cost = if (sale.isCancelled) 0.0 else (saleCostAccumulator[sale.id] ?: sale.totalCostAmount)
            val eggRevenue = (sale.totalAmount - sale.laborBill).coerceAtLeast(0.0)
            val profit = if (sale.isCancelled) 0.0 else (eggRevenue - cost)
            val paidNow = if (sale.isCancelled) 0.0 else (salePaymentAmountByTxCode[sale.txCode] ?: 0.0)
            val methodNow = if (sale.isCancelled) null else salePaymentMethodByTxCode[sale.txCode]
            SaleWithItems(
                sale = sale,
                clientName = clientNameMap[sale.clientId] ?: "অজানা ক্লায়েন্ট",
                items = items,
                calculatedCost = cost,
                calculatedProfit = profit,
                paidAtSale = paidNow,
                paymentMethodAtSale = methodNow,
            )
        }

        // Client summaries (regular & hatching broken out separately, combined total due / advance)
        val salesByClient = activeSales.groupBy { it.clientId }
        val paymentsByClient = activeClientPayments.groupBy { it.clientId }
        val clientSummaries = raw.clients.map { client ->
            val cSales = salesByClient[client.id].orEmpty()
            val cPayments = paymentsByClient[client.id].orEmpty()
            val regularTotal = cSales.filter { it.sector == EggSector.REGULAR }.sumOf { it.totalAmount }
            val hatchingTotal = cSales.filter { it.sector == EggSector.HATCHING }.sumOf { it.totalAmount }
            val totalSales = regularTotal + hatchingTotal
            val totalLabor = cSales.sumOf { it.laborBill }
            val totalPaid = cPayments.sumOf { it.amount }
            val eggsBought = cSales.flatMap { itemsBySaleId[it.id].orEmpty() }.sumOf { it.quantity }
            val lastSaleDate = cSales.maxOfOrNull { it.dateKey }
            val lastPayDate = cPayments.maxOfOrNull { it.dateKey }
            val lastActivity = listOfNotNull(lastSaleDate, lastPayDate).maxOrNull()

            ClientSummary(
                client = client,
                regularSalesTotal = regularTotal,
                hatchingSalesTotal = hatchingTotal,
                totalSales = totalSales,
                totalPaid = totalPaid,
                totalDue = (totalSales - totalPaid) + client.balanceAdjustment,
                totalEggsBought = eggsBought,
                lastActivityDateKey = lastActivity,
                totalLaborBill = totalLabor,
                balanceAdjustment = client.balanceAdjustment,
            )
        }

        // Company summary (single supplier company)
        val totalCompanyPurchasedQty = activePurchases.sumOf { it.quantity }
        val totalCompanyPurchaseAmount = activePurchases.sumOf { it.totalAmount }
        val totalCompanyLaborBill = activePurchases.sumOf { it.laborBill }
        val totalCompanyPaidAmount = activeCompanyPayments.sumOf { it.amount }
        val paidFromClientsAmount = activeCompanyPayments.filter { !it.linkedClientPaymentId.isNullOrBlank() }.sumOf { it.amount }
        val paidDirectAmount = totalCompanyPaidAmount - paidFromClientsAmount
        val companyAdj = raw.companyBalanceAdjustment
        val companySummary = CompanySummary(
            companyName = raw.companyName,
            totalPurchasedQty = totalCompanyPurchasedQty,
            totalPurchaseAmount = totalCompanyPurchaseAmount,
            totalPaidAmount = totalCompanyPaidAmount,
            paidFromClientsAmount = paidFromClientsAmount,
            paidDirectAmount = paidDirectAmount,
            totalDueAmount = (totalCompanyPurchaseAmount - totalCompanyPaidAmount) + companyAdj,
            activePurchaseCount = activePurchases.size,
            activePaymentCount = activeCompanyPayments.size,
            totalLaborBill = totalCompanyLaborBill,
            balanceAdjustment = companyAdj,
        )

        // Dashboard metrics
        val activeSalesWithItems = salesWithItems.filter { !it.sale.isCancelled }
        val todaySalesWithItems = activeSalesWithItems.filter { it.sale.dateKey == todayKey }
        val todaySales = todaySalesWithItems.sumOf { it.sale.totalAmount }
        val todayCollected = activeClientPayments.filter { it.dateKey == todayKey }.sumOf { it.amount }
        // Actual unpaid portion of today's sales so old-due collections don't erase today's credit sales
        val todayDue = todaySalesWithItems.sumOf { it.dueAtSale }
        val todayGrossProfit = todaySalesWithItems.sumOf { it.calculatedProfit }
        val todayExpenses = activeExpenses.filter { it.dateKey == todayKey }.sumOf { it.amount }
        val todayDamage = adjustmentLossByDate[todayKey] ?: 0.0
        val todayProfit = todayGrossProfit - todayExpenses - todayDamage

        val monthSales = activeSalesWithItems.filter { it.sale.dateKey.startsWith(monthPrefix) }.sumOf { it.sale.totalAmount }
        val monthGrossProfit = activeSalesWithItems.filter { it.sale.dateKey.startsWith(monthPrefix) }.sumOf { it.calculatedProfit }
        val monthExpenses = activeExpenses.filter { it.dateKey.startsWith(monthPrefix) }.sumOf { it.amount }
        val monthDamage = adjustmentLossByDate.filterKeys { it.startsWith(monthPrefix) }.values.sum()
        val monthProfit = monthGrossProfit - monthExpenses - monthDamage

        val allTimeGrossProfit = categoryStates.sumOf { it.totalGrossProfit }
        val allTimeExpenses = activeExpenses.sumOf { it.amount }
        val allTimeNetProfit = allTimeGrossProfit - allTimeExpenses - allTimeDamageLoss

        val totalClientDue = clientSummaries.sumOf { it.dueAmount }
        val totalClientAdvance = clientSummaries.sumOf { it.advanceAmount }
        val totalLaborAllTime = activeSales.sumOf { it.laborBill } + activePurchases.sumOf { it.laborBill }
        val totalStockEggs = categoryStates.sumOf { it.currentStockQty }
        val lowStockCount = categoryStates.count { it.isLowStock }

        val dashboard = DashboardMetrics(
            todaySales = todaySales,
            todayCollected = todayCollected,
            todayDue = todayDue,
            totalClientDue = totalClientDue,
            totalCompanyDue = companySummary.totalDueAmount.coerceAtLeast(0.0),
            totalStockEggs = totalStockEggs,
            todayProfit = todayProfit,
            monthSales = monthSales,
            monthProfit = monthProfit,
            allTimeGrossProfit = allTimeGrossProfit,
            allTimeExpenses = allTimeExpenses,
            allTimeDamageLoss = allTimeDamageLoss,
            allTimeNetProfit = allTimeNetProfit,
            lowStockCount = lowStockCount,
            totalClientAdvance = totalClientAdvance,
            totalLaborBillAllTime = totalLaborAllTime,
        )

        return ComputedLedgerState(
            raw = raw,
            dashboard = dashboard,
            categoryStates = categoryStates,
            clientSummaries = clientSummaries,
            companySummary = companySummary,
            salesWithItems = salesWithItems,
            saleItemCostMap = saleItemCostMap,
            adjustmentLossById = adjustmentLossById,
        )
    }

    /** Compute a filtered ReportSummary for any date range and optional client filter. */
    fun buildReport(
        state: ComputedLedgerState,
        titleBn: String,
        startDateKey: String,
        endDateKey: String,
        clientIdFilter: String? = null,
    ): ReportSummary {
        val raw = state.raw
        val filteredSales = state.salesWithItems.filter {
            !it.sale.isCancelled &&
                it.sale.dateKey in startDateKey..endDateKey &&
                (clientIdFilter == null || it.sale.clientId == clientIdFilter)
        }
        val filteredClientPayments = raw.clientPayments.filter {
            !it.isCancelled &&
                it.dateKey in startDateKey..endDateKey &&
                (clientIdFilter == null || it.clientId == clientIdFilter)
        }
        val filteredCompanyPurchases = if (clientIdFilter != null) {
            emptyList()
        } else {
            raw.companyPurchases.filter { !it.isCancelled && it.dateKey in startDateKey..endDateKey }
        }
        val filteredCompanyPayments = if (clientIdFilter != null) {
            emptyList()
        } else {
            raw.companyPayments.filter { !it.isCancelled && it.dateKey in startDateKey..endDateKey }
        }
        val filteredExpenses = if (clientIdFilter != null) {
            emptyList()
        } else {
            raw.expenses.filter { !it.isCancelled && it.dateKey in startDateKey..endDateKey }
        }
        val filteredAdjustments = if (clientIdFilter != null) {
            emptyList()
        } else {
            raw.stockAdjustments.filter { !it.isCancelled && it.dateKey in startDateKey..endDateKey }
        }

        val categoryRows = state.categoryStates.map { catState ->
            val catId = catState.category.id
            val purchasedQty = filteredCompanyPurchases.filter { it.categoryId == catId }.sumOf { it.quantity }
            val matchingItems = filteredSales.flatMap { it.items }.filter { it.categoryId == catId }
            val soldQty = matchingItems.sumOf { it.quantity }
            val revenue = matchingItems.sumOf { it.lineTotal }
            val costOfSold = matchingItems.sumOf { state.saleItemCostMap[it.id] ?: it.lineCost }
            val adjQty = filteredAdjustments.filter { it.categoryId == catId }.sumOf { it.quantityChange }

            CategoryReportRow(
                categoryId = catId,
                sector = catState.category.sector,
                categoryName = catState.category.nameBn,
                purchasedQty = purchasedQty,
                soldQty = soldQty,
                adjustedQty = adjQty,
                remainingStockQty = catState.currentStockQty,
                avgBuyCost = catState.weightedAvgBuyPrice,
                salesRevenue = revenue,
                costOfSold = costOfSold,
                grossProfit = revenue - costOfSold,
            )
        }

        val totalPurchasedEggs = filteredCompanyPurchases.sumOf { it.quantity }
        val totalPurchasedAmount = filteredCompanyPurchases.sumOf { it.totalAmount }
        val totalSoldEggs = filteredSales.flatMap { it.items }.sumOf { it.quantity }
        val totalSalesAmount = filteredSales.sumOf { it.sale.totalAmount }
        val totalCostOfSold = filteredSales.sumOf { it.calculatedCost }
        // Exclude pass-through labor bills from gross profit so Report matches Dashboard & P&L exactly
        val totalGrossProfit = filteredSales.sumOf { it.calculatedProfit }
        val totalExpenses = filteredExpenses.sumOf { it.amount }
        // Use historical MWAC loss recorded during replay so Report matches Dashboard & P&L exactly
        val totalDamageLoss = filteredAdjustments.filter { it.quantityChange < 0 }.sumOf { adj ->
            state.adjustmentLossById[adj.id]
                ?: if (adj.estimatedLossValue > 0.0) adj.estimatedLossValue
                else abs(adj.quantityChange) * (state.categoryStateById(adj.categoryId)?.weightedAvgBuyPrice ?: 0.0)
        }
        val netProfit = totalGrossProfit - totalExpenses - totalDamageLoss

        val clientDue = if (clientIdFilter != null) {
            state.clientSummaryById(clientIdFilter)?.totalDue ?: 0.0
        } else {
            state.dashboard.totalClientDue
        }

        return ReportSummary(
            titleBn = titleBn,
            startDateKey = startDateKey,
            endDateKey = endDateKey,
            totalPurchasedEggs = totalPurchasedEggs,
            totalPurchasedAmount = totalPurchasedAmount,
            totalSoldEggs = totalSoldEggs,
            totalSalesAmount = totalSalesAmount,
            totalRemainingStockEggs = state.dashboard.totalStockEggs,
            totalCollectedFromClients = filteredClientPayments.sumOf { it.amount },
            totalPaidToCompany = filteredCompanyPayments.sumOf { it.amount },
            totalClientDueAllTime = clientDue,
            totalCompanyDueAllTime = state.dashboard.totalCompanyDue,
            totalCostOfSold = totalCostOfSold,
            totalGrossProfit = totalGrossProfit,
            totalDamageLoss = totalDamageLoss,
            totalExpenses = totalExpenses,
            netProfit = netProfit,
            categoryRows = categoryRows,
            filteredSales = filteredSales,
            filteredClientPayments = filteredClientPayments,
            filteredCompanyPurchases = filteredCompanyPurchases,
            filteredCompanyPayments = filteredCompanyPayments,
            filteredExpenses = filteredExpenses,
        )
    }

    /** Compute live preview average cost when adding a new purchase (before DB write). */
    fun computeCurrentAvgCostForCategory(raw: RawLedgerData, categoryId: String): Double {
        return compute(raw).categoryStateById(categoryId)?.weightedAvgBuyPrice ?: 0.0
    }
}

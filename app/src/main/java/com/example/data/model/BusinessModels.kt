package com.example.data.model

import com.example.data.local.AppSettingEntity
import com.example.data.local.AuditLogEntity
import com.example.data.local.BackupSnapshotEntity
import com.example.data.local.ClientEntity
import com.example.data.local.ClientPaymentEntity
import com.example.data.local.CompanyPaymentEntity
import com.example.data.local.CompanyPurchaseEntity
import com.example.data.local.EggCategoryEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SaleItemEntity
import com.example.data.local.SettingKeys
import com.example.data.local.StockAdjustmentEntity

data class RawLedgerData(
    val categories: List<EggCategoryEntity> = emptyList(),
    val clients: List<ClientEntity> = emptyList(),
    val sales: List<SaleEntity> = emptyList(),
    val saleItems: List<SaleItemEntity> = emptyList(),
    val clientPayments: List<ClientPaymentEntity> = emptyList(),
    val companyPurchases: List<CompanyPurchaseEntity> = emptyList(),
    val companyPayments: List<CompanyPaymentEntity> = emptyList(),
    val stockAdjustments: List<StockAdjustmentEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList(),
    val auditLogs: List<AuditLogEntity> = emptyList(),
    val settings: Map<String, String> = emptyMap(),
    val backupSnapshots: List<BackupSnapshotEntity> = emptyList(),
) {
    val companyName: String get() = settings[SettingKeys.COMPANY_NAME]?.takeIf { it.isNotBlank() } ?: "মূল সরবরাহকারী কোম্পানি"
    val businessName: String get() = settings[SettingKeys.BUSINESS_NAME]?.takeIf { it.isNotBlank() } ?: "ডিম ব্যবসার হিসাব"
    val businessPhone: String get() = settings[SettingKeys.BUSINESS_PHONE].orEmpty()
    val businessAddress: String get() = settings[SettingKeys.BUSINESS_ADDRESS].orEmpty()
    val autoBackupEnabled: Boolean get() = settings[SettingKeys.AUTO_BACKUP_ENABLED] != "false"
    val lastBackupTime: Long get() = settings[SettingKeys.LAST_BACKUP_TIME]?.toLongOrNull() ?: 0L
    val lastBackupFile: String get() = settings[SettingKeys.LAST_BACKUP_FILE].orEmpty()
    val autoForwardToCompany: Boolean get() = settings[SettingKeys.AUTO_FORWARD_TO_COMPANY] != "false"
    val driveAccountEmail: String get() = settings[SettingKeys.DRIVE_ACCOUNT_EMAIL].orEmpty()
    val driveAccountName: String get() = settings[SettingKeys.DRIVE_ACCOUNT_NAME].orEmpty()
    val companyBalanceAdjustment: Double get() = settings[SettingKeys.COMPANY_BALANCE_ADJUSTMENT]?.toDoubleOrNull() ?: 0.0
}

data class SaleWithItems(
    val sale: SaleEntity,
    val clientName: String,
    val items: List<SaleItemEntity>,
    val calculatedCost: Double,
    val calculatedProfit: Double,
    val paidAtSale: Double = 0.0,
    val paymentMethodAtSale: String? = null,
) {
    val dueAtSale: Double get() = (sale.totalAmount - paidAtSale).coerceAtLeast(0.0)
    val advanceAtSale: Double get() = (paidAtSale - sale.totalAmount).coerceAtLeast(0.0)
    val isFullyPaid: Boolean get() = sale.totalAmount > 0.0 && dueAtSale <= 0.5
    val paymentStatusBn: String
        get() = when {
            paidAtSale <= 0.5 -> "বাকি"
            paidAtSale > sale.totalAmount + 0.5 -> "নগদ + অগ্রিম"
            dueAtSale <= 0.5 -> "নগদ পরিশোধ"
            else -> "নগদ + বাকি"
        }
}

data class CategoryStockState(
    val category: EggCategoryEntity,
    val totalPurchasedQty: Int,
    val totalSoldQty: Int,
    val totalAdjustedQty: Int, // signed
    val currentStockQty: Int,
    val weightedAvgBuyPrice: Double,
    val unsoldStockValue: Double,
    val totalSalesRevenue: Double,
    val totalCostOfSold: Double,
    val totalGrossProfit: Double,
    val totalDamageLoss: Double,
    val isLowStock: Boolean,
)

data class ClientSummary(
    val client: ClientEntity,
    val regularSalesTotal: Double,
    val hatchingSalesTotal: Double,
    val totalSales: Double,
    val totalPaid: Double,
    val totalDue: Double,
    val totalEggsBought: Int,
    val lastActivityDateKey: String?,
    val totalLaborBill: Double = 0.0,
    val balanceAdjustment: Double = 0.0,
) {
    val rawNetDue: Double get() = totalSales - totalPaid
    val dueAmount: Double get() = totalDue.coerceAtLeast(0.0)
    val advanceAmount: Double get() = (-totalDue).coerceAtLeast(0.0)
    val hasDue: Boolean get() = totalDue > 0.5
    val hasAdvance: Boolean get() = totalDue < -0.5
}

data class CompanySummary(
    val companyName: String,
    val totalPurchasedQty: Int,
    val totalPurchaseAmount: Double,
    val totalPaidAmount: Double,
    val paidFromClientsAmount: Double,
    val paidDirectAmount: Double,
    val totalDueAmount: Double,
    val activePurchaseCount: Int,
    val activePaymentCount: Int,
    val totalLaborBill: Double = 0.0,
    val balanceAdjustment: Double = 0.0,
) {
    val rawNetDue: Double get() = totalPurchaseAmount - totalPaidAmount
    val dueAmount: Double get() = totalDueAmount.coerceAtLeast(0.0)
    val advanceAmount: Double get() = (-totalDueAmount).coerceAtLeast(0.0)
    val hasDue: Boolean get() = totalDueAmount > 0.5
    val hasAdvance: Boolean get() = totalDueAmount < -0.5
}

data class DashboardMetrics(
    val todaySales: Double,
    val todayCollected: Double,
    val todayDue: Double,
    val totalClientDue: Double,
    val totalCompanyDue: Double,
    val totalStockEggs: Int,
    val todayProfit: Double,
    val monthSales: Double,
    val monthProfit: Double,
    val allTimeGrossProfit: Double,
    val allTimeExpenses: Double,
    val allTimeDamageLoss: Double,
    val allTimeNetProfit: Double,
    val lowStockCount: Int,
    val totalClientAdvance: Double = 0.0,
    val totalLaborBillAllTime: Double = 0.0,
)

data class CategoryReportRow(
    val categoryId: String,
    val sector: String,
    val categoryName: String,
    val purchasedQty: Int,
    val soldQty: Int,
    val adjustedQty: Int,
    val remainingStockQty: Int,
    val avgBuyCost: Double,
    val salesRevenue: Double,
    val costOfSold: Double,
    val grossProfit: Double,
)

data class ReportSummary(
    val titleBn: String,
    val startDateKey: String,
    val endDateKey: String,
    val totalPurchasedEggs: Int,
    val totalPurchasedAmount: Double,
    val totalSoldEggs: Int,
    val totalSalesAmount: Double,
    val totalRemainingStockEggs: Int,
    val totalCollectedFromClients: Double,
    val totalPaidToCompany: Double,
    val totalClientDueAllTime: Double,
    val totalCompanyDueAllTime: Double,
    val totalCostOfSold: Double,
    val totalGrossProfit: Double,
    val totalDamageLoss: Double,
    val totalExpenses: Double,
    val netProfit: Double,
    val categoryRows: List<CategoryReportRow>,
    val filteredSales: List<SaleWithItems>,
    val filteredClientPayments: List<ClientPaymentEntity>,
    val filteredCompanyPurchases: List<CompanyPurchaseEntity>,
    val filteredCompanyPayments: List<CompanyPaymentEntity>,
    val filteredExpenses: List<ExpenseEntity>,
)

data class ComputedLedgerState(
    val raw: RawLedgerData = RawLedgerData(),
    val dashboard: DashboardMetrics = DashboardMetrics(
        0.0, 0.0, 0.0, 0.0, 0.0, 0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0
    ),
    val categoryStates: List<CategoryStockState> = emptyList(),
    val clientSummaries: List<ClientSummary> = emptyList(),
    val companySummary: CompanySummary = CompanySummary("মূল সরবরাহকারী কোম্পানি", 0, 0.0, 0.0, 0.0, 0.0, 0.0, 0, 0),
    val salesWithItems: List<SaleWithItems> = emptyList(),
    val saleItemCostMap: Map<Long, Double> = emptyMap(),
    val adjustmentLossById: Map<String, Double> = emptyMap(),
) {
    fun categoryStateById(id: String): CategoryStockState? = categoryStates.find { it.category.id == id }
    fun clientSummaryById(id: String): ClientSummary? = clientSummaries.find { it.client.id == id }
}

enum class DateRangePreset(val labelBn: String) {
    TODAY("আজ"),
    YESTERDAY("গতকাল"),
    THIS_MONTH("এই মাস"),
    THIS_YEAR("এই বছর"),
    ALL_TIME("সর্বমোট"),
    CUSTOM("তারিখ থেকে তারিখ"),
}

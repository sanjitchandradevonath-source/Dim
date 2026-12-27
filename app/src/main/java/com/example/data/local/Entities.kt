package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

object EggSector {
    const val REGULAR = "REGULAR"
    const val HATCHING = "HATCHING"

    fun labelBn(sector: String): String = when (sector) {
        HATCHING -> "হ্যাচিং ডিম"
        else -> "সাধারণ ডিম"
    }
}

object PaymentMethod {
    const val CASH = "CASH"
    const val BANK = "BANK"
    const val BKASH = "BKASH"
    const val OTHER = "OTHER"

    val all = listOf(CASH, BANK, BKASH, OTHER)

    fun labelBn(method: String): String = when (method) {
        BANK -> "ব্যাংক"
        BKASH -> "বিকাশ"
        OTHER -> "অন্যান্য"
        else -> "নগদ"
    }
}

object ExpenseCategory {
    const val TRANSPORT = "TRANSPORT"
    const val LABOR = "LABOR"
    const val RENT = "RENT"
    const val UTILITY = "UTILITY"
    const val OTHER = "OTHER"

    val all = listOf(TRANSPORT, LABOR, RENT, UTILITY, OTHER)

    fun labelBn(category: String): String = when (category) {
        TRANSPORT -> "পরিবহন"
        LABOR -> "শ্রমিক"
        RENT -> "ভাড়া"
        UTILITY -> "বিদ্যুৎ/অন্যান্য বিল"
        else -> "অন্যান্য খরচ"
    }
}

object SettingKeys {
    const val COMPANY_NAME = "company_name"
    const val BUSINESS_NAME = "business_name"
    const val BUSINESS_PHONE = "business_phone"
    const val BUSINESS_ADDRESS = "business_address"
    const val AUTO_BACKUP_ENABLED = "auto_backup_enabled"
    const val LAST_BACKUP_TIME = "last_backup_time"
    const val LAST_BACKUP_FILE = "last_backup_file"
    const val ALLOW_OVERSELL_WARNING = "allow_oversell_warning"
    const val AUTO_FORWARD_TO_COMPANY = "auto_forward_client_pay_to_company"
    const val DRIVE_ACCOUNT_EMAIL = "drive_account_email"
    const val DRIVE_ACCOUNT_NAME = "drive_account_name"
    const val COMPANY_BALANCE_ADJUSTMENT = "company_balance_adjustment"
}

@Entity(tableName = "egg_categories")
data class EggCategoryEntity(
    @PrimaryKey val id: String,
    val sector: String,
    val nameBn: String,
    val defaultSellPrice: Double,
    val sortOrder: Int,
    val lowStockThreshold: Int = 100,
    val defaultBuyPrice: Double = 0.0,
)

@Entity(tableName = "clients")
data class ClientEntity(
    @PrimaryKey val id: String,
    val name: String,
    val phone: String = "",
    val address: String = "",
    val isArchived: Boolean = false,
    val balanceAdjustment: Double = 0.0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "sales",
    indices = [Index("clientId"), Index("dateKey"), Index("txCode", unique = true)],
)
data class SaleEntity(
    @PrimaryKey val id: String,
    val txCode: String,
    val clientId: String,
    val dateMillis: Long,
    val dateKey: String,
    val sector: String,
    val totalAmount: Double,
    val totalCostAmount: Double,
    val laborBill: Double = 0.0,
    val note: String = "",
    val isCancelled: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "sale_items",
    foreignKeys = [
        ForeignKey(
            entity = SaleEntity::class,
            parentColumns = ["id"],
            childColumns = ["saleId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("saleId"), Index("categoryId")],
)
data class SaleItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val saleId: String,
    val categoryId: String,
    val categoryNameSnapshot: String,
    val quantity: Int,
    val unitSellPrice: Double,
    val unitCostPriceSnapshot: Double,
    val lineTotal: Double,
    val lineCost: Double,
)

@Entity(
    tableName = "client_payments",
    indices = [Index("clientId"), Index("dateKey"), Index("txCode", unique = true)],
)
data class ClientPaymentEntity(
    @PrimaryKey val id: String,
    val txCode: String,
    val clientId: String,
    val dateMillis: Long,
    val dateKey: String,
    val amount: Double,
    val method: String,
    val note: String = "",
    val isCancelled: Boolean = false,
    val autoForwardedToCompany: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "company_purchases",
    indices = [Index("categoryId"), Index("dateKey"), Index("txCode", unique = true)],
)
data class CompanyPurchaseEntity(
    @PrimaryKey val id: String,
    val txCode: String,
    val companyName: String,
    val dateMillis: Long,
    val dateKey: String,
    val categoryId: String,
    val categoryNameSnapshot: String,
    val sector: String,
    val quantity: Int,
    val unitBuyPrice: Double,
    val totalAmount: Double,
    val paidAmount: Double,
    val laborBill: Double = 0.0,
    val note: String = "",
    val isCancelled: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "company_payments",
    indices = [
        Index("dateKey"),
        Index("linkedPurchaseId"),
        Index("linkedClientPaymentId"),
        Index("txCode", unique = true),
    ],
)
data class CompanyPaymentEntity(
    @PrimaryKey val id: String,
    val txCode: String,
    val linkedPurchaseId: String? = null,
    val linkedClientPaymentId: String? = null,
    val dateMillis: Long,
    val dateKey: String,
    val amount: Double,
    val method: String,
    val note: String = "",
    val isCancelled: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "stock_adjustments",
    indices = [Index("categoryId"), Index("dateKey"), Index("txCode", unique = true)],
)
data class StockAdjustmentEntity(
    @PrimaryKey val id: String,
    val txCode: String,
    val categoryId: String,
    val categoryNameSnapshot: String,
    val dateMillis: Long,
    val dateKey: String,
    val quantityChange: Int,
    val reason: String,
    val estimatedLossValue: Double = 0.0,
    val isCancelled: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "expenses",
    indices = [Index("dateKey"), Index("txCode", unique = true)],
)
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val txCode: String,
    val dateMillis: Long,
    val dateKey: String,
    val category: String,
    val title: String,
    val amount: Double,
    val note: String = "",
    val isCancelled: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "audit_logs")
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val actionType: String,
    val entityType: String,
    val entityId: String,
    val summaryBn: String,
)

@Entity(tableName = "app_settings")
data class AppSettingEntity(
    @PrimaryKey val key: String,
    val value: String,
)

@Entity(tableName = "backup_snapshots")
data class BackupSnapshotEntity(
    @PrimaryKey val id: String,
    val fileName: String,
    val createdAt: Long,
    val sizeBytes: Long,
    val recordCount: Int,
    val checksumSha256: String,
    val storageType: String,
    val filePath: String,
)

object DefaultCategories {
    val all: List<EggCategoryEntity> = listOf(
        // A. সাধারণ ডিম
        EggCategoryEntity("reg_good", EggSector.REGULAR, "গুড", 10.0, 1, 200, 8.0),
        EggCategoryEntity("reg_mc", EggSector.REGULAR, "এমসি", 9.0, 2, 150, 7.5),
        EggCategoryEntity("reg_small", EggSector.REGULAR, "স্মল", 8.0, 3, 100, 6.5),
        EggCategoryEntity("reg_very_small", EggSector.REGULAR, "ভেরি স্মল", 7.0, 4, 100, 5.5),
        EggCategoryEntity("reg_big", EggSector.REGULAR, "বিগ", 11.0, 5, 100, 9.0),
        EggCategoryEntity("reg_crack", EggSector.REGULAR, "ক্রাক", 5.0, 6, 50, 3.5),
        // B. হ্যাচিং ডিম
        EggCategoryEntity("hat_big", EggSector.HATCHING, "বিগ ডিম", 15.0, 7, 100, 12.0),
        EggCategoryEntity("hat_medium", EggSector.HATCHING, "মিডিয়াম ডিম", 13.0, 8, 100, 10.5),
        EggCategoryEntity("hat_small", EggSector.HATCHING, "স্মল ডিম", 11.0, 9, 80, 9.0),
        EggCategoryEntity("hat_very_small", EggSector.HATCHING, "ভেরি স্মল ডিম", 9.5, 10, 60, 7.5),
        EggCategoryEntity("hat_crack", EggSector.HATCHING, "ক্রাক ডিম", 6.0, 11, 40, 4.0),
    )

    val defaultSettings: List<AppSettingEntity> = listOf(
        AppSettingEntity(SettingKeys.COMPANY_NAME, "মূল সরবরাহকারী কোম্পানি"),
        AppSettingEntity(SettingKeys.BUSINESS_NAME, "ডিম ব্যবসার হিসাব"),
        AppSettingEntity(SettingKeys.BUSINESS_PHONE, ""),
        AppSettingEntity(SettingKeys.BUSINESS_ADDRESS, ""),
        AppSettingEntity(SettingKeys.AUTO_BACKUP_ENABLED, "true"),
        AppSettingEntity(SettingKeys.LAST_BACKUP_TIME, "0"),
        AppSettingEntity(SettingKeys.LAST_BACKUP_FILE, ""),
        AppSettingEntity(SettingKeys.AUTO_FORWARD_TO_COMPANY, "true"),
    )
}

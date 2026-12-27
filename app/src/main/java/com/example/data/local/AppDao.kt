package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    // Categories
    @Query("SELECT * FROM egg_categories ORDER BY sortOrder ASC")
    fun observeCategories(): Flow<List<EggCategoryEntity>>

    @Query("SELECT * FROM egg_categories ORDER BY sortOrder ASC")
    suspend fun getCategoriesOnce(): List<EggCategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(categories: List<EggCategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategoriesIgnore(categories: List<EggCategoryEntity>)

    @Update
    suspend fun updateCategory(category: EggCategoryEntity)

    // Clients
    @Query("SELECT * FROM clients ORDER BY isArchived ASC, name COLLATE NOCASE ASC")
    fun observeClients(): Flow<List<ClientEntity>>

    @Query("SELECT * FROM clients")
    suspend fun getClientsOnce(): List<ClientEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertClient(client: ClientEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClients(clients: List<ClientEntity>)

    @Query("SELECT * FROM clients WHERE id = :id LIMIT 1")
    suspend fun getClientById(id: String): ClientEntity?

    // Sales & Sale Items
    @Query("SELECT * FROM sales ORDER BY dateKey DESC, createdAt DESC")
    fun observeSales(): Flow<List<SaleEntity>>

    @Query("SELECT * FROM sales")
    suspend fun getSalesOnce(): List<SaleEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSale(sale: SaleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replaceSales(sales: List<SaleEntity>)

    @Update
    suspend fun updateSale(sale: SaleEntity)

    @Query("SELECT * FROM sale_items ORDER BY id ASC")
    fun observeSaleItems(): Flow<List<SaleItemEntity>>

    @Query("SELECT * FROM sale_items")
    suspend fun getSaleItemsOnce(): List<SaleItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSaleItems(items: List<SaleItemEntity>)

    @Query("DELETE FROM sale_items WHERE saleId = :saleId")
    suspend fun deleteSaleItemsForSale(saleId: String)

    // Client Payments
    @Query("SELECT * FROM client_payments ORDER BY dateKey DESC, createdAt DESC")
    fun observeClientPayments(): Flow<List<ClientPaymentEntity>>

    @Query("SELECT * FROM client_payments")
    suspend fun getClientPaymentsOnce(): List<ClientPaymentEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertClientPayment(payment: ClientPaymentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replaceClientPayments(payments: List<ClientPaymentEntity>)

    @Update
    suspend fun updateClientPayment(payment: ClientPaymentEntity)

    @Query("SELECT * FROM client_payments WHERE clientId = :clientId AND isCancelled = 0 AND note LIKE :notePattern")
    suspend fun getActiveClientPaymentsByNotePattern(clientId: String, notePattern: String): List<ClientPaymentEntity>

    @Query("SELECT * FROM client_payments WHERE id = :id LIMIT 1")
    suspend fun getClientPaymentById(id: String): ClientPaymentEntity?

    // Company Purchases
    @Query("SELECT * FROM company_purchases ORDER BY dateKey DESC, createdAt DESC")
    fun observeCompanyPurchases(): Flow<List<CompanyPurchaseEntity>>

    @Query("SELECT * FROM company_purchases")
    suspend fun getCompanyPurchasesOnce(): List<CompanyPurchaseEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCompanyPurchase(purchase: CompanyPurchaseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replaceCompanyPurchases(purchases: List<CompanyPurchaseEntity>)

    @Update
    suspend fun updateCompanyPurchase(purchase: CompanyPurchaseEntity)

    @Query("SELECT * FROM company_purchases WHERE id = :id LIMIT 1")
    suspend fun getCompanyPurchaseById(id: String): CompanyPurchaseEntity?

    // Company Payments
    @Query("SELECT * FROM company_payments ORDER BY dateKey DESC, createdAt DESC")
    fun observeCompanyPayments(): Flow<List<CompanyPaymentEntity>>

    @Query("SELECT * FROM company_payments")
    suspend fun getCompanyPaymentsOnce(): List<CompanyPaymentEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCompanyPayment(payment: CompanyPaymentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replaceCompanyPayments(payments: List<CompanyPaymentEntity>)

    @Update
    suspend fun updateCompanyPayment(payment: CompanyPaymentEntity)

    @Query("SELECT * FROM company_payments WHERE linkedPurchaseId = :purchaseId LIMIT 1")
    suspend fun getLinkedCompanyPayment(purchaseId: String): CompanyPaymentEntity?

    @Query("SELECT * FROM company_payments WHERE linkedClientPaymentId = :clientPaymentId LIMIT 1")
    suspend fun getLinkedCompanyPaymentByClientPayment(clientPaymentId: String): CompanyPaymentEntity?

    // Stock Adjustments
    @Query("SELECT * FROM stock_adjustments ORDER BY dateKey DESC, createdAt DESC")
    fun observeStockAdjustments(): Flow<List<StockAdjustmentEntity>>

    @Query("SELECT * FROM stock_adjustments")
    suspend fun getStockAdjustmentsOnce(): List<StockAdjustmentEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertStockAdjustment(adjustment: StockAdjustmentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replaceStockAdjustments(adjustments: List<StockAdjustmentEntity>)

    @Update
    suspend fun updateStockAdjustment(adjustment: StockAdjustmentEntity)

    // Expenses
    @Query("SELECT * FROM expenses ORDER BY dateKey DESC, createdAt DESC")
    fun observeExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses")
    suspend fun getExpensesOnce(): List<ExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertExpense(expense: ExpenseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun replaceExpenses(expenses: List<ExpenseEntity>)

    @Update
    suspend fun updateExpense(expense: ExpenseEntity)

    // Audit Logs
    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC LIMIT 300")
    fun observeAuditLogs(): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC")
    suspend fun getAuditLogsOnce(): List<AuditLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(log: AuditLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLogs(logs: List<AuditLogEntity>)

    // Settings
    @Query("SELECT * FROM app_settings")
    fun observeSettings(): Flow<List<AppSettingEntity>>

    @Query("SELECT * FROM app_settings")
    suspend fun getSettingsOnce(): List<AppSettingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSetting(setting: AppSettingEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: List<AppSettingEntity>)

    // Backup Snapshots
    @Query("SELECT * FROM backup_snapshots ORDER BY createdAt DESC")
    fun observeBackupSnapshots(): Flow<List<BackupSnapshotEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBackupSnapshot(snapshot: BackupSnapshotEntity)

    @Query("DELETE FROM backup_snapshots WHERE id = :id")
    suspend fun deleteBackupSnapshotById(id: String)

    // Clear operations for full verified restore
    @Query("DELETE FROM sale_items")
    suspend fun clearSaleItems()

    @Query("DELETE FROM sales")
    suspend fun clearSales()

    @Query("DELETE FROM client_payments")
    suspend fun clearClientPayments()

    @Query("DELETE FROM company_payments")
    suspend fun clearCompanyPayments()

    @Query("DELETE FROM company_purchases")
    suspend fun clearCompanyPurchases()

    @Query("DELETE FROM stock_adjustments")
    suspend fun clearStockAdjustments()

    @Query("DELETE FROM expenses")
    suspend fun clearExpenses()

    @Query("DELETE FROM clients")
    suspend fun clearClients()

    @Query("DELETE FROM egg_categories")
    suspend fun clearCategories()

    @Query("DELETE FROM audit_logs")
    suspend fun clearAuditLogs()
}

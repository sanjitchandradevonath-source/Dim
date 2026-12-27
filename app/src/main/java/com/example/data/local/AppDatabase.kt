package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        EggCategoryEntity::class,
        ClientEntity::class,
        SaleEntity::class,
        SaleItemEntity::class,
        ClientPaymentEntity::class,
        CompanyPurchaseEntity::class,
        CompanyPaymentEntity::class,
        StockAdjustmentEntity::class,
        ExpenseEntity::class,
        AuditLogEntity::class,
        AppSettingEntity::class,
        BackupSnapshotEntity::class,
    ],
    version = 7,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao

    companion object {
        const val DB_NAME = "dim_byabsa_hisab.db"

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE client_payments ADD COLUMN autoForwardedToCompany INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE company_payments ADD COLUMN linkedClientPaymentId TEXT"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_company_payments_linkedClientPaymentId ON company_payments(linkedClientPaymentId)"
                )
                db.execSQL(
                    "INSERT OR IGNORE INTO app_settings (`key`, `value`) VALUES ('auto_forward_client_pay_to_company', 'true')"
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE egg_categories ADD COLUMN defaultBuyPrice REAL NOT NULL DEFAULT 0.0"
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE sales ADD COLUMN laborBill REAL NOT NULL DEFAULT 0.0"
                )
                db.execSQL(
                    "ALTER TABLE company_purchases ADD COLUMN laborBill REAL NOT NULL DEFAULT 0.0"
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "INSERT OR IGNORE INTO egg_categories (id, sector, nameBn, defaultSellPrice, sortOrder, lowStockThreshold, defaultBuyPrice) " +
                        "VALUES ('reg_very_small', 'REGULAR', 'ভেরি স্মল', 7.0, 4, 100, 5.5)"
                )
                db.execSQL("UPDATE egg_categories SET sortOrder = 5 WHERE id = 'reg_big'")
                db.execSQL("UPDATE egg_categories SET sortOrder = 6 WHERE id = 'reg_crack'")
                db.execSQL("UPDATE egg_categories SET sortOrder = 7 WHERE id = 'hat_big'")
                db.execSQL("UPDATE egg_categories SET sortOrder = 8 WHERE id = 'hat_medium'")
                db.execSQL("UPDATE egg_categories SET sortOrder = 9 WHERE id = 'hat_small'")
                db.execSQL("UPDATE egg_categories SET sortOrder = 10 WHERE id = 'hat_crack'")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "INSERT OR IGNORE INTO egg_categories (id, sector, nameBn, defaultSellPrice, sortOrder, lowStockThreshold, defaultBuyPrice) " +
                        "VALUES ('hat_very_small', 'HATCHING', 'ভেরি স্মল ডিম', 9.5, 10, 60, 7.5)"
                )
                db.execSQL("UPDATE egg_categories SET sortOrder = 11 WHERE id = 'hat_crack'")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE clients ADD COLUMN balanceAdjustment REAL NOT NULL DEFAULT 0.0"
                )
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DB_NAME,
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            CoroutineScope(Dispatchers.IO).launch {
                                val dao = getInstance(context).appDao()
                                dao.upsertCategories(DefaultCategories.all)
                                dao.upsertSettings(DefaultCategories.defaultSettings)
                            }
                        }

                        override fun onOpen(db: SupportSQLiteDatabase) {
                            super.onOpen(db)
                            CoroutineScope(Dispatchers.IO).launch {
                                val dao = getInstance(context).appDao()
                                dao.insertCategoriesIgnore(DefaultCategories.all)
                            }
                        }
                    })
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

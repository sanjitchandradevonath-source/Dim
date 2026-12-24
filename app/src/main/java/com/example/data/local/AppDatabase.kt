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
    version = 4,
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

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DB_NAME,
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            CoroutineScope(Dispatchers.IO).launch {
                                val dao = getInstance(context).appDao()
                                dao.upsertCategories(DefaultCategories.all)
                                dao.upsertSettings(DefaultCategories.defaultSettings)
                            }
                        }
                    })
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

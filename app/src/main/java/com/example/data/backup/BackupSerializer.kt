package com.example.data.backup

import com.example.data.local.AppSettingEntity
import com.example.data.local.AuditLogEntity
import com.example.data.local.ClientEntity
import com.example.data.local.ClientPaymentEntity
import com.example.data.local.CompanyPaymentEntity
import com.example.data.local.CompanyPurchaseEntity
import com.example.data.local.EggCategoryEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SaleItemEntity
import com.example.data.local.StockAdjustmentEntity
import com.example.data.model.RawLedgerData
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

data class ParsedBackup(
    val version: Int,
    val exportedAt: Long,
    val appName: String,
    val recordCount: Int,
    val checksumSha256: String,
    val categories: List<EggCategoryEntity>,
    val clients: List<ClientEntity>,
    val sales: List<SaleEntity>,
    val saleItems: List<SaleItemEntity>,
    val clientPayments: List<ClientPaymentEntity>,
    val companyPurchases: List<CompanyPurchaseEntity>,
    val companyPayments: List<CompanyPaymentEntity>,
    val stockAdjustments: List<StockAdjustmentEntity>,
    val expenses: List<ExpenseEntity>,
    val auditLogs: List<AuditLogEntity>,
    val settings: List<AppSettingEntity>,
)

object BackupSerializer {
    private const val BACKUP_FORMAT_VERSION = 1
    private const val APP_TAG = "dim-byabsa-hisab"

    fun sha256(content: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(content.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun serialize(raw: RawLedgerData, exportedAt: Long = System.currentTimeMillis()): Pair<String, String> {
        val payload = JSONObject().apply {
            put("categories", JSONArray().apply {
                raw.categories.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("sector", c.sector)
                        put("nameBn", c.nameBn)
                        put("defaultSellPrice", c.defaultSellPrice)
                        put("defaultBuyPrice", c.defaultBuyPrice)
                        put("sortOrder", c.sortOrder)
                        put("lowStockThreshold", c.lowStockThreshold)
                    })
                }
            })
            put("clients", JSONArray().apply {
                raw.clients.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("name", c.name)
                        put("phone", c.phone)
                        put("address", c.address)
                        put("isArchived", c.isArchived)
                        put("balanceAdjustment", c.balanceAdjustment)
                        put("createdAt", c.createdAt)
                        put("updatedAt", c.updatedAt)
                    })
                }
            })
            put("sales", JSONArray().apply {
                raw.sales.forEach { s ->
                    put(JSONObject().apply {
                        put("id", s.id)
                        put("txCode", s.txCode)
                        put("clientId", s.clientId)
                        put("dateMillis", s.dateMillis)
                        put("dateKey", s.dateKey)
                        put("sector", s.sector)
                        put("totalAmount", s.totalAmount)
                        put("totalCostAmount", s.totalCostAmount)
                        put("laborBill", s.laborBill)
                        put("note", s.note)
                        put("isCancelled", s.isCancelled)
                        put("createdAt", s.createdAt)
                        put("updatedAt", s.updatedAt)
                    })
                }
            })
            put("saleItems", JSONArray().apply {
                raw.saleItems.forEach { i ->
                    put(JSONObject().apply {
                        put("id", i.id)
                        put("saleId", i.saleId)
                        put("categoryId", i.categoryId)
                        put("categoryNameSnapshot", i.categoryNameSnapshot)
                        put("quantity", i.quantity)
                        put("unitSellPrice", i.unitSellPrice)
                        put("unitCostPriceSnapshot", i.unitCostPriceSnapshot)
                        put("lineTotal", i.lineTotal)
                        put("lineCost", i.lineCost)
                    })
                }
            })
            put("clientPayments", JSONArray().apply {
                raw.clientPayments.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id)
                        put("txCode", p.txCode)
                        put("clientId", p.clientId)
                        put("dateMillis", p.dateMillis)
                        put("dateKey", p.dateKey)
                        put("amount", p.amount)
                        put("method", p.method)
                        put("note", p.note)
                        put("isCancelled", p.isCancelled)
                        put("autoForwardedToCompany", p.autoForwardedToCompany)
                        put("createdAt", p.createdAt)
                    })
                }
            })
            put("companyPurchases", JSONArray().apply {
                raw.companyPurchases.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id)
                        put("txCode", p.txCode)
                        put("companyName", p.companyName)
                        put("dateMillis", p.dateMillis)
                        put("dateKey", p.dateKey)
                        put("categoryId", p.categoryId)
                        put("categoryNameSnapshot", p.categoryNameSnapshot)
                        put("sector", p.sector)
                        put("quantity", p.quantity)
                        put("unitBuyPrice", p.unitBuyPrice)
                        put("totalAmount", p.totalAmount)
                        put("paidAmount", p.paidAmount)
                        put("laborBill", p.laborBill)
                        put("note", p.note)
                        put("isCancelled", p.isCancelled)
                        put("createdAt", p.createdAt)
                    })
                }
            })
            put("companyPayments", JSONArray().apply {
                raw.companyPayments.forEach { p ->
                    put(JSONObject().apply {
                        put("id", p.id)
                        put("txCode", p.txCode)
                        put("linkedPurchaseId", p.linkedPurchaseId ?: JSONObject.NULL)
                        put("linkedClientPaymentId", p.linkedClientPaymentId ?: JSONObject.NULL)
                        put("dateMillis", p.dateMillis)
                        put("dateKey", p.dateKey)
                        put("amount", p.amount)
                        put("method", p.method)
                        put("note", p.note)
                        put("isCancelled", p.isCancelled)
                        put("createdAt", p.createdAt)
                    })
                }
            })
            put("stockAdjustments", JSONArray().apply {
                raw.stockAdjustments.forEach { a ->
                    put(JSONObject().apply {
                        put("id", a.id)
                        put("txCode", a.txCode)
                        put("categoryId", a.categoryId)
                        put("categoryNameSnapshot", a.categoryNameSnapshot)
                        put("dateMillis", a.dateMillis)
                        put("dateKey", a.dateKey)
                        put("quantityChange", a.quantityChange)
                        put("reason", a.reason)
                        put("estimatedLossValue", a.estimatedLossValue)
                        put("isCancelled", a.isCancelled)
                        put("createdAt", a.createdAt)
                    })
                }
            })
            put("expenses", JSONArray().apply {
                raw.expenses.forEach { e ->
                    put(JSONObject().apply {
                        put("id", e.id)
                        put("txCode", e.txCode)
                        put("dateMillis", e.dateMillis)
                        put("dateKey", e.dateKey)
                        put("category", e.category)
                        put("title", e.title)
                        put("amount", e.amount)
                        put("note", e.note)
                        put("isCancelled", e.isCancelled)
                        put("createdAt", e.createdAt)
                    })
                }
            })
            put("auditLogs", JSONArray().apply {
                raw.auditLogs.take(300).forEach { l ->
                    put(JSONObject().apply {
                        put("timestamp", l.timestamp)
                        put("actionType", l.actionType)
                        put("entityType", l.entityType)
                        put("entityId", l.entityId)
                        put("summaryBn", l.summaryBn)
                    })
                }
            })
            put("settings", JSONArray().apply {
                raw.settings.forEach { (k, v) ->
                    put(JSONObject().apply {
                        put("key", k)
                        put("value", v)
                    })
                }
            })
        }

        val payloadString = payload.toString()
        val checksum = sha256(payloadString)
        val recordCount = raw.clients.size + raw.sales.size + raw.clientPayments.size +
            raw.companyPurchases.size + raw.companyPayments.size + raw.stockAdjustments.size + raw.expenses.size

        val root = JSONObject().apply {
            put("app", APP_TAG)
            put("version", BACKUP_FORMAT_VERSION)
            put("exportedAt", exportedAt)
            put("recordCount", recordCount)
            put("checksumSha256", checksum)
            put("payloadJson", payloadString)
        }
        return root.toString() to checksum
    }

    /** Parses and cryptographically verifies SHA-256 checksum of backup JSON. */
    fun parseAndVerify(jsonText: String): Result<ParsedBackup> = runCatching {
        val root = JSONObject(jsonText)
        val app = root.optString("app")
        require(app == APP_TAG) { "এটি বৈধ ডিম ব্যবসার হিসাব ব্যাকআপ ফাইল নয়।" }
        val version = root.getInt("version")
        require(version in 1..BACKUP_FORMAT_VERSION) { "ব্যাকআপ ফাইলের সংস্করণ সমর্থিত নয়।" }
        val exportedAt = root.getLong("exportedAt")
        val checksum = root.getString("checksumSha256")
        val payloadJson = root.getString("payloadJson")
        val actualChecksum = sha256(payloadJson)
        require(checksum == actualChecksum) { "ব্যাকআপ ফাইলটি ক্ষতিগ্রস্ত বা পরিবর্তিত হয়েছে (Checksum মেলেনি)।" }

        val p = JSONObject(payloadJson)
        val categories = p.getJSONArray("categories").mapObjects { o ->
            EggCategoryEntity(
                id = o.getString("id"),
                sector = o.getString("sector"),
                nameBn = o.getString("nameBn"),
                defaultSellPrice = o.getDouble("defaultSellPrice"),
                sortOrder = o.getInt("sortOrder"),
                lowStockThreshold = o.optInt("lowStockThreshold", 100),
                defaultBuyPrice = o.optDouble("defaultBuyPrice", 0.0),
            )
        }
        require(categories.isNotEmpty()) { "ব্যাকআপে কোনো ডিমের ক্যাটাগরি পাওয়া যায়নি।" }

        val clients = p.getJSONArray("clients").mapObjects { o ->
            ClientEntity(
                id = o.getString("id"),
                name = o.getString("name"),
                phone = o.optString("phone"),
                address = o.optString("address"),
                isArchived = o.optBoolean("isArchived", false),
                balanceAdjustment = o.optDouble("balanceAdjustment", 0.0),
                createdAt = o.optLong("createdAt"),
                updatedAt = o.optLong("updatedAt"),
            )
        }
        val sales = p.getJSONArray("sales").mapObjects { o ->
            SaleEntity(
                id = o.getString("id"),
                txCode = o.getString("txCode"),
                clientId = o.getString("clientId"),
                dateMillis = o.getLong("dateMillis"),
                dateKey = o.getString("dateKey"),
                sector = o.getString("sector"),
                totalAmount = o.getDouble("totalAmount"),
                totalCostAmount = o.getDouble("totalCostAmount"),
                laborBill = o.optDouble("laborBill", 0.0),
                note = o.optString("note"),
                isCancelled = o.optBoolean("isCancelled", false),
                createdAt = o.optLong("createdAt"),
                updatedAt = o.optLong("updatedAt"),
            )
        }
        val saleItems = p.getJSONArray("saleItems").mapObjects { o ->
            SaleItemEntity(
                id = o.optLong("id", 0L),
                saleId = o.getString("saleId"),
                categoryId = o.getString("categoryId"),
                categoryNameSnapshot = o.getString("categoryNameSnapshot"),
                quantity = o.getInt("quantity"),
                unitSellPrice = o.getDouble("unitSellPrice"),
                unitCostPriceSnapshot = o.getDouble("unitCostPriceSnapshot"),
                lineTotal = o.getDouble("lineTotal"),
                lineCost = o.getDouble("lineCost"),
            )
        }
        val clientPayments = p.getJSONArray("clientPayments").mapObjects { o ->
            ClientPaymentEntity(
                id = o.getString("id"),
                txCode = o.getString("txCode"),
                clientId = o.getString("clientId"),
                dateMillis = o.getLong("dateMillis"),
                dateKey = o.getString("dateKey"),
                amount = o.getDouble("amount"),
                method = o.getString("method"),
                note = o.optString("note"),
                isCancelled = o.optBoolean("isCancelled", false),
                autoForwardedToCompany = o.optBoolean("autoForwardedToCompany", false),
                createdAt = o.optLong("createdAt"),
            )
        }
        val companyPurchases = p.getJSONArray("companyPurchases").mapObjects { o ->
            CompanyPurchaseEntity(
                id = o.getString("id"),
                txCode = o.getString("txCode"),
                companyName = o.getString("companyName"),
                dateMillis = o.getLong("dateMillis"),
                dateKey = o.getString("dateKey"),
                categoryId = o.getString("categoryId"),
                categoryNameSnapshot = o.getString("categoryNameSnapshot"),
                sector = o.getString("sector"),
                quantity = o.getInt("quantity"),
                unitBuyPrice = o.getDouble("unitBuyPrice"),
                totalAmount = o.getDouble("totalAmount"),
                paidAmount = o.getDouble("paidAmount"),
                laborBill = o.optDouble("laborBill", 0.0),
                note = o.optString("note"),
                isCancelled = o.optBoolean("isCancelled", false),
                createdAt = o.optLong("createdAt"),
            )
        }
        val companyPayments = p.getJSONArray("companyPayments").mapObjects { o ->
            val linked = if (o.isNull("linkedPurchaseId")) null else o.optString("linkedPurchaseId").takeIf { it.isNotBlank() }
            val linkedClientPay = if (o.isNull("linkedClientPaymentId")) null else o.optString("linkedClientPaymentId").takeIf { it.isNotBlank() }
            CompanyPaymentEntity(
                id = o.getString("id"),
                txCode = o.getString("txCode"),
                linkedPurchaseId = linked,
                linkedClientPaymentId = linkedClientPay,
                dateMillis = o.getLong("dateMillis"),
                dateKey = o.getString("dateKey"),
                amount = o.getDouble("amount"),
                method = o.getString("method"),
                note = o.optString("note"),
                isCancelled = o.optBoolean("isCancelled", false),
                createdAt = o.optLong("createdAt"),
            )
        }
        val stockAdjustments = p.getJSONArray("stockAdjustments").mapObjects { o ->
            StockAdjustmentEntity(
                id = o.getString("id"),
                txCode = o.getString("txCode"),
                categoryId = o.getString("categoryId"),
                categoryNameSnapshot = o.getString("categoryNameSnapshot"),
                dateMillis = o.getLong("dateMillis"),
                dateKey = o.getString("dateKey"),
                quantityChange = o.getInt("quantityChange"),
                reason = o.optString("reason"),
                estimatedLossValue = o.optDouble("estimatedLossValue", 0.0),
                isCancelled = o.optBoolean("isCancelled", false),
                createdAt = o.optLong("createdAt"),
            )
        }
        val expenses = p.getJSONArray("expenses").mapObjects { o ->
            ExpenseEntity(
                id = o.getString("id"),
                txCode = o.getString("txCode"),
                dateMillis = o.getLong("dateMillis"),
                dateKey = o.getString("dateKey"),
                category = o.getString("category"),
                title = o.getString("title"),
                amount = o.getDouble("amount"),
                note = o.optString("note"),
                isCancelled = o.optBoolean("isCancelled", false),
                createdAt = o.optLong("createdAt"),
            )
        }
        val auditLogs = p.optJSONArray("auditLogs")?.mapObjects { o ->
            AuditLogEntity(
                timestamp = o.optLong("timestamp"),
                actionType = o.optString("actionType"),
                entityType = o.optString("entityType"),
                entityId = o.optString("entityId"),
                summaryBn = o.optString("summaryBn"),
            )
        }.orEmpty()
        val settings = p.optJSONArray("settings")?.mapObjects { o ->
            AppSettingEntity(
                key = o.getString("key"),
                value = o.optString("value"),
            )
        }.orEmpty()

        val recordCount = clients.size + sales.size + clientPayments.size +
            companyPurchases.size + companyPayments.size + stockAdjustments.size + expenses.size

        ParsedBackup(
            version = version,
            exportedAt = exportedAt,
            appName = app,
            recordCount = recordCount,
            checksumSha256 = checksum,
            categories = categories,
            clients = clients,
            sales = sales,
            saleItems = saleItems,
            clientPayments = clientPayments,
            companyPurchases = companyPurchases,
            companyPayments = companyPayments,
            stockAdjustments = stockAdjustments,
            expenses = expenses,
            auditLogs = auditLogs,
            settings = settings,
        )
    }

    private inline fun <T> JSONArray.mapObjects(transform: (JSONObject) -> T): List<T> {
        val list = ArrayList<T>(length())
        for (i in 0 until length()) {
            list.add(transform(getJSONObject(i)))
        }
        return list
    }
}

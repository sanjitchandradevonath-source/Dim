package com.example.data.repository

import android.content.Context
import androidx.room.withTransaction
import com.example.data.backup.BackupSerializer
import com.example.data.backup.ParsedBackup
import com.example.data.engine.BusinessCalculator
import com.example.data.local.AppDatabase
import com.example.data.local.AppSettingEntity
import com.example.data.local.AuditLogEntity
import com.example.data.local.BackupSnapshotEntity
import com.example.data.local.ClientEntity
import com.example.data.local.ClientPaymentEntity
import com.example.data.local.CompanyPaymentEntity
import com.example.data.local.CompanyPurchaseEntity
import com.example.data.local.DefaultCategories
import com.example.data.local.EggCategoryEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SaleItemEntity
import com.example.data.local.SettingKeys
import com.example.data.local.StockAdjustmentEntity
import com.example.data.model.ComputedLedgerState
import com.example.data.model.RawLedgerData
import com.example.data.model.SaleWithItems
import com.example.util.BanglaFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class SaleLineInput(
    val categoryId: String,
    val categoryNameSnapshot: String,
    val quantity: Int,
    val unitSellPrice: Double,
)

data class PurchaseLineInput(
    val category: EggCategoryEntity,
    val quantity: Int,
    val unitBuyPrice: Double,
)

class LedgerRepository(
    private val context: Context,
    private val db: AppDatabase,
) {
    private val dao = db.appDao()
    private val backupDir: File by lazy {
        File(context.filesDir, "backups").apply { if (!exists()) mkdirs() }
    }

    /** Reactive stream of the entire raw ledger database. */
    val rawLedgerFlow: Flow<RawLedgerData> = combine(
        combine(
            dao.observeCategories(),
            dao.observeClients(),
            dao.observeSales(),
            dao.observeSaleItems(),
        ) { cats, clients, sales, saleItems ->
            QuadCore(cats, clients, sales, saleItems)
        },
        combine(
            dao.observeClientPayments(),
            dao.observeCompanyPurchases(),
            dao.observeCompanyPayments(),
            dao.observeStockAdjustments(),
        ) { clientPays, purchases, compPays, adjs ->
            QuadTx(clientPays, purchases, compPays, adjs)
        },
        combine(
            dao.observeExpenses(),
            dao.observeAuditLogs(),
            dao.observeSettings(),
            dao.observeBackupSnapshots(),
        ) { expenses, logs, settings, snapshots ->
            QuadMeta(expenses, logs, settings, snapshots)
        },
    ) { core, tx, meta ->
        RawLedgerData(
            categories = core.cats,
            clients = core.clients,
            sales = core.sales,
            saleItems = core.saleItems,
            clientPayments = tx.clientPays,
            companyPurchases = tx.purchases,
            companyPayments = tx.compPays,
            stockAdjustments = tx.adjs,
            expenses = meta.expenses,
            auditLogs = meta.logs,
            settings = meta.settings.associate { it.key to it.value },
            backupSnapshots = meta.snapshots,
        )
    }.flowOn(Dispatchers.Default)

    /** Reactive computed state using the Moving Weighted Average Cost engine. */
    val ledgerStateFlow: Flow<ComputedLedgerState> = rawLedgerFlow
        .map { raw -> BusinessCalculator.compute(raw) }
        .flowOn(Dispatchers.Default)

    suspend fun getRawSnapshotOnce(): RawLedgerData = withContext(Dispatchers.IO) {
        RawLedgerData(
            categories = dao.getCategoriesOnce(),
            clients = dao.getClientsOnce(),
            sales = dao.getSalesOnce(),
            saleItems = dao.getSaleItemsOnce(),
            clientPayments = dao.getClientPaymentsOnce(),
            companyPurchases = dao.getCompanyPurchasesOnce(),
            companyPayments = dao.getCompanyPaymentsOnce(),
            stockAdjustments = dao.getStockAdjustmentsOnce(),
            expenses = dao.getExpensesOnce(),
            auditLogs = dao.getAuditLogsOnce(),
            settings = dao.getSettingsOnce().associate { it.key to it.value },
        )
    }

    // --- Categories / Prices ---
    suspend fun updateCategoryPrice(
        category: EggCategoryEntity,
        newSellPrice: Double,
        newBuyPrice: Double? = null,
        newLowThreshold: Int? = null,
    ) {
        require(newSellPrice >= 0.0) { "বিক্রয়মূল্য ঋণাত্মক হতে পারবে না।" }
        val resolvedBuy = newBuyPrice ?: category.defaultBuyPrice
        require(resolvedBuy >= 0.0) { "ক্রয়মূল্য ঋণাত্মক হতে পারবে না।" }
        db.withTransaction {
            val updated = category.copy(
                defaultSellPrice = newSellPrice,
                defaultBuyPrice = resolvedBuy,
                lowStockThreshold = newLowThreshold ?: category.lowStockThreshold,
            )
            dao.updateCategory(updated)
            logAudit(
                actionType = "PRICE_CHANGE",
                entityType = "CATEGORY",
                entityId = category.id,
                summaryBn = "${category.nameBn} ডিম: ক্রয়মূল্য ${BanglaFormat.formatUnitPrice(resolvedBuy)}, বিক্রয়মূল্য ${BanglaFormat.formatUnitPrice(newSellPrice)}",
            )
        }
    }

    // --- Clients ---
    suspend fun addClient(name: String, phone: String, address: String): ClientEntity {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "ক্লায়েন্টের নাম লিখুন।" }
        val now = System.currentTimeMillis()
        val client = ClientEntity(
            id = "CL-${UUID.randomUUID()}",
            name = cleanName,
            phone = phone.trim(),
            address = address.trim(),
            isArchived = false,
            createdAt = now,
            updatedAt = now,
        )
        db.withTransaction {
            dao.upsertClient(client)
            logAudit("CLIENT_ADD", "CLIENT", client.id, "নতুন ক্লায়েন্ট যোগ: $cleanName")
        }
        return client
    }

    suspend fun updateClient(client: ClientEntity, newName: String, newPhone: String, newAddress: String) {
        val cleanName = newName.trim()
        require(cleanName.isNotEmpty()) { "ক্লায়েন্টের নাম খালি রাখা যাবে না।" }
        val updated = client.copy(
            name = cleanName,
            phone = newPhone.trim(),
            address = newAddress.trim(),
            updatedAt = System.currentTimeMillis(),
        )
        db.withTransaction {
            dao.upsertClient(updated)
            val detail = if (client.name != cleanName) {
                "ক্লায়েন্টের নাম পরিবর্তন: ${client.name} → $cleanName"
            } else {
                "ক্লায়েন্ট তথ্য আপডেট: $cleanName"
            }
            logAudit("CLIENT_EDIT", "CLIENT", client.id, detail)
        }
    }

    suspend fun toggleClientArchive(client: ClientEntity, archive: Boolean) {
        db.withTransaction {
            dao.upsertClient(client.copy(isArchived = archive, updatedAt = System.currentTimeMillis()))
            val statusBn = if (archive) "আর্কাইভ" else "পুনরায় সক্রিয়"
            logAudit("CLIENT_ARCHIVE", "CLIENT", client.id, "${client.name} ক্লায়েন্ট $statusBn করা হয়েছে")
        }
    }

    suspend fun updateClientBalanceAdjustment(
        client: ClientEntity,
        newAdjustment: Double,
        summaryLabelBn: String,
    ) {
        val cleanAdj = if (kotlin.math.abs(newAdjustment) < 0.01) 0.0 else newAdjustment
        db.withTransaction {
            dao.upsertClient(
                client.copy(
                    balanceAdjustment = cleanAdj,
                    updatedAt = System.currentTimeMillis(),
                )
            )
            logAudit(
                "CLIENT_BALANCE_EDIT",
                "CLIENT",
                client.id,
                "${client.name}-এর বকেয়া/অগ্রিম সমন্বয়: $summaryLabelBn",
            )
        }
    }

    // --- Sales (Historical unit price snapshot is immutable!) ---
    suspend fun addSale(
        clientId: String,
        dateKey: String,
        sector: String,
        lines: List<SaleLineInput>,
        laborBill: Double = 0.0,
        paidNow: Double = 0.0,
        paymentMethod: String = "CASH",
        forwardToCompany: Boolean = false,
        note: String,
        idempotencyId: String,
    ): SaleWithItems {
        val validLines = lines.filter { it.quantity > 0 }
        require(validLines.isNotEmpty()) { "অন্তত একটি ডিমের পরিমাণ লিখুন।" }
        require(laborBill >= 0.0) { "লেবার বিল ঋণাত্মক হতে পারবে না।" }
        require(paidNow >= 0.0) { "জমার পরিমাণ ঋণাত্মক হতে পারবে না।" }
        val client = dao.getClientById(clientId) ?: error("ক্লায়েন্ট পাওয়া যায়নি।")

        val raw = getRawSnapshotOnce()
        val computed = BusinessCalculator.compute(raw)
        val eggTotal = validLines.sumOf { it.quantity * it.unitSellPrice }
        val totalAmount = eggTotal + laborBill
        val totalCost = validLines.sumOf { line ->
            val avgCost = computed.categoryStateById(line.categoryId)?.weightedAvgBuyPrice ?: 0.0
            line.quantity * avgCost
        }
        val now = System.currentTimeMillis()
        val dateMillis = BanglaFormat.millisFromDateKey(dateKey)
        val sale = SaleEntity(
            id = idempotencyId,
            txCode = BanglaFormat.generateTxCode("SL", dateKey),
            clientId = clientId,
            dateMillis = dateMillis,
            dateKey = dateKey,
            sector = sector,
            totalAmount = totalAmount,
            totalCostAmount = totalCost,
            laborBill = laborBill,
            note = note.trim(),
            isCancelled = false,
            createdAt = now,
            updatedAt = now,
        )
        val saleItems = validLines.map { line ->
            val avgCost = computed.categoryStateById(line.categoryId)?.weightedAvgBuyPrice ?: 0.0
            SaleItemEntity(
                saleId = sale.id,
                categoryId = line.categoryId,
                categoryNameSnapshot = line.categoryNameSnapshot,
                quantity = line.quantity,
                unitSellPrice = line.unitSellPrice,
                unitCostPriceSnapshot = avgCost,
                lineTotal = line.quantity * line.unitSellPrice,
                lineCost = line.quantity * avgCost,
            )
        }

        db.withTransaction {
            dao.insertSale(sale)
            dao.insertSaleItems(saleItems)
            if (paidNow > 0.0) {
                val payment = ClientPaymentEntity(
                    id = "PM-${UUID.randomUUID()}",
                    txCode = BanglaFormat.generateTxCode("PM", dateKey),
                    clientId = clientId,
                    dateMillis = dateMillis,
                    dateKey = dateKey,
                    amount = paidNow,
                    method = paymentMethod,
                    note = "বিক্রির সাথে জমা (${sale.txCode})" + if (note.isNotBlank()) " — ${note.trim()}" else "",
                    isCancelled = false,
                    autoForwardedToCompany = forwardToCompany,
                    createdAt = now + 1,
                )
                dao.insertClientPayment(payment)
                if (forwardToCompany) {
                    dao.insertCompanyPayment(
                        CompanyPaymentEntity(
                            id = "KP-${UUID.randomUUID()}",
                            txCode = BanglaFormat.generateTxCode("KP", dateKey),
                            linkedPurchaseId = null,
                            linkedClientPaymentId = payment.id,
                            dateMillis = dateMillis,
                            dateKey = dateKey,
                            amount = paidNow,
                            method = paymentMethod,
                            note = "${client.name} থেকে বিক্রির সাথে সরাসরি কোম্পানিতে জমা (${payment.txCode})",
                            isCancelled = false,
                            createdAt = now + 1,
                        )
                    )
                }
            }
            val laborPart = if (laborBill > 0.0) ", লেবার বিল ${BanglaFormat.formatTaka(laborBill)}" else ""
            val payPart = if (paidNow > 0.0) ", জমা ${BanglaFormat.formatTaka(paidNow)}" else ", বাকি"
            logAudit(
                "SALE_ADD",
                "SALE",
                sale.id,
                "বিক্রি এন্ট্রি (${sale.txCode}): ${client.name}, মোট ${BanglaFormat.formatTaka(totalAmount)}$laborPart$payPart",
            )
        }
        return SaleWithItems(
            sale = sale,
            clientName = client.name,
            items = saleItems,
            calculatedCost = totalCost,
            calculatedProfit = eggTotal - totalCost,
            paidAtSale = paidNow,
            paymentMethodAtSale = if (paidNow > 0.0) paymentMethod else null,
        )
    }

    suspend fun updateSale(
        existingSale: SaleEntity,
        newClientId: String,
        newDateKey: String,
        newSector: String,
        newLines: List<SaleLineInput>,
        newLaborBill: Double,
        newPaidNow: Double,
        newPaymentMethod: String,
        newForwardToCompany: Boolean,
        newNote: String,
    ): SaleWithItems {
        require(!existingSale.isCancelled) { "বাতিল করা স্লিপ এডিট করা যাবে না।" }
        val validLines = newLines.filter { it.quantity > 0 }
        require(validLines.isNotEmpty()) { "অন্তত একটি ডিমের পরিমাণ লিখুন।" }
        validLines.forEach {
            require(it.unitSellPrice >= 0.0) { "${it.categoryNameSnapshot} ডিমের দর ঋণাত্মক হতে পারবে না।" }
        }
        require(newLaborBill >= 0.0) { "লেবার বিল ঋণাত্মক হতে পারবে না।" }
        require(newPaidNow >= 0.0) { "জমার পরিমাণ ঋণাত্মক হতে পারবে না।" }
        val client = dao.getClientById(newClientId) ?: error("ক্লায়েন্ট পাওয়া যায়নি।")

        val raw = getRawSnapshotOnce()
        val computed = BusinessCalculator.compute(raw)
        val eggTotal = validLines.sumOf { it.quantity * it.unitSellPrice }
        val totalAmount = eggTotal + newLaborBill
        val totalCost = validLines.sumOf { line ->
            val avgCost = computed.categoryStateById(line.categoryId)?.weightedAvgBuyPrice ?: 0.0
            line.quantity * avgCost
        }
        val dateMillis = BanglaFormat.millisFromDateKey(newDateKey)
        val now = System.currentTimeMillis()
        val cleanNote = newNote.trim()

        val updatedSale = existingSale.copy(
            clientId = newClientId,
            dateMillis = dateMillis,
            dateKey = newDateKey,
            sector = newSector,
            totalAmount = totalAmount,
            totalCostAmount = totalCost,
            laborBill = newLaborBill,
            note = cleanNote,
            updatedAt = now,
        )
        val updatedItems = validLines.map { line ->
            val avgCost = computed.categoryStateById(line.categoryId)?.weightedAvgBuyPrice ?: 0.0
            SaleItemEntity(
                saleId = existingSale.id,
                categoryId = line.categoryId,
                categoryNameSnapshot = line.categoryNameSnapshot,
                quantity = line.quantity,
                unitSellPrice = line.unitSellPrice,
                unitCostPriceSnapshot = avgCost,
                lineTotal = line.quantity * line.unitSellPrice,
                lineCost = line.quantity * avgCost,
            )
        }

        db.withTransaction {
            dao.updateSale(updatedSale)
            dao.deleteSaleItemsForSale(existingSale.id)
            dao.insertSaleItems(updatedItems)

            val linkedPayments = dao.getActiveClientPaymentsByNotePattern(
                clientId = existingSale.clientId,
                notePattern = "%বিক্রির সাথে জমা (${existingSale.txCode})%",
            )
            val paymentNote = "বিক্রির সাথে জমা (${existingSale.txCode})" +
                if (cleanNote.isNotBlank()) " — $cleanNote" else ""

            if (newPaidNow > 0.0) {
                val primary = linkedPayments.firstOrNull()
                if (primary != null) {
                    val updatedPay = primary.copy(
                        clientId = newClientId,
                        dateMillis = dateMillis,
                        dateKey = newDateKey,
                        amount = newPaidNow,
                        method = newPaymentMethod,
                        note = paymentNote,
                        autoForwardedToCompany = newForwardToCompany,
                    )
                    dao.updateClientPayment(updatedPay)
                    // Cancel any duplicate linked payments if ever present
                    linkedPayments.drop(1).forEach { dup ->
                        dao.updateClientPayment(dup.copy(isCancelled = true))
                        dao.getLinkedCompanyPaymentByClientPayment(dup.id)?.let { cp ->
                            if (!cp.isCancelled) dao.updateCompanyPayment(cp.copy(isCancelled = true))
                        }
                    }
                    // Sync linked company payment
                    val existingComp = dao.getLinkedCompanyPaymentByClientPayment(primary.id)
                    if (newForwardToCompany) {
                        if (existingComp != null) {
                            dao.updateCompanyPayment(
                                existingComp.copy(
                                    dateMillis = dateMillis,
                                    dateKey = newDateKey,
                                    amount = newPaidNow,
                                    method = newPaymentMethod,
                                    note = "${client.name} থেকে বিক্রির সাথে সরাসরি কোম্পানিতে জমা (${primary.txCode})",
                                    isCancelled = false,
                                )
                            )
                        } else {
                            dao.insertCompanyPayment(
                                CompanyPaymentEntity(
                                    id = "KP-${UUID.randomUUID()}",
                                    txCode = BanglaFormat.generateTxCode("KP", newDateKey),
                                    linkedPurchaseId = null,
                                    linkedClientPaymentId = primary.id,
                                    dateMillis = dateMillis,
                                    dateKey = newDateKey,
                                    amount = newPaidNow,
                                    method = newPaymentMethod,
                                    note = "${client.name} থেকে বিক্রির সাথে সরাসরি কোম্পানিতে জমা (${primary.txCode})",
                                    isCancelled = false,
                                    createdAt = now,
                                )
                            )
                        }
                    } else if (existingComp != null && !existingComp.isCancelled) {
                        dao.updateCompanyPayment(existingComp.copy(isCancelled = true))
                    }
                } else {
                    val createdPay = ClientPaymentEntity(
                        id = "PM-${UUID.randomUUID()}",
                        txCode = BanglaFormat.generateTxCode("PM", newDateKey),
                        clientId = newClientId,
                        dateMillis = dateMillis,
                        dateKey = newDateKey,
                        amount = newPaidNow,
                        method = newPaymentMethod,
                        note = paymentNote,
                        isCancelled = false,
                        autoForwardedToCompany = newForwardToCompany,
                        createdAt = now + 1,
                    )
                    dao.insertClientPayment(createdPay)
                    if (newForwardToCompany) {
                        dao.insertCompanyPayment(
                            CompanyPaymentEntity(
                                id = "KP-${UUID.randomUUID()}",
                                txCode = BanglaFormat.generateTxCode("KP", newDateKey),
                                linkedPurchaseId = null,
                                linkedClientPaymentId = createdPay.id,
                                dateMillis = dateMillis,
                                dateKey = newDateKey,
                                amount = newPaidNow,
                                method = newPaymentMethod,
                                note = "${client.name} থেকে বিক্রির সাথে সরাসরি কোম্পানিতে জমা (${createdPay.txCode})",
                                isCancelled = false,
                                createdAt = now + 1,
                            )
                        )
                    }
                }
            } else {
                linkedPayments.forEach { pay ->
                    dao.updateClientPayment(pay.copy(isCancelled = true))
                    dao.getLinkedCompanyPaymentByClientPayment(pay.id)?.let { cp ->
                        if (!cp.isCancelled) dao.updateCompanyPayment(cp.copy(isCancelled = true))
                    }
                }
            }

            logAudit(
                "SALE_EDIT",
                "SALE",
                existingSale.id,
                "স্লিপ সংশোধন (${existingSale.txCode}): ${client.name}, মোট ${BanglaFormat.formatTaka(totalAmount)}, জমা ${BanglaFormat.formatTaka(newPaidNow)}",
            )
        }

        return SaleWithItems(
            sale = updatedSale,
            clientName = client.name,
            items = updatedItems,
            calculatedCost = totalCost,
            calculatedProfit = eggTotal - totalCost,
            paidAtSale = newPaidNow,
            paymentMethodAtSale = if (newPaidNow > 0.0) newPaymentMethod else null,
        )
    }

    suspend fun cancelSale(sale: SaleEntity, reason: String = "ভুল এন্ট্রি বাতিল") {
        if (sale.isCancelled) return
        db.withTransaction {
            dao.updateSale(
                sale.copy(
                    isCancelled = true,
                    note = if (sale.note.isBlank()) reason else "${sale.note} | $reason",
                    updatedAt = System.currentTimeMillis(),
                )
            )
            // Also cancel any instant cash/partial payment created alongside this sale (and its company forward)
            val linkedPayments = dao.getActiveClientPaymentsByNotePattern(
                clientId = sale.clientId,
                notePattern = "%বিক্রির সাথে জমা (${sale.txCode})%",
            )
            var cancelledPayCount = 0
            linkedPayments.forEach { pay ->
                dao.updateClientPayment(pay.copy(isCancelled = true))
                cancelledPayCount++
                val compPay = dao.getLinkedCompanyPaymentByClientPayment(pay.id)
                if (compPay != null && !compPay.isCancelled) {
                    dao.updateCompanyPayment(compPay.copy(isCancelled = true))
                }
            }
            val extra = if (cancelledPayCount > 0) " (সংযুক্ত জমা ও কোম্পানি পেমেন্টসহ)" else ""
            logAudit(
                "SALE_CANCEL",
                "SALE",
                sale.id,
                "বিক্রি বাতিল$extra (${sale.txCode}): ${BanglaFormat.formatTaka(sale.totalAmount)} — $reason",
            )
        }
    }

    // --- Client Payments ---
    suspend fun addClientPayment(
        clientId: String,
        dateKey: String,
        amount: Double,
        method: String,
        note: String,
        forwardToCompany: Boolean,
        idempotencyId: String,
    ): ClientPaymentEntity {
        require(amount > 0.0) { "টাকার পরিমাণ শূন্যের বেশি হতে হবে।" }
        val client = dao.getClientById(clientId) ?: error("ক্লায়েন্ট পাওয়া যায়নি।")
        val now = System.currentTimeMillis()
        val payment = ClientPaymentEntity(
            id = idempotencyId,
            txCode = BanglaFormat.generateTxCode("PM", dateKey),
            clientId = clientId,
            dateMillis = BanglaFormat.millisFromDateKey(dateKey),
            dateKey = dateKey,
            amount = amount,
            method = method,
            note = note.trim(),
            isCancelled = false,
            autoForwardedToCompany = forwardToCompany,
            createdAt = now,
        )
        db.withTransaction {
            dao.insertClientPayment(payment)
            if (forwardToCompany) {
                val linkedCompanyPay = CompanyPaymentEntity(
                    id = "KP-${UUID.randomUUID()}",
                    txCode = BanglaFormat.generateTxCode("KP", dateKey),
                    linkedPurchaseId = null,
                    linkedClientPaymentId = payment.id,
                    dateMillis = BanglaFormat.millisFromDateKey(dateKey),
                    dateKey = dateKey,
                    amount = amount,
                    method = method,
                    note = "${client.name} থেকে সরাসরি কোম্পানিতে জমা (${payment.txCode})" +
                        if (note.isNotBlank()) " — ${note.trim()}" else "",
                    isCancelled = false,
                    createdAt = now,
                )
                dao.insertCompanyPayment(linkedCompanyPay)
                logAudit(
                    "CLIENT_PAYMENT_ADD",
                    "CLIENT_PAYMENT",
                    payment.id,
                    "টাকা জমা ও সরাসরি কোম্পানিতে যুক্ত (${payment.txCode}): ${client.name}, ${BanglaFormat.formatTaka(amount)}",
                )
            } else {
                logAudit(
                    "CLIENT_PAYMENT_ADD",
                    "CLIENT_PAYMENT",
                    payment.id,
                    "টাকা জমা (${payment.txCode}): ${client.name}, ${BanglaFormat.formatTaka(amount)}",
                )
            }
        }
        return payment
    }

    suspend fun updateClientPayment(
        existing: ClientPaymentEntity,
        newDateKey: String,
        newAmount: Double,
        newMethod: String,
        newForwardToCompany: Boolean,
        newNote: String,
    ): ClientPaymentEntity {
        require(!existing.isCancelled) { "বাতিল করা পেমেন্ট এডিট করা যাবে না।" }
        require(newAmount > 0.0) { "টাকার পরিমাণ শূন্যের বেশি হতে হবে।" }
        val client = dao.getClientById(existing.clientId) ?: error("ক্লায়েন্ট পাওয়া যায়নি।")
        val dateMillis = BanglaFormat.millisFromDateKey(newDateKey)
        val cleanNote = newNote.trim()
        val updated = existing.copy(
            dateMillis = dateMillis,
            dateKey = newDateKey,
            amount = newAmount,
            method = newMethod,
            autoForwardedToCompany = newForwardToCompany,
            note = cleanNote,
        )
        db.withTransaction {
            dao.updateClientPayment(updated)
            val linkedComp = dao.getLinkedCompanyPaymentByClientPayment(existing.id)
            if (newForwardToCompany) {
                val compNote = "${client.name} থেকে সরাসরি কোম্পানিতে জমা (${existing.txCode})" +
                    if (cleanNote.isNotBlank()) " — $cleanNote" else ""
                if (linkedComp != null) {
                    dao.updateCompanyPayment(
                        linkedComp.copy(
                            dateMillis = dateMillis,
                            dateKey = newDateKey,
                            amount = newAmount,
                            method = newMethod,
                            note = compNote,
                            isCancelled = false,
                        )
                    )
                } else {
                    dao.insertCompanyPayment(
                        CompanyPaymentEntity(
                            id = "KP-${UUID.randomUUID()}",
                            txCode = BanglaFormat.generateTxCode("KP", newDateKey),
                            linkedPurchaseId = null,
                            linkedClientPaymentId = existing.id,
                            dateMillis = dateMillis,
                            dateKey = newDateKey,
                            amount = newAmount,
                            method = newMethod,
                            note = compNote,
                            isCancelled = false,
                            createdAt = System.currentTimeMillis(),
                        )
                    )
                }
            } else if (linkedComp != null && !linkedComp.isCancelled) {
                dao.updateCompanyPayment(linkedComp.copy(isCancelled = true))
            }
            logAudit(
                "CLIENT_PAYMENT_EDIT",
                "CLIENT_PAYMENT",
                existing.id,
                "পেমেন্ট সংশোধন (${existing.txCode}): ${client.name}, ${BanglaFormat.formatTaka(newAmount)}",
            )
        }
        return updated
    }

    suspend fun cancelClientPayment(payment: ClientPaymentEntity) {
        if (payment.isCancelled) return
        db.withTransaction {
            dao.updateClientPayment(payment.copy(isCancelled = true))
            val linked = dao.getLinkedCompanyPaymentByClientPayment(payment.id)
            if (linked != null && !linked.isCancelled) {
                dao.updateCompanyPayment(linked.copy(isCancelled = true))
            }
            val extra = if (linked != null && !linked.isCancelled) " (কোম্পানির যুক্ত পরিশোধসহ)" else ""
            logAudit(
                "CLIENT_PAYMENT_CANCEL",
                "CLIENT_PAYMENT",
                payment.id,
                "ক্লায়েন্ট পেমেন্ট বাতিল$extra (${payment.txCode}): ${BanglaFormat.formatTaka(payment.amount)}",
            )
        }
    }

    // --- Company Purchases ---
    suspend fun addCompanyPurchase(
        companyName: String,
        dateKey: String,
        category: EggCategoryEntity,
        quantity: Int,
        unitBuyPrice: Double,
        paidNow: Double,
        paymentMethod: String,
        note: String,
        idempotencyId: String,
    ) {
        require(quantity > 0) { "ডিমের পরিমাণ শূন্যের বেশি হতে হবে।" }
        require(unitBuyPrice > 0.0) { "ক্রয়মূল্য শূন্যের বেশি হতে হবে।" }
        val total = quantity * unitBuyPrice
        require(paidNow >= 0.0) { "পরিশোধের পরিমাণ ঋণাত্মক হতে পারবে না।" }
        val safePaid = paidNow.coerceAtMost(total)
        val cleanCompany = companyName.trim().ifBlank { "মূল সরবরাহকারী কোম্পানি" }
        val now = System.currentTimeMillis()
        val purchase = CompanyPurchaseEntity(
            id = idempotencyId,
            txCode = BanglaFormat.generateTxCode("CP", dateKey),
            companyName = cleanCompany,
            dateMillis = BanglaFormat.millisFromDateKey(dateKey),
            dateKey = dateKey,
            categoryId = category.id,
            categoryNameSnapshot = category.nameBn,
            sector = category.sector,
            quantity = quantity,
            unitBuyPrice = unitBuyPrice,
            totalAmount = total,
            paidAmount = safePaid,
            note = note.trim(),
            isCancelled = false,
            createdAt = now,
        )
        db.withTransaction {
            dao.insertCompanyPurchase(purchase)
            dao.upsertSetting(AppSettingEntity(SettingKeys.COMPANY_NAME, cleanCompany))
            if (safePaid > 0.0) {
                val linkedPayment = CompanyPaymentEntity(
                    id = "KP-${UUID.randomUUID()}",
                    txCode = BanglaFormat.generateTxCode("KP", dateKey),
                    linkedPurchaseId = purchase.id,
                    dateMillis = BanglaFormat.millisFromDateKey(dateKey),
                    dateKey = dateKey,
                    amount = safePaid,
                    method = paymentMethod,
                    note = "${category.nameBn} ক্রয়ের সাথে পরিশোধ (${purchase.txCode})",
                    isCancelled = false,
                    createdAt = now,
                )
                dao.insertCompanyPayment(linkedPayment)
            }
            logAudit(
                "PURCHASE_ADD",
                "COMPANY_PURCHASE",
                purchase.id,
                "কোম্পানি ক্রয় (${purchase.txCode}): ${category.nameBn} ${BanglaFormat.formatInteger(quantity)} পিস, মোট ${BanglaFormat.formatTaka(total)}",
            )
        }
    }

    suspend fun addBulkCompanyPurchases(
        companyName: String,
        dateKey: String,
        lines: List<PurchaseLineInput>,
        laborBill: Double = 0.0,
        paidNow: Double,
        paymentMethod: String,
        note: String,
    ): List<CompanyPurchaseEntity> {
        val validLines = lines.filter { it.quantity > 0 }
        require(validLines.isNotEmpty()) { "অন্তত একটি ডিমের পরিমাণ লিখুন।" }
        validLines.forEach {
            require(it.unitBuyPrice > 0.0) { "${it.category.nameBn} ডিমের ক্রয়মূল্য শূন্যের বেশি হতে হবে।" }
        }
        require(laborBill >= 0.0) { "লেবার বিল ঋণাত্মক হতে পারবে না।" }
        val eggTotal = validLines.sumOf { it.quantity * it.unitBuyPrice }
        val grandTotal = eggTotal + laborBill
        require(paidNow >= 0.0) { "পরিশোধের পরিমাণ ঋণাত্মক হতে পারবে না।" }
        var remainingToAllocate = paidNow.coerceAtMost(grandTotal)
        val cleanCompany = companyName.trim().ifBlank { "মূল সরবরাহকারী কোম্পানি" }
        val now = System.currentTimeMillis()
        val dateMillis = BanglaFormat.millisFromDateKey(dateKey)
        val created = mutableListOf<CompanyPurchaseEntity>()

        db.withTransaction {
            dao.upsertSetting(AppSettingEntity(SettingKeys.COMPANY_NAME, cleanCompany))
            validLines.forEachIndexed { idx, line ->
                val lineLabor = if (idx == 0) laborBill else 0.0
                val lineTotal = line.quantity * line.unitBuyPrice + lineLabor
                val allocatedPaid = remainingToAllocate.coerceAtMost(lineTotal)
                remainingToAllocate = (remainingToAllocate - allocatedPaid).coerceAtLeast(0.0)

                val purchase = CompanyPurchaseEntity(
                    id = "CP-${UUID.randomUUID()}",
                    txCode = BanglaFormat.generateTxCode("CP", dateKey),
                    companyName = cleanCompany,
                    dateMillis = dateMillis,
                    dateKey = dateKey,
                    categoryId = line.category.id,
                    categoryNameSnapshot = line.category.nameBn,
                    sector = line.category.sector,
                    quantity = line.quantity,
                    unitBuyPrice = line.unitBuyPrice,
                    totalAmount = lineTotal,
                    paidAmount = allocatedPaid,
                    laborBill = lineLabor,
                    note = note.trim(),
                    isCancelled = false,
                    createdAt = now + idx,
                )
                dao.insertCompanyPurchase(purchase)
                created.add(purchase)

                // Keep category's latest editable buy price updated when edited inline
                if (line.category.defaultBuyPrice != line.unitBuyPrice) {
                    dao.updateCategory(line.category.copy(defaultBuyPrice = line.unitBuyPrice))
                }

                if (allocatedPaid > 0.0) {
                    dao.insertCompanyPayment(
                        CompanyPaymentEntity(
                            id = "KP-${UUID.randomUUID()}",
                            txCode = BanglaFormat.generateTxCode("KP", dateKey),
                            linkedPurchaseId = purchase.id,
                            linkedClientPaymentId = null,
                            dateMillis = dateMillis,
                            dateKey = dateKey,
                            amount = allocatedPaid,
                            method = paymentMethod,
                            note = "${line.category.nameBn} ক্রয়ের সাথে পরিশোধ (${purchase.txCode})",
                            isCancelled = false,
                            createdAt = now + idx,
                        )
                    )
                }
            }
            val totalEggs = validLines.sumOf { it.quantity }
            val laborPart = if (laborBill > 0.0) ", লেবার বিল ${BanglaFormat.formatTaka(laborBill)}" else ""
            logAudit(
                "PURCHASE_BULK_ADD",
                "COMPANY_PURCHASE",
                dateKey,
                "কোম্পানি ক্রয় (${BanglaFormat.formatInteger(validLines.size)} ক্যাটাগরি, ${BanglaFormat.formatInteger(totalEggs)} পিস): মোট ${BanglaFormat.formatTaka(grandTotal)}$laborPart, পরিশোধ ${BanglaFormat.formatTaka(paidNow.coerceAtMost(grandTotal))}",
            )
        }
        return created
    }

    suspend fun updateCompanyPurchase(
        purchase: CompanyPurchaseEntity,
        newDateKey: String,
        newQuantity: Int,
        newUnitBuyPrice: Double,
        newLaborBill: Double = purchase.laborBill,
        newPaidAmount: Double,
        newNote: String,
        newCompanyName: String = purchase.companyName,
    ) {
        require(newQuantity > 0) { "ডিমের পরিমাণ শূন্যের বেশি হতে হবে।" }
        require(newUnitBuyPrice > 0.0) { "ক্রয়মূল্য শূন্যের বেশি হতে হবে।" }
        require(newLaborBill >= 0.0) { "লেবার বিল ঋণাত্মক হতে পারবে না।" }
        val newTotal = newQuantity * newUnitBuyPrice + newLaborBill
        require(newPaidAmount >= 0.0) { "পরিশোধের পরিমাণ ঋণাত্মক হতে পারবে না।" }
        val safePaid = newPaidAmount.coerceAtMost(newTotal)
        val dateMillis = BanglaFormat.millisFromDateKey(newDateKey)
        val cleanCompany = newCompanyName.trim().ifBlank { purchase.companyName }

        db.withTransaction {
            val updated = purchase.copy(
                companyName = cleanCompany,
                dateKey = newDateKey,
                dateMillis = dateMillis,
                quantity = newQuantity,
                unitBuyPrice = newUnitBuyPrice,
                totalAmount = newTotal,
                paidAmount = safePaid,
                laborBill = newLaborBill,
                note = newNote.trim(),
            )
            dao.updateCompanyPurchase(updated)

            val linked = dao.getLinkedCompanyPayment(purchase.id)
            if (linked != null && !linked.isCancelled) {
                if (safePaid > 0.0) {
                    dao.updateCompanyPayment(
                        linked.copy(dateKey = newDateKey, dateMillis = dateMillis, amount = safePaid)
                    )
                } else {
                    dao.updateCompanyPayment(linked.copy(isCancelled = true))
                }
            } else if (safePaid > 0.0) {
                if (linked != null) {
                    dao.updateCompanyPayment(
                        linked.copy(dateKey = newDateKey, dateMillis = dateMillis, amount = safePaid, isCancelled = false)
                    )
                } else {
                    dao.insertCompanyPayment(
                        CompanyPaymentEntity(
                            id = "KP-${UUID.randomUUID()}",
                            txCode = BanglaFormat.generateTxCode("KP", newDateKey),
                            linkedPurchaseId = purchase.id,
                            linkedClientPaymentId = null,
                            dateMillis = dateMillis,
                            dateKey = newDateKey,
                            amount = safePaid,
                            method = "CASH",
                            note = "${purchase.categoryNameSnapshot} ক্রয়ের পরিশোধ (${purchase.txCode})",
                            isCancelled = false,
                            createdAt = System.currentTimeMillis(),
                        )
                    )
                }
            }

            logAudit(
                "PURCHASE_EDIT",
                "COMPANY_PURCHASE",
                purchase.id,
                "ক্রয় সংশোধন (${purchase.txCode}): ${purchase.categoryNameSnapshot} ${BanglaFormat.formatInteger(newQuantity)}×${BanglaFormat.formatUnitPrice(newUnitBuyPrice)} = ${BanglaFormat.formatTaka(newTotal)}",
            )
        }
    }

    suspend fun cancelCompanyPurchase(purchase: CompanyPurchaseEntity) {
        if (purchase.isCancelled) return
        db.withTransaction {
            dao.updateCompanyPurchase(purchase.copy(isCancelled = true))
            val linked = dao.getLinkedCompanyPayment(purchase.id)
            if (linked != null && !linked.isCancelled) {
                dao.updateCompanyPayment(linked.copy(isCancelled = true))
            }
            logAudit(
                "PURCHASE_CANCEL",
                "COMPANY_PURCHASE",
                purchase.id,
                "কোম্পানি ক্রয় বাতিল (${purchase.txCode}): ${purchase.categoryNameSnapshot} ${BanglaFormat.formatInteger(purchase.quantity)} পিস",
            )
        }
    }

    // --- Company Payments ---
    suspend fun addCompanyPayment(
        dateKey: String,
        amount: Double,
        method: String,
        note: String,
        idempotencyId: String,
    ): CompanyPaymentEntity {
        require(amount > 0.0) { "টাকার পরিমাণ শূন্যের বেশি হতে হবে।" }
        val payment = CompanyPaymentEntity(
            id = idempotencyId,
            txCode = BanglaFormat.generateTxCode("KP", dateKey),
            linkedPurchaseId = null,
            dateMillis = BanglaFormat.millisFromDateKey(dateKey),
            dateKey = dateKey,
            amount = amount,
            method = method,
            note = note.trim(),
            isCancelled = false,
            createdAt = System.currentTimeMillis(),
        )
        db.withTransaction {
            dao.insertCompanyPayment(payment)
            logAudit(
                "COMPANY_PAYMENT_ADD",
                "COMPANY_PAYMENT",
                payment.id,
                "কোম্পানিকে পরিশোধ (${payment.txCode}): ${BanglaFormat.formatTaka(amount)}",
            )
        }
        return payment
    }

    suspend fun updateCompanyPayment(
        existing: CompanyPaymentEntity,
        newDateKey: String,
        newAmount: Double,
        newMethod: String,
        newNote: String,
    ): CompanyPaymentEntity {
        require(!existing.isCancelled) { "বাতিল করা পেমেন্ট এডিট করা যাবে না।" }
        require(newAmount > 0.0) { "টাকার পরিমাণ শূন্যের বেশি হতে হবে।" }
        val dateMillis = BanglaFormat.millisFromDateKey(newDateKey)
        val updated = existing.copy(
            dateMillis = dateMillis,
            dateKey = newDateKey,
            amount = newAmount,
            method = newMethod,
            note = newNote.trim(),
        )
        db.withTransaction {
            dao.updateCompanyPayment(updated)
            // Keep linked client payment or company purchase synchronized if applicable
            if (!existing.linkedClientPaymentId.isNullOrBlank()) {
                dao.getClientPaymentById(existing.linkedClientPaymentId)?.let { cp ->
                    if (!cp.isCancelled) {
                        dao.updateClientPayment(
                            cp.copy(
                                dateMillis = dateMillis,
                                dateKey = newDateKey,
                                amount = newAmount,
                                method = newMethod,
                            )
                        )
                    }
                }
            }
            if (!existing.linkedPurchaseId.isNullOrBlank()) {
                dao.getCompanyPurchaseById(existing.linkedPurchaseId)?.let { pur ->
                    if (!pur.isCancelled) {
                        dao.updateCompanyPurchase(
                            pur.copy(paidAmount = newAmount.coerceAtLeast(0.0))
                        )
                    }
                }
            }
            logAudit(
                "COMPANY_PAYMENT_EDIT",
                "COMPANY_PAYMENT",
                existing.id,
                "কোম্পানি পরিশোধ সংশোধন (${existing.txCode}): ${BanglaFormat.formatTaka(newAmount)}",
            )
        }
        return updated
    }

    suspend fun cancelCompanyPayment(payment: CompanyPaymentEntity) {
        if (payment.isCancelled) return
        db.withTransaction {
            dao.updateCompanyPayment(payment.copy(isCancelled = true))
            if (!payment.linkedClientPaymentId.isNullOrBlank()) {
                dao.getClientPaymentById(payment.linkedClientPaymentId)?.let { cp ->
                    if (!cp.isCancelled) {
                        dao.updateClientPayment(cp.copy(autoForwardedToCompany = false))
                    }
                }
            }
            if (!payment.linkedPurchaseId.isNullOrBlank()) {
                dao.getCompanyPurchaseById(payment.linkedPurchaseId)?.let { pur ->
                    if (!pur.isCancelled) {
                        dao.updateCompanyPurchase(pur.copy(paidAmount = 0.0))
                    }
                }
            }
            logAudit(
                "COMPANY_PAYMENT_CANCEL",
                "COMPANY_PAYMENT",
                payment.id,
                "কোম্পানি পেমেন্ট বাতিল (${payment.txCode}): ${BanglaFormat.formatTaka(payment.amount)}",
            )
        }
    }

    suspend fun updateCompanyBalanceAdjustment(
        newAdjustment: Double,
        summaryLabelBn: String,
    ) {
        val cleanAdj = if (kotlin.math.abs(newAdjustment) < 0.01) 0.0 else newAdjustment
        db.withTransaction {
            dao.upsertSetting(
                AppSettingEntity(SettingKeys.COMPANY_BALANCE_ADJUSTMENT, cleanAdj.toString())
            )
            logAudit(
                "COMPANY_BALANCE_EDIT",
                "COMPANY",
                "company",
                "কোম্পানির বাকি/অগ্রিম সমন্বয়: $summaryLabelBn",
            )
        }
    }

    // --- Stock Adjustments ---
    suspend fun addStockAdjustment(
        category: EggCategoryEntity,
        dateKey: String,
        quantityChange: Int,
        reason: String,
        idempotencyId: String,
    ) {
        require(quantityChange != 0) { "সমন্বয়ের পরিমাণ শূন্য হতে পারবে না।" }
        require(reason.trim().isNotEmpty()) { "স্টক সমন্বয়ের কারণ লিখুন।" }
        val raw = getRawSnapshotOnce()
        val avgBuy = BusinessCalculator.computeCurrentAvgCostForCategory(raw, category.id)
        val estLoss = if (quantityChange < 0) (-quantityChange) * avgBuy else 0.0

        val adj = StockAdjustmentEntity(
            id = idempotencyId,
            txCode = BanglaFormat.generateTxCode("AD", dateKey),
            categoryId = category.id,
            categoryNameSnapshot = category.nameBn,
            dateMillis = BanglaFormat.millisFromDateKey(dateKey),
            dateKey = dateKey,
            quantityChange = quantityChange,
            reason = reason.trim(),
            estimatedLossValue = estLoss,
            isCancelled = false,
            createdAt = System.currentTimeMillis(),
        )
        db.withTransaction {
            dao.insertStockAdjustment(adj)
            val sign = if (quantityChange > 0) "+" else ""
            logAudit(
                "STOCK_ADJUST",
                "STOCK_ADJUSTMENT",
                adj.id,
                "স্টক সমন্বয় (${adj.txCode}): ${category.nameBn} $sign${BanglaFormat.formatInteger(quantityChange)} পিস — ${reason.trim()}",
            )
        }
    }

    suspend fun updateStockAdjustment(
        existing: StockAdjustmentEntity,
        newDateKey: String,
        newQuantityChange: Int,
        newReason: String,
    ) {
        require(!existing.isCancelled) { "বাতিল করা সমন্বয় এডিট করা যাবে না।" }
        require(newQuantityChange != 0) { "সমন্বয়ের পরিমাণ শূন্য হতে পারবে না।" }
        val cleanReason = newReason.trim()
        require(cleanReason.isNotEmpty()) { "স্টক সমন্বয়ের কারণ লিখুন।" }
        val raw = getRawSnapshotOnce()
        val avgBuy = BusinessCalculator.computeCurrentAvgCostForCategory(raw, existing.categoryId)
        val estLoss = if (newQuantityChange < 0) (-newQuantityChange) * avgBuy else 0.0
        val updated = existing.copy(
            dateMillis = BanglaFormat.millisFromDateKey(newDateKey),
            dateKey = newDateKey,
            quantityChange = newQuantityChange,
            reason = cleanReason,
            estimatedLossValue = estLoss,
        )
        db.withTransaction {
            dao.updateStockAdjustment(updated)
            val sign = if (newQuantityChange > 0) "+" else ""
            logAudit(
                "STOCK_ADJUST_EDIT",
                "STOCK_ADJUSTMENT",
                existing.id,
                "স্টক সমন্বয় সংশোধন (${existing.txCode}): ${existing.categoryNameSnapshot} $sign${BanglaFormat.formatInteger(newQuantityChange)} পিস",
            )
        }
    }

    suspend fun cancelStockAdjustment(adj: StockAdjustmentEntity) {
        if (adj.isCancelled) return
        db.withTransaction {
            dao.updateStockAdjustment(adj.copy(isCancelled = true))
            logAudit("STOCK_ADJUST_CANCEL", "STOCK_ADJUSTMENT", adj.id, "স্টক সমন্বয় বাতিল (${adj.txCode})")
        }
    }

    // --- Expenses ---
    suspend fun addExpense(
        dateKey: String,
        category: String,
        title: String,
        amount: Double,
        note: String,
        idempotencyId: String,
    ) {
        val cleanTitle = title.trim()
        require(cleanTitle.isNotEmpty()) { "খরচের বিবরণ লিখুন।" }
        require(amount > 0.0) { "খরচের পরিমাণ শূন্যের বেশি হতে হবে।" }
        val exp = ExpenseEntity(
            id = idempotencyId,
            txCode = BanglaFormat.generateTxCode("EX", dateKey),
            dateMillis = BanglaFormat.millisFromDateKey(dateKey),
            dateKey = dateKey,
            category = category,
            title = cleanTitle,
            amount = amount,
            note = note.trim(),
            isCancelled = false,
            createdAt = System.currentTimeMillis(),
        )
        db.withTransaction {
            dao.insertExpense(exp)
            logAudit("EXPENSE_ADD", "EXPENSE", exp.id, "খরচ যোগ (${exp.txCode}): $cleanTitle, ${BanglaFormat.formatTaka(amount)}")
        }
    }

    suspend fun updateExpense(
        existing: ExpenseEntity,
        newDateKey: String,
        newCategory: String,
        newTitle: String,
        newAmount: Double,
        newNote: String,
    ) {
        require(!existing.isCancelled) { "বাতিল করা খরচ এডিট করা যাবে না।" }
        val cleanTitle = newTitle.trim()
        require(cleanTitle.isNotEmpty()) { "খরচের বিবরণ লিখুন।" }
        require(newAmount > 0.0) { "খরচের পরিমাণ শূন্যের বেশি হতে হবে।" }
        val updated = existing.copy(
            dateMillis = BanglaFormat.millisFromDateKey(newDateKey),
            dateKey = newDateKey,
            category = newCategory,
            title = cleanTitle,
            amount = newAmount,
            note = newNote.trim(),
        )
        db.withTransaction {
            dao.updateExpense(updated)
            logAudit(
                "EXPENSE_EDIT",
                "EXPENSE",
                existing.id,
                "খরচ সংশোধন (${existing.txCode}): $cleanTitle, ${BanglaFormat.formatTaka(newAmount)}",
            )
        }
    }

    suspend fun cancelExpense(expense: ExpenseEntity) {
        if (expense.isCancelled) return
        db.withTransaction {
            dao.updateExpense(expense.copy(isCancelled = true))
            logAudit("EXPENSE_CANCEL", "EXPENSE", expense.id, "খরচ বাতিল (${expense.txCode}): ${expense.title}")
        }
    }

    // --- Settings ---
    suspend fun updateSetting(key: String, value: String) {
        dao.upsertSetting(AppSettingEntity(key, value))
    }

    suspend fun updateBusinessProfile(businessName: String, companyName: String, phone: String, address: String) {
        db.withTransaction {
            dao.upsertSettings(
                listOf(
                    AppSettingEntity(SettingKeys.BUSINESS_NAME, businessName.trim().ifBlank { "ডিম ব্যবসার হিসাব" }),
                    AppSettingEntity(SettingKeys.COMPANY_NAME, companyName.trim().ifBlank { "মূল সরবরাহকারী কোম্পানি" }),
                    AppSettingEntity(SettingKeys.BUSINESS_PHONE, phone.trim()),
                    AppSettingEntity(SettingKeys.BUSINESS_ADDRESS, address.trim()),
                )
            )
            logAudit("SETTINGS_EDIT", "SETTINGS", "business", "ব্যবসা ও কোম্পানির তথ্য আপডেট করা হয়েছে")
        }
    }

    // --- Backup & Verified Restore ---
    suspend fun createInternalBackupSnapshot(storageType: String = "INTERNAL_MANUAL"): BackupSnapshotEntity =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val raw = getRawSnapshotOnce()
            val (json, checksum) = BackupSerializer.serialize(raw, now)
            val fileName = "dim_hisab_backup_${BanglaFormat.dateKeyFromMillis(now)}_${now % 100000}.json"
            val file = File(backupDir, fileName)
            file.writeText(json, Charsets.UTF_8)

            val recordCount = raw.clients.size + raw.sales.size + raw.clientPayments.size +
                raw.companyPurchases.size + raw.companyPayments.size + raw.stockAdjustments.size + raw.expenses.size

            val snapshot = BackupSnapshotEntity(
                id = "BK-${UUID.randomUUID()}",
                fileName = fileName,
                createdAt = now,
                sizeBytes = file.length(),
                recordCount = recordCount,
                checksumSha256 = checksum,
                storageType = storageType,
                filePath = file.absolutePath,
            )
            dao.upsertBackupSnapshot(snapshot)
            dao.upsertSetting(AppSettingEntity(SettingKeys.LAST_BACKUP_TIME, now.toString()))
            dao.upsertSetting(AppSettingEntity(SettingKeys.LAST_BACKUP_FILE, fileName))
            logAudit("BACKUP_CREATE", "BACKUP", snapshot.id, "ব্যাকআপ তৈরি ($storageType): $fileName")
            snapshot
        }

    suspend fun deleteInternalSnapshot(snapshot: BackupSnapshotEntity) = withContext(Dispatchers.IO) {
        try {
            File(snapshot.filePath).takeIf { it.exists() }?.delete()
        } catch (_: Exception) {}
        dao.deleteBackupSnapshotById(snapshot.id)
    }

    suspend fun restoreFromVerifiedBackup(backup: ParsedBackup, sourceLabel: String) {
        db.withTransaction {
            // Clear in foreign-key safe order
            dao.clearSaleItems()
            dao.clearSales()
            dao.clearClientPayments()
            dao.clearCompanyPayments()
            dao.clearCompanyPurchases()
            dao.clearStockAdjustments()
            dao.clearExpenses()
            dao.clearClients()
            dao.clearCategories()
            dao.clearAuditLogs()

            // Restore in parent-first order
            dao.upsertCategories(backup.categories)
            // Ensure newly added default categories (like ভেরি স্মল) exist after restoring older backups
            dao.insertCategoriesIgnore(DefaultCategories.all)
            dao.insertClients(backup.clients)
            dao.replaceSales(backup.sales)
            dao.insertSaleItems(backup.saleItems)
            dao.replaceClientPayments(backup.clientPayments)
            dao.replaceCompanyPurchases(backup.companyPurchases)
            dao.replaceCompanyPayments(backup.companyPayments)
            dao.replaceStockAdjustments(backup.stockAdjustments)
            dao.replaceExpenses(backup.expenses)
            if (backup.settings.isNotEmpty()) {
                dao.upsertSettings(backup.settings)
            }
            if (backup.auditLogs.isNotEmpty()) {
                dao.insertAuditLogs(backup.auditLogs)
            }
            logAudit(
                "BACKUP_RESTORE",
                "BACKUP",
                backup.checksumSha256.take(12),
                "ব্যাকআপ রিস্টোর সম্পন্ন ($sourceLabel): মোট ${BanglaFormat.formatInteger(backup.recordCount)} রেকর্ড",
            )
        }
    }

    suspend fun recordDriveBackupSuccess(fileName: String, now: Long = System.currentTimeMillis()) {
        dao.upsertSetting(AppSettingEntity(SettingKeys.LAST_BACKUP_TIME, now.toString()))
        dao.upsertSetting(AppSettingEntity(SettingKeys.LAST_BACKUP_FILE, fileName))
        logAudit("DRIVE_BACKUP", "BACKUP", fileName, "Google Drive-এ ব্যাকআপ সংরক্ষিত: $fileName")
    }

    suspend fun saveDriveAccountInfo(email: String, name: String) {
        dao.upsertSettings(
            listOf(
                AppSettingEntity(SettingKeys.DRIVE_ACCOUNT_EMAIL, email),
                AppSettingEntity(SettingKeys.DRIVE_ACCOUNT_NAME, name),
            )
        )
    }

    suspend fun clearDriveAccountInfo() {
        dao.upsertSettings(
            listOf(
                AppSettingEntity(SettingKeys.DRIVE_ACCOUNT_EMAIL, ""),
                AppSettingEntity(SettingKeys.DRIVE_ACCOUNT_NAME, ""),
            )
        )
    }

    private suspend fun logAudit(actionType: String, entityType: String, entityId: String, summaryBn: String) {
        dao.insertAuditLog(
            AuditLogEntity(
                timestamp = System.currentTimeMillis(),
                actionType = actionType,
                entityType = entityType,
                entityId = entityId,
                summaryBn = summaryBn,
            )
        )
    }

    private data class QuadCore(
        val cats: List<EggCategoryEntity>,
        val clients: List<ClientEntity>,
        val sales: List<SaleEntity>,
        val saleItems: List<SaleItemEntity>,
    )

    private data class QuadTx(
        val clientPays: List<ClientPaymentEntity>,
        val purchases: List<CompanyPurchaseEntity>,
        val compPays: List<CompanyPaymentEntity>,
        val adjs: List<StockAdjustmentEntity>,
    )

    private data class QuadMeta(
        val expenses: List<ExpenseEntity>,
        val logs: List<AuditLogEntity>,
        val settings: List<AppSettingEntity>,
        val snapshots: List<BackupSnapshotEntity>,
    )
}

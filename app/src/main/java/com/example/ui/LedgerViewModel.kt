package com.example.ui

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.backup.AuthFlowOutcome
import com.example.data.backup.BackupSerializer
import com.example.data.backup.DriveApiException
import com.example.data.backup.DriveBackupFile
import com.example.data.backup.GoogleDriveBackupManager
import com.example.data.backup.GoogleUserInfo
import com.example.data.local.AppDatabase
import com.example.data.local.BackupSnapshotEntity
import com.example.data.local.ClientEntity
import com.example.data.local.ClientPaymentEntity
import com.example.data.local.CompanyPaymentEntity
import com.example.data.local.CompanyPurchaseEntity
import com.example.data.local.EggCategoryEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SettingKeys
import com.example.data.local.StockAdjustmentEntity
import com.example.data.engine.BusinessCalculator
import com.example.data.model.ClientSummary
import com.example.data.model.ComputedLedgerState
import com.example.data.model.SaleWithItems
import com.example.data.repository.LedgerRepository
import com.example.data.repository.PurchaseLineInput
import com.example.data.repository.SaleLineInput
import com.example.export.ReceiptImageGenerator
import com.example.export.ReceiptSlipData
import com.example.util.BanglaFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

data class DriveUiState(
    val isConnected: Boolean = false,
    val isBusy: Boolean = false,
    val userInfo: GoogleUserInfo? = null,
    val accessToken: String? = null,
    val backups: List<DriveBackupFile> = emptyList(),
    val statusMessage: String? = null,
    val errorMessage: String? = null,
)

sealed class EditSlipTarget {
    data class Sale(val saleWithItems: SaleWithItems) : EditSlipTarget()
    data class ClientPayment(val payment: ClientPaymentEntity) : EditSlipTarget()
    data class CompanyPurchase(val purchase: CompanyPurchaseEntity) : EditSlipTarget()
    data class CompanyPayment(val payment: CompanyPaymentEntity) : EditSlipTarget()
    data class ClientBalance(val summary: ClientSummary) : EditSlipTarget()
    data object CompanyBalance : EditSlipTarget()
}

class LedgerViewModel(application: Application) : AndroidViewModel(application) {
    private val db = AppDatabase.getInstance(application)
    val repository = LedgerRepository(application, db)
    val driveManager = GoogleDriveBackupManager(application)

    val ledgerState: StateFlow<ComputedLedgerState> = repository.ledgerStateFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = ComputedLedgerState(),
        )

    private val _currentScreen = MutableStateFlow(AppScreen.DASHBOARD)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    private val _selectedClientId = MutableStateFlow<String?>(null)
    val selectedClientId: StateFlow<String?> = _selectedClientId.asStateFlow()

    private val _preselectedSaleClientId = MutableStateFlow<String?>(null)
    val preselectedSaleClientId: StateFlow<String?> = _preselectedSaleClientId.asStateFlow()

    private val _preselectedPaymentClientId = MutableStateFlow<String?>(null)
    val preselectedPaymentClientId: StateFlow<String?> = _preselectedPaymentClientId.asStateFlow()

    private val _driveState = MutableStateFlow(DriveUiState())
    val driveState: StateFlow<DriveUiState> = _driveState.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _activeReceiptSlip = MutableStateFlow<ReceiptSlipData?>(null)
    val activeReceiptSlip: StateFlow<ReceiptSlipData?> = _activeReceiptSlip.asStateFlow()

    private val _activeReceiptTarget = MutableStateFlow<EditSlipTarget?>(null)
    val activeReceiptTarget: StateFlow<EditSlipTarget?> = _activeReceiptTarget.asStateFlow()

    private val _activeEditTarget = MutableStateFlow<EditSlipTarget?>(null)
    val activeEditTarget: StateFlow<EditSlipTarget?> = _activeEditTarget.asStateFlow()

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 10)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val _pendingConsentIntent = MutableSharedFlow<com.google.android.gms.auth.api.identity.AuthorizationResult>(extraBufferCapacity = 4)
    val pendingConsentIntent: SharedFlow<com.google.android.gms.auth.api.identity.AuthorizationResult> = _pendingConsentIntent.asSharedFlow()

    private var pendingDriveActionAfterAuth: (() -> Unit)? = null

    init {
        viewModelScope.launch {
            restoreSavedDriveSessionSilently()
            runDailyAutoBackupCheck()
        }
    }

    fun navigateTo(screen: AppScreen) {
        _selectedClientId.value = null
        _currentScreen.value = screen
    }

    fun openClientDetail(clientId: String) {
        _selectedClientId.value = clientId
        _currentScreen.value = AppScreen.CLIENTS
    }

    fun closeClientDetail() {
        _selectedClientId.value = null
    }

    fun startSaleForClient(clientId: String) {
        _preselectedSaleClientId.value = clientId
        _selectedClientId.value = null
        _currentScreen.value = AppScreen.DAILY_SALES
    }

    fun consumePreselectedSaleClient(): String? {
        val id = _preselectedSaleClientId.value
        _preselectedSaleClientId.value = null
        return id
    }

    fun startPaymentForClient(clientId: String) {
        _preselectedPaymentClientId.value = clientId
        _selectedClientId.value = null
        _currentScreen.value = AppScreen.CLIENT_PAYMENT
    }

    fun consumePreselectedPaymentClient(): String? {
        val id = _preselectedPaymentClientId.value
        _preselectedPaymentClientId.value = null
        return id
    }

    fun postMessage(msg: String) {
        _snackbarEvents.tryEmit(msg)
    }

    fun dismissReceiptSlip() {
        _activeReceiptSlip.value = null
        _activeReceiptTarget.value = null
    }

    fun openEditFromActiveSlip() {
        val target = _activeReceiptTarget.value ?: return
        _activeEditTarget.value = target
    }

    fun startEditSale(saleWithItems: SaleWithItems) {
        if (saleWithItems.sale.isCancelled) {
            postMessage("বাতিল করা স্লিপ এডিট করা যাবে না।")
            return
        }
        _activeEditTarget.value = EditSlipTarget.Sale(saleWithItems)
    }

    fun startEditClientPayment(payment: ClientPaymentEntity) {
        if (payment.isCancelled) {
            postMessage("বাতিল করা পেমেন্ট এডিট করা যাবে না।")
            return
        }
        _activeEditTarget.value = EditSlipTarget.ClientPayment(payment)
    }

    fun startEditCompanyPurchase(purchase: CompanyPurchaseEntity) {
        if (purchase.isCancelled) {
            postMessage("বাতিল করা ক্রয় এডিট করা যাবে না।")
            return
        }
        _activeEditTarget.value = EditSlipTarget.CompanyPurchase(purchase)
    }

    fun startEditCompanyPayment(payment: CompanyPaymentEntity) {
        if (payment.isCancelled) {
            postMessage("বাতিল করা পেমেন্ট এডিট করা যাবে না।")
            return
        }
        _activeEditTarget.value = EditSlipTarget.CompanyPayment(payment)
    }

    fun startEditClientBalance(summary: ClientSummary) {
        _activeEditTarget.value = EditSlipTarget.ClientBalance(summary)
    }

    fun startEditCompanyBalance() {
        _activeEditTarget.value = EditSlipTarget.CompanyBalance
    }

    fun dismissEditTarget() {
        _activeEditTarget.value = null
    }

    fun openSaleReceipt(saleWithItems: SaleWithItems) {
        val current = ledgerState.value
        val clientSum = current.clientSummaryById(saleWithItems.sale.clientId)
        _activeReceiptSlip.value = ReceiptImageGenerator.fromSale(current.raw, saleWithItems, clientSum)
        _activeReceiptTarget.value = if (!saleWithItems.sale.isCancelled) EditSlipTarget.Sale(saleWithItems) else null
    }

    fun openClientPaymentReceipt(payment: ClientPaymentEntity) {
        val current = ledgerState.value
        val clientSum = current.clientSummaryById(payment.clientId)
        val clientName = clientSum?.client?.name ?: "অজানা ক্লায়েন্ট"
        _activeReceiptSlip.value = ReceiptImageGenerator.fromClientPayment(current.raw, payment, clientName, clientSum)
        _activeReceiptTarget.value = if (!payment.isCancelled) EditSlipTarget.ClientPayment(payment) else null
    }

    fun openCompanyPurchaseReceipt(purchase: CompanyPurchaseEntity) {
        val current = ledgerState.value
        _activeReceiptSlip.value = ReceiptImageGenerator.fromCompanyPurchase(
            current.raw, purchase, current.companySummary.totalDueAmount
        )
        _activeReceiptTarget.value = if (!purchase.isCancelled) EditSlipTarget.CompanyPurchase(purchase) else null
    }

    fun openCompanyPaymentReceipt(payment: CompanyPaymentEntity) {
        val current = ledgerState.value
        _activeReceiptSlip.value = ReceiptImageGenerator.fromCompanyPayment(
            current.raw, payment, current.companySummary.totalDueAmount
        )
        _activeReceiptTarget.value = if (!payment.isCancelled) EditSlipTarget.CompanyPayment(payment) else null
    }

    private fun runAction(
        successMessage: String? = null,
        onSuccess: () -> Unit = {},
        block: suspend () -> Unit,
    ) {
        if (_isSaving.value) return
        _isSaving.value = true
        viewModelScope.launch {
            try {
                block()
                if (successMessage != null) postMessage(successMessage)
                onSuccess()
            } catch (e: Exception) {
                postMessage(e.message ?: "কিছু ভুল হয়েছে, আবার চেষ্টা করুন।")
            } finally {
                _isSaving.value = false
            }
        }
    }

    // --- Business Operations ---
    fun updateCategoryPrice(
        category: EggCategoryEntity,
        sellPrice: Double,
        buyPrice: Double? = null,
        threshold: Int? = null,
        onDone: () -> Unit = {},
    ) = runAction("${category.nameBn} ডিমের ক্রয় ও বিক্রয়মূল্য সংরক্ষিত হয়েছে", onDone) {
        repository.updateCategoryPrice(category, sellPrice, buyPrice, threshold)
    }

    fun addClient(name: String, phone: String, address: String, onDone: (ClientEntity) -> Unit = {}) {
        if (_isSaving.value) return
        _isSaving.value = true
        viewModelScope.launch {
            try {
                val created = repository.addClient(name, phone, address)
                postMessage("ক্লায়েন্ট '${created.name}' যোগ করা হয়েছে")
                onDone(created)
            } catch (e: Exception) {
                postMessage(e.message ?: "ক্লায়েন্ট যোগ করা যায়নি।")
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun updateClient(client: ClientEntity, name: String, phone: String, address: String, onDone: () -> Unit = {}) =
        runAction("ক্লায়েন্টের তথ্য আপডেট হয়েছে", onDone) {
            repository.updateClient(client, name, phone, address)
        }

    fun toggleClientArchive(client: ClientEntity, archive: Boolean) =
        runAction(if (archive) "ক্লায়েন্ট আর্কাইভ করা হয়েছে" else "ক্লায়েন্ট পুনরায় সক্রিয় হয়েছে") {
            repository.toggleClientArchive(client, archive)
        }

    fun saveClientBalance(
        summary: ClientSummary,
        targetDue: Double,
        onDone: () -> Unit = {},
    ) {
        val newAdjustment = targetDue - summary.rawNetDue
        val label = when {
            targetDue > 0.5 -> "বকেয়া ${BanglaFormat.formatTaka(targetDue)}"
            targetDue < -0.5 -> "অগ্রিম ${BanglaFormat.formatTaka(-targetDue)}"
            else -> "পরিশোধিত (৳০)"
        }
        runAction("${summary.client.name}-এর হিসাব আপডেট: $label", onDone) {
            repository.updateClientBalanceAdjustment(summary.client, newAdjustment, label)
            _activeEditTarget.value = null
        }
    }

    fun resetClientBalanceAdjustment(summary: ClientSummary) =
        runAction("${summary.client.name}-এর হিসাব সমন্বয় রিসেট হয়েছে") {
            repository.updateClientBalanceAdjustment(summary.client, 0.0, "রিসেট (মূল হিসাবে ফেরা)")
            _activeEditTarget.value = null
        }

    fun saveCompanyBalance(
        targetDue: Double,
        onDone: () -> Unit = {},
    ) {
        val cs = ledgerState.value.companySummary
        val newAdjustment = targetDue - cs.rawNetDue
        val label = when {
            targetDue > 0.5 -> "কোম্পানির পাওনা ${BanglaFormat.formatTaka(targetDue)}"
            targetDue < -0.5 -> "কোম্পানিতে অগ্রিম ${BanglaFormat.formatTaka(-targetDue)}"
            else -> "পরিশোধিত (৳০)"
        }
        runAction("কোম্পানির হিসাব আপডেট: $label", onDone) {
            repository.updateCompanyBalanceAdjustment(newAdjustment, label)
            _activeEditTarget.value = null
        }
    }

    fun resetCompanyBalanceAdjustment() =
        runAction("কোম্পানির হিসাব সমন্বয় রিসেট হয়েছে") {
            repository.updateCompanyBalanceAdjustment(0.0, "রিসেট (মূল হিসাবে ফেরা)")
            _activeEditTarget.value = null
        }

    fun saveSale(
        clientId: String,
        dateKey: String,
        sector: String,
        lines: List<SaleLineInput>,
        laborBill: Double = 0.0,
        paidNow: Double = 0.0,
        paymentMethod: String = "CASH",
        forwardToCompany: Boolean = false,
        note: String,
        onDone: () -> Unit = {},
    ) {
        val idempotencyId = "SL-${UUID.randomUUID()}"
        val msg = when {
            paidNow <= 0.0 -> "বাকি বিক্রি সংরক্ষিত হয়েছে — রসিদ ইমেজ তৈরি হয়েছে"
            else -> "বিক্রি ও জমার হিসাব আপডেট হয়েছে — রসিদ ইমেজ তৈরি হয়েছে"
        }
        runAction(msg, onDone) {
            val saved = repository.addSale(
                clientId = clientId,
                dateKey = dateKey,
                sector = sector,
                lines = lines,
                laborBill = laborBill,
                paidNow = paidNow,
                paymentMethod = paymentMethod,
                forwardToCompany = forwardToCompany,
                note = note,
                idempotencyId = idempotencyId,
            )
            val freshRaw = repository.getRawSnapshotOnce()
            val freshState = BusinessCalculator.compute(freshRaw)
            val freshSale = freshState.salesWithItems.find { it.sale.id == saved.sale.id } ?: saved
            val freshClient = freshState.clientSummaryById(clientId)
            _activeReceiptSlip.value = ReceiptImageGenerator.fromSale(freshRaw, freshSale, freshClient)
            _activeReceiptTarget.value = EditSlipTarget.Sale(freshSale)
        }
    }

    fun updateSale(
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
        onDone: () -> Unit = {},
    ) = runAction("বিক্রি স্লিপ সফলভাবে আপডেট হয়েছে", onDone) {
        val updated = repository.updateSale(
            existingSale = existingSale,
            newClientId = newClientId,
            newDateKey = newDateKey,
            newSector = newSector,
            newLines = newLines,
            newLaborBill = newLaborBill,
            newPaidNow = newPaidNow,
            newPaymentMethod = newPaymentMethod,
            newForwardToCompany = newForwardToCompany,
            newNote = newNote,
        )
        val freshRaw = repository.getRawSnapshotOnce()
        val freshState = BusinessCalculator.compute(freshRaw)
        val freshSale = freshState.salesWithItems.find { it.sale.id == updated.sale.id } ?: updated
        val freshClient = freshState.clientSummaryById(newClientId)
        _activeEditTarget.value = null
        val receiptTarget = _activeReceiptTarget.value
        if (receiptTarget is EditSlipTarget.Sale && receiptTarget.saleWithItems.sale.id == existingSale.id) {
            _activeReceiptSlip.value = ReceiptImageGenerator.fromSale(freshRaw, freshSale, freshClient)
            _activeReceiptTarget.value = EditSlipTarget.Sale(freshSale)
        }
    }

    fun cancelSale(sale: SaleEntity, reason: String = "ভুল এন্ট্রি বাতিল") =
        runAction("বিক্রি এন্ট্রি বাতিল ও হিসাব পুনঃগণনা হয়েছে") {
            repository.cancelSale(sale, reason)
            val edit = _activeEditTarget.value
            if (edit is EditSlipTarget.Sale && edit.saleWithItems.sale.id == sale.id) _activeEditTarget.value = null
            val receipt = _activeReceiptTarget.value
            if (receipt is EditSlipTarget.Sale && receipt.saleWithItems.sale.id == sale.id) {
                _activeReceiptSlip.value = null
                _activeReceiptTarget.value = null
            }
        }

    fun saveClientPayment(
        clientId: String,
        dateKey: String,
        amount: Double,
        method: String,
        note: String,
        forwardToCompany: Boolean,
        onDone: () -> Unit = {},
    ) {
        val idempotencyId = "PM-${UUID.randomUUID()}"
        val msg = if (forwardToCompany) {
            "টাকা জমা ও সরাসরি কোম্পানিতে পরিশোধ হিসেবে যুক্ত হয়েছে"
        } else {
            "টাকা জমা সংরক্ষিত হয়েছে, বকেয়া আপডেট হয়েছে"
        }
        runAction(msg, onDone) {
            val saved = repository.addClientPayment(clientId, dateKey, amount, method, note, forwardToCompany, idempotencyId)
            val freshRaw = repository.getRawSnapshotOnce()
            val freshState = BusinessCalculator.compute(freshRaw)
            val freshClient = freshState.clientSummaryById(clientId)
            _activeReceiptSlip.value = ReceiptImageGenerator.fromClientPayment(
                freshRaw, saved, freshClient?.client?.name ?: "অজানা ক্লায়েন্ট", freshClient
            )
            _activeReceiptTarget.value = EditSlipTarget.ClientPayment(saved)
        }
    }

    fun updateClientPayment(
        existing: ClientPaymentEntity,
        newDateKey: String,
        newAmount: Double,
        newMethod: String,
        newForwardToCompany: Boolean,
        newNote: String,
        onDone: () -> Unit = {},
    ) = runAction("পেমেন্ট স্লিপ সফলভাবে আপডেট হয়েছে", onDone) {
        val updated = repository.updateClientPayment(
            existing = existing,
            newDateKey = newDateKey,
            newAmount = newAmount,
            newMethod = newMethod,
            newForwardToCompany = newForwardToCompany,
            newNote = newNote,
        )
        val freshRaw = repository.getRawSnapshotOnce()
        val freshState = BusinessCalculator.compute(freshRaw)
        val freshClient = freshState.clientSummaryById(existing.clientId)
        _activeEditTarget.value = null
        val receiptTarget = _activeReceiptTarget.value
        if (receiptTarget is EditSlipTarget.ClientPayment && receiptTarget.payment.id == existing.id) {
            _activeReceiptSlip.value = ReceiptImageGenerator.fromClientPayment(
                freshRaw, updated, freshClient?.client?.name ?: "অজানা ক্লায়েন্ট", freshClient
            )
            _activeReceiptTarget.value = EditSlipTarget.ClientPayment(updated)
        }
    }

    fun cancelClientPayment(payment: ClientPaymentEntity) =
        runAction("পেমেন্ট বাতিল ও বকেয়া পুনঃগণনা হয়েছে") {
            repository.cancelClientPayment(payment)
            val edit = _activeEditTarget.value
            if (edit is EditSlipTarget.ClientPayment && edit.payment.id == payment.id) _activeEditTarget.value = null
            val receipt = _activeReceiptTarget.value
            if (receipt is EditSlipTarget.ClientPayment && receipt.payment.id == payment.id) {
                _activeReceiptSlip.value = null
                _activeReceiptTarget.value = null
            }
        }

    fun saveCompanyPurchase(
        companyName: String,
        dateKey: String,
        category: EggCategoryEntity,
        quantity: Int,
        unitBuyPrice: Double,
        paidNow: Double,
        method: String,
        note: String,
        onDone: () -> Unit = {},
    ) {
        val idempotencyId = "CP-${UUID.randomUUID()}"
        runAction("কোম্পানি ক্রয় ও স্টক আপডেট হয়েছে", onDone) {
            repository.addCompanyPurchase(
                companyName, dateKey, category, quantity, unitBuyPrice, paidNow, method, note, idempotencyId
            )
        }
    }

    fun saveBulkCompanyPurchases(
        companyName: String,
        dateKey: String,
        lines: List<PurchaseLineInput>,
        laborBill: Double = 0.0,
        paidNow: Double,
        method: String,
        note: String,
        onDone: () -> Unit = {},
    ) = runAction("সব ডিমের ক্রয় হিসাব ও কোম্পানির পাওনা আপডেট হয়েছে", onDone) {
        val created = repository.addBulkCompanyPurchases(companyName, dateKey, lines, laborBill, paidNow, method, note)
        if (created.isNotEmpty()) {
            val freshRaw = repository.getRawSnapshotOnce()
            val freshState = BusinessCalculator.compute(freshRaw)
            _activeReceiptSlip.value = if (created.size == 1) {
                _activeReceiptTarget.value = EditSlipTarget.CompanyPurchase(created.first())
                ReceiptImageGenerator.fromCompanyPurchase(freshRaw, created.first(), freshState.companySummary.totalDueAmount)
            } else {
                _activeReceiptTarget.value = null
                ReceiptImageGenerator.fromBulkCompanyPurchases(freshRaw, created, freshState.companySummary.totalDueAmount)
            }
        }
    }

    fun updateCompanyPurchase(
        purchase: CompanyPurchaseEntity,
        newDateKey: String,
        newQuantity: Int,
        newUnitBuyPrice: Double,
        newLaborBill: Double = purchase.laborBill,
        newPaidAmount: Double,
        newNote: String,
        newCompanyName: String = purchase.companyName,
        onDone: () -> Unit = {},
    ) = runAction("ক্রয়মূল্য, লেবার বিল ও কোম্পানির পাওনা পুনঃগণনা হয়েছে", onDone) {
        repository.updateCompanyPurchase(
            purchase = purchase,
            newDateKey = newDateKey,
            newQuantity = newQuantity,
            newUnitBuyPrice = newUnitBuyPrice,
            newLaborBill = newLaborBill,
            newPaidAmount = newPaidAmount,
            newNote = newNote,
            newCompanyName = newCompanyName,
        )
        val freshRaw = repository.getRawSnapshotOnce()
        val freshState = BusinessCalculator.compute(freshRaw)
        val freshPurchase = freshRaw.companyPurchases.find { it.id == purchase.id }
        _activeEditTarget.value = null
        val receiptTarget = _activeReceiptTarget.value
        if (freshPurchase != null && receiptTarget is EditSlipTarget.CompanyPurchase && receiptTarget.purchase.id == purchase.id) {
            _activeReceiptSlip.value = ReceiptImageGenerator.fromCompanyPurchase(
                freshRaw, freshPurchase, freshState.companySummary.totalDueAmount
            )
            _activeReceiptTarget.value = EditSlipTarget.CompanyPurchase(freshPurchase)
        }
    }

    fun cancelCompanyPurchase(purchase: CompanyPurchaseEntity) =
        runAction("কোম্পানি ক্রয় বাতিল ও স্টক পুনঃগণনা হয়েছে") {
            repository.cancelCompanyPurchase(purchase)
            val edit = _activeEditTarget.value
            if (edit is EditSlipTarget.CompanyPurchase && edit.purchase.id == purchase.id) _activeEditTarget.value = null
            val receipt = _activeReceiptTarget.value
            if (receipt is EditSlipTarget.CompanyPurchase && receipt.purchase.id == purchase.id) {
                _activeReceiptSlip.value = null
                _activeReceiptTarget.value = null
            }
        }

    fun saveCompanyPayment(
        dateKey: String,
        amount: Double,
        method: String,
        note: String,
        onDone: () -> Unit = {},
    ) {
        val idempotencyId = "KP-${UUID.randomUUID()}"
        runAction("কোম্পানির পরিশোধ সংরক্ষিত হয়েছে", onDone) {
            val saved = repository.addCompanyPayment(dateKey, amount, method, note, idempotencyId)
            val freshRaw = repository.getRawSnapshotOnce()
            val freshState = BusinessCalculator.compute(freshRaw)
            _activeReceiptSlip.value = ReceiptImageGenerator.fromCompanyPayment(
                freshRaw, saved, freshState.companySummary.totalDueAmount
            )
            _activeReceiptTarget.value = EditSlipTarget.CompanyPayment(saved)
        }
    }

    fun updateCompanyPayment(
        existing: CompanyPaymentEntity,
        newDateKey: String,
        newAmount: Double,
        newMethod: String,
        newNote: String,
        onDone: () -> Unit = {},
    ) = runAction("কোম্পানি পরিশোধ স্লিপ আপডেট হয়েছে", onDone) {
        val updated = repository.updateCompanyPayment(
            existing = existing,
            newDateKey = newDateKey,
            newAmount = newAmount,
            newMethod = newMethod,
            newNote = newNote,
        )
        val freshRaw = repository.getRawSnapshotOnce()
        val freshState = BusinessCalculator.compute(freshRaw)
        _activeEditTarget.value = null
        val receiptTarget = _activeReceiptTarget.value
        if (receiptTarget is EditSlipTarget.CompanyPayment && receiptTarget.payment.id == existing.id) {
            _activeReceiptSlip.value = ReceiptImageGenerator.fromCompanyPayment(
                freshRaw, updated, freshState.companySummary.totalDueAmount
            )
            _activeReceiptTarget.value = EditSlipTarget.CompanyPayment(updated)
        }
    }

    fun cancelCompanyPayment(payment: CompanyPaymentEntity) =
        runAction("কোম্পানি পেমেন্ট বাতিল করা হয়েছে") {
            repository.cancelCompanyPayment(payment)
            val edit = _activeEditTarget.value
            if (edit is EditSlipTarget.CompanyPayment && edit.payment.id == payment.id) _activeEditTarget.value = null
            val receipt = _activeReceiptTarget.value
            if (receipt is EditSlipTarget.CompanyPayment && receipt.payment.id == payment.id) {
                _activeReceiptSlip.value = null
                _activeReceiptTarget.value = null
            }
        }

    fun saveStockAdjustment(
        category: EggCategoryEntity,
        dateKey: String,
        quantityChange: Int,
        reason: String,
        onDone: () -> Unit = {},
    ) {
        val idempotencyId = "AD-${UUID.randomUUID()}"
        runAction("স্টক সমন্বয় সংরক্ষিত হয়েছে", onDone) {
            repository.addStockAdjustment(category, dateKey, quantityChange, reason, idempotencyId)
        }
    }

    fun updateStockAdjustment(
        existing: StockAdjustmentEntity,
        newDateKey: String,
        newQuantityChange: Int,
        newReason: String,
        onDone: () -> Unit = {},
    ) = runAction("স্টক সমন্বয় আপডেট হয়েছে", onDone) {
        repository.updateStockAdjustment(existing, newDateKey, newQuantityChange, newReason)
    }

    fun cancelStockAdjustment(adj: StockAdjustmentEntity) =
        runAction("স্টক সমন্বয় বাতিল করা হয়েছে") {
            repository.cancelStockAdjustment(adj)
        }

    fun saveExpense(
        dateKey: String,
        category: String,
        title: String,
        amount: Double,
        note: String,
        onDone: () -> Unit = {},
    ) {
        val idempotencyId = "EX-${UUID.randomUUID()}"
        runAction("খরচ যোগ হয়েছে, নিট লাভ আপডেট হয়েছে", onDone) {
            repository.addExpense(dateKey, category, title, amount, note, idempotencyId)
        }
    }

    fun updateExpense(
        existing: ExpenseEntity,
        newDateKey: String,
        newCategory: String,
        newTitle: String,
        newAmount: Double,
        newNote: String,
        onDone: () -> Unit = {},
    ) = runAction("খরচের হিসাব আপডেট হয়েছে", onDone) {
        repository.updateExpense(existing, newDateKey, newCategory, newTitle, newAmount, newNote)
    }

    fun cancelExpense(expense: ExpenseEntity) =
        runAction("খরচ বাতিল ও নিট লাভ পুনঃগণনা হয়েছে") {
            repository.cancelExpense(expense)
        }

    fun saveBusinessProfile(businessName: String, companyName: String, phone: String, address: String) =
        runAction("ব্যবসার তথ্য সংরক্ষিত হয়েছে") {
            repository.updateBusinessProfile(businessName, companyName, phone, address)
        }

    fun setAutoBackupEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSetting(SettingKeys.AUTO_BACKUP_ENABLED, if (enabled) "true" else "false")
            postMessage(if (enabled) "দৈনিক স্বয়ংক্রিয় ব্যাকআপ চালু হয়েছে" else "স্বয়ংক্রিয় ব্যাকআপ বন্ধ করা হয়েছে")
        }
    }

    fun setAutoForwardToCompany(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSetting(SettingKeys.AUTO_FORWARD_TO_COMPANY, if (enabled) "true" else "false")
            postMessage(
                if (enabled) "ক্লায়েন্টের টাকা সরাসরি কোম্পানিতে যোগ করা চালু হয়েছে"
                else "সরাসরি কোম্পানিতে যোগ করা বন্ধ করা হয়েছে"
            )
        }
    }

    // --- Local Backup Snapshots & File Import/Export ---
    fun createLocalSnapshot() = runAction("ফোনে নিরাপদ ব্যাকআপ সংরক্ষিত হয়েছে") {
        repository.createInternalBackupSnapshot("INTERNAL_MANUAL")
    }

    fun deleteLocalSnapshot(snapshot: BackupSnapshotEntity) {
        viewModelScope.launch {
            repository.deleteInternalSnapshot(snapshot)
            postMessage("পুরোনো ব্যাকআপ মুছে ফেলা হয়েছে")
        }
    }

    fun restoreFromLocalSnapshot(snapshot: BackupSnapshotEntity) {
        viewModelScope.launch {
            try {
                val json = withContext(Dispatchers.IO) { File(snapshot.filePath).readText(Charsets.UTF_8) }
                val parsed = BackupSerializer.parseAndVerify(json).getOrThrow()
                repository.restoreFromVerifiedBackup(parsed, snapshot.fileName)
                postMessage("ব্যাকআপ থেকে ${BanglaFormat.formatInteger(parsed.recordCount)}টি রেকর্ড সফলভাবে রিস্টোর হয়েছে!")
            } catch (e: Exception) {
                postMessage("রিস্টোর ব্যর্থ: ${e.message}")
            }
        }
    }

    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val raw = repository.getRawSnapshotOnce()
                val (json, _) = BackupSerializer.serialize(raw)
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { os ->
                        os.write(json.toByteArray(Charsets.UTF_8))
                    } ?: error("ফাইল লিখতে সমস্যা হয়েছে।")
                }
                repository.createInternalBackupSnapshot("EXPORTED_FILE")
                postMessage("ব্যাকআপ ফাইল সফলভাবে এক্সপোর্ট হয়েছে")
            } catch (e: Exception) {
                postMessage("এক্সপোর্ট ব্যর্থ: ${e.message}")
            }
        }
    }

    fun importBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val json = withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                        it.readText()
                    } ?: error("ফাইল পড়া যায়নি।")
                }
                val parsed = BackupSerializer.parseAndVerify(json).getOrThrow()
                repository.restoreFromVerifiedBackup(parsed, "ফাইল ইমপোর্ট")
                postMessage("ফাইল থেকে ${BanglaFormat.formatInteger(parsed.recordCount)}টি রেকর্ড রিস্টোর হয়েছে!")
            } catch (e: Exception) {
                postMessage("ইমপোর্ট ব্যর্থ: ${e.message}")
            }
        }
    }

    // --- Google Drive Backup, Restore & Client Statement Upload ---
    private suspend fun restoreSavedDriveSessionSilently() {
        try {
            val raw = repository.rawLedgerFlow.first()
            if (raw.driveAccountEmail.isNotBlank()) {
                _driveState.update {
                    it.copy(
                        userInfo = GoogleUserInfo(email = raw.driveAccountEmail, name = raw.driveAccountName),
                    )
                }
            }
            val silentToken = driveManager.trySilentToken()
            if (!silentToken.isNullOrBlank()) {
                onDriveAuthorized(silentToken, notifyMessage = false)
            }
        } catch (_: Exception) {
            // Silent check never interrupts startup
        }
    }

    fun connectGoogleDrive(activity: Activity, afterAuth: (() -> Unit)? = null) {
        pendingDriveActionAfterAuth = afterAuth
        _driveState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = "Google Account-এর সাথে সংযোগ হচ্ছে...") }
        viewModelScope.launch {
            when (val outcome = driveManager.requestAuthorization(activity)) {
                is AuthFlowOutcome.Authorized -> onDriveAuthorized(outcome.accessToken, notifyMessage = true)
                is AuthFlowOutcome.NeedsConsent -> {
                    _driveState.update { it.copy(isBusy = false, statusMessage = "অনুমোদন স্ক্রিনে সম্মতি দিন...") }
                    _pendingConsentIntent.tryEmit(outcome.result)
                }
                is AuthFlowOutcome.Failed -> {
                    pendingDriveActionAfterAuth = null
                    _driveState.update { it.copy(isBusy = false, errorMessage = outcome.messageBn, statusMessage = null) }
                    postMessage(outcome.messageBn)
                }
            }
        }
    }

    fun handleDriveConsentUnavailable() {
        pendingDriveActionAfterAuth = null
        val msg = "Google অনুমোদন স্ক্রিন খোলা যায়নি। আবার চেষ্টা করুন।"
        _driveState.update { it.copy(isBusy = false, errorMessage = msg, statusMessage = null) }
        postMessage(msg)
    }

    fun handleDriveConsentResult(resultCode: Int, data: Intent?) {
        if (resultCode != Activity.RESULT_OK) {
            pendingDriveActionAfterAuth = null
            val msg = "Google Account অনুমোদন বাতিল করা হয়েছে।"
            _driveState.update { it.copy(isBusy = false, errorMessage = msg, statusMessage = null) }
            postMessage(msg)
            return
        }
        val result = driveManager.extractTokenFromIntent(data)
        result.onSuccess { token ->
            viewModelScope.launch { onDriveAuthorized(token, notifyMessage = true) }
        }.onFailure { err ->
            pendingDriveActionAfterAuth = null
            val msg = "Google Drive অনুমোদন সম্পন্ন হয়নি: ${err.message}"
            _driveState.update { it.copy(isBusy = false, errorMessage = msg, statusMessage = null) }
            postMessage(msg)
        }
    }

    private suspend fun onDriveAuthorized(token: String, notifyMessage: Boolean) {
        val userInfo = driveManager.fetchUserInfo(token).getOrNull()
        if (userInfo != null && userInfo.email.isNotBlank()) {
            repository.saveDriveAccountInfo(userInfo.email, userInfo.name)
        }
        val backupsResult = driveManager.listBackups(token)
        val listError = backupsResult.exceptionOrNull()?.message
        _driveState.update {
            it.copy(
                isConnected = true,
                isBusy = false,
                accessToken = token,
                userInfo = userInfo ?: it.userInfo,
                backups = backupsResult.getOrDefault(it.backups),
                statusMessage = if (listError == null) "Google Drive সফলভাবে সংযুক্ত হয়েছে" else null,
                errorMessage = listError,
            )
        }
        if (notifyMessage && listError == null) {
            postMessage("Google Drive সংযুক্ত হয়েছে")
        }
        val followUp = pendingDriveActionAfterAuth
        pendingDriveActionAfterAuth = null
        followUp?.invoke()
    }

    /** Executes a Drive API block with automatic one-shot HTTP 401 token refresh & retry. */
    private suspend fun <T> executeWithTokenRefresh(
        activity: Activity,
        retryAfterInteractiveAuth: () -> Unit,
        block: suspend (String) -> Result<T>,
    ): Result<T>? {
        val currentToken = _driveState.value.accessToken
        if (currentToken.isNullOrBlank()) {
            connectGoogleDrive(activity, retryAfterInteractiveAuth)
            return null
        }
        val firstAttempt = block(currentToken)
        val err = firstAttempt.exceptionOrNull()
        if (err is DriveApiException && err.isUnauthorized) {
            driveManager.clearCachedToken(currentToken)
            val refreshed = driveManager.trySilentToken()
            if (!refreshed.isNullOrBlank()) {
                _driveState.update { it.copy(accessToken = refreshed, isConnected = true) }
                return block(refreshed)
            }
            connectGoogleDrive(activity, retryAfterInteractiveAuth)
            return null
        }
        return firstAttempt
    }

    fun disconnectGoogleDrive() {
        val token = _driveState.value.accessToken
        viewModelScope.launch {
            if (!token.isNullOrBlank()) {
                driveManager.clearCachedToken(token)
            }
            repository.clearDriveAccountInfo()
            _driveState.value = DriveUiState(statusMessage = "Google Account সংযোগ বিচ্ছিন্ন করা হয়েছে")
            postMessage("Google Account বিচ্ছিন্ন করা হয়েছে")
        }
    }

    fun refreshDriveBackups(activity: Activity) {
        viewModelScope.launch {
            _driveState.update { it.copy(isBusy = true, errorMessage = null) }
            val result = executeWithTokenRefresh(
                activity = activity,
                retryAfterInteractiveAuth = { refreshDriveBackups(activity) },
            ) { token -> driveManager.listBackups(token) } ?: return@launch

            result.onSuccess { list ->
                _driveState.update {
                    it.copy(
                        isBusy = false,
                        backups = list,
                        statusMessage = "${BanglaFormat.formatInteger(list.size)}টি ব্যাকআপ পাওয়া গেছে",
                        errorMessage = null,
                    )
                }
            }.onFailure { e ->
                _driveState.update { it.copy(isBusy = false, errorMessage = e.message) }
            }
        }
    }

    fun backupNowToGoogleDrive(activity: Activity) {
        viewModelScope.launch {
            _driveState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = "Google Drive-এ ব্যাকআপ আপলোড হচ্ছে...") }
            try {
                val now = System.currentTimeMillis()
                val raw = repository.getRawSnapshotOnce()
                val (json, checksum) = BackupSerializer.serialize(raw, now)
                val recordCount = raw.clients.size + raw.sales.size + raw.clientPayments.size +
                    raw.companyPurchases.size + raw.companyPayments.size + raw.stockAdjustments.size + raw.expenses.size
                val fileName = "dim_hisab_backup_${BanglaFormat.dateKeyFromMillis(now)}_${now % 100000}.json"
                val desc = "Records:$recordCount|SHA:${checksum.take(12)}"

                val uploadRes = executeWithTokenRefresh(
                    activity = activity,
                    retryAfterInteractiveAuth = { backupNowToGoogleDrive(activity) },
                ) { token -> driveManager.uploadBackup(token, fileName, json, desc) } ?: return@launch

                val uploaded = uploadRes.getOrThrow()
                repository.recordDriveBackupSuccess(uploaded.name, now)
                repository.createInternalBackupSnapshot("INTERNAL_MANUAL")

                val activeToken = _driveState.value.accessToken
                val refreshed = if (!activeToken.isNullOrBlank()) {
                    driveManager.listBackups(activeToken).getOrDefault(listOf(uploaded) + _driveState.value.backups)
                } else {
                    listOf(uploaded) + _driveState.value.backups
                }
                _driveState.update {
                    it.copy(
                        isBusy = false,
                        backups = refreshed,
                        statusMessage = "Google Drive ব্যাকআপ সম্পন্ন (${BanglaFormat.formatInteger(recordCount)}টি রেকর্ড)",
                        errorMessage = null,
                    )
                }
                postMessage("Google Drive-এ ব্যাকআপ সফলভাবে সংরক্ষিত হয়েছে!")
            } catch (e: Exception) {
                val msg = e.message ?: "Google Drive ব্যাকআপ ব্যর্থ হয়েছে।"
                _driveState.update {
                    it.copy(isBusy = false, errorMessage = msg, statusMessage = null)
                }
                postMessage(msg)
            }
        }
    }

    /** Uploads a client's Bengali PDF statement directly into the user's Google Drive folder. */
    fun uploadClientStatementToDrive(
        activity: Activity,
        summary: ClientSummary,
        pdfFile: File,
        periodLabel: String,
    ) {
        viewModelScope.launch {
            _driveState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = "${summary.client.name}-এর হিসাব Google Drive-এ আপলোড হচ্ছে...") }
            try {
                val bytes = withContext(Dispatchers.IO) { pdfFile.readBytes() }
                val desc = "ক্লায়েন্ট: ${summary.client.name} | $periodLabel"
                val uploadRes = executeWithTokenRefresh(
                    activity = activity,
                    retryAfterInteractiveAuth = { uploadClientStatementToDrive(activity, summary, pdfFile, periodLabel) },
                ) { token ->
                    driveManager.uploadVisibleStatement(
                        accessToken = token,
                        fileName = pdfFile.name,
                        mimeType = "application/pdf",
                        contentBytes = bytes,
                        description = desc,
                    )
                } ?: return@launch

                val uploaded = uploadRes.getOrThrow()
                val msg = "${summary.client.name}-এর হিসাব Google Drive/${GoogleDriveBackupManager.VISIBLE_FOLDER_NAME} ফোল্ডারে সেভ হয়েছে!"
                _driveState.update {
                    it.copy(isBusy = false, statusMessage = "${uploaded.name} আপলোড সম্পন্ন", errorMessage = null)
                }
                postMessage(msg)
            } catch (e: Exception) {
                val msg = e.message ?: "ক্লায়েন্ট হিসাব Google Drive-এ আপলোড ব্যর্থ হয়েছে।"
                _driveState.update { it.copy(isBusy = false, errorMessage = msg, statusMessage = null) }
                postMessage(msg)
            }
        }
    }

    fun restoreFromGoogleDrive(activity: Activity, file: DriveBackupFile) {
        viewModelScope.launch {
            _driveState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = "Google Drive থেকে ডাউনলোড ও যাচাই হচ্ছে...") }
            try {
                val downloadRes = executeWithTokenRefresh(
                    activity = activity,
                    retryAfterInteractiveAuth = { restoreFromGoogleDrive(activity, file) },
                ) { token -> driveManager.downloadBackup(token, file.id) } ?: return@launch

                val json = downloadRes.getOrThrow()
                val parsed = BackupSerializer.parseAndVerify(json).getOrThrow()
                repository.restoreFromVerifiedBackup(parsed, "Google Drive: ${file.name}")
                _driveState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = "সফলভাবে ${BanglaFormat.formatInteger(parsed.recordCount)}টি রেকর্ড রিস্টোর হয়েছে!",
                        errorMessage = null,
                    )
                }
                postMessage("Google Drive থেকে সব হিসাব রিস্টোর হয়েছে!")
            } catch (e: Exception) {
                val msg = "রিস্টোর ব্যর্থ: ${e.message}"
                _driveState.update { it.copy(isBusy = false, errorMessage = msg, statusMessage = null) }
                postMessage(msg)
            }
        }
    }

    fun deleteDriveBackup(activity: Activity, file: DriveBackupFile) {
        viewModelScope.launch {
            _driveState.update { it.copy(isBusy = true, errorMessage = null) }
            val result = executeWithTokenRefresh(
                activity = activity,
                retryAfterInteractiveAuth = { deleteDriveBackup(activity, file) },
            ) { token -> driveManager.deleteBackup(token, file.id) } ?: return@launch

            result.onSuccess {
                val updated = _driveState.value.backups.filterNot { it.id == file.id }
                _driveState.update { it.copy(isBusy = false, backups = updated, statusMessage = "Drive ব্যাকআপ মুছে ফেলা হয়েছে") }
            }.onFailure { e ->
                _driveState.update { it.copy(isBusy = false, errorMessage = e.message) }
            }
        }
    }

    /** Automatic daily snapshot (local always + Google Drive silently when already authorized). */
    private suspend fun runDailyAutoBackupCheck() {
        try {
            val raw = repository.rawLedgerFlow.first()
            if (!raw.autoBackupEnabled) return
            val hasData = raw.clients.isNotEmpty() || raw.sales.isNotEmpty() || raw.companyPurchases.isNotEmpty()
            if (!hasData) return
            val elapsedMs = System.currentTimeMillis() - raw.lastBackupTime
            val twentyFourHoursMs = 24L * 60L * 60L * 1000L
            if (elapsedMs < twentyFourHoursMs) return

            // Always create a verified internal daily backup
            repository.createInternalBackupSnapshot("INTERNAL_AUTO")

            // If Google Drive is silently authorized, also push daily backup to Drive appDataFolder
            val silentToken = driveManager.trySilentToken()
            if (!silentToken.isNullOrBlank()) {
                val now = System.currentTimeMillis()
                val latestRaw = repository.getRawSnapshotOnce()
                val (json, checksum) = BackupSerializer.serialize(latestRaw, now)
                val fileName = "dim_hisab_backup_auto_${BanglaFormat.dateKeyFromMillis(now)}.json"
                driveManager.uploadBackup(silentToken, fileName, json, "AutoDaily|SHA:${checksum.take(12)}")
                    .onSuccess { repository.recordDriveBackupSuccess(it.name, now) }
            }
        } catch (_: Exception) {
            // Never disrupt app launch for background auto backup errors
        }
    }
}

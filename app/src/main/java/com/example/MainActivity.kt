package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Egg
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.AppScreen
import com.example.ui.EditSlipTarget
import com.example.ui.LedgerViewModel
import com.example.ui.components.EditBalanceDialog
import com.example.ui.components.EditClientPaymentDialog
import com.example.ui.components.EditCompanyPaymentDialog
import com.example.ui.components.EditSaleDialog
import com.example.ui.components.ReceiptSlipDialog
import com.example.ui.screens.BackupScreen
import com.example.ui.screens.ClientPaymentScreen
import com.example.ui.screens.ClientsScreen
import com.example.ui.screens.CompanyPaymentScreen
import com.example.ui.screens.CompanyPurchaseScreen
import com.example.ui.screens.DailySalesScreen
import com.example.ui.screens.EditPurchaseDialog
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.MoreHubScreen
import com.example.ui.screens.PriceSettingsScreen
import com.example.ui.screens.ProfitLossScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StockScreen
import com.example.ui.theme.DimHisabTheme
import com.example.util.BanglaFormat
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            DimHisabTheme {
                DimHisabApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DimHisabApp(
    viewModel: LedgerViewModel = viewModel(),
) {
    val state by viewModel.ledgerState.collectAsStateWithLifecycle()
    val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
    val selectedClientId by viewModel.selectedClientId.collectAsStateWithLifecycle()
    val preselectedSaleClientId by viewModel.preselectedSaleClientId.collectAsStateWithLifecycle()
    val preselectedPaymentClientId by viewModel.preselectedPaymentClientId.collectAsStateWithLifecycle()
    val driveState by viewModel.driveState.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val activeReceiptSlip by viewModel.activeReceiptSlip.collectAsStateWithLifecycle()
    val activeReceiptTarget by viewModel.activeReceiptTarget.collectAsStateWithLifecycle()
    val activeEditTarget by viewModel.activeEditTarget.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    val isExpandedScreen = LocalConfiguration.current.screenWidthDp >= 700

    // Google Drive OAuth consent launcher
    val driveConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.handleDriveConsentResult(result.resultCode, result.data)
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.pendingConsentIntent.collect { authResult ->
            val pending = authResult.pendingIntent
            if (pending != null) {
                try {
                    driveConsentLauncher.launch(IntentSenderRequest.Builder(pending.intentSender).build())
                } catch (_: Exception) {
                    viewModel.handleDriveConsentUnavailable()
                }
            } else {
                viewModel.handleDriveConsentUnavailable()
            }
        }
    }

    // Back handler on secondary screens returns to Dashboard
    if (currentScreen != AppScreen.DASHBOARD && selectedClientId == null) {
        BackHandler {
            viewModel.navigateTo(AppScreen.DASHBOARD)
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.width(300.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState()),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.primary)
                            .padding(horizontal = 20.dp, vertical = 22.dp),
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Egg,
                                    contentDescription = "ডিম ব্যবসার হিসাব",
                                    tint = Color(0xFFFEECC9),
                                    modifier = Modifier.size(32.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = state.raw.businessName,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "মোট স্টক: ${BanglaFormat.formatInteger(state.dashboard.totalStockEggs)} পিস • বকেয়া: ${BanglaFormat.formatTaka(state.dashboard.totalClientDue)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFD0F0E2),
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    AppScreen.drawerMenus.forEach { screen ->
                        val selected = currentScreen == screen
                        NavigationDrawerItem(
                            icon = {
                                Icon(
                                    imageVector = if (selected) screen.selectedIcon else screen.unselectedIcon,
                                    contentDescription = screen.titleBn,
                                )
                            },
                            label = {
                                Text(
                                    text = screen.titleBn,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                )
                            },
                            selected = selected,
                            onClick = {
                                viewModel.navigateTo(screen)
                                scope.launch { drawerState.close() }
                            },
                            colors = NavigationDrawerItemDefaults.colors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                            modifier = Modifier
                                .padding(horizontal = 12.dp, vertical = 2.dp)
                                .testTag("drawer_item_${screen.routeId}"),
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                }
            }
        },
    ) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = if (currentScreen == AppScreen.DASHBOARD) state.raw.businessName else currentScreen.titleBn,
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = { scope.launch { drawerState.open() } },
                            modifier = Modifier.testTag("open_drawer_btn"),
                        ) {
                            Icon(Icons.Rounded.Menu, contentDescription = "মেনু খুলুন")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!isExpandedScreen) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    ) {
                        AppScreen.bottomBarTabs.forEach { tab ->
                            val selected = currentScreen == tab ||
                                (tab == AppScreen.MORE_HUB && currentScreen !in AppScreen.bottomBarTabs)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.navigateTo(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.shortTitleBn,
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.shortTitleBn,
                                        maxLines = 1,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    )
                                },
                                modifier = Modifier.testTag("bottom_tab_${tab.routeId}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (isExpandedScreen) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        AppScreen.bottomBarTabs.forEach { tab ->
                            val selected = currentScreen == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.navigateTo(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.shortTitleBn,
                                    )
                                },
                                label = { Text(tab.shortTitleBn, maxLines = 1) },
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val contentModifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 840.dp)

                    when (currentScreen) {
                        AppScreen.DASHBOARD -> DashboardScreen(
                            state = state,
                            onNavigate = viewModel::navigateTo,
                            onOpenClient = viewModel::openClientDetail,
                            modifier = contentModifier,
                        )
                        AppScreen.DAILY_SALES -> DailySalesScreen(
                            state = state,
                            preselectedClientId = preselectedSaleClientId,
                            onPreselectedConsumed = { viewModel.consumePreselectedSaleClient() },
                            isSaving = isSaving,
                            onSaveSale = viewModel::saveSale,
                            onCancelSale = viewModel::cancelSale,
                            onEditSale = viewModel::startEditSale,
                            onOpenSaleReceipt = viewModel::openSaleReceipt,
                            onQuickAddClient = { name, phone, addr, onDone ->
                                viewModel.addClient(name, phone, addr) { created -> onDone(created.id) }
                            },
                            onError = viewModel::postMessage,
                            modifier = contentModifier,
                        )
                        AppScreen.CLIENTS -> ClientsScreen(
                            state = state,
                            driveState = driveState,
                            selectedClientId = selectedClientId,
                            onOpenClient = viewModel::openClientDetail,
                            onCloseClient = viewModel::closeClientDetail,
                            onAddClient = { name, phone, addr, onDone ->
                                viewModel.addClient(name, phone, addr) { onDone() }
                            },
                            onUpdateClient = viewModel::updateClient,
                            onToggleArchive = viewModel::toggleClientArchive,
                            onStartSaleForClient = viewModel::startSaleForClient,
                            onStartPaymentForClient = viewModel::startPaymentForClient,
                            onOpenSaleReceipt = viewModel::openSaleReceipt,
                            onOpenPaymentReceipt = viewModel::openClientPaymentReceipt,
                            onEditSale = viewModel::startEditSale,
                            onCancelSale = viewModel::cancelSale,
                            onEditPayment = viewModel::startEditClientPayment,
                            onCancelPayment = viewModel::cancelClientPayment,
                            onEditClientBalance = viewModel::startEditClientBalance,
                            onClearClientBalance = { summary -> viewModel.saveClientBalance(summary, 0.0) },
                            onUploadStatementToDrive = viewModel::uploadClientStatementToDrive,
                            onOpenBackupScreen = { viewModel.navigateTo(AppScreen.BACKUP) },
                            onMessage = viewModel::postMessage,
                            modifier = contentModifier,
                        )
                        AppScreen.CLIENT_PAYMENT -> ClientPaymentScreen(
                            state = state,
                            preselectedClientId = preselectedPaymentClientId,
                            onPreselectedConsumed = { viewModel.consumePreselectedPaymentClient() },
                            isSaving = isSaving,
                            onSavePayment = viewModel::saveClientPayment,
                            onCancelPayment = viewModel::cancelClientPayment,
                            onEditPayment = viewModel::startEditClientPayment,
                            onOpenPaymentReceipt = viewModel::openClientPaymentReceipt,
                            onError = viewModel::postMessage,
                            modifier = contentModifier,
                        )
                        AppScreen.COMPANY_PURCHASE -> CompanyPurchaseScreen(
                            state = state,
                            isSaving = isSaving,
                            onSaveBulkPurchases = viewModel::saveBulkCompanyPurchases,
                            onUpdatePurchase = { purchase, newDate, newQty, newPrice, newLabor, newPaid, newNote, newCompanyName, onDone ->
                                viewModel.updateCompanyPurchase(
                                    purchase = purchase,
                                    newDateKey = newDate,
                                    newQuantity = newQty,
                                    newUnitBuyPrice = newPrice,
                                    newLaborBill = newLabor,
                                    newPaidAmount = newPaid,
                                    newNote = newNote,
                                    newCompanyName = newCompanyName,
                                    onDone = onDone,
                                )
                            },
                            onCancelPurchase = viewModel::cancelCompanyPurchase,
                            onOpenPurchaseReceipt = viewModel::openCompanyPurchaseReceipt,
                            onError = viewModel::postMessage,
                            modifier = contentModifier,
                        )
                        AppScreen.COMPANY_PAYMENT -> CompanyPaymentScreen(
                            state = state,
                            isSaving = isSaving,
                            onSavePayment = viewModel::saveCompanyPayment,
                            onCancelPayment = viewModel::cancelCompanyPayment,
                            onEditPayment = viewModel::startEditCompanyPayment,
                            onOpenPaymentReceipt = viewModel::openCompanyPaymentReceipt,
                            onEditCompanyBalance = viewModel::startEditCompanyBalance,
                            onClearCompanyBalance = { viewModel.saveCompanyBalance(0.0) },
                            onToggleAutoForward = viewModel::setAutoForwardToCompany,
                            onError = viewModel::postMessage,
                            modifier = contentModifier,
                        )
                        AppScreen.STOCK -> StockScreen(
                            state = state,
                            onSaveAdjustment = viewModel::saveStockAdjustment,
                            onUpdateAdjustment = viewModel::updateStockAdjustment,
                            onCancelAdjustment = viewModel::cancelStockAdjustment,
                            modifier = contentModifier,
                        )
                        AppScreen.PRICE_SETTINGS -> PriceSettingsScreen(
                            state = state,
                            onUpdatePrice = { cat, buyPrice, sellPrice, threshold ->
                                viewModel.updateCategoryPrice(
                                    category = cat,
                                    sellPrice = sellPrice,
                                    buyPrice = buyPrice,
                                    threshold = threshold,
                                )
                            },
                            onError = viewModel::postMessage,
                            modifier = contentModifier,
                        )
                        AppScreen.PROFIT_LOSS -> ProfitLossScreen(
                            state = state,
                            isSaving = isSaving,
                            onAddExpense = viewModel::saveExpense,
                            onUpdateExpense = viewModel::updateExpense,
                            onCancelExpense = viewModel::cancelExpense,
                            onError = viewModel::postMessage,
                            modifier = contentModifier,
                        )
                        AppScreen.REPORTS -> ReportsScreen(
                            state = state,
                            onMessage = viewModel::postMessage,
                            modifier = contentModifier,
                        )
                        AppScreen.BACKUP -> BackupScreen(
                            state = state,
                            driveState = driveState,
                            onConnectDrive = { act -> viewModel.connectGoogleDrive(act) },
                            onDisconnectDrive = viewModel::disconnectGoogleDrive,
                            onBackupNowToDrive = viewModel::backupNowToGoogleDrive,
                            onRefreshDriveBackups = viewModel::refreshDriveBackups,
                            onRestoreDriveBackup = viewModel::restoreFromGoogleDrive,
                            onDeleteDriveBackup = viewModel::deleteDriveBackup,
                            onToggleAutoBackup = viewModel::setAutoBackupEnabled,
                            onCreateLocalSnapshot = viewModel::createLocalSnapshot,
                            onRestoreLocalSnapshot = viewModel::restoreFromLocalSnapshot,
                            onDeleteLocalSnapshot = viewModel::deleteLocalSnapshot,
                            onExportBackupUri = viewModel::exportBackupToUri,
                            onImportBackupUri = viewModel::importBackupFromUri,
                            modifier = contentModifier,
                        )
                        AppScreen.SETTINGS -> SettingsScreen(
                            state = state,
                            onSaveBusinessProfile = viewModel::saveBusinessProfile,
                            onToggleAutoForward = viewModel::setAutoForwardToCompany,
                            modifier = contentModifier,
                        )
                        AppScreen.MORE_HUB -> MoreHubScreen(
                            state = state,
                            onNavigate = viewModel::navigateTo,
                            modifier = contentModifier,
                        )
                    }
                }
            }
        }
    }

    activeReceiptSlip?.let { slip ->
        ReceiptSlipDialog(
            slip = slip,
            onMessage = viewModel::postMessage,
            onEdit = if (activeReceiptTarget != null) viewModel::openEditFromActiveSlip else null,
            onDismiss = viewModel::dismissReceiptSlip,
        )
    }

    when (val target = activeEditTarget) {
        is EditSlipTarget.Sale -> EditSaleDialog(
            state = state,
            saleWithItems = target.saleWithItems,
            isSaving = isSaving,
            onDismiss = viewModel::dismissEditTarget,
            onDelete = viewModel::cancelSale,
            onSave = { sale, clientId, dateKey, sector, lines, labor, paidNow, method, forward, note ->
                viewModel.updateSale(
                    existingSale = sale,
                    newClientId = clientId,
                    newDateKey = dateKey,
                    newSector = sector,
                    newLines = lines,
                    newLaborBill = labor,
                    newPaidNow = paidNow,
                    newPaymentMethod = method,
                    newForwardToCompany = forward,
                    newNote = note,
                )
            },
        )
        is EditSlipTarget.ClientPayment -> {
            val clientSummary = state.clientSummaryById(target.payment.clientId)
            EditClientPaymentDialog(
                payment = target.payment,
                clientName = clientSummary?.client?.name ?: "অজানা ক্লায়েন্ট",
                currentClientDue = clientSummary?.totalDue ?: 0.0,
                isSaving = isSaving,
                onDismiss = viewModel::dismissEditTarget,
                onDelete = viewModel::cancelClientPayment,
                onSave = { payment, dateKey, amount, method, forward, note ->
                    viewModel.updateClientPayment(
                        existing = payment,
                        newDateKey = dateKey,
                        newAmount = amount,
                        newMethod = method,
                        newForwardToCompany = forward,
                        newNote = note,
                    )
                },
            )
        }
        is EditSlipTarget.CompanyPurchase -> EditPurchaseDialog(
            purchase = target.purchase,
            onDismiss = viewModel::dismissEditTarget,
            onDelete = viewModel::cancelCompanyPurchase,
            onSave = { newDate, newQty, newPrice, newLabor, newPaid, newNote, newCompanyName ->
                viewModel.updateCompanyPurchase(
                    purchase = target.purchase,
                    newDateKey = newDate,
                    newQuantity = newQty,
                    newUnitBuyPrice = newPrice,
                    newLaborBill = newLabor,
                    newPaidAmount = newPaid,
                    newNote = newNote,
                    newCompanyName = newCompanyName,
                )
            },
        )
        is EditSlipTarget.CompanyPayment -> EditCompanyPaymentDialog(
            payment = target.payment,
            currentCompanyDue = state.companySummary.totalDueAmount,
            isSaving = isSaving,
            onDismiss = viewModel::dismissEditTarget,
            onDelete = viewModel::cancelCompanyPayment,
            onSave = { payment, dateKey, amount, method, note ->
                viewModel.updateCompanyPayment(
                    existing = payment,
                    newDateKey = dateKey,
                    newAmount = amount,
                    newMethod = method,
                    newNote = note,
                )
            },
        )
        is EditSlipTarget.ClientBalance -> {
            val freshSummary = state.clientSummaryById(target.summary.client.id) ?: target.summary
            EditBalanceDialog(
                title = "${freshSummary.client.name} — বকেয়া / অগ্রিম এডিট",
                subtitle = "যেকোনো আটকে থাকা অগ্রিম কাটুন বা সরাসরি বাকি সেট করুন",
                currentTotalDue = freshSummary.totalDue,
                currentAdjustment = freshSummary.balanceAdjustment,
                dueLabel = "বকেয়া",
                advanceLabel = "অগ্রিম জমা",
                isSaving = isSaving,
                onDismiss = viewModel::dismissEditTarget,
                onResetAdjustment = { viewModel.resetClientBalanceAdjustment(freshSummary) },
                onSaveTargetDue = { targetDue -> viewModel.saveClientBalance(freshSummary, targetDue) },
            )
        }
        is EditSlipTarget.CompanyBalance -> {
            val cs = state.companySummary
            EditBalanceDialog(
                title = "${cs.companyName} — বাকি / অগ্রিম এডিট",
                subtitle = "কোম্পানির পাওনা বা অগ্রিম সরাসরি পরিবর্তন অথবা ৳০ করুন",
                currentTotalDue = cs.totalDueAmount,
                currentAdjustment = cs.balanceAdjustment,
                dueLabel = "কোম্পানির পাওনা",
                advanceLabel = "কোম্পানিতে অগ্রিম",
                isSaving = isSaving,
                onDismiss = viewModel::dismissEditTarget,
                onResetAdjustment = viewModel::resetCompanyBalanceAdjustment,
                onSaveTargetDue = { targetDue -> viewModel.saveCompanyBalance(targetDue) },
            )
        }
        null -> Unit
    }
}

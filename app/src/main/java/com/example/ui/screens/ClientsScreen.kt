package com.example.ui.screens

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.ClientEntity
import com.example.data.local.ClientPaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.SaleEntity
import com.example.data.model.ClientSummary
import com.example.data.model.ComputedLedgerState
import com.example.data.model.SaleWithItems
import com.example.export.ReportExporter
import com.example.ui.DriveUiState
import com.example.ui.components.CancelledBadge
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.DateSelectorField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LedgerSummaryRow
import com.example.ui.components.SectionHeader
import com.example.ui.components.SectorBadge
import com.example.ui.theme.LocalLedgerColors
import com.example.util.BanglaFormat
import java.io.File
import kotlin.math.abs

@Composable
fun ClientsScreen(
    state: ComputedLedgerState,
    driveState: DriveUiState,
    selectedClientId: String?,
    onOpenClient: (String) -> Unit,
    onCloseClient: () -> Unit,
    onAddClient: (name: String, phone: String, address: String, onDone: () -> Unit) -> Unit,
    onUpdateClient: (client: ClientEntity, name: String, phone: String, address: String, onDone: () -> Unit) -> Unit,
    onToggleArchive: (client: ClientEntity, archive: Boolean) -> Unit,
    onStartSaleForClient: (String) -> Unit,
    onStartPaymentForClient: (String) -> Unit,
    onOpenSaleReceipt: (SaleWithItems) -> Unit,
    onOpenPaymentReceipt: (ClientPaymentEntity) -> Unit,
    onEditSale: (SaleWithItems) -> Unit,
    onCancelSale: (SaleEntity) -> Unit,
    onEditPayment: (ClientPaymentEntity) -> Unit,
    onCancelPayment: (ClientPaymentEntity) -> Unit,
    onEditClientBalance: (ClientSummary) -> Unit,
    onClearClientBalance: (ClientSummary) -> Unit,
    onUploadStatementToDrive: (Activity, ClientSummary, File, String) -> Unit,
    onOpenBackupScreen: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!selectedClientId.isNullOrBlank()) {
        BackHandler { onCloseClient() }
        val summary = state.clientSummaryById(selectedClientId)
        if (summary != null) {
            ClientDetailScreen(
                state = state,
                driveState = driveState,
                clientId = selectedClientId,
                onBack = onCloseClient,
                onUpdateClient = onUpdateClient,
                onToggleArchive = onToggleArchive,
                onStartSale = { onStartSaleForClient(selectedClientId) },
                onStartPayment = { onStartPaymentForClient(selectedClientId) },
                onOpenSaleReceipt = onOpenSaleReceipt,
                onOpenPaymentReceipt = onOpenPaymentReceipt,
                onEditSale = onEditSale,
                onCancelSale = onCancelSale,
                onEditPayment = onEditPayment,
                onCancelPayment = onCancelPayment,
                onEditClientBalance = onEditClientBalance,
                onClearClientBalance = onClearClientBalance,
                onUploadStatementToDrive = onUploadStatementToDrive,
                onOpenBackupScreen = onOpenBackupScreen,
                onMessage = onMessage,
                modifier = modifier,
            )
            return
        }
    }

    val ledgerColors = LocalLedgerColors.current
    var searchQuery by remember { mutableStateOf("") }
    var showArchived by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }

    val filtered = remember(state.clientSummaries, searchQuery, showArchived) {
        state.clientSummaries.filter { s ->
            s.client.isArchived == showArchived &&
                (searchQuery.isBlank() || s.client.name.contains(searchQuery, ignoreCase = true) || s.client.phone.contains(searchQuery))
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "ক্লায়েন্ট ব্যবস্থাপনা",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = if (state.dashboard.totalClientAdvance > 0.5) {
                            "মোট বকেয়া: ${BanglaFormat.formatTaka(state.dashboard.totalClientDue)} • অগ্রিম: ${BanglaFormat.formatTaka(state.dashboard.totalClientAdvance)}"
                        } else {
                            "মোট বকেয়া: ${BanglaFormat.formatTaka(state.dashboard.totalClientDue)}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = ledgerColors.due,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Button(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.testTag("add_client_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("নতুন যোগ")
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("নাম বা মোবাইল নম্বর দিয়ে খুঁজুন...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "খুঁজুন") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !showArchived,
                    onClick = { showArchived = false },
                    label = { Text("সক্রিয় (${BanglaFormat.formatInteger(state.clientSummaries.count { !it.client.isArchived })})") },
                )
                FilterChip(
                    selected = showArchived,
                    onClick = { showArchived = true },
                    label = { Text("আর্কাইভ (${BanglaFormat.formatInteger(state.clientSummaries.count { it.client.isArchived })})") },
                )
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Groups,
                    title = if (showArchived) "আর্কাইভে কোনো ক্লায়েন্ট নেই" else "কোনো ক্লায়েন্ট পাওয়া যায়নি",
                    subtitle = if (showArchived) "পুরোনো ক্লায়েন্ট আর্কাইভ করলে এখানে দেখা যাবে।" else "যত খুশি ক্লায়েন্ট যোগ করুন ও সবার হিসাব একসাথে রাখুন।",
                    actionLabel = if (!showArchived) "নতুন ক্লায়েন্ট যোগ করুন" else null,
                    onAction = if (!showArchived) ({ showAddDialog = true }) else null,
                )
            }
        } else {
            items(filtered, key = { it.client.id }) { summary ->
                val c = summary.client
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenClient(c.id) }
                        .testTag("client_card_${c.id}"),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(c.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                if (c.phone.isNotBlank() || c.address.isNotBlank()) {
                                    Text(
                                        text = listOf(c.phone, c.address).filter { it.isNotBlank() }.joinToString(" • "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            val (badgeBg, badgeFg, badgeText) = when {
                                summary.hasDue -> Triple(
                                    ledgerColors.dueContainer,
                                    ledgerColors.due,
                                    "বাকি ${BanglaFormat.formatTaka(summary.dueAmount)}",
                                )
                                summary.hasAdvance -> Triple(
                                    ledgerColors.profitContainer,
                                    ledgerColors.profit,
                                    "অগ্রিম ${BanglaFormat.formatTaka(summary.advanceAmount)}",
                                )
                                else -> Triple(
                                    ledgerColors.profitContainer,
                                    ledgerColors.profit,
                                    "পরিশোধিত",
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    color = badgeBg,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .clickable { onEditClientBalance(summary) }
                                        .testTag("client_balance_badge_${c.id}"),
                                ) {
                                    Text(
                                        text = badgeText,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = badgeFg,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { onEditClientBalance(summary) },
                                    modifier = Modifier.testTag("client_edit_balance_${c.id}"),
                                ) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = "বকেয়া বা অগ্রিম এডিট করুন",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MiniStat("সাধারণ ডিম", BanglaFormat.formatTaka(summary.regularSalesTotal), ledgerColors.regularSector)
                            MiniStat("হ্যাচিং ডিম", BanglaFormat.formatTaka(summary.hatchingSalesTotal), ledgerColors.hatchingSector)
                            MiniStat("জমা", BanglaFormat.formatTaka(summary.totalPaid), ledgerColors.profit)
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showAddDialog) {
        QuickClientFormDialog(
            title = "নতুন ক্লায়েন্ট যোগ করুন",
            initialName = "",
            initialPhone = "",
            initialAddress = "",
            onDismiss = { showAddDialog = false },
            onSave = { name, phone, address ->
                onAddClient(name, phone, address) { showAddDialog = false }
            },
        )
    }
}

@Composable
private fun MiniStat(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = color)
    }
}

@Composable
private fun ClientDetailScreen(
    state: ComputedLedgerState,
    driveState: DriveUiState,
    clientId: String,
    onBack: () -> Unit,
    onUpdateClient: (client: ClientEntity, name: String, phone: String, address: String, onDone: () -> Unit) -> Unit,
    onToggleArchive: (client: ClientEntity, archive: Boolean) -> Unit,
    onStartSale: () -> Unit,
    onStartPayment: () -> Unit,
    onOpenSaleReceipt: (SaleWithItems) -> Unit,
    onOpenPaymentReceipt: (ClientPaymentEntity) -> Unit,
    onEditSale: (SaleWithItems) -> Unit,
    onCancelSale: (SaleEntity) -> Unit,
    onEditPayment: (ClientPaymentEntity) -> Unit,
    onCancelPayment: (ClientPaymentEntity) -> Unit,
    onEditClientBalance: (ClientSummary) -> Unit,
    onClearClientBalance: (ClientSummary) -> Unit,
    onUploadStatementToDrive: (Activity, ClientSummary, File, String) -> Unit,
    onOpenBackupScreen: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val summary = state.clientSummaryById(clientId) ?: return
    val client = summary.client
    val ledgerColors = LocalLedgerColors.current
    var showEditDialog by remember { mutableStateOf(false) }
    var filterByDate by remember { mutableStateOf(false) }
    var filterDateKey by remember { mutableStateOf(BanglaFormat.todayKey()) }
    var pendingSaveFile by remember { mutableStateOf<File?>(null) }
    var saleToCancel by remember { mutableStateOf<SaleEntity?>(null) }
    var paymentToCancel by remember { mutableStateOf<ClientPaymentEntity?>(null) }
    var confirmClearAdvance by remember { mutableStateOf(false) }

    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val src = pendingSaveFile
        pendingSaveFile = null
        if (uri != null && src != null) {
            try {
                ReportExporter.copyFileToUri(context, src, uri)
                onMessage("ক্লায়েন্ট হিসাব PDF সফলভাবে সেভ হয়েছে!")
            } catch (e: Exception) {
                onMessage("PDF সেভ ব্যর্থ: ${e.message}")
            }
        }
    }

    val saveCsvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val src = pendingSaveFile
        pendingSaveFile = null
        if (uri != null && src != null) {
            try {
                ReportExporter.copyFileToUri(context, src, uri)
                onMessage("ক্লায়েন্ট হিসাব Excel (CSV) সেভ হয়েছে!")
            } catch (e: Exception) {
                onMessage("CSV সেভ ব্যর্থ: ${e.message}")
            }
        }
    }

    val clientSales = remember(state.salesWithItems, clientId, filterByDate, filterDateKey) {
        state.salesWithItems.filter {
            it.sale.clientId == clientId && (!filterByDate || it.sale.dateKey == filterDateKey)
        }
    }
    val clientPayments = remember(state.raw.clientPayments, clientId, filterByDate, filterDateKey) {
        state.raw.clientPayments.filter {
            it.clientId == clientId && (!filterByDate || it.dateKey == filterDateKey)
        }
    }
    val periodLabel = if (filterByDate) BanglaFormat.formatDateKey(filterDateKey) else "সর্বমোট হিসাব"

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "পেছনে যান")
                    }
                    Column {
                        Text(client.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (client.isArchived) "আর্কাইভ করা ক্লায়েন্ট" else "আইডি: ${client.id.take(10)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row {
                    IconButton(onClick = { showEditDialog = true }) {
                        Icon(Icons.Rounded.Edit, contentDescription = "ক্লায়েন্ট তথ্য পরিবর্তন")
                    }
                    IconButton(onClick = { onToggleArchive(client, !client.isArchived) }) {
                        Icon(
                            imageVector = if (client.isArchived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                            contentDescription = if (client.isArchived) "সক্রিয় করুন" else "আর্কাইভ করুন",
                        )
                    }
                }
            }
        }

        // Contact & Breakdown Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (client.phone.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(client.phone, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (client.address.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(client.address, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (client.phone.isNotBlank() || client.address.isNotBlank()) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    }
                    LedgerSummaryRow("সাধারণ ডিম বিক্রি", BanglaFormat.formatTaka(summary.regularSalesTotal), ledgerColors.regularSector)
                    LedgerSummaryRow("হ্যাচিং ডিম বিক্রি", BanglaFormat.formatTaka(summary.hatchingSalesTotal), ledgerColors.hatchingSector)
                    if (summary.totalLaborBill > 0.0) {
                        LedgerSummaryRow("মোট লেবার বিল (অন্তর্ভুক্ত)", BanglaFormat.formatTaka(summary.totalLaborBill), ledgerColors.warning)
                    }
                    LedgerSummaryRow("মোট বিক্রি", BanglaFormat.formatTaka(summary.totalSales), bold = true)
                    LedgerSummaryRow("মোট টাকা জমা", BanglaFormat.formatTaka(summary.totalPaid), ledgerColors.profit)
                    if (abs(summary.balanceAdjustment) > 0.5) {
                        LedgerSummaryRow(
                            "হিসাব সমন্বয় (ম্যানুয়াল)",
                            (if (summary.balanceAdjustment > 0) "+" else "−") + BanglaFormat.formatTaka(abs(summary.balanceAdjustment)),
                            valueColor = ledgerColors.warning,
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    when {
                        summary.hasDue -> LedgerSummaryRow(
                            "সর্বমোট বকেয়া (কম দিয়েছে)",
                            BanglaFormat.formatTaka(summary.dueAmount),
                            valueColor = ledgerColors.due,
                            bold = true,
                        )
                        summary.hasAdvance -> LedgerSummaryRow(
                            "সর্বমোট অগ্রিম (বেশি দিয়েছে)",
                            BanglaFormat.formatTaka(summary.advanceAmount),
                            valueColor = ledgerColors.profit,
                            bold = true,
                        )
                        else -> LedgerSummaryRow(
                            "সর্বমোট হিসাব",
                            "পরিশোধিত (৳০)",
                            valueColor = ledgerColors.profit,
                            bold = true,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onEditClientBalance(summary) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f).testTag("detail_edit_balance_btn"),
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("বকেয়া/অগ্রিম এডিট", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                        }
                        if (summary.hasAdvance) {
                            FilledTonalButton(
                                onClick = { confirmClearAdvance = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f).testTag("detail_clear_advance_btn"),
                            ) {
                                Text("অগ্রিম কাটুন (৳০)", maxLines = 1, style = MaterialTheme.typography.labelLarge, color = ledgerColors.due, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Quick Actions
        if (!client.isArchived) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = onStartSale, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.PointOfSale, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("নতুন বিক্রি")
                    }
                    FilledTonalButton(onClick = onStartPayment, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("টাকা জমা")
                    }
                }
            }
        }

        // Download, Share & Google Drive Backup Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "হিসাব ডাউনলোড ও Google Drive",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = if (driveState.isConnected) {
                                    "Drive সংযুক্ত: ${driveState.userInfo?.email?.ifBlank { "Google Account" } ?: "Google Account"}"
                                } else {
                                    "PDF/Excel ডাউনলোড বা Google Drive-এ সংরক্ষণ করুন"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (driveState.isConnected) ledgerColors.profit else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (driveState.isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = {
                                try {
                                    val pdf = ReportExporter.generateClientStatementPdf(
                                        context, state.raw, summary, clientSales, clientPayments, periodLabel
                                    )
                                    val savedPath = ReportExporter.saveToDownloadsIfSupported(
                                        context, pdf, pdf.name, "application/pdf"
                                    )
                                    if (savedPath != null) {
                                        onMessage("ডাউনলোড সম্পন্ন: $savedPath")
                                    } else {
                                        pendingSaveFile = pdf
                                        savePdfLauncher.launch(pdf.name)
                                    }
                                } catch (e: Exception) {
                                    onMessage("PDF ডাউনলোড ব্যর্থ: ${e.message}")
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f).testTag("client_download_pdf_btn"),
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = "PDF ডাউনলোড", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PDF ডাউনলোড", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                        }
                        FilledTonalButton(
                            onClick = {
                                try {
                                    val csv = ReportExporter.writeClientStatementCsvFile(
                                        context, state.raw, summary, clientSales, clientPayments, periodLabel
                                    )
                                    val savedPath = ReportExporter.saveToDownloadsIfSupported(
                                        context, csv, csv.name, "text/csv"
                                    )
                                    if (savedPath != null) {
                                        onMessage("ডাউনলোড সম্পন্ন: $savedPath")
                                    } else {
                                        pendingSaveFile = csv
                                        saveCsvLauncher.launch(csv.name)
                                    }
                                } catch (e: Exception) {
                                    onMessage("Excel (CSV) ডাউনলোড ব্যর্থ: ${e.message}")
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f).testTag("client_download_csv_btn"),
                        ) {
                            Icon(Icons.Rounded.TableChart, contentDescription = "Excel ডাউনলোড", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Excel (CSV)", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                try {
                                    val pdf = ReportExporter.generateClientStatementPdf(
                                        context, state.raw, summary, clientSales, clientPayments, periodLabel
                                    )
                                    ReportExporter.shareFile(context, pdf, "application/pdf", "${client.name}-এর হিসাব শেয়ার করুন")
                                } catch (e: Exception) {
                                    onMessage("শেয়ার ব্যর্থ: ${e.message}")
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f).testTag("client_share_pdf_btn"),
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "শেয়ার", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("শেয়ার করুন", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                        }
                        Button(
                            onClick = {
                                val act = activity ?: return@Button
                                try {
                                    val pdf = ReportExporter.generateClientStatementPdf(
                                        context, state.raw, summary, clientSales, clientPayments, periodLabel
                                    )
                                    onUploadStatementToDrive(act, summary, pdf, periodLabel)
                                } catch (e: Exception) {
                                    onMessage("Drive আপলোড প্রস্তুতি ব্যর্থ: ${e.message}")
                                }
                            },
                            enabled = !driveState.isBusy && activity != null,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f).testTag("client_upload_drive_btn"),
                        ) {
                            Icon(Icons.Rounded.CloudUpload, contentDescription = "Google Drive ব্যাকআপ", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Drive-এ সেভ", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    TextButton(
                        onClick = onOpenBackupScreen,
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Icon(
                            imageVector = if (driveState.isConnected) Icons.Rounded.CloudDone else Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("সম্পূর্ণ Google Drive ব্যাকআপ ও রিস্টোর")
                    }
                }
            }
        }

        // Date Filter
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionHeader(title = "লেনদেন ইতিহাস")
                TextButton(onClick = { filterByDate = !filterByDate }) {
                    Text(if (filterByDate) "সব তারিখ দেখুন" else "তারিখ ফিল্টার")
                }
            }
            if (filterByDate) {
                DateSelectorField(
                    label = "নির্বাচিত তারিখ",
                    dateKey = filterDateKey,
                    onDateSelected = { filterDateKey = it },
                )
            }
        }

        // Sales list
        item {
            Text(
                "বিক্রির হিসাব (${BanglaFormat.formatInteger(clientSales.size)})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        items(clientSales, key = { "s_${it.sale.id}" }) { sItem ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(BanglaFormat.formatDateKey(sItem.sale.dateKey), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            SectorBadge(sItem.sale.sector)
                            if (sItem.sale.isCancelled) CancelledBadge()
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                BanglaFormat.formatTaka(sItem.sale.totalAmount),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            IconButton(
                                onClick = { onOpenSaleReceipt(sItem) },
                                modifier = Modifier.testTag("client_sale_slip_${sItem.sale.id}"),
                            ) {
                                Icon(
                                    Icons.Rounded.ReceiptLong,
                                    contentDescription = "স্লিপ ইমেজ ডাউনলোড",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                            if (!sItem.sale.isCancelled) {
                                IconButton(
                                    onClick = { onEditSale(sItem) },
                                    modifier = Modifier.testTag("client_edit_sale_${sItem.sale.id}"),
                                ) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = "স্লিপ এডিট করুন",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                IconButton(
                                    onClick = { saleToCancel = sItem.sale },
                                    modifier = Modifier.testTag("client_delete_sale_${sItem.sale.id}"),
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "স্লিপ বাতিল করুন",
                                        tint = ledgerColors.due,
                                    )
                                }
                            }
                        }
                    }
                    Text(
                        sItem.items.joinToString(" • ") { "${it.categoryNameSnapshot}: ${BanglaFormat.formatInteger(it.quantity)}×${BanglaFormat.formatUnitPrice(it.unitSellPrice)}" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!sItem.sale.isCancelled) {
                        Text(
                            text = "${sItem.paymentStatusBn} • জমা: ${BanglaFormat.formatTaka(sItem.paidAtSale)}" +
                                if (sItem.dueAtSale > 0.5) " • বাকি: ${BanglaFormat.formatTaka(sItem.dueAtSale)}" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (sItem.dueAtSale > 0.5) ledgerColors.due else ledgerColors.profit,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (sItem.sale.laborBill > 0.0) {
                        Text(
                            "লেবার বিল: ${BanglaFormat.formatTaka(sItem.sale.laborBill)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ledgerColors.warning,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        // Payments list
        item {
            Spacer(Modifier.height(6.dp))
            Text(
                "টাকা জমার হিসাব (${BanglaFormat.formatInteger(clientPayments.size)})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = ledgerColors.profit,
            )
        }
        items(clientPayments, key = { "p_${it.id}" }) { pay ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(BanglaFormat.formatDateKey(pay.dateKey), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            if (pay.isCancelled) CancelledBadge()
                        }
                        Text(
                            "${PaymentMethod.labelBn(pay.method)} • ${pay.txCode}" + if (pay.note.isNotBlank()) " • ${pay.note}" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            BanglaFormat.formatTaka(pay.amount),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = ledgerColors.profit,
                        )
                        IconButton(
                            onClick = { onOpenPaymentReceipt(pay) },
                            modifier = Modifier.testTag("client_pay_slip_${pay.id}"),
                        ) {
                            Icon(
                                Icons.Rounded.ReceiptLong,
                                contentDescription = "স্লিপ ইমেজ ডাউনলোড",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (!pay.isCancelled) {
                            IconButton(
                                onClick = { onEditPayment(pay) },
                                modifier = Modifier.testTag("client_edit_pay_${pay.id}"),
                            ) {
                                Icon(
                                    Icons.Rounded.Edit,
                                    contentDescription = "পেমেন্ট এডিট করুন",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                            IconButton(
                                onClick = { paymentToCancel = pay },
                                modifier = Modifier.testTag("client_delete_pay_${pay.id}"),
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "পেমেন্ট বাতিল করুন",
                                    tint = ledgerColors.due,
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showEditDialog) {
        QuickClientFormDialog(
            title = "ক্লায়েন্ট তথ্য পরিবর্তন",
            initialName = client.name,
            initialPhone = client.phone,
            initialAddress = client.address,
            onDismiss = { showEditDialog = false },
            onSave = { name, phone, address ->
                onUpdateClient(client, name, phone, address) { showEditDialog = false }
            },
        )
    }

    if (confirmClearAdvance) {
        ConfirmActionDialog(
            title = "অগ্রিম কাটবেন?",
            message = "${client.name}-এর অগ্রিম ${BanglaFormat.formatTaka(summary.advanceAmount)} কেটে হিসাব ৳০ (পরিশোধিত) করে দেবেন?",
            confirmLabel = "হ্যাঁ, ৳০ করুন",
            isDestructive = true,
            onConfirm = { onClearClientBalance(summary) },
            onDismiss = { confirmClearAdvance = false },
        )
    }

    saleToCancel?.let { sale ->
        ConfirmActionDialog(
            title = "বিক্রি স্লিপ বাতিল করবেন?",
            message = "${sale.txCode} (${BanglaFormat.formatTaka(sale.totalAmount)}) বাতিল করলে স্টক, জমা, বাকি ও কোম্পানির যুক্ত পরিশোধ পুনঃগণনা হবে।",
            confirmLabel = "হ্যাঁ, বাতিল করুন",
            isDestructive = true,
            onConfirm = { onCancelSale(sale) },
            onDismiss = { saleToCancel = null },
        )
    }

    paymentToCancel?.let { pay ->
        ConfirmActionDialog(
            title = "পেমেন্ট বাতিল করবেন?",
            message = "${pay.txCode} (${BanglaFormat.formatTaka(pay.amount)}) বাতিল করলে ক্লায়েন্টের বকেয়া/অগ্রিম সাথে সাথে পুনঃগণনা হবে।",
            confirmLabel = "হ্যাঁ, বাতিল করুন",
            isDestructive = true,
            onConfirm = { onCancelPayment(pay) },
            onDismiss = { paymentToCancel = null },
        )
    }
}

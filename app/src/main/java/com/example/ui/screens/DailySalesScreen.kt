package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.EggSector
import com.example.data.local.SaleEntity
import com.example.data.model.ComputedLedgerState
import com.example.data.repository.SaleLineInput
import com.example.ui.components.CancelledBadge
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.DateSelectorField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LedgerSummaryRow
import com.example.ui.components.SectionHeader
import com.example.ui.components.SectorBadge
import com.example.ui.components.SectorSegmentedToggle
import com.example.ui.theme.LocalLedgerColors
import com.example.util.BanglaFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailySalesScreen(
    state: ComputedLedgerState,
    preselectedClientId: String?,
    onPreselectedConsumed: () -> Unit,
    isSaving: Boolean,
    onSaveSale: (clientId: String, dateKey: String, sector: String, lines: List<SaleLineInput>, note: String, onDone: () -> Unit) -> Unit,
    onCancelSale: (SaleEntity) -> Unit,
    onQuickAddClient: (name: String, phone: String, address: String, onDone: (String) -> Unit) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ledgerColors = LocalLedgerColors.current
    val activeClients = remember(state.raw.clients) { state.raw.clients.filter { !it.isArchived } }

    var selectedClientId by remember { mutableStateOf(activeClients.firstOrNull()?.id.orEmpty()) }
    var clientDropdownExpanded by remember { mutableStateOf(false) }
    var dateKey by remember { mutableStateOf(BanglaFormat.todayKey()) }
    var sector by remember { mutableStateOf(EggSector.REGULAR) }
    var note by remember { mutableStateOf("") }
    var showAddClientDialog by remember { mutableStateOf(false) }
    var showStockWarningDialog by remember { mutableStateOf(false) }
    var saleToCancel by remember { mutableStateOf<SaleEntity?>(null) }

    // Per-category quantity and unit price draft strings
    val qtyInputs = remember { mutableStateMapOf<String, String>() }
    val priceInputs = remember { mutableStateMapOf<String, String>() }

    // Keep default prices synced when categories load or user hasn't typed an override
    LaunchedEffect(state.raw.categories) {
        state.raw.categories.forEach { cat ->
            if (!priceInputs.containsKey(cat.id)) {
                priceInputs[cat.id] = BanglaFormat.formatDecimalPlain(cat.defaultSellPrice)
            }
        }
    }

    LaunchedEffect(preselectedClientId, activeClients) {
        if (!preselectedClientId.isNullOrBlank()) {
            selectedClientId = preselectedClientId
            onPreselectedConsumed()
        } else if (selectedClientId.isBlank() && activeClients.isNotEmpty()) {
            selectedClientId = activeClients.first().id
        }
    }

    val sectorCategories = remember(state.categoryStates, sector) {
        state.categoryStates.filter { it.category.sector == sector }
    }

    val selectedClient = activeClients.find { it.id == selectedClientId }

    val draftLines = sectorCategories.map { catState ->
        val qty = BanglaFormat.parseInt(qtyInputs[catState.category.id].orEmpty())
        val price = BanglaFormat.parseNumber(priceInputs[catState.category.id].orEmpty())
        Triple(catState, qty, price)
    }
    val validDraftLines = draftLines.filter { it.second > 0 }
    val grandTotal = validDraftLines.sumOf { it.second * it.third }
    val estimatedProfit = validDraftLines.sumOf { (catState, qty, price) ->
        qty * (price - catState.weightedAvgBuyPrice)
    }
    val totalPieces = validDraftLines.sumOf { it.second }
    val oversellCategories = validDraftLines.filter { (catState, qty, _) -> qty > catState.currentStockQty }

    fun submitSale() {
        val lines = validDraftLines.map { (catState, qty, price) ->
            SaleLineInput(
                categoryId = catState.category.id,
                categoryNameSnapshot = catState.category.nameBn,
                quantity = qty,
                unitSellPrice = price,
            )
        }
        onSaveSale(selectedClientId, dateKey, sector, lines, note) {
            sectorCategories.forEach { qtyInputs[it.category.id] = "" }
            note = ""
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Entry Form Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SectionHeader(
                        title = "নতুন বিক্রির হিসাব",
                        subtitle = "দাম পরিবর্তন করলে পুরোনো বিক্রির হিসাব অপরিবর্তিত থাকে",
                    )

                    // Client selector + Quick Add
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ExposedDropdownMenuBox(
                            expanded = clientDropdownExpanded,
                            onExpandedChange = { clientDropdownExpanded = it },
                            modifier = Modifier.weight(1f),
                        ) {
                            OutlinedTextField(
                                value = selectedClient?.name ?: "ক্লায়েন্ট নির্বাচন করুন",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("ক্লায়েন্ট") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = clientDropdownExpanded) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                    .testTag("sale_client_dropdown"),
                            )
                            ExposedDropdownMenu(
                                expanded = clientDropdownExpanded,
                                onDismissRequest = { clientDropdownExpanded = false },
                            ) {
                                if (activeClients.isEmpty()) {
                                    DropdownMenuItem(
                                        text = { Text("কোনো ক্লায়েন্ট নেই — পাশে '+' চাপুন") },
                                        onClick = {
                                            clientDropdownExpanded = false
                                            showAddClientDialog = true
                                        },
                                    )
                                } else {
                                    activeClients.forEach { client ->
                                        val due = state.clientSummaryById(client.id)?.totalDue ?: 0.0
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(client.name, fontWeight = FontWeight.SemiBold)
                                                    if (due > 0.5) {
                                                        Text(
                                                            "বকেয়া: ${BanglaFormat.formatTaka(due)}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = ledgerColors.due,
                                                        )
                                                    }
                                                }
                                            },
                                            onClick = {
                                                selectedClientId = client.id
                                                clientDropdownExpanded = false
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            IconButton(
                                onClick = { showAddClientDialog = true },
                                modifier = Modifier.testTag("quick_add_client_btn"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = "নতুন ক্লায়েন্ট যোগ করুন",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }

                    DateSelectorField(
                        label = "বিক্রির তারিখ",
                        dateKey = dateKey,
                        onDateSelected = { dateKey = it },
                    )

                    SectorSegmentedToggle(
                        selectedSector = sector,
                        onSelect = { sector = it },
                    )

                    // Column headers
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("ডিমের নাম", modifier = Modifier.weight(1.2f), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text("পরিমাণ", modifier = Modifier.weight(0.9f), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(6.dp))
                        Text("দর (৳)", modifier = Modifier.weight(0.85f), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Text("মোট", modifier = Modifier.weight(0.95f), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    sectorCategories.forEach { catState ->
                        val cat = catState.category
                        val qtyStr = qtyInputs[cat.id].orEmpty()
                        val priceStr = priceInputs[cat.id] ?: BanglaFormat.formatDecimalPlain(cat.defaultSellPrice)
                        val qty = BanglaFormat.parseInt(qtyStr)
                        val price = BanglaFormat.parseNumber(priceStr)
                        val lineTotal = qty * price
                        val isOver = qty > catState.currentStockQty

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Column(modifier = Modifier.weight(1.2f)) {
                                    Text(
                                        text = cat.nameBn,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "স্টক: ${BanglaFormat.formatInteger(catState.currentStockQty)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isOver) ledgerColors.due else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = if (isOver) FontWeight.Bold else FontWeight.Normal,
                                    )
                                }
                                OutlinedTextField(
                                    value = qtyStr,
                                    onValueChange = { qtyInputs[cat.id] = it.filter { ch -> ch.isDigit() || ch in '০'..'৯' } },
                                    singleLine = true,
                                    placeholder = { Text("০") },
                                    isError = isOver,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .weight(0.9f)
                                        .testTag("sale_qty_${cat.id}"),
                                )
                                OutlinedTextField(
                                    value = priceStr,
                                    onValueChange = { priceInputs[cat.id] = it },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(0.85f),
                                )
                                Text(
                                    text = BanglaFormat.formatTaka(lineTotal),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (lineTotal > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(0.95f),
                                )
                            }
                        }
                    }

                    if (oversellCategories.isNotEmpty()) {
                        Surface(
                            color = ledgerColors.dueContainer,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Rounded.Warning, contentDescription = "স্টক সতর্কতা", tint = ledgerColors.due, modifier = Modifier.size(20.dp))
                                Text(
                                    text = "সতর্কতা: ${oversellCategories.joinToString(", ") { it.first.category.nameBn }} ডিমের বর্তমান স্টকের চেয়ে বেশি পরিমাণ লেখা হয়েছে!",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ledgerColors.onDueContainer,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("মন্তব্য (ঐচ্ছিক)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // Grand Total Preview
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            LedgerSummaryRow("মোট ডিমের পরিমাণ", "${BanglaFormat.formatInteger(totalPieces)} পিস")
                            LedgerSummaryRow(
                                "আনুমানিক লাভ (WAC অনুযায়ী)",
                                BanglaFormat.formatTaka(estimatedProfit),
                                valueColor = if (estimatedProfit >= 0) ledgerColors.profit else ledgerColors.due,
                            )
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                            LedgerSummaryRow(
                                "মোট বিক্রি",
                                BanglaFormat.formatTaka(grandTotal),
                                valueColor = MaterialTheme.colorScheme.primary,
                                bold = true,
                            )
                        }
                    }

                    Button(
                        onClick = {
                            when {
                                selectedClientId.isBlank() -> onError("প্রথমে একজন ক্লায়েন্ট নির্বাচন করুন বা যোগ করুন।")
                                validDraftLines.isEmpty() -> onError("অন্তত একটি ডিমের পরিমাণ বসান।")
                                oversellCategories.isNotEmpty() -> showStockWarningDialog = true
                                else -> submitSale()
                            }
                        },
                        enabled = !isSaving,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("save_sale_button"),
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isSaving) "সংরক্ষণ হচ্ছে..." else "বিক্রি সংরক্ষণ করুন (${BanglaFormat.formatTaka(grandTotal)})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        // Recent Sales History
        item {
            SectionHeader(
                title = "সাম্প্রতিক বিক্রির তালিকা",
                subtitle = "মোট ${BanglaFormat.formatInteger(state.salesWithItems.count { !it.sale.isCancelled })}টি সক্রিয় বিক্রি",
            )
        }

        if (state.salesWithItems.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.PointOfSale,
                    title = "এখনো কোনো বিক্রি নেই",
                    subtitle = "উপরের ফর্ম থেকে ক্লায়েন্ট নির্বাচন করে আজকের প্রথম বিক্রি যোগ করুন।",
                )
            }
        } else {
            items(state.salesWithItems.take(60), key = { it.sale.id }) { saleWithItems ->
                val s = saleWithItems.sale
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (s.isCancelled) MaterialTheme.colorScheme.surfaceContainerLow
                        else MaterialTheme.colorScheme.surfaceContainerLowest
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = saleWithItems.clientName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    SectorBadge(s.sector)
                                    if (s.isCancelled) CancelledBadge()
                                }
                                Text(
                                    text = "${BanglaFormat.formatDateKey(s.dateKey)} • ${s.txCode}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (!s.isCancelled) {
                                IconButton(onClick = { saleToCancel = s }) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "বিক্রি বাতিল করুন",
                                        tint = ledgerColors.due,
                                    )
                                }
                            }
                        }

                        // Line breakdown
                        Text(
                            text = saleWithItems.items.joinToString(" • ") {
                                "${it.categoryNameSnapshot}: ${BanglaFormat.formatInteger(it.quantity)}×${BanglaFormat.formatUnitPrice(it.unitSellPrice)}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "মোট: ${BanglaFormat.formatTaka(s.totalAmount)}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (s.isCancelled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                            )
                            if (!s.isCancelled) {
                                Text(
                                    text = "লাভ: ${BanglaFormat.formatTaka(saleWithItems.calculatedProfit)}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (saleWithItems.calculatedProfit >= 0) ledgerColors.profit else ledgerColors.due,
                                )
                            }
                        }
                        if (s.note.isNotBlank()) {
                            Text(
                                text = "মন্তব্য: ${s.note}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showStockWarningDialog) {
        ConfirmActionDialog(
            title = "স্টকের চেয়ে বেশি বিক্রি!",
            message = "${oversellCategories.joinToString(", ") { "${it.first.category.nameBn} (স্টক ${BanglaFormat.formatInteger(it.first.currentStockQty)}, বিক্রি ${BanglaFormat.formatInteger(it.second)})" }}। তবুও কি বিক্রিটি সংরক্ষণ করতে চান?",
            confirmLabel = "হ্যাঁ, সংরক্ষণ করুন",
            isDestructive = true,
            onConfirm = { submitSale() },
            onDismiss = { showStockWarningDialog = false },
        )
    }

    saleToCancel?.let { sale ->
        ConfirmActionDialog(
            title = "বিক্রি বাতিল করবেন?",
            message = "${sale.txCode} (${BanglaFormat.formatTaka(sale.totalAmount)}) বাতিল করলে স্টক, ক্লায়েন্ট বকেয়া ও লাভ-ক্ষতি স্বয়ংক্রিয়ভাবে পুনঃগণনা হবে।",
            confirmLabel = "হ্যাঁ, বাতিল করুন",
            isDestructive = true,
            onConfirm = { onCancelSale(sale) },
            onDismiss = { saleToCancel = null },
        )
    }

    if (showAddClientDialog) {
        QuickClientFormDialog(
            title = "নতুন ক্লায়েন্ট যোগ করুন",
            initialName = "",
            initialPhone = "",
            initialAddress = "",
            onDismiss = { showAddClientDialog = false },
            onSave = { name, phone, address ->
                onQuickAddClient(name, phone, address) { newId ->
                    selectedClientId = newId
                    showAddClientDialog = false
                }
            },
        )
    }
}

@Composable
fun QuickClientFormDialog(
    title: String,
    initialName: String,
    initialPhone: String,
    initialAddress: String,
    onDismiss: () -> Unit,
    onSave: (name: String, phone: String, address: String) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var phone by remember { mutableStateOf(initialPhone) }
    var address by remember { mutableStateOf(initialAddress) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("ক্লায়েন্টের নাম *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("client_name_input"),
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("মোবাইল নম্বর") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("ঠিকানা") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, phone, address) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("save_client_dialog_btn"),
            ) { Text("সংরক্ষণ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বাতিল") }
        },
    )
}

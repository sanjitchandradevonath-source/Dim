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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.ReceiptLong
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
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.EggSector
import com.example.data.local.PaymentMethod
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.example.data.local.SaleEntity
import com.example.data.model.ComputedLedgerState
import com.example.data.model.SaleWithItems
import com.example.data.repository.SaleLineInput
import com.example.ui.components.CancelledBadge
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.DateSelectorField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LedgerSummaryRow
import com.example.ui.components.PaymentMethodChips
import com.example.ui.components.SectionHeader
import com.example.ui.components.SectorBadge
import com.example.ui.components.SectorSegmentedToggle
import com.example.ui.theme.LocalLedgerColors
import com.example.util.BanglaFormat
import java.util.UUID
import kotlin.math.abs

private data class DraftRateRow(
    val rowId: String,
    val qtyText: String = "",
    val priceText: String = "",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailySalesScreen(
    state: ComputedLedgerState,
    preselectedClientId: String?,
    onPreselectedConsumed: () -> Unit,
    isSaving: Boolean,
    onSaveSale: (
        clientId: String,
        dateKey: String,
        sector: String,
        lines: List<SaleLineInput>,
        laborBill: Double,
        paidNow: Double,
        paymentMethod: String,
        forwardToCompany: Boolean,
        note: String,
        onDone: () -> Unit,
    ) -> Unit,
    onCancelSale: (SaleEntity) -> Unit,
    onEditSale: (SaleWithItems) -> Unit,
    onOpenSaleReceipt: (SaleWithItems) -> Unit,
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
    var laborBillText by remember { mutableStateOf("") }
    var salePaymentMode by remember { mutableStateOf("CASH") } // CASH (নগদ) or DUE (বাকি)
    var paidNowText by remember { mutableStateOf("") }
    var dueText by remember { mutableStateOf("0") }
    var lastEditedField by remember { mutableStateOf("PAID") }
    var paidManuallyEdited by remember { mutableStateOf(false) }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var forwardToCompany by remember(state.raw.autoForwardToCompany) {
        mutableStateOf(state.raw.autoForwardToCompany)
    }
    var note by remember { mutableStateOf("") }
    var showAddClientDialog by remember { mutableStateOf(false) }
    var showStockWarningDialog by remember { mutableStateOf(false) }
    var saleToCancel by remember { mutableStateOf<SaleEntity?>(null) }

    // Per-category list of rate rows so the SAME egg category can be sold at 2+ prices on ONE slip
    val rateRowsByCategory = remember { mutableStateMapOf<String, List<DraftRateRow>>() }

    // Keep default price row initialized for every category
    LaunchedEffect(state.raw.categories) {
        state.raw.categories.forEach { cat ->
            if (!rateRowsByCategory.containsKey(cat.id)) {
                rateRowsByCategory[cat.id] = listOf(
                    DraftRateRow(
                        rowId = UUID.randomUUID().toString(),
                        qtyText = "",
                        priceText = BanglaFormat.formatDecimalPlain(cat.defaultSellPrice),
                    )
                )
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
    val selectedClientSummary = state.clientSummaryById(selectedClientId)

    val validDraftLines = sectorCategories.flatMap { catState ->
        val rows = rateRowsByCategory[catState.category.id].orEmpty()
        rows.mapNotNull { row ->
            val qty = BanglaFormat.parseInt(row.qtyText)
            val price = BanglaFormat.parseNumber(row.priceText)
            if (qty > 0) Triple(catState, qty, price) else null
        }
    }
    val eggTotal = validDraftLines.sumOf { it.second * it.third }
    val laborBill = BanglaFormat.parseNumber(laborBillText).coerceAtLeast(0.0)
    val grandTotal = eggTotal + laborBill
    val paidNow = when {
        salePaymentMode == "CASH" && !paidManuallyEdited -> grandTotal
        lastEditedField == "DUE" -> (grandTotal - BanglaFormat.parseNumber(dueText).coerceAtLeast(0.0)).coerceAtLeast(0.0)
        else -> BanglaFormat.parseNumber(paidNowText).coerceAtLeast(0.0)
    }
    val billDiff = grandTotal - paidNow // > 0 means কম (বাকি), < 0 means বেশি (অগ্রিম)
    val previousBalance = selectedClientSummary?.totalDue ?: 0.0
    val projectedBalance = previousBalance + grandTotal - paidNow
    val estimatedProfit = validDraftLines.sumOf { (catState, qty, price) ->
        qty * (price - catState.weightedAvgBuyPrice)
    }
    val totalPieces = validDraftLines.sumOf { it.second }
    val oversellCategories = sectorCategories.mapNotNull { catState ->
        val totalCatQty = rateRowsByCategory[catState.category.id].orEmpty()
            .sumOf { BanglaFormat.parseInt(it.qtyText) }
        if (totalCatQty > catState.currentStockQty) catState to totalCatQty else null
    }

    fun submitSale() {
        val lines = validDraftLines.map { (catState, qty, price) ->
            SaleLineInput(
                categoryId = catState.category.id,
                categoryNameSnapshot = catState.category.nameBn,
                quantity = qty,
                unitSellPrice = price,
            )
        }
        onSaveSale(
            selectedClientId,
            dateKey,
            sector,
            lines,
            laborBill,
            paidNow,
            paymentMethod,
            forwardToCompany,
            note,
        ) {
            sectorCategories.forEach { catState ->
                rateRowsByCategory[catState.category.id] = listOf(
                    DraftRateRow(
                        rowId = UUID.randomUUID().toString(),
                        qtyText = "",
                        priceText = BanglaFormat.formatDecimalPlain(catState.category.defaultSellPrice),
                    )
                )
            }
            laborBillText = ""
            paidNowText = ""
            dueText = "0"
            lastEditedField = "PAID"
            paidManuallyEdited = false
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
                        subtitle = "ডিমের সংখ্যা, লেবার বিল ও জমার হিসাব একসাথে রাখুন",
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
                                        val cSum = state.clientSummaryById(client.id)
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(client.name, fontWeight = FontWeight.SemiBold)
                                                    when {
                                                        cSum?.hasDue == true -> Text(
                                                            "বকেয়া: ${BanglaFormat.formatTaka(cSum.dueAmount)}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = ledgerColors.due,
                                                        )
                                                        cSum?.hasAdvance == true -> Text(
                                                            "অগ্রিম জমা: ${BanglaFormat.formatTaka(cSum.advanceAmount)}",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = ledgerColors.profit,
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

                    // Live Selected Client Balance Status Pill
                    if (selectedClientSummary != null) {
                        val (bg, fg, labelText) = when {
                            selectedClientSummary.hasDue -> Triple(
                                ledgerColors.dueContainer,
                                ledgerColors.due,
                                "আগের বকেয়া (কম দিয়েছে): ${BanglaFormat.formatTaka(selectedClientSummary.dueAmount)}",
                            )
                            selectedClientSummary.hasAdvance -> Triple(
                                ledgerColors.profitContainer,
                                ledgerColors.profit,
                                "আগের অগ্রিম জমা (বেশি দিয়েছে): ${BanglaFormat.formatTaka(selectedClientSummary.advanceAmount)}",
                            )
                            else -> Triple(
                                MaterialTheme.colorScheme.surfaceContainerLow,
                                MaterialTheme.colorScheme.onSurfaceVariant,
                                "পূর্বের হিসাব: পরিশোধিত (৳০)",
                            )
                        }
                        Surface(
                            color = bg,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = labelText,
                                style = MaterialTheme.typography.labelMedium,
                                color = fg,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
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

                    // Spacious multi-rate egg category cards: supports 2+ prices for the SAME category on ONE slip
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        sectorCategories.forEach { catState ->
                            val cat = catState.category
                            val rows = rateRowsByCategory[cat.id] ?: listOf(
                                DraftRateRow(
                                    rowId = "init_${cat.id}",
                                    qtyText = "",
                                    priceText = BanglaFormat.formatDecimalPlain(cat.defaultSellPrice),
                                )
                            )
                            val catTotalQty = rows.sumOf { BanglaFormat.parseInt(it.qtyText) }
                            val catTotalAmount = rows.sumOf {
                                BanglaFormat.parseInt(it.qtyText) * BanglaFormat.parseNumber(it.priceText)
                            }
                            val isOver = catTotalQty > catState.currentStockQty
                            val isActive = catTotalQty > 0

                            Surface(
                                color = when {
                                    isOver -> ledgerColors.dueContainer.copy(alpha = 0.35f)
                                    isActive -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                                    else -> MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.65f)
                                },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    1.dp,
                                    when {
                                        isOver -> ledgerColors.due.copy(alpha = 0.6f)
                                        isActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                        else -> MaterialTheme.colorScheme.outlineVariant
                                    },
                                ),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    // Top Row: Egg name + Stock + Live Combined Total
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text(
                                                text = cat.nameBn,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Text(
                                                text = "স্টক: ${BanglaFormat.formatInteger(catState.currentStockQty)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isOver) ledgerColors.due else MaterialTheme.colorScheme.onSurfaceVariant,
                                                fontWeight = if (isOver) FontWeight.Bold else FontWeight.Normal,
                                            )
                                        }
                                        Text(
                                            text = BanglaFormat.formatTaka(catTotalAmount),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (catTotalAmount > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.End,
                                        )
                                    }

                                    // One or more rate rows for this category
                                    rows.forEachIndexed { idx, row ->
                                        val rowQty = BanglaFormat.parseInt(row.qtyText)
                                        val rowPrice = BanglaFormat.parseNumber(row.priceText)
                                        val rowSubtotal = rowQty * rowPrice

                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            if (rows.size > 1) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Text(
                                                        text = "দর #${BanglaFormat.formatInteger(idx + 1)}" +
                                                            if (rowSubtotal > 0) " • ${BanglaFormat.formatTaka(rowSubtotal)}" else "",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.primary,
                                                    )
                                                    if (idx > 0) {
                                                        IconButton(
                                                            onClick = {
                                                                rateRowsByCategory[cat.id] = rows.filterNot { it.rowId == row.rowId }
                                                            },
                                                        ) {
                                                            Icon(
                                                                Icons.Rounded.DeleteOutline,
                                                                contentDescription = "অতিরিক্ত দর মুছে ফেলুন",
                                                                tint = ledgerColors.due,
                                                                modifier = Modifier.size(18.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                verticalAlignment = Alignment.Top,
                                            ) {
                                                OutlinedTextField(
                                                    value = row.qtyText,
                                                    onValueChange = { txt ->
                                                        val clean = txt.filter { ch -> ch.isDigit() || ch in '০'..'৯' }
                                                        rateRowsByCategory[cat.id] = rows.map {
                                                            if (it.rowId == row.rowId) it.copy(qtyText = clean) else it
                                                        }
                                                    },
                                                    singleLine = true,
                                                    label = { Text("পরিমাণ (পিস)") },
                                                    placeholder = { Text("০") },
                                                    supportingText = if (rowQty >= 1000) {
                                                        { Text("= ${BanglaFormat.formatInteger(rowQty)} পিস", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary) }
                                                    } else null,
                                                    isError = isOver,
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                                    modifier = Modifier
                                                        .weight(1.3f)
                                                        .testTag(if (idx == 0) "sale_qty_${cat.id}" else "sale_qty_${cat.id}_$idx"),
                                                )
                                                OutlinedTextField(
                                                    value = row.priceText,
                                                    onValueChange = { txt ->
                                                        rateRowsByCategory[cat.id] = rows.map {
                                                            if (it.rowId == row.rowId) it.copy(priceText = txt) else it
                                                        }
                                                    },
                                                    singleLine = true,
                                                    label = { Text("দর (৳/পিস)") },
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag(if (idx == 0) "sale_price_${cat.id}" else "sale_price_${cat.id}_$idx"),
                                                )
                                            }
                                        }
                                    }

                                    // Button to add a second (or more) price for the SAME category on this slip
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.End,
                                    ) {
                                        TextButton(
                                            onClick = {
                                                val lastPrice = rows.lastOrNull()?.priceText
                                                    ?: BanglaFormat.formatDecimalPlain(cat.defaultSellPrice)
                                                rateRowsByCategory[cat.id] = rows + DraftRateRow(
                                                    rowId = UUID.randomUUID().toString(),
                                                    qtyText = "",
                                                    priceText = lastPrice,
                                                )
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                            modifier = Modifier.testTag("add_rate_row_${cat.id}"),
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = "আরেকটি দর (একই স্লিপে)",
                                                style = MaterialTheme.typography.labelLarge,
                                            )
                                        }
                                    }
                                }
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

                    // Labor Bill (লেবার বিল)
                    OutlinedTextField(
                        value = laborBillText,
                        onValueChange = { laborBillText = it },
                        label = { Text("লেবার বিল (৳) — ঐচ্ছিক") },
                        placeholder = { Text("০") },
                        supportingText = if (laborBill > 0) {
                            { Text("ডিমের মূল্যের সাথে লেবার বিল ${BanglaFormat.formatTaka(laborBill)} যুক্ত হবে") }
                        } else null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sale_labor_bill_input"),
                    )

                    // Payment Gateway Mode Toggle: নগদ (Cash) vs বাকি (Due)
                    Text(
                        text = "পেমেন্টের ধরন (নগদ / বাকি)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val isCash = salePaymentMode == "CASH"
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    salePaymentMode = "CASH"
                                    paidManuallyEdited = false
                                    lastEditedField = "PAID"
                                    paidNowText = ""
                                    dueText = "0"
                                }
                                .testTag("sale_mode_cash_btn"),
                            color = if (isCash) ledgerColors.profitContainer else Color.Transparent,
                            border = if (isCash) BorderStroke(1.dp, ledgerColors.profit.copy(alpha = 0.5f)) else null,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 11.dp, horizontal = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Rounded.Payments,
                                    contentDescription = null,
                                    tint = if (isCash) ledgerColors.profit else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "নগদ (Cash)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isCash) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isCash) ledgerColors.profit else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }

                        val isDue = salePaymentMode == "DUE"
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    salePaymentMode = "DUE"
                                    paidManuallyEdited = true
                                    lastEditedField = "PAID"
                                    paidNowText = ""
                                    dueText = BanglaFormat.formatDecimalPlain(grandTotal)
                                }
                                .testTag("sale_mode_due_btn"),
                            color = if (isDue) ledgerColors.dueContainer else Color.Transparent,
                            border = if (isDue) BorderStroke(1.dp, ledgerColors.due.copy(alpha = 0.5f)) else null,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 11.dp, horizontal = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Rounded.ReceiptLong,
                                    contentDescription = null,
                                    tint = if (isDue) ledgerColors.due else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "বাকি (Due)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isDue) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isDue) ledgerColors.due else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    // Dual synced fields: জমা টাকা ↔ বাকি টাকা
                    val displayPaidText = when {
                        salePaymentMode == "CASH" && !paidManuallyEdited && grandTotal > 0 ->
                            BanglaFormat.formatDecimalPlain(grandTotal)
                        lastEditedField == "DUE" ->
                            if (paidNow > 0.0) BanglaFormat.formatDecimalPlain(paidNow) else ""
                        else -> paidNowText
                    }
                    val displayDueText = when {
                        salePaymentMode == "CASH" && !paidManuallyEdited -> "0"
                        lastEditedField == "DUE" -> dueText
                        else -> BanglaFormat.formatDecimalPlain(billDiff.coerceAtLeast(0.0))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = displayPaidText,
                            onValueChange = { txt ->
                                paidManuallyEdited = true
                                lastEditedField = "PAID"
                                paidNowText = txt
                                val p = BanglaFormat.parseNumber(txt).coerceAtLeast(0.0)
                                dueText = BanglaFormat.formatDecimalPlain((grandTotal - p).coerceAtLeast(0.0))
                                salePaymentMode = if (p <= 0.5) "DUE" else "CASH"
                            },
                            label = { Text("জমা টাকা (৳)") },
                            placeholder = { Text("০") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sale_paid_now_input"),
                        )
                        OutlinedTextField(
                            value = displayDueText,
                            onValueChange = { txt ->
                                paidManuallyEdited = true
                                lastEditedField = "DUE"
                                dueText = txt
                                val d = BanglaFormat.parseNumber(txt).coerceAtLeast(0.0)
                                val p = (grandTotal - d).coerceAtLeast(0.0)
                                paidNowText = if (p > 0.0) BanglaFormat.formatDecimalPlain(p) else ""
                                salePaymentMode = if (p <= 0.5) "DUE" else "CASH"
                            },
                            label = { Text("বাকি টাকা (৳)") },
                            placeholder = { Text("০") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sale_due_now_input"),
                        )
                    }

                    if (billDiff < -0.5) {
                        Surface(
                            color = ledgerColors.warningContainer,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, ledgerColors.warning.copy(alpha = 0.5f)),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = "জমা বিলের চেয়ে ${BanglaFormat.formatTaka(abs(billDiff))} বেশি (অগ্রিম হয়ে যাচ্ছে)!",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ledgerColors.warning,
                                    fontWeight = FontWeight.Bold,
                                )
                                TextButton(
                                    onClick = {
                                        salePaymentMode = "CASH"
                                        paidManuallyEdited = false
                                        lastEditedField = "PAID"
                                        paidNowText = ""
                                        dueText = "0"
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("sale_clear_advance_btn"),
                                ) {
                                    Text(
                                        "অগ্রিম কাটুন (জমা = বিল ${BanglaFormat.formatTaka(grandTotal)})",
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }

                    if (paidNow > 0) {
                        Text("পেমেন্ট মাধ্যম", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        PaymentMethodChips(selectedMethod = paymentMethod, onSelect = { paymentMethod = it })
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "সরাসরি কোম্পানির হিসাবে যোগ করুন",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    "ক্লায়েন্টের এই জমা ${state.companySummary.companyName}-এ পরিশোধ হিসেবে যুক্ত হবে",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = forwardToCompany,
                                onCheckedChange = { forwardToCompany = it },
                            )
                        }
                    }

                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("মন্তব্য (ঐচ্ছিক)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // Grand Total & Automatic Client Balance Preview
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            LedgerSummaryRow("মোট ডিমের পরিমাণ", "${BanglaFormat.formatInteger(totalPieces)} পিস")
                            LedgerSummaryRow("ডিমের মোট মূল্য", BanglaFormat.formatTaka(eggTotal))
                            if (laborBill > 0) {
                                LedgerSummaryRow("লেবার বিল", BanglaFormat.formatTaka(laborBill), ledgerColors.warning)
                            }
                            LedgerSummaryRow(
                                "আনুমানিক লাভ (ডিমের WAC)",
                                BanglaFormat.formatTaka(estimatedProfit),
                                valueColor = if (estimatedProfit >= 0) ledgerColors.profit else ledgerColors.due,
                            )
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
                            LedgerSummaryRow(
                                "সর্বমোট বিল",
                                BanglaFormat.formatTaka(grandTotal),
                                valueColor = MaterialTheme.colorScheme.primary,
                                bold = true,
                            )
                            if (paidNow > 0) {
                                LedgerSummaryRow("এখন জমা দিলো", BanglaFormat.formatTaka(paidNow), ledgerColors.profit)
                                when {
                                    billDiff > 0.5 -> LedgerSummaryRow(
                                        "এই বিলে কম দিলো (বাকি)",
                                        BanglaFormat.formatTaka(billDiff),
                                        ledgerColors.due,
                                        bold = true,
                                    )
                                    billDiff < -0.5 -> LedgerSummaryRow(
                                        "এই বিলে বেশি দিলো (অগ্রিম)",
                                        BanglaFormat.formatTaka(abs(billDiff)),
                                        ledgerColors.profit,
                                        bold = true,
                                    )
                                    else -> LedgerSummaryRow("এই বিল", "সম্পূর্ণ পরিশোধিত", ledgerColors.profit, bold = true)
                                }
                            }
                            if (selectedClientSummary != null) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                                when {
                                    previousBalance > 0.5 -> LedgerSummaryRow("আগের বকেয়া", BanglaFormat.formatTaka(previousBalance))
                                    previousBalance < -0.5 -> LedgerSummaryRow("আগের অগ্রিম জমা", BanglaFormat.formatTaka(abs(previousBalance)), ledgerColors.profit)
                                    else -> LedgerSummaryRow("আগের হিসাব", "৳০")
                                }
                                when {
                                    projectedBalance > 0.5 -> LedgerSummaryRow(
                                        "নতুন মোট বকেয়া",
                                        BanglaFormat.formatTaka(projectedBalance),
                                        ledgerColors.due,
                                        bold = true,
                                    )
                                    projectedBalance < -0.5 -> LedgerSummaryRow(
                                        "নতুন মোট অগ্রিম জমা",
                                        BanglaFormat.formatTaka(abs(projectedBalance)),
                                        ledgerColors.profit,
                                        bold = true,
                                    )
                                    else -> LedgerSummaryRow("নতুন মোট হিসাব", "পরিশোধিত (৳০)", ledgerColors.profit, bold = true)
                                }
                            }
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
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onOpenSaleReceipt(saleWithItems) },
                                    modifier = Modifier.testTag("sale_slip_btn_${s.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ReceiptLong,
                                        contentDescription = "স্লিপ ইমেজ ডাউনলোড",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                if (!s.isCancelled) {
                                    IconButton(
                                        onClick = { onEditSale(saleWithItems) },
                                        modifier = Modifier.testTag("edit_sale_${s.id}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Edit,
                                            contentDescription = "স্লিপ এডিট করুন",
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    IconButton(onClick = { saleToCancel = s }) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "বিক্রি বাতিল করুন",
                                            tint = ledgerColors.due,
                                        )
                                    }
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
                        if (s.laborBill > 0.0) {
                            Text(
                                text = "লেবার বিল: ${BanglaFormat.formatTaka(s.laborBill)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ledgerColors.warning,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }

                        if (!s.isCancelled) {
                            val (statusBg, statusFg) = when {
                                saleWithItems.paidAtSale <= 0.5 -> ledgerColors.dueContainer to ledgerColors.due
                                saleWithItems.dueAtSale > 0.5 -> ledgerColors.warningContainer to ledgerColors.warning
                                else -> ledgerColors.profitContainer to ledgerColors.profit
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(color = statusBg, shape = RoundedCornerShape(8.dp)) {
                                    Text(
                                        text = saleWithItems.paymentStatusBn,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = statusFg,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                                if (saleWithItems.paidAtSale > 0.5) {
                                    Text(
                                        text = "জমা: ${BanglaFormat.formatTaka(saleWithItems.paidAtSale)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ledgerColors.profit,
                                    )
                                }
                                if (saleWithItems.dueAtSale > 0.5) {
                                    Text(
                                        text = "বাকি: ${BanglaFormat.formatTaka(saleWithItems.dueAtSale)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ledgerColors.due,
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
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

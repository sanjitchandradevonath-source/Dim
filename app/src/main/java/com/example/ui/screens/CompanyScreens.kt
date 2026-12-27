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
import androidx.compose.material.icons.rounded.AttachMoney
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import com.example.data.local.CompanyPaymentEntity
import com.example.data.local.CompanyPurchaseEntity
import com.example.data.local.EggSector
import com.example.data.local.PaymentMethod
import com.example.data.model.ComputedLedgerState
import com.example.data.repository.PurchaseLineInput
import com.example.ui.components.CancelledBadge
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.DateSelectorField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LedgerSummaryRow
import com.example.ui.components.PaymentMethodChips
import com.example.ui.components.SectionHeader
import com.example.ui.components.SectorBadge
import com.example.ui.components.SectorSegmentedToggle
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.example.ui.theme.LocalLedgerColors
import com.example.util.BanglaFormat
import kotlin.math.abs

@Composable
fun CompanyPurchaseScreen(
    state: ComputedLedgerState,
    isSaving: Boolean,
    onSaveBulkPurchases: (
        companyName: String,
        dateKey: String,
        lines: List<PurchaseLineInput>,
        laborBill: Double,
        paidNow: Double,
        method: String,
        note: String,
        onDone: () -> Unit,
    ) -> Unit,
    onUpdatePurchase: (
        purchase: CompanyPurchaseEntity,
        newDateKey: String,
        newQuantity: Int,
        newUnitBuyPrice: Double,
        newLaborBill: Double,
        newPaidAmount: Double,
        newNote: String,
        newCompanyName: String,
        onDone: () -> Unit,
    ) -> Unit,
    onCancelPurchase: (CompanyPurchaseEntity) -> Unit,
    onOpenPurchaseReceipt: (CompanyPurchaseEntity) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ledgerColors = LocalLedgerColors.current
    var companyName by remember(state.raw.companyName) { mutableStateOf(state.raw.companyName) }
    var dateKey by remember { mutableStateOf(BanglaFormat.todayKey()) }
    var selectedSector by remember { mutableStateOf(EggSector.REGULAR) }
    var laborBillText by remember { mutableStateOf("") }
    var paidNowText by remember { mutableStateOf("") }
    var method by remember { mutableStateOf(PaymentMethod.CASH) }
    var note by remember { mutableStateOf("") }
    var purchaseToCancel by remember { mutableStateOf<CompanyPurchaseEntity?>(null) }
    var purchaseToEdit by remember { mutableStateOf<CompanyPurchaseEntity?>(null) }

    // Draft quantities & editable unit buy prices across ALL categories simultaneously
    val qtyInputs = remember { mutableStateMapOf<String, String>() }
    val buyPriceInputs = remember { mutableStateMapOf<String, String>() }

    LaunchedEffect(state.categoryStates) {
        state.categoryStates.forEach { catState ->
            val cat = catState.category
            if (!buyPriceInputs.containsKey(cat.id)) {
                val initialPrice = when {
                    cat.defaultBuyPrice > 0.0 -> cat.defaultBuyPrice
                    catState.weightedAvgBuyPrice > 0.0 -> catState.weightedAvgBuyPrice
                    else -> 0.0
                }
                buyPriceInputs[cat.id] = if (initialPrice > 0.0) BanglaFormat.formatDecimalPlain(initialPrice) else ""
            }
        }
    }

    val allDraftLines = state.categoryStates.map { catState ->
        val cat = catState.category
        val qty = BanglaFormat.parseInt(qtyInputs[cat.id].orEmpty())
        val price = BanglaFormat.parseNumber(buyPriceInputs[cat.id].orEmpty())
        Triple(catState, qty, price)
    }
    val validDraftLines = allDraftLines.filter { it.second > 0 }
    val missingPriceCategories = validDraftLines.filter { it.third <= 0.0 }
    val totalEggs = validDraftLines.sumOf { it.second }
    val eggTotal = validDraftLines.sumOf { it.second * it.third }
    val laborBill = BanglaFormat.parseNumber(laborBillText).coerceAtLeast(0.0)
    val grandTotal = eggTotal + laborBill
    val paidNow = BanglaFormat.parseNumber(paidNowText).coerceAtLeast(0.0)
    val addedCompanyDue = (grandTotal - paidNow).coerceAtLeast(0.0)
    val currentCompanyDue = state.companySummary.totalDueAmount
    val projectedCompanyDue = currentCompanyDue + addedCompanyDue

    val visibleCategories = state.categoryStates.filter { it.category.sector == selectedSector }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Entry Form Card: Multi-Category Bulk Company Purchase
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(
                        title = "কোম্পানি থেকে ডিম ক্রয়",
                        subtitle = "ডিমের সংখ্যা বসালেই সব ডিমের ক্রয়মূল্য ও কোম্পানির পাওনা হিসাব হবে",
                    )

                    OutlinedTextField(
                        value = companyName,
                        onValueChange = { companyName = it },
                        label = { Text("কোম্পানির নাম") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    DateSelectorField(
                        label = "ক্রয়ের তারিখ",
                        dateKey = dateKey,
                        onDateSelected = { dateKey = it },
                    )

                    SectorSegmentedToggle(
                        selectedSector = selectedSector,
                        onSelect = { selectedSector = it },
                    )

                    // Spacious 2-row egg category cards so large numbers (e.g. 13000) are completely visible
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        visibleCategories.forEach { catState ->
                            val cat = catState.category
                            val qtyStr = qtyInputs[cat.id].orEmpty()
                            val priceStr = buyPriceInputs[cat.id].orEmpty()
                            val qty = BanglaFormat.parseInt(qtyStr)
                            val price = BanglaFormat.parseNumber(priceStr)
                            val lineTotal = qty * price
                            val missingPrice = qty > 0 && price <= 0.0
                            val isActive = qty > 0

                            Surface(
                                color = when {
                                    missingPrice -> ledgerColors.dueContainer.copy(alpha = 0.35f)
                                    isActive -> ledgerColors.regularSectorContainer.copy(alpha = 0.35f)
                                    else -> MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.65f)
                                },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(
                                    1.dp,
                                    when {
                                        missingPrice -> ledgerColors.due.copy(alpha = 0.6f)
                                        isActive -> ledgerColors.regularSector.copy(alpha = 0.45f)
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
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Text(
                                            text = BanglaFormat.formatTaka(lineTotal),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (lineTotal > 0) ledgerColors.regularSector else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        OutlinedTextField(
                                            value = qtyStr,
                                            onValueChange = { qtyInputs[cat.id] = it.filter { ch -> ch.isDigit() || ch in '০'..'৯' } },
                                            singleLine = true,
                                            label = { Text("পরিমাণ (পিস)") },
                                            placeholder = { Text("০") },
                                            supportingText = if (qty >= 1000) {
                                                { Text("= ${BanglaFormat.formatInteger(qty)} পিস", fontWeight = FontWeight.SemiBold, color = ledgerColors.regularSector) }
                                            } else null,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                            modifier = Modifier
                                                .weight(1.3f)
                                                .testTag("purchase_qty_${cat.id}"),
                                        )
                                        OutlinedTextField(
                                            value = priceStr,
                                            onValueChange = { buyPriceInputs[cat.id] = it },
                                            singleLine = true,
                                            label = { Text("ক্রয়মূল্য (৳)") },
                                            placeholder = { Text("দর") },
                                            isError = missingPrice,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("purchase_buy_price_${cat.id}"),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Show summary chip if user also entered quantities in the OTHER sector!
                    val otherSectorItems = validDraftLines.filter { it.first.category.sector != selectedSector }
                    if (otherSectorItems.isNotEmpty()) {
                        Surface(
                            color = ledgerColors.hatchingSectorContainer.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(
                                text = "অন্য সেক্টর থেকেও যুক্ত: " + otherSectorItems.joinToString(", ") {
                                    "${it.first.category.nameBn} ${BanglaFormat.formatInteger(it.second)} পিস"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = ledgerColors.hatchingSector,
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                            )
                        }
                    }

                    OutlinedTextField(
                        value = laborBillText,
                        onValueChange = { laborBillText = it },
                        label = { Text("লেবার বিল (৳) — ঐচ্ছিক") },
                        placeholder = { Text("০") },
                        supportingText = if (laborBill > 0) {
                            { Text("কোম্পানির পাওনায় লেবার বিল ${BanglaFormat.formatTaka(laborBill)} যুক্ত হবে") }
                        } else null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("purchase_labor_bill_input"),
                    )

                    OutlinedTextField(
                        value = paidNowText,
                        onValueChange = { paidNowText = it },
                        label = { Text("এখন পরিশোধ (৳) — ফাঁকা রাখলে পুরোটা পাওনা থাকবে") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        trailingIcon = {
                            if (grandTotal > 0) {
                                TextButton(onClick = { paidNowText = BanglaFormat.formatDecimalPlain(grandTotal) }) {
                                    Text("সম্পূর্ণ")
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (paidNow > 0) {
                        Text("পরিশোধের মাধ্যম", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        PaymentMethodChips(selectedMethod = method, onSelect = { method = it })
                    }

                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("মন্তব্য / চালান নম্বর (ঐচ্ছিক)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // Live Grand Total & Projected Company Payable Card
                    Surface(
                        color = ledgerColors.regularSectorContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            LedgerSummaryRow("মোট ডিমের সংখ্যা", "${BanglaFormat.formatInteger(totalEggs)} পিস")
                            LedgerSummaryRow("সব ডিমের মোট ক্রয়মূল্য", BanglaFormat.formatTaka(eggTotal))
                            if (laborBill > 0) {
                                LedgerSummaryRow("লেবার বিল", BanglaFormat.formatTaka(laborBill), ledgerColors.warning)
                            }
                            LedgerSummaryRow("সর্বমোট বিল", BanglaFormat.formatTaka(grandTotal), bold = true)
                            if (paidNow > 0) {
                                LedgerSummaryRow("এখন পরিশোধ", BanglaFormat.formatTaka(paidNow), ledgerColors.profit)
                            }
                            LedgerSummaryRow(
                                "এই ক্রয়ে কোম্পানির নতুন পাওনা",
                                BanglaFormat.formatTaka(addedCompanyDue),
                                valueColor = if (addedCompanyDue > 0.5) ledgerColors.due else ledgerColors.profit,
                                bold = true,
                            )
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            LedgerSummaryRow("আগের কোম্পানি পাওনা", BanglaFormat.formatTaka(currentCompanyDue))
                            LedgerSummaryRow(
                                "মোট কোম্পানি পাওনা (হিসাব শেষে)",
                                BanglaFormat.formatTaka(projectedCompanyDue),
                                valueColor = if (projectedCompanyDue > 0.5) ledgerColors.due else ledgerColors.profit,
                                bold = true,
                            )
                        }
                    }

                    Button(
                        onClick = {
                            when {
                                validDraftLines.isEmpty() -> onError("অন্তত একটি ডিমের পরিমাণ লিখুন।")
                                missingPriceCategories.isNotEmpty() -> onError(
                                    "${missingPriceCategories.joinToString(", ") { it.first.category.nameBn }} ডিমের ক্রয়মূল্য বসান।"
                                )
                                else -> {
                                    val lines = validDraftLines.map { (catState, qty, price) ->
                                        PurchaseLineInput(catState.category, qty, price)
                                    }
                                    onSaveBulkPurchases(companyName, dateKey, lines, laborBill, paidNow, method, note) {
                                        qtyInputs.clear()
                                        laborBillText = ""
                                        paidNowText = ""
                                        note = ""
                                    }
                                }
                            }
                        },
                        enabled = !isSaving,
                        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_purchase_btn"),
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (isSaving) "সংরক্ষণ হচ্ছে..."
                            else "ক্রয় ও কোম্পানির পাওনায় যুক্ত করুন (${BanglaFormat.formatTaka(grandTotal)})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "কোম্পানি ক্রয়ের তালিকা",
                subtitle = "মোট কেনা: ${BanglaFormat.formatInteger(state.companySummary.totalPurchasedQty)} পিস • কোম্পানি পাবে: ${BanglaFormat.formatTaka(state.companySummary.totalDueAmount)}",
            )
        }

        if (state.raw.companyPurchases.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.LocalShipping,
                    title = "এখনো কোনো কোম্পানি ক্রয় নেই",
                    subtitle = "ডিমের সংখ্যা বসালেই মোট ক্রয়মূল্য ও কোম্পানির পাওনা স্বয়ংক্রিয়ভাবে হিসাব হবে।",
                )
            }
        } else {
            items(state.raw.companyPurchases.take(60), key = { it.id }) { p ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (p.isCancelled) MaterialTheme.colorScheme.surfaceContainerLow
                        else MaterialTheme.colorScheme.surfaceContainerLowest
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(p.categoryNameSnapshot, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    SectorBadge(p.sector)
                                    if (p.isCancelled) CancelledBadge()
                                }
                                Text(
                                    "${BanglaFormat.formatDateKey(p.dateKey)} • ${p.companyName} • ${p.txCode}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row {
                                IconButton(
                                    onClick = { onOpenPurchaseReceipt(p) },
                                    modifier = Modifier.testTag("purchase_slip_btn_${p.id}"),
                                ) {
                                    Icon(
                                        Icons.Rounded.ReceiptLong,
                                        contentDescription = "স্লিপ ইমেজ ডাউনলোড",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                if (!p.isCancelled) {
                                    IconButton(
                                        onClick = { purchaseToEdit = p },
                                        modifier = Modifier.testTag("edit_purchase_${p.id}"),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Edit,
                                            contentDescription = "ক্রয়মূল্য সংশোধন করুন",
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    IconButton(onClick = { purchaseToCancel = p }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "ক্রয় বাতিল", tint = ledgerColors.due)
                                    }
                                }
                            }
                        }
                        Text(
                            "${BanglaFormat.formatInteger(p.quantity)} পিস × ${BanglaFormat.formatUnitPrice(p.unitBuyPrice)} = ${BanglaFormat.formatTaka(p.totalAmount)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (p.laborBill > 0.0) {
                            Text(
                                "লেবার বিল যুক্ত: ${BanglaFormat.formatTaka(p.laborBill)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = ledgerColors.warning,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        val rowDue = (p.totalAmount - p.paidAmount).coerceAtLeast(0.0)
                        Text(
                            "তৎক্ষণাৎ পরিশোধ: ${BanglaFormat.formatTaka(p.paidAmount)} • বাকি: ${BanglaFormat.formatTaka(rowDue)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    purchaseToEdit?.let { p ->
        EditPurchaseDialog(
            purchase = p,
            onDismiss = { purchaseToEdit = null },
            onDelete = {
                purchaseToEdit = null
                onCancelPurchase(it)
            },
            onSave = { newDate, newQty, newPrice, newLabor, newPaid, newNote, newCompanyName ->
                onUpdatePurchase(p, newDate, newQty, newPrice, newLabor, newPaid, newNote, newCompanyName) {
                    purchaseToEdit = null
                }
            },
        )
    }

    purchaseToCancel?.let { p ->
        ConfirmActionDialog(
            title = "কোম্পানি ক্রয় বাতিল করবেন?",
            message = "${p.txCode} (${p.categoryNameSnapshot} ${BanglaFormat.formatInteger(p.quantity)} পিস) বাতিল করলে স্টক, ক্রয়ের সাথে যুক্ত পরিশোধ ও লাভ-ক্ষতি পুনঃগণনা হবে।",
            confirmLabel = "হ্যাঁ, বাতিল করুন",
            isDestructive = true,
            onConfirm = { onCancelPurchase(p) },
            onDismiss = { purchaseToCancel = null },
        )
    }
}

@Composable
fun EditPurchaseDialog(
    purchase: CompanyPurchaseEntity,
    onDismiss: () -> Unit,
    onDelete: ((CompanyPurchaseEntity) -> Unit)? = null,
    onSave: (
        newDateKey: String,
        newQty: Int,
        newUnitPrice: Double,
        newLaborBill: Double,
        newPaid: Double,
        newNote: String,
        newCompanyName: String,
    ) -> Unit,
) {
    val ledgerColors = LocalLedgerColors.current
    val initialDue = (purchase.totalAmount - purchase.paidAmount).coerceAtLeast(0.0)
    var companyNameText by remember { mutableStateOf(purchase.companyName) }
    var dateKey by remember { mutableStateOf(purchase.dateKey) }
    var qtyText by remember { mutableStateOf(purchase.quantity.toString()) }
    var unitPriceText by remember { mutableStateOf(BanglaFormat.formatDecimalPlain(purchase.unitBuyPrice)) }
    var laborText by remember { mutableStateOf(if (purchase.laborBill > 0.0) BanglaFormat.formatDecimalPlain(purchase.laborBill) else "") }
    var paidText by remember { mutableStateOf(if (purchase.paidAmount > 0.0) BanglaFormat.formatDecimalPlain(purchase.paidAmount) else "") }
    var dueText by remember { mutableStateOf(if (initialDue > 0.0) BanglaFormat.formatDecimalPlain(initialDue) else "0") }
    var lastEditedField by remember { mutableStateOf("PAID") }
    var noteText by remember { mutableStateOf(purchase.note) }
    var confirmDelete by remember { mutableStateOf(false) }

    val qty = BanglaFormat.parseInt(qtyText)
    val unitPrice = BanglaFormat.parseNumber(unitPriceText)
    val labor = BanglaFormat.parseNumber(laborText).coerceAtLeast(0.0)
    val total = qty * unitPrice + labor
    val paid = if (lastEditedField == "DUE") {
        (total - BanglaFormat.parseNumber(dueText).coerceAtLeast(0.0)).coerceAtLeast(0.0)
    } else {
        BanglaFormat.parseNumber(paidText).coerceAtLeast(0.0)
    }
    val billDiff = total - paid // > 0 বাকি, < 0 অগ্রিম
    val displayPaid = if (lastEditedField == "DUE") {
        if (paid > 0.0) BanglaFormat.formatDecimalPlain(paid) else ""
    } else paidText
    val displayDue = if (lastEditedField == "DUE") {
        dueText
    } else BanglaFormat.formatDecimalPlain(billDiff.coerceAtLeast(0.0))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${purchase.categoryNameSnapshot} ক্রয় সংশোধন", fontWeight = FontWeight.Bold)
                    Text(
                        purchase.txCode,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (onDelete != null) {
                    IconButton(onClick = { confirmDelete = true }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "ক্রয় বাতিল করুন", tint = ledgerColors.due)
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = companyNameText,
                    onValueChange = { companyNameText = it },
                    label = { Text("কোম্পানির নাম") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_purchase_company_input"),
                )
                DateSelectorField("তারিখ", dateKey, onDateSelected = { dateKey = it })
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it.filter { ch -> ch.isDigit() || ch in '০'..'৯' } },
                    label = { Text("ডিমের পরিমাণ (পিস)") },
                    supportingText = if (qty >= 1000) {
                        { Text("= ${BanglaFormat.formatInteger(qty)} পিস", fontWeight = FontWeight.SemiBold) }
                    } else null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = unitPriceText,
                    onValueChange = { unitPriceText = it },
                    label = { Text("প্রতি পিস ক্রয়মূল্য (৳)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("edit_purchase_price_input"),
                )
                OutlinedTextField(
                    value = laborText,
                    onValueChange = { laborText = it },
                    label = { Text("লেবার বিল (৳)") },
                    placeholder = { Text("০") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("edit_purchase_labor_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(
                        onClick = {
                            lastEditedField = "PAID"
                            paidText = BanglaFormat.formatDecimalPlain(total)
                            dueText = "0"
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text("সম্পূর্ণ পরিশোধ")
                    }
                    TextButton(
                        onClick = {
                            lastEditedField = "DUE"
                            dueText = BanglaFormat.formatDecimalPlain(total)
                            paidText = ""
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text("সম্পূর্ণ বাকি")
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = displayPaid,
                        onValueChange = { txt ->
                            lastEditedField = "PAID"
                            paidText = txt
                            val p = BanglaFormat.parseNumber(txt).coerceAtLeast(0.0)
                            dueText = BanglaFormat.formatDecimalPlain((total - p).coerceAtLeast(0.0))
                        },
                        label = { Text("পরিশোধ (৳)") },
                        placeholder = { Text("০") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("edit_purchase_paid_input"),
                    )
                    OutlinedTextField(
                        value = displayDue,
                        onValueChange = { txt ->
                            lastEditedField = "DUE"
                            dueText = txt
                            val d = BanglaFormat.parseNumber(txt).coerceAtLeast(0.0)
                            val p = (total - d).coerceAtLeast(0.0)
                            paidText = if (p > 0.0) BanglaFormat.formatDecimalPlain(p) else ""
                        },
                        label = { Text("বাকি (৳)") },
                        placeholder = { Text("০") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f).testTag("edit_purchase_due_input"),
                    )
                }
                if (billDiff < -0.5) {
                    TextButton(
                        onClick = {
                            lastEditedField = "PAID"
                            paidText = BanglaFormat.formatDecimalPlain(total)
                            dueText = "0"
                        },
                    ) {
                        Text(
                            "অগ্রিম কাটুন (পরিশোধ = ${BanglaFormat.formatTaka(total)})",
                            color = ledgerColors.warning,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("মন্তব্য") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        LedgerSummaryRow("নতুন মোট ক্রয়", BanglaFormat.formatTaka(total), bold = true)
                        when {
                            billDiff > 0.5 -> LedgerSummaryRow("কোম্পানির বাকি", BanglaFormat.formatTaka(billDiff), ledgerColors.due, bold = true)
                            billDiff < -0.5 -> LedgerSummaryRow("কোম্পানিতে অগ্রিম", BanglaFormat.formatTaka(-billDiff), ledgerColors.warning, bold = true)
                            else -> LedgerSummaryRow("অবস্থা", "সম্পূর্ণ পরিশোধিত (৳০)", ledgerColors.profit, bold = true)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        dateKey,
                        qty,
                        unitPrice,
                        labor,
                        paid,
                        noteText,
                        companyNameText.ifBlank { purchase.companyName },
                    )
                },
                enabled = qty > 0 && unitPrice > 0.0,
                modifier = Modifier.testTag("save_edit_purchase_btn"),
            ) { Text("আপডেট করুন") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বাতিল") }
        },
    )

    if (confirmDelete && onDelete != null) {
        ConfirmActionDialog(
            title = "কোম্পানি ক্রয় বাতিল করবেন?",
            message = "${purchase.txCode} (${purchase.categoryNameSnapshot}) বাতিল করলে স্টক, পরিশোধ ও কোম্পানির পাওনা পুনঃগণনা হবে।",
            confirmLabel = "হ্যাঁ, বাতিল করুন",
            isDestructive = true,
            onConfirm = { onDelete(purchase) },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
fun CompanyPaymentScreen(
    state: ComputedLedgerState,
    isSaving: Boolean,
    onSavePayment: (dateKey: String, amount: Double, method: String, note: String, onDone: () -> Unit) -> Unit,
    onCancelPayment: (CompanyPaymentEntity) -> Unit,
    onEditPayment: (CompanyPaymentEntity) -> Unit,
    onOpenPaymentReceipt: (CompanyPaymentEntity) -> Unit,
    onEditCompanyBalance: () -> Unit,
    onClearCompanyBalance: () -> Unit,
    onToggleAutoForward: (Boolean) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ledgerColors = LocalLedgerColors.current
    val cs = state.companySummary
    var dateKey by remember { mutableStateOf(BanglaFormat.todayKey()) }
    var amountText by remember { mutableStateOf("") }
    var method by remember { mutableStateOf(PaymentMethod.CASH) }
    var note by remember { mutableStateOf("") }
    var payToCancel by remember { mutableStateOf<CompanyPaymentEntity?>(null) }
    var confirmClearAdvance by remember { mutableStateOf(false) }
    val amountValue = BanglaFormat.parseNumber(amountText)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Complete Company Payable / Paid / Due Summary Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(cs.companyName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (cs.totalLaborBill > 0.0) {
                        Text(
                            "মোট লেবার বিল (পাওনায় অন্তর্ভুক্ত): ${BanglaFormat.formatTaka(cs.totalLaborBill)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ledgerColors.warning,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            color = ledgerColors.regularSectorContainer.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("কোম্পানি পাবে", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(BanglaFormat.formatTaka(cs.totalPurchaseAmount), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = ledgerColors.regularSector)
                            }
                        }
                        Surface(
                            modifier = Modifier.weight(1f),
                            color = ledgerColors.profitContainer.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("মোট দিলাম", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(BanglaFormat.formatTaka(cs.totalPaidAmount), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = ledgerColors.profit)
                            }
                        }
                        Surface(
                            modifier = Modifier.weight(1f),
                            color = if (cs.hasDue) ledgerColors.dueContainer else ledgerColors.profitContainer,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    if (cs.hasAdvance) "অগ্রিম জমা" else "এখনো বাকি",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = when {
                                        cs.hasDue -> BanglaFormat.formatTaka(cs.dueAmount)
                                        cs.hasAdvance -> BanglaFormat.formatTaka(cs.advanceAmount)
                                        else -> "৳০"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (cs.hasDue) ledgerColors.due else ledgerColors.profit,
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    LedgerSummaryRow("মোট ক্রয় বিল (${BanglaFormat.formatInteger(cs.activePurchaseCount)} চালান)", BanglaFormat.formatTaka(cs.totalPurchaseAmount))
                    LedgerSummaryRow("↳ ক্লায়েন্ট থেকে সরাসরি জমা", BanglaFormat.formatTaka(cs.paidFromClientsAmount), ledgerColors.hatchingSector)
                    LedgerSummaryRow("↳ নিজে পরিশোধ (ক্রয়কালীন + আলাদা)", BanglaFormat.formatTaka(cs.paidDirectAmount), ledgerColors.profit)
                    if (abs(cs.balanceAdjustment) > 0.5) {
                        LedgerSummaryRow(
                            "হিসাব সমন্বয় (ম্যানুয়াল)",
                            (if (cs.balanceAdjustment > 0) "+" else "−") + BanglaFormat.formatTaka(abs(cs.balanceAdjustment)),
                            ledgerColors.warning,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onEditCompanyBalance,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier.weight(1f).testTag("company_edit_balance_btn"),
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("বাকি/অগ্রিম এডিট", maxLines = 1, style = MaterialTheme.typography.labelLarge)
                        }
                        if (cs.hasAdvance) {
                            FilledTonalButton(
                                onClick = { confirmClearAdvance = true },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f).testTag("company_clear_advance_btn"),
                            ) {
                                Text("অগ্রিম কাটুন (৳০)", maxLines = 1, style = MaterialTheme.typography.labelLarge, color = ledgerColors.due, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("ক্লায়েন্ট পেমেন্ট সরাসরি কোম্পানিতে যোগ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text("চালু থাকলে ক্লায়েন্ট টাকা দিলেই স্বয়ংক্রিয়ভাবে এখানে যোগ হবে", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = state.raw.autoForwardToCompany,
                            onCheckedChange = onToggleAutoForward,
                        )
                    }
                }
            }
        }

        // Form Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(title = "কোম্পানিকে টাকা পরিশোধ")

                    DateSelectorField(
                        label = "পরিশোধের তারিখ",
                        dateKey = dateKey,
                        onDateSelected = { dateKey = it },
                    )

                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("পরিশোধের পরিমাণ (৳)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        trailingIcon = {
                            if (cs.totalDueAmount > 0.5) {
                                TextButton(onClick = { amountText = BanglaFormat.formatDecimalPlain(cs.totalDueAmount) }) {
                                    Text("পুরো বকেয়া")
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("company_payment_amount_input"),
                    )

                    Text("পরিশোধের মাধ্যম", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    PaymentMethodChips(selectedMethod = method, onSelect = { method = it })

                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("মন্তব্য / চেক বা ট্রানজেকশন নম্বর") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Button(
                        onClick = {
                            if (amountValue <= 0.0) {
                                onError("সঠিক টাকার পরিমাণ লিখুন।")
                            } else {
                                onSavePayment(dateKey, amountValue, method, note) {
                                    amountText = ""
                                    note = ""
                                }
                            }
                        },
                        enabled = !isSaving,
                        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_company_payment_btn"),
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (isSaving) "সংরক্ষণ হচ্ছে..." else "পরিশোধ সংরক্ষণ করুন", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            SectionHeader(title = "পরিশোধের ইতিহাস")
        }

        if (state.raw.companyPayments.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.AttachMoney,
                    title = "কোনো পরিশোধের রেকর্ড নেই",
                    subtitle = "কোম্পানিকে টাকা পরিশোধ করলে প্রতিটি তারিখ ও পরিমাণ এখানে সংরক্ষিত থাকবে।",
                )
            }
        } else {
            items(state.raw.companyPayments.take(60), key = { it.id }) { pay ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (pay.isCancelled) MaterialTheme.colorScheme.surfaceContainerLow
                        else MaterialTheme.colorScheme.surfaceContainerLowest
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(BanglaFormat.formatDateKey(pay.dateKey), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                if (!pay.linkedClientPaymentId.isNullOrBlank() && !pay.isCancelled) {
                                    Surface(
                                        color = ledgerColors.hatchingSectorContainer,
                                        shape = RoundedCornerShape(8.dp),
                                    ) {
                                        Text(
                                            "ক্লায়েন্ট থেকে সরাসরি",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ledgerColors.hatchingSector,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                if (pay.isCancelled) CancelledBadge()
                            }
                            Text(
                                "${PaymentMethod.labelBn(pay.method)} • ${pay.txCode}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (pay.note.isNotBlank()) {
                                Text(pay.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                BanglaFormat.formatTaka(pay.amount),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (pay.isCancelled) MaterialTheme.colorScheme.onSurfaceVariant else ledgerColors.profit,
                            )
                            IconButton(
                                onClick = { onOpenPaymentReceipt(pay) },
                                modifier = Modifier.testTag("company_pay_slip_btn_${pay.id}"),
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
                                    modifier = Modifier.testTag("edit_company_pay_${pay.id}"),
                                ) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = "পরিশোধ এডিট করুন",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                IconButton(onClick = { payToCancel = pay }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "পেমেন্ট বাতিল", tint = ledgerColors.due)
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    payToCancel?.let { p ->
        ConfirmActionDialog(
            title = "কোম্পানি পরিশোধ বাতিল করবেন?",
            message = "${p.txCode} (${BanglaFormat.formatTaka(p.amount)}) বাতিল করলে কোম্পানির বকেয়া ও যুক্ত এন্ট্রি পুনঃগণনা হবে।",
            confirmLabel = "হ্যাঁ, বাতিল করুন",
            isDestructive = true,
            onConfirm = { onCancelPayment(p) },
            onDismiss = { payToCancel = null },
        )
    }

    if (confirmClearAdvance) {
        ConfirmActionDialog(
            title = "কোম্পানির অগ্রিম কাটবেন?",
            message = "${cs.companyName}-এ থাকা অগ্রিম ${BanglaFormat.formatTaka(cs.advanceAmount)} কেটে হিসাব ৳০ (পরিশোধিত) করে দেবেন?",
            confirmLabel = "হ্যাঁ, ৳০ করুন",
            isDestructive = true,
            onConfirm = onClearCompanyBalance,
            onDismiss = { confirmClearAdvance = false },
        )
    }
}

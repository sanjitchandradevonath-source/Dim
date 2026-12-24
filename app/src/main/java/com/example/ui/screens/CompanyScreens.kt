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
import androidx.compose.runtime.getValue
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
import com.example.data.local.EggCategoryEntity
import com.example.data.local.EggSector
import com.example.data.local.PaymentMethod
import com.example.data.model.ComputedLedgerState
import com.example.ui.components.CancelledBadge
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.DateSelectorField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LedgerSummaryRow
import com.example.ui.components.PaymentMethodChips
import com.example.ui.components.SectionHeader
import com.example.ui.components.SectorBadge
import com.example.ui.theme.LocalLedgerColors
import com.example.util.BanglaFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompanyPurchaseScreen(
    state: ComputedLedgerState,
    isSaving: Boolean,
    onSavePurchase: (
        companyName: String,
        dateKey: String,
        category: EggCategoryEntity,
        quantity: Int,
        unitBuyPrice: Double,
        paidNow: Double,
        method: String,
        note: String,
        onDone: () -> Unit,
    ) -> Unit,
    onCancelPurchase: (CompanyPurchaseEntity) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ledgerColors = LocalLedgerColors.current
    var companyName by remember(state.raw.companyName) { mutableStateOf(state.raw.companyName) }
    var dateKey by remember { mutableStateOf(BanglaFormat.todayKey()) }
    var selectedCatId by remember(state.raw.categories) {
        mutableStateOf(state.raw.categories.firstOrNull()?.id.orEmpty())
    }
    var catDropdownExpanded by remember { mutableStateOf(false) }
    var qtyText by remember { mutableStateOf("") }
    var unitPriceText by remember { mutableStateOf("") }
    var paidNowText by remember { mutableStateOf("") }
    var method by remember { mutableStateOf(PaymentMethod.CASH) }
    var note by remember { mutableStateOf("") }
    var purchaseToCancel by remember { mutableStateOf<CompanyPurchaseEntity?>(null) }

    val selectedCat = state.raw.categories.find { it.id == selectedCatId } ?: state.raw.categories.firstOrNull()
    val qty = BanglaFormat.parseInt(qtyText)
    val unitPrice = BanglaFormat.parseNumber(unitPriceText)
    val totalAmount = qty * unitPrice
    val paidNow = BanglaFormat.parseNumber(paidNowText)
    val dueAmount = (totalAmount - paidNow).coerceAtLeast(0.0)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SectionHeader(
                        title = "কোম্পানি থেকে ডিম ক্রয়",
                        subtitle = "একক সরবরাহকারী কোম্পানির ক্রয় ও স্টক যোগ করুন",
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

                    ExposedDropdownMenuBox(
                        expanded = catDropdownExpanded,
                        onExpandedChange = { catDropdownExpanded = it },
                    ) {
                        OutlinedTextField(
                            value = selectedCat?.let { "${it.nameBn} (${EggSector.labelBn(it.sector)})" } ?: "ক্যাটাগরি নির্বাচন করুন",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("ডিমের ক্যাটাগরি") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(catDropdownExpanded) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        )
                        ExposedDropdownMenu(
                            expanded = catDropdownExpanded,
                            onDismissRequest = { catDropdownExpanded = false },
                        ) {
                            state.raw.categories.forEach { cat ->
                                val curStock = state.categoryStateById(cat.id)?.currentStockQty ?: 0
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text("${cat.nameBn} (${EggSector.labelBn(cat.sector)})", fontWeight = FontWeight.SemiBold)
                                            Spacer(Modifier.width(8.dp))
                                            Text("স্টক ${BanglaFormat.formatInteger(curStock)}", style = MaterialTheme.typography.labelSmall)
                                        }
                                    },
                                    onClick = {
                                        selectedCatId = cat.id
                                        catDropdownExpanded = false
                                    },
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = qtyText,
                            onValueChange = { qtyText = it.filter { ch -> ch.isDigit() || ch in '০'..'৯' } },
                            label = { Text("ডিমের পরিমাণ (পিস)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f).testTag("purchase_qty_input"),
                        )
                        OutlinedTextField(
                            value = unitPriceText,
                            onValueChange = { unitPriceText = it },
                            label = { Text("প্রতি পিস ক্রয়মূল্য (৳)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f).testTag("purchase_price_input"),
                        )
                    }

                    OutlinedTextField(
                        value = paidNowText,
                        onValueChange = { paidNowText = it },
                        label = { Text("এখন পরিশোধ (৳)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        trailingIcon = {
                            if (totalAmount > 0) {
                                TextButton(onClick = { paidNowText = BanglaFormat.formatDecimalPlain(totalAmount) }) {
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

                    Surface(
                        color = ledgerColors.regularSectorContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(14.dp),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            LedgerSummaryRow("মোট ক্রয়মূল্য", BanglaFormat.formatTaka(totalAmount), bold = true)
                            LedgerSummaryRow("এখন পরিশোধ", BanglaFormat.formatTaka(paidNow), ledgerColors.profit)
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                            LedgerSummaryRow(
                                "কোম্পানির বকেয়া",
                                BanglaFormat.formatTaka(dueAmount),
                                valueColor = if (dueAmount > 0.5) ledgerColors.due else ledgerColors.profit,
                                bold = true,
                            )
                        }
                    }

                    Button(
                        onClick = {
                            when {
                                selectedCat == null -> onError("ডিমের ক্যাটাগরি নির্বাচন করুন।")
                                qty <= 0 -> onError("সঠিক পরিমাণ লিখুন।")
                                unitPrice <= 0.0 -> onError("প্রতি পিস ক্রয়মূল্য লিখুন।")
                                else -> onSavePurchase(
                                    companyName, dateKey, selectedCat, qty, unitPrice, paidNow, method, note
                                ) {
                                    qtyText = ""
                                    unitPriceText = ""
                                    paidNowText = ""
                                    note = ""
                                }
                            }
                        },
                        enabled = !isSaving,
                        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_purchase_btn"),
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (isSaving) "সংরক্ষণ হচ্ছে..." else "ক্রয় সংরক্ষণ করুন", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "কোম্পানি ক্রয়ের তালিকা",
                subtitle = "মোট কেনা: ${BanglaFormat.formatInteger(state.companySummary.totalPurchasedQty)} পিস • ${BanglaFormat.formatTaka(state.companySummary.totalPurchaseAmount)}",
            )
        }

        if (state.raw.companyPurchases.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.LocalShipping,
                    title = "এখনো কোনো কোম্পানি ক্রয় নেই",
                    subtitle = "ডিম কিনলে স্টক ও গড় ক্রয়মূল্য (WAC) স্বয়ংক্রিয়ভাবে হিসাব হবে।",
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
                            if (!p.isCancelled) {
                                IconButton(onClick = { purchaseToCancel = p }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "ক্রয় বাতিল", tint = ledgerColors.due)
                                }
                            }
                        }
                        Text(
                            "${BanglaFormat.formatInteger(p.quantity)} পিস × ${BanglaFormat.formatUnitPrice(p.unitBuyPrice)} = ${BanglaFormat.formatTaka(p.totalAmount)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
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
fun CompanyPaymentScreen(
    state: ComputedLedgerState,
    isSaving: Boolean,
    onSavePayment: (dateKey: String, amount: Double, method: String, note: String, onDone: () -> Unit) -> Unit,
    onCancelPayment: (CompanyPaymentEntity) -> Unit,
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
                            color = if (cs.totalDueAmount > 0.5) ledgerColors.dueContainer else ledgerColors.profitContainer,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("এখনো বাকি", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(BanglaFormat.formatTaka(cs.totalDueAmount), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = if (cs.totalDueAmount > 0.5) ledgerColors.due else ledgerColors.profit)
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    LedgerSummaryRow("মোট ক্রয় বিল (${BanglaFormat.formatInteger(cs.activePurchaseCount)} চালান)", BanglaFormat.formatTaka(cs.totalPurchaseAmount))
                    LedgerSummaryRow("↳ ক্লায়েন্ট থেকে সরাসরি জমা", BanglaFormat.formatTaka(cs.paidFromClientsAmount), ledgerColors.hatchingSector)
                    LedgerSummaryRow("↳ নিজে পরিশোধ (ক্রয়কালীন + আলাদা)", BanglaFormat.formatTaka(cs.paidDirectAmount), ledgerColors.profit)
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
                            if (!pay.isCancelled) {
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
            message = "${p.txCode} (${BanglaFormat.formatTaka(p.amount)}) বাতিল করলে কোম্পানির বকেয়া পুনরায় বেড়ে যাবে।",
            confirmLabel = "হ্যাঁ, বাতিল করুন",
            isDestructive = true,
            onConfirm = { onCancelPayment(p) },
            onDismiss = { payToCancel = null },
        )
    }
}

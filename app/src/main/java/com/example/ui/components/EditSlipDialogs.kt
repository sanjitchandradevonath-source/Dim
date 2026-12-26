package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.ClientPaymentEntity
import com.example.data.local.CompanyPaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.local.SaleEntity
import com.example.data.model.ComputedLedgerState
import com.example.data.model.SaleWithItems
import com.example.data.repository.SaleLineInput
import com.example.ui.theme.LocalLedgerColors
import com.example.util.BanglaFormat
import java.util.UUID
import kotlin.math.abs

private data class EditableSaleLine(
    val rowId: String,
    val categoryId: String,
    val qtyText: String,
    val priceText: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditSaleDialog(
    state: ComputedLedgerState,
    saleWithItems: SaleWithItems,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (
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
    ) -> Unit,
) {
    val sale = saleWithItems.sale
    val ledgerColors = LocalLedgerColors.current
    val selectableClients = remember(state.raw.clients, sale.clientId) {
        state.raw.clients.filter { !it.isArchived || it.id == sale.clientId }
    }
    val linkedPayment = remember(state.raw.clientPayments, sale.clientId, sale.txCode) {
        state.raw.clientPayments.firstOrNull {
            !it.isCancelled &&
                it.clientId == sale.clientId &&
                it.note.contains("বিক্রির সাথে জমা (${sale.txCode})")
        }
    }

    var selectedClientId by remember { mutableStateOf(sale.clientId) }
    var clientExpanded by remember { mutableStateOf(false) }
    var dateKey by remember { mutableStateOf(sale.dateKey) }
    var sector by remember { mutableStateOf(sale.sector) }
    var laborBillText by remember {
        mutableStateOf(if (sale.laborBill > 0.0) BanglaFormat.formatDecimalPlain(sale.laborBill) else "")
    }
    var paymentMode by remember {
        mutableStateOf(if ((linkedPayment?.amount ?: 0.0) > 0.0) "CASH" else "DUE")
    }
    var paidNowText by remember {
        val initialPaid = linkedPayment?.amount ?: 0.0
        mutableStateOf(if (initialPaid > 0.0) BanglaFormat.formatDecimalPlain(initialPaid) else "")
    }
    var paidManuallyEdited by remember { mutableStateOf(true) }
    var paymentMethod by remember { mutableStateOf(linkedPayment?.method ?: PaymentMethod.CASH) }
    var forwardToCompany by remember {
        mutableStateOf(linkedPayment?.autoForwardedToCompany ?: state.raw.autoForwardToCompany)
    }
    var note by remember { mutableStateOf(sale.note) }

    val lineRows = remember(saleWithItems.sale.id) {
        mutableStateListOf<EditableSaleLine>().apply {
            if (saleWithItems.items.isNotEmpty()) {
                saleWithItems.items.forEach { item ->
                    add(
                        EditableSaleLine(
                            rowId = UUID.randomUUID().toString(),
                            categoryId = item.categoryId,
                            qtyText = item.quantity.toString(),
                            priceText = BanglaFormat.formatDecimalPlain(item.unitSellPrice),
                        )
                    )
                }
            } else {
                val fallback = state.raw.categories.firstOrNull { it.sector == sale.sector }
                if (fallback != null) {
                    add(
                        EditableSaleLine(
                            rowId = UUID.randomUUID().toString(),
                            categoryId = fallback.id,
                            qtyText = "",
                            priceText = BanglaFormat.formatDecimalPlain(fallback.defaultSellPrice),
                        )
                    )
                }
            }
        }
    }

    val sectorCategories = remember(state.raw.categories, sector) {
        state.raw.categories.filter { it.sector == sector }
    }
    val allCategoriesById = remember(state.raw.categories) {
        state.raw.categories.associateBy { it.id }
    }

    val validLines = lineRows.mapNotNull { row ->
        val qty = BanglaFormat.parseInt(row.qtyText)
        val price = BanglaFormat.parseNumber(row.priceText)
        val cat = allCategoriesById[row.categoryId] ?: return@mapNotNull null
        if (qty > 0) {
            SaleLineInput(
                categoryId = cat.id,
                categoryNameSnapshot = cat.nameBn,
                quantity = qty,
                unitSellPrice = price.coerceAtLeast(0.0),
            )
        } else null
    }
    val eggTotal = validLines.sumOf { it.quantity * it.unitSellPrice }
    val laborBill = BanglaFormat.parseNumber(laborBillText).coerceAtLeast(0.0)
    val grandTotal = eggTotal + laborBill
    val paidNow = when {
        paymentMode == "CASH" && !paidManuallyEdited -> grandTotal
        else -> BanglaFormat.parseNumber(paidNowText).coerceAtLeast(0.0)
    }
    val billDiff = grandTotal - paidNow
    val selectedClient = selectableClients.find { it.id == selectedClientId }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 18.dp)
                .heightIn(max = 720.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "বিক্রি স্লিপ এডিট করুন",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "আইডি: ${sale.txCode}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFD0F0E2),
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "বন্ধ করুন", tint = Color.White)
                    }
                }

                // Body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Client selector
                    ExposedDropdownMenuBox(
                        expanded = clientExpanded,
                        onExpandedChange = { clientExpanded = it },
                    ) {
                        OutlinedTextField(
                            value = selectedClient?.name ?: "ক্লায়েন্ট নির্বাচন করুন",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("ক্লায়েন্ট") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = clientExpanded) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        )
                        ExposedDropdownMenu(
                            expanded = clientExpanded,
                            onDismissRequest = { clientExpanded = false },
                        ) {
                            selectableClients.forEach { client ->
                                DropdownMenuItem(
                                    text = { Text(client.name, fontWeight = FontWeight.SemiBold) },
                                    onClick = {
                                        selectedClientId = client.id
                                        clientExpanded = false
                                    },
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
                        onSelect = { newSector ->
                            if (newSector != sector) {
                                sector = newSector
                                val defaultCat = state.raw.categories.firstOrNull { it.sector == newSector }
                                if (defaultCat != null) {
                                    lineRows.indices.forEach { i ->
                                        val rowCat = allCategoriesById[lineRows[i].categoryId]
                                        if (rowCat?.sector != newSector) {
                                            lineRows[i] = lineRows[i].copy(
                                                categoryId = defaultCat.id,
                                                priceText = BanglaFormat.formatDecimalPlain(defaultCat.defaultSellPrice),
                                            )
                                        }
                                    }
                                }
                            }
                        },
                    )

                    Text(
                        text = "ডিমের লাইন সমূহ (একই ডিম ভিন্ন দরে দিতে 'আরেকটি দর' চাপুন)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    lineRows.forEachIndexed { index, row ->
                        val cat = allCategoriesById[row.categoryId] ?: sectorCategories.firstOrNull()
                        var catMenuExpanded by remember(row.rowId) { mutableStateOf(false) }
                        val qty = BanglaFormat.parseInt(row.qtyText)
                        val price = BanglaFormat.parseNumber(row.priceText)
                        val lineTotal = qty * price

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    ExposedDropdownMenuBox(
                                        expanded = catMenuExpanded,
                                        onExpandedChange = { catMenuExpanded = it },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        OutlinedTextField(
                                            value = cat?.nameBn ?: "",
                                            onValueChange = {},
                                            readOnly = true,
                                            singleLine = true,
                                            label = { Text("ডিমের ধরন") },
                                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(catMenuExpanded) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                                        )
                                        ExposedDropdownMenu(
                                            expanded = catMenuExpanded,
                                            onDismissRequest = { catMenuExpanded = false },
                                        ) {
                                            sectorCategories.forEach { option ->
                                                DropdownMenuItem(
                                                    text = { Text(option.nameBn) },
                                                    onClick = {
                                                        lineRows[index] = row.copy(
                                                            categoryId = option.id,
                                                            priceText = if (row.categoryId == option.id) row.priceText
                                                            else BanglaFormat.formatDecimalPlain(option.defaultSellPrice),
                                                        )
                                                        catMenuExpanded = false
                                                    },
                                                )
                                            }
                                        }
                                    }
                                    if (lineRows.size > 1) {
                                        Spacer(Modifier.width(4.dp))
                                        IconButton(
                                            onClick = { lineRows.removeAt(index) },
                                        ) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = "লাইন মুছে ফেলুন",
                                                tint = ledgerColors.due,
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    OutlinedTextField(
                                        value = row.qtyText,
                                        onValueChange = { txt ->
                                            lineRows[index] = row.copy(
                                                qtyText = txt.filter { ch -> ch.isDigit() || ch in '০'..'৯' }
                                            )
                                        },
                                        singleLine = true,
                                        label = { Text("পরিমাণ (পিস)") },
                                        supportingText = if (qty >= 1000) {
                                            { Text("= ${BanglaFormat.formatInteger(qty)} পিস") }
                                        } else null,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.weight(1.2f),
                                    )
                                    OutlinedTextField(
                                        value = row.priceText,
                                        onValueChange = { txt ->
                                            lineRows[index] = row.copy(priceText = txt)
                                        },
                                        singleLine = true,
                                        label = { Text("দর (৳/পিস)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        modifier = Modifier.weight(1f),
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    TextButton(
                                        onClick = {
                                            lineRows.add(
                                                index + 1,
                                                EditableSaleLine(
                                                    rowId = UUID.randomUUID().toString(),
                                                    categoryId = row.categoryId,
                                                    qtyText = "",
                                                    priceText = row.priceText,
                                                )
                                            )
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("আরেকটি দর", style = MaterialTheme.typography.labelLarge)
                                    }
                                    Text(
                                        text = BanglaFormat.formatTaka(lineTotal),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            val defaultCat = sectorCategories.firstOrNull() ?: return@OutlinedButton
                            lineRows.add(
                                EditableSaleLine(
                                    rowId = UUID.randomUUID().toString(),
                                    categoryId = defaultCat.id,
                                    qtyText = "",
                                    priceText = BanglaFormat.formatDecimalPlain(defaultCat.defaultSellPrice),
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("নতুন ডিমের লাইন যোগ করুন")
                    }

                    OutlinedTextField(
                        value = laborBillText,
                        onValueChange = { laborBillText = it },
                        label = { Text("লেবার বিল (৳)") },
                        placeholder = { Text("০") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // Cash / Due Mode toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val isCash = paymentMode == "CASH"
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    paymentMode = "CASH"
                                    paidManuallyEdited = false
                                    paidNowText = ""
                                },
                            color = if (isCash) ledgerColors.profitContainer else Color.Transparent,
                            border = if (isCash) BorderStroke(1.dp, ledgerColors.profit.copy(alpha = 0.5f)) else null,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Payments, contentDescription = null, tint = if (isCash) ledgerColors.profit else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("নগদ (Cash)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = if (isCash) ledgerColors.profit else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        val isDue = paymentMode == "DUE"
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    paymentMode = "DUE"
                                    paidManuallyEdited = true
                                    paidNowText = ""
                                },
                            color = if (isDue) ledgerColors.dueContainer else Color.Transparent,
                            border = if (isDue) BorderStroke(1.dp, ledgerColors.due.copy(alpha = 0.5f)) else null,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.ReceiptLong, contentDescription = null, tint = if (isDue) ledgerColors.due else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("বাকি (Due)", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = if (isDue) ledgerColors.due else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    val displayPaid = if (paymentMode == "CASH" && !paidManuallyEdited && grandTotal > 0) {
                        BanglaFormat.formatDecimalPlain(grandTotal)
                    } else paidNowText

                    OutlinedTextField(
                        value = displayPaid,
                        onValueChange = {
                            paidManuallyEdited = true
                            paidNowText = it
                        },
                        label = { Text("বিক্রির সাথে জমা (৳)") },
                        placeholder = { Text("০ (সম্পূর্ণ বাকি)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        trailingIcon = {
                            if (grandTotal > 0) {
                                TextButton(onClick = {
                                    paymentMode = "CASH"
                                    paidManuallyEdited = false
                                    paidNowText = ""
                                }) {
                                    Text("সম্পূর্ণ")
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (paidNow > 0) {
                        PaymentMethodChips(selectedMethod = paymentMethod, onSelect = { paymentMethod = it })
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "সরাসরি কোম্পানির হিসাবে যোগ করুন",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                            )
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

                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            LedgerSummaryRow("ডিমের মোট মূল্য", BanglaFormat.formatTaka(eggTotal))
                            if (laborBill > 0) {
                                LedgerSummaryRow("লেবার বিল", BanglaFormat.formatTaka(laborBill), ledgerColors.warning)
                            }
                            LedgerSummaryRow("নতুন সর্বমোট বিল", BanglaFormat.formatTaka(grandTotal), MaterialTheme.colorScheme.primary, bold = true)
                            if (paidNow > 0) {
                                LedgerSummaryRow("এখন জমা", BanglaFormat.formatTaka(paidNow), ledgerColors.profit)
                            }
                            when {
                                billDiff > 0.5 -> LedgerSummaryRow("বাকি থাকবে", BanglaFormat.formatTaka(billDiff), ledgerColors.due, bold = true)
                                billDiff < -0.5 -> LedgerSummaryRow("অগ্রিম জমা", BanglaFormat.formatTaka(abs(billDiff)), ledgerColors.profit, bold = true)
                                else -> LedgerSummaryRow("অবস্থা", "সম্পূর্ণ পরিশোধিত", ledgerColors.profit, bold = true)
                            }
                        }
                    }
                }

                // Footer
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("বাতিল")
                    }
                    Button(
                        onClick = {
                            onSave(
                                sale,
                                selectedClientId,
                                dateKey,
                                sector,
                                validLines,
                                laborBill,
                                paidNow,
                                paymentMethod,
                                forwardToCompany,
                                note,
                            )
                        },
                        enabled = !isSaving && selectedClientId.isNotBlank() && validLines.isNotEmpty(),
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("save_edit_sale_btn"),
                    ) {
                        Text(if (isSaving) "আপডেট হচ্ছে..." else "আপডেট করুন", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun EditClientPaymentDialog(
    payment: ClientPaymentEntity,
    clientName: String,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        existing: ClientPaymentEntity,
        newDateKey: String,
        newAmount: Double,
        newMethod: String,
        newForwardToCompany: Boolean,
        newNote: String,
    ) -> Unit,
) {
    var dateKey by remember { mutableStateOf(payment.dateKey) }
    var amountText by remember { mutableStateOf(BanglaFormat.formatDecimalPlain(payment.amount)) }
    var method by remember { mutableStateOf(payment.method) }
    var forwardToCompany by remember { mutableStateOf(payment.autoForwardedToCompany) }
    var note by remember { mutableStateOf(payment.note) }
    val amountValue = BanglaFormat.parseNumber(amountText)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("পেমেন্ট স্লিপ এডিট করুন", fontWeight = FontWeight.Bold)
                Text(
                    "$clientName • ${payment.txCode}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DateSelectorField("জমার তারিখ", dateKey, onDateSelected = { dateKey = it })
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("জমার পরিমাণ (৳)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("edit_client_payment_amount_input"),
                )
                Text("পেমেন্ট মাধ্যম", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                PaymentMethodChips(selectedMethod = method, onSelect = { method = it })
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "সরাসরি কোম্পানির হিসাবে যোগ করুন",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = forwardToCompany,
                        onCheckedChange = { forwardToCompany = it },
                    )
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("মন্তব্য") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(payment, dateKey, amountValue, method, forwardToCompany, note) },
                enabled = !isSaving && amountValue > 0.0,
                modifier = Modifier.testTag("save_edit_client_payment_btn"),
            ) { Text("আপডেট করুন") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বাতিল") }
        },
    )
}

@Composable
fun EditCompanyPaymentDialog(
    payment: CompanyPaymentEntity,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        existing: CompanyPaymentEntity,
        newDateKey: String,
        newAmount: Double,
        newMethod: String,
        newNote: String,
    ) -> Unit,
) {
    var dateKey by remember { mutableStateOf(payment.dateKey) }
    var amountText by remember { mutableStateOf(BanglaFormat.formatDecimalPlain(payment.amount)) }
    var method by remember { mutableStateOf(payment.method) }
    var note by remember { mutableStateOf(payment.note) }
    val amountValue = BanglaFormat.parseNumber(amountText)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("কোম্পানি পরিশোধ এডিট", fontWeight = FontWeight.Bold)
                Text(
                    payment.txCode,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DateSelectorField("পরিশোধের তারিখ", dateKey, onDateSelected = { dateKey = it })
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("পরিশোধের পরিমাণ (৳)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("edit_company_payment_amount_input"),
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
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(payment, dateKey, amountValue, method, note) },
                enabled = !isSaving && amountValue > 0.0,
                modifier = Modifier.testTag("save_edit_company_payment_btn"),
            ) { Text("আপডেট করুন") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বাতিল") }
        },
    )
}

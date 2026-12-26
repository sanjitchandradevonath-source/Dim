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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.ClientPaymentEntity
import com.example.data.local.PaymentMethod
import com.example.data.model.ComputedLedgerState
import com.example.ui.components.CancelledBadge
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.DateSelectorField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LedgerSummaryRow
import com.example.ui.components.PaymentMethodChips
import com.example.ui.components.SectionHeader
import com.example.ui.theme.LocalLedgerColors
import com.example.util.BanglaFormat

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClientPaymentScreen(
    state: ComputedLedgerState,
    preselectedClientId: String?,
    onPreselectedConsumed: () -> Unit,
    isSaving: Boolean,
    onSavePayment: (clientId: String, dateKey: String, amount: Double, method: String, note: String, forwardToCompany: Boolean, onDone: () -> Unit) -> Unit,
    onCancelPayment: (ClientPaymentEntity) -> Unit,
    onEditPayment: (ClientPaymentEntity) -> Unit,
    onOpenPaymentReceipt: (ClientPaymentEntity) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ledgerColors = LocalLedgerColors.current
    val activeClients = remember(state.raw.clients) { state.raw.clients.filter { !it.isArchived } }
    val clientNameMap = remember(state.raw.clients) { state.raw.clients.associate { it.id to it.name } }

    var selectedClientId by remember { mutableStateOf(activeClients.firstOrNull()?.id.orEmpty()) }
    var dropdownExpanded by remember { mutableStateOf(false) }
    var dateKey by remember { mutableStateOf(BanglaFormat.todayKey()) }
    var amountText by remember { mutableStateOf("") }
    var method by remember { mutableStateOf(PaymentMethod.CASH) }
    var note by remember { mutableStateOf("") }
    var forwardToCompany by remember(state.raw.autoForwardToCompany) {
        mutableStateOf(state.raw.autoForwardToCompany)
    }
    var paymentToCancel by remember { mutableStateOf<ClientPaymentEntity?>(null) }

    LaunchedEffect(preselectedClientId, activeClients) {
        if (!preselectedClientId.isNullOrBlank()) {
            selectedClientId = preselectedClientId
            onPreselectedConsumed()
        } else if (selectedClientId.isBlank() && activeClients.isNotEmpty()) {
            selectedClientId = activeClients.first().id
        }
    }

    val selectedSummary = state.clientSummaryById(selectedClientId)
    val amountValue = BanglaFormat.parseNumber(amountText)
    val currentDue = selectedSummary?.totalDue ?: 0.0
    val afterDue = currentDue - amountValue
    val currentCompanyDue = state.companySummary.totalDueAmount
    val afterCompanyDue = currentCompanyDue - amountValue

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
                        title = "ক্লায়েন্টের টাকা জমা",
                        subtitle = "আংশিক বা সম্পূর্ণ বকেয়া জমা দিন",
                    )

                    ExposedDropdownMenuBox(
                        expanded = dropdownExpanded,
                        onExpandedChange = { dropdownExpanded = it },
                    ) {
                        OutlinedTextField(
                            value = selectedSummary?.client?.name ?: "ক্লায়েন্ট নির্বাচন করুন",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("ক্লায়েন্ট") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(dropdownExpanded) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        )
                        ExposedDropdownMenu(
                            expanded = dropdownExpanded,
                            onDismissRequest = { dropdownExpanded = false },
                        ) {
                            activeClients.forEach { c ->
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Text(c.name, fontWeight = FontWeight.SemiBold)
                                            Spacer(Modifier.width(12.dp))
                                            val cSum = state.clientSummaryById(c.id)
                                            val (labelText, labelColor) = when {
                                                cSum?.hasDue == true -> "বাকি ${BanglaFormat.formatTaka(cSum.dueAmount)}" to ledgerColors.due
                                                cSum?.hasAdvance == true -> "অগ্রিম ${BanglaFormat.formatTaka(cSum.advanceAmount)}" to ledgerColors.profit
                                                else -> "পরিশোধিত" to ledgerColors.profit
                                            }
                                            Text(
                                                labelText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = labelColor,
                                            )
                                        }
                                    },
                                    onClick = {
                                        selectedClientId = c.id
                                        dropdownExpanded = false
                                    },
                                )
                            }
                        }
                    }

                    if (selectedSummary != null) {
                        Surface(
                            color = if (currentDue > 0.5) ledgerColors.dueContainer else ledgerColors.profitContainer,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                LedgerSummaryRow("সাধারণ ডিম বিক্রি", BanglaFormat.formatTaka(selectedSummary.regularSalesTotal))
                                LedgerSummaryRow("হ্যাচিং ডিম বিক্রি", BanglaFormat.formatTaka(selectedSummary.hatchingSalesTotal))
                                when {
                                    selectedSummary.hasDue -> LedgerSummaryRow(
                                        "বর্তমান বকেয়া (কম দিয়েছে)",
                                        BanglaFormat.formatTaka(selectedSummary.dueAmount),
                                        valueColor = ledgerColors.due,
                                        bold = true,
                                    )
                                    selectedSummary.hasAdvance -> LedgerSummaryRow(
                                        "বর্তমান অগ্রিম জমা (বেশি দিয়েছে)",
                                        BanglaFormat.formatTaka(selectedSummary.advanceAmount),
                                        valueColor = ledgerColors.profit,
                                        bold = true,
                                    )
                                    else -> LedgerSummaryRow(
                                        "বর্তমান হিসাব",
                                        "পরিশোধিত (৳০)",
                                        valueColor = ledgerColors.profit,
                                        bold = true,
                                    )
                                }
                                if (amountValue > 0) {
                                    when {
                                        afterDue > 0.5 -> LedgerSummaryRow(
                                            "জমার পর নতুন বকেয়া",
                                            BanglaFormat.formatTaka(afterDue),
                                            valueColor = ledgerColors.warning,
                                            bold = true,
                                        )
                                        afterDue < -0.5 -> LedgerSummaryRow(
                                            "জমার পর নতুন অগ্রিম জমা",
                                            BanglaFormat.formatTaka(-afterDue),
                                            valueColor = ledgerColors.profit,
                                            bold = true,
                                        )
                                        else -> LedgerSummaryRow(
                                            "জমার পর হিসাব",
                                            "সম্পূর্ণ পরিশোধিত (৳০)",
                                            valueColor = ledgerColors.profit,
                                            bold = true,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    DateSelectorField(
                        label = "জমার তারিখ",
                        dateKey = dateKey,
                        onDateSelected = { dateKey = it },
                    )

                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("জমার পরিমাণ (৳)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        trailingIcon = {
                            if (currentDue > 0.5) {
                                TextButton(onClick = { amountText = BanglaFormat.formatDecimalPlain(currentDue) }) {
                                    Text("পুরো বকেয়া")
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("client_payment_amount_input"),
                    )

                    Text("পেমেন্টের মাধ্যম", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    PaymentMethodChips(selectedMethod = method, onSelect = { method = it })

                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("মন্তব্য (ঐচ্ছিক)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    // Direct forward to company switch card
                    Surface(
                        color = if (forwardToCompany) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            if (forwardToCompany) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                            else MaterialTheme.colorScheme.outlineVariant,
                        ),
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "সরাসরি কোম্পানির হিসাবে যোগ করুন",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        text = "ক্লায়েন্টের এই টাকা সরাসরি ${state.companySummary.companyName}-এ পরিশোধ হিসেবে যুক্ত হবে",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = forwardToCompany,
                                    onCheckedChange = { forwardToCompany = it },
                                    modifier = Modifier.testTag("forward_to_company_switch"),
                                )
                            }
                            if (forwardToCompany) {
                                LedgerSummaryRow(
                                    "কোম্পানির বর্তমান বাকি",
                                    BanglaFormat.formatTaka(currentCompanyDue),
                                )
                                if (amountValue > 0) {
                                    LedgerSummaryRow(
                                        "জমার পর কোম্পানির বাকি",
                                        BanglaFormat.formatTaka(afterCompanyDue),
                                        valueColor = if (afterCompanyDue > 0.5) ledgerColors.warning else ledgerColors.profit,
                                        bold = true,
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            when {
                                selectedClientId.isBlank() -> onError("ক্লায়েন্ট নির্বাচন করুন।")
                                amountValue <= 0.0 -> onError("সঠিক টাকার পরিমাণ লিখুন।")
                                else -> onSavePayment(selectedClientId, dateKey, amountValue, method, note, forwardToCompany) {
                                    amountText = ""
                                    note = ""
                                }
                            }
                        },
                        enabled = !isSaving,
                        modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_client_payment_btn"),
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (isSaving) "সংরক্ষণ হচ্ছে..."
                            else if (forwardToCompany) "জমা ও কোম্পানিতে যুক্ত করুন"
                            else "টাকা জমা সংরক্ষণ করুন",
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "সাম্প্রতিক আদায়ের তালিকা",
                subtitle = "মোট ${BanglaFormat.formatInteger(state.raw.clientPayments.count { !it.isCancelled })}টি সক্রিয় পেমেন্ট",
            )
        }

        if (state.raw.clientPayments.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Payments,
                    title = "এখনো কোনো পেমেন্ট জমা নেই",
                    subtitle = "ক্লায়েন্টের টাকা জমা দিলে এখানে তারিখ ও মাধ্যমসহ সংরক্ষিত থাকবে।",
                )
            }
        } else {
            items(state.raw.clientPayments.take(60), key = { it.id }) { pay ->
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
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(clientNameMap[pay.clientId] ?: "অজানা ক্লায়েন্ট", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                if (pay.autoForwardedToCompany && !pay.isCancelled) {
                                    Surface(
                                        color = ledgerColors.hatchingSectorContainer,
                                        shape = RoundedCornerShape(8.dp),
                                    ) {
                                        Text(
                                            "কোম্পানিতে যুক্ত",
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
                                "${BanglaFormat.formatDateKey(pay.dateKey)} • ${PaymentMethod.labelBn(pay.method)} • ${pay.txCode}",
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
                                modifier = Modifier.testTag("payment_slip_btn_${pay.id}"),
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
                                    modifier = Modifier.testTag("edit_payment_${pay.id}"),
                                ) {
                                    Icon(
                                        Icons.Rounded.Edit,
                                        contentDescription = "পেমেন্ট এডিট করুন",
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                IconButton(onClick = { paymentToCancel = pay }) {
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

    paymentToCancel?.let { pay ->
        ConfirmActionDialog(
            title = "পেমেন্ট বাতিল করবেন?",
            message = "${pay.txCode} (${BanglaFormat.formatTaka(pay.amount)}) বাতিল করলে ক্লায়েন্টের বকেয়া পুনরায় বেড়ে যাবে।",
            confirmLabel = "হ্যাঁ, বাতিল করুন",
            isDestructive = true,
            onConfirm = { onCancelPayment(pay) },
            onDismiss = { paymentToCancel = null },
        )
    }
}

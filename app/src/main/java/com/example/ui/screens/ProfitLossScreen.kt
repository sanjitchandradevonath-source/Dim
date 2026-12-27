package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.example.data.local.ExpenseCategory
import com.example.data.local.ExpenseEntity
import com.example.data.model.ComputedLedgerState
import com.example.ui.components.CancelledBadge
import com.example.ui.components.DateSelectorField
import com.example.ui.components.LedgerSummaryRow
import com.example.ui.components.SectionHeader
import com.example.ui.components.SectorBadge
import com.example.ui.theme.LocalLedgerColors
import com.example.util.BanglaFormat

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfitLossScreen(
    state: ComputedLedgerState,
    isSaving: Boolean,
    onAddExpense: (dateKey: String, category: String, title: String, amount: Double, note: String, onDone: () -> Unit) -> Unit,
    onUpdateExpense: (existing: ExpenseEntity, newDateKey: String, newCategory: String, newTitle: String, newAmount: Double, newNote: String, onDone: () -> Unit) -> Unit,
    onCancelExpense: (ExpenseEntity) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ledgerColors = LocalLedgerColors.current
    val totalRevenue = state.categoryStates.sumOf { it.totalSalesRevenue }
    val totalCostOfSold = state.categoryStates.sumOf { it.totalCostOfSold }
    val totalUnsoldValue = state.categoryStates.sumOf { it.unsoldStockValue }
    val d = state.dashboard

    var dateKey by remember { mutableStateOf(BanglaFormat.todayKey()) }
    var expCat by remember { mutableStateOf(ExpenseCategory.TRANSPORT) }
    var expTitle by remember { mutableStateOf("") }
    var expAmountText by remember { mutableStateOf("") }
    var expNote by remember { mutableStateOf("") }
    var editingExpense by remember { mutableStateOf<ExpenseEntity?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Master P&L Summary Card (Strict WAC Accounting)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "লাভ-ক্ষতির হিসাব (Weighted Average Cost)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        "সূত্র: মোট লাভ = বিক্রয়মূল্য − বিক্রি হওয়া ডিমের গড় ক্রয়মূল্য (অবিক্রীত স্টক লাভ/খরচে ধরা হয় না)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    LedgerSummaryRow("মোট বিক্রয়মূল্য", BanglaFormat.formatTaka(totalRevenue))
                    LedgerSummaryRow("বিক্রীত ডিমের ক্রয়মূল্য (WAC)", "− ${BanglaFormat.formatTaka(totalCostOfSold)}", ledgerColors.due)
                    LedgerSummaryRow(
                        "মোট লাভ (Gross Profit)",
                        BanglaFormat.formatTaka(d.allTimeGrossProfit),
                        valueColor = if (d.allTimeGrossProfit >= 0) ledgerColors.profit else ledgerColors.due,
                        bold = true,
                    )
                    LedgerSummaryRow("ডিম নষ্ট / ভাঙার ক্ষতি", "− ${BanglaFormat.formatTaka(d.allTimeDamageLoss)}", ledgerColors.due)
                    LedgerSummaryRow("অন্যান্য খরচ (পরিবহন, শ্রমিক ইত্যাদি)", "− ${BanglaFormat.formatTaka(d.allTimeExpenses)}", ledgerColors.due)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    LedgerSummaryRow(
                        "নিট লাভ (Net Profit)",
                        BanglaFormat.formatTaka(d.allTimeNetProfit),
                        valueColor = if (d.allTimeNetProfit >= 0) ledgerColors.profit else ledgerColors.due,
                        bold = true,
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    LedgerSummaryRow(
                        "অবিক্রীত স্টকের ক্রয়মূল্য (আলাদা সম্পদ)",
                        BanglaFormat.formatTaka(totalUnsoldValue),
                        valueColor = ledgerColors.hatchingSector,
                    )
                }
            }
        }

        // Category-wise P&L Table
        item { SectionHeader(title = "ক্যাটাগরি অনুযায়ী লাভ ও স্টক") }
        items(state.categoryStates, key = { it.category.id }) { cs ->
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(cs.category.nameBn, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            SectorBadge(cs.category.sector)
                        }
                        Text(
                            "লাভ: ${BanglaFormat.formatTaka(cs.totalGrossProfit)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (cs.totalGrossProfit >= 0) ledgerColors.profit else ledgerColors.due,
                        )
                    }
                    LedgerSummaryRow("গড় ক্রয়মূল্য / বর্তমান বিক্রয়মূল্য", "${BanglaFormat.formatUnitPrice(cs.weightedAvgBuyPrice)} / ${BanglaFormat.formatUnitPrice(cs.category.defaultSellPrice)}")
                    LedgerSummaryRow("বিক্রি হওয়া পরিমাণ / অবশিষ্ট স্টক", "${BanglaFormat.formatInteger(cs.totalSoldQty)} পিস / ${BanglaFormat.formatInteger(cs.currentStockQty)} পিস")
                }
            }
        }

        // Add Other Expense Form
        item {
            Spacer(Modifier.height(4.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = "অন্যান্য খরচ যোগ করুন", subtitle = "পরিবহন, শ্রমিক, ভাড়া ইত্যাদি")
                    DateSelectorField("খরচের তারিখ", dateKey, onDateSelected = { dateKey = it })
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        ExpenseCategory.all.forEach { cat ->
                            FilterChip(
                                selected = expCat == cat,
                                onClick = { expCat = cat },
                                label = { Text(ExpenseCategory.labelBn(cat)) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = expTitle,
                        onValueChange = { expTitle = it },
                        label = { Text("খরচের বিবরণ (যেমন: ভ্যান ভাড়া)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("expense_title_input"),
                    )
                    OutlinedTextField(
                        value = expAmountText,
                        onValueChange = { expAmountText = it },
                        label = { Text("টাকার পরিমাণ (৳)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth().testTag("expense_amount_input"),
                    )
                    OutlinedTextField(
                        value = expNote,
                        onValueChange = { expNote = it },
                        label = { Text("মন্তব্য (ঐচ্ছিক)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            val amt = BanglaFormat.parseNumber(expAmountText)
                            when {
                                expTitle.isBlank() -> onError("খরচের বিবরণ লিখুন।")
                                amt <= 0.0 -> onError("সঠিক টাকার পরিমাণ লিখুন।")
                                else -> onAddExpense(dateKey, expCat, expTitle, amt, expNote) {
                                    expTitle = ""
                                    expAmountText = ""
                                    expNote = ""
                                }
                            }
                        },
                        enabled = !isSaving,
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_expense_btn"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("খরচ সংরক্ষণ করুন", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Expense history
        if (state.raw.expenses.isNotEmpty()) {
            item { SectionHeader(title = "খরচের তালিকা") }
            items(state.raw.expenses.take(40), key = { it.id }) { exp ->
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
                                Text(exp.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                if (exp.isCancelled) CancelledBadge()
                            }
                            Text(
                                "${BanglaFormat.formatDateKey(exp.dateKey)} • ${ExpenseCategory.labelBn(exp.category)} • ${exp.txCode}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                BanglaFormat.formatTaka(exp.amount),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = ledgerColors.due,
                            )
                            if (!exp.isCancelled) {
                                IconButton(
                                    onClick = { editingExpense = exp },
                                    modifier = Modifier.testTag("edit_expense_${exp.id}"),
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "খরচ এডিট করুন", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(onClick = { onCancelExpense(exp) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "খরচ বাতিল", tint = ledgerColors.due)
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    editingExpense?.let { exp ->
        EditExpenseDialog(
            expense = exp,
            isSaving = isSaving,
            onDismiss = { editingExpense = null },
            onSave = { newDate, newCat, newTitle, newAmount, newNote ->
                onUpdateExpense(exp, newDate, newCat, newTitle, newAmount, newNote) {
                    editingExpense = null
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditExpenseDialog(
    expense: ExpenseEntity,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (dateKey: String, category: String, title: String, amount: Double, note: String) -> Unit,
) {
    var dateKey by remember { mutableStateOf(expense.dateKey) }
    var category by remember { mutableStateOf(expense.category) }
    var title by remember { mutableStateOf(expense.title) }
    var amountText by remember { mutableStateOf(BanglaFormat.formatDecimalPlain(expense.amount)) }
    var note by remember { mutableStateOf(expense.note) }
    val amt = BanglaFormat.parseNumber(amountText)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("খরচের হিসাব এডিট (${expense.txCode})", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DateSelectorField("খরচের তারিখ", dateKey, onDateSelected = { dateKey = it })
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ExpenseCategory.all.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(ExpenseCategory.labelBn(cat)) },
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("খরচের বিবরণ") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("টাকার পরিমাণ (৳)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth().testTag("edit_expense_amount_input"),
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("মন্তব্য (ঐচ্ছিক)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(dateKey, category, title, amt, note) },
                enabled = !isSaving && title.isNotBlank() && amt > 0.0,
                modifier = Modifier.testTag("save_edit_expense_btn"),
            ) { Text("আপডেট করুন") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বাতিল") }
        },
    )
}

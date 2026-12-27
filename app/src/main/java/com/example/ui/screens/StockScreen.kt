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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.EggCategoryEntity
import com.example.data.local.EggSector
import com.example.data.local.StockAdjustmentEntity
import com.example.data.model.ComputedLedgerState
import com.example.ui.components.CancelledBadge
import com.example.ui.components.DateSelectorField
import com.example.ui.components.LedgerSummaryRow
import com.example.ui.components.SectionHeader
import com.example.ui.components.SectorBadge
import com.example.ui.theme.LocalLedgerColors
import com.example.util.BanglaFormat

@Composable
fun StockScreen(
    state: ComputedLedgerState,
    onSaveAdjustment: (category: EggCategoryEntity, dateKey: String, deltaQty: Int, reason: String, onDone: () -> Unit) -> Unit,
    onUpdateAdjustment: (existing: StockAdjustmentEntity, newDateKey: String, newDeltaQty: Int, newReason: String, onDone: () -> Unit) -> Unit,
    onCancelAdjustment: (StockAdjustmentEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ledgerColors = LocalLedgerColors.current
    var adjustingCategory by remember { mutableStateOf<EggCategoryEntity?>(null) }
    var editingAdjustment by remember { mutableStateOf<StockAdjustmentEntity?>(null) }
    val totalUnsoldValue = state.categoryStates.sumOf { it.unsoldStockValue }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("মোট ডিমের মজুত (স্টক)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "${BanglaFormat.formatInteger(state.dashboard.totalStockEggs)} পিস",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        "অবিক্রীত স্টকের ক্রয়মূল্য (WAC): ${BanglaFormat.formatTaka(totalUnsoldValue)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        "সূত্র: বর্তমান স্টক = মোট কেনা ডিম − মোট বিক্রি ± স্টক সমন্বয়",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Sector A: Regular Eggs
        item { SectionHeader(title = "সাধারণ ডিম স্টক") }
        items(state.categoryStates.filter { it.category.sector == EggSector.REGULAR }, key = { it.category.id }) { cs ->
            StockCategoryCard(cs, onAdjust = { adjustingCategory = cs.category })
        }

        // Sector B: Hatching Eggs
        item {
            Spacer(Modifier.height(4.dp))
            SectionHeader(title = "হ্যাচিং ডিম স্টক")
        }
        items(state.categoryStates.filter { it.category.sector == EggSector.HATCHING }, key = { it.category.id }) { cs ->
            StockCategoryCard(cs, onAdjust = { adjustingCategory = cs.category })
        }

        // Adjustments History
        if (state.raw.stockAdjustments.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                SectionHeader(title = "স্টক সমন্বয় ইতিহাস (নষ্ট/ভাঙা/সংশোধন)")
            }
            items(state.raw.stockAdjustments.take(30), key = { it.id }) { adj ->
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
                                Text(adj.categoryNameSnapshot, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                if (adj.isCancelled) CancelledBadge()
                            }
                            Text(
                                "${BanglaFormat.formatDateKey(adj.dateKey)} • ${adj.reason}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val sign = if (adj.quantityChange > 0) "+" else ""
                            Text(
                                "$sign${BanglaFormat.formatInteger(adj.quantityChange)} পিস",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (adj.quantityChange < 0) ledgerColors.due else ledgerColors.profit,
                            )
                            if (!adj.isCancelled) {
                                IconButton(
                                    onClick = { editingAdjustment = adj },
                                    modifier = Modifier.testTag("edit_stock_adj_${adj.id}"),
                                ) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "সমন্বয় এডিট করুন", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(onClick = { onCancelAdjustment(adj) }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "সমন্বয় বাতিল", tint = ledgerColors.due)
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    adjustingCategory?.let { cat ->
        StockAdjustmentDialog(
            category = cat,
            onDismiss = { adjustingCategory = null },
            onSave = { dateKey, delta, reason ->
                onSaveAdjustment(cat, dateKey, delta, reason) { adjustingCategory = null }
            },
        )
    }

    editingAdjustment?.let { adj ->
        EditStockAdjustmentDialog(
            adjustment = adj,
            onDismiss = { editingAdjustment = null },
            onSave = { dateKey, delta, reason ->
                onUpdateAdjustment(adj, dateKey, delta, reason) { editingAdjustment = null }
            },
        )
    }
}

@Composable
private fun StockCategoryCard(
    cs: com.example.data.model.CategoryStockState,
    onAdjust: () -> Unit,
) {
    val ledgerColors = LocalLedgerColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(
            1.dp,
            if (cs.currentStockQty <= 0) ledgerColors.due.copy(alpha = 0.5f)
            else if (cs.isLowStock) ledgerColors.warning.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(cs.category.nameBn, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    SectorBadge(cs.category.sector)
                }
                Surface(
                    color = if (cs.currentStockQty <= 0) ledgerColors.dueContainer
                    else if (cs.isLowStock) ledgerColors.warningContainer
                    else MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(
                        "${BanglaFormat.formatInteger(cs.currentStockQty)} পিস",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (cs.currentStockQty <= 0) ledgerColors.due
                        else if (cs.isLowStock) ledgerColors.warning
                        else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            LedgerSummaryRow(
                "কেনা / বিক্রি / সমন্বয়",
                "${BanglaFormat.formatInteger(cs.totalPurchasedQty)} / ${BanglaFormat.formatInteger(cs.totalSoldQty)} / ${BanglaFormat.formatInteger(cs.totalAdjustedQty)}",
            )
            LedgerSummaryRow("গড় ক্রয়মূল্য (WAC)", BanglaFormat.formatUnitPrice(cs.weightedAvgBuyPrice))
            LedgerSummaryRow("বর্তমান বিক্রয়মূল্য", BanglaFormat.formatUnitPrice(cs.category.defaultSellPrice))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    onClick = onAdjust,
                    modifier = Modifier.testTag("adjust_stock_${cs.category.id}"),
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("স্টক সমন্বয় (নষ্ট/ভাঙা)")
                }
            }
        }
    }
}

@Composable
private fun StockAdjustmentDialog(
    category: EggCategoryEntity,
    onDismiss: () -> Unit,
    onSave: (dateKey: String, deltaQty: Int, reason: String) -> Unit,
) {
    var dateKey by remember { mutableStateOf(BanglaFormat.todayKey()) }
    var isReduce by remember { mutableStateOf(true) }
    var qtyText by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("ডিম নষ্ট / ভাঙা / ক্রাক") }

    val qty = BanglaFormat.parseInt(qtyText)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${category.nameBn} — স্টক সমন্বয়", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DateSelectorField("তারিখ", dateKey, onDateSelected = { dateKey = it })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isReduce,
                        onClick = { isReduce = true },
                        label = { Text("স্টক কমান (−)") },
                    )
                    FilterChip(
                        selected = !isReduce,
                        onClick = { isReduce = false },
                        label = { Text("স্টক বাড়ান (+)") },
                    )
                }
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it.filter { ch -> ch.isDigit() || ch in '০'..'৯' } },
                    label = { Text("ডিমের পরিমাণ (পিস)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("কারণ (আবশ্যক)") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val delta = if (isReduce) -qty else qty
                    onSave(dateKey, delta, reason)
                },
                enabled = qty > 0 && reason.isNotBlank(),
            ) { Text("সংরক্ষণ") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বাতিল") }
        },
    )
}

@Composable
private fun EditStockAdjustmentDialog(
    adjustment: StockAdjustmentEntity,
    onDismiss: () -> Unit,
    onSave: (dateKey: String, deltaQty: Int, reason: String) -> Unit,
) {
    var dateKey by remember { mutableStateOf(adjustment.dateKey) }
    var isReduce by remember { mutableStateOf(adjustment.quantityChange < 0) }
    var qtyText by remember { mutableStateOf(kotlin.math.abs(adjustment.quantityChange).toString()) }
    var reason by remember { mutableStateOf(adjustment.reason) }
    val qty = BanglaFormat.parseInt(qtyText)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${adjustment.categoryNameSnapshot} — সমন্বয় এডিট", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                DateSelectorField("তারিখ", dateKey, onDateSelected = { dateKey = it })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isReduce,
                        onClick = { isReduce = true },
                        label = { Text("স্টক কমান (−)") },
                    )
                    FilterChip(
                        selected = !isReduce,
                        onClick = { isReduce = false },
                        label = { Text("স্টক বাড়ান (+)") },
                    )
                }
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it.filter { ch -> ch.isDigit() || ch in '০'..'৯' } },
                    label = { Text("ডিমের পরিমাণ (পিস)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("edit_stock_adj_qty_input"),
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("কারণ (আবশ্যক)") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val delta = if (isReduce) -qty else qty
                    onSave(dateKey, delta, reason)
                },
                enabled = qty > 0 && reason.isNotBlank(),
                modifier = Modifier.testTag("save_edit_stock_adj_btn"),
            ) { Text("আপডেট করুন") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("বাতিল") }
        },
    )
}

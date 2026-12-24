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
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.example.data.model.ComputedLedgerState
import com.example.ui.components.SectionHeader
import com.example.ui.components.SectorBadge
import com.example.ui.theme.LocalLedgerColors
import com.example.util.BanglaFormat

@Composable
fun PriceSettingsScreen(
    state: ComputedLedgerState,
    onUpdatePrice: (category: EggCategoryEntity, newBuyPrice: Double, newSellPrice: Double, newLowThreshold: Int) -> Unit,
    onError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val regularCats = state.categoryStates.filter { it.category.sector == EggSector.REGULAR }
    val hatchingCats = state.categoryStates.filter { it.category.sector == EggSector.HATCHING }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "এখান থেকে প্রতিটি ডিমের ক্রয়মূল্য ও বিক্রয়মূল্য দুটোই পরিবর্তন করতে পারবেন। দাম বদলালে শুধুমাত্র নতুন ক্রয় ও বিক্রিতে কার্যকর হবে—পুরোনো হিসাব অপরিবর্তিত থাকবে।",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }
        }

        item { SectionHeader(title = "সাধারণ ডিমের ক্রয় ও বিক্রয়মূল্য") }
        items(regularCats, key = { it.category.id }) { catState ->
            PriceEditorCard(
                category = catState.category,
                avgBuyPrice = catState.weightedAvgBuyPrice,
                onSave = onUpdatePrice,
                onError = onError,
            )
        }

        item {
            Spacer(Modifier.height(4.dp))
            SectionHeader(title = "হ্যাচিং ডিমের ক্রয় ও বিক্রয়মূল্য")
        }
        items(hatchingCats, key = { it.category.id }) { catState ->
            PriceEditorCard(
                category = catState.category,
                avgBuyPrice = catState.weightedAvgBuyPrice,
                onSave = onUpdatePrice,
                onError = onError,
            )
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun PriceEditorCard(
    category: EggCategoryEntity,
    avgBuyPrice: Double,
    onSave: (EggCategoryEntity, Double, Double, Int) -> Unit,
    onError: (String) -> Unit,
) {
    val ledgerColors = LocalLedgerColors.current
    var buyPriceText by remember(category.id, category.defaultBuyPrice) {
        mutableStateOf(
            if (category.defaultBuyPrice > 0.0) BanglaFormat.formatDecimalPlain(category.defaultBuyPrice)
            else if (avgBuyPrice > 0.0) BanglaFormat.formatDecimalPlain(avgBuyPrice)
            else ""
        )
    }
    var sellPriceText by remember(category.id, category.defaultSellPrice) {
        mutableStateOf(BanglaFormat.formatDecimalPlain(category.defaultSellPrice))
    }
    var thresholdText by remember(category.id, category.lowStockThreshold) {
        mutableStateOf(category.lowStockThreshold.toString())
    }

    val draftBuy = BanglaFormat.parseNumber(buyPriceText)
    val draftSell = BanglaFormat.parseNumber(sellPriceText)
    val draftMargin = draftSell - draftBuy

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(category.nameBn, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    SectorBadge(category.sector)
                }
                if (draftBuy > 0.0 && draftSell > 0.0) {
                    Surface(
                        color = if (draftMargin >= 0) ledgerColors.profitContainer else ledgerColors.dueContainer,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(
                            text = "লাভ: ${BanglaFormat.formatUnitPrice(draftMargin)}/পিস",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (draftMargin >= 0) ledgerColors.profit else ledgerColors.due,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            if (avgBuyPrice > 0.0) {
                Text(
                    text = "বর্তমান গড় ক্রয়মূল্য (WAC): ${BanglaFormat.formatUnitPrice(avgBuyPrice)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = buyPriceText,
                    onValueChange = { buyPriceText = it },
                    label = { Text("ক্রয়মূল্য (৳/পিস)") },
                    singleLine = true,
                    placeholder = { Text("০") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f).testTag("buy_price_input_${category.id}"),
                )
                OutlinedTextField(
                    value = sellPriceText,
                    onValueChange = { sellPriceText = it },
                    label = { Text("বিক্রয়মূল্য (৳/পিস)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f).testTag("price_input_${category.id}"),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = thresholdText,
                    onValueChange = { thresholdText = it.filter { ch -> ch.isDigit() || ch in '০'..'৯' } },
                    label = { Text("কম স্টক সতর্কতা সীমা (পিস)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        val b = BanglaFormat.parseNumber(buyPriceText)
                        val s = BanglaFormat.parseNumber(sellPriceText)
                        val t = BanglaFormat.parseInt(thresholdText).coerceAtLeast(0)
                        when {
                            b < 0.0 -> onError("ক্রয়মূল্য ঋণাত্মক হতে পারবে না।")
                            s <= 0.0 -> onError("সঠিক বিক্রয়মূল্য লিখুন।")
                            else -> onSave(category, b, s, t)
                        }
                    },
                    modifier = Modifier.height(52.dp).testTag("save_price_${category.id}"),
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = "সংরক্ষণ", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("সেভ")
                }
            }
        }
    }
}

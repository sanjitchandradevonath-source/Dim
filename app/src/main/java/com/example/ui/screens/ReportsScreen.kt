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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import com.example.data.engine.BusinessCalculator
import com.example.data.model.ComputedLedgerState
import com.example.data.model.DateRangePreset
import com.example.export.ReportExporter
import com.example.ui.components.DateSelectorField
import com.example.ui.components.LedgerSummaryRow
import com.example.ui.components.SectionHeader
import com.example.ui.components.SectorBadge
import com.example.ui.theme.LocalLedgerColors
import com.example.util.BanglaFormat

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    state: ComputedLedgerState,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val ledgerColors = LocalLedgerColors.current

    var preset by remember { mutableStateOf(DateRangePreset.TODAY) }
    var customStart by remember { mutableStateOf(BanglaFormat.todayKey()) }
    var customEnd by remember { mutableStateOf(BanglaFormat.todayKey()) }
    var selectedClientFilterId by remember { mutableStateOf<String?>(null) }
    var clientExpanded by remember { mutableStateOf(false) }
    var pendingSaveFile by remember { mutableStateOf<java.io.File?>(null) }

    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val src = pendingSaveFile
        pendingSaveFile = null
        if (uri != null && src != null) {
            try {
                ReportExporter.copyFileToUri(context, src, uri)
                onMessage("PDF রিপোর্ট সফলভাবে সেভ হয়েছে!")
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
                onMessage("Excel (CSV) রিপোর্ট সেভ হয়েছে!")
            } catch (e: Exception) {
                onMessage("CSV সেভ ব্যর্থ: ${e.message}")
            }
        }
    }

    val todayKey = BanglaFormat.todayKey()
    val (startKey, endKey, titleBn) = remember(preset, customStart, customEnd, todayKey) {
        when (preset) {
            DateRangePreset.TODAY -> Triple(todayKey, todayKey, "আজকের রিপোর্ট")
            DateRangePreset.YESTERDAY -> {
                val y = BanglaFormat.yesterdayKey()
                Triple(y, y, "গতকালের রিপোর্ট")
            }
            DateRangePreset.THIS_MONTH -> {
                val prefix = todayKey.take(7)
                Triple("$prefix-01", "$prefix-31", "মাসিক রিপোর্ট (${BanglaFormat.formatMonthYear(prefix)})")
            }
            DateRangePreset.THIS_YEAR -> {
                val yr = todayKey.take(4)
                Triple("$yr-01-01", "$yr-12-31", "বার্ষিক রিপোর্ট (${BanglaFormat.toBanglaDigits(yr)})")
            }
            DateRangePreset.ALL_TIME -> Triple("2000-01-01", "2099-12-31", "সর্বমোট রিপোর্ট")
            DateRangePreset.CUSTOM -> {
                val s = minOf(customStart, customEnd)
                val e = maxOf(customStart, customEnd)
                Triple(s, e, "তারিখভিত্তিক রিপোর্ট")
            }
        }
    }

    val report = remember(state, startKey, endKey, titleBn, selectedClientFilterId) {
        BusinessCalculator.buildReport(state, titleBn, startKey, endKey, selectedClientFilterId)
    }

    val selectedClientName = selectedClientFilterId?.let { id ->
        state.raw.clients.find { it.id == id }?.name
    } ?: "সব ক্লায়েন্ট (সম্পূর্ণ ব্যবসা)"

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Filter Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = "রিপোর্ট ফিল্টার")
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        DateRangePreset.entries.forEach { p ->
                            FilterChip(
                                selected = preset == p,
                                onClick = { preset = p },
                                label = { Text(p.labelBn) },
                            )
                        }
                    }

                    if (preset == DateRangePreset.CUSTOM) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DateSelectorField("শুরু তারিখ", customStart, onDateSelected = { customStart = it }, modifier = Modifier.weight(1f))
                            DateSelectorField("শেষ তারিখ", customEnd, onDateSelected = { customEnd = it }, modifier = Modifier.weight(1f))
                        }
                    }

                    ExposedDropdownMenuBox(
                        expanded = clientExpanded,
                        onExpandedChange = { clientExpanded = it },
                    ) {
                        OutlinedTextField(
                            value = selectedClientName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("ক্লায়েন্ট অনুযায়ী ফিল্টার") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(clientExpanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable),
                        )
                        ExposedDropdownMenu(
                            expanded = clientExpanded,
                            onDismissRequest = { clientExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("সব ক্লায়েন্ট (সম্পূর্ণ ব্যবসা)", fontWeight = FontWeight.Bold) },
                                onClick = {
                                    selectedClientFilterId = null
                                    clientExpanded = false
                                },
                            )
                            state.raw.clients.forEach { c ->
                                DropdownMenuItem(
                                    text = { Text(c.name) },
                                    onClick = {
                                        selectedClientFilterId = c.id
                                        clientExpanded = false
                                    },
                                )
                            }
                        }
                    }

                    // PDF & Excel Download + Share Buttons
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                try {
                                    val pdfFile = ReportExporter.generatePdfFile(context, state.raw.businessName, report)
                                    val savedPath = ReportExporter.saveToDownloadsIfSupported(
                                        context, pdfFile, pdfFile.name, "application/pdf"
                                    )
                                    if (savedPath != null) {
                                        onMessage("PDF ডাউনলোড সম্পন্ন: $savedPath")
                                    } else {
                                        pendingSaveFile = pdfFile
                                        savePdfLauncher.launch(pdfFile.name)
                                    }
                                } catch (e: Exception) {
                                    onMessage("PDF তৈরি ব্যর্থ: ${e.message}")
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("export_pdf_btn"),
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("PDF ডাউনলোড", maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = {
                                try {
                                    val csvFile = ReportExporter.writeCsvCacheFile(context, report, state.raw.businessName)
                                    val savedPath = ReportExporter.saveToDownloadsIfSupported(
                                        context, csvFile, csvFile.name, "text/csv"
                                    )
                                    if (savedPath != null) {
                                        onMessage("Excel ডাউনলোড সম্পন্ন: $savedPath")
                                    } else {
                                        pendingSaveFile = csvFile
                                        saveCsvLauncher.launch(csvFile.name)
                                    }
                                } catch (e: Exception) {
                                    onMessage("Excel এক্সপোর্ট ব্যর্থ: ${e.message}")
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("export_excel_btn"),
                        ) {
                            Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Excel (CSV)", maxLines = 1)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            try {
                                val pdfFile = ReportExporter.generatePdfFile(context, state.raw.businessName, report)
                                ReportExporter.shareFile(context, pdfFile, "application/pdf", "PDF রিপোর্ট শেয়ার করুন")
                            } catch (e: Exception) {
                                onMessage("PDF শেয়ার ব্যর্থ: ${e.message}")
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("share_pdf_report_btn"),
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("PDF রিপোর্ট শেয়ার করুন")
                    }
                }
            }
        }

        // Report Summary Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(report.titleBn, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text(
                        "${BanglaFormat.formatDateKey(report.startDateKey)} থেকে ${BanglaFormat.formatDateKey(report.endDateKey)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    LedgerSummaryRow("মোট কেনা ডিম", "${BanglaFormat.formatInteger(report.totalPurchasedEggs)} পিস (${BanglaFormat.formatTaka(report.totalPurchasedAmount)})")
                    LedgerSummaryRow("মোট বিক্রি হওয়া ডিম", "${BanglaFormat.formatInteger(report.totalSoldEggs)} পিস (${BanglaFormat.formatTaka(report.totalSalesAmount)})")
                    LedgerSummaryRow("বর্তমান মোট স্টক", "${BanglaFormat.formatInteger(report.totalRemainingStockEggs)} পিস")
                    LedgerSummaryRow("মোট আদায় (ক্লায়েন্ট)", BanglaFormat.formatTaka(report.totalCollectedFromClients), ledgerColors.profit)
                    LedgerSummaryRow("কোম্পানিকে পরিশোধ", BanglaFormat.formatTaka(report.totalPaidToCompany))
                    LedgerSummaryRow("মোট ক্লায়েন্ট বকেয়া", BanglaFormat.formatTaka(report.totalClientDueAllTime), ledgerColors.due)
                    LedgerSummaryRow("মোট কোম্পানি বকেয়া", BanglaFormat.formatTaka(report.totalCompanyDueAllTime), ledgerColors.warning)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    LedgerSummaryRow("বিক্রীত ডিমের ক্রয়মূল্য (WAC)", BanglaFormat.formatTaka(report.totalCostOfSold))
                    LedgerSummaryRow("মোট লাভ (Gross Profit)", BanglaFormat.formatTaka(report.totalGrossProfit), ledgerColors.profit, bold = true)
                    LedgerSummaryRow("ডিম নষ্টের ক্ষতি", "− ${BanglaFormat.formatTaka(report.totalDamageLoss)}", ledgerColors.due)
                    LedgerSummaryRow("অন্যান্য খরচ", "− ${BanglaFormat.formatTaka(report.totalExpenses)}", ledgerColors.due)
                    HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    LedgerSummaryRow(
                        "নিট লাভ (Net Profit)",
                        BanglaFormat.formatTaka(report.netProfit),
                        valueColor = if (report.netProfit >= 0) ledgerColors.profit else ledgerColors.due,
                        bold = true,
                    )
                }
            }
        }

        // Category breakdown
        item { SectionHeader(title = "ক্যাটাগরি অনুযায়ী বিক্রির রিপোর্ট") }
        items(report.categoryRows, key = { it.categoryId }) { row ->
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
                            Text(row.categoryName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            SectorBadge(row.sector)
                        }
                        Text(
                            "লাভ: ${BanglaFormat.formatTaka(row.grossProfit)}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (row.grossProfit >= 0) ledgerColors.profit else ledgerColors.due,
                        )
                    }
                    Text(
                        "কেনা ${BanglaFormat.formatInteger(row.purchasedQty)} • বিক্রি ${BanglaFormat.formatInteger(row.soldQty)} • বর্তমান স্টক ${BanglaFormat.formatInteger(row.remainingStockQty)} • বিক্রি মূল্য ${BanglaFormat.formatTaka(row.salesRevenue)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

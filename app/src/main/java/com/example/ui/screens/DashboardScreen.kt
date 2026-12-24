package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AddShoppingCart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Egg
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.EggSector
import com.example.data.model.ComputedLedgerState
import com.example.ui.AppScreen
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SectorBadge
import com.example.ui.theme.LocalLedgerColors
import com.example.util.BanglaFormat

@Composable
fun DashboardScreen(
    state: ComputedLedgerState,
    onNavigate: (AppScreen) -> Unit,
    onOpenClient: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val d = state.dashboard
    val ledgerColors = LocalLedgerColors.current
    val todayKey = BanglaFormat.todayKey()
    val monthLabel = BanglaFormat.formatMonthYear(todayKey.take(7))
    val regularStock = state.categoryStates.filter { it.category.sector == EggSector.REGULAR }.sumOf { it.currentStockQty }
    val hatchingStock = state.categoryStates.filter { it.category.sector == EggSector.HATCHING }.sumOf { it.currentStockQty }
    val topDueClients = state.clientSummaries.filter { it.totalDue > 0.5 && !it.client.isArchived }.sortedByDescending { it.totalDue }.take(4)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Hero Summary Card with subtle egg-curve canvas art
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.extraLarge)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF0A6648), Color(0xFF074C36), Color(0xFF0C5D68))
                        )
                    )
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.06f),
                        radius = size.height * 0.85f,
                        center = Offset(size.width * 0.92f, size.height * 0.15f),
                    )
                    drawCircle(
                        color = Color(0xFFFEECC9).copy(alpha = 0.08f),
                        radius = size.height * 0.55f,
                        center = Offset(size.width * 0.12f, size.height * 0.95f),
                    )
                }
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = state.raw.businessName,
                                style = MaterialTheme.typography.labelLarge,
                                color = Color(0xFFD0F0E2),
                            )
                            Text(
                                text = "আজ: ${BanglaFormat.formatDateKey(todayKey)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.8f),
                            )
                        }
                        Surface(
                            color = Color.White.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Egg,
                                    contentDescription = "মোট স্টক",
                                    tint = Color(0xFFFEECC9),
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "${BanglaFormat.formatInteger(d.totalStockEggs)} পিস",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(18.dp))
                    Text(
                        text = "আজকের মোট বিক্রি",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                    Text(
                        text = BanglaFormat.formatTaka(d.todaySales),
                        style = MaterialTheme.typography.displaySmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("dash_today_sales"),
                    )

                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black.copy(alpha = 0.18f))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "আজকের মোট লাভ",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFD0F0E2),
                            )
                            Text(
                                text = BanglaFormat.formatTaka(d.todayProfit),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (d.todayProfit >= 0) Color(0xFFA7F5CB) else Color(0xFFFFB4AC),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(34.dp)
                                .background(Color.White.copy(alpha = 0.2f))
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 14.dp),
                        ) {
                            Text(
                                text = "সর্বমোট লাভ (নিট)",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFFEECC9),
                            )
                            Text(
                                text = BanglaFormat.formatTaka(d.allTimeNetProfit),
                                style = MaterialTheme.typography.titleMedium,
                                color = if (d.allTimeNetProfit >= 0) Color(0xFFFEECC9) else Color(0xFFFFB4AC),
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }

        // Dedicated Company Payable / Paid / Due Card
        item {
            val cs = state.companySummary
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigate(AppScreen.COMPANY_PAYMENT) }
                    .testTag("dashboard_company_summary_card"),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "কোম্পানির মোট হিসাব",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = cs.companyName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        FilledTonalButton(onClick = { onNavigate(AppScreen.COMPANY_PAYMENT) }) {
                            Text("পরিশোধ করুন")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            modifier = Modifier.weight(1f),
                            color = ledgerColors.regularSectorContainer.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("কোম্পানি পাবে", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    BanglaFormat.formatTaka(cs.totalPurchaseAmount),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ledgerColors.regularSector,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Surface(
                            modifier = Modifier.weight(1f),
                            color = ledgerColors.profitContainer.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("মোট দিলাম", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    BanglaFormat.formatTaka(cs.totalPaidAmount),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ledgerColors.profit,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Surface(
                            modifier = Modifier.weight(1f),
                            color = if (cs.totalDueAmount > 0.5) ledgerColors.dueContainer else ledgerColors.profitContainer,
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("এখনো বাকি", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    BanglaFormat.formatTaka(cs.totalDueAmount),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (cs.totalDueAmount > 0.5) ledgerColors.due else ledgerColors.profit,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                    Text(
                        text = "ক্লায়েন্ট থেকে সরাসরি: ${BanglaFormat.formatTaka(cs.paidFromClientsAmount)} • নিজে পরিশোধ: ${BanglaFormat.formatTaka(cs.paidDirectAmount)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Low stock warning banner if any category is low
        if (d.lowStockCount > 0) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigate(AppScreen.STOCK) },
                    color = ledgerColors.warningContainer,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, ledgerColors.warning.copy(alpha = 0.4f)),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Warning,
                            contentDescription = "কম স্টক সতর্কতা",
                            tint = ledgerColors.warning,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${BanglaFormat.formatInteger(d.lowStockCount)}টি ক্যাটাগরিতে ডিমের স্টক কম",
                                style = MaterialTheme.typography.titleSmall,
                                color = ledgerColors.warning,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "দ্রুত কোম্পানি ক্রয় যোগ করতে স্টক দেখুন",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = null,
                            tint = ledgerColors.warning,
                        )
                    }
                }
            }
        }

        // Quick Actions Grid
        item {
            SectionHeader(title = "দ্রুত কাজ")
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickActionButton(
                    label = "নতুন বিক্রি",
                    icon = Icons.Rounded.PointOfSale,
                    container = MaterialTheme.colorScheme.primaryContainer,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f).testTag("quick_sale_btn"),
                    onClick = { onNavigate(AppScreen.DAILY_SALES) },
                )
                QuickActionButton(
                    label = "টাকা জমা",
                    icon = Icons.Rounded.Payments,
                    container = ledgerColors.profitContainer,
                    tint = ledgerColors.profit,
                    modifier = Modifier.weight(1f).testTag("quick_collect_btn"),
                    onClick = { onNavigate(AppScreen.CLIENT_PAYMENT) },
                )
                QuickActionButton(
                    label = "কোম্পানি ক্রয়",
                    icon = Icons.Rounded.AddShoppingCart,
                    container = ledgerColors.regularSectorContainer,
                    tint = ledgerColors.regularSector,
                    modifier = Modifier.weight(1f).testTag("quick_purchase_btn"),
                    onClick = { onNavigate(AppScreen.COMPANY_PURCHASE) },
                )
                QuickActionButton(
                    label = "রিপোর্ট",
                    icon = Icons.Rounded.ReceiptLong,
                    container = ledgerColors.hatchingSectorContainer,
                    tint = ledgerColors.hatchingSector,
                    modifier = Modifier.weight(1f).testTag("quick_report_btn"),
                    onClick = { onNavigate(AppScreen.REPORTS) },
                )
            }
        }

        // All 10 KPIs cleanly laid out in 2-column cards
        item {
            SectionHeader(title = "আজকের ও মোট হিসাব", subtitle = "রিয়েল-টাইম আপডেট")
            Spacer(Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        label = "আজকের মোট আদায়",
                        value = BanglaFormat.formatTaka(d.todayCollected),
                        icon = Icons.Rounded.AccountBalanceWallet,
                        accentColor = ledgerColors.profit,
                        containerColor = ledgerColors.profitContainer,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(AppScreen.CLIENT_PAYMENT) },
                    )
                    KpiMetricCard(
                        label = "আজকের মোট বাকি",
                        value = BanglaFormat.formatTaka(d.todayDue),
                        icon = Icons.Rounded.ReceiptLong,
                        accentColor = if (d.todayDue > 0) ledgerColors.due else ledgerColors.profit,
                        containerColor = if (d.todayDue > 0) ledgerColors.dueContainer else ledgerColors.profitContainer,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(AppScreen.DAILY_SALES) },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        label = "সব ক্লায়েন্টের বকেয়া",
                        value = BanglaFormat.formatTaka(d.totalClientDue),
                        icon = Icons.Rounded.Groups,
                        accentColor = if (d.totalClientDue > 0) ledgerColors.due else MaterialTheme.colorScheme.primary,
                        containerColor = if (d.totalClientDue > 0) ledgerColors.dueContainer else MaterialTheme.colorScheme.primaryContainer,
                        subLabel = if (d.totalClientAdvance > 0.5) {
                            "${BanglaFormat.formatInteger(state.clientSummaries.count { it.hasDue })} বাকি • অগ্রিম ${BanglaFormat.formatTaka(d.totalClientAdvance)}"
                        } else {
                            "${BanglaFormat.formatInteger(state.clientSummaries.count { it.hasDue })} জন ক্লায়েন্ট"
                        },
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(AppScreen.CLIENTS) },
                    )
                    KpiMetricCard(
                        label = "কোম্পানির মোট বকেয়া",
                        value = BanglaFormat.formatTaka(d.totalCompanyDue),
                        icon = Icons.Rounded.LocalShipping,
                        accentColor = if (d.totalCompanyDue > 0) ledgerColors.warning else MaterialTheme.colorScheme.primary,
                        containerColor = if (d.totalCompanyDue > 0) ledgerColors.warningContainer else MaterialTheme.colorScheme.primaryContainer,
                        subLabel = state.companySummary.companyName,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(AppScreen.COMPANY_PAYMENT) },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        label = "এই মাসের মোট বিক্রি",
                        value = BanglaFormat.formatTaka(d.monthSales),
                        icon = Icons.Rounded.CalendarMonth,
                        accentColor = MaterialTheme.colorScheme.primary,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        subLabel = monthLabel,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(AppScreen.REPORTS) },
                    )
                    KpiMetricCard(
                        label = "এই মাসের মোট লাভ",
                        value = BanglaFormat.formatTaka(d.monthProfit),
                        icon = Icons.AutoMirrored.Rounded.TrendingUp,
                        accentColor = if (d.monthProfit >= 0) ledgerColors.profit else ledgerColors.due,
                        containerColor = if (d.monthProfit >= 0) ledgerColors.profitContainer else ledgerColors.dueContainer,
                        subLabel = monthLabel,
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(AppScreen.PROFIT_LOSS) },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        label = "বর্তমান মোট ডিমের স্টক",
                        value = "${BanglaFormat.formatInteger(d.totalStockEggs)} পিস",
                        icon = Icons.Rounded.Inventory2,
                        accentColor = ledgerColors.hatchingSector,
                        containerColor = ledgerColors.hatchingSectorContainer,
                        subLabel = "সাধারণ ${BanglaFormat.formatInteger(regularStock)} • হ্যাচিং ${BanglaFormat.formatInteger(hatchingStock)}",
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(AppScreen.STOCK) },
                    )
                    KpiMetricCard(
                        label = "মোট লাভ (খরচ বাদে নিট)",
                        value = BanglaFormat.formatTaka(d.allTimeNetProfit),
                        icon = Icons.Rounded.Savings,
                        accentColor = if (d.allTimeNetProfit >= 0) ledgerColors.profit else ledgerColors.due,
                        containerColor = if (d.allTimeNetProfit >= 0) ledgerColors.profitContainer else ledgerColors.dueContainer,
                        subLabel = "গ্রস ${BanglaFormat.formatTaka(d.allTimeGrossProfit)}",
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigate(AppScreen.PROFIT_LOSS) },
                    )
                }
            }
        }

        // Top Due Clients Preview
        if (topDueClients.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "বকেয়া থাকা ক্লায়েন্ট",
                    trailing = {
                        TextButton(onClick = { onNavigate(AppScreen.CLIENTS) }) {
                            Text("সব দেখুন")
                        }
                    },
                )
            }
            items(topDueClients, key = { it.client.id }) { summary ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenClient(summary.client.id) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = summary.client.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = "সাধারণ ${BanglaFormat.formatTaka(summary.regularSalesTotal)} • হ্যাচিং ${BanglaFormat.formatTaka(summary.hatchingSalesTotal)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Surface(
                            color = ledgerColors.dueContainer,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(
                                text = "বাকি ${BanglaFormat.formatTaka(summary.totalDue)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = ledgerColors.due,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }
        }

        // Category Stock Snapshot
        item {
            SectionHeader(
                title = "ডিমের স্টক সংক্ষেপ",
                trailing = {
                    TextButton(onClick = { onNavigate(AppScreen.STOCK) }) {
                        Text("বিস্তারিত")
                    }
                },
            )
            Spacer(Modifier.height(6.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.categoryStates.forEach { catState ->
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
                                    text = catState.category.nameBn,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                SectorBadge(catState.category.sector)
                            }
                            Text(
                                text = "${BanglaFormat.formatInteger(catState.currentStockQty)} পিস",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (catState.currentStockQty <= 0) ledgerColors.due
                                else if (catState.isLowStock) ledgerColors.warning
                                else MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }

        // First-time onboarding tip when ledger is brand new
        if (state.raw.clients.isEmpty() && state.raw.companyPurchases.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "ব্যবসা শুরু করার সহজ ৩টি ধাপ",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text("১. প্রথমে 'কোম্পানি ক্রয়' থেকে ডিমের স্টক ও ক্রয়মূল্য যোগ করুন।", style = MaterialTheme.typography.bodySmall)
                        Text("২. 'ক্লায়েন্ট' থেকে আপনার গ্রাহকদের নাম যোগ করুন।", style = MaterialTheme.typography.bodySmall)
                        Text("৩. প্রতিদিন 'বিক্রির হিসাব' ও 'টাকা জমা' এন্ট্রি করুন—স্টক ও লাভ স্বয়ংক্রিয়ভাবে হিসাব হবে।", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = { onNavigate(AppScreen.COMPANY_PURCHASE) }) {
                                Text("কোম্পানি ক্রয় শুরু")
                            }
                            FilledTonalButton(onClick = { onNavigate(AppScreen.CLIENTS) }) {
                                Text("ক্লায়েন্ট যোগ")
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun QuickActionButton(
    label: String,
    icon: ImageVector,
    container: Color,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        color = container,
        shape = RoundedCornerShape(14.dp),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.65f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

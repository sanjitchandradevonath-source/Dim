package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.unit.dp
import com.example.data.model.ComputedLedgerState
import com.example.ui.AppScreen
import com.example.ui.components.SectionHeader
import com.example.util.BanglaFormat

@Composable
fun SettingsScreen(
    state: ComputedLedgerState,
    onSaveBusinessProfile: (businessName: String, companyName: String, phone: String, address: String) -> Unit,
    onToggleAutoForward: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var businessName by remember(state.raw.businessName) { mutableStateOf(state.raw.businessName) }
    var companyName by remember(state.raw.companyName) { mutableStateOf(state.raw.companyName) }
    var phone by remember(state.raw.businessPhone) { mutableStateOf(state.raw.businessPhone) }
    var address by remember(state.raw.businessAddress) { mutableStateOf(state.raw.businessAddress) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Business Profile Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = "ব্যবসা ও কোম্পানির তথ্য")
                    OutlinedTextField(
                        value = businessName,
                        onValueChange = { businessName = it },
                        label = { Text("আপনার ব্যবসার নাম") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = companyName,
                        onValueChange = { companyName = it },
                        label = { Text("প্রধান সরবরাহকারী কোম্পানির নাম") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("মোবাইল নম্বর (ঐচ্ছিক)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text("ব্যবসার ঠিকানা (ঐচ্ছিক)") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { onSaveBusinessProfile(businessName, companyName, phone, address) },
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_settings_btn"),
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("তথ্য সংরক্ষণ করুন", fontWeight = FontWeight.Bold)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("ক্লায়েন্ট পেমেন্ট সরাসরি কোম্পানিতে যোগ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text("চালু থাকলে ক্লায়েন্ট টাকা দিলেই স্বয়ংক্রিয়ভাবে কোম্পানির পরিশোধে যুক্ত হবে", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = state.raw.autoForwardToCompany,
                            onCheckedChange = onToggleAutoForward,
                        )
                    }
                }
            }
        }

        // Complete Bengali User Guide
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("বাংলায় ব্যবহার নির্দেশিকা", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Text("১. প্রথমে 'কোম্পানি ক্রয়' মেনুতে গিয়ে ডিমের পরিমাণ ও ক্রয়মূল্য লিখুন—স্টক ও Weighted Average Cost স্বয়ংক্রিয়ভাবে তৈরি হবে।", style = MaterialTheme.typography.bodySmall)
                    Text("২. 'দাম নির্ধারণ' পেজে প্রতিটি সাধারণ ও হ্যাচিং ডিমের বিক্রয়মূল্য সেট করুন। দাম বদলালে পুরোনো বিক্রির হিসাব বদলায় না।", style = MaterialTheme.typography.bodySmall)
                    Text("৩. 'ক্লায়েন্ট' পেজে নতুন ক্লায়েন্ট যোগ করুন, নাম পরিবর্তন করুন বা পুরোনো ক্লায়েন্ট আর্কাইভ করুন।", style = MaterialTheme.typography.bodySmall)
                    Text("৪. প্রতিদিন 'বিক্রির হিসাব' থেকে বিক্রি ও 'ক্লায়েন্ট পেমেন্ট' থেকে টাকা জমা এন্ট্রি করুন।", style = MaterialTheme.typography.bodySmall)
                    Text("৫. ডিম ভাঙা বা নষ্ট হলে 'ডিমের স্টক' পেজ থেকে কারণসহ স্টক সমন্বয় করুন।", style = MaterialTheme.typography.bodySmall)
                    Text("৬. পরিবহন, শ্রমিক বা ভাড়ার খরচ 'লাভ-ক্ষতি' পেজে যোগ করুন—নিট লাভ সঠিক থাকবে।", style = MaterialTheme.typography.bodySmall)
                    Text("৭. 'রিপোর্ট' পেজ থেকে যেকোনো তারিখের রিপোর্ট PDF বা Excel (CSV) আকারে শেয়ার/সংরক্ষণ করুন।", style = MaterialTheme.typography.bodySmall)
                    Text("৮. 'ব্যাকআপ ও রিস্টোর' পেজে Google Account সংযুক্ত করে নিরাপদে Google Drive-এ ব্যাকআপ রাখুন।", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        // Audit Log Section
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                SectionHeader(
                    title = "অডিট লগ (গুরুত্বপূর্ণ পরিবর্তনের ইতিহাস)",
                    subtitle = "সর্বশেষ ${BanglaFormat.formatInteger(state.raw.auditLogs.size)}টি কার্যক্রম",
                )
            }
        }

        if (state.raw.auditLogs.isEmpty()) {
            item {
                Text(
                    "এখনো কোনো কার্যক্রম রেকর্ড হয়নি।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(state.raw.auditLogs.take(50), key = { it.id }) { log ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(log.summaryBn, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                        Text(
                            "${BanglaFormat.formatDateTime(log.timestamp)} • ${log.actionType}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
fun MoreHubScreen(
    state: ComputedLedgerState,
    onNavigate: (AppScreen) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            SectionHeader(
                title = "সব মেনু",
                subtitle = "ডিম ব্যবসার ১২টি পূর্ণাঙ্গ সেক্টর",
            )
            Spacer(Modifier.height(4.dp))
        }

        val pairs = AppScreen.drawerMenus.chunked(2)
        items(pairs.size) { index ->
            val rowItems = pairs[index]
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rowItems.forEach { screen ->
                    val badgeText = when (screen) {
                        AppScreen.CLIENTS -> "${BanglaFormat.formatInteger(state.clientSummaries.count { it.totalDue > 0.5 })} বাকি"
                        AppScreen.STOCK -> "${BanglaFormat.formatInteger(state.dashboard.totalStockEggs)} পিস"
                        AppScreen.COMPANY_PAYMENT -> if (state.dashboard.totalCompanyDue > 0.5) "বাকি আছে" else null
                        else -> null
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onNavigate(screen) }
                            .testTag("more_menu_${screen.routeId}"),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = screen.selectedIcon,
                                contentDescription = screen.titleBn,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp),
                            )
                            Text(
                                text = screen.titleBn,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            if (badgeText != null) {
                                Text(
                                    text = badgeText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
                if (rowItems.size == 1) {
                    Box(modifier = Modifier.weight(1f))
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

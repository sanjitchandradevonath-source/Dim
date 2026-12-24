package com.example.ui.screens

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.backup.DriveBackupFile
import com.example.data.local.BackupSnapshotEntity
import com.example.data.model.ComputedLedgerState
import com.example.ui.DriveUiState
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.LedgerSummaryRow
import com.example.ui.components.SectionHeader
import com.example.ui.theme.LocalLedgerColors
import com.example.util.BanglaFormat

@Composable
fun BackupScreen(
    state: ComputedLedgerState,
    driveState: DriveUiState,
    onConnectDrive: (Activity) -> Unit,
    onDisconnectDrive: () -> Unit,
    onBackupNowToDrive: (Activity) -> Unit,
    onRefreshDriveBackups: (Activity) -> Unit,
    onRestoreDriveBackup: (Activity, DriveBackupFile) -> Unit,
    onDeleteDriveBackup: (Activity, DriveBackupFile) -> Unit,
    onToggleAutoBackup: (Boolean) -> Unit,
    onCreateLocalSnapshot: () -> Unit,
    onRestoreLocalSnapshot: (BackupSnapshotEntity) -> Unit,
    onDeleteLocalSnapshot: (BackupSnapshotEntity) -> Unit,
    onExportBackupUri: (android.net.Uri) -> Unit,
    onImportBackupUri: (android.net.Uri) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val ledgerColors = LocalLedgerColors.current

    var driveToRestore by remember { mutableStateOf<DriveBackupFile?>(null) }
    var driveToDelete by remember { mutableStateOf<DriveBackupFile?>(null) }
    var localToRestore by remember { mutableStateOf<BackupSnapshotEntity?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let(onExportBackupUri) }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onImportBackupUri) }

    val lastBackupText = if (state.raw.lastBackupTime > 0L) {
        BanglaFormat.formatDateTime(state.raw.lastBackupTime)
    } else {
        "এখনো কোনো ব্যাকআপ হয়নি"
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Google Drive Backup Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(
                    1.dp,
                    if (driveState.isConnected) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    else MaterialTheme.colorScheme.outlineVariant,
                ),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = if (driveState.isConnected) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff,
                                contentDescription = "Google Drive স্ট্যাটাস",
                                tint = if (driveState.isConnected) ledgerColors.profit else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(30.dp),
                            )
                            Column {
                                Text("Google Drive Backup ও Restore", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = when {
                                        driveState.isConnected ->
                                            driveState.userInfo?.email?.takeIf { it.isNotBlank() } ?: "Google Account সংযুক্ত"
                                        !driveState.userInfo?.email.isNullOrBlank() ->
                                            "পূর্বে সংযুক্ত: ${driveState.userInfo?.email}"
                                        else ->
                                            "অ্যাপ আনইনস্টল বা ফোন পরিবর্তন করলেও ডেটা ফিরে পান"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (driveState.isConnected) ledgerColors.profit else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        if (driveState.isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        }
                    }

                    LedgerSummaryRow("সর্বশেষ ব্যাকআপ", lastBackupText)
                    if (state.raw.lastBackupFile.isNotBlank()) {
                        Text(
                            "ফাইল: ${state.raw.lastBackupFile}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    if (!driveState.statusMessage.isNullOrBlank()) {
                        Surface(
                            color = ledgerColors.profitContainer.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(
                                driveState.statusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = ledgerColors.onProfitContainer,
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                            )
                        }
                    }
                    if (!driveState.errorMessage.isNullOrBlank()) {
                        Surface(
                            color = ledgerColors.dueContainer,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text(
                                driveState.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = ledgerColors.onDueContainer,
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                            )
                        }
                    }

                    if (!driveState.isConnected) {
                        Button(
                            onClick = { activity?.let(onConnectDrive) },
                            enabled = !driveState.isBusy && activity != null,
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("connect_drive_btn"),
                        ) {
                            Icon(Icons.Rounded.CloudDone, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Google Account সংযুক্ত করুন", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { activity?.let(onBackupNowToDrive) },
                                enabled = !driveState.isBusy && activity != null,
                                modifier = Modifier.weight(1f).testTag("drive_backup_now_btn"),
                            ) {
                                Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Backup Now")
                            }
                            FilledTonalButton(
                                onClick = { activity?.let(onRefreshDriveBackups) },
                                enabled = !driveState.isBusy && activity != null,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("তালিকা রিফ্রেশ")
                            }
                        }
                        OutlinedButton(
                            onClick = onDisconnectDrive,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Google Account বিচ্ছিন্ন করুন")
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("স্বয়ংক্রিয় দৈনিক ব্যাকআপ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "প্রতিদিন অ্যাপ খুললে ফোনে ও সংযুক্ত থাকলে Drive-এ ব্যাকআপ রাখবে",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = state.raw.autoBackupEnabled,
                            onCheckedChange = onToggleAutoBackup,
                        )
                    }
                }
            }
        }

        // Google Drive Backup List
        if (driveState.isConnected) {
            item {
                SectionHeader(
                    title = "Google Drive-এ সংরক্ষিত ব্যাকআপ (${BanglaFormat.formatInteger(driveState.backups.size)})",
                    subtitle = "যেকোনো পুরোনো ব্যাকআপ যাচাই করে রিস্টোর করা যাবে",
                )
            }
            if (driveState.backups.isEmpty()) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                        Text(
                            "Google Drive appDataFolder-এ এখনো কোনো ব্যাকআপ নেই। 'Backup Now' বাটনে চাপুন।",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            } else {
                items(driveState.backups, key = { it.id }) { file ->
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
                                Text(file.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text(
                                    "${file.createdTime.take(10)} • ${BanglaFormat.formatInteger((file.sizeBytes / 1024).coerceAtLeast(1))} KB",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (file.description.isNotBlank()) {
                                    Text(file.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Row {
                                IconButton(onClick = { driveToRestore = file }) {
                                    Icon(Icons.Rounded.Restore, contentDescription = "Restore Backup", tint = MaterialTheme.colorScheme.primary)
                                }
                                IconButton(onClick = { driveToDelete = file }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "মুছে ফেলুন", tint = ledgerColors.due)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Local File Backup & Snapshots (Offline fallback)
        item {
            Spacer(Modifier.height(4.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = MaterialTheme.shapes.large,
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(
                        title = "অফলাইন ব্যাকআপ ও ফাইল এক্সপোর্ট",
                        subtitle = "SHA-256 চেকসাম যাচাইসহ অতিরিক্ত নিরাপত্তা",
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = onCreateLocalSnapshot, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("দ্রুত স্ন্যাপশট")
                        }
                        FilledTonalButton(
                            onClick = {
                                exportLauncher.launch("dim_hisab_backup_${BanglaFormat.todayKey()}.json")
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("ফাইল সেভ")
                        }
                    }
                    OutlinedButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("ব্যাকআপ ফাইল থেকে Restore করুন")
                    }
                }
            }
        }

        if (state.raw.backupSnapshots.isNotEmpty()) {
            item { SectionHeader(title = "ফোনে সংরক্ষিত সাম্প্রতিক ব্যাকআপ") }
            items(state.raw.backupSnapshots.take(15), key = { it.id }) { snap ->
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
                            Text(snap.fileName, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            Text(
                                "${BanglaFormat.formatDateTime(snap.createdAt)} • ${BanglaFormat.formatInteger(snap.recordCount)} রেকর্ড",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row {
                            IconButton(onClick = { localToRestore = snap }) {
                                Icon(Icons.Rounded.Restore, contentDescription = "রিস্টোর", tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = { onDeleteLocalSnapshot(snap) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "মুছুন", tint = ledgerColors.due)
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    driveToRestore?.let { file ->
        ConfirmActionDialog(
            title = "Google Drive ব্যাকআপ রিস্টোর করবেন?",
            message = "${file.name} থেকে সব ডেটা রিস্টোর করলে বর্তমান ফোনের ডেটা প্রতিস্থাপিত হবে। SHA-256 চেকসাম যাচাই করেই রিস্টোর হবে।",
            confirmLabel = "হ্যাঁ, রিস্টোর করুন",
            isDestructive = true,
            onConfirm = { activity?.let { act -> onRestoreDriveBackup(act, file) } },
            onDismiss = { driveToRestore = null },
        )
    }

    driveToDelete?.let { file ->
        ConfirmActionDialog(
            title = "Drive ব্যাকআপ মুছবেন?",
            message = "${file.name} স্থায়ীভাবে Google Drive থেকে মুছে ফেলা হবে।",
            confirmLabel = "মুছে ফেলুন",
            isDestructive = true,
            onConfirm = { activity?.let { act -> onDeleteDriveBackup(act, file) } },
            onDismiss = { driveToDelete = null },
        )
    }

    localToRestore?.let { snap ->
        ConfirmActionDialog(
            title = "ব্যাকআপ রিস্টোর করবেন?",
            message = "${snap.fileName} (${BanglaFormat.formatInteger(snap.recordCount)} রেকর্ড) থেকে সব ডেটা ফিরিয়ে আনবেন?",
            confirmLabel = "রিস্টোর করুন",
            isDestructive = true,
            onConfirm = { onRestoreLocalSnapshot(snap) },
            onDismiss = { localToRestore = null },
        )
    }
}

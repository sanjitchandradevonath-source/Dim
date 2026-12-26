package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.export.ReceiptImageGenerator
import com.example.export.ReceiptSlipData
import com.example.export.ReceiptTone
import com.example.export.ReportExporter
import com.example.ui.theme.LocalLedgerColors
import java.io.File

/**
 * In-app receipt slip preview dialog with one-tap PNG image download directly to the phone's
 * Gallery (Pictures/DimHisab) and direct image sharing via WhatsApp/Messenger/etc.
 */
@Composable
fun ReceiptSlipDialog(
    slip: ReceiptSlipData,
    onMessage: (String) -> Unit,
    onEdit: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val ledgerColors = LocalLedgerColors.current
    var pendingSavePng by remember { mutableStateOf<File?>(null) }

    val saveImageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        val src = pendingSavePng
        pendingSavePng = null
        if (uri != null && src != null) {
            try {
                ReportExporter.copyFileToUri(context, src, uri)
                onMessage("রসিদ ইমেজ (PNG) সফলভাবে সেভ হয়েছে!")
            } catch (e: Exception) {
                onMessage("রসিদ ইমেজ সেভ ব্যর্থ: ${e.message}")
            }
        }
    }

    val (badgeBg, badgeFg) = when (slip.statusTone) {
        ReceiptTone.PROFIT -> ledgerColors.profitContainer to ledgerColors.profit
        ReceiptTone.DUE -> ledgerColors.dueContainer to ledgerColors.due
        ReceiptTone.WARNING -> ledgerColors.warningContainer to ledgerColors.warning
        ReceiptTone.NEUTRAL -> MaterialTheme.colorScheme.surfaceContainerHigh to MaterialTheme.colorScheme.onSurface
    }

    fun toneColor(tone: ReceiptTone): Color = when (tone) {
        ReceiptTone.PROFIT -> ledgerColors.profit
        ReceiptTone.DUE -> ledgerColors.due
        ReceiptTone.WARNING -> ledgerColors.warning
        ReceiptTone.NEUTRAL -> Color.Unspecified
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .heightIn(max = 680.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column {
                // Emerald Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = slip.businessName,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = slip.slipTitleBn,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color(0xFFFEECC9),
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.align(Alignment.TopEnd),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "বন্ধ করুন",
                            tint = Color.White,
                        )
                    }
                }

                // Scrollable Receipt Body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Status Badge
                    Surface(
                        color = badgeBg,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    ) {
                        Text(
                            text = slip.statusBadgeBn,
                            style = MaterialTheme.typography.labelLarge,
                            color = badgeFg,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                        )
                    }

                    // Party & Meta Card
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = "${slip.partyLabelBn}: ${slip.partyName}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            if (slip.partyMeta.isNotBlank()) {
                                Text(
                                    text = slip.partyMeta,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = "তারিখ: ${slip.dateLabel} • আইডি: ${slip.txCode}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (slip.methodLabel.isNotBlank()) {
                                Text(
                                    text = "মাধ্যম: ${slip.methodLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    // Line Items
                    if (slip.lineItems.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        slip.lineItems.forEach { item ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                    Text(item.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(item.amount, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }

                    // Summary Rows
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        slip.summaryRows.forEach { row ->
                            val c = toneColor(row.tone)
                            LedgerSummaryRow(
                                label = row.label,
                                value = row.value,
                                valueColor = if (c == Color.Unspecified) MaterialTheme.colorScheme.onSurface else c,
                                bold = row.bold,
                            )
                        }
                    }

                    if (slip.note.isNotBlank()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = "মন্তব্য: ${slip.note}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Action Bar: Edit Slip (optional) + Download PNG Image & Share
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (onEdit != null) {
                        FilledTonalButton(
                            onClick = onEdit,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("receipt_edit_btn"),
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = "স্লিপ এডিট করুন", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("স্লিপ এডিট করুন", fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                try {
                                    val png = ReceiptImageGenerator.generatePngFile(context, slip)
                                    ReportExporter.shareFile(context, png, "image/png", "${slip.slipTitleBn} শেয়ার করুন")
                                } catch (e: Exception) {
                                    onMessage("রসিদ শেয়ার ব্যর্থ: ${e.message}")
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("receipt_share_image_btn"),
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = "ইমেজ শেয়ার", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("শেয়ার করুন", maxLines = 1)
                        }

                        Button(
                            onClick = {
                                try {
                                    val png = ReceiptImageGenerator.generatePngFile(context, slip)
                                    val savedPath = ReceiptImageGenerator.saveImageToGalleryIfSupported(context, png, png.name)
                                    if (savedPath != null) {
                                        onMessage("রসিদ ইমেজ সেভ হয়েছে: $savedPath")
                                    } else {
                                        pendingSavePng = png
                                        saveImageLauncher.launch(png.name)
                                    }
                                } catch (e: Exception) {
                                    onMessage("রসিদ ইমেজ ডাউনলোড ব্যর্থ: ${e.message}")
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1.25f)
                                .testTag("receipt_download_image_btn"),
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = "রসিদ ইমেজ ডাউনলোড", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ইমেজ ডাউনলোড", maxLines = 1, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

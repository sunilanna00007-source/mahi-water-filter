package com.example.ui.admin

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.firebase.MahiRepository
import com.example.data.model.ApkDownloadLog
import com.example.data.model.ApkRelease
import com.example.data.model.Business
import com.example.services.ApkManagerHelper
import com.example.ui.components.StatusBadge
import com.example.ui.theme.AquaCyan
import com.example.ui.theme.PaidEmerald
import com.example.ui.theme.PendingAmber
import com.example.ui.theme.WaterBlue

@Composable
fun ApkDownloadCard(
    business: Business,
    latestRelease: ApkRelease?,
    onDownloadClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val installedInfo = remember { ApkManagerHelper.getInstalledApkInfo(context) }
    var showGuide by remember { mutableStateOf(false) }

    val publishedVersion = latestRelease?.takeIf { it.published }?.versionName
        ?: business.latestApkVersion.ifBlank { installedInfo.versionName }
    val publishedCode = latestRelease?.takeIf { it.published }?.versionCode
        ?: business.latestApkCode
    val releaseDate = latestRelease?.takeIf { it.published }?.releaseDate
        ?: business.latestApkReleaseDate.ifBlank { MahiRepository.todayDateKey() }
    val notes = latestRelease?.takeIf { it.published }?.updateNotes
        ?: business.latestApkNotes
    val updateAvailable = business.latestApkPublished && publishedCode > installedInfo.versionCode

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (updateAvailable) PendingAmber.copy(alpha = 0.14f)
            else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        if (updateAvailable) Icons.Default.NewReleases else Icons.Default.Android,
                        contentDescription = null,
                        tint = if (updateAvailable) PendingAmber else PaidEmerald
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = if (updateAvailable) "App Update Available • v$publishedVersion"
                            else "Mahi Water Filter Android App",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Latest v$publishedVersion (Build $publishedCode) • Released $releaseDate • ${installedInfo.apkSizeMb}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (updateAvailable) {
                    StatusBadge("UPDATE", PendingAmber)
                }
            }
            if (notes.isNotBlank()) {
                Text(notes, style = MaterialTheme.typography.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onDownloadClick,
                    colors = ButtonDefaults.buttonColors(containerColor = if (updateAvailable) PendingAmber else WaterBlue),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("download_apk_btn")
                ) {
                    Icon(Icons.Default.CloudDownload, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (updateAvailable) "Download Latest APK" else "Download Android App (APK)")
                }
                OutlinedButton(
                    onClick = { showGuide = true },
                    modifier = Modifier.height(48.dp).testTag("apk_install_guide_btn")
                ) {
                    Icon(Icons.Default.Info, contentDescription = "Installation Guide")
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Guide")
                }
            }
        }
    }

    if (showGuide) {
        AndroidInstallGuideDialog(onDismiss = { showGuide = false })
    }
}

@Composable
fun AndroidInstallGuideDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = PaidEmerald)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Android APK Install & Update Guide")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("1. Tap 'Download Android App (APK)' to save the signed Mahi Water Filter APK into your phone's Downloads folder.")
                Text("2. Open your phone's Files / Downloads app and tap Mahi_Water_Filter_v*.apk.")
                Text("3. If Android asks for permission, tap Settings → Allow from this source ('Install unknown apps').")
                Text("4. Tap Install (or Update). Never uninstall first—installing over the existing app updates cleanly while preserving all your customers, deliveries, payments, and Firestore database records.")
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Got It") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ApkManagementScreen(
    business: Business,
    releases: List<ApkRelease>,
    downloadLogs: List<ApkDownloadLog>,
    onSaveRelease: (ApkRelease) -> Unit,
    onTogglePublished: (ApkRelease, Boolean) -> Unit,
    onDownloadApk: (ApkRelease?, String) -> Unit
) {
    val context = LocalContext.current
    val installedInfo = remember { ApkManagerHelper.getInstalledApkInfo(context) }

    val activeLatest = releases.firstOrNull { it.published } ?: releases.firstOrNull()
    var editingReleaseId by remember { mutableStateOf("") }
    var versionName by remember(activeLatest) { mutableStateOf(activeLatest?.versionName ?: BuildConfig.VERSION_NAME) }
    var versionCodeText by remember(activeLatest) { mutableStateOf((activeLatest?.versionCode ?: BuildConfig.VERSION_CODE.toLong()).toString()) }
    var releaseDate by remember(activeLatest) { mutableStateOf(activeLatest?.releaseDate?.ifBlank { MahiRepository.todayDateKey() } ?: MahiRepository.todayDateKey()) }
    var downloadUrl by remember(activeLatest) { mutableStateOf(activeLatest?.downloadUrl ?: "") }
    var localFileName by remember(activeLatest) { mutableStateOf(activeLatest?.localFileName ?: "") }
    var fileSizeBytes by remember(activeLatest) { mutableStateOf(activeLatest?.fileSizeBytes ?: 0L) }
    var updateNotes by remember(activeLatest) { mutableStateOf(activeLatest?.updateNotes ?: "Full Mahi Water Filter release with Firestore sync, AI Voice, & UPI QR.") }
    var published by remember(activeLatest) { mutableStateOf(activeLatest?.published ?: true) }
    var showGuide by remember { mutableStateOf(false) }

    val apkPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val res = ApkManagerHelper.pickAndStoreLocalApk(context, uri, versionName)
            res.fold(
                onSuccess = { picked ->
                    localFileName = picked.fileName
                    fileSizeBytes = picked.sizeBytes
                    Toast.makeText(context, "Selected ${picked.fileName} (${picked.sizeBytes / 1024} KB)", Toast.LENGTH_LONG).show()
                },
                onFailure = { e ->
                    Toast.makeText(context, e.localizedMessage ?: "Failed to load APK file", Toast.LENGTH_LONG).show()
                }
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Installed Build Info Card
        Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = WaterBlue)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Installed Signed Android App Info", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Text("Package ID: ${installedInfo.packageName}", style = MaterialTheme.typography.bodySmall)
                Text("Current Version: v${installedInfo.versionName} (Code ${installedInfo.versionCode}) • Size: ${installedInfo.apkSizeMb}", style = MaterialTheme.typography.bodySmall)
                Text("Signing Certificate SHA-256: ${installedInfo.signingSha256Short}", style = MaterialTheme.typography.labelSmall, color = WaterBlue)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { onDownloadApk(activeLatest, "ADMIN_SETTINGS") },
                        modifier = Modifier.weight(1f).testTag("apk_mgmt_download_current_btn")
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Download Current APK")
                    }
                    OutlinedButton(onClick = { showGuide = true }) {
                        Text("Install Guide")
                    }
                }
            }
        }

        // Upload / Replace & Publish APK Form
        Card(shape = RoundedCornerShape(18.dp)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (editingReleaseId.isBlank()) "Upload / Publish New APK Version" else "Replace Selected APK Release",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = versionName,
                        onValueChange = { versionName = it },
                        label = { Text("Version Name *") },
                        placeholder = { Text("1.1.0") },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = versionCodeText,
                        onValueChange = { versionCodeText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Version Code *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = releaseDate,
                    onValueChange = { releaseDate = it },
                    label = { Text("Release Date (YYYY-MM-DD)") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = downloadUrl,
                    onValueChange = { downloadUrl = it },
                    label = { Text("Direct APK Download URL (optional HTTPS)") },
                    placeholder = { Text("https://.../MahiWaterFilter.apk (leave blank to share signed APK)") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { apkPickerLauncher.launch(arrayOf("application/vnd.android.package-archive", "*/*")) },
                        modifier = Modifier.weight(1f).testTag("pick_apk_file_btn")
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (localFileName.isBlank()) "Upload / Pick .APK File" else "Replace: $localFileName")
                    }
                }
                OutlinedTextField(
                    value = updateNotes,
                    onValueChange = { updateNotes = it },
                    label = { Text("Update Notes / Changelog") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Publish APK for Users & Website", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = published, onCheckedChange = { published = it })
                }
                Button(
                    onClick = {
                        onSaveRelease(
                            ApkRelease(
                                id = editingReleaseId,
                                versionName = versionName.trim().ifBlank { "1.0" },
                                versionCode = versionCodeText.toLongOrNull()?.coerceAtLeast(1L) ?: 1L,
                                releaseDate = releaseDate.trim().ifBlank { MahiRepository.todayDateKey() },
                                downloadUrl = downloadUrl.trim(),
                                localFileName = localFileName,
                                fileSizeBytes = fileSizeBytes,
                                updateNotes = updateNotes.trim(),
                                published = published,
                                isBackup = !published
                            )
                        )
                        editingReleaseId = ""
                    },
                    enabled = versionName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = PaidEmerald),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_publish_apk_btn")
                ) {
                    Text(if (editingReleaseId.isBlank()) "Save & Publish APK Release" else "Replace APK Release")
                }
            }
        }

        // Release History & Backup Versions
        Card(shape = RoundedCornerShape(18.dp)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("APK Versions & Backup Archive (${releases.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                if (releases.isEmpty()) {
                    Text("No cloud APK release entries yet. Save a release above to track version history and backups.", style = MaterialTheme.typography.bodySmall)
                } else {
                    releases.forEach { rel ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("v${rel.versionName} (Code ${rel.versionCode}) • ${rel.releaseDate}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                                    StatusBadge(
                                        if (rel.published) "PUBLISHED" else "BACKUP",
                                        if (rel.published) PaidEmerald else AquaCyan
                                    )
                                }
                                if (rel.updateNotes.isNotBlank()) {
                                    Text(rel.updateNotes, style = MaterialTheme.typography.labelSmall)
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = { onDownloadApk(rel, "BACKUP_DOWNLOAD") }) {
                                        Text("Download", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(onClick = { onTogglePublished(rel, !rel.published) }) {
                                        Text(if (rel.published) "Unpublish" else "Publish", style = MaterialTheme.typography.labelSmall)
                                    }
                                    OutlinedButton(onClick = {
                                        editingReleaseId = rel.id
                                        versionName = rel.versionName
                                        versionCodeText = rel.versionCode.toString()
                                        releaseDate = rel.releaseDate
                                        downloadUrl = rel.downloadUrl
                                        localFileName = rel.localFileName
                                        fileSizeBytes = rel.fileSizeBytes
                                        updateNotes = rel.updateNotes
                                        published = rel.published
                                    }) {
                                        Text("Replace", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Download History Log
        Card(shape = RoundedCornerShape(18.dp)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.History, contentDescription = null, tint = WaterBlue)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("APK Download History (${downloadLogs.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                HorizontalDivider()
                if (downloadLogs.isEmpty()) {
                    Text("No APK downloads logged yet.", style = MaterialTheme.typography.bodySmall)
                } else {
                    downloadLogs.take(20).forEach { log ->
                        Text(
                            "• ${log.dateKey} | v${log.versionName} (${log.source}) — ${log.downloadedByName} [${log.role}]",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }

    if (showGuide) {
        AndroidInstallGuideDialog(onDismiss = { showGuide = false })
    }
}

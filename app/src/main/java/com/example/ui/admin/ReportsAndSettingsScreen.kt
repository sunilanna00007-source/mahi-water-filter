package com.example.ui.admin

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Store
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.firebase.MahiRepository
import com.example.data.model.ActivityLog
import com.example.data.model.ApkDownloadLog
import com.example.data.model.ApkRelease
import com.example.data.model.Branch
import com.example.data.model.Business
import com.example.data.model.Customer
import com.example.data.model.Delivery
import com.example.data.model.Expense
import com.example.data.model.Payment
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentVerificationStatus
import com.example.data.model.StaffMember
import com.example.localization.AppLanguage
import com.example.services.PdfAndExcelExporter
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.example.services.QrCodeStorage
import com.example.services.WhatsAppEngine
import com.example.ui.components.LanguageSelectorRow
import com.example.ui.components.OriginalQrPreviewCard
import com.example.ui.theme.PaidEmerald
import com.example.ui.theme.WaterBlue

private data class GeneratedReportData(
    val title: String,
    val headers: List<String>,
    val rows: List<List<String>>,
    val summary: String
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportsAndSettingsScreen(
    business: Business,
    customers: List<Customer>,
    deliveries: List<Delivery>,
    payments: List<Payment>,
    expenses: List<Expense>,
    staff: List<StaffMember>,
    branches: List<Branch>,
    activityLogs: List<ActivityLog>,
    currentLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    onUploadOriginalQr: (Uri) -> Unit,
    onUploadBusinessLogo: (Uri) -> Unit = {},
    onSaveBusinessSettings: (Map<String, Any>) -> Unit,
    onSaveBranch: (Branch) -> Unit,
    onSendAnnouncement: (String, String, String) -> Unit,
    onBuildBackupJson: () -> String,
    onOpenWebsite: () -> Unit,
    apkReleases: List<ApkRelease> = emptyList(),
    apkDownloadLogs: List<ApkDownloadLog> = emptyList(),
    onSaveApkRelease: (ApkRelease) -> Unit = {},
    onToggleApkPublished: (ApkRelease, Boolean) -> Unit = { _, _ -> },
    onDownloadApk: (ApkRelease?, String) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    var tabIndex by remember { mutableIntStateOf(0) }

    val qrPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onUploadOriginalQr(uri)
    }

    val logoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onUploadBusinessLogo(uri)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tabIndex) {
            Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("10 Reports") })
            Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Settings & QR") })
            Tab(selected = tabIndex == 2, onClick = { tabIndex = 2 }, text = { Text("Branches & Ops") })
            Tab(selected = tabIndex == 3, onClick = { tabIndex = 3 }, text = { Text("APK App") })
        }

        when (tabIndex) {
            0 -> ReportsListTab(business, customers, deliveries, payments, expenses, staff)
            1 -> BusinessSettingsTab(
                business = business,
                currentLanguage = currentLanguage,
                onSelectLanguage = onSelectLanguage,
                onPickOriginalQr = {
                    qrPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onPickBusinessLogo = {
                    logoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                onSaveBusinessSettings = onSaveBusinessSettings,
                onOpenWebsite = onOpenWebsite
            )
            2 -> OperationsAndBranchesTab(
                business = business,
                branches = branches,
                activityLogs = activityLogs,
                onSaveBranch = onSaveBranch,
                onSendAnnouncement = onSendAnnouncement,
                onShareBackup = {
                    val json = onBuildBackupJson()
                    val file = java.io.File(context.cacheDir, "Mahi_Backup_${MahiRepository.todayDateKey()}.json").apply {
                        writeText(json)
                    }
                    PdfAndExcelExporter.shareFile(context, file, "application/json", "Share Cloud Backup JSON")
                }
            )
            else -> ApkManagementScreen(
                business = business,
                releases = apkReleases,
                downloadLogs = apkDownloadLogs,
                onSaveRelease = onSaveApkRelease,
                onTogglePublished = onToggleApkPublished,
                onDownloadApk = onDownloadApk
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReportsListTab(
    business: Business,
    customers: List<Customer>,
    deliveries: List<Delivery>,
    payments: List<Payment>,
    expenses: List<Expense>,
    staff: List<StaffMember>
) {
    val context = LocalContext.current
    val todayKey = MahiRepository.todayDateKey()
    val monthKey = MahiRepository.currentMonthKey()
    val yearKey = todayKey.take(4)

    val reportSpecs = remember(customers, deliveries, payments, expenses, staff, business) {
        val todayDeliv = deliveries.filter { it.dateKey == todayKey }
        val monthDeliv = deliveries.filter { it.dateKey.startsWith(monthKey) }
        val yearDeliv = deliveries.filter { it.dateKey.startsWith(yearKey) }
        val confirmedPays = payments.filter { it.status == PaymentVerificationStatus.CONFIRMED.name }
        val monthRev = monthDeliv.sumOf { it.totalAmount }
        val monthExp = expenses.filter { it.dateKey.startsWith(monthKey) }.sumOf { it.amount }

        listOf(
            GeneratedReportData(
                title = "1. Daily Sales Report ($todayKey)",
                headers = listOf("Customer", "Area", "Type", "Full", "Empty", "Amount"),
                rows = todayDeliv.map {
                    listOf(it.customerName, it.area, it.deliveryType, it.fullJarsDelivered.toString(), it.emptyJarsReturned.toString(), "₹${WhatsAppEngine.formatCurrency(it.totalAmount)}")
                },
                summary = "Total Jars: ${todayDeliv.sumOf { it.fullJarsDelivered }} | Total Sales: ₹${WhatsAppEngine.formatCurrency(todayDeliv.sumOf { it.totalAmount })}"
            ),
            GeneratedReportData(
                title = "2. Monthly Sales Report ($monthKey)",
                headers = listOf("Date", "Customer", "Full Jars", "Amount", "Paid"),
                rows = monthDeliv.map {
                    listOf(it.dateKey, it.customerName, it.fullJarsDelivered.toString(), "₹${WhatsAppEngine.formatCurrency(it.totalAmount)}", "₹${WhatsAppEngine.formatCurrency(it.cashCollected + it.onlineCollected)}")
                },
                summary = "Monthly Revenue: ₹${WhatsAppEngine.formatCurrency(monthRev)} | Jars: ${monthDeliv.sumOf { it.fullJarsDelivered }}"
            ),
            GeneratedReportData(
                title = "3. Yearly Sales Report ($yearKey)",
                headers = listOf("Month", "Deliveries", "Jars", "Total Sales"),
                rows = yearDeliv.groupBy { it.dateKey.take(7) }.map { (mk, list) ->
                    listOf(mk, list.size.toString(), list.sumOf { it.fullJarsDelivered }.toString(), "₹${WhatsAppEngine.formatCurrency(list.sumOf { it.totalAmount })}")
                },
                summary = "Annual Revenue ($yearKey): ₹${WhatsAppEngine.formatCurrency(yearDeliv.sumOf { it.totalAmount })}"
            ),
            GeneratedReportData(
                title = "4. Customer Ledger & Pending Bills",
                headers = listOf("Code", "Name", "Area", "Rate", "Pending Jars", "Balance"),
                rows = customers.map {
                    listOf(it.customerCode, it.name, it.area, "₹${WhatsAppEngine.formatCurrency(it.pricePerJar)}", it.pendingEmptyJars.toString(), "₹${WhatsAppEngine.formatCurrency(it.currentBalance)}")
                },
                summary = "Total Customers: ${customers.size} | Total Due: ₹${WhatsAppEngine.formatCurrency(customers.sumOf { it.currentBalance })}"
            ),
            GeneratedReportData(
                title = "5. Delivery Boy Performance",
                headers = listOf("Staff", "Area", "Deliveries", "Jars Delivered", "Cash Collected"),
                rows = staff.map { st ->
                    val sDelivs = deliveries.filter { it.deliveryBoyId == st.id }
                    listOf(st.name, st.assignedArea, sDelivs.size.toString(), sDelivs.sumOf { it.fullJarsDelivered }.toString(), "₹${WhatsAppEngine.formatCurrency(sDelivs.sumOf { it.cashCollected })}")
                },
                summary = "Active Staff: ${staff.count { it.active }} / ${staff.size}"
            ),
            GeneratedReportData(
                title = "6. Payment Collection (Cash vs Online)",
                headers = listOf("Date", "Customer", "Method", "Reference", "Amount"),
                rows = confirmedPays.map {
                    listOf(it.dateKey, it.customerName, it.method, it.referenceId.ifBlank { "-" }, "₹${WhatsAppEngine.formatCurrency(it.amount)}")
                },
                summary = "Cash: ₹${WhatsAppEngine.formatCurrency(confirmedPays.filter { it.method == PaymentMethod.CASH.name }.sumOf { it.amount })} | Online: ₹${WhatsAppEngine.formatCurrency(confirmedPays.filter { it.method != PaymentMethod.CASH.name }.sumOf { it.amount })}"
            ),
            GeneratedReportData(
                title = "7. Customer Outstanding Balance",
                headers = listOf("Code", "Customer", "Mobile", "Area", "Outstanding"),
                rows = customers.filter { it.currentBalance > 0.0 }.sortedByDescending { it.currentBalance }.map {
                    listOf(it.customerCode, it.name, it.mobile, it.area, "₹${WhatsAppEngine.formatCurrency(it.currentBalance)}")
                },
                summary = "Total Receivable: ₹${WhatsAppEngine.formatCurrency(customers.sumOf { it.currentBalance.coerceAtLeast(0.0) })}"
            ),
            GeneratedReportData(
                title = "8. Empty Jar Stock Report",
                headers = listOf("Code", "Customer", "Mobile", "Area", "Pending Empty Jars"),
                rows = customers.filter { it.pendingEmptyJars > 0L }.sortedByDescending { it.pendingEmptyJars }.map {
                    listOf(it.customerCode, it.name, it.mobile, it.area, it.pendingEmptyJars.toString())
                },
                summary = "Plant Full: ${business.fullJarsAvailable} | Empty: ${business.emptyJarsAvailable} | With Customers: ${customers.sumOf { it.pendingEmptyJars }}"
            ),
            GeneratedReportData(
                title = "9. Expense Report ($monthKey)",
                headers = listOf("Date", "Category", "Title", "Method", "Amount"),
                rows = expenses.map {
                    listOf(it.dateKey, it.category, it.title, it.paymentMethod, "₹${WhatsAppEngine.formatCurrency(it.amount)}")
                },
                summary = "Total Expenses: ₹${WhatsAppEngine.formatCurrency(expenses.sumOf { it.amount })}"
            ),
            GeneratedReportData(
                title = "10. Profit & Loss Report ($monthKey)",
                headers = listOf("Metric", "Amount"),
                rows = listOf(
                    listOf("Gross Water Sales ($monthKey)", "₹${WhatsAppEngine.formatCurrency(monthRev)}"),
                    listOf("Cash + Online Collected", "₹${WhatsAppEngine.formatCurrency(confirmedPays.filter { it.dateKey.startsWith(monthKey) }.sumOf { it.amount })}"),
                    listOf("Operating Expenses ($monthKey)", "₹${WhatsAppEngine.formatCurrency(monthExp)}"),
                    listOf("Net Profit", "₹${WhatsAppEngine.formatCurrency(monthRev - monthExp)}")
                ),
                summary = "Net Monthly Profit: ₹${WhatsAppEngine.formatCurrency(monthRev - monthExp)}"
            )
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(reportSpecs, key = { it.title }) { rep ->
            Card(shape = RoundedCornerShape(18.dp), elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Icon(Icons.Default.Assessment, contentDescription = null, tint = WaterBlue)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(rep.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    Text(rep.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = {
                            val f = PdfAndExcelExporter.generateTabularReportPdf(context, business, rep.title, rep.headers, rep.rows, rep.summary)
                            PdfAndExcelExporter.shareFile(context, f, "application/pdf", "Share ${rep.title} PDF")
                        }) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("PDF")
                        }
                        OutlinedButton(onClick = {
                            val f = PdfAndExcelExporter.generateExcelReport(context, rep.title, rep.headers, rep.rows)
                            PdfAndExcelExporter.shareFile(context, f, "application/vnd.ms-excel", "Share ${rep.title} Excel")
                        }) {
                            Icon(Icons.Default.Download, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Excel")
                        }
                        OutlinedButton(onClick = {
                            val f = PdfAndExcelExporter.generateCsvReport(context, rep.title, rep.headers, rep.rows)
                            PdfAndExcelExporter.shareFile(context, f, "text/csv", "Share ${rep.title} CSV")
                        }) {
                            Text("CSV")
                        }
                        OutlinedButton(onClick = {
                            val f = PdfAndExcelExporter.generateTabularReportPdf(context, business, rep.title, rep.headers, rep.rows, rep.summary)
                            PdfAndExcelExporter.printPdfFile(context, f, rep.title)
                        }) {
                            Icon(Icons.Default.Print, contentDescription = "Print Report")
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BusinessSettingsTab(
    business: Business,
    currentLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    onPickOriginalQr: () -> Unit,
    onPickBusinessLogo: () -> Unit,
    onSaveBusinessSettings: (Map<String, Any>) -> Unit,
    onOpenWebsite: () -> Unit
) {
    val context = LocalContext.current
    var bizName by remember(business.businessName) { mutableStateOf(business.businessName) }
    var tagline by remember(business.tagline) { mutableStateOf(business.tagline) }
    var address by remember(business.address) { mutableStateOf(business.address) }
    var supportPhone by remember(business.supportPhone) { mutableStateOf(business.supportPhone) }
    var whatsappPhone by remember(business.whatsappNumber) { mutableStateOf(business.whatsappNumber) }
    var upiId by remember(business.upiId) { mutableStateOf(business.upiId) }
    var plantPrice by remember(business.plantPickupPrice) { mutableStateOf(WhatsAppEngine.formatCurrency(business.plantPickupPrice)) }
    var homeWater by remember(business.homeDeliveryWaterCharge) { mutableStateOf(WhatsAppEngine.formatCurrency(business.homeDeliveryWaterCharge)) }
    var homeFee by remember(business.homeDeliveryFee) { mutableStateOf(WhatsAppEngine.formatCurrency(business.homeDeliveryFee)) }
    var timings by remember(business.deliveryTimings) { mutableStateOf(business.deliveryTimings) }
    var waTemplate by remember(business.whatsappTemplateDaily) { mutableStateOf(business.whatsappTemplateDaily) }
    val logoBitmap = remember(business.businessLogoBase64) {
        QrCodeStorage.getLogoBitmap(context, business.businessLogoBase64)
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OriginalQrPreviewCard(business = business, showPayButton = true)

        if (business.upiQrStorageUrl.isNotBlank()) {
            Surface(
                color = PaidEmerald.copy(alpha = 0.12f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.CloudDone, contentDescription = null, tint = PaidEmerald, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Original UPI QR synced to Firebase Storage", style = MaterialTheme.typography.bodySmall, color = PaidEmerald, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Button(
            onClick = onPickOriginalQr,
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("upload_original_qr_btn")
        ) {
            Icon(Icons.Default.CloudUpload, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Upload Original Bank / UPI QR Code Image")
        }

        Card(shape = RoundedCornerShape(18.dp)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (logoBitmap != null) {
                        Image(
                            bitmap = logoBitmap.asImageBitmap(),
                            contentDescription = "Business Logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(56.dp).clip(CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier.size(56.dp).clip(CircleShape).background(WaterBlue.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Image, contentDescription = "Default Logo", tint = WaterBlue)
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Business Logo (PDF & Website)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            if (business.businessLogoUrl.isNotBlank()) "Synced to Firebase Storage" else "Used on PDF Bills & Website Header",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (business.businessLogoUrl.isNotBlank()) PaidEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                OutlinedButton(
                    onClick = onPickBusinessLogo,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("upload_business_logo_btn")
                ) {
                    Icon(Icons.Default.CloudUpload, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Upload Business Logo Image")
                }
            }
        }

        Card(shape = RoundedCornerShape(18.dp)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("App Language (EN / HI / MR / GU)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                LanguageSelectorRow(currentLanguage = currentLanguage, onSelect = onSelectLanguage)
            }
        }

        Card(shape = RoundedCornerShape(18.dp)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Business Profile, Pricing & WhatsApp Templates", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = bizName, onValueChange = { bizName = it }, label = { Text("Business Name") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = tagline, onValueChange = { tagline = it }, label = { Text("Tagline") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Plant Address") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = supportPhone, onValueChange = { supportPhone = it }, label = { Text("Support Phone") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.weight(1f))
                    OutlinedTextField(value = whatsappPhone, onValueChange = { whatsappPhone = it }, label = { Text("Admin WhatsApp") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = upiId, onValueChange = { upiId = it }, label = { Text("UPI ID (e.g. pravinharishchandra@ybl)") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = plantPrice, onValueChange = { plantPrice = it }, label = { Text("Plant Pickup (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    OutlinedTextField(value = homeWater, onValueChange = { homeWater = it }, label = { Text("Home Water (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                    OutlinedTextField(value = homeFee, onValueChange = { homeFee = it }, label = { Text("Delivery Fee (₹)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = timings, onValueChange = { timings = it }, label = { Text("Delivery Timings") }, modifier = Modifier.fillMaxWidth())

                Text("Daily WhatsApp Message Template Presets:", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = waTemplate == Business.DEFAULT_DAILY_TEMPLATE, onClick = { waTemplate = Business.DEFAULT_DAILY_TEMPLATE }, label = { Text("English") })
                    FilterChip(selected = waTemplate == Business.MARATHI_DAILY_TEMPLATE, onClick = { waTemplate = Business.MARATHI_DAILY_TEMPLATE }, label = { Text("मराठी") })
                    FilterChip(selected = waTemplate == Business.HINDI_DAILY_TEMPLATE, onClick = { waTemplate = Business.HINDI_DAILY_TEMPLATE }, label = { Text("हिन्दी") })
                }
                OutlinedTextField(
                    value = waTemplate,
                    onValueChange = { waTemplate = it },
                    label = { Text("Daily WhatsApp Template") },
                    minLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    onClick = {
                        val pPrice = plantPrice.toDoubleOrNull() ?: 15.0
                        val hWater = homeWater.toDoubleOrNull() ?: 15.0
                        val hFee = homeFee.toDoubleOrNull() ?: 20.0
                        onSaveBusinessSettings(
                            mapOf(
                                "businessName" to bizName.trim(),
                                "tagline" to tagline.trim(),
                                "address" to address.trim(),
                                "supportPhone" to supportPhone.trim(),
                                "whatsappNumber" to whatsappPhone.trim(),
                                "upiId" to upiId.trim(),
                                "defaultJarPrice" to hWater,
                                "plantPickupPrice" to pPrice,
                                "homeDeliveryWaterCharge" to hWater,
                                "homeDeliveryFee" to hFee,
                                "deliveryCharge" to hFee,
                                "deliveryTimings" to timings.trim(),
                                "whatsappTemplateDaily" to waTemplate,
                                "defaultLanguage" to currentLanguage.code
                            )
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_biz_settings_btn")
                ) {
                    Text("Save Business Settings")
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onOpenWebsite, modifier = Modifier.weight(1f).testTag("settings_open_web_btn")) {
                Icon(Icons.Default.Language, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("In-App Website")
            }
            OutlinedButton(onClick = {
                val html = PdfAndExcelExporter.generateResponsiveWebsiteHtml(context, business)
                PdfAndExcelExporter.openHtmlFile(context, html)
                Toast.makeText(context, "Generated HTML Website", Toast.LENGTH_SHORT).show()
            }, modifier = Modifier.weight(1f)) {
                Text("Open HTML5")
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun OperationsAndBranchesTab(
    business: Business,
    branches: List<Branch>,
    activityLogs: List<ActivityLog>,
    onSaveBranch: (Branch) -> Unit,
    onSendAnnouncement: (String, String, String) -> Unit,
    onShareBackup: () -> Unit
) {
    var showBranchDialog by remember { mutableStateOf(false) }
    var notifTitle by remember { mutableStateOf("") }
    var notifBody by remember { mutableStateOf("") }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(shape = RoundedCornerShape(18.dp)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Icon(Icons.Default.Store, contentDescription = null, tint = WaterBlue)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Branches (${branches.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                branches.forEach { br ->
                    Text("• ${br.name} (${br.area}) — ${br.address}", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedButton(onClick = { showBranchDialog = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Branch")
                }
            }
        }

        Card(shape = RoundedCornerShape(18.dp)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Icon(Icons.Default.Notifications, contentDescription = null, tint = WaterBlue)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Broadcast Customer Announcement", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                OutlinedTextField(value = notifTitle, onValueChange = { notifTitle = it }, label = { Text("Announcement Title") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notifBody, onValueChange = { notifBody = it }, label = { Text("Message to All Customers") }, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        onSendAnnouncement(notifTitle, notifBody, "ANNOUNCEMENT")
                        notifTitle = ""
                        notifBody = ""
                    },
                    enabled = notifTitle.isNotBlank() && notifBody.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Publish Announcement")
                }
            }
        }

        OutlinedButton(onClick = onShareBackup, modifier = Modifier.fillMaxWidth().height(48.dp)) {
            Icon(Icons.Default.Share, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("Export Complete Cloud Backup JSON (${business.businessName})")
        }

        Card(shape = RoundedCornerShape(18.dp)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Recent Activity Logs (${activityLogs.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                activityLogs.take(12).forEach { log ->
                    Text("• ${log.actorName}: ${log.action} — ${log.details}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }

    if (showBranchDialog) {
        var bName by remember { mutableStateOf("") }
        var bArea by remember { mutableStateOf("") }
        var bAddr by remember { mutableStateOf("") }
        var bPhone by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showBranchDialog = false },
            title = { Text("Add Branch") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = bName, onValueChange = { bName = it }, label = { Text("Branch Name *") })
                    OutlinedTextField(value = bArea, onValueChange = { bArea = it }, label = { Text("Area") })
                    OutlinedTextField(value = bAddr, onValueChange = { bAddr = it }, label = { Text("Address") })
                    OutlinedTextField(value = bPhone, onValueChange = { bPhone = it }, label = { Text("Phone") })
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveBranch(Branch(name = bName, area = bArea, address = bAddr, phone = bPhone))
                        showBranchDialog = false
                    },
                    enabled = bName.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showBranchDialog = false }) { Text("Cancel") } }
        )
    }
}

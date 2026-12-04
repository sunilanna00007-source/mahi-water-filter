package com.example.ui.admin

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.firebase.MahiRepository
import com.example.data.model.Business
import com.example.data.model.Customer
import com.example.data.model.CustomerStatus
import com.example.data.model.Delivery
import com.example.data.model.Payment
import com.example.data.model.PaymentVerificationStatus
import com.example.data.model.WhatsAppLog
import com.example.data.model.WhatsAppLogStatus
import com.example.data.model.WhatsAppMessageType
import com.example.services.WhatsAppEngine
import com.example.ui.components.EmptyStateView
import com.example.ui.components.OriginalQrPreviewCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.DueCoral
import com.example.ui.theme.PaidEmerald
import com.example.ui.theme.PendingAmber
import com.example.ui.theme.WaterBlue
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WhatsAppCenterScreen(
    business: Business,
    customers: List<Customer>,
    deliveries: List<Delivery>,
    payments: List<Payment>,
    logs: List<WhatsAppLog>,
    preselectedCustomer: Customer?,
    onClearPreselected: () -> Unit,
    onSendSingle: (Customer, WhatsAppMessageType, String, Boolean, String) -> Unit,
    onSendBatch: (List<Customer>, WhatsAppMessageType, Boolean, String, String, Boolean) -> Unit,
    onRetryFailed: (WhatsAppLog) -> Unit,
    onSaveTemplatesAndApi: (Map<String, Any>) -> Unit
) {
    var tabIndex by remember { mutableIntStateOf(0) }
    var selectedType by remember { mutableStateOf(WhatsAppMessageType.DAILY_DELIVERY) }
    var targetMode by remember { mutableStateOf(if (preselectedCustomer != null) "ONE" else "ALL") }
    var attachQr by remember { mutableStateOf(true) }
    var skipDuplicates by remember { mutableStateOf(true) }
    var customNote by remember { mutableStateOf("") }
    val dateKey = remember { MahiRepository.todayDateKey() }

    val activeCustomers = remember(customers) { customers.filter { it.status == CustomerStatus.ACTIVE.name } }
    var singleCustomer by remember(preselectedCustomer, activeCustomers) {
        mutableStateOf(preselectedCustomer ?: activeCustomers.firstOrNull()).also {
            if (preselectedCustomer != null) onClearPreselected()
        }
    }
    val selectedIds = remember { mutableStateListOf<String>() }

    // API & Template state (Cloud API Secret managed in Firebase Cloud Functions asia-south1)
    var templateText by remember(business.whatsappTemplateDaily) { mutableStateOf(business.whatsappTemplateDaily) }
    var apiEnabled by remember(business.whatsappApiEnabled) { mutableStateOf(business.whatsappApiEnabled) }
    var phoneNumberId by remember(business.whatsappPhoneNumberId) { mutableStateOf(business.whatsappPhoneNumberId) }

    val previewCustomer = singleCustomer ?: activeCustomers.firstOrNull() ?: Customer(name = "Ramesh Ji", pricePerJar = 30.0, currentBalance = 150.0, pendingEmptyJars = 2)
    val previewBody = remember(selectedType, previewCustomer, business, customNote, deliveries, payments) {
        val deliv = deliveries.firstOrNull { it.customerId == previewCustomer.id && it.dateKey == dateKey }
        val pay = payments.firstOrNull { it.customerId == previewCustomer.id && it.status == PaymentVerificationStatus.CONFIRMED.name }
        WhatsAppEngine.buildAutomatedMessage(selectedType, business, previewCustomer, dateKey, deliv, pay, customNote)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tabIndex) {
            Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Send") })
            Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("History (${logs.size})") })
            val failedLogs = logs.filter { it.status == WhatsAppLogStatus.FAILED.name }
            Tab(selected = tabIndex == 2, onClick = { tabIndex = 2 }, text = { Text("Failed (${failedLogs.size})") })
            Tab(selected = tabIndex == 3, onClick = { tabIndex = 3 }, text = { Text("API & QR") })
        }

        when (tabIndex) {
            0 -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("1. Choose Automated Message Type", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        WhatsAppMessageType.entries.forEach { t ->
                            FilterChip(
                                selected = selectedType == t,
                                onClick = { selectedType = t },
                                label = { Text(t.title, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    Text("2. Select Recipients (${activeCustomers.size} active)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = targetMode == "ONE", onClick = { targetMode = "ONE" }, label = { Text("One Customer") })
                        FilterChip(selected = targetMode == "SELECTED", onClick = { targetMode = "SELECTED" }, label = { Text("Selected (${selectedIds.size})") })
                        FilterChip(selected = targetMode == "ALL", onClick = { targetMode = "ALL" }, label = { Text("All Active") })
                    }

                    if (targetMode == "ONE" && activeCustomers.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            activeCustomers.take(15).forEach { c ->
                                FilterChip(
                                    selected = singleCustomer?.id == c.id,
                                    onClick = { singleCustomer = c },
                                    label = { Text(c.name) }
                                )
                            }
                        }
                    } else if (targetMode == "SELECTED") {
                        Card(shape = RoundedCornerShape(14.dp)) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                activeCustomers.forEach { c ->
                                    val checked = c.id in selectedIds
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = {
                                                if (it) selectedIds.add(c.id) else selectedIds.remove(c.id)
                                            }
                                        )
                                        Text("${c.name} (${c.area})", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }

                    if (selectedType == WhatsAppMessageType.HOLIDAY_SCHEDULE) {
                        OutlinedTextField(
                            value = customNote,
                            onValueChange = { customNote = it },
                            label = { Text("Holiday / Delivery Schedule Notice") },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.QrCode2, contentDescription = null, tint = WaterBlue)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Attach Original UPI QR Code Image", style = MaterialTheme.typography.bodyMedium)
                        }
                        Switch(checked = attachQr, onCheckedChange = { attachQr = it })
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Avoid Duplicate Messages Today", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = skipDuplicates, onCheckedChange = { skipDuplicates = it })
                    }

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("Live Message Preview", style = MaterialTheme.typography.labelLarge, color = WaterBlue)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(previewBody, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    Button(
                        onClick = {
                            if (targetMode == "ONE") {
                                singleCustomer?.let { c ->
                                    onSendSingle(c, selectedType, previewBody, attachQr, dateKey)
                                }
                            } else {
                                val targets = if (targetMode == "ALL") activeCustomers else activeCustomers.filter { it.id in selectedIds }
                                onSendBatch(targets, selectedType, attachQr, dateKey, customNote, skipDuplicates)
                            }
                        },
                        enabled = activeCustomers.isNotEmpty() && (targetMode != "SELECTED" || selectedIds.isNotEmpty()),
                        colors = ButtonDefaults.buttonColors(containerColor = PaidEmerald),
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) {
                        Icon(Icons.Default.Send, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (targetMode == "ONE") "Send WhatsApp + Original QR"
                            else "Send Batch (${if (targetMode == "ALL") activeCustomers.size else selectedIds.size} Customers)"
                        )
                    }
                }
            }

            1 -> {
                if (logs.isEmpty()) {
                    EmptyStateView(Icons.Default.Chat, "No WhatsApp logs yet", "Sent and scheduled messages appear here.")
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(logs, key = { it.id }) { log ->
                            Card(shape = RoundedCornerShape(16.dp)) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${log.customerName} (${log.phone})", fontWeight = FontWeight.Bold)
                                        StatusBadge(
                                            label = log.status,
                                            color = when (log.status) {
                                                WhatsAppLogStatus.SENT.name -> PaidEmerald
                                                WhatsAppLogStatus.FAILED.name -> DueCoral
                                                else -> PendingAmber
                                            }
                                        )
                                    }
                                    Text("${log.messageType} • ${log.dateKey} • QR: ${if (log.qrAttached) "Attached" else "No"}", style = MaterialTheme.typography.bodySmall)
                                    if (log.errorMessage.isNotBlank()) {
                                        Text(log.errorMessage, color = DueCoral, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                val failed = logs.filter { it.status == WhatsAppLogStatus.FAILED.name }
                if (failed.isEmpty()) {
                    EmptyStateView(Icons.Default.Chat, "Zero failed messages", "All dispatched WhatsApp messages succeeded.")
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(failed, key = { it.id }) { log ->
                            Card(shape = RoundedCornerShape(16.dp)) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text("${log.customerName} (${log.phone})", fontWeight = FontWeight.Bold)
                                    Text(log.errorMessage, color = DueCoral, style = MaterialTheme.typography.bodySmall)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    OutlinedButton(onClick = { onRetryFailed(log) }) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Retry Send")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OriginalQrPreviewCard(business = business, showPayButton = true)

                    Text("Official WhatsApp Business Cloud API (Firebase Functions)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Surface(
                        color = WaterBlue.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "WhatsApp Cloud API delivery runs securely on Firebase Cloud Functions (${business.cloudFunctionsRegion.ifBlank { "asia-south1" }}) using the server secret WHATSAPP_CLOUD_API_TOKEN. Device WhatsApp intent fallback remains available if Cloud API is off.",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Enable Batch Cloud API Sending")
                        Switch(checked = apiEnabled, onCheckedChange = { apiEnabled = it })
                    }
                    OutlinedTextField(
                        value = phoneNumberId,
                        onValueChange = { phoneNumberId = it },
                        label = { Text("Meta Phone Number ID") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("wa_phone_number_id_input")
                    )
                    OutlinedTextField(
                        value = templateText,
                        onValueChange = { templateText = it },
                        label = { Text("Daily Delivery Message Template") },
                        minLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("wa_daily_template_input")
                    )
                    Button(
                        onClick = {
                            onSaveTemplatesAndApi(
                                mapOf(
                                    "whatsappApiEnabled" to apiEnabled,
                                    "whatsappPhoneNumberId" to phoneNumberId.trim(),
                                    "whatsappTemplateDaily" to templateText
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_wa_settings_btn")
                    ) {
                        Text("Save WhatsApp API & Template Settings")
                    }
                }
            }
        }
    }
}

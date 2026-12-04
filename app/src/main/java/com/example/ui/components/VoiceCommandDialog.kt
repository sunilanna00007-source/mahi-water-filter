package com.example.ui.components

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.core.content.ContextCompat
import com.example.data.model.Business
import com.example.data.model.Customer
import com.example.data.model.DeliveryTimeSlot
import com.example.data.model.DeliveryType
import com.example.data.model.PaymentMethod
import com.example.data.model.UiState
import com.example.services.ParsedVoiceCommand
import com.example.services.VoiceIntent
import com.example.services.WhatsAppEngine
import com.example.ui.admin.JarStepperRow
import com.example.ui.theme.AquaCyan
import com.example.ui.theme.PaidEmerald
import com.example.ui.theme.WaterBlue

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun VoiceCommandDialog(
    business: Business,
    customers: List<Customer>,
    voiceState: UiState<ParsedVoiceCommand?>,
    canDeliveryEntry: Boolean = true,
    canPaymentEntry: Boolean = true,
    canWhatsappMessaging: Boolean = true,
    onAnalyzeCommand: (String) -> Unit,
    onClearVoiceState: () -> Unit,
    onConfirmDelivery: (
        customer: Customer,
        fullJars: Long,
        emptyReturned: Long,
        cash: Double,
        online: Double,
        deliveryType: DeliveryType,
        sendWhatsapp: Boolean
    ) -> Unit,
    onConfirmPayment: (customer: Customer, amount: Double, method: PaymentMethod) -> Unit,
    onNavigateIntent: (VoiceIntent) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var utterance by remember { mutableStateOf("") }
    var speechLocale by remember { mutableStateOf("hi-IN") }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                .orEmpty()
            if (spoken.isNotBlank()) {
                utterance = spoken
                onAnalyzeCommand(spoken)
            }
        }
    }

    fun launchSpeechRecognizer() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, speechLocale)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak water jar command (Hindi / Marathi / English)")
        }
        try {
            speechLauncher.launch(intent)
        } catch (_: Exception) {
            Toast.makeText(
                context,
                "Speech recognizer unavailable on device. Type or tap a sample command below.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchSpeechRecognizer()
        } else {
            Toast.makeText(context, "Microphone permission denied. You can still type commands.", Toast.LENGTH_SHORT).show()
        }
    }

    AlertDialog(
        onDismissRequest = {
            onClearVoiceState()
            onDismiss()
        },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = WaterBlue)
                Spacer(modifier = Modifier.width(8.dp))
                Text("AI Voice Command", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Speak or type in Hindi, Marathi, or English. Commands always preview for confirmation before saving.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("hi-IN" to "हिन्दी", "mr-IN" to "मराठी", "en-IN" to "English").forEach { (loc, label) ->
                        FilterChip(
                            selected = speechLocale == loc,
                            onClick = { speechLocale = loc },
                            label = { Text(label) }
                        )
                    }
                }

                Button(
                    onClick = {
                        val hasPerm = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasPerm) {
                            launchSpeechRecognizer()
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AquaCyan),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("voice_mic_btn")
                ) {
                    Icon(Icons.Default.Mic, contentDescription = "Start Voice Input")
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Tap to Speak")
                }

                OutlinedTextField(
                    value = utterance,
                    onValueChange = { utterance = it },
                    label = { Text("Voice / Text Command") },
                    placeholder = { Text("e.g. सुनील को आज 3 जार पानी दिया") },
                    modifier = Modifier.fillMaxWidth().testTag("voice_command_input")
                )

                Button(
                    onClick = { onAnalyzeCommand(utterance) },
                    enabled = utterance.isNotBlank() && voiceState !is UiState.Loading,
                    modifier = Modifier.fillMaxWidth().testTag("voice_analyze_btn")
                ) {
                    Text("Analyze Command with AI")
                }

                Text("Quick Examples:", style = MaterialTheme.typography.labelMedium)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "सुनील को आज 3 जार पानी दिया",
                        "सुनील ने 100 रुपये ऑनलाइन दिए",
                        "सुनीलला तीन जार पाणी दिले",
                        "Add three jars for Sunil",
                        "Show pending customer bills"
                    ).forEach { sample ->
                        OutlinedButton(
                            onClick = {
                                utterance = sample
                                onAnalyzeCommand(sample)
                            }
                        ) {
                            Text(sample, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                when (voiceState) {
                    is UiState.Loading -> {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Understanding command...")
                        }
                    }

                    is UiState.Error -> {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = voiceState.message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    is UiState.Success -> {
                        val parsed = voiceState.data
                        if (parsed != null) {
                            VoiceConfirmationCard(
                                business = business,
                                parsed = parsed,
                                customers = customers,
                                canDeliveryEntry = canDeliveryEntry,
                                canPaymentEntry = canPaymentEntry,
                                canWhatsappMessaging = canWhatsappMessaging,
                                onConfirmDelivery = { c, full, empty, cash, online, dt, wa ->
                                    onConfirmDelivery(c, full, empty, cash, online, dt, wa)
                                    onClearVoiceState()
                                    onDismiss()
                                },
                                onConfirmPayment = { c, amt, method ->
                                    onConfirmPayment(c, amt, method)
                                    onClearVoiceState()
                                    onDismiss()
                                },
                                onNavigateIntent = {
                                    onNavigateIntent(it)
                                    onClearVoiceState()
                                    onDismiss()
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = {
                onClearVoiceState()
                onDismiss()
            }) {
                Text("Close")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VoiceConfirmationCard(
    business: Business,
    parsed: ParsedVoiceCommand,
    customers: List<Customer>,
    canDeliveryEntry: Boolean,
    canPaymentEntry: Boolean,
    canWhatsappMessaging: Boolean,
    onConfirmDelivery: (Customer, Long, Long, Double, Double, DeliveryType, Boolean) -> Unit,
    onConfirmPayment: (Customer, Double, PaymentMethod) -> Unit,
    onNavigateIntent: (VoiceIntent) -> Unit
) {
    var selectedCustomer by remember(parsed) {
        mutableStateOf(parsed.matchedCustomer ?: customers.firstOrNull())
    }
    var customerExpanded by remember { mutableStateOf(false) }
    var jarsDelivered by remember(parsed) { mutableLongStateOf(parsed.jarsDelivered) }
    var emptyReturned by remember(parsed) { mutableLongStateOf(parsed.emptyReturned) }
    var paymentText by remember(parsed) {
        mutableStateOf(if (parsed.paymentAmount > 0) WhatsAppEngine.formatCurrency(parsed.paymentAmount) else "0")
    }
    var paymentMethod by remember(parsed) {
        mutableStateOf(if (parsed.paymentMethod.equals("ONLINE", true)) PaymentMethod.UPI else PaymentMethod.CASH)
    }
    var deliveryType by remember(parsed) {
        mutableStateOf(
            if (parsed.deliveryType == DeliveryType.PLANT_PICKUP.name) DeliveryType.PLANT_PICKUP
            else DeliveryType.HOME_DELIVERY
        )
    }
    var sendWhatsapp by remember { mutableStateOf(canWhatsappMessaging) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Preview • ${parsed.intent.name.replace("_", " ")}",
                style = MaterialTheme.typography.labelLarge,
                color = WaterBlue,
                fontWeight = FontWeight.Bold
            )
            Text(parsed.summaryText, style = MaterialTheme.typography.bodySmall)

            when (parsed.intent) {
                VoiceIntent.LOG_DELIVERY, VoiceIntent.EMPTY_RETURN -> {
                    if (!canDeliveryEntry) {
                        Text("You do not have Delivery Entry permission.", color = MaterialTheme.colorScheme.error)
                    } else if (customers.isEmpty()) {
                        Text("No customers found. Please add a customer first.", color = MaterialTheme.colorScheme.error)
                    } else {
                        ExposedDropdownMenuBox(
                            expanded = customerExpanded,
                            onExpandedChange = { customerExpanded = it }
                        ) {
                            OutlinedTextField(
                                value = selectedCustomer?.let { "${it.name} (${it.area})" } ?: "Select Customer",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Customer") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = customerExpanded) },
                                modifier = Modifier.fillMaxWidth().menuAnchor()
                            )
                            ExposedDropdownMenu(
                                expanded = customerExpanded,
                                onDismissRequest = { customerExpanded = false }
                            ) {
                                customers.forEach { c ->
                                    DropdownMenuItem(
                                        text = { Text("${c.name} (${c.customerCode} • ${c.area})") },
                                        onClick = {
                                            selectedCustomer = c
                                            customerExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                        JarStepperRow("Full Jars", jarsDelivered) { jarsDelivered = it }
                        JarStepperRow("Empty Returned", emptyReturned) { emptyReturned = it }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            DeliveryType.entries.forEach { dt ->
                                FilterChip(
                                    selected = deliveryType == dt,
                                    onClick = { deliveryType = dt },
                                    label = { Text(dt.label) }
                                )
                            }
                        }
                        if (canWhatsappMessaging) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Send WhatsApp + Original QR", style = MaterialTheme.typography.bodySmall)
                                Switch(checked = sendWhatsapp, onCheckedChange = { sendWhatsapp = it })
                            }
                        }
                        Button(
                            onClick = {
                                val cust = selectedCustomer ?: return@Button
                                val payAmt = paymentText.toDoubleOrNull() ?: 0.0
                                val cash = if (paymentMethod == PaymentMethod.CASH) payAmt else 0.0
                                val online = if (paymentMethod != PaymentMethod.CASH) payAmt else 0.0
                                onConfirmDelivery(cust, jarsDelivered, emptyReturned, cash, online, deliveryType, sendWhatsapp)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PaidEmerald),
                            modifier = Modifier.fillMaxWidth().testTag("voice_confirm_delivery_btn")
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Confirm & Save Delivery (${DeliveryTimeSlot.MORNING.label})")
                        }
                    }
                }

                VoiceIntent.RECORD_PAYMENT -> {
                    if (!canPaymentEntry) {
                        Text("You do not have Payment Entry permission.", color = MaterialTheme.colorScheme.error)
                    } else if (customers.isEmpty()) {
                        Text("No customers found.", color = MaterialTheme.colorScheme.error)
                    } else {
                        ExposedDropdownMenuBox(
                            expanded = customerExpanded,
                            onExpandedChange = { customerExpanded = it }
                        ) {
                            OutlinedTextField(
                                value = selectedCustomer?.let { "${it.name} (Bal ₹${WhatsAppEngine.formatCurrency(it.currentBalance)})" } ?: "Select Customer",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Customer") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = customerExpanded) },
                                modifier = Modifier.fillMaxWidth().menuAnchor()
                            )
                            ExposedDropdownMenu(
                                expanded = customerExpanded,
                                onDismissRequest = { customerExpanded = false }
                            ) {
                                customers.forEach { c ->
                                    DropdownMenuItem(
                                        text = { Text("${c.name} • Bal ₹${WhatsAppEngine.formatCurrency(c.currentBalance)}") },
                                        onClick = {
                                            selectedCustomer = c
                                            customerExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = paymentText,
                            onValueChange = { paymentText = it },
                            label = { Text("Amount (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(PaymentMethod.UPI, PaymentMethod.CASH).forEach { pm ->
                                FilterChip(
                                    selected = paymentMethod == pm,
                                    onClick = { paymentMethod = pm },
                                    label = { Text(pm.name) }
                                )
                            }
                        }
                        Button(
                            onClick = {
                                val cust = selectedCustomer ?: return@Button
                                val amt = paymentText.toDoubleOrNull() ?: 0.0
                                if (amt > 0.0) onConfirmPayment(cust, amt, paymentMethod)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PaidEmerald),
                            modifier = Modifier.fillMaxWidth().testTag("voice_confirm_payment_btn")
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Confirm & Record Payment")
                        }
                    }
                }

                VoiceIntent.SHOW_TODAY_SALES,
                VoiceIntent.SHOW_PENDING_BILLS,
                VoiceIntent.ADD_CUSTOMER,
                VoiceIntent.SHOW_LAST_MONTH,
                VoiceIntent.SEARCH_CUSTOMER -> {
                    Button(
                        onClick = { onNavigateIntent(parsed.intent) },
                        modifier = Modifier.fillMaxWidth().testTag("voice_execute_nav_btn")
                    ) {
                        Text("Open Requested Screen (${business.businessName})")
                    }
                }

                VoiceIntent.UNKNOWN -> {
                    Text(
                        "Try phrases like 'सुनील को आज 3 जार पानी दिया', 'Record 100 rupees online payment', or 'Show pending customer bills'.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import android.content.Intent
import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.firebase.MahiRepository
import com.example.data.model.Bill
import com.example.data.model.BillingCycle
import com.example.data.model.Business
import com.example.data.model.Customer
import com.example.data.model.Delivery
import com.example.data.model.Payment
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentType
import com.example.data.model.PaymentVerificationStatus
import com.example.data.model.WhatsAppMessageType
import com.example.services.PdfAndExcelExporter
import com.example.services.WhatsAppEngine
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusBadge
import com.example.ui.theme.DueCoral
import com.example.ui.theme.PaidEmerald
import com.example.ui.theme.PendingAmber
import com.example.ui.theme.WaterBlue

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BillingAndPaymentsScreen(
    business: Business,
    customers: List<Customer>,
    deliveries: List<Delivery>,
    payments: List<Payment>,
    bills: List<Bill>,
    preselectedCustomerForPayment: Customer?,
    onClearPreselectedPayment: () -> Unit,
    onGenerateBill: (Customer, BillingCycle, String, String) -> Unit,
    onRecordPayment: (Customer, Double, PaymentMethod, PaymentType, String, String, String) -> Unit,
    onVerifyPayment: (Payment, Customer?, Boolean) -> Unit,
    onSendWhatsAppWithQr: (Customer, WhatsAppMessageType, String) -> Unit
) {
    val context = LocalContext.current
    var tabIndex by remember { mutableIntStateOf(if (preselectedCustomerForPayment != null) 1 else 0) }
    var showAddPaymentDialog by remember(preselectedCustomerForPayment) {
        mutableStateOf(preselectedCustomerForPayment != null)
    }
    var paymentTargetCustomer by remember(preselectedCustomerForPayment, customers) {
        mutableStateOf(preselectedCustomerForPayment ?: customers.firstOrNull()).also {
            if (preselectedCustomerForPayment != null) onClearPreselectedPayment()
        }
    }

    // Billing generator state
    var selectedCycle by remember { mutableStateOf(BillingCycle.MONTHLY) }
    val today = remember { MahiRepository.todayDateKey() }
    val monthStart = remember { "${MahiRepository.currentMonthKey()}-01" }
    var startDate by remember { mutableStateOf(monthStart) }
    var endDate by remember { mutableStateOf(today) }
    var billCustomer by remember(customers) { mutableStateOf(customers.firstOrNull()) }

    val pendingClaims = remember(payments) {
        payments.filter { it.status == PaymentVerificationStatus.PENDING_VERIFICATION.name }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tabIndex) {
            Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Auto-Bills (${bills.size})") })
            Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Payments (${payments.size})") })
        }

        if (tabIndex == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Card(shape = RoundedCornerShape(18.dp)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Automatic Billing Generator", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                BillingCycle.entries.forEach { cy ->
                                    FilterChip(selected = selectedCycle == cy, onClick = { selectedCycle = cy }, label = { Text(cy.name) })
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = startDate, onValueChange = { startDate = it }, label = { Text("Start Date") }, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = endDate, onValueChange = { endDate = it }, label = { Text("End Date") }, modifier = Modifier.weight(1f))
                            }
                            if (customers.isNotEmpty()) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    customers.take(12).forEach { c ->
                                        FilterChip(selected = billCustomer?.id == c.id, onClick = { billCustomer = c }, label = { Text(c.name) })
                                    }
                                }
                            }
                            Button(
                                onClick = { billCustomer?.let { onGenerateBill(it, selectedCycle, startDate, endDate) } },
                                enabled = billCustomer != null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Generate Bill for ${billCustomer?.name ?: "Customer"}")
                            }
                        }
                    }
                }

                if (bills.isEmpty()) {
                    item {
                        EmptyStateView(Icons.Default.Receipt, "No bills generated yet", "Select a billing cycle & customer above.")
                    }
                } else {
                    items(bills, key = { it.id }) { bill ->
                        val cust = customers.firstOrNull { it.id == bill.customerId } ?: Customer(id = bill.customerId, name = bill.customerName)
                        Card(shape = RoundedCornerShape(16.dp)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${bill.customerName} • ${bill.billNumber}", fontWeight = FontWeight.Bold)
                                    StatusBadge(bill.status, if (bill.status == "PAID") PaidEmerald else PendingAmber)
                                }
                                Text("${bill.billingCycle}: ${bill.startDate} to ${bill.endDate} • Jars: ${bill.totalJars}", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    "Period: ₹${WhatsAppEngine.formatCurrency(bill.totalAmount)} | Prev: ₹${WhatsAppEngine.formatCurrency(bill.previousBalance)} | Paid: ₹${WhatsAppEngine.formatCurrency(bill.paymentsReceived)} | Closing: ₹${WhatsAppEngine.formatCurrency(bill.closingBalance)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = WaterBlue
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(onClick = {
                                        val file = PdfAndExcelExporter.generateBillPdf(context, business, cust, bill)
                                        PdfAndExcelExporter.shareFile(context, file, "application/pdf", "Share Bill PDF")
                                    }) {
                                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("PDF")
                                    }
                                    if (bill.pdfDownloadUrl.isNotBlank()) {
                                        OutlinedButton(onClick = {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(bill.pdfDownloadUrl)))
                                            }
                                        }) {
                                            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Cloud PDF")
                                        }
                                    }
                                    OutlinedButton(onClick = {
                                        val file = PdfAndExcelExporter.generateBillPdf(context, business, cust, bill)
                                        PdfAndExcelExporter.printPdfFile(context, file, bill.billNumber)
                                    }) {
                                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Print")
                                    }
                                    Button(
                                        onClick = {
                                            val msg = WhatsAppEngine.buildAutomatedMessage(WhatsAppMessageType.MONTHLY_BILL, business, cust, bill.endDate)
                                            onSendWhatsAppWithQr(cust, WhatsAppMessageType.MONTHLY_BILL, msg)
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = PaidEmerald)
                                    ) {
                                        Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("WhatsApp")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Button(
                        onClick = { showAddPaymentDialog = true },
                        enabled = customers.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Record Payment (Cash / UPI / Bank)")
                    }
                }

                if (pendingClaims.isNotEmpty()) {
                    item {
                        Text("Pending Customer UPI Verification (${pendingClaims.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = PendingAmber)
                    }
                    items(pendingClaims, key = { "claim_${it.id}" }) { claim ->
                        val cust = customers.firstOrNull { it.id == claim.customerId }
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = PendingAmber.copy(alpha = 0.1f))
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text("${claim.customerName} claims ₹${WhatsAppEngine.formatCurrency(claim.amount)} (${claim.method})", fontWeight = FontWeight.Bold)
                                Text("UTR / Ref: ${claim.referenceId} • Date: ${claim.dateKey}", style = MaterialTheme.typography.bodySmall)
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onVerifyPayment(claim, cust, true) },
                                        colors = ButtonDefaults.buttonColors(containerColor = PaidEmerald),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Confirm Payment")
                                    }
                                    OutlinedButton(
                                        onClick = { onVerifyPayment(claim, cust, false) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp), tint = DueCoral)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Reject", color = DueCoral)
                                    }
                                }
                            }
                        }
                    }
                }

                items(payments, key = { it.id }) { pay ->
                    val cust = customers.firstOrNull { it.id == pay.customerId } ?: Customer(id = pay.customerId, name = pay.customerName)
                    Card(shape = RoundedCornerShape(16.dp)) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${pay.customerName} • ₹${WhatsAppEngine.formatCurrency(pay.amount)}", fontWeight = FontWeight.Bold)
                                StatusBadge(
                                    label = pay.status,
                                    color = when (pay.status) {
                                        PaymentVerificationStatus.CONFIRMED.name -> PaidEmerald
                                        PaymentVerificationStatus.REJECTED.name -> DueCoral
                                        else -> PendingAmber
                                    }
                                )
                            }
                            Text("${pay.dateKey} • ${pay.method} (${pay.paymentType}) • Ref: ${pay.referenceId.ifBlank { "N/A" }}", style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = {
                                    val receipt = PdfAndExcelExporter.generatePaymentReceiptPdf(context, business, cust, pay)
                                    PdfAndExcelExporter.shareFile(context, receipt, "application/pdf", "Share Payment Receipt")
                                }) {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Receipt PDF")
                                }
                                Button(
                                    onClick = {
                                        val msg = WhatsAppEngine.buildAutomatedMessage(
                                            WhatsAppMessageType.PAYMENT_CONFIRMATION, business, cust, pay.dateKey, latestPayment = pay
                                        )
                                        onSendWhatsAppWithQr(cust, WhatsAppMessageType.PAYMENT_CONFIRMATION, msg)
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = PaidEmerald)
                                ) {
                                    Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Confirm WA")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddPaymentDialog) {
        paymentTargetCustomer?.let { targetCustomer ->
            RecordPaymentDialog(
                customers = customers,
                initialCustomer = targetCustomer,
                onDismiss = { showAddPaymentDialog = false },
                onSave = { cust, amount, method, type, ref, dateKey, notes ->
                    onRecordPayment(cust, amount, method, type, ref, dateKey, notes)
                    showAddPaymentDialog = false
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecordPaymentDialog(
    customers: List<Customer>,
    initialCustomer: Customer,
    onDismiss: () -> Unit,
    onSave: (Customer, Double, PaymentMethod, PaymentType, String, String, String) -> Unit
) {
    var selectedCustomer by remember { mutableStateOf(initialCustomer) }
    var amountText by remember { mutableStateOf(if (initialCustomer.currentBalance > 0) WhatsAppEngine.formatCurrency(initialCustomer.currentBalance) else "") }
    var method by remember { mutableStateOf(PaymentMethod.CASH) }
    var payType by remember { mutableStateOf(PaymentType.REGULAR) }
    var refId by remember { mutableStateOf("") }
    var dateKey by remember { mutableStateOf(MahiRepository.todayDateKey()) }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record Payment") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Customer: ${selectedCustomer.name} (Bal: ₹${WhatsAppEngine.formatCurrency(selectedCustomer.currentBalance)})", fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    customers.take(8).forEach { c ->
                        FilterChip(selected = selectedCustomer.id == c.id, onClick = { selectedCustomer = c }, label = { Text(c.name) })
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount Received (₹) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Method", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PaymentMethod.entries.forEach { m ->
                        FilterChip(selected = method == m, onClick = { method = m }, label = { Text(m.name) })
                    }
                }
                Text("Type", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PaymentType.entries.forEach { pt ->
                        FilterChip(selected = payType == pt, onClick = { payType = pt }, label = { Text(pt.name) })
                    }
                }
                OutlinedTextField(value = refId, onValueChange = { refId = it }, label = { Text("UPI UTR / Reference ID") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = dateKey, onValueChange = { dateKey = it }, label = { Text("Date (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            val amt = amountText.toDoubleOrNull() ?: 0.0
            Button(
                onClick = { onSave(selectedCustomer, amt, method, payType, refId, dateKey, notes) },
                enabled = amt > 0.0
            ) {
                Text("Confirm Payment")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

package com.example.ui.customer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import android.content.Intent
import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.firebase.MahiRepository
import com.example.data.model.Bill
import com.example.data.model.Business
import com.example.data.model.Customer
import com.example.data.model.CustomerRequest
import com.example.data.model.CustomerRequestType
import com.example.data.model.Delivery
import com.example.data.model.NotificationItem
import com.example.data.model.Payment
import com.example.data.model.PaymentVerificationStatus
import com.example.localization.AppLanguage
import com.example.localization.LocalStrings
import com.example.services.PdfAndExcelExporter
import com.example.services.WhatsAppEngine
import com.example.ui.admin.JarStepperRow
import com.example.ui.components.EmptyStateView
import com.example.ui.components.HeroWaterHeader
import com.example.ui.components.KpiStatCard
import com.example.ui.components.LanguageSelectorRow
import com.example.ui.components.OriginalQrPreviewCard
import com.example.ui.components.StatusBadge
import com.example.ui.components.dialPhone
import com.example.ui.theme.DueCoral
import com.example.ui.theme.PaidEmerald
import com.example.ui.theme.PendingAmber
import com.example.ui.theme.WaterBlue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerPortalScreen(
    business: Business,
    customer: Customer?,
    deliveries: List<Delivery>,
    payments: List<Payment>,
    bills: List<Bill>,
    requests: List<CustomerRequest>,
    notifications: List<NotificationItem>,
    currentLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSubmitPaymentClaim: (Customer, Double, String) -> Unit,
    onSubmitRequest: (Customer, CustomerRequestType, Long, String) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    var tabIndex by remember { mutableIntStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(business.businessName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(customer?.let { "${it.name} (${it.customerCode})" } ?: "Customer Portal", style = MaterialTheme.typography.labelSmall)
                    }
                },
                actions = {
                    TextButton(onClick = onSignOut) { Text(strings.signOut) }
                }
            )
        }
    ) { padding ->
        if (customer == null) {
            Column(
                modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                EmptyStateView(
                    icon = Icons.Default.WaterDrop,
                    title = "Customer Profile Syncing...",
                    subtitle = "If your account was newly created, please contact ${business.supportPhone} to link your profile."
                )
            }
            return@Scaffold
        }

        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = tabIndex) {
                Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Home") })
                Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("History") })
                Tab(selected = tabIndex == 2, onClick = { tabIndex = 2 }, text = { Text("Pay & QR") })
                Tab(selected = tabIndex == 3, onClick = { tabIndex = 3 }, text = { Text("Order/Help") })
            }

            when (tabIndex) {
                0 -> {
                    val monthKey = MahiRepository.currentMonthKey()
                    val monthDeliveries = deliveries.filter { it.dateKey.startsWith(monthKey) }
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        HeroWaterHeader(
                            title = "Namaste, ${customer.name}",
                            subtitle = "ID: ${customer.customerCode} • Rate: ₹${WhatsAppEngine.formatCurrency(customer.pricePerJar)}/jar"
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            KpiStatCard(
                                title = strings.outstandingBalance,
                                value = "₹${WhatsAppEngine.formatCurrency(customer.currentBalance)}",
                                icon = Icons.Default.CurrencyRupee,
                                accentColor = if (customer.currentBalance > 0) DueCoral else PaidEmerald,
                                modifier = Modifier.weight(1f)
                            )
                            KpiStatCard(
                                title = strings.pendingEmptyJars,
                                value = customer.pendingEmptyJars.toString(),
                                icon = Icons.Default.Inventory2,
                                accentColor = WaterBlue,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    val pdf = PdfAndExcelExporter.generateCustomerStatementPdf(
                                        context, business, customer, monthKey, monthDeliveries, payments,
                                        customer.openingBalance, customer.currentBalance
                                    )
                                    PdfAndExcelExporter.shareFile(context, pdf, "application/pdf", "Monthly Water Card")
                                },
                                modifier = Modifier.weight(1f).testTag("cust_monthly_card_pdf")
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Monthly Card PDF")
                            }
                            OutlinedButton(onClick = { tabIndex = 2 }, modifier = Modifier.weight(1f)) {
                                Text(strings.payNowUpi)
                            }
                        }

                        Card(shape = RoundedCornerShape(18.dp)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(strings.language, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                LanguageSelectorRow(currentLanguage = currentLanguage, onSelect = onSelectLanguage)
                            }
                        }

                        if (notifications.isNotEmpty()) {
                            Card(shape = RoundedCornerShape(18.dp)) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Latest Announcements", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    notifications.take(5).forEach { n ->
                                        Text("• ${n.title}: ${n.body}", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item { Text("Recent Jar Deliveries (${deliveries.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
                        items(deliveries, key = { it.id }) { d ->
                            Card(shape = RoundedCornerShape(16.dp)) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("${d.dateKey} • ${d.deliveryTimeSlot}", fontWeight = FontWeight.Bold)
                                        Text("₹${WhatsAppEngine.formatCurrency(d.totalAmount)}", fontWeight = FontWeight.Bold, color = WaterBlue)
                                    }
                                    Text("Full: ${d.fullJarsDelivered} | Empty Returned: ${d.emptyJarsReturned} | Paid: ₹${WhatsAppEngine.formatCurrency(d.cashCollected + d.onlineCollected)}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                        item { Text("Monthly Bills (${bills.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
                        items(bills, key = { it.id }) { bill ->
                            Card(shape = RoundedCornerShape(16.dp)) {
                                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column {
                                        Text("#${bill.billNumber} (${bill.startDate}..${bill.endDate})", fontWeight = FontWeight.SemiBold)
                                        Text("Closing: ₹${WhatsAppEngine.formatCurrency(bill.closingBalance)}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (bill.pdfDownloadUrl.isNotBlank()) {
                                            OutlinedButton(onClick = {
                                                runCatching {
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(bill.pdfDownloadUrl)))
                                                }
                                            }) {
                                                Icon(Icons.Default.CloudDownload, contentDescription = "Cloud PDF")
                                            }
                                        }
                                        OutlinedButton(onClick = {
                                            val pdf = PdfAndExcelExporter.generateBillPdf(context, business, customer, bill)
                                            PdfAndExcelExporter.shareFile(context, pdf, "application/pdf", "Share Bill ${bill.billNumber}")
                                        }) {
                                            Text("PDF")
                                        }
                                    }
                                }
                            }
                        }
                        item { Text("Payment Receipts (${payments.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
                        items(payments, key = { it.id }) { p ->
                            Card(shape = RoundedCornerShape(16.dp)) {
                                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column {
                                        Text("${p.dateKey} • ₹${WhatsAppEngine.formatCurrency(p.amount)} (${p.method})", fontWeight = FontWeight.SemiBold)
                                        StatusBadge(
                                            p.status,
                                            if (p.status == PaymentVerificationStatus.CONFIRMED.name) PaidEmerald else PendingAmber
                                        )
                                    }
                                    OutlinedButton(onClick = {
                                        val pdf = PdfAndExcelExporter.generatePaymentReceiptPdf(context, business, customer, p)
                                        PdfAndExcelExporter.shareFile(context, pdf, "application/pdf", "Receipt PDF")
                                    }) {
                                        Text("Receipt")
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    var payAmount by remember(customer.currentBalance) {
                        mutableStateOf(if (customer.currentBalance > 0) WhatsAppEngine.formatCurrency(customer.currentBalance) else "100")
                    }
                    var utrRef by remember { mutableStateOf("") }
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OriginalQrPreviewCard(
                            business = business,
                            suggestedAmount = payAmount.toDoubleOrNull(),
                            showPayButton = true
                        )

                        Card(shape = RoundedCornerShape(18.dp)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Submit UPI Payment Confirmation", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "After paying via UPI QR / App, enter your UTR / Transaction ID. Your claim stays Pending Verification until Owner confirms.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                OutlinedTextField(
                                    value = payAmount,
                                    onValueChange = { payAmount = it },
                                    label = { Text("Paid Amount (₹)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                OutlinedTextField(
                                    value = utrRef,
                                    onValueChange = { utrRef = it },
                                    label = { Text("UPI Transaction / UTR Reference *") },
                                    modifier = Modifier.fillMaxWidth().testTag("cust_utr_input")
                                )
                                Button(
                                    onClick = {
                                        val amt = payAmount.toDoubleOrNull() ?: 0.0
                                        if (amt > 0.0 && utrRef.isNotBlank()) {
                                            onSubmitPaymentClaim(customer, amt, utrRef.trim())
                                            utrRef = ""
                                        }
                                    },
                                    enabled = (payAmount.toDoubleOrNull() ?: 0.0) > 0.0 && utrRef.isNotBlank(),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("cust_submit_utr_btn")
                                ) {
                                    Text("Submit Payment Claim")
                                }
                            }
                        }
                    }
                }

                3 -> {
                    var reqType by remember { mutableStateOf(CustomerRequestType.EXTRA_JARS) }
                    var reqJars by remember { mutableLongStateOf(2L) }
                    var reqMessage by remember { mutableStateOf("") }
                    val supportNum = business.supportPhone.ifBlank { Business.ADMIN_WHATSAPP }

                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Card(shape = RoundedCornerShape(18.dp)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Submit Order or Complaint", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = reqType == CustomerRequestType.EXTRA_JARS,
                                        onClick = { reqType = CustomerRequestType.EXTRA_JARS },
                                        label = { Text(strings.requestExtraJars) }
                                    )
                                    FilterChip(
                                        selected = reqType == CustomerRequestType.COMPLAINT,
                                        onClick = { reqType = CustomerRequestType.COMPLAINT },
                                        label = { Text(strings.submitComplaint) }
                                    )
                                }
                                if (reqType == CustomerRequestType.EXTRA_JARS) {
                                    JarStepperRow("Extra 20L Jars", reqJars) { reqJars = it.coerceAtLeast(1L) }
                                }
                                OutlinedTextField(
                                    value = reqMessage,
                                    onValueChange = { reqMessage = it },
                                    label = { Text("Message / Delivery Note *") },
                                    minLines = 3,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        onSubmitRequest(customer, reqType, if (reqType == CustomerRequestType.EXTRA_JARS) reqJars else 0L, reqMessage)
                                        reqMessage = ""
                                    },
                                    enabled = reqMessage.isNotBlank(),
                                    modifier = Modifier.fillMaxWidth().testTag("cust_submit_req_btn")
                                ) {
                                    Icon(if (reqType == CustomerRequestType.EXTRA_JARS) Icons.Default.AddShoppingCart else Icons.Default.ReportProblem, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Submit to ${business.businessName}")
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { dialPhone(context, supportNum) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Call, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Call $supportNum")
                            }
                            Button(
                                onClick = {
                                    WhatsAppEngine.launchDeviceWhatsAppWithQr(
                                        context = context,
                                        phone = supportNum,
                                        message = "Namaste ${business.businessName}! I am ${customer.name} (${customer.customerCode}).",
                                        qrCloudBase64 = null,
                                        attachQr = false
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = PaidEmerald),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Chat, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("WhatsApp")
                            }
                        }

                        if (requests.isNotEmpty()) {
                            Card(shape = RoundedCornerShape(18.dp)) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Your Requests (${requests.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    requests.forEach { r ->
                                        Text("• [${r.status}] ${r.requestType}: ${r.message} ${if (r.adminReply.isNotBlank()) "→ ${r.adminReply}" else ""}", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

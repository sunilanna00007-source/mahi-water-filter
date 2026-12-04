package com.example.ui.delivery

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.firebase.MahiRepository
import com.example.data.model.BookingRequest
import com.example.data.model.Business
import com.example.data.model.Customer
import com.example.data.model.CustomerStatus
import com.example.data.model.Delivery
import com.example.data.model.DeliveryStatus
import com.example.data.model.DeliveryType
import com.example.data.model.StaffMember
import com.example.data.model.StaffPermissions
import com.example.data.model.WhatsAppMessageType
import com.example.localization.AppLanguage
import com.example.localization.LocalStrings
import com.example.services.WhatsAppEngine
import com.example.ui.admin.DeliveryEntryDialog
import com.example.ui.components.BulkDeliveryTabContent
import com.example.ui.components.EmptyStateView
import com.example.ui.components.HeroWaterHeader
import com.example.ui.components.KpiStatCard
import com.example.ui.components.LanguageSelectorRow
import com.example.ui.components.PastDeliveriesTabContent
import com.example.ui.components.StatusBadge
import com.example.ui.components.dialPhone
import com.example.ui.components.openGoogleMaps
import com.example.ui.theme.AquaCyan
import com.example.ui.theme.CrystalSky
import com.example.ui.theme.PaidEmerald
import com.example.ui.theme.PendingAmber
import com.example.ui.theme.WaterBlue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeliveryBoyScreen(
    business: Business,
    currentStaff: StaffMember?,
    assignedCustomers: List<Customer>,
    deliveries: List<Delivery>,
    bookings: List<BookingRequest>,
    currentLanguage: AppLanguage,
    isBusy: Boolean,
    onSelectLanguage: (AppLanguage) -> Unit,
    onRecordDelivery: (
        customer: Customer,
        dateKey: String,
        fullJars: Long,
        emptyReturned: Long,
        cashCollected: Double,
        onlineCollected: Double,
        status: DeliveryStatus,
        deliveryBoyId: String,
        deliveryBoyName: String,
        sendWhatsapp: Boolean,
        notes: String,
        deliveryType: DeliveryType,
        deliveryTimeSlot: String,
        existingDelivery: Delivery?
    ) -> Unit,
    onRecordBulkDeliveries: (
        dateKey: String,
        items: List<MahiRepository.BulkDeliveryItemInput>,
        includeDeliveryFee: Boolean,
        onComplete: () -> Unit
    ) -> Unit,
    onSendDeliveryWhatsApp: (Customer, Delivery?, WhatsAppMessageType, String) -> Unit,
    onQuickAddCustomer: (Customer) -> Unit,
    onOpenVoiceAssistant: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val perms = currentStaff?.permissions ?: StaffPermissions()
    var tabIndex by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var bulkDateKey by remember { mutableStateOf(MahiRepository.todayDateKey()) }
    var activeCustomer by remember { mutableStateOf<Customer?>(null) }
    var showAddCustomerDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = tabIndex != 0) {
        tabIndex = 0
    }

    val todayKey = MahiRepository.todayDateKey()
    val activeAssignedCustomers = remember(assignedCustomers) {
        assignedCustomers.filter { it.status == CustomerStatus.ACTIVE.name }
    }
    val todayMap = remember(deliveries, todayKey) {
        deliveries.filter { it.dateKey == todayKey }.associateBy { it.customerId }
    }
    val todayDeliveries = remember(deliveries, todayKey) { deliveries.filter { it.dateKey == todayKey } }
    val filteredCustomers = remember(activeAssignedCustomers, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) activeAssignedCustomers
        else activeAssignedCustomers.filter {
            it.name.lowercase().contains(q) || it.area.lowercase().contains(q) || it.mobile.contains(q)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(business.businessName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            "${currentStaff?.name ?: "Delivery Staff"} • ${currentStaff?.assignedArea ?: "Route"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    Surface(color = PaidEmerald.copy(alpha = 0.14f), shape = RoundedCornerShape(10.dp)) {
                        Row(modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CloudDone, contentDescription = null, tint = PaidEmerald, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.offlineSyncReady, style = MaterialTheme.typography.labelSmall, color = PaidEmerald)
                        }
                    }
                    TextButton(onClick = onSignOut) { Text(strings.signOut) }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabRow(
                selectedTabIndex = tabIndex,
                containerColor = CrystalSky,
                contentColor = androidx.compose.ui.graphics.Color.White
            ) {
                Tab(
                    selected = tabIndex == 0,
                    onClick = { tabIndex = 0 },
                    text = { Text("Route (${activeAssignedCustomers.size})", maxLines = 1) },
                    modifier = Modifier.testTag("staff_tab_route")
                )
                Tab(
                    selected = tabIndex == 1,
                    onClick = { tabIndex = 1 },
                    text = { Text(strings.bulkDelivery, maxLines = 1) },
                    modifier = Modifier.testTag("staff_tab_bulk")
                )
                Tab(
                    selected = tabIndex == 2,
                    onClick = { tabIndex = 2 },
                    text = { Text("History", maxLines = 1) },
                    modifier = Modifier.testTag("staff_tab_history")
                )
                Tab(
                    selected = tabIndex == 3,
                    onClick = { tabIndex = 3 },
                    text = { Text("Account", maxLines = 1) },
                    modifier = Modifier.testTag("staff_tab_account")
                )
            }

            when (tabIndex) {
                0 -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                KpiStatCard(
                                    title = strings.todayJarsDelivered,
                                    value = todayDeliveries.sumOf { it.fullJarsDelivered }.toString(),
                                    icon = Icons.Default.WaterDrop,
                                    accentColor = WaterBlue,
                                    modifier = Modifier.weight(1f)
                                )
                                KpiStatCard(
                                    title = strings.todayCash,
                                    value = "₹${WhatsAppEngine.formatCurrency(todayDeliveries.sumOf { it.cashCollected })}",
                                    icon = Icons.Default.LocalShipping,
                                    accentColor = PaidEmerald,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        if (perms.canVoiceCommands && business.voiceCommandsEnabled) {
                            item {
                                Button(
                                    onClick = onOpenVoiceAssistant,
                                    colors = ButtonDefaults.buttonColors(containerColor = AquaCyan),
                                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("staff_voice_btn")
                                ) {
                                    Icon(Icons.Default.Mic, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("AI Voice Delivery Entry (HI / MR / EN)")
                                }
                            }
                        }

                        if (perms.canAddCustomer) {
                            item {
                                OutlinedButton(
                                    onClick = { showAddCustomerDialog = true },
                                    modifier = Modifier.fillMaxWidth().testTag("staff_add_customer_btn")
                                ) {
                                    Icon(Icons.Default.PersonAdd, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Add Route Customer")
                                }
                            }
                        }

                        item {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                placeholder = { Text(strings.searchHint) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        if (filteredCustomers.isEmpty()) {
                            item {
                                EmptyStateView(
                                    icon = Icons.Default.LocalShipping,
                                    title = "No Assigned Customers",
                                    subtitle = "Customers assigned to you by Admin appear here for daily route delivery."
                                )
                            }
                        } else {
                            items(filteredCustomers, key = { it.id }) { customer ->
                                val existing = todayMap[customer.id]
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(customer.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                                Text("${customer.area} • ${customer.address}", style = MaterialTheme.typography.bodySmall)
                                            }
                                            StatusBadge(
                                                label = existing?.deliveryStatus ?: "PENDING",
                                                color = if (existing?.deliveryStatus == DeliveryStatus.COMPLETED.name) PaidEmerald else PendingAmber
                                            )
                                        }
                                        val balanceLine = if (perms.canViewCustomerBalance) {
                                            "Pending Empty: ${customer.pendingEmptyJars} | Bal: ₹${WhatsAppEngine.formatCurrency(customer.currentBalance)}"
                                        } else {
                                            "Pending Empty: ${customer.pendingEmptyJars} | Balance hidden by Admin"
                                        }
                                        Text(balanceLine, style = MaterialTheme.typography.bodySmall, color = WaterBlue)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                            IconButton(onClick = {
                                                openGoogleMaps(context, customer.mapLocationUrl.ifBlank { "${customer.address}, ${customer.area}" })
                                            }) {
                                                Icon(Icons.Default.LocationOn, contentDescription = "Open Maps", tint = WaterBlue)
                                            }
                                            IconButton(onClick = { dialPhone(context, customer.mobile) }) {
                                                Icon(Icons.Default.Call, contentDescription = "Call Customer", tint = PaidEmerald)
                                            }
                                            Button(
                                                onClick = { activeCustomer = customer },
                                                enabled = perms.canDeliveryEntry,
                                                modifier = Modifier.weight(1f).testTag("staff_deliver_${customer.id}")
                                            ) {
                                                Icon(if (existing != null) Icons.Default.CheckCircle else Icons.Default.LocalShipping, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(if (!perms.canDeliveryEntry) "Entry Disabled" else if (existing != null) "Update" else "Log Delivery")
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (perms.canCustomerBooking && bookings.isNotEmpty()) {
                            item {
                                Text("Assigned Online Bookings (${bookings.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            }
                            items(bookings.take(5), key = { it.id.ifBlank { it.bookingNumber } }) { bk ->
                                Card(shape = RoundedCornerShape(14.dp)) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text("${bk.bookingNumber} • ${bk.customerName} (${bk.requiredJars} jars)", fontWeight = FontWeight.SemiBold)
                                        Text("${bk.mobile} • ${bk.address}, ${bk.area} (${bk.preferredTime})", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    BulkDeliveryTabContent(
                        business = business,
                        customers = activeAssignedCustomers,
                        deliveries = deliveries,
                        dateKey = bulkDateKey,
                        onDateKeyChange = { bulkDateKey = it },
                        searchQuery = searchQuery,
                        onSearchQueryChange = { searchQuery = it },
                        isBusy = isBusy,
                        canDeliveryEntry = perms.canDeliveryEntry,
                        canPaymentEntry = perms.canPaymentEntry,
                        canViewBalance = perms.canViewCustomerBalance,
                        canWhatsappMessaging = perms.canWhatsappMessaging,
                        onSubmitBulk = { items, includeFee, onComplete ->
                            val sanitized = if (perms.canPaymentEntry) {
                                items
                            } else {
                                items.map { it.copy(cashCollected = 0.0, onlineCollected = 0.0) }
                            }
                            onRecordBulkDeliveries(bulkDateKey, sanitized, includeFee, onComplete)
                        },
                        onSendSingleWhatsApp = { cust, deliv ->
                            val msg = WhatsAppEngine.buildAutomatedMessage(
                                type = WhatsAppMessageType.DAILY_DELIVERY,
                                business = business,
                                customer = cust,
                                dateKey = bulkDateKey,
                                latestDelivery = deliv
                            )
                            onSendDeliveryWhatsApp(cust, deliv, WhatsAppMessageType.DAILY_DELIVERY, msg)
                        },
                        onRequestMonthlyCard = { cust ->
                            activeCustomer = cust
                        }
                    )
                }

                2 -> {
                    PastDeliveriesTabContent(
                        deliveries = deliveries,
                        customers = assignedCustomers,
                        canWhatsappMessaging = perms.canWhatsappMessaging,
                        onEditDelivery = { cust, _ ->
                            if (perms.canDeliveryEntry) activeCustomer = cust
                        },
                        onSendWhatsApp = { cust, deliv ->
                            val msg = WhatsAppEngine.buildAutomatedMessage(
                                type = WhatsAppMessageType.DAILY_DELIVERY,
                                business = business,
                                customer = cust,
                                dateKey = deliv.dateKey,
                                latestDelivery = deliv
                            )
                            onSendDeliveryWhatsApp(cust, deliv, WhatsAppMessageType.DAILY_DELIVERY, msg)
                        }
                    )
                }

                else -> {
                    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        HeroWaterHeader(
                            title = currentStaff?.name ?: "Delivery Partner",
                            subtitle = "${business.businessName} • Active Route Staff"
                        )
                        Card(shape = RoundedCornerShape(18.dp)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Select Language", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                LanguageSelectorRow(currentLanguage = currentLanguage, onSelect = onSelectLanguage)
                            }
                        }
                        Card(shape = RoundedCornerShape(18.dp)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Admin Granted Permissions", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("Delivery Entry: ${perms.canDeliveryEntry} | Payment Entry: ${perms.canPaymentEntry}", style = MaterialTheme.typography.bodySmall)
                                Text("View Balance: ${perms.canViewCustomerBalance} | WhatsApp: ${perms.canWhatsappMessaging}", style = MaterialTheme.typography.bodySmall)
                                Text("Voice AI: ${perms.canVoiceCommands} | Add Customer: ${perms.canAddCustomer}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }

    activeCustomer?.let { cust ->
        val existing = todayMap[cust.id]
        DeliveryEntryDialog(
            business = business,
            customer = cust,
            dateKey = todayKey,
            existing = existing,
            staff = listOfNotNull(currentStaff),
            onDismiss = { activeCustomer = null },
            onSubmit = { full, empty, cash, online, status, boyId, boyName, sendWa, notes, dType, slot ->
                val finalCash = if (perms.canPaymentEntry) cash else 0.0
                val finalOnline = if (perms.canPaymentEntry) online else 0.0
                val finalWa = perms.canWhatsappMessaging && sendWa
                onRecordDelivery(
                    cust, todayKey, full, empty, finalCash, finalOnline, status,
                    currentStaff?.id ?: boyId, currentStaff?.name ?: boyName,
                    finalWa, notes, dType, slot, existing
                )
                activeCustomer = null
            }
        )
    }

    if (showAddCustomerDialog) {
        var name by remember { mutableStateOf("") }
        var mobile by remember { mutableStateOf("") }
        var area by remember { mutableStateOf(currentStaff?.assignedArea ?: "") }
        var address by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCustomerDialog = false },
            title = { Text("Add Route Customer") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Customer Name *") })
                    OutlinedTextField(value = mobile, onValueChange = { mobile = it }, label = { Text("Mobile *") })
                    OutlinedTextField(value = area, onValueChange = { area = it }, label = { Text("Area *") })
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address *") })
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onQuickAddCustomer(
                            Customer(
                                name = name.trim(),
                                mobile = mobile.trim(),
                                whatsappNumber = mobile.trim(),
                                area = area.trim(),
                                address = address.trim(),
                                pricePerJar = business.defaultJarPrice,
                                assignedDeliveryBoyId = currentStaff?.id ?: "",
                                assignedDeliveryBoyName = currentStaff?.name ?: "",
                                staffUids = listOfNotNull(currentStaff?.staffUid?.takeIf { it.isNotBlank() })
                            )
                        )
                        showAddCustomerDialog = false
                    },
                    enabled = name.isNotBlank() && mobile.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddCustomerDialog = false }) { Text("Cancel") } }
        )
    }
}

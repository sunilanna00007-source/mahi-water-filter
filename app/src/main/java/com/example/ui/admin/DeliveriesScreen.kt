package com.example.ui.admin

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.firebase.MahiRepository
import com.example.data.model.Business
import com.example.data.model.Customer
import com.example.data.model.CustomerStatus
import com.example.data.model.Delivery
import com.example.data.model.DeliveryStatus
import com.example.data.model.DeliveryTimeSlot
import com.example.data.model.DeliveryType
import com.example.data.model.Payment
import com.example.data.model.StaffMember
import com.example.data.model.WhatsAppMessageType
import com.example.localization.LocalStrings
import com.example.services.WhatsAppEngine
import com.example.ui.components.BulkDeliveryTabContent
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MonthlyCardTabContent
import com.example.ui.components.PastDeliveriesTabContent
import com.example.ui.components.StatusBadge
import com.example.ui.theme.AquaCyan
import com.example.ui.theme.CrystalSky
import com.example.ui.theme.PaidEmerald
import com.example.ui.theme.PendingAmber
import com.example.ui.theme.WaterBlue

@Composable
fun DeliveriesScreen(
    business: Business,
    customers: List<Customer>,
    deliveries: List<Delivery>,
    payments: List<Payment>,
    staff: List<StaffMember>,
    selectedBranchId: String,
    isBusy: Boolean,
    preselectedCustomerForDialog: Customer?,
    onClearPreselectedCustomer: () -> Unit,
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
    onSendDeliveryWhatsApp: (Customer, Delivery?, WhatsAppMessageType, String) -> Unit
) {
    val strings = LocalStrings.current
    var deliveryTabIndex by remember(preselectedCustomerForDialog) {
        mutableIntStateOf(if (preselectedCustomerForDialog != null) 0 else 1)
    }
    var dateKey by remember { mutableStateOf(MahiRepository.todayDateKey()) }
    var search by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }
    var monthlyCardCustomer by remember { mutableStateOf<Customer?>(null) }
    var activeDialogCustomer by remember(preselectedCustomerForDialog) {
        mutableStateOf(preselectedCustomerForDialog).also {
            if (preselectedCustomerForDialog != null) onClearPreselectedCustomer()
        }
    }

    val branchActiveCustomers = remember(customers, selectedBranchId) {
        customers.filter { c ->
            c.status == CustomerStatus.ACTIVE.name &&
                (selectedBranchId == "ALL" || c.branchId == selectedBranchId)
        }
    }

    val activeCustomers = remember(branchActiveCustomers, search) {
        branchActiveCustomers.filter { c ->
            search.isBlank() ||
                c.name.contains(search, true) ||
                c.area.contains(search, true) ||
                c.mobile.contains(search) ||
                c.customerCode.contains(search, true)
        }
    }

    val dateDeliveriesMap = remember(deliveries, dateKey) {
        deliveries.filter { it.dateKey == dateKey }.associateBy { it.customerId }
    }

    val filteredRows = remember(activeCustomers, dateDeliveriesMap, statusFilter) {
        activeCustomers.filter { c ->
            val d = dateDeliveriesMap[c.id]
            when (statusFilter) {
                "PENDING" -> d == null || d.deliveryStatus == DeliveryStatus.PENDING.name
                "COMPLETED" -> d?.deliveryStatus == DeliveryStatus.COMPLETED.name
                else -> true
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        val tabTitles = listOf(
            strings.singleDelivery,
            strings.bulkDelivery,
            strings.monthlyCard,
            strings.pastDeliveries
        )
        TabRow(
            selectedTabIndex = deliveryTabIndex,
            containerColor = CrystalSky,
            contentColor = Color.White,
            indicator = { tabPositions ->
                if (deliveryTabIndex < tabPositions.size) {
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[deliveryTabIndex]),
                        height = 3.dp,
                        color = Color.White
                    )
                }
            }
        ) {
            tabTitles.forEachIndexed { idx, title ->
                Tab(
                    selected = deliveryTabIndex == idx,
                    onClick = { deliveryTabIndex = idx },
                    selectedContentColor = Color.White,
                    unselectedContentColor = Color.White.copy(alpha = 0.78f),
                    text = {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (deliveryTabIndex == idx) FontWeight.Bold else FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            maxLines = 2
                        )
                    },
                    modifier = Modifier.testTag("delivery_subtab_$idx")
                )
            }
        }

        when (deliveryTabIndex) {
            0 -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp)
                ) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = dateKey,
                            onValueChange = { dateKey = it },
                            label = { Text("Delivery Date") },
                            singleLine = true,
                            modifier = Modifier.weight(0.45f)
                        )
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            placeholder = { Text("Search route/name...") },
                            singleLine = true,
                            modifier = Modifier.weight(0.55f)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val completedCount = activeCustomers.count { dateDeliveriesMap[it.id]?.deliveryStatus == DeliveryStatus.COMPLETED.name }
                        FilterChip(selected = statusFilter == "ALL", onClick = { statusFilter = "ALL" }, label = { Text("All (${activeCustomers.size})") })
                        FilterChip(selected = statusFilter == "PENDING", onClick = { statusFilter = "PENDING" }, label = { Text("Pending (${activeCustomers.size - completedCount})") })
                        FilterChip(selected = statusFilter == "COMPLETED", onClick = { statusFilter = "COMPLETED" }, label = { Text("Done ($completedCount)") })
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    if (filteredRows.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.Default.LocalShipping,
                            title = "No deliveries in this view",
                            subtitle = "Add active customers first or change the filter."
                        )
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(filteredRows, key = { it.id }) { customer ->
                                val existing = dateDeliveriesMap[customer.id]
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(customer.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                                Text(
                                                    "${customer.area} • ${customer.deliverySchedule} • ₹${WhatsAppEngine.formatCurrency(customer.pricePerJar)}/jar",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (existing != null) {
                                                StatusBadge(
                                                    label = existing.deliveryStatus,
                                                    color = if (existing.deliveryStatus == DeliveryStatus.COMPLETED.name) PaidEmerald else PendingAmber
                                                )
                                            } else {
                                                StatusBadge(label = "PENDING", color = PendingAmber)
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        if (existing != null) {
                                            Text(
                                                text = "Delivered: ${existing.fullJarsDelivered} Full | Empty Returned: ${existing.emptyJarsReturned} | Amt: ₹${WhatsAppEngine.formatCurrency(existing.totalAmount)} | Paid: ₹${WhatsAppEngine.formatCurrency(existing.cashCollected + existing.onlineCollected)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = WaterBlue,
                                                fontWeight = FontWeight.Medium
                                            )
                                        } else {
                                            Text(
                                                text = "Pending Empty Jars: ${customer.pendingEmptyJars} | Outstanding: ₹${WhatsAppEngine.formatCurrency(customer.currentBalance)}",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Button(
                                            onClick = { activeDialogCustomer = customer },
                                            modifier = Modifier.fillMaxWidth().testTag("deliver_btn_${customer.id}")
                                        ) {
                                            Icon(
                                                if (existing != null) Icons.Default.CheckCircle else Icons.Default.LocalShipping,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(if (existing != null) "Update Delivery / Resend WhatsApp" else "Enter Daily Delivery")
                                        }
                                    }
                                }
                            }
                            item { Spacer(modifier = Modifier.height(24.dp)) }
                        }
                    }
                }
            }

            1 -> {
                BulkDeliveryTabContent(
                    business = business,
                    customers = branchActiveCustomers,
                    deliveries = deliveries,
                    dateKey = dateKey,
                    onDateKeyChange = { dateKey = it },
                    searchQuery = search,
                    onSearchQueryChange = { search = it },
                    isBusy = isBusy,
                    canDeliveryEntry = true,
                    canPaymentEntry = true,
                    canViewBalance = true,
                    canWhatsappMessaging = true,
                    onSubmitBulk = { items, includeFee, onComplete ->
                        onRecordBulkDeliveries(dateKey, items, includeFee, onComplete)
                    },
                    onSendSingleWhatsApp = { cust, deliv ->
                        val msg = WhatsAppEngine.buildAutomatedMessage(
                            type = WhatsAppMessageType.DAILY_DELIVERY,
                            business = business,
                            customer = cust,
                            dateKey = dateKey,
                            latestDelivery = deliv
                        )
                        onSendDeliveryWhatsApp(cust, deliv, WhatsAppMessageType.DAILY_DELIVERY, msg)
                    },
                    onRequestMonthlyCard = { cust ->
                        monthlyCardCustomer = cust
                        deliveryTabIndex = 2
                    }
                )
            }

            2 -> {
                MonthlyCardTabContent(
                    business = business,
                    customers = branchActiveCustomers,
                    deliveries = deliveries,
                    payments = payments,
                    preselectedCustomer = monthlyCardCustomer,
                    canViewBalance = true,
                    canWhatsappMessaging = true,
                    onSendMonthlyWhatsApp = { cust, msg ->
                        onSendDeliveryWhatsApp(cust, null, WhatsAppMessageType.MONTHLY_BILL, msg)
                    }
                )
            }

            else -> {
                PastDeliveriesTabContent(
                    deliveries = deliveries,
                    customers = customers,
                    canWhatsappMessaging = true,
                    onEditDelivery = { cust, deliv ->
                        dateKey = deliv.dateKey
                        activeDialogCustomer = cust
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
        }
    }

    activeDialogCustomer?.let { cust ->
        val existing = dateDeliveriesMap[cust.id]
        DeliveryEntryDialog(
            business = business,
            customer = cust,
            dateKey = dateKey,
            existing = existing,
            staff = staff,
            onDismiss = { activeDialogCustomer = null },
            onSubmit = { full, empty, cash, online, status, boyId, boyName, sendWa, notes, dType, timeSlot ->
                onRecordDelivery(
                    cust, dateKey, full, empty, cash, online, status, boyId, boyName, sendWa, notes, dType, timeSlot, existing
                )
                activeDialogCustomer = null
            }
        )
    }
}

@Composable
fun DeliveryEntryDialog(
    business: Business,
    customer: Customer,
    dateKey: String,
    existing: Delivery?,
    staff: List<StaffMember>,
    onDismiss: () -> Unit,
    onSubmit: (
        full: Long,
        empty: Long,
        cash: Double,
        online: Double,
        status: DeliveryStatus,
        boyId: String,
        boyName: String,
        sendWhatsapp: Boolean,
        notes: String,
        deliveryType: DeliveryType,
        timeSlot: String
    ) -> Unit
) {
    var fullJars by remember { mutableLongStateOf(existing?.fullJarsDelivered ?: 1L) }
    var emptyReturned by remember { mutableLongStateOf(existing?.emptyJarsReturned ?: 1L) }
    var cashText by remember { mutableStateOf(WhatsAppEngine.formatCurrency(existing?.cashCollected ?: 0.0)) }
    var onlineText by remember { mutableStateOf(WhatsAppEngine.formatCurrency(existing?.onlineCollected ?: 0.0)) }
    var status by remember {
        mutableStateOf(
            DeliveryStatus.entries.firstOrNull { it.name == existing?.deliveryStatus } ?: DeliveryStatus.COMPLETED
        )
    }
    var deliveryType by remember {
        mutableStateOf(
            DeliveryType.entries.firstOrNull { it.name == existing?.deliveryType } ?: DeliveryType.HOME_DELIVERY
        )
    }
    var timeSlot by remember { mutableStateOf(existing?.deliveryTimeSlot?.ifBlank { DeliveryTimeSlot.MORNING.label } ?: DeliveryTimeSlot.MORNING.label) }
    var sendWhatsapp by remember { mutableStateOf(true) }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    val assignedBoy = staff.firstOrNull { it.id == customer.assignedDeliveryBoyId }
    val boyId = existing?.deliveryBoyId?.ifBlank { assignedBoy?.id ?: "" } ?: assignedBoy?.id ?: ""
    val boyName = existing?.deliveryBoyName?.ifBlank { assignedBoy?.name ?: "Owner" } ?: assignedBoy?.name ?: "Owner"

    val effectiveRate = if (deliveryType == DeliveryType.PLANT_PICKUP) {
        business.plantPickupPrice.takeIf { it > 0.0 } ?: customer.pricePerJar
    } else {
        customer.pricePerJar
    }
    val fee = if (deliveryType == DeliveryType.HOME_DELIVERY && fullJars > 0L) business.homeDeliveryFee else 0.0
    val todayAmount = if (status == DeliveryStatus.SKIPPED) 0.0 else (fullJars * effectiveRate) + fee
    val pendingAfter = (customer.pendingEmptyJars + (fullJars - (existing?.fullJarsDelivered ?: 0L)) - (emptyReturned - (existing?.emptyJarsReturned ?: 0L))).coerceAtLeast(0L)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delivery • ${customer.name}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Date: $dateKey | Rate: ₹${WhatsAppEngine.formatCurrency(effectiveRate)}/jar + Fee ₹${WhatsAppEngine.formatCurrency(fee)}", style = MaterialTheme.typography.bodySmall)

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DeliveryType.entries.forEach { dt ->
                        FilterChip(selected = deliveryType == dt, onClick = { deliveryType = dt }, label = { Text(dt.label) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DeliveryTimeSlot.entries.forEach { ts ->
                        FilterChip(selected = timeSlot == ts.label, onClick = { timeSlot = ts.label }, label = { Text(ts.label) })
                    }
                }

                JarStepperRow(label = "Full Jars Delivered", value = fullJars, onValueChange = { fullJars = it })
                JarStepperRow(label = "Empty Jars Returned", value = emptyReturned, onValueChange = { emptyReturned = it })

                Text(
                    text = "Today's Amount: ₹${WhatsAppEngine.formatCurrency(todayAmount)} | Pending Empty After: $pendingAfter",
                    style = MaterialTheme.typography.labelLarge,
                    color = WaterBlue
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = cashText,
                        onValueChange = { cashText = it },
                        label = { Text("Cash (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = onlineText,
                        onValueChange = { onlineText = it },
                        label = { Text("Online/UPI (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DeliveryStatus.entries.forEach { st ->
                        FilterChip(selected = status == st, onClick = { status = st }, label = { Text(st.name) })
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Send WhatsApp + Original QR", style = MaterialTheme.typography.labelLarge)
                        Text(
                            if (business.upiQrBase64.isNotBlank()) "Original QR attached automatically" else "Upload QR in Settings to attach",
                            style = MaterialTheme.typography.bodySmall,
                            color = AquaCyan
                        )
                    }
                    Switch(checked = sendWhatsapp, onCheckedChange = { sendWhatsapp = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSubmit(
                        fullJars,
                        emptyReturned,
                        cashText.toDoubleOrNull() ?: 0.0,
                        onlineText.toDoubleOrNull() ?: 0.0,
                        status,
                        boyId,
                        boyName,
                        sendWhatsapp,
                        notes,
                        deliveryType,
                        timeSlot
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = if (sendWhatsapp) PaidEmerald else WaterBlue)
            ) {
                if (sendWhatsapp) {
                    Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(if (sendWhatsapp) "Save & WhatsApp" else "Save Delivery")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun JarStepperRow(label: String, value: Long, onValueChange: (Long) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { if (value > 0) onValueChange(value - 1) }) {
                Icon(Icons.Default.Remove, contentDescription = "Decrease $label")
            }
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 14.dp)
            )
            OutlinedButton(onClick = { onValueChange(value + 1) }) {
                Icon(Icons.Default.Add, contentDescription = "Increase $label")
            }
        }
    }
}

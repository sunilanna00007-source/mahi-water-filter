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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import com.example.data.firebase.MahiRepository
import com.example.data.model.Business
import com.example.data.model.Customer
import com.example.data.model.CustomerCategory
import com.example.data.model.CustomerStatus
import com.example.data.model.Delivery
import com.example.data.model.DeliverySchedule
import com.example.data.model.Payment
import com.example.data.model.PaymentVerificationStatus
import com.example.data.model.StaffMember
import com.example.localization.LocalStrings
import com.example.services.PdfAndExcelExporter
import com.example.services.WhatsAppEngine
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusBadge
import com.example.ui.components.dialPhone
import com.example.ui.components.openGoogleMaps
import com.example.ui.theme.AquaCyan
import com.example.ui.theme.DueCoral
import com.example.ui.theme.PaidEmerald
import com.example.ui.theme.WaterBlue

@Composable
fun CustomersScreen(
    business: Business,
    customers: List<Customer>,
    deliveries: List<Delivery>,
    payments: List<Payment>,
    staff: List<StaffMember>,
    selectedBranchId: String,
    openAddDialogImmediately: Boolean,
    onConsumeAddDialogFlag: () -> Unit,
    onSaveCustomer: (Customer) -> Unit,
    onDeleteCustomer: (String) -> Unit,
    onQuickDeliver: (Customer) -> Unit,
    onQuickPayment: (Customer) -> Unit,
    onSendWhatsAppReminder: (Customer) -> Unit
) {
    val strings = LocalStrings.current
    var searchQuery by remember { mutableStateOf("") }
    var filterStatus by remember { mutableStateOf("ALL") }
    var editingCustomer by remember { mutableStateOf<Customer?>(null) }
    var showFormDialog by remember(openAddDialogImmediately) {
        mutableStateOf(openAddDialogImmediately).also {
            if (openAddDialogImmediately) onConsumeAddDialogFlag()
        }
    }
    var cardCustomer by remember { mutableStateOf<Customer?>(null) }

    val filteredCustomers = remember(customers, searchQuery, filterStatus, selectedBranchId) {
        customers.filter { c ->
            val branchOk = selectedBranchId == "ALL" || c.branchId == selectedBranchId
            val statusOk = when (filterStatus) {
                "ACTIVE" -> c.status == CustomerStatus.ACTIVE.name
                "INACTIVE" -> c.status == CustomerStatus.INACTIVE.name
                "DUE" -> c.currentBalance > 0.0
                "EMPTY" -> c.pendingEmptyJars > 0L
                else -> true
            }
            val q = searchQuery.trim().lowercase()
            val queryOk = q.isBlank() ||
                c.name.lowercase().contains(q) ||
                c.mobile.lowercase().contains(q) ||
                c.customerCode.lowercase().contains(q) ||
                c.area.lowercase().contains(q)
            branchOk && statusOk && queryOk
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingCustomer = null
                    showFormDialog = true
                },
                containerColor = WaterBlue,
                modifier = Modifier.testTag("fab_add_customer")
            ) {
                Icon(Icons.Default.Add, contentDescription = strings.addCustomer, tint = MaterialTheme.colorScheme.onPrimary)
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text(strings.searchHint) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("customer_search_input")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("ALL" to "All (${customers.size})", "ACTIVE" to "Active", "DUE" to "Due ₹", "EMPTY" to "Pending Jars", "INACTIVE" to "Inactive").forEach { (k, label) ->
                    FilterChip(
                        selected = filterStatus == k,
                        onClick = { filterStatus = k },
                        label = { Text(label) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))

            if (filteredCustomers.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Default.WaterDrop,
                    title = "No customers match",
                    subtitle = "Tap + to add your first customer for ${business.businessName}."
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredCustomers, key = { it.id }) { customer ->
                        CustomerCardItem(
                            customer = customer,
                            onEdit = {
                                editingCustomer = customer
                                showFormDialog = true
                            },
                            onOpenCard = { cardCustomer = customer },
                            onQuickDeliver = { onQuickDeliver(customer) },
                            onQuickPayment = { onQuickPayment(customer) },
                            onSendWhatsApp = { onSendWhatsAppReminder(customer) }
                        )
                    }
                    item { Spacer(modifier = Modifier.height(80.dp)) }
                }
            }
        }
    }

    if (showFormDialog) {
        CustomerFormDialog(
            initial = editingCustomer,
            defaultPrice = business.defaultJarPrice,
            defaultBranchId = if (selectedBranchId == "ALL") "main" else selectedBranchId,
            staff = staff,
            onDismiss = { showFormDialog = false },
            onSave = {
                onSaveCustomer(it)
                showFormDialog = false
            },
            onDelete = editingCustomer?.let { existing ->
                {
                    onDeleteCustomer(existing.id)
                    showFormDialog = false
                }
            }
        )
    }

    cardCustomer?.let { cust ->
        MonthlyCustomerCardDialog(
            business = business,
            customer = cust,
            deliveries = deliveries.filter { it.customerId == cust.id },
            payments = payments.filter { it.customerId == cust.id },
            onDismiss = { cardCustomer = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomerCardItem(
    customer: Customer,
    onEdit: () -> Unit,
    onOpenCard: () -> Unit,
    onQuickDeliver: () -> Unit,
    onQuickPayment: () -> Unit,
    onSendWhatsApp: () -> Unit
) {
    val context = LocalContext.current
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = customer.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        StatusBadge(
                            label = customer.customerCode,
                            color = WaterBlue
                        )
                    }
                    Text(
                        text = "${customer.area} • ${customer.mobile} • ${customer.category}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = customer.address,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusBadge(
                    label = customer.status,
                    color = if (customer.status == CustomerStatus.ACTIVE.name) PaidEmerald else DueCoral
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Bal: ₹${WhatsAppEngine.formatCurrency(customer.currentBalance)}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (customer.currentBalance > 0.0) DueCoral else PaidEmerald
                )
                Text(
                    text = "Pending Empty: ${customer.pendingEmptyJars} | Rate: ₹${WhatsAppEngine.formatCurrency(customer.pricePerJar)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = AquaCyan,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(onClick = onQuickDeliver) {
                    Icon(Icons.Default.WaterDrop, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Deliver")
                }
                OutlinedButton(onClick = onQuickPayment) {
                    Icon(Icons.Default.Payment, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Pay")
                }
                OutlinedButton(onClick = onOpenCard) {
                    Icon(Icons.Default.Book, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Card")
                }
                IconButton(onClick = onSendWhatsApp) {
                    Icon(Icons.Default.Chat, contentDescription = "Send WhatsApp", tint = PaidEmerald)
                }
                IconButton(onClick = { dialPhone(context, customer.mobile) }) {
                    Icon(Icons.Default.Call, contentDescription = "Call customer", tint = WaterBlue)
                }
                IconButton(onClick = {
                    openGoogleMaps(context, customer.mapLocationUrl.ifBlank { "${customer.address}, ${customer.area}" })
                }) {
                    Icon(Icons.Default.LocationOn, contentDescription = "Open Google Maps", tint = AquaCyan)
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit customer")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerFormDialog(
    initial: Customer?,
    defaultPrice: Double,
    defaultBranchId: String,
    staff: List<StaffMember>,
    onDismiss: () -> Unit,
    onSave: (Customer) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var mobile by remember { mutableStateOf(initial?.mobile ?: "") }
    var whatsapp by remember { mutableStateOf(initial?.whatsappNumber ?: "") }
    var address by remember { mutableStateOf(initial?.address ?: "") }
    var area by remember { mutableStateOf(initial?.area ?: "") }
    var mapUrl by remember { mutableStateOf(initial?.mapLocationUrl ?: "") }
    var customerCode by remember { mutableStateOf(initial?.customerCode ?: "") }
    var category by remember { mutableStateOf(initial?.categoryEnum() ?: CustomerCategory.HOME) }
    var schedule by remember { mutableStateOf(initial?.scheduleEnum() ?: DeliverySchedule.DAILY) }
    var priceText by remember { mutableStateOf(WhatsAppEngine.formatCurrency(initial?.pricePerJar ?: defaultPrice)) }
    var openingBalText by remember { mutableStateOf(WhatsAppEngine.formatCurrency(initial?.openingBalance ?: 0.0)) }
    var pendingEmptyText by remember { mutableStateOf((initial?.pendingEmptyJars ?: 0L).toString()) }
    var customerEmail by remember { mutableStateOf(initial?.customerEmail ?: "") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var isActive by remember { mutableStateOf((initial?.status ?: CustomerStatus.ACTIVE.name) == CustomerStatus.ACTIVE.name) }
    var selectedStaffId by remember { mutableStateOf(initial?.assignedDeliveryBoyId ?: "") }
    var staffMenuOpen by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add New Customer" else "Edit Customer") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Customer Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = mobile, onValueChange = { mobile = it }, label = { Text("Mobile Number *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = whatsapp, onValueChange = { whatsapp = it }, label = { Text("WhatsApp Number (defaults to Mobile)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Complete Address *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = area, onValueChange = { area = it }, label = { Text("Area & Locality *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = mapUrl, onValueChange = { mapUrl = it }, label = { Text("Google Maps URL or Pin") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = customerCode, onValueChange = { customerCode = it }, label = { Text("Customer ID (auto if blank)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                Text("Category", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CustomerCategory.entries.take(3).forEach { cat ->
                        FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat.name) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CustomerCategory.entries.drop(3).forEach { cat ->
                        FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat.name) })
                    }
                }

                Text("Delivery Schedule", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DeliverySchedule.entries.take(3).forEach { sch ->
                        FilterChip(selected = schedule == sch, onClick = { schedule = sch }, label = { Text(sch.name) })
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text("Per-Jar Price (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = openingBalText,
                        onValueChange = { openingBalText = it },
                        label = { Text("Opening Bal (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = pendingEmptyText,
                    onValueChange = { pendingEmptyText = it },
                    label = { Text("Pending Empty Jars") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                if (staff.isNotEmpty()) {
                    val selectedStaff = staff.firstOrNull { it.id == selectedStaffId }
                    ExposedDropdownMenuBox(expanded = staffMenuOpen, onExpandedChange = { staffMenuOpen = it }) {
                        OutlinedTextField(
                            value = selectedStaff?.name ?: "Unassigned",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Assigned Delivery Boy") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = staffMenuOpen) },
                            modifier = Modifier.menuAnchor().fillMaxWidth()
                        )
                        ExposedDropdownMenu(expanded = staffMenuOpen, onDismissRequest = { staffMenuOpen = false }) {
                            DropdownMenuItem(text = { Text("Unassigned") }, onClick = { selectedStaffId = ""; staffMenuOpen = false })
                            staff.forEach { st ->
                                DropdownMenuItem(text = { Text(st.name) }, onClick = { selectedStaffId = st.id; staffMenuOpen = false })
                            }
                        }
                    }
                }

                OutlinedTextField(value = customerEmail, onValueChange = { customerEmail = it }, label = { Text("Customer Google Email (for Portal)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Customer Notes") }, modifier = Modifier.fillMaxWidth())

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Active Customer")
                    Switch(checked = isActive, onCheckedChange = { isActive = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val assignedStaff = staff.firstOrNull { it.id == selectedStaffId }
                    val staffUidList = listOfNotNull(assignedStaff?.staffUid?.takeIf { it.isNotBlank() })
                    onSave(
                        (initial ?: Customer()).copy(
                            branchId = initial?.branchId ?: defaultBranchId,
                            customerCode = customerCode,
                            name = name,
                            mobile = mobile,
                            whatsappNumber = whatsapp.ifBlank { mobile },
                            address = address,
                            area = area,
                            mapLocationUrl = mapUrl,
                            category = category.name,
                            deliverySchedule = schedule.name,
                            pricePerJar = priceText.toDoubleOrNull() ?: defaultPrice,
                            openingBalance = openingBalText.toDoubleOrNull() ?: 0.0,
                            pendingEmptyJars = pendingEmptyText.toLongOrNull() ?: 0L,
                            assignedDeliveryBoyId = selectedStaffId,
                            assignedDeliveryBoyName = assignedStaff?.name ?: "",
                            staffUids = staffUidList,
                            customerEmail = customerEmail,
                            notes = notes,
                            status = if (isActive) CustomerStatus.ACTIVE.name else CustomerStatus.INACTIVE.name
                        )
                    )
                },
                enabled = name.isNotBlank() && mobile.isNotBlank() && address.isNotBlank()
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = DueCoral)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
fun MonthlyCustomerCardDialog(
    business: Business,
    customer: Customer,
    deliveries: List<Delivery>,
    payments: List<Payment>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var monthKey by remember { mutableStateOf(MahiRepository.currentMonthKey()) }

    val monthDeliveries = remember(deliveries, monthKey) {
        deliveries.filter { it.dateKey.startsWith(monthKey) }.sortedBy { it.dateKey }
    }
    val monthPayments = remember(payments, monthKey) {
        payments.filter { it.dateKey.startsWith(monthKey) && it.status == PaymentVerificationStatus.CONFIRMED.name }
            .sortedBy { it.dateKey }
    }

    val totalMonthSales = monthDeliveries.sumOf { it.totalAmount }
    val totalMonthPaid = monthPayments.sumOf { it.amount }
    val closingBalance = customer.currentBalance
    val openingBalance = closingBalance - totalMonthSales + totalMonthPaid
    val allDates = (monthDeliveries.map { it.dateKey } + monthPayments.map { it.dateKey }).distinct().sorted()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Monthly Card • ${customer.name}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = monthKey,
                    onValueChange = { monthKey = it },
                    label = { Text("Month (YYYY-MM)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "Opening: ₹${WhatsAppEngine.formatCurrency(openingBalance)} + Deliveries: ₹${WhatsAppEngine.formatCurrency(totalMonthSales)} - Paid: ₹${WhatsAppEngine.formatCurrency(totalMonthPaid)} = Closing: ₹${WhatsAppEngine.formatCurrency(closingBalance)}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = WaterBlue
                )
                HorizontalDivider()
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Date", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    Text("F/E", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    Text("Amt", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    Text("Paid", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    Text("Bal", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                }
                if (allDates.isEmpty()) {
                    Text("No entries for $monthKey", style = MaterialTheme.typography.bodySmall)
                } else {
                    var running = openingBalance
                    allDates.forEach { dk ->
                        val f = monthDeliveries.filter { it.dateKey == dk }.sumOf { it.fullJarsDelivered }
                        val e = monthDeliveries.filter { it.dateKey == dk }.sumOf { it.emptyJarsReturned }
                        val amt = monthDeliveries.filter { it.dateKey == dk }.sumOf { it.totalAmount }
                        val paid = monthPayments.filter { it.dateKey == dk }.sumOf { it.amount }
                        running += amt - paid
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(dk.takeLast(5), style = MaterialTheme.typography.bodySmall)
                            Text("$f/$e", style = MaterialTheme.typography.bodySmall)
                            Text("₹${WhatsAppEngine.formatCurrency(amt)}", style = MaterialTheme.typography.bodySmall)
                            Text("₹${WhatsAppEngine.formatCurrency(paid)}", style = MaterialTheme.typography.bodySmall)
                            Text("₹${WhatsAppEngine.formatCurrency(running)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val pdf = PdfAndExcelExporter.generateCustomerStatementPdf(
                        context, business, customer, monthKey, monthDeliveries, monthPayments, openingBalance, closingBalance
                    )
                    PdfAndExcelExporter.printPdfFile(context, pdf, "Mahi_Statement_${customer.customerCode}")
                }) {
                    Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Print")
                }
                Button(onClick = {
                    val pdf = PdfAndExcelExporter.generateCustomerStatementPdf(
                        context, business, customer, monthKey, monthDeliveries, monthPayments, openingBalance, closingBalance
                    )
                    PdfAndExcelExporter.shareFile(context, pdf, "application/pdf", "Share Monthly Statement PDF")
                }) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("PDF")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

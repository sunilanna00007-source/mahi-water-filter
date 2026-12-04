package com.example.ui.components

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.firebase.MahiRepository
import com.example.data.model.Business
import com.example.data.model.Customer
import com.example.data.model.CustomerStatus
import com.example.data.model.Delivery
import com.example.data.model.DeliveryStatus
import com.example.data.model.DeliveryTimeSlot
import com.example.data.model.DeliveryType
import com.example.data.model.Payment
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentVerificationStatus
import com.example.localization.LocalStrings
import com.example.services.WhatsAppEngine
import com.example.ui.theme.AquaCyan
import com.example.ui.theme.CrystalSky
import com.example.ui.theme.DueCoral
import com.example.ui.theme.PaidEmerald
import com.example.ui.theme.PendingAmber
import com.example.ui.theme.SoftBlueVariant
import com.example.ui.theme.WaterBlue
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

enum class BulkSortMode(val label: String) {
    NAME_ASC("Name (A-Z)"),
    NEW_FIRST("New Delivery First"),
    AREA_WISE("Area Wise"),
    UNBALANCE_DESC("Highest Unbalance Jars"),
    BALANCE_DESC("Highest Balance Due")
}

enum class BulkStatusFilter(val label: String) {
    ALL("All"),
    NEW_ONLY("New Delivery"),
    DELIVERED_ONLY("Product Delivered"),
    MODIFIED_ONLY("Unsaved Changes")
}

data class BulkDeliveryDraft(
    val customerId: String,
    val deliveredJars: Long,
    val emptyReturned: Long,
    val receivedRupeesText: String,
    val paymentMethod: PaymentMethod = PaymentMethod.CASH,
    val isExpanded: Boolean = true
)

private fun formatAmountForInput(amount: Double): String {
    if (amount <= 0.0) return "0"
    return if (amount % 1.0 == 0.0) amount.toLong().toString() else String.format(Locale.US, "%.2f", amount)
}

private fun formatFriendlyDate(dateKey: String, updatedAt: Timestamp? = null): String {
    return try {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val parsed = parser.parse(dateKey) ?: return dateKey
        val dateStr = SimpleDateFormat("dd MMM, yyyy", Locale.US).format(parsed)
        if (updatedAt != null) {
            val timeStr = SimpleDateFormat("hh:mm a", Locale.US).format(updatedAt.toDate())
            "$dateStr $timeStr"
        } else {
            dateStr
        }
    } catch (_: Exception) {
        dateKey
    }
}

private fun shiftDateKey(dateKey: String, deltaDays: Int): String {
    return try {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance()
        cal.time = sdf.parse(dateKey) ?: return MahiRepository.todayDateKey()
        cal.add(Calendar.DAY_OF_MONTH, deltaDays)
        sdf.format(cal.time)
    } catch (_: Exception) {
        MahiRepository.todayDateKey()
    }
}

private fun shiftMonthKey(monthKey: String, deltaMonths: Int): String {
    return try {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.US)
        val cal = Calendar.getInstance()
        cal.time = sdf.parse(monthKey) ?: return MahiRepository.currentMonthKey()
        cal.add(Calendar.MONTH, deltaMonths)
        sdf.format(cal.time)
    } catch (_: Exception) {
        MahiRepository.currentMonthKey()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BulkDeliveryTabContent(
    business: Business,
    customers: List<Customer>,
    deliveries: List<Delivery>,
    dateKey: String,
    onDateKeyChange: (String) -> Unit,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    isBusy: Boolean,
    canDeliveryEntry: Boolean,
    canPaymentEntry: Boolean,
    canViewBalance: Boolean,
    canWhatsappMessaging: Boolean,
    onSubmitBulk: (
        items: List<MahiRepository.BulkDeliveryItemInput>,
        includeDeliveryFee: Boolean,
        onComplete: () -> Unit
    ) -> Unit,
    onSendSingleWhatsApp: (Customer, Delivery?) -> Unit,
    onRequestMonthlyCard: (Customer) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalStrings.current

    var sortMode by remember { mutableStateOf(BulkSortMode.NAME_ASC) }
    var statusFilter by remember { mutableStateOf(BulkStatusFilter.ALL) }
    var areaFilter by remember { mutableStateOf("ALL") }
    var showSortMenu by remember { mutableStateOf(false) }
    var showFilterMenu by remember { mutableStateOf(false) }
    var showDateDialog by remember { mutableStateOf(false) }
    var showShareDialog by remember { mutableStateOf(false) }
    var includeDeliveryFee by remember { mutableStateOf(false) }

    val drafts = remember(dateKey) { mutableStateMapOf<String, BulkDeliveryDraft>() }

    val dateDeliveriesMap = remember(deliveries, dateKey) {
        deliveries.filter { it.dateKey == dateKey }.associateBy { it.customerId }
    }

    val areas = remember(customers) {
        customers.mapNotNull { it.area.trim().takeIf { a -> a.isNotBlank() } }.distinct().sorted()
    }

    fun initialDraftFor(customer: Customer): BulkDeliveryDraft {
        val existing = dateDeliveriesMap[customer.id]
        val initFull = existing?.fullJarsDelivered ?: 0L
        val initEmpty = existing?.emptyJarsReturned ?: 0L
        val initCash = existing?.cashCollected ?: 0.0
        val initOnline = existing?.onlineCollected ?: 0.0
        val initRupees = initCash + initOnline
        val initMethod = if (initOnline > initCash) PaymentMethod.UPI else PaymentMethod.CASH
        return BulkDeliveryDraft(
            customerId = customer.id,
            deliveredJars = initFull,
            emptyReturned = initEmpty,
            receivedRupeesText = formatAmountForInput(initRupees),
            paymentMethod = initMethod,
            isExpanded = true
        )
    }

    fun isRowModified(customer: Customer, draft: BulkDeliveryDraft): Boolean {
        val existing = dateDeliveriesMap[customer.id]
        val initFull = existing?.fullJarsDelivered ?: 0L
        val initEmpty = existing?.emptyJarsReturned ?: 0L
        val initCash = existing?.cashCollected ?: 0.0
        val initOnline = existing?.onlineCollected ?: 0.0
        val initRupees = initCash + initOnline
        val initMethod = if (initOnline > initCash) PaymentMethod.UPI else PaymentMethod.CASH
        val curRupees = draft.receivedRupeesText.toDoubleOrNull() ?: 0.0
        return draft.deliveredJars != initFull ||
            draft.emptyReturned != initEmpty ||
            abs(curRupees - initRupees) > 0.009 ||
            (existing != null && curRupees > 0.0 && draft.paymentMethod != initMethod)
    }

    val modifiedCustomers = remember(customers, dateDeliveriesMap, drafts.toMap()) {
        customers.mapNotNull { cust ->
            val d = drafts[cust.id] ?: return@mapNotNull null
            if (isRowModified(cust, d)) cust to d else null
        }
    }

    val filteredAndSortedCustomers = remember(
        customers,
        dateDeliveriesMap,
        searchQuery,
        sortMode,
        statusFilter,
        areaFilter,
        drafts.toMap()
    ) {
        val q = searchQuery.trim().lowercase(Locale.US)
        val filtered = customers.filter { c ->
            val matchesSearch = q.isBlank() ||
                c.name.lowercase(Locale.US).contains(q) ||
                c.mobile.contains(q) ||
                c.area.lowercase(Locale.US).contains(q) ||
                c.customerCode.lowercase(Locale.US).contains(q)
            val matchesArea = areaFilter == "ALL" || c.area.equals(areaFilter, ignoreCase = true)
            val existing = dateDeliveriesMap[c.id]
            val draft = drafts[c.id]
            val matchesStatus = when (statusFilter) {
                BulkStatusFilter.ALL -> true
                BulkStatusFilter.NEW_ONLY -> existing == null
                BulkStatusFilter.DELIVERED_ONLY -> existing != null
                BulkStatusFilter.MODIFIED_ONLY -> draft != null && isRowModified(c, draft)
            }
            matchesSearch && matchesArea && matchesStatus
        }

        when (sortMode) {
            BulkSortMode.NAME_ASC -> filtered.sortedBy { it.name.lowercase(Locale.US) }
            BulkSortMode.NEW_FIRST -> filtered.sortedWith(
                compareBy<Customer> { dateDeliveriesMap[it.id] != null }.thenBy { it.name.lowercase(Locale.US) }
            )
            BulkSortMode.AREA_WISE -> filtered.sortedWith(
                compareBy<Customer> { it.area.lowercase(Locale.US) }.thenBy { it.name.lowercase(Locale.US) }
            )
            BulkSortMode.UNBALANCE_DESC -> filtered.sortedByDescending { it.pendingEmptyJars }
            BulkSortMode.BALANCE_DESC -> filtered.sortedByDescending { it.currentBalance }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Search, Date, Sort & Filter Toolbar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchQueryChange,
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotBlank()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    placeholder = { Text(strings.searchHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("bulk_search_input")
                )

                Box {
                    IconButton(
                        onClick = { showSortMenu = true },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(WaterBlue.copy(alpha = 0.1f))
                            .testTag("bulk_sort_btn")
                    ) {
                        Icon(Icons.Default.SwapVert, contentDescription = "Sort Customers", tint = WaterBlue)
                    }
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                        BulkSortMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        mode.label,
                                        fontWeight = if (sortMode == mode) FontWeight.Bold else FontWeight.Normal,
                                        color = if (sortMode == mode) WaterBlue else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                onClick = {
                                    sortMode = mode
                                    showSortMenu = false
                                }
                            )
                        }
                    }
                }

                Box {
                    IconButton(
                        onClick = { showFilterMenu = true },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (statusFilter != BulkStatusFilter.ALL || areaFilter != "ALL") {
                                    WaterBlue
                                } else {
                                    WaterBlue.copy(alpha = 0.1f)
                                }
                            )
                            .testTag("bulk_filter_btn")
                    ) {
                        Icon(
                            Icons.Default.Tune,
                            contentDescription = "Filter Customers",
                            tint = if (statusFilter != BulkStatusFilter.ALL || areaFilter != "ALL") Color.White else WaterBlue
                        )
                    }
                    DropdownMenu(expanded = showFilterMenu, onDismissRequest = { showFilterMenu = false }) {
                        BulkStatusFilter.entries.forEach { st ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        st.label,
                                        fontWeight = if (statusFilter == st) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                onClick = {
                                    statusFilter = st
                                    showFilterMenu = false
                                }
                            )
                        }
                        if (areas.isNotEmpty()) {
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("All Areas", fontWeight = if (areaFilter == "ALL") FontWeight.Bold else FontWeight.Normal) },
                                onClick = { areaFilter = "ALL"; showFilterMenu = false }
                            )
                            areas.forEach { areaName ->
                                DropdownMenuItem(
                                    text = { Text("Area: $areaName", fontWeight = if (areaFilter == areaName) FontWeight.Bold else FontWeight.Normal) },
                                    onClick = { areaFilter = areaName; showFilterMenu = false }
                                )
                            }
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilterChip(
                    selected = true,
                    onClick = { showDateDialog = true },
                    leadingIcon = { Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text(dateKey) },
                    modifier = Modifier.testTag("bulk_date_chip")
                )
                val deliveredTodayCount = customers.count { dateDeliveriesMap[it.id] != null }
                FilterChip(
                    selected = statusFilter == BulkStatusFilter.DELIVERED_ONLY,
                    onClick = {
                        statusFilter = if (statusFilter == BulkStatusFilter.DELIVERED_ONLY) {
                            BulkStatusFilter.ALL
                        } else {
                            BulkStatusFilter.DELIVERED_ONLY
                        }
                    },
                    label = { Text("Delivered ($deliveredTodayCount)") }
                )
                FilterChip(
                    selected = statusFilter == BulkStatusFilter.NEW_ONLY,
                    onClick = {
                        statusFilter = if (statusFilter == BulkStatusFilter.NEW_ONLY) {
                            BulkStatusFilter.ALL
                        } else {
                            BulkStatusFilter.NEW_ONLY
                        }
                    },
                    label = { Text("New (${customers.size - deliveredTodayCount})") }
                )
                if (business.homeDeliveryFee > 0.0) {
                    FilterChip(
                        selected = includeDeliveryFee,
                        onClick = { includeDeliveryFee = !includeDeliveryFee },
                        label = { Text("+Fee ₹${WhatsAppEngine.formatCurrency(business.homeDeliveryFee)}") }
                    )
                }
            }
        }

        // Scrollable Customer Bulk Delivery List
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (filteredAndSortedCustomers.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Default.LocalShipping,
                    title = "No matching customers",
                    subtitle = "Clear search/filters or add active customers first."
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredAndSortedCustomers, key = { it.id }) { customer ->
                        val existing = dateDeliveriesMap[customer.id]
                        val currentDraft = drafts[customer.id] ?: initialDraftFor(customer)
                        val modified = isRowModified(customer, currentDraft)

                        BulkCustomerDeliveryCard(
                            business = business,
                            customer = customer,
                            dateKey = dateKey,
                            existing = existing,
                            draft = currentDraft,
                            isModified = modified,
                            includeDeliveryFee = includeDeliveryFee,
                            canDeliveryEntry = canDeliveryEntry,
                            canPaymentEntry = canPaymentEntry,
                            canViewBalance = canViewBalance,
                            canWhatsappMessaging = canWhatsappMessaging,
                            onDraftChange = { updated ->
                                drafts[customer.id] = updated
                            },
                            onResetRow = {
                                drafts.remove(customer.id)
                            },
                            onCall = { dialPhone(context, customer.mobile) },
                            onMaps = {
                                openGoogleMaps(
                                    context,
                                    customer.mapLocationUrl.ifBlank { "${customer.address}, ${customer.area}" }
                                )
                            },
                            onSendWhatsApp = { onSendSingleWhatsApp(customer, existing) },
                            onViewMonthlyCard = { onRequestMonthlyCard(customer) }
                        )
                    }
                    item { Spacer(modifier = Modifier.height(8.dp)) }
                }
            }
        }

        // Sticky Bottom Action Bar: Reset | Submit | Share
        Surface(
            tonalElevation = 8.dp,
            shadowElevation = 10.dp,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { drafts.clear() },
                    enabled = modifiedCustomers.isNotEmpty() && !isBusy,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        1.5.dp,
                        if (modifiedCustomers.isNotEmpty()) CrystalSky else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("bulk_reset_btn")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.resetLabel, maxLines = 1, fontWeight = FontWeight.SemiBold)
                }

                Button(
                    onClick = {
                        val itemsToSave = modifiedCustomers.map { (cust, draft) ->
                            val existing = dateDeliveriesMap[cust.id]
                            val rupees = (draft.receivedRupeesText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
                            val cashAmt = if (draft.paymentMethod == PaymentMethod.CASH) rupees else 0.0
                            val onlineAmt = if (draft.paymentMethod != PaymentMethod.CASH) rupees else 0.0
                            MahiRepository.BulkDeliveryItemInput(
                                customer = cust,
                                fullJarsDelivered = draft.deliveredJars,
                                emptyJarsReturned = draft.emptyReturned,
                                cashCollected = cashAmt,
                                onlineCollected = onlineAmt,
                                deliveryType = DeliveryType.HOME_DELIVERY,
                                deliveryTimeSlot = existing?.deliveryTimeSlot ?: DeliveryTimeSlot.MORNING.label,
                                existingDelivery = existing
                            )
                        }
                        onSubmitBulk(itemsToSave, includeDeliveryFee) {
                            drafts.clear()
                        }
                    },
                    enabled = canDeliveryEntry && modifiedCustomers.isNotEmpty() && !isBusy,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (modifiedCustomers.isNotEmpty()) WaterBlue else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (modifiedCustomers.isNotEmpty()) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier
                        .weight(1.25f)
                        .height(48.dp)
                        .testTag("bulk_submit_btn")
                ) {
                    val label = if (modifiedCustomers.isNotEmpty()) {
                        "${strings.submitLabel} (${modifiedCustomers.size})"
                    } else {
                        strings.submitLabel
                    }
                    Text(label, maxLines = 1, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = { showShareDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AquaCyan, contentColor = Color.White),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("bulk_share_btn")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.shareLabel, maxLines = 1, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showDateDialog) {
        var tempDate by remember(dateKey) { mutableStateOf(dateKey) }
        val today = remember { MahiRepository.todayDateKey() }
        val yesterday = remember(today) { shiftDateKey(today, -1) }
        AlertDialog(
            onDismissRequest = { showDateDialog = false },
            title = { Text("Select Delivery Date") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = tempDate == today,
                            onClick = { tempDate = today },
                            label = { Text("Today") }
                        )
                        FilterChip(
                            selected = tempDate == yesterday,
                            onClick = { tempDate = yesterday },
                            label = { Text("Yesterday") }
                        )
                    }
                    OutlinedTextField(
                        value = tempDate,
                        onValueChange = { tempDate = it },
                        label = { Text("Date (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (tempDate.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) {
                            onDateKeyChange(tempDate)
                        }
                        showDateDialog = false
                    }
                ) { Text("Apply") }
            },
            dismissButton = { TextButton(onClick = { showDateDialog = false }) { Text("Cancel") } }
        )
    }

    if (showShareDialog) {
        val todayDeliveries = dateDeliveriesMap.values.toList().sortedBy { it.customerName }
        val totalJars = todayDeliveries.sumOf { it.fullJarsDelivered }
        val totalEmpty = todayDeliveries.sumOf { it.emptyJarsReturned }
        val totalRupees = todayDeliveries.sumOf { it.cashCollected + it.onlineCollected }

        AlertDialog(
            onDismissRequest = { showShareDialog = false },
            title = { Text("Share Bulk Delivery Report") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        color = WaterBlue.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Date: $dateKey", fontWeight = FontWeight.Bold)
                            Text(
                                "Delivered: ${todayDeliveries.size} customers • $totalJars Full Jars • $totalEmpty Empty Jars",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                "Received Rupees: ₹${WhatsAppEngine.formatCurrency(totalRupees)}",
                                style = MaterialTheme.typography.labelLarge,
                                color = PaidEmerald,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Button(
                        onClick = {
                            val lines = buildString {
                                appendLine("*${business.businessName} - Daily Bulk Delivery ($dateKey)*")
                                appendLine("Customers Delivered: ${todayDeliveries.size}")
                                appendLine("Total Jars Delivered: $totalJars | Empty Returned: $totalEmpty")
                                appendLine("Total Received Rupees: ₹${WhatsAppEngine.formatCurrency(totalRupees)}")
                                appendLine("----------------")
                                todayDeliveries.take(40).forEachIndexed { idx, d ->
                                    val paid = d.cashCollected + d.onlineCollected
                                    appendLine("${idx + 1}. ${d.customerName}: ${d.fullJarsDelivered} Jar, ${d.emptyJarsReturned} Empty, Paid ₹${WhatsAppEngine.formatCurrency(paid)}")
                                }
                            }
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, lines)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share Daily Delivery Summary"))
                            showShareDialog = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Share Route Summary (WhatsApp / Text)")
                    }

                    if (canWhatsappMessaging && todayDeliveries.isNotEmpty()) {
                        HorizontalDivider()
                        Text("Send Customer Bill + QR (${todayDeliveries.size})", style = MaterialTheme.typography.labelLarge)
                        LazyColumn(modifier = Modifier.height(180.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(todayDeliveries, key = { it.id }) { d ->
                                val cust = customers.firstOrNull { it.id == d.customerId }
                                if (cust != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(cust.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${d.fullJarsDelivered} jars • Paid ₹${WhatsAppEngine.formatCurrency(d.cashCollected + d.onlineCollected)}", style = MaterialTheme.typography.labelSmall)
                                        }
                                        TextButton(onClick = { onSendSingleWhatsApp(cust, d) }) {
                                            Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(16.dp), tint = PaidEmerald)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Send", color = PaidEmerald)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showShareDialog = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun BulkCustomerDeliveryCard(
    business: Business,
    customer: Customer,
    dateKey: String,
    existing: Delivery?,
    draft: BulkDeliveryDraft,
    isModified: Boolean,
    includeDeliveryFee: Boolean,
    canDeliveryEntry: Boolean,
    canPaymentEntry: Boolean,
    canViewBalance: Boolean,
    canWhatsappMessaging: Boolean,
    onDraftChange: (BulkDeliveryDraft) -> Unit,
    onResetRow: () -> Unit,
    onCall: () -> Unit,
    onMaps: () -> Unit,
    onSendWhatsApp: () -> Unit,
    onViewMonthlyCard: () -> Unit
) {
    val strings = LocalStrings.current
    var menuExpanded by remember { mutableStateOf(false) }

    val isDelivered = existing != null
    val cardBg = when {
        isModified -> MaterialTheme.colorScheme.surface
        isDelivered -> SoftBlueVariant.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.surface
    }
    val borderColor = when {
        isModified -> WaterBlue
        isDelivered -> MaterialTheme.colorScheme.outlineVariant
        else -> DueCoral.copy(alpha = 0.45f)
    }
    val borderWidth = if (isModified) 2.dp else 1.dp

    val effectiveRate = customer.pricePerJar.coerceAtLeast(0.0)
    val feeApplied = if (includeDeliveryFee && draft.deliveredJars > 0L) business.homeDeliveryFee else 0.0
    val productCost = (draft.deliveredJars * effectiveRate) + feeApplied
    val receivedRupees = (draft.receivedRupeesText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)

    val prevFull = existing?.fullJarsDelivered ?: 0L
    val prevEmpty = existing?.emptyJarsReturned ?: 0L
    val prevTotal = existing?.totalAmount ?: 0.0
    val prevPaid = (existing?.cashCollected ?: 0.0) + (existing?.onlineCollected ?: 0.0)

    val previewPendingEmpty = (customer.pendingEmptyJars + (draft.deliveredJars - prevFull) - (draft.emptyReturned - prevEmpty)).coerceAtLeast(0L)
    val previewBalanceAfter = customer.currentBalance + ((productCost - receivedRupees) - (prevTotal - prevPaid))

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(borderWidth, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isModified) 4.dp else 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bulk_card_${customer.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Card Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onDraftChange(draft.copy(isExpanded = !draft.isExpanded)) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(46.dp)) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(CrystalSky.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Person, contentDescription = null, tint = WaterBlue, modifier = Modifier.size(24.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .align(Alignment.BottomEnd)
                            .clip(CircleShape)
                            .background(if (isDelivered) PaidEmerald else DueCoral)
                            .border(1.5.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (isDelivered) Icons.Default.Check else Icons.Default.Schedule,
                            contentDescription = if (isDelivered) strings.productDelivered else strings.newDelivery,
                            tint = Color.White,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = if (isDelivered) strings.productDelivered else strings.newDelivery,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isDelivered) CrystalSky else PaidEmerald
                        )
                        if (isModified) {
                            Surface(color = WaterBlue.copy(alpha = 0.14f), shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    "Edited",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WaterBlue,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = customer.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(customer.mobile)
                            if (customer.area.isNotBlank()) append(" • ${customer.area}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = { onDraftChange(draft.copy(isExpanded = !draft.isExpanded)) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        if (draft.isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (draft.isExpanded) "Collapse" else "Expand"
                    )
                }

                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More Options")
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        if (canPaymentEntry && productCost > 0.0) {
                            DropdownMenuItem(
                                text = { Text("Fill Exact Bill (₹${WhatsAppEngine.formatCurrency(productCost)})") },
                                onClick = {
                                    onDraftChange(draft.copy(receivedRupeesText = formatAmountForInput(productCost)))
                                    menuExpanded = false
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("Call ${customer.mobile}") },
                            leadingIcon = { Icon(Icons.Default.Call, contentDescription = null) },
                            onClick = { onCall(); menuExpanded = false }
                        )
                        DropdownMenuItem(
                            text = { Text("Open Maps") },
                            leadingIcon = { Icon(Icons.Default.LocationOn, contentDescription = null) },
                            onClick = { onMaps(); menuExpanded = false }
                        )
                        if (canWhatsappMessaging) {
                            DropdownMenuItem(
                                text = { Text("Send WhatsApp + QR") },
                                leadingIcon = { Icon(Icons.Default.Chat, contentDescription = null, tint = PaidEmerald) },
                                onClick = { onSendWhatsApp(); menuExpanded = false }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text("View Monthly Card") },
                            leadingIcon = { Icon(Icons.Default.ReceiptLong, contentDescription = null) },
                            onClick = { onViewMonthlyCard(); menuExpanded = false }
                        )
                        if (isModified) {
                            DropdownMenuItem(
                                text = { Text("Reset Row") },
                                leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) },
                                onClick = { onResetRow(); menuExpanded = false }
                            )
                        }
                    }
                }
            }

            // Expanded Delivery + Payment Columns
            AnimatedVisibility(visible = draft.isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (existing != null) {
                            "You already created transaction for ${formatFriendlyDate(dateKey, existing.updatedAt)}, you can update if you want."
                        } else {
                            "Create transaction for ${formatFriendlyDate(dateKey)}."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Product Info Summary Strip
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.waterJarProduct,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (previewPendingEmpty != customer.pendingEmptyJars) {
                                        "${strings.unbalanceJar}: ${customer.pendingEmptyJars} → $previewPendingEmpty"
                                    } else {
                                        "${strings.unbalanceJar}: ${customer.pendingEmptyJars}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (previewPendingEmpty > 0) PendingAmber else PaidEmerald,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Surface(
                                color = WaterBlue.copy(alpha = 0.12f),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "Rate: ₹${WhatsAppEngine.formatCurrency(effectiveRate)}/-",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = WaterBlue,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    // Column 1: Delivered (Jars)
                    BulkIntStepperRow(
                        label = strings.deliveredLabel,
                        value = draft.deliveredJars,
                        enabled = canDeliveryEntry,
                        testTagPrefix = "bulk_delivered_${customer.id}",
                        onValueChange = { newVal ->
                            onDraftChange(draft.copy(deliveredJars = newVal.coerceAtLeast(0L)))
                        }
                    )

                    // Column 2: Received (Empty Jars)
                    BulkIntStepperRow(
                        label = strings.receivedJarsLabel,
                        value = draft.emptyReturned,
                        enabled = canDeliveryEntry,
                        testTagPrefix = "bulk_empty_${customer.id}",
                        onValueChange = { newVal ->
                            onDraftChange(draft.copy(emptyReturned = newVal.coerceAtLeast(0L)))
                        }
                    )

                    // Column 3: Received Rupees (₹) — Requested Extra Column!
                    BulkRupeesStepperRow(
                        label = strings.receivedRupeesLabel,
                        amountText = draft.receivedRupeesText,
                        paymentMethod = draft.paymentMethod,
                        stepAmount = effectiveRate.takeIf { it > 0.0 } ?: 10.0,
                        billAmount = productCost,
                        enabled = canDeliveryEntry && canPaymentEntry,
                        testTagPrefix = "bulk_rupees_${customer.id}",
                        onAmountTextChange = { text ->
                            val clean = text.filter { it.isDigit() || it == '.' }
                            onDraftChange(draft.copy(receivedRupeesText = clean))
                        },
                        onMethodChange = { method ->
                            onDraftChange(draft.copy(paymentMethod = method))
                        }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // Product Cost + Balance Footer
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${strings.productCostLabel} (₹${WhatsAppEngine.formatCurrency(effectiveRate)} × ${draft.deliveredJars}) = ₹${WhatsAppEngine.formatCurrency(productCost)}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (feeApplied > 0.0) {
                                Text(
                                    text = "Includes Delivery Fee ₹${WhatsAppEngine.formatCurrency(feeApplied)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (canViewBalance) {
                            Text(
                                text = "Due: ₹${WhatsAppEngine.formatCurrency(previewBalanceAfter)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (previewBalanceAfter > 0.0) DueCoral else PaidEmerald
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BulkIntStepperRow(
    label: String,
    value: Long,
    enabled: Boolean,
    testTagPrefix: String,
    onValueChange: (Long) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StepperSquareButton(
                isAdd = false,
                enabled = enabled && value > 0L,
                contentDescription = "Decrease $label",
                tag = "${testTagPrefix}_minus",
                onClick = { onValueChange((value - 1L).coerceAtLeast(0L)) }
            )
            StepperValueInput(
                valueText = value.toString(),
                enabled = enabled,
                keyboardType = KeyboardType.Number,
                tag = "${testTagPrefix}_input",
                onValueTextChange = { raw ->
                    val parsed = raw.filter { it.isDigit() }.take(4).toLongOrNull() ?: 0L
                    onValueChange(parsed)
                }
            )
            StepperSquareButton(
                isAdd = true,
                enabled = enabled,
                contentDescription = "Increase $label",
                tag = "${testTagPrefix}_plus",
                onClick = { onValueChange(value + 1L) }
            )
        }
    }
}

@Composable
private fun BulkRupeesStepperRow(
    label: String,
    amountText: String,
    paymentMethod: PaymentMethod,
    stepAmount: Double,
    billAmount: Double,
    enabled: Boolean,
    testTagPrefix: String,
    onAmountTextChange: (String) -> Unit,
    onMethodChange: (PaymentMethod) -> Unit
) {
    val currentVal = amountText.toDoubleOrNull() ?: 0.0
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = PaidEmerald
                )
                if (enabled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 2.dp)) {
                        CompactModeChip(
                            label = "Cash",
                            selected = paymentMethod == PaymentMethod.CASH,
                            onClick = { onMethodChange(PaymentMethod.CASH) }
                        )
                        CompactModeChip(
                            label = "UPI",
                            selected = paymentMethod == PaymentMethod.UPI,
                            onClick = { onMethodChange(PaymentMethod.UPI) }
                        )
                        if (billAmount > 0.0 && abs(currentVal - billAmount) > 0.01) {
                            CompactModeChip(
                                label = "=₹${WhatsAppEngine.formatCurrency(billAmount)}",
                                selected = false,
                                accentColor = PaidEmerald,
                                onClick = { onAmountTextChange(formatAmountForInput(billAmount)) }
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Disabled by Admin",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StepperSquareButton(
                    isAdd = false,
                    enabled = enabled && currentVal > 0.0,
                    contentDescription = "Decrease $label",
                    tag = "${testTagPrefix}_minus",
                    accentColor = PaidEmerald,
                    onClick = {
                        val next = (currentVal - stepAmount).coerceAtLeast(0.0)
                        onAmountTextChange(formatAmountForInput(next))
                    }
                )
                StepperValueInput(
                    valueText = amountText,
                    enabled = enabled,
                    keyboardType = KeyboardType.Decimal,
                    tag = "${testTagPrefix}_input",
                    onValueTextChange = { raw ->
                        onAmountTextChange(raw.take(8))
                    }
                )
                StepperSquareButton(
                    isAdd = true,
                    enabled = enabled,
                    contentDescription = "Increase $label",
                    tag = "${testTagPrefix}_plus",
                    accentColor = PaidEmerald,
                    onClick = {
                        val next = currentVal + stepAmount
                        onAmountTextChange(formatAmountForInput(next))
                    }
                )
            }
        }
    }
}

@Composable
private fun CompactModeChip(
    label: String,
    selected: Boolean,
    accentColor: Color = WaterBlue,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (selected) accentColor else accentColor.copy(alpha = 0.1f),
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color.White else accentColor,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun StepperSquareButton(
    isAdd: Boolean,
    enabled: Boolean,
    contentDescription: String,
    tag: String,
    accentColor: Color = CrystalSky,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (enabled) accentColor else MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .size(48.dp)
            .padding(2.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isAdd) Icons.Default.Add else Icons.Default.Remove,
                contentDescription = contentDescription,
                tint = if (enabled) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun StepperValueInput(
    valueText: String,
    enabled: Boolean,
    keyboardType: KeyboardType,
    tag: String,
    onValueTextChange: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier
            .widthIn(min = 56.dp, max = 68.dp)
            .height(44.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
            BasicTextField(
                value = valueText,
                onValueChange = onValueTextChange,
                enabled = enabled,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                textStyle = TextStyle(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                ),
                cursorBrush = SolidColor(WaterBlue),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(tag)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MonthlyCardTabContent(
    business: Business,
    customers: List<Customer>,
    deliveries: List<Delivery>,
    payments: List<Payment>,
    preselectedCustomer: Customer? = null,
    canViewBalance: Boolean = true,
    canWhatsappMessaging: Boolean = true,
    onSendMonthlyWhatsApp: (Customer, String) -> Unit
) {
    val activeCustomers = remember(customers) {
        customers.filter { it.status == CustomerStatus.ACTIVE.name }.sortedBy { it.name.lowercase(Locale.US) }
    }
    var search by remember { mutableStateOf("") }
    var monthKey by remember { mutableStateOf(MahiRepository.currentMonthKey()) }
    var selectedCustomer by remember(preselectedCustomer, activeCustomers) {
        mutableStateOf(preselectedCustomer ?: activeCustomers.firstOrNull())
    }

    val matchingCustomers = remember(activeCustomers, search) {
        val q = search.trim().lowercase(Locale.US)
        if (q.isBlank()) activeCustomers
        else activeCustomers.filter {
            it.name.lowercase(Locale.US).contains(q) || it.mobile.contains(q) || it.area.lowercase(Locale.US).contains(q)
        }
    }

    val target = selectedCustomer ?: matchingCustomers.firstOrNull()
    val monthDeliveries = remember(deliveries, target?.id, monthKey) {
        if (target == null) emptyList()
        else deliveries.filter { it.customerId == target.id && it.dateKey.startsWith(monthKey) }
            .sortedByDescending { it.dateKey }
    }
    val monthPayments = remember(payments, target?.id, monthKey) {
        if (target == null) emptyList()
        else payments.filter {
            it.customerId == target.id &&
                it.dateKey.startsWith(monthKey) &&
                it.status == PaymentVerificationStatus.CONFIRMED.name
        }.sortedByDescending { it.dateKey }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = PaddingValues(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    placeholder = { Text("Select customer...") },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = WaterBlue.copy(alpha = 0.1f)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { monthKey = shiftMonthKey(monthKey, -1) }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous Month", tint = WaterBlue)
                        }
                        Text(monthKey, fontWeight = FontWeight.Bold, color = WaterBlue)
                        IconButton(onClick = { monthKey = shiftMonthKey(monthKey, 1) }) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next Month", tint = WaterBlue)
                        }
                    }
                }
            }
        }

        if (matchingCustomers.isNotEmpty()) {
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    matchingCustomers.take(12).forEach { cust ->
                        FilterChip(
                            selected = target?.id == cust.id,
                            onClick = { selectedCustomer = cust },
                            label = { Text(cust.name) }
                        )
                    }
                }
            }
        }

        if (target == null) {
            item {
                EmptyStateView(
                    icon = Icons.Default.ReceiptLong,
                    title = "No customer selected",
                    subtitle = "Add customers to view their Monthly Water Card."
                )
            }
        } else {
            val totalFull = monthDeliveries.sumOf { it.fullJarsDelivered }
            val totalEmpty = monthDeliveries.sumOf { it.emptyJarsReturned }
            val totalBill = monthDeliveries.sumOf { it.totalAmount }
            val totalPaid = monthPayments.sumOf { it.amount }

            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = WaterBlue.copy(alpha = 0.08f))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${target.name} • $monthKey", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("${target.mobile} • Rate ₹${WhatsAppEngine.formatCurrency(target.pricePerJar)}/jar", style = MaterialTheme.typography.bodySmall)
                            }
                            StatusBadge("Unbal: ${target.pendingEmptyJars} Jars", PendingAmber)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Delivered: $totalFull Jars", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                            Text("Returned: $totalEmpty Jars", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Month Bill: ₹${WhatsAppEngine.formatCurrency(totalBill)}", fontWeight = FontWeight.Bold, color = WaterBlue)
                            Text("Paid: ₹${WhatsAppEngine.formatCurrency(totalPaid)}", fontWeight = FontWeight.Bold, color = PaidEmerald)
                        }
                        if (canViewBalance) {
                            Text(
                                "Total Outstanding Balance: ₹${WhatsAppEngine.formatCurrency(target.currentBalance)}",
                                fontWeight = FontWeight.Bold,
                                color = if (target.currentBalance > 0.0) DueCoral else PaidEmerald
                            )
                        }
                        if (canWhatsappMessaging) {
                            Button(
                                onClick = {
                                    val msg = WhatsAppEngine.buildAutomatedMessage(
                                        type = com.example.data.model.WhatsAppMessageType.MONTHLY_BILL,
                                        business = business,
                                        customer = target,
                                        dateKey = MahiRepository.todayDateKey()
                                    )
                                    onSendMonthlyWhatsApp(target, msg)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = PaidEmerald),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Send Monthly Card on WhatsApp + QR")
                            }
                        }
                    }
                }
            }

            if (monthDeliveries.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = Icons.Default.History,
                        title = "No entries for $monthKey",
                        subtitle = "Deliveries logged in Bulk or Single Delivery appear in this Monthly Card."
                    )
                }
            } else {
                items(monthDeliveries, key = { it.id }) { d ->
                    val paid = d.cashCollected + d.onlineCollected
                    Card(shape = RoundedCornerShape(14.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(formatFriendlyDate(d.dateKey), fontWeight = FontWeight.Bold)
                                Text(
                                    "Delivered: ${d.fullJarsDelivered} | Empty: ${d.emptyJarsReturned} | Unbal: ${d.pendingEmptyJarsAfter}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Bill ₹${WhatsAppEngine.formatCurrency(d.totalAmount)}", fontWeight = FontWeight.Bold, color = WaterBlue)
                                Text(
                                    "Recd ₹${WhatsAppEngine.formatCurrency(paid)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (paid >= d.totalAmount) PaidEmerald else PendingAmber,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PastDeliveriesTabContent(
    deliveries: List<Delivery>,
    customers: List<Customer>,
    canWhatsappMessaging: Boolean,
    onEditDelivery: (Customer, Delivery) -> Unit,
    onSendWhatsApp: (Customer, Delivery) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var dateFilter by remember { mutableStateOf("") }

    val customerMap = remember(customers) { customers.associateBy { it.id } }

    val filtered = remember(deliveries, search, dateFilter) {
        val q = search.trim().lowercase(Locale.US)
        deliveries.filter { d ->
            val matchesSearch = q.isBlank() ||
                d.customerName.lowercase(Locale.US).contains(q) ||
                d.area.lowercase(Locale.US).contains(q) ||
                d.customerMobile.contains(q)
            val matchesDate = dateFilter.isBlank() || d.dateKey.contains(dateFilter.trim())
            matchesSearch && matchesDate
        }.sortedByDescending { it.dateKey }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp)) {
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text("Search customer...") },
                singleLine = true,
                modifier = Modifier.weight(0.6f)
            )
            OutlinedTextField(
                value = dateFilter,
                onValueChange = { dateFilter = it },
                placeholder = { Text("YYYY-MM-DD") },
                singleLine = true,
                modifier = Modifier.weight(0.4f)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))

        if (filtered.isEmpty()) {
            EmptyStateView(
                icon = Icons.Default.History,
                title = "No past deliveries found",
                subtitle = "Completed deliveries appear here with full jar & payment history."
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(filtered, key = { it.id }) { d ->
                    val paid = d.cashCollected + d.onlineCollected
                    val cust = customerMap[d.customerId]
                    Card(shape = RoundedCornerShape(16.dp)) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(d.customerName, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${formatFriendlyDate(d.dateKey, d.updatedAt)} • ${d.area}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                StatusBadge(
                                    label = d.deliveryStatus,
                                    color = if (d.deliveryStatus == DeliveryStatus.COMPLETED.name) PaidEmerald else PendingAmber
                                )
                            }
                            Text(
                                "Delivered: ${d.fullJarsDelivered} | Returned: ${d.emptyJarsReturned} | Bill: ₹${WhatsAppEngine.formatCurrency(d.totalAmount)} | Received ₹: ₹${WhatsAppEngine.formatCurrency(paid)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = WaterBlue,
                                fontWeight = FontWeight.Medium
                            )
                            if (cust != null) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { onEditDelivery(cust, d) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Update")
                                    }
                                    if (canWhatsappMessaging) {
                                        Button(
                                            onClick = { onSendWhatsApp(cust, d) },
                                            colors = ButtonDefaults.buttonColors(containerColor = PaidEmerald),
                                            modifier = Modifier.weight(1f)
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
            }
        }
    }
}

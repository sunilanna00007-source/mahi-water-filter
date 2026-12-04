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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.BookingRequest
import com.example.data.model.BookingStatus
import com.example.data.model.Branch
import com.example.data.model.Business
import com.example.data.model.StaffMember
import com.example.data.model.StaffPermissions
import com.example.services.WhatsAppEngine
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusBadge
import com.example.ui.theme.DueCoral
import com.example.ui.theme.PaidEmerald
import com.example.ui.theme.PendingAmber
import com.example.ui.theme.WaterBlue

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookingsAndStaffScreen(
    business: Business,
    bookings: List<BookingRequest>,
    staff: List<StaffMember>,
    branches: List<Branch>,
    onUpdateBookingStatus: (String, BookingStatus) -> Unit,
    onConvertBooking: (BookingRequest) -> Unit,
    onSaveStaff: (StaffMember) -> Unit,
    onDeleteStaff: (StaffMember) -> Unit = {},
    onSaveFeatureToggles: (Map<String, Any>) -> Unit
) {
    val context = LocalContext.current
    var tabIndex by remember { mutableIntStateOf(0) }
    var editingStaff by remember { mutableStateOf<StaffMember?>(null) }
    var staffToDelete by remember { mutableStateOf<StaffMember?>(null) }
    var showStaffDialog by remember { mutableStateOf(false) }

    var custLoginOn by remember(business.customerLoginEnabled) { mutableStateOf(business.customerLoginEnabled) }
    var staffLoginOn by remember(business.staffLoginEnabled) { mutableStateOf(business.staffLoginEnabled) }
    var voiceOn by remember(business.voiceCommandsEnabled) { mutableStateOf(business.voiceCommandsEnabled) }
    var bookingOn by remember(business.onlineBookingEnabled) { mutableStateOf(business.onlineBookingEnabled) }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tabIndex) {
            Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Bookings (${bookings.size})") })
            Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Staff & Perms (${staff.size})") })
        }

        when (tabIndex) {
            0 -> {
                if (bookings.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Default.PersonAdd,
                        title = "No Online Bookings Yet",
                        subtitle = "Bookings from the Website / No-Login Booking Form appear here for one-tap Customer conversion."
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(bookings, key = { it.id.ifBlank { it.bookingNumber } }) { bk ->
                            val statusColor = when (bk.status) {
                                BookingStatus.APPROVED.name, BookingStatus.CONVERTED.name -> PaidEmerald
                                BookingStatus.REJECTED.name -> DueCoral
                                else -> PendingAmber
                            }
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("${bk.bookingNumber} • ${bk.customerName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        StatusBadge(bk.status, statusColor)
                                    }
                                    Text("${bk.mobile} • ${bk.area} • ${bk.requiredJars} Jars (${bk.deliveryType.replace("_", " ")} • ${bk.preferredTime})", style = MaterialTheme.typography.bodySmall)
                                    Text(bk.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (bk.instructions.isNotBlank()) {
                                        Text("Note: ${bk.instructions}", style = MaterialTheme.typography.labelSmall)
                                    }
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (bk.status == BookingStatus.PENDING.name) {
                                            OutlinedButton(onClick = { onUpdateBookingStatus(bk.id, BookingStatus.APPROVED) }) {
                                                Icon(Icons.Default.Check, contentDescription = null)
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Approve")
                                            }
                                            OutlinedButton(onClick = { onUpdateBookingStatus(bk.id, BookingStatus.REJECTED) }) {
                                                Icon(Icons.Default.Close, contentDescription = null, tint = DueCoral)
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Reject")
                                            }
                                        }
                                        if (bk.status != BookingStatus.CONVERTED.name) {
                                            Button(
                                                onClick = { onConvertBooking(bk) },
                                                colors = ButtonDefaults.buttonColors(containerColor = WaterBlue),
                                                modifier = Modifier.testTag("convert_booking_${bk.bookingNumber}")
                                            ) {
                                                Icon(Icons.Default.PersonAdd, contentDescription = null)
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Convert to Customer")
                                            }
                                        }
                                        OutlinedButton(onClick = {
                                            WhatsAppEngine.launchDeviceWhatsAppWithQr(
                                                context = context,
                                                phone = bk.whatsappNumber.ifBlank { bk.mobile },
                                                message = "Namaste ${bk.customerName} ji! Thank you for booking ${bk.requiredJars} water jar(s) with ${business.businessName} (ID: ${bk.bookingNumber}).",
                                                qrCloudBase64 = business.upiQrBase64,
                                                attachQr = business.upiQrBase64.isNotBlank()
                                            )
                                        }) {
                                            Text("WhatsApp")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Card(shape = RoundedCornerShape(18.dp)) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Security, contentDescription = null, tint = WaterBlue)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Global System Feature Controls", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }
                                PermissionSwitchRow("Enable Customer Login Portal", custLoginOn) { custLoginOn = it }
                                PermissionSwitchRow("Enable Staff / Delivery Boy Login", staffLoginOn) { staffLoginOn = it }
                                PermissionSwitchRow("Enable AI Voice Commands (HI/MR/EN)", voiceOn) { voiceOn = it }
                                PermissionSwitchRow("Enable Public Online Booking Form", bookingOn) { bookingOn = it }
                                Button(
                                    onClick = {
                                        onSaveFeatureToggles(
                                            mapOf(
                                                "customerLoginEnabled" to custLoginOn,
                                                "staffLoginEnabled" to staffLoginOn,
                                                "voiceCommandsEnabled" to voiceOn,
                                                "onlineBookingEnabled" to bookingOn
                                            )
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("save_global_toggles_btn")
                                ) {
                                    Text("Save System Toggles")
                                }
                            }
                        }
                    }

                    item {
                        Button(
                            onClick = {
                                editingStaff = null
                                showStaffDialog = true
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_staff_member_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Delivery Boy & Configure 14 Permissions")
                        }
                    }

                    if (staff.isEmpty()) {
                        item {
                            EmptyStateView(
                                icon = Icons.Default.Badge,
                                title = "No Delivery Boys Added",
                                subtitle = "Add staff with their Google email and customize individual Firestore permissions."
                            )
                        }
                    } else {
                        items(staff, key = { it.id }) { member ->
                            val enabledCount = member.permissions.toMap().values.count { it }
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${member.name} (${member.staffUsername.ifBlank { member.mobile }})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text("${member.email.ifBlank { "No Google email" }} • Area: ${member.assignedArea.ifBlank { "All" }}", style = MaterialTheme.typography.bodySmall)
                                        }
                                        StatusBadge(if (member.active) "ACTIVE" else "DISABLED", if (member.active) PaidEmerald else DueCoral)
                                        IconButton(onClick = {
                                            editingStaff = member
                                            showStaffDialog = true
                                        }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit Staff & Permissions")
                                        }
                                        IconButton(
                                            onClick = { staffToDelete = member },
                                            modifier = Modifier.testTag("delete_staff_${member.id}")
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete Staff", tint = DueCoral)
                                        }
                                    }
                                    Text(
                                        "Enabled Permissions: $enabledCount / 14 • Vehicle: ${member.vehicleNumber.ifBlank { "N/A" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = WaterBlue
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showStaffDialog) {
        StaffPermissionEditorDialog(
            initial = editingStaff,
            branches = branches,
            onDismiss = { showStaffDialog = false },
            onSave = { updated ->
                onSaveStaff(updated)
                showStaffDialog = false
            }
        )
    }

    staffToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { staffToDelete = null },
            title = { Text("Delete Staff Account?") },
            text = { Text("Remove ${target.name} (${target.email}) from Staff Access? They will immediately lose Staff Dashboard login access while past delivery history remains intact.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = DueCoral),
                    onClick = {
                        onDeleteStaff(target)
                        staffToDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_staff_btn")
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { staffToDelete = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PermissionSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun StaffPermissionEditorDialog(
    initial: StaffMember?,
    branches: List<Branch>,
    onDismiss: () -> Unit,
    onSave: (StaffMember) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var username by remember { mutableStateOf(initial?.staffUsername ?: "") }
    var mobile by remember { mutableStateOf(initial?.mobile ?: "") }
    var email by remember { mutableStateOf(initial?.email ?: "") }
    var vehicle by remember { mutableStateOf(initial?.vehicleNumber ?: "") }
    var area by remember { mutableStateOf(initial?.assignedArea ?: "") }
    var branchId by remember { mutableStateOf(initial?.branchId ?: branches.firstOrNull()?.id ?: "main") }
    var active by remember { mutableStateOf(initial?.active ?: true) }
    var perms by remember { mutableStateOf(initial?.permissions ?: StaffPermissions()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add Staff & Permissions" else "Edit ${initial.name}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Staff Full Name *") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Staff Username / Code") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = mobile, onValueChange = { mobile = it }, label = { Text("Mobile *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Google Sign-In Email *") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = area, onValueChange = { area = it }, label = { Text("Area") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = vehicle, onValueChange = { vehicle = it }, label = { Text("Vehicle") }, modifier = Modifier.weight(1f))
                }
                PermissionSwitchRow("Staff Account Active", active) { active = it }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text("14 Individual Staff Permissions (Enforced in Database)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = WaterBlue)

                PermissionSwitchRow("1. Add Customer", perms.canAddCustomer) { perms = perms.copy(canAddCustomer = it) }
                PermissionSwitchRow("2. Edit Customer", perms.canEditCustomer) { perms = perms.copy(canEditCustomer = it) }
                PermissionSwitchRow("3. Delete Customer", perms.canDeleteCustomer) { perms = perms.copy(canDeleteCustomer = it) }
                PermissionSwitchRow("4. Delivery Entry", perms.canDeliveryEntry) { perms = perms.copy(canDeliveryEntry = it) }
                PermissionSwitchRow("5. Payment Entry", perms.canPaymentEntry) { perms = perms.copy(canPaymentEntry = it) }
                PermissionSwitchRow("6. View Customer Balance", perms.canViewCustomerBalance) { perms = perms.copy(canViewCustomerBalance = it) }
                PermissionSwitchRow("7. View Pending Bills", perms.canViewPendingBills) { perms = perms.copy(canViewPendingBills = it) }
                PermissionSwitchRow("8. WhatsApp Messaging", perms.canWhatsappMessaging) { perms = perms.copy(canWhatsappMessaging = it) }
                PermissionSwitchRow("9. Voice Commands", perms.canVoiceCommands) { perms = perms.copy(canVoiceCommands = it) }
                PermissionSwitchRow("10. Customer Booking Mgmt", perms.canCustomerBooking) { perms = perms.copy(canCustomerBooking = it) }
                PermissionSwitchRow("11. View Reports", perms.canReports) { perms = perms.copy(canReports = it) }
                PermissionSwitchRow("12. Expenses Access", perms.canExpenses) { perms = perms.copy(canExpenses = it) }
                PermissionSwitchRow("13. Staff Management", perms.canStaffManagement) { perms = perms.copy(canStaffManagement = it) }
                PermissionSwitchRow("14. Online Orders", perms.canOnlineOrders) { perms = perms.copy(canOnlineOrders = it) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val base = initial ?: StaffMember()
                    onSave(
                        base.copy(
                            branchId = branchId,
                            staffUsername = username.trim(),
                            name = name.trim(),
                            mobile = mobile.trim(),
                            email = email.trim(),
                            vehicleNumber = vehicle.trim(),
                            assignedArea = area.trim(),
                            active = active,
                            permissions = perms
                        )
                    )
                },
                enabled = name.isNotBlank() && mobile.isNotBlank(),
                modifier = Modifier.testTag("save_staff_dialog_btn")
            ) {
                Text("Save Staff")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

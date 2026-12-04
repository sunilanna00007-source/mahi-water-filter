package com.example.ui.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.firebase.MahiRepository
import com.example.data.model.Business
import com.example.data.model.Customer
import com.example.data.model.CustomerRequest
import com.example.data.model.CustomerStatus
import com.example.data.model.Delivery
import com.example.data.model.DeliveryStatus
import com.example.data.model.Expense
import com.example.data.model.Payment
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentVerificationStatus
import com.example.data.model.RequestStatus
import com.example.data.model.StaffMember
import com.example.localization.LocalStrings
import com.example.services.WhatsAppEngine
import com.example.ui.components.BarChartEntry
import com.example.ui.components.CollectionDonutChart
import com.example.ui.components.HeroWaterHeader
import com.example.ui.components.KpiStatCard
import com.example.ui.components.SalesExpenseBarChart
import com.example.ui.theme.AquaCyan
import com.example.ui.theme.DueCoral
import com.example.ui.theme.PaidEmerald
import com.example.ui.theme.PendingAmber
import com.example.ui.theme.WaterBlue

import com.example.data.model.ApkRelease
import com.example.data.model.BookingRequest
import com.example.data.model.BookingStatus
import com.example.data.model.DeliveryType

@Composable
fun AdminDashboardScreen(
    business: Business,
    customers: List<Customer>,
    deliveries: List<Delivery>,
    payments: List<Payment>,
    expenses: List<Expense>,
    staff: List<StaffMember>,
    requests: List<CustomerRequest>,
    bookings: List<BookingRequest> = emptyList(),
    latestApkRelease: ApkRelease? = null,
    onQuickAddCustomer: () -> Unit,
    onQuickLogDelivery: () -> Unit,
    onOpenBilling: () -> Unit,
    onOpenWhatsAppCenter: () -> Unit,
    onOpenVoiceAssistant: () -> Unit = {},
    onDownloadApk: () -> Unit = {}
) {
    val strings = LocalStrings.current
    var statsRange by remember { mutableStateOf("DAILY") }
    val todayKey = MahiRepository.todayDateKey()
    val monthKey = MahiRepository.currentMonthKey()

    val activeCustomers = customers.count { it.status == CustomerStatus.ACTIVE.name }
    val inactiveCustomers = customers.count { it.status == CustomerStatus.INACTIVE.name }
    val totalOutstanding = customers.sumOf { it.currentBalance.coerceAtLeast(0.0) }

    val todayDeliveries = deliveries.filter { it.dateKey == todayKey }
    val todayJarsDelivered = todayDeliveries.sumOf { it.fullJarsDelivered }
    val todayEmptyCollected = todayDeliveries.sumOf { it.emptyJarsReturned }
    val todaySales = todayDeliveries.sumOf { it.totalAmount }
    val completedToday = todayDeliveries.count { it.deliveryStatus == DeliveryStatus.COMPLETED.name }
    val pendingToday = (activeCustomers - completedToday).coerceAtLeast(0)

    val todayPayments = payments.filter { it.dateKey == todayKey && it.status == PaymentVerificationStatus.CONFIRMED.name }
    val todayCash = todayPayments.filter { it.method == PaymentMethod.CASH.name }.sumOf { it.amount }
    val todayOnline = todayPayments.filter { it.method != PaymentMethod.CASH.name }.sumOf { it.amount }

    val monthlyIncome = deliveries.filter { it.dateKey.startsWith(monthKey) }.sumOf { it.totalAmount }
    val monthlyExpenses = expenses.filter { it.dateKey.startsWith(monthKey) }.sumOf { it.amount }

    val pendingVerifications = payments.count { it.status == PaymentVerificationStatus.PENDING_VERIFICATION.name }
    val openRequests = requests.count { it.status == RequestStatus.OPEN.name }

    val chartEntries = remember(deliveries, expenses, statsRange) {
        when (statsRange) {
            "DAILY" -> {
                val dates = (deliveries.map { it.dateKey } + expenses.map { it.dateKey } + todayKey)
                    .distinct().sorted().takeLast(6)
                dates.map { dk ->
                    BarChartEntry(
                        label = dk.takeLast(5),
                        sales = deliveries.filter { it.dateKey == dk }.sumOf { it.totalAmount },
                        expenses = expenses.filter { it.dateKey == dk }.sumOf { it.amount }
                    )
                }
            }
            "WEEKLY" -> {
                listOf("W1", "W2", "W3", "W4").mapIndexed { idx, w ->
                    val prefix = "$monthKey-"
                    val minDay = idx * 7 + 1
                    val maxDay = (idx + 1) * 8
                    val s = deliveries.filter {
                        it.dateKey.startsWith(prefix) && (it.dateKey.takeLast(2).toIntOrNull() ?: 0) in minDay..maxDay
                    }.sumOf { it.totalAmount }
                    val e = expenses.filter {
                        it.dateKey.startsWith(prefix) && (it.dateKey.takeLast(2).toIntOrNull() ?: 0) in minDay..maxDay
                    }.sumOf { it.amount }
                    BarChartEntry(w, s, e)
                }
            }
            else -> {
                val months = (deliveries.map { it.dateKey.take(7) } + expenses.map { it.dateKey.take(7) } + monthKey)
                    .distinct().sorted().takeLast(6)
                months.map { mk ->
                    BarChartEntry(
                        label = mk.takeLast(2),
                        sales = deliveries.filter { it.dateKey.startsWith(mk) }.sumOf { it.totalAmount },
                        expenses = expenses.filter { it.dateKey.startsWith(mk) }.sumOf { it.amount }
                    )
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        HeroWaterHeader(
            title = business.businessName,
            subtitle = "Owner Command Center • UPI: ${business.upiId} • ${customers.size} Customers"
        )

        if (pendingVerifications > 0 || openRequests > 0) {
            Card(
                colors = CardDefaults.cardColors(containerColor = PendingAmber.copy(alpha = 0.14f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = PendingAmber)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "$pendingVerifications payment claim(s) & $openRequests customer request(s) need review",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Button(onClick = onOpenBilling) {
                        Text("Review")
                    }
                }
            }
        }

        val pendingBookings = bookings.count { it.status == BookingStatus.PENDING.name }
        val plantPickupSales = todayDeliveries.filter { it.deliveryType == DeliveryType.PLANT_PICKUP.name }.sumOf { it.totalAmount }
        val homeDeliverySales = todayDeliveries.filter { it.deliveryType != DeliveryType.PLANT_PICKUP.name }.sumOf { it.totalAmount }

        ApkDownloadCard(
            business = business,
            latestRelease = latestApkRelease,
            onDownloadClick = onDownloadApk
        )

        if (business.voiceCommandsEnabled) {
            Button(
                onClick = onOpenVoiceAssistant,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = AquaCyan),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("dash_voice_cmd_btn")
            ) {
                Icon(Icons.Default.Mic, contentDescription = "AI Voice Command")
                Spacer(modifier = Modifier.width(8.dp))
                Text("AI Voice Command (Hindi • Marathi • English)")
            }
        }

        // Quick Action Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onQuickLogDelivery,
                modifier = Modifier.weight(1f).height(48.dp).testTag("dash_log_delivery_btn")
            ) {
                Icon(Icons.Default.LocalShipping, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.logDelivery, maxLines = 1)
            }
            OutlinedButton(
                onClick = onQuickAddCustomer,
                modifier = Modifier.weight(1f).height(48.dp).testTag("dash_add_customer_btn")
            ) {
                Icon(Icons.Default.AddCircle, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.addCustomer, maxLines = 1)
            }
        }

        // Plant Pickup vs Home Delivery & Bookings
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            KpiStatCard(
                title = "Plant Pickup / Home Deliv",
                value = "₹${WhatsAppEngine.formatCurrency(plantPickupSales)} / ₹${WhatsAppEngine.formatCurrency(homeDeliverySales)}",
                icon = Icons.Default.WaterDrop,
                accentColor = AquaCyan,
                modifier = Modifier.weight(1f)
            )
            KpiStatCard(
                title = "New Bookings",
                value = pendingBookings.toString(),
                icon = Icons.Default.NotificationsActive,
                accentColor = PendingAmber,
                subtitle = "${bookings.size} Total",
                modifier = Modifier.weight(1f)
            )
        }

        // Row 1: Today's Jars & Empty Return
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            KpiStatCard(
                title = strings.todayJarsDelivered,
                value = todayJarsDelivered.toString(),
                icon = Icons.Default.WaterDrop,
                accentColor = WaterBlue,
                modifier = Modifier.weight(1f)
            )
            KpiStatCard(
                title = strings.todayEmptyCollected,
                value = todayEmptyCollected.toString(),
                icon = Icons.Default.Inventory2,
                accentColor = AquaCyan,
                modifier = Modifier.weight(1f)
            )
        }

        // Row 2: Today's Sales, Cash, Online
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            KpiStatCard(
                title = strings.todaySales,
                value = "₹${WhatsAppEngine.formatCurrency(todaySales)}",
                icon = Icons.Default.CurrencyRupee,
                accentColor = WaterBlue,
                modifier = Modifier.weight(1f)
            )
            KpiStatCard(
                title = strings.todayCash,
                value = "₹${WhatsAppEngine.formatCurrency(todayCash)}",
                icon = Icons.Default.AccountBalanceWallet,
                accentColor = PaidEmerald,
                modifier = Modifier.weight(1f)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            KpiStatCard(
                title = strings.todayOnline,
                value = "₹${WhatsAppEngine.formatCurrency(todayOnline)}",
                icon = Icons.Default.QrCode2,
                accentColor = AquaCyan,
                modifier = Modifier.weight(1f)
            )
            KpiStatCard(
                title = strings.outstandingBalance,
                value = "₹${WhatsAppEngine.formatCurrency(totalOutstanding)}",
                icon = Icons.Default.ReceiptLong,
                accentColor = DueCoral,
                modifier = Modifier.weight(1f)
            )
        }

        // Row 3: Monthly Income & Expenses
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            KpiStatCard(
                title = strings.monthlyIncome,
                value = "₹${WhatsAppEngine.formatCurrency(monthlyIncome)}",
                icon = Icons.Default.CurrencyRupee,
                accentColor = PaidEmerald,
                modifier = Modifier.weight(1f)
            )
            KpiStatCard(
                title = strings.monthlyExpenses,
                value = "₹${WhatsAppEngine.formatCurrency(monthlyExpenses)}",
                icon = Icons.Default.TrendingDown,
                accentColor = DueCoral,
                modifier = Modifier.weight(1f)
            )
        }

        // Row 4: Customers & Delivery Progress
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            KpiStatCard(
                title = strings.totalCustomers,
                value = customers.size.toString(),
                icon = Icons.Default.Group,
                accentColor = WaterBlue,
                subtitle = "$activeCustomers Act / $inactiveCustomers Inact",
                modifier = Modifier.weight(1f)
            )
            KpiStatCard(
                title = strings.deliveryBoys,
                value = staff.size.toString(),
                icon = Icons.Default.Badge,
                accentColor = AquaCyan,
                modifier = Modifier.weight(1f)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            KpiStatCard(
                title = strings.completedDeliveries,
                value = completedToday.toString(),
                icon = Icons.Default.CheckCircle,
                accentColor = PaidEmerald,
                modifier = Modifier.weight(1f)
            )
            KpiStatCard(
                title = strings.pendingDeliveries,
                value = pendingToday.toString(),
                icon = Icons.Default.PendingActions,
                accentColor = PendingAmber,
                modifier = Modifier.weight(1f)
            )
        }

        // Period Filter Chips for Charts
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Analytics:", style = MaterialTheme.typography.labelLarge)
            listOf("DAILY" to "Daily", "WEEKLY" to "Weekly", "MONTHLY" to "Monthly").forEach { (key, label) ->
                FilterChip(
                    selected = statsRange == key,
                    onClick = { statsRange = key },
                    label = { Text(label) }
                )
            }
        }

        SalesExpenseBarChart(entries = chartEntries)

        CollectionDonutChart(
            cashAmount = todayCash,
            onlineAmount = todayOnline,
            creditPending = totalOutstanding
        )

        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(18.dp),
            onClick = onOpenWhatsAppCenter,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Automated Daily WhatsApp + Original UPI QR",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (business.upiQrBase64.isNotBlank())
                            "Original QR uploaded • Ready to send to all active customers"
                        else
                            "Tap to configure WhatsApp templates & upload your original UPI QR Code",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Icon(Icons.Default.QrCode2, contentDescription = null, tint = WaterBlue)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

package com.example.ui.website

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import android.widget.Toast
import com.example.BuildConfig
import com.example.R
import com.example.data.firebase.MahiRepository
import com.example.data.model.ApkRelease
import com.example.data.model.BookingRequest
import com.example.data.model.BookingStatus
import com.example.data.model.Business
import com.example.data.model.DeliveryTimeSlot
import com.example.data.model.DeliveryType
import com.example.services.ApkManagerHelper
import com.example.services.LocalBookingStore
import com.example.services.PdfAndExcelExporter
import com.example.services.WhatsAppEngine
import com.example.ui.admin.ApkDownloadCard
import com.example.ui.admin.JarStepperRow
import com.example.ui.components.HeroWaterHeader
import com.example.ui.components.OriginalQrPreviewCard
import com.example.ui.components.StatusBadge
import com.example.ui.components.dialPhone
import com.example.ui.theme.AquaCyan
import com.example.ui.theme.PaidEmerald
import com.example.ui.theme.PendingAmber
import com.example.ui.theme.WaterBlue
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WebsiteScreen(
    business: Business = Business(),
    isAuthenticated: Boolean = false,
    latestApkRelease: ApkRelease? = null,
    onBack: (() -> Unit)? = null,
    onOpenLogin: (() -> Unit)? = null,
    onSubmitAuthenticatedBooking: ((BookingRequest) -> Unit)? = null,
    onDownloadApk: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var fullName by remember { mutableStateOf("") }
    var mobile by remember { mutableStateOf("") }
    var whatsapp by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var area by remember { mutableStateOf("") }
    var landmark by remember { mutableStateOf("") }
    var requiredJars by remember { mutableLongStateOf(2L) }
    var deliveryType by remember { mutableStateOf(DeliveryType.HOME_DELIVERY) }
    var timeSlot by remember { mutableStateOf(DeliveryTimeSlot.MORNING.label) }
    var instructions by remember { mutableStateOf("") }

    var confirmedBooking by remember { mutableStateOf<BookingRequest?>(null) }
    var localBookings by remember { mutableStateOf<List<BookingRequest>>(emptyList()) }

    LaunchedEffect(Unit) {
        localBookings = LocalBookingStore.getLocalBookings(context)
    }

    val waterRate = if (deliveryType == DeliveryType.PLANT_PICKUP) {
        business.plantPickupPrice.takeIf { it > 0.0 } ?: 15.0
    } else {
        business.homeDeliveryWaterCharge.takeIf { it > 0.0 } ?: business.defaultJarPrice
    }
    val fee = if (deliveryType == DeliveryType.HOME_DELIVERY) business.homeDeliveryFee else 0.0
    val estimatedTotal = (requiredJars * waterRate) + fee
    val supportPhone = business.supportPhone.ifBlank { Business.ADMIN_WHATSAPP }

    Scaffold(
        topBar = {
            if (onBack != null) {
                TopAppBar(
                    title = { Text("${business.businessName} • Web & Booking") },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("website_back_btn")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            HeroWaterHeader(
                title = business.businessName,
                subtitle = "${business.tagline} • RO Water ATM & 20L Jar Delivery"
            )

            if (!isAuthenticated && onOpenLogin != null) {
                Button(
                    onClick = onOpenLogin,
                    colors = ButtonDefaults.buttonColors(containerColor = WaterBlue),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("website_login_otp_btn")
                ) {
                    Text("Sign In with Mobile OTP (Admin / Staff / Customer)")
                }
            }

            Image(
                painter = painterResource(id = R.drawable.img_water_hero),
                contentDescription = "Mahi Water Filter RO Plant & 20L Water Jars",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .clip(RoundedCornerShape(18.dp))
            )

            // Pricing Banner
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Transparent Pricing & Timings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("• Plant Pickup (20L RO Jar): ₹${WhatsAppEngine.formatCurrency(business.plantPickupPrice)} / jar")
                    Text("• Home Delivery: ₹${WhatsAppEngine.formatCurrency(business.homeDeliveryWaterCharge)}/jar + ₹${WhatsAppEngine.formatCurrency(business.homeDeliveryFee)} delivery fee")
                    Text("• Timings: ${business.deliveryTimings} (${business.workingDays})")
                }
            }

            ApkDownloadCard(
                business = business,
                latestRelease = latestApkRelease,
                onDownloadClick = {
                    if (onDownloadApk != null) {
                        onDownloadApk()
                    } else {
                        val verName = latestApkRelease?.versionName
                            ?: business.latestApkVersion.ifBlank { BuildConfig.VERSION_NAME }
                        val res = ApkManagerHelper.downloadOrExportApk(
                            context = context,
                            downloadUrl = latestApkRelease?.downloadUrl ?: business.latestApkUrl,
                            versionName = verName,
                            localFileName = latestApkRelease?.localFileName ?: business.latestApkFileName
                        )
                        val msg = res.getOrElse { it.localizedMessage ?: "Unable to export APK" }
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    }
                }
            )

            // Public Online New Customer Booking Form (Works With Zero Login!)
            if (business.onlineBookingEnabled) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.LocalShipping, contentDescription = null, tint = WaterBlue)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                "New Customer Online Booking (No Login Required)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            "Book your first 20L RO water jar delivery or plant pickup instantly. You will receive a Booking ID and can notify Admin WhatsApp (${Business.ADMIN_WHATSAPP}).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = { Text("Full Name *") },
                            modifier = Modifier.fillMaxWidth().testTag("booking_name_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = mobile,
                                onValueChange = {
                                    mobile = it
                                    if (whatsapp.isBlank() || whatsapp == mobile.dropLast(1)) whatsapp = it
                                },
                                label = { Text("Mobile *") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier.weight(1f).testTag("booking_mobile_input")
                            )
                            OutlinedTextField(
                                value = whatsapp,
                                onValueChange = { whatsapp = it },
                                label = { Text("WhatsApp") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it },
                            label = { Text("Complete Address *") },
                            modifier = Modifier.fillMaxWidth().testTag("booking_address_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = area,
                                onValueChange = { area = it },
                                label = { Text("Area / Locality *") },
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = landmark,
                                onValueChange = { landmark = it },
                                label = { Text("Landmark") },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        JarStepperRow("Required Water Jars (20L)", requiredJars) {
                            requiredJars = it.coerceAtLeast(1L)
                        }

                        Text("Delivery Option", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DeliveryType.entries.forEach { dt ->
                                FilterChip(
                                    selected = deliveryType == dt,
                                    onClick = { deliveryType = dt },
                                    label = { Text(dt.label) }
                                )
                            }
                        }

                        Text("Preferred Time Slot", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DeliveryTimeSlot.entries.forEach { slot ->
                                FilterChip(
                                    selected = timeSlot == slot.label,
                                    onClick = { timeSlot = slot.label },
                                    label = { Text(slot.label) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = instructions,
                            onValueChange = { instructions = it },
                            label = { Text("Special Instructions (optional)") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Surface(
                            color = WaterBlue.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Estimated Order Total: ₹${WhatsAppEngine.formatCurrency(estimatedTotal)} ($requiredJars × ₹${WhatsAppEngine.formatCurrency(waterRate)} + ₹${WhatsAppEngine.formatCurrency(fee)} delivery)",
                                style = MaterialTheme.typography.labelLarge,
                                color = WaterBlue,
                                modifier = Modifier.padding(10.dp)
                            )
                        }

                        Button(
                            onClick = {
                                val bkId = "MWF-BK-${(1000..9999).random()}"
                                val req = BookingRequest(
                                    id = bkId,
                                    bookingNumber = bkId,
                                    customerName = fullName.trim(),
                                    mobile = mobile.trim(),
                                    whatsappNumber = whatsapp.ifBlank { mobile }.trim(),
                                    address = address.trim(),
                                    area = area.trim(),
                                    landmark = landmark.trim(),
                                    requiredJars = requiredJars,
                                    deliveryType = deliveryType.name,
                                    preferredTime = timeSlot,
                                    instructions = instructions.trim(),
                                    status = BookingStatus.PENDING.name,
                                    createdDateKey = MahiRepository.todayDateKey(),
                                    syncedToCloud = isAuthenticated
                                )
                                scope.launch {
                                    LocalBookingStore.saveLocalBooking(context, req)
                                    localBookings = LocalBookingStore.getLocalBookings(context)
                                }
                                if (isAuthenticated && onSubmitAuthenticatedBooking != null) {
                                    onSubmitAuthenticatedBooking(req)
                                }
                                confirmedBooking = req
                                fullName = ""
                                mobile = ""
                                whatsapp = ""
                                address = ""
                                area = ""
                                landmark = ""
                                instructions = ""
                            },
                            enabled = fullName.isNotBlank() && mobile.isNotBlank() && address.isNotBlank(),
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("submit_booking_btn")
                        ) {
                            Icon(Icons.Default.WaterDrop, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Submit Water Jar Booking")
                        }
                    }
                }
            }

            confirmedBooking?.let { bk ->
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = PaidEmerald.copy(alpha = 0.14f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = PaidEmerald)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Booking Confirmed • ${bk.bookingNumber}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        Text("${bk.customerName} (${bk.mobile}) • ${bk.requiredJars} Jars (${bk.deliveryType.replace("_", " ")} • ${bk.preferredTime})")
                        Button(
                            onClick = {
                                val waMsg = WhatsAppEngine.buildAdminBookingWhatsAppMessage(bk)
                                WhatsAppEngine.launchDeviceWhatsAppWithQr(
                                    context = context,
                                    phone = Business.ADMIN_WHATSAPP,
                                    message = waMsg,
                                    qrCloudBase64 = null,
                                    attachQr = false
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PaidEmerald),
                            modifier = Modifier.fillMaxWidth().testTag("send_booking_admin_wa_btn")
                        ) {
                            Icon(Icons.Default.Chat, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Send Booking Alert to Admin WhatsApp (${Business.ADMIN_WHATSAPP})")
                        }
                    }
                }
            }

            if (localBookings.isNotEmpty()) {
                Card(shape = RoundedCornerShape(18.dp)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Your Recent Bookings on This Device", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        localBookings.take(5).forEach { b ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${b.bookingNumber} • ${b.customerName}", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
                                    Text("${b.requiredJars} Jars • ${b.preferredTime} (${b.createdDateKey})", style = MaterialTheme.typography.labelSmall)
                                }
                                StatusBadge(b.status, PendingAmber)
                            }
                        }
                    }
                }
            }

            // Services & Website Info
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("About & Services", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("• Multi-stage RO + UV + Mineralized Drinking Water")
                    Text("• Hygienically Washed & Sealed 20L Water Jars")
                    Text("• 24×7 RO Water ATM Card & Coin Refills")
                    Text("• Home, Shop, Office, Hotel & Wedding Bulk Orders")
                }
            }

            OriginalQrPreviewCard(business = business, showPayButton = true)

            Card(shape = RoundedCornerShape(18.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Contact MAHI WATER FILTER", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("${business.address} • Support: $supportPhone")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { dialPhone(context, supportPhone) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Call, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Call $supportPhone")
                        }
                        OutlinedButton(
                            onClick = {
                                val file = PdfAndExcelExporter.generateResponsiveWebsiteHtml(context, business)
                                PdfAndExcelExporter.openHtmlFile(context, file)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Language, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open HTML Web")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

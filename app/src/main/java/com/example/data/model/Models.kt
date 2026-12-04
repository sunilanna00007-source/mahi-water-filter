package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class UserRole { OWNER, DELIVERY_BOY, CUSTOMER }
enum class CustomerCategory { HOME, SHOP, OFFICE, HOTEL, EVENT }
enum class DeliverySchedule { DAILY, ALTERNATE, MWF, TTS, ON_DEMAND }
enum class CustomerStatus { ACTIVE, INACTIVE }
enum class PaymentStatus { PAID, PARTIAL, CREDIT }
enum class DeliveryStatus { PENDING, COMPLETED, SKIPPED }
enum class DeliveryType(val label: String) {
    HOME_DELIVERY("Home Delivery"),
    PLANT_PICKUP("Plant Pickup")
}
enum class DeliveryTimeSlot(val label: String) {
    MORNING("Morning"),
    EVENING("Evening")
}
enum class PaymentMethod { CASH, UPI, BANK_TRANSFER, OTHER }
enum class PaymentType { REGULAR, PARTIAL, ADVANCE }
enum class PaymentVerificationStatus { CONFIRMED, PENDING_VERIFICATION, REJECTED }
enum class BillingCycle { DAILY, WEEKLY, MONTHLY, CUSTOM }
enum class BillStatus { UNPAID, PARTIAL, PAID }
enum class BookingStatus { PENDING, APPROVED, REJECTED, CONVERTED }

enum class ExpenseCategory(val label: String) {
    ELECTRICITY("Electricity Bills"),
    SALARIES("Employee Salaries"),
    PETROL_DIESEL("Petrol & Diesel"),
    VEHICLE("Vehicle Expenses"),
    PLANT_MAINTENANCE("Plant Maintenance"),
    FILTER_MEMBRANE("Filter & Membrane"),
    RENT("Rent"),
    OTHER("Other Expenses")
}

enum class WhatsAppMessageType(val title: String) {
    DAILY_DELIVERY("1. Daily Water Delivery"),
    DAILY_PAYMENT_REMINDER("2. Daily Payment Reminder"),
    OUTSTANDING_REMINDER("3. Outstanding Balance Reminder"),
    MONTHLY_BILL("4. Monthly Bill"),
    PAYMENT_CONFIRMATION("5. Payment Confirmation"),
    DELIVERY_COMPLETED("6. Delivery Completed"),
    NEW_CUSTOMER_WELCOME("7. New Customer Welcome"),
    HOLIDAY_SCHEDULE("8. Holiday / Schedule Notice"),
    EMPTY_JAR_REMINDER("9. Empty Jar Return Reminder")
}

enum class WhatsAppLogStatus { SENT, FAILED, PENDING, SCHEDULED }
enum class CustomerRequestType { EXTRA_JARS, COMPLAINT }
enum class RequestStatus { OPEN, IN_PROGRESS, RESOLVED }

inline fun <reified T : Enum<T>> safeEnum(raw: String?, default: T): T =
    enumValues<T>().firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: default

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val role: String = UserRole.OWNER.name,
    val businessId: String = "mahi_water_filter",
    val linkedCustomerId: String = "",
    val linkedStaffId: String = "",
    val preferredLanguage: String = "EN",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun roleEnum(): UserRole = safeEnum(role, UserRole.OWNER)
}

@Keep
@IgnoreExtraProperties
data class Business(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val businessName: String = "MAHI WATER FILTER",
    val tagline: String = "Pure Mineral Water • RO Water ATM & Daily 20L Jar Delivery",
    val address: String = "Main Filtration Plant, Market Road",
    val supportPhone: String = "9860982535",
    val whatsappNumber: String = "9860982535",
    val upiId: String = "pravinharishchandra@ybl",
    val upiQrBase64: String = "",
    val upiQrMimeType: String = "image/png",
    val upiQrStoragePath: String = "",
    val upiQrStorageUrl: String = "",
    val businessLogoBase64: String = "",
    val businessLogoMimeType: String = "image/png",
    val businessLogoStoragePath: String = "",
    val businessLogoUrl: String = "",
    val cloudFunctionsRegion: String = "asia-south1",
    val defaultJarPrice: Double = 15.0,
    val deliveryCharge: Double = 20.0,
    val plantPickupPrice: Double = 15.0,
    val homeDeliveryWaterCharge: Double = 15.0,
    val homeDeliveryFee: Double = 20.0,
    val workingDays: String = "Mon - Sun (All 7 Days)",
    val deliveryTimings: String = "7:00 AM - 8:00 PM",
    val invoiceFooter: String = "Thank you for choosing MAHI WATER FILTER!",
    val totalJarsOwned: Long = 200L,
    val fullJarsAvailable: Long = 120L,
    val emptyJarsAvailable: Long = 80L,
    val damagedJars: Long = 0L,
    val lostJars: Long = 0L,
    val whatsappApiEnabled: Boolean = false,
    val whatsappPhoneNumberId: String = "",
    val whatsappTemplateDaily: String = DEFAULT_DAILY_TEMPLATE,
    val defaultLanguage: String = "EN",
    val publicStorefront: Boolean = true,
    val customerLoginEnabled: Boolean = true,
    val staffLoginEnabled: Boolean = true,
    val voiceCommandsEnabled: Boolean = true,
    val onlineBookingEnabled: Boolean = true,
    val latestApkVersion: String = "1.0",
    val latestApkCode: Long = 1L,
    val latestApkUrl: String = "",
    val latestApkFileName: String = "",
    val latestApkNotes: String = "Initial Mahi Water Filter Android Release",
    val latestApkReleaseDate: String = "",
    val latestApkPublished: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        const val ADMIN_WHATSAPP = "9860982535"

        const val DEFAULT_DAILY_TEMPLATE =
            "Namaste {{customer_name}} ji!\n" +
            "MAHI WATER FILTER – Water Jar Delivery\n\n" +
            "Date: {{date}}\n" +
            "Time: {{time_slot}} ({{delivery_type}})\n\n" +
            "Full Jars Delivered: {{full_jars}}\n" +
            "Empty Jars Returned: {{empty_jars}}\n" +
            "Pending Empty Jars: {{pending_empty_jars}}\n\n" +
            "Rate Per Jar: ₹{{rate}}\n" +
            "Today's Bill: ₹{{today_amount}}\n" +
            "Paid Today: ₹{{paid_today}}\n" +
            "Previous Balance: ₹{{previous_balance}}\n" +
            "Total Outstanding: ₹{{total_balance}}\n\n" +
            "For online payment, please scan our Bank/UPI QR Code attached below.\n" +
            "UPI ID: {{upi_id}}\n" +
            "Thank you!\n" +
            "MAHI WATER FILTER\n" +
            "WhatsApp Support: {{business_mobile}}"

        const val MARATHI_DAILY_TEMPLATE =
            "नमस्कार \uD83D\uDE4F {{customer_name}}जी,\n\n" +
            "माही वॉटर फिल्टर – पाणी जार\n\n" +
            "तारीख: {{date}}\n" +
            "वेळ: {{time_slot}}\n\n" +
            "आज दिलेले जार: {{full_jars}}\n" +
            "आज परत घेतलेले रिकामे जार: {{empty_jars}}\n" +
            "आपल्याकडे एकूण जार: {{pending_empty_jars}}\n\n" +
            "आजचे बिल: ₹{{today_amount}}\n" +
            "आज जमा पेमेंट: ₹{{paid_today}}\n" +
            "या महिन्याची बाकी: ₹{{month_pending}}\n" +
            "मागील बाकी: ₹{{previous_balance}}\n" +
            "एकूण बाकी: ₹{{total_balance}}\n\n" +
            "पेमेंट करण्यासाठी खाली दिलेला QR कोड स्कॅन करा.\n" +
            "UPI ID: {{upi_id}}\n\n" +
            "आपल्या सहकार्याबद्दल धन्यवाद!\n" +
            "तक्रार व सूचना WhatsApp: {{business_mobile}}"

        const val HINDI_DAILY_TEMPLATE =
            "नमस्ते \uD83D\uDE4F {{customer_name}}जी,\n\n" +
            "माही वाटर फिल्टर – पानी जार\n\n" +
            "तारीख: {{date}}\n" +
            "समय: {{time_slot}}\n\n" +
            "आज दिए गए जार: {{full_jars}}\n" +
            "आज वापस लिए खाली जार: {{empty_jars}}\n" +
            "आपके पास कुल जार: {{pending_empty_jars}}\n\n" +
            "आज का बिल: ₹{{today_amount}}\n" +
            "आज प्राप्त पेमेंट: ₹{{paid_today}}\n" +
            "पिछला बकाया: ₹{{previous_balance}}\n" +
            "कुल बकाया: ₹{{total_balance}}\n\n" +
            "ऑनलाइन पेमेंट के लिए नीचे दिया गया QR कोड स्कैन करें।\n" +
            "UPI ID: {{upi_id}}\n\n" +
            "धन्यवाद! माही वाटर फिल्टर\n" +
            "WhatsApp सहायता: {{business_mobile}}"
    }
}

@Keep
@IgnoreExtraProperties
data class Branch(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val name: String = "Main Branch",
    val address: String = "",
    val phone: String = "",
    val area: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StaffPermissions(
    val canAddCustomer: Boolean = false,
    val canEditCustomer: Boolean = false,
    val canDeleteCustomer: Boolean = false,
    val canDeliveryEntry: Boolean = true,
    val canPaymentEntry: Boolean = true,
    val canViewCustomerBalance: Boolean = true,
    val canViewPendingBills: Boolean = true,
    val canWhatsappMessaging: Boolean = true,
    val canVoiceCommands: Boolean = true,
    val canCustomerBooking: Boolean = false,
    val canReports: Boolean = false,
    val canExpenses: Boolean = false,
    val canStaffManagement: Boolean = false,
    val canOnlineOrders: Boolean = false
) {
    fun toMap(): Map<String, Boolean> = mapOf(
        "canAddCustomer" to canAddCustomer,
        "canEditCustomer" to canEditCustomer,
        "canDeleteCustomer" to canDeleteCustomer,
        "canDeliveryEntry" to canDeliveryEntry,
        "canPaymentEntry" to canPaymentEntry,
        "canViewCustomerBalance" to canViewCustomerBalance,
        "canViewPendingBills" to canViewPendingBills,
        "canWhatsappMessaging" to canWhatsappMessaging,
        "canVoiceCommands" to canVoiceCommands,
        "canCustomerBooking" to canCustomerBooking,
        "canReports" to canReports,
        "canExpenses" to canExpenses,
        "canStaffManagement" to canStaffManagement,
        "canOnlineOrders" to canOnlineOrders
    )
}

@Keep
@IgnoreExtraProperties
data class StaffMember(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val branchId: String = "main",
    val staffUid: String = "",
    val staffUsername: String = "",
    val name: String = "",
    val mobile: String = "",
    val email: String = "",
    val vehicleNumber: String = "",
    val assignedArea: String = "",
    val active: Boolean = true,
    val permissions: StaffPermissions = StaffPermissions(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Customer(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val branchId: String = "main",
    val customerCode: String = "",
    val name: String = "",
    val mobile: String = "",
    val whatsappNumber: String = "",
    val address: String = "",
    val area: String = "",
    val mapLocationUrl: String = "",
    val category: String = CustomerCategory.HOME.name,
    val deliverySchedule: String = DeliverySchedule.DAILY.name,
    val pricePerJar: Double = 15.0,
    val openingBalance: Double = 0.0,
    val currentBalance: Double = 0.0,
    val pendingEmptyJars: Long = 0L,
    val assignedDeliveryBoyId: String = "",
    val assignedDeliveryBoyName: String = "",
    val staffUids: List<String> = emptyList(),
    val customerUid: String = "",
    val customerEmail: String = "",
    val notes: String = "",
    val status: String = CustomerStatus.ACTIVE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun categoryEnum() = safeEnum(category, CustomerCategory.HOME)
    fun scheduleEnum() = safeEnum(deliverySchedule, DeliverySchedule.DAILY)
    fun statusEnum() = safeEnum(status, CustomerStatus.ACTIVE)
}

@Keep
@IgnoreExtraProperties
data class Delivery(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val branchId: String = "main",
    val customerId: String = "",
    val customerUid: String = "",
    val customerName: String = "",
    val customerMobile: String = "",
    val area: String = "",
    val dateKey: String = "",
    val deliveryType: String = DeliveryType.HOME_DELIVERY.name,
    val deliveryTimeSlot: String = DeliveryTimeSlot.MORNING.label,
    val fullJarsDelivered: Long = 0L,
    val emptyJarsReturned: Long = 0L,
    val pendingEmptyJarsAfter: Long = 0L,
    val pricePerJar: Double = 15.0,
    val deliveryChargeApplied: Double = 20.0,
    val totalAmount: Double = 0.0,
    val cashCollected: Double = 0.0,
    val onlineCollected: Double = 0.0,
    val paymentStatus: String = PaymentStatus.CREDIT.name,
    val deliveryStatus: String = DeliveryStatus.COMPLETED.name,
    val deliveryBoyId: String = "",
    val deliveryBoyName: String = "",
    val staffUids: List<String> = emptyList(),
    val whatsappSent: Boolean = false,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Payment(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val branchId: String = "main",
    val customerId: String = "",
    val customerUid: String = "",
    val customerName: String = "",
    val dateKey: String = "",
    val amount: Double = 0.0,
    val method: String = PaymentMethod.CASH.name,
    val paymentType: String = PaymentType.REGULAR.name,
    val status: String = PaymentVerificationStatus.CONFIRMED.name,
    val referenceId: String = "",
    val recordedByUid: String = "",
    val recordedByName: String = "",
    val whatsappSent: Boolean = false,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Bill(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val branchId: String = "main",
    val customerId: String = "",
    val customerUid: String = "",
    val customerName: String = "",
    val billNumber: String = "",
    val billingCycle: String = BillingCycle.MONTHLY.name,
    val startDate: String = "",
    val endDate: String = "",
    val totalJars: Long = 0L,
    val totalAmount: Double = 0.0,
    val previousBalance: Double = 0.0,
    val paymentsReceived: Double = 0.0,
    val closingBalance: Double = 0.0,
    val status: String = BillStatus.UNPAID.name,
    val pdfStoragePath: String = "",
    val pdfDownloadUrl: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BookingRequest(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val bookingNumber: String = "",
    val customerName: String = "",
    val mobile: String = "",
    val whatsappNumber: String = "",
    val address: String = "",
    val area: String = "",
    val landmark: String = "",
    val requiredJars: Long = 1L,
    val deliveryType: String = DeliveryType.HOME_DELIVERY.name,
    val preferredTime: String = DeliveryTimeSlot.MORNING.label,
    val instructions: String = "",
    val status: String = BookingStatus.PENDING.name,
    val createdDateKey: String = "",
    val syncedToCloud: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Expense(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val branchId: String = "main",
    val dateKey: String = "",
    val category: String = ExpenseCategory.OTHER.name,
    val title: String = "",
    val amount: Double = 0.0,
    val paymentMethod: String = "CASH",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun categoryEnum() = safeEnum(category, ExpenseCategory.OTHER)
}

@Keep
@IgnoreExtraProperties
data class WhatsAppLog(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val branchId: String = "main",
    val customerId: String = "",
    val customerName: String = "",
    val phone: String = "",
    val messageType: String = WhatsAppMessageType.DAILY_DELIVERY.name,
    val messageBody: String = "",
    val qrAttached: Boolean = true,
    val status: String = WhatsAppLogStatus.PENDING.name,
    val dedupeKey: String = "",
    val errorMessage: String = "",
    val dateKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CustomerRequest(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val branchId: String = "main",
    val customerId: String = "",
    val customerUid: String = "",
    val customerName: String = "",
    val requestType: String = CustomerRequestType.EXTRA_JARS.name,
    val requestedJars: Long = 0L,
    val message: String = "",
    val status: String = RequestStatus.OPEN.name,
    val adminReply: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NotificationItem(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val branchId: String = "main",
    val customerId: String = "",
    val customerUid: String = "",
    val targetAll: Boolean = false,
    val type: String = "ANNOUNCEMENT",
    val title: String = "",
    val body: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ActivityLog(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val actorUid: String = "",
    val actorName: String = "",
    val action: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ApkRelease(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val versionName: String = "1.0",
    val versionCode: Long = 1L,
    val releaseDate: String = "",
    val downloadUrl: String = "",
    val localFileName: String = "",
    val fileSizeBytes: Long = 0L,
    val updateNotes: String = "",
    val published: Boolean = true,
    val isBackup: Boolean = false,
    val uploadedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ApkDownloadLog(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val releaseId: String = "",
    val versionName: String = "1.0",
    val versionCode: Long = 1L,
    val downloadedByUid: String = "",
    val downloadedByName: String = "",
    val role: String = "",
    val source: String = "DASHBOARD",
    val dateKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InventoryEntry(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val branchId: String = "main",
    val dateKey: String = "",
    val eventType: String = "ADJUSTMENT",
    val deltaFull: Long = 0L,
    val deltaEmpty: Long = 0L,
    val totalJarsOwnedAfter: Long = 0L,
    val fullJarsAfter: Long = 0L,
    val emptyJarsAfter: Long = 0L,
    val damagedJarsAfter: Long = 0L,
    val lostJarsAfter: Long = 0L,
    val recordedByUid: String = "",
    val recordedByName: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PermissionPolicy(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val targetType: String = "STAFF",
    val targetId: String = "",
    val staffUid: String = "",
    val role: String = UserRole.DELIVERY_BOY.name,
    val permissions: Map<String, Boolean> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

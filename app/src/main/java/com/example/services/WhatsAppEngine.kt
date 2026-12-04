package com.example.services

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import com.example.data.model.Business
import com.example.data.model.Customer
import com.example.data.model.Delivery
import com.example.data.model.Payment
import com.example.data.model.WhatsAppMessageType

object WhatsAppEngine {

    fun normalizeIndianPhone(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.length == 10 -> "91$digits"
            digits.startsWith("0") && digits.length == 11 -> "91${digits.drop(1)}"
            else -> digits
        }
    }

    fun formatCurrency(amount: Double): String {
        return if (amount % 1.0 == 0.0) amount.toLong().toString() else String.format("%.2f", amount)
    }

    fun buildDailyDeliveryMessage(
        business: Business,
        customer: Customer,
        delivery: Delivery,
        previousBalance: Double
    ): String {
        val template = business.whatsappTemplateDaily.ifBlank { Business.DEFAULT_DAILY_TEMPLATE }
        val paidToday = delivery.cashCollected + delivery.onlineCollected
        val monthPending = (delivery.totalAmount - paidToday).coerceAtLeast(0.0)
        return template
            .replace("{{customer_name}}", customer.name)
            .replace("{{date}}", delivery.dateKey)
            .replace("{{time_slot}}", delivery.deliveryTimeSlot.ifBlank { "Morning" })
            .replace("{{delivery_type}}", delivery.deliveryType.replace("_", " "))
            .replace("{{full_jars}}", delivery.fullJarsDelivered.toString())
            .replace("{{empty_jars}}", delivery.emptyJarsReturned.toString())
            .replace("{{pending_empty_jars}}", delivery.pendingEmptyJarsAfter.toString())
            .replace("{{rate}}", formatCurrency(delivery.pricePerJar))
            .replace("{{today_amount}}", formatCurrency(delivery.totalAmount))
            .replace("{{paid_today}}", formatCurrency(paidToday))
            .replace("{{month_pending}}", formatCurrency(monthPending))
            .replace("{{prev_month_pending}}", formatCurrency(previousBalance))
            .replace("{{previous_balance}}", formatCurrency(previousBalance))
            .replace("{{total_balance}}", formatCurrency(customer.currentBalance))
            .replace("{{upi_id}}", business.upiId)
            .replace("{{business_mobile}}", business.supportPhone.ifBlank { business.whatsappNumber.ifBlank { Business.ADMIN_WHATSAPP } })
    }

    fun buildAdminBookingWhatsAppMessage(booking: com.example.data.model.BookingRequest): String {
        return """
            🆕 *NEW WATER JAR BOOKING - MAHI WATER FILTER*
            Booking ID: ${booking.bookingNumber}
            Customer: ${booking.customerName}
            Mobile: ${booking.mobile}
            WhatsApp: ${booking.whatsappNumber.ifBlank { booking.mobile }}
            Address: ${booking.address}
            Area: ${booking.area}
            Landmark: ${booking.landmark.ifBlank { "-" }}
            Required Jars: ${booking.requiredJars}
            Delivery Type: ${booking.deliveryType.replace("_", " ")}
            Preferred Time: ${booking.preferredTime}
            Instructions: ${booking.instructions.ifBlank { "None" }}
        """.trimIndent()
    }

    fun buildAutomatedMessage(
        type: WhatsAppMessageType,
        business: Business,
        customer: Customer,
        dateKey: String,
        latestDelivery: Delivery? = null,
        latestPayment: Payment? = null,
        customNote: String = ""
    ): String {
        val support = business.supportPhone.ifBlank { business.whatsappNumber }
        return when (type) {
            WhatsAppMessageType.DAILY_DELIVERY -> {
                val delivery = latestDelivery ?: Delivery(
                    dateKey = dateKey,
                    fullJarsDelivered = 1,
                    emptyJarsReturned = 0,
                    pendingEmptyJarsAfter = customer.pendingEmptyJars,
                    pricePerJar = customer.pricePerJar,
                    totalAmount = customer.pricePerJar
                )
                val prev = (customer.currentBalance - delivery.totalAmount + delivery.cashCollected + delivery.onlineCollected).coerceAtLeast(0.0)
                buildDailyDeliveryMessage(business, customer, delivery, prev)
            }
            WhatsAppMessageType.DAILY_PAYMENT_REMINDER -> """
                Namaste ${customer.name} ji!
                Friendly payment reminder from ${business.businessName}.
                Date: $dateKey
                Outstanding Balance: ₹${formatCurrency(customer.currentBalance)}
                Pending Empty Jars: ${customer.pendingEmptyJars}
                Please scan our UPI QR Code attached below to pay conveniently.
                UPI ID: ${business.upiId}
                Thank you!
                ${business.businessName}
                Customer Support: $support
            """.trimIndent()

            WhatsAppMessageType.OUTSTANDING_REMINDER -> """
                Namaste ${customer.name} ji!
                Your account with ${business.businessName} has an outstanding balance of ₹${formatCurrency(customer.currentBalance)}.
                Pending Empty Jars: ${customer.pendingEmptyJars}
                Please clear the dues using our UPI QR Code attached below.
                UPI ID: ${business.upiId}
                Support: $support
            """.trimIndent()

            WhatsAppMessageType.MONTHLY_BILL -> """
                Namaste ${customer.name} ji!
                Your monthly water bill from ${business.businessName} is ready.
                Date: $dateKey
                Total Outstanding Balance: ₹${formatCurrency(customer.currentBalance)}
                Pending Empty Jars: ${customer.pendingEmptyJars}
                Scan our UPI QR Code attached below to pay online.
                UPI ID: ${business.upiId}
                ${business.businessName} • $support
            """.trimIndent()

            WhatsAppMessageType.PAYMENT_CONFIRMATION -> """
                Namaste ${customer.name} ji!
                We have received your payment of ₹${formatCurrency(latestPayment?.amount ?: 0.0)} (${latestPayment?.method ?: "UPI"}) on ${latestPayment?.dateKey ?: dateKey}.
                Remaining Balance: ₹${formatCurrency(customer.currentBalance)}
                Thank you for your prompt payment!
                ${business.businessName} • $support
            """.trimIndent()

            WhatsAppMessageType.DELIVERY_COMPLETED -> """
                Namaste ${customer.name} ji!
                Your water jar delivery from ${business.businessName} is completed for $dateKey.
                Full Jars: ${latestDelivery?.fullJarsDelivered ?: 1} | Empty Returned: ${latestDelivery?.emptyJarsReturned ?: 0}
                Pending Empty Jars: ${customer.pendingEmptyJars}
                Support: $support
            """.trimIndent()

            WhatsAppMessageType.NEW_CUSTOMER_WELCOME -> """
                Namaste ${customer.name} ji!
                Welcome to ${business.businessName}!
                Customer ID: ${customer.customerCode}
                Rate Per Jar: ₹${formatCurrency(customer.pricePerJar)}
                Delivery Schedule: ${customer.deliverySchedule}
                Timings: ${business.deliveryTimings}
                Save our UPI QR Code attached below for easy payments (UPI ID: ${business.upiId}).
                Customer Support: $support
            """.trimIndent()

            WhatsAppMessageType.HOLIDAY_SCHEDULE -> """
                Namaste ${customer.name} ji!
                Important schedule update from ${business.businessName}:
                ${customNote.ifBlank { "Please note our updated delivery schedule for $dateKey. Timings: ${business.deliveryTimings}." }}
                Customer Support: $support
            """.trimIndent()

            WhatsAppMessageType.EMPTY_JAR_REMINDER -> """
                Namaste ${customer.name} ji!
                Gentle reminder from ${business.businessName}: You currently have ${customer.pendingEmptyJars} empty 20L water jar(s) pending for return.
                Please keep the empty jars ready during your next delivery.
                Customer Support: $support
            """.trimIndent()
        }
    }

    /**
     * Launches WhatsApp on device with the personalized message AND the exact original UPI QR image attached.
     */
    fun launchDeviceWhatsAppWithQr(
        context: Context,
        phone: String,
        message: String,
        qrCloudBase64: String?,
        attachQr: Boolean
    ): Result<Unit> {
        return try {
            val normalizedPhone = normalizeIndianPhone(phone)
            val qrUri: Uri? = if (attachQr) QrCodeStorage.getShareableQrUri(context, qrCloudBase64) else null
            val targetPackage = detectInstalledWhatsAppPackage(context)

            if (qrUri != null) {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/*"
                    putExtra(Intent.EXTRA_STREAM, qrUri)
                    putExtra(Intent.EXTRA_TEXT, message)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    if (normalizedPhone.isNotBlank()) {
                        putExtra("jid", "$normalizedPhone@s.whatsapp.net")
                    }
                    if (targetPackage != null) {
                        setPackage(targetPackage)
                    }
                }
                context.startActivity(Intent.createChooser(shareIntent, "Send via WhatsApp"))
            } else {
                val encodedMsg = Uri.encode(message)
                val url = if (normalizedPhone.isNotBlank()) {
                    "https://wa.me/$normalizedPhone?text=$encodedMsg"
                } else {
                    "https://wa.me/?text=$encodedMsg"
                }
                val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                context.startActivity(viewIntent)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun detectInstalledWhatsAppPackage(context: Context): String? {
        val pm = context.packageManager
        val candidates = listOf("com.whatsapp", "com.whatsapp.w4b")
        return candidates.firstOrNull { pkg ->
            try {
                pm.getPackageInfo(pkg, PackageManager.PackageInfoFlags.of(0))
                true
            } catch (_: Exception) {
                false
            }
        }
    }
}

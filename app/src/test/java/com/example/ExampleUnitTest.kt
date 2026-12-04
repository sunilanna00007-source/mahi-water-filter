package com.example

import com.example.data.firebase.ADMIN_MOBILE_E164
import com.example.data.firebase.ADMIN_MOBILE_LOCAL
import com.example.data.firebase.FirebaseFunctionsService
import com.example.data.firebase.FirebaseStorageService
import com.example.data.firebase.LoginPortal
import com.example.data.firebase.OTP_EXPIRY_MILLIS
import com.example.data.firebase.PhoneOtpChallenge
import com.example.data.firebase.extractTenDigitMobile
import com.example.data.firebase.formatIndianMobileInput
import com.example.data.firebase.isAdminMobile
import com.example.data.firebase.isBootstrappedAdminAccount
import com.example.data.firebase.isOtpExpired
import com.example.data.firebase.mapAuthErrorMessage
import com.example.data.firebase.normalizeIndianPhoneToE164
import com.example.data.firebase.verifyPhoneOtpCode
import com.example.data.model.BookingRequest
import com.example.data.model.Business
import com.example.data.model.Customer
import com.example.data.model.Delivery
import com.example.data.model.DeliveryTimeSlot
import com.example.data.model.DeliveryType
import com.example.data.model.InventoryEntry
import com.example.data.model.Payment
import com.example.data.model.PaymentMethod
import com.example.data.model.PermissionPolicy
import com.example.data.model.WhatsAppMessageType
import com.example.services.VoiceCommandEngine
import com.example.services.WhatsAppEngine
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.UnknownHostException

class ExampleUnitTest {

    @Test
    fun `bootstrapped admin email and phone recognition works across formats`() {
        assertTrue(isBootstrappedAdminAccount("sunil.anna00007@gmail.com", null))
        assertTrue(isBootstrappedAdminAccount("SUNIL.ANNA00007@GMAIL.COM", ""))
        assertTrue(isBootstrappedAdminAccount(null, "+919860982535"))
        assertTrue(isBootstrappedAdminAccount("", "9860982535"))
        assertTrue(isAdminMobile("9860982535"))
        assertTrue(isAdminMobile("+919860982535"))

        assertFalse(isBootstrappedAdminAccount("customer@example.com", "9876543210"))
        assertFalse(isBootstrappedAdminAccount(null, null))
        assertFalse(isAdminMobile("9876543210"))
    }

    @Test
    fun `mobile otp normalization expiry and error mapping work cleanly`() {
        assertEquals(ADMIN_MOBILE_E164, normalizeIndianPhoneToE164(ADMIN_MOBILE_LOCAL))
        assertEquals("+919860982535", normalizeIndianPhoneToE164("+91 98609 82535"))
        assertEquals("+919860982535", normalizeIndianPhoneToE164("09860982535"))
        assertEquals("9860982535", extractTenDigitMobile("+919860982535"))
        assertNull(normalizeIndianPhoneToE164("12345"))
        assertNull(normalizeIndianPhoneToE164("1234567890"))

        assertEquals("9860982535", formatIndianMobileInput("+91 98609 82535"))
        assertEquals("9860982535", formatIndianMobileInput("09860982535"))
        assertEquals("9860982535", formatIndianMobileInput("98609825351234"))

        val sentAt = 1_000_000L
        assertFalse(isOtpExpired(sentAt, sentAt + OTP_EXPIRY_MILLIS - 1000L))
        assertTrue(isOtpExpired(sentAt, sentAt + OTP_EXPIRY_MILLIS + 1000L))

        val expiredChallenge = PhoneOtpChallenge(
            phoneE164 = ADMIN_MOBILE_E164,
            verificationId = "vid_test",
            resendToken = null,
            sentAtMillis = System.currentTimeMillis() - OTP_EXPIRY_MILLIS - 5000L
        )
        runBlocking {
            val badFormat = verifyPhoneOtpCode(expiredChallenge.copy(sentAtMillis = System.currentTimeMillis()), "12ab")
            assertTrue(badFormat.isFailure)
            assertTrue(badFormat.exceptionOrNull()?.message?.contains("6-digit") == true)

            val expiredRes = verifyPhoneOtpCode(expiredChallenge, "123456")
            assertTrue(expiredRes.isFailure)
            assertTrue(expiredRes.exceptionOrNull()?.message?.contains("5 minutes") == true)
        }

        assertTrue(mapAuthErrorMessage(UnknownHostException("dns")).contains("Internet connection problem"))
        assertTrue(mapAuthErrorMessage(IllegalStateException("unknown status code: 17006 null")).contains("17006"))
        assertTrue(mapAuthErrorMessage(IllegalStateException("Recaptcha verification failed")).contains("reCAPTCHA"))
        assertTrue(mapAuthErrorMessage(IllegalStateException("Account disabled by Admin")).contains("Account disabled by Admin"))

        assertTrue(
            com.example.data.firebase.isVerificationFlowFallbackEligible(
                errorCode = null,
                message = "No Recaptcha Enterprise siteKey configured for tenant/project *"
            )
        )
        assertTrue(
            com.example.data.firebase.isVerificationFlowFallbackEligible(
                errorCode = "ERROR_MISSING_CLIENT_IDENTIFIER",
                message = "Missing client identifier"
            )
        )
        assertFalse(
            com.example.data.firebase.isVerificationFlowFallbackEligible(
                errorCode = "ERROR_OPERATION_NOT_ALLOWED",
                message = "17006 not allowed"
            )
        )
        assertFalse(
            com.example.data.firebase.isVerificationFlowFallbackEligible(
                errorCode = "ERROR_TOO_MANY_REQUESTS",
                message = "Too many requests"
            )
        )
    }

    @Test
    fun `firebase storage paths functions payloads portals and models align cleanly`() {
        assertEquals("OWNER", LoginPortal.OWNER.roleKey)
        assertEquals("DELIVERY_BOY", LoginPortal.DELIVERY_BOY.roleKey)
        assertEquals("CUSTOMER", LoginPortal.CUSTOMER.roleKey)

        assertEquals(
            "businesses/mahi_water_filter/branding/original_upi_qr.png",
            FirebaseStorageService.upiQrStoragePath("mahi_water_filter", "image/png")
        )
        assertEquals(
            "businesses/mahi_water_filter/branding/business_logo.jpg",
            FirebaseStorageService.businessLogoStoragePath("mahi_water_filter", "image/jpeg")
        )
        assertEquals(
            "businesses/mahi_water_filter/bills/cust_1/INV_2026_12.pdf",
            FirebaseStorageService.billPdfStoragePath("mahi_water_filter", "cust_1", "INV/2026/12")
        )

        val rolePayload = FirebaseFunctionsService.buildVerifyRolePayload("mahi_water_filter", "OWNER")
        assertEquals("mahi_water_filter", rolePayload["businessId"])
        assertEquals("OWNER", rolePayload["requestedPortal"])

        val waPayload = FirebaseFunctionsService.buildWhatsAppNotificationPayload(
            businessId = "mahi_water_filter",
            customerId = "cust_1",
            customerName = "Rajesh Patil",
            branchId = "",
            recipientPhone = "919822112233",
            messageType = "DAILY_DELIVERY",
            messageBody = "Delivered 2 jars",
            attachQr = true,
            dateKey = "2026-12-03",
            phoneNumberId = "123456"
        )
        assertEquals("main", waPayload["branchId"])
        assertEquals(true, waPayload["attachQr"])

        val invEntry = InventoryEntry(
            id = "inv_1",
            dateKey = "2026-12-03",
            eventType = "DELIVERY_MOVEMENT",
            deltaFull = -2L,
            deltaEmpty = 1L,
            fullJarsAfter = 118L,
            emptyJarsAfter = 81L
        )
        assertEquals("DELIVERY_MOVEMENT", invEntry.eventType)
        assertEquals(-2L, invEntry.deltaFull)

        val permPolicy = PermissionPolicy(
            id = "staff_1",
            targetType = "STAFF",
            targetId = "staff_1",
            role = "DELIVERY_BOY"
        )
        assertEquals("DELIVERY_BOY", permPolicy.role)
    }

    @Test
    fun `whatsapp messages and voice matching work cleanly`() {
        val business = Business(
            businessName = "MAHI WATER FILTER",
            supportPhone = "9860982535",
            whatsappNumber = "9860982535",
            upiId = "pravinharishchandra@ybl",
            whatsappTemplateDaily = Business.DEFAULT_DAILY_TEMPLATE
        )
        val customer = Customer(
            id = "c1",
            customerCode = "MWF-001",
            name = "Sunil Patil",
            mobile = "9876543210",
            pricePerJar = 15.0,
            currentBalance = 150.0,
            pendingEmptyJars = 3
        )
        val delivery = Delivery(
            dateKey = "2026-12-01",
            deliveryType = DeliveryType.HOME_DELIVERY.name,
            deliveryTimeSlot = DeliveryTimeSlot.MORNING.label,
            fullJarsDelivered = 3,
            emptyJarsReturned = 2,
            pendingEmptyJarsAfter = 3,
            pricePerJar = 15.0,
            deliveryChargeApplied = 20.0,
            totalAmount = 65.0,
            cashCollected = 50.0
        )

        val enMsg = WhatsAppEngine.buildDailyDeliveryMessage(business, customer, delivery, 135.0)
        assertTrue(enMsg.contains("Sunil Patil"))
        assertTrue(enMsg.contains("pravinharishchandra@ybl"))
        assertTrue(enMsg.contains("9860982535"))

        val payment = Payment(dateKey = "2026-12-02", amount = 100.0, method = PaymentMethod.UPI.name)
        val payMsg = WhatsAppEngine.buildAutomatedMessage(
            type = WhatsAppMessageType.PAYMENT_CONFIRMATION,
            business = business,
            customer = customer,
            dateKey = "2026-12-02",
            latestPayment = payment
        )
        assertTrue(payMsg.contains("100"))
        assertTrue(payMsg.contains("UPI"))

        val booking = BookingRequest(
            bookingNumber = "MWF-BK-1234",
            customerName = "Ramesh Deshmukh",
            mobile = "9876500001",
            address = "MG Road",
            area = "Sector 2",
            requiredJars = 4,
            deliveryType = DeliveryType.PLANT_PICKUP.name,
            preferredTime = "Evening"
        )
        assertTrue(WhatsAppEngine.buildAdminBookingWhatsAppMessage(booking).contains("MWF-BK-1234"))

        val matched = VoiceCommandEngine.findBestCustomerMatch("सुनील", listOf(customer))
        assertNotNull(matched)
        assertEquals("Sunil Patil", matched?.name)
    }
}

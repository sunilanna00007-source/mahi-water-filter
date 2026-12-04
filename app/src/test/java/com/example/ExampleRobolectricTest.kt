package com.example

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.firebase.ADMIN_MOBILE_E164
import com.example.data.firebase.ADMIN_MOBILE_LOCAL
import com.example.data.firebase.AuthSessionPrefs
import com.example.data.firebase.FirebaseFunctionsService
import com.example.data.firebase.FirebaseStorageService
import com.example.data.firebase.LoginPortal
import com.example.data.firebase.OTP_EXPIRY_MILLIS
import com.example.data.firebase.PhoneOtpChallenge
import com.example.data.firebase.extractTenDigitMobile
import com.example.data.firebase.findActivity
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
import com.example.services.ApkManagerHelper
import com.example.services.PdfAndExcelExporter
import com.example.services.QrCodeStorage
import com.example.services.VoiceCommandEngine
import com.example.services.WhatsAppEngine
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
import java.net.UnknownHostException
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `app name matches Mahi Water Filter`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Mahi Water Filter", appName)
    }

    @Test
    fun `main activity launches and renders login UI without exception`() {
        assertNotNull(composeRule.activity)
        assertFalse(composeRule.activity.isFinishing)
        composeRule.onNodeWithText("MAHI WATER FILTER").assertIsDisplayed()
        composeRule.onNodeWithTag("send_otp_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `whatsapp daily delivery message formats EN MR and HI templates with original UPI ID and support number`() {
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
        assertTrue(enMsg.contains("Full Jars Delivered: 3"))

        val mrBusiness = business.copy(whatsappTemplateDaily = Business.MARATHI_DAILY_TEMPLATE)
        val mrMsg = WhatsAppEngine.buildDailyDeliveryMessage(mrBusiness, customer, delivery, 135.0)
        assertTrue(mrMsg.contains("माही वॉटर फिल्टर"))
        assertTrue(mrMsg.contains("आज दिलेले जार: 3"))

        val hiBusiness = business.copy(whatsappTemplateDaily = Business.HINDI_DAILY_TEMPLATE)
        val hiMsg = WhatsAppEngine.buildDailyDeliveryMessage(hiBusiness, customer, delivery, 135.0)
        assertTrue(hiMsg.contains("माही वाटर फिल्टर"))
        assertTrue(hiMsg.contains("आज दिए गए जार: 3"))
    }

    @Test
    fun `voice command matcher maps Devanagari customer names`() {
        val customers = listOf(
            Customer(id = "c1", customerCode = "MWF-001", name = "Sunil Patil", mobile = "9811111111"),
            Customer(id = "c2", customerCode = "MWF-002", name = "Anita Sharma", mobile = "9822222222")
        )
        val matched = VoiceCommandEngine.findBestCustomerMatch("सुनील", customers)
        assertNotNull(matched)
        assertEquals("Sunil Patil", matched?.name)
    }

    @Test
    fun `csv excel and booking message generation work offline`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val headers = listOf("Name", "Jars", "Amount")
        val rows = listOf(listOf("Sunil Patil", "3", "₹65"))

        val csv = PdfAndExcelExporter.generateCsvReport(context, "Daily_Test", headers, rows)
        assertTrue(csv.exists())
        assertTrue(csv.readText().contains("Sunil Patil"))

        val xls = PdfAndExcelExporter.generateExcelReport(context, "Daily_Test", headers, rows)
        assertTrue(xls.exists())
        assertTrue(xls.readText().contains("<Workbook"))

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
        val bkMsg = WhatsAppEngine.buildAdminBookingWhatsAppMessage(booking)
        assertTrue(bkMsg.contains("MWF-BK-1234"))
        assertTrue(bkMsg.contains("Ramesh Deshmukh"))
    }

    @Test
    fun `apk manager helper reads installed build metadata and html website embeds apk download card`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val info = ApkManagerHelper.getInstalledApkInfo(context)
        assertEquals("com.aistudio.mahiwaterfilter.qwkzmp", info.packageName)
        assertTrue(info.versionCode >= 1L)

        val business = Business(
            businessName = "MAHI WATER FILTER",
            supportPhone = "9860982535",
            latestApkVersion = "2.1.0",
            latestApkCode = 5L,
            latestApkReleaseDate = "2026-12-01",
            latestApkUrl = "https://example.com/mahi_v2.1.0.apk",
            latestApkNotes = "Added offline sync & instant APK updates.",
            latestApkPublished = true
        )
        val htmlFile = PdfAndExcelExporter.generateResponsiveWebsiteHtml(context, business)
        assertTrue(htmlFile.exists())
        val html = htmlFile.readText()
        assertTrue(html.contains("Download Android App (APK)"))
        assertTrue(html.contains("v2.1.0"))
        assertTrue(html.contains("https://example.com/mahi_v2.1.0.apk"))
        assertTrue(html.contains("RecaptchaVerifier"))
        assertTrue(html.contains("recaptcha-container"))
        assertTrue(html.contains("signInWithPhoneNumber"))
        assertTrue(html.contains("+919860982535"))
        assertTrue(html.contains("Resend OTP ("))
        assertTrue(html.contains("OTP expires in"))
    }

    @Test
    fun `auth session prefs persist portal remember me and map clear error messages`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        AuthSessionPrefs.setRememberMe(context, true)
        AuthSessionPrefs.setSelectedPortal(context, LoginPortal.DELIVERY_BOY)
        AuthSessionPrefs.setSavedEmailHint(context, "staff@mahiwater.com")
        assertTrue(AuthSessionPrefs.isRememberMeEnabled(context))
        assertEquals(LoginPortal.DELIVERY_BOY, AuthSessionPrefs.getSelectedPortal(context))
        assertEquals("staff@mahiwater.com", AuthSessionPrefs.getSavedEmailHint(context))

        AuthSessionPrefs.setRememberMe(context, false)
        assertFalse(AuthSessionPrefs.isRememberMeEnabled(context))
        assertEquals("", AuthSessionPrefs.getSavedEmailHint(context))

        val netMsg = mapAuthErrorMessage(FirebaseNetworkException("no network"))
        assertTrue(netMsg.contains("Internet connection problem"))

        val hostMsg = mapAuthErrorMessage(UnknownHostException("dns"))
        assertTrue(hostMsg.contains("Internet connection problem"))

        val disabledMsg = mapAuthErrorMessage(IllegalStateException("Account disabled by Admin"))
        assertTrue(disabledMsg.contains("Account disabled by Admin"))
    }

    @Test
    fun `mobile otp normalization admin check 5min expiry and error mapping work accurately`() {
        assertEquals(ADMIN_MOBILE_E164, normalizeIndianPhoneToE164(ADMIN_MOBILE_LOCAL))
        assertEquals("+919860982535", normalizeIndianPhoneToE164("+91 98609 82535"))
        assertEquals("+919860982535", normalizeIndianPhoneToE164("09860982535"))
        assertEquals("9860982535", extractTenDigitMobile("+919860982535"))
        assertNull(normalizeIndianPhoneToE164("12345"))
        assertNull(normalizeIndianPhoneToE164("1234567890"))

        assertEquals("9860982535", formatIndianMobileInput("+91 98609 82535"))
        assertEquals("9860982535", formatIndianMobileInput("09860982535"))
        assertEquals("9860982535", formatIndianMobileInput("98609825351234"))
        assertTrue(isAdminMobile("9860982535"))
        assertTrue(isAdminMobile("+919860982535"))
        assertFalse(isAdminMobile("9876543210"))

        val activityController = Robolectric.buildActivity(Activity::class.java).create()
        val wrapped = ContextWrapper(ContextWrapper(activityController.get()))
        assertNotNull(wrapped.findActivity())
        assertEquals(activityController.get(), wrapped.findActivity())
        assertNull(ApplicationProvider.getApplicationContext<Context>().findActivity())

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

        val badOtpMsg = mapAuthErrorMessage(FirebaseAuthInvalidCredentialsException("ERROR_INVALID_VERIFICATION_CODE", "bad code"))
        assertTrue(badOtpMsg.contains("Invalid 6-digit OTP"))

        val expiredOtpMsg = mapAuthErrorMessage(FirebaseAuthException("ERROR_SESSION_EXPIRED", "expired"))
        assertTrue(expiredOtpMsg.contains("OTP expired"))

        val phoneDisabledMsg = mapAuthErrorMessage(FirebaseAuthException("ERROR_OPERATION_NOT_ALLOWED", "disabled"))
        assertTrue(phoneDisabledMsg.contains("Phone"))

        val status17006Msg = mapAuthErrorMessage(com.google.firebase.FirebaseException("unknown status code: 17006 null"))
        assertTrue(status17006Msg.contains("17006"))
        assertTrue(status17006Msg.contains("Phone"))

        val auth17006Msg = mapAuthErrorMessage(FirebaseAuthException("ERROR_INTERNAL_ERROR", "unknown status code: 17006 null"))
        assertTrue(auth17006Msg.contains("17006"))
        assertTrue(auth17006Msg.contains("Phone"))

        val rateMsg = mapAuthErrorMessage(FirebaseTooManyRequestsException("too many"))
        assertTrue(rateMsg.contains("Too many OTP attempts"))

        val context = ApplicationProvider.getApplicationContext<Context>()
        AuthSessionPrefs.setRememberMe(context, true)
        AuthSessionPrefs.setSavedMobileHint(context, "9860982535")
        assertEquals("9860982535", AuthSessionPrefs.getSavedMobileHint(context))
        AuthSessionPrefs.setRememberMe(context, false)
        assertEquals("", AuthSessionPrefs.getSavedMobileHint(context))
    }

    @Test
    fun `portals delivery empty jar payments pending bills and whatsapp bank qr verify cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // Separate 3 portals with distinct roles
        assertEquals("OWNER", LoginPortal.OWNER.roleKey)
        assertEquals("DELIVERY_BOY", LoginPortal.DELIVERY_BOY.roleKey)
        assertEquals("CUSTOMER", LoginPortal.CUSTOMER.roleKey)

        // Create tiny valid PNG bytes for QR storage and verify FileProvider URI + WhatsApp automated messages
        val bmp = android.graphics.Bitmap.createBitmap(16, 16, android.graphics.Bitmap.Config.ARGB_8888)
        val pngBytes = java.io.ByteArrayOutputStream().use { bos ->
            bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, bos)
            bos.toByteArray()
        }
        val qrBase64 = android.util.Base64.encodeToString(pngBytes, android.util.Base64.NO_WRAP)
        val qrUri = QrCodeStorage.getShareableQrUri(context, qrBase64)
        assertNotNull(qrUri)

        val business = Business(
            businessName = "MAHI WATER FILTER",
            supportPhone = "9860982535",
            whatsappNumber = "9860982535",
            upiId = "pravinharishchandra@ybl",
            upiQrBase64 = qrBase64
        )
        val customer = Customer(
            id = "c_bill",
            customerCode = "MWF-101",
            name = "Rajesh Patil",
            mobile = "9822112233",
            pricePerJar = 20.0,
            currentBalance = 240.0,
            pendingEmptyJars = 3
        )
        val delivery = Delivery(
            dateKey = "2026-12-02",
            fullJarsDelivered = 4,
            emptyJarsReturned = 2,
            pendingEmptyJarsAfter = 3,
            pricePerJar = 20.0,
            totalAmount = 80.0,
            cashCollected = 50.0,
            onlineCollected = 0.0
        )
        val payment = Payment(
            dateKey = "2026-12-02",
            amount = 100.0,
            method = PaymentMethod.UPI.name
        )

        val billMsg = WhatsAppEngine.buildAutomatedMessage(
            type = WhatsAppMessageType.MONTHLY_BILL,
            business = business,
            customer = customer,
            dateKey = "2026-12-02",
            latestDelivery = delivery
        )
        assertTrue(billMsg.contains("240"))
        assertTrue(billMsg.contains("Pending Empty Jars: 3"))
        assertTrue(billMsg.contains("pravinharishchandra@ybl"))

        val payMsg = WhatsAppEngine.buildAutomatedMessage(
            type = WhatsAppMessageType.PAYMENT_CONFIRMATION,
            business = business,
            customer = customer,
            dateKey = "2026-12-02",
            latestPayment = payment
        )
        assertTrue(payMsg.contains("100"))
        assertTrue(payMsg.contains("UPI"))

        val emptyJarMsg = WhatsAppEngine.buildAutomatedMessage(
            type = WhatsAppMessageType.EMPTY_JAR_REMINDER,
            business = business,
            customer = customer,
            dateKey = "2026-12-02"
        )
        assertTrue(emptyJarMsg.contains("3 empty 20L water jar"))
    }

    @Test
    fun `firebase storage paths functions payloads inventory models and bootstrapped admin auth check cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // Bootstrapped Admin recognition (phone + email, rejecting non-admin accounts)
        assertTrue(isBootstrappedAdminAccount("sunil.anna00007@gmail.com", null))
        assertTrue(isBootstrappedAdminAccount("SUNIL.ANNA00007@GMAIL.COM", ""))
        assertTrue(isBootstrappedAdminAccount(null, "+919860982535"))
        assertTrue(isBootstrappedAdminAccount("", "9860982535"))
        assertFalse(isBootstrappedAdminAccount("customer@example.com", "9876543210"))
        assertFalse(isBootstrappedAdminAccount(null, null))

        // Firebase Storage deterministic paths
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

        // Cloud Functions payloads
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

        // InventoryEntry & PermissionPolicy models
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

        // Business Logo bitmap decoding & HTML5 website embedding (preferring Storage URLs)
        val bmp = android.graphics.Bitmap.createBitmap(16, 16, android.graphics.Bitmap.Config.ARGB_8888)
        val pngBytes = java.io.ByteArrayOutputStream().use { bos ->
            bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, bos)
            bos.toByteArray()
        }
        val logoB64 = android.util.Base64.encodeToString(pngBytes, android.util.Base64.NO_WRAP)
        assertNotNull(QrCodeStorage.getLogoBitmap(context, logoB64))

        val bizWithAssets = Business(
            businessName = "MAHI WATER FILTER",
            supportPhone = "9860982535",
            businessLogoUrl = "https://storage.googleapis.com/demo/logo.png",
            upiQrStorageUrl = "https://storage.googleapis.com/demo/qr.png"
        )
        val html = PdfAndExcelExporter.generateResponsiveWebsiteHtml(context, bizWithAssets).readText()
        assertTrue(html.contains("https://storage.googleapis.com/demo/logo.png"))
        assertTrue(html.contains("https://storage.googleapis.com/demo/qr.png"))
    }
}

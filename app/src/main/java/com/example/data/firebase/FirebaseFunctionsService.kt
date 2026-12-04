package com.example.data.firebase

import com.google.firebase.Firebase
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.functions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

class FirebaseFunctionsService(
    private val region: String = DEFAULT_REGION,
    private val functionsProvider: (String) -> FirebaseFunctions = { reg -> Firebase.functions(reg) }
) {
    companion object {
        const val DEFAULT_REGION = "asia-south1"
        const val FN_VERIFY_ADMIN_AND_ASSIGN_ROLE = "verifyAdminAndAssignRole"
        const val FN_SEND_WHATSAPP_NOTIFICATION = "sendWhatsAppNotification"
        const val FN_RECORD_DELIVERY_ATOMIC = "recordDeliveryAtomic"
        const val FN_VERIFY_CUSTOMER_PAYMENT = "verifyCustomerPaymentServer"

        fun buildVerifyRolePayload(
            businessId: String,
            requestedPortal: String
        ): Map<String, Any> = mapOf(
            "businessId" to businessId,
            "requestedPortal" to requestedPortal
        )

        fun buildWhatsAppNotificationPayload(
            businessId: String,
            customerId: String,
            customerName: String,
            branchId: String,
            recipientPhone: String,
            messageType: String,
            messageBody: String,
            attachQr: Boolean,
            dateKey: String,
            phoneNumberId: String
        ): Map<String, Any> = mapOf(
            "businessId" to businessId,
            "customerId" to customerId,
            "customerName" to customerName,
            "branchId" to branchId.ifBlank { "main" },
            "recipientPhone" to recipientPhone,
            "messageType" to messageType,
            "messageBody" to messageBody,
            "attachQr" to attachQr,
            "dateKey" to dateKey,
            "phoneNumberId" to phoneNumberId
        )

        fun buildRecordDeliveryPayload(
            businessId: String,
            customerId: String,
            dateKey: String,
            fullJarsDelivered: Long,
            emptyJarsReturned: Long,
            cashCollected: Double,
            onlineCollected: Double,
            deliveryType: String,
            deliveryTimeSlot: String,
            deliveryBoyId: String,
            deliveryBoyName: String,
            notes: String
        ): Map<String, Any> = mapOf(
            "businessId" to businessId,
            "customerId" to customerId,
            "dateKey" to dateKey,
            "fullJarsDelivered" to fullJarsDelivered,
            "emptyJarsReturned" to emptyJarsReturned,
            "cashCollected" to cashCollected,
            "onlineCollected" to onlineCollected,
            "deliveryType" to deliveryType,
            "deliveryTimeSlot" to deliveryTimeSlot,
            "deliveryBoyId" to deliveryBoyId,
            "deliveryBoyName" to deliveryBoyName,
            "notes" to notes
        )

        fun buildVerifyPaymentPayload(
            businessId: String,
            paymentId: String,
            approve: Boolean
        ): Map<String, Any> = mapOf(
            "businessId" to businessId,
            "paymentId" to paymentId,
            "approve" to approve
        )
    }

    suspend fun verifyAdminAndAssignRole(
        businessId: String,
        requestedPortal: String
    ): Result<Map<String, Any?>> = callFunction(
        name = FN_VERIFY_ADMIN_AND_ASSIGN_ROLE,
        data = buildVerifyRolePayload(businessId, requestedPortal),
        timeoutMillis = 4_000L
    )

    suspend fun sendWhatsAppNotification(
        businessId: String,
        customerId: String,
        customerName: String,
        branchId: String,
        recipientPhone: String,
        messageType: String,
        messageBody: String,
        attachQr: Boolean,
        dateKey: String,
        phoneNumberId: String
    ): Result<String> {
        val res = callFunction(
            FN_SEND_WHATSAPP_NOTIFICATION,
            buildWhatsAppNotificationPayload(
                businessId = businessId,
                customerId = customerId,
                customerName = customerName,
                branchId = branchId,
                recipientPhone = recipientPhone,
                messageType = messageType,
                messageBody = messageBody,
                attachQr = attachQr,
                dateKey = dateKey,
                phoneNumberId = phoneNumberId
            )
        )
        return res.map { map ->
            (map["messageId"] as? String).orEmpty().ifBlank { "sent" }
        }
    }

    suspend fun recordDeliveryAtomic(
        businessId: String,
        customerId: String,
        dateKey: String,
        fullJarsDelivered: Long,
        emptyJarsReturned: Long,
        cashCollected: Double,
        onlineCollected: Double,
        deliveryType: String,
        deliveryTimeSlot: String,
        deliveryBoyId: String,
        deliveryBoyName: String,
        notes: String
    ): Result<Map<String, Any?>> = callFunction(
        FN_RECORD_DELIVERY_ATOMIC,
        buildRecordDeliveryPayload(
            businessId = businessId,
            customerId = customerId,
            dateKey = dateKey,
            fullJarsDelivered = fullJarsDelivered,
            emptyJarsReturned = emptyJarsReturned,
            cashCollected = cashCollected,
            onlineCollected = onlineCollected,
            deliveryType = deliveryType,
            deliveryTimeSlot = deliveryTimeSlot,
            deliveryBoyId = deliveryBoyId,
            deliveryBoyName = deliveryBoyName,
            notes = notes
        )
    )

    suspend fun verifyCustomerPaymentServer(
        businessId: String,
        paymentId: String,
        approve: Boolean
    ): Result<Map<String, Any?>> = callFunction(
        FN_VERIFY_CUSTOMER_PAYMENT,
        buildVerifyPaymentPayload(businessId, paymentId, approve)
    )

    @Suppress("UNCHECKED_CAST")
    private suspend fun callFunction(
        name: String,
        data: Map<String, Any>,
        timeoutMillis: Long = 15_000L
    ): Result<Map<String, Any?>> {
        return try {
            val result = withTimeout(timeoutMillis) {
                functionsProvider(region)
                    .getHttpsCallable(name)
                    .call(data)
                    .await()
            }
            val raw = (result.data as? Map<String, Any?>) ?: emptyMap()
            Result.success(raw)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

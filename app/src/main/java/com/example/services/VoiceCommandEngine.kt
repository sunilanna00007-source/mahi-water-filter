package com.example.services

import android.util.Log
import com.example.data.model.Customer
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

enum class VoiceIntent {
    LOG_DELIVERY,
    EMPTY_RETURN,
    RECORD_PAYMENT,
    SHOW_TODAY_SALES,
    SHOW_PENDING_BILLS,
    ADD_CUSTOMER,
    SHOW_LAST_MONTH,
    SEARCH_CUSTOMER,
    UNKNOWN
}

data class ParsedVoiceCommand(
    val rawUtterance: String,
    val intent: VoiceIntent,
    val customerQuery: String = "",
    val matchedCustomer: Customer? = null,
    val jarsDelivered: Long = 0L,
    val emptyReturned: Long = 0L,
    val paymentAmount: Double = 0.0,
    val paymentMethod: String = "CASH",
    val deliveryType: String = "HOME_DELIVERY",
    val summaryText: String = "",
    val requiresConfirmation: Boolean = true
)

object VoiceCommandEngine {
    private const val TAG = "VoiceCommandEngine"

    private val voiceSchema = Schema.obj(
        properties = mapOf(
            "intent" to Schema.enumeration(
                values = VoiceIntent.entries.map { it.name },
                description = "The action the user wants to perform"
            ),
            "customerQuery" to Schema.string(description = "Customer name spoken in Hindi, Marathi, or English (e.g., सुनील, Sunil)"),
            "jarsDelivered" to Schema.integer(description = "Number of water jars delivered (0 if not mentioned)"),
            "emptyReturned" to Schema.integer(description = "Number of empty jars returned (0 if not mentioned)"),
            "paymentAmount" to Schema.double(description = "Rupee payment amount mentioned (0.0 if not mentioned)"),
            "paymentMethod" to Schema.enumeration(
                values = listOf("CASH", "ONLINE"),
                description = "Payment method: ONLINE/UPI or CASH"
            ),
            "deliveryType" to Schema.enumeration(
                values = listOf("HOME_DELIVERY", "PLANT_PICKUP"),
                description = "HOME_DELIVERY unless plant pickup is specifically mentioned"
            ),
            "summaryText" to Schema.string(description = "Clear one-line confirmation summary of the parsed command in the user's language or English")
        ),
        optionalProperties = listOf("customerQuery", "jarsDelivered", "emptyReturned", "paymentAmount", "paymentMethod", "deliveryType")
    )

    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = voiceSchema
            }
        )
    }

    suspend fun parseVoiceCommandWithAi(
        utterance: String,
        customers: List<Customer>
    ): Result<ParsedVoiceCommand> {
        if (utterance.isBlank()) {
            return Result.failure(IllegalArgumentException("Please speak or enter a voice command."))
        }
        val customerHintList = customers.take(40).joinToString(", ") { "${it.name} (${it.area})" }
        val prompt = """
            You are an AI assistant for MAHI WATER FILTER (water jar delivery & RO water ATM management app).
            Parse this spoken/typed command in Hindi, Marathi, or English into structured fields.

            Known customers: $customerHintList

            Command: "$utterance"

            Rules:
            - "सुनील को आज 3 जार पानी दिया" / "सुनीलला तीन जार पाणी दिले" / "Add three jars for Sunil" -> LOG_DELIVERY, customerQuery="Sunil" (or matched customer name from Known customers), jarsDelivered=3.
            - "सुनील से 2 खाली जार वापस लिए" / "सुनीलकडून दोन रिकामे जार घेतले" -> EMPTY_RETURN, emptyReturned=2.
            - "सुनील ने 100 रुपये ऑनलाइन दिए" / "सुनीलने शंभर रुपये ऑनलाइन दिले" / "Record 100 rupees online payment" -> RECORD_PAYMENT, paymentAmount=100, paymentMethod="ONLINE".
            - "आज की बिक्री दिखाओ" -> SHOW_TODAY_SALES.
            - "बाकी बिल वाले ग्राहकों की लिस्ट दिखाओ" / "Show pending customer bills" -> SHOW_PENDING_BILLS.
            - "नया ग्राहक जोड़ो" -> ADD_CUSTOMER.
            - "पिछले महीने का हिसाब दिखाओ" -> SHOW_LAST_MONTH.
            If customerQuery matches a Known customer phonetically (e.g. सुनील -> Sunil), prefer the exact known customer's name.
        """.trimIndent()

        return try {
            val response = withTimeout(60_000L) {
                model.generateContent(prompt)
            }
            val rawJson = response.text
                ?: return Result.failure(IllegalStateException("Gemini returned an empty response."))
            val json = JSONObject(rawJson)
            val intent = runCatching {
                VoiceIntent.valueOf(json.optString("intent", "UNKNOWN"))
            }.getOrDefault(VoiceIntent.UNKNOWN)
            val cQuery = json.optString("customerQuery", "").trim()
            val matched = findBestCustomerMatch(cQuery, customers)
            val jarsDel = json.optLong("jarsDelivered", 0L).coerceAtLeast(0L)
            val emptyRet = json.optLong("emptyReturned", 0L).coerceAtLeast(0L)
            val payAmt = json.optDouble("paymentAmount", 0.0).let { if (it.isNaN()) 0.0 else it.coerceAtLeast(0.0) }
            val payMethod = json.optString("paymentMethod", "CASH")
            val delivType = json.optString("deliveryType", "HOME_DELIVERY")
            val summary = json.optString("summaryText", utterance)
            val needsConfirm = intent in setOf(VoiceIntent.LOG_DELIVERY, VoiceIntent.EMPTY_RETURN, VoiceIntent.RECORD_PAYMENT)

            Result.success(
                ParsedVoiceCommand(
                    rawUtterance = utterance,
                    intent = intent,
                    customerQuery = cQuery,
                    matchedCustomer = matched,
                    jarsDelivered = jarsDel,
                    emptyReturned = emptyRet,
                    paymentAmount = payAmt,
                    paymentMethod = payMethod,
                    deliveryType = delivType,
                    summaryText = summary,
                    requiresConfirmation = needsConfirm
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI Voice parsing timed out", e)
            Result.failure(IllegalStateException("AI command analysis timed out after 60s. Please retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI Voice parsing failed", e)
            Result.failure(e)
        }
    }

    fun findBestCustomerMatch(query: String, customers: List<Customer>): Customer? {
        if (query.isBlank() || customers.isEmpty()) return null
        val q = query.trim().lowercase()
        val devanagariToRoman = mapOf(
            "सुनील" to "sunil",
            "रमेश" to "ramesh",
            "सुरेश" to "suresh",
            "अनिता" to "anita",
            "प्रवीण" to "pravin",
            "महेश" to "mahesh",
            "राजेश" to "rajesh",
            "गणेश" to "ganesh",
            "विकास" to "vikas",
            "अमित" to "amit",
            "रोहित" to "rohit",
            "संजय" to "sanjay",
            "राहुल" to "rahul"
        )
        val romanized = devanagariToRoman[query.trim()] ?: q
        return customers.firstOrNull {
            it.name.equals(query, ignoreCase = true) || it.name.equals(romanized, ignoreCase = true)
        } ?: customers.firstOrNull {
            it.name.lowercase().contains(q) ||
                it.name.lowercase().contains(romanized) ||
                it.mobile.contains(q) ||
                it.customerCode.lowercase() == q
        }
    }
}

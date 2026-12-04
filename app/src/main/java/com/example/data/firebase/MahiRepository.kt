package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.ActivityLog
import com.example.data.model.Bill
import com.example.data.model.BillStatus
import com.example.data.model.BillingCycle
import com.example.data.model.Branch
import com.example.data.model.Business
import com.example.data.model.Customer
import com.example.data.model.CustomerCategory
import com.example.data.model.CustomerRequest
import com.example.data.model.CustomerRequestType
import com.example.data.model.CustomerStatus
import com.example.data.model.Delivery
import com.example.data.model.DeliverySchedule
import com.example.data.model.DeliveryStatus
import com.example.data.model.Expense
import com.example.data.model.ExpenseCategory
import com.example.data.model.InventoryEntry
import com.example.data.model.NotificationItem
import com.example.data.model.Payment
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentStatus
import com.example.data.model.PaymentType
import com.example.data.model.PaymentVerificationStatus
import com.example.data.model.PermissionPolicy
import com.example.data.model.RequestStatus
import com.example.data.model.StaffMember
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.WhatsAppLog
import com.example.data.model.WhatsAppLogStatus
import com.example.data.model.WhatsAppMessageType
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MahiRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val storageService: FirebaseStorageService = FirebaseStorageService(),
    private val functionsService: FirebaseFunctionsService = FirebaseFunctionsService()
) {
    constructor(context: Context) : this(
        createConfiguredFirestore(context.applicationContext),
        FirebaseAuth.getInstance(),
        FirebaseStorageService(),
        FirebaseFunctionsService()
    )

    companion object {
        const val DEFAULT_BUSINESS_ID = "mahi_water_filter"
        const val BOOTSTRAPPED_ADMIN_EMAIL = "sunil.anna00007@gmail.com"

        fun createConfiguredFirestore(appContext: Context): FirebaseFirestore {
            val dbId = appContext.getString(R.string.firestore_database_id)
            val firestore = FirebaseFirestore.getInstance(dbId)
            try {
                val settings = FirebaseFirestoreSettings.Builder()
                    .setLocalCacheSettings(
                        PersistentCacheSettings.newBuilder()
                            .setSizeBytes(FirebaseFirestoreSettings.CACHE_SIZE_UNLIMITED)
                            .build()
                    )
                    .build()
                firestore.firestoreSettings = settings
            } catch (_: Exception) {
                // Settings already applied before first call
            }
            return firestore
        }

        fun todayDateKey(): String =
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        fun currentMonthKey(): String =
            SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
    }

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun <T> Flow<T>.wrapFirestoreErrors(path: String, uid: String): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val exceptionToLog = firestoreError ?: (error as? Exception)
            if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(exceptionToLog, OperationType.LIST, path)
            }
            throw error
        }

    // --- USER PROFILE & WORKSPACE ONBOARDING ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        require(uid == userId) { "Cross-user profile observation denied" }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .wrapFirestoreErrors(path, uid)
        )
    }

    suspend fun saveUserProfile(
        role: UserRole,
        businessId: String,
        preferredLanguage: String = "EN",
        linkedCustomerId: String = "",
        linkedStaffId: String = ""
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            val resolvedDisplayName = (user.displayName?.takeIf { it.isNotBlank() }
                ?: user.email?.takeIf { it.isNotBlank() }
                ?: user.phoneNumber?.takeIf { it.isNotBlank() }
                ?: "Mahi User").trim().take(120)
            val safeLang = if (preferredLanguage in setOf("EN", "HI", "MR", "GU")) preferredLanguage else "EN"
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "email" to (user.email ?: "").take(200),
                "displayName" to resolvedDisplayName,
                "role" to role.name,
                "businessId" to businessId.take(128),
                "preferredLanguage" to safeLang,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (linkedCustomerId.isNotBlank()) payload["linkedCustomerId"] = linkedCustomerId.take(128)
            if (linkedStaffId.isNotBlank()) payload["linkedStaffId"] = linkedStaffId.take(128)

            if (existing.exists() && existing.getTimestamp("createdAt") != null) {
                docRef.update(payload).await()
            } else {
                if (existing.exists()) {
                    docRef.delete().await()
                }
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePreferredLanguage(languageCode: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "preferredLanguage" to languageCode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun bootstrapDefaultOwnerWorkspace(): Result<String> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Session expired. Please sign in again."))
        val uid = user.uid
        val isMainEmailOwner = user.email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true) && user.isEmailVerified
        val isMainPhoneOwner = isAdminMobile(user.phoneNumber)
        val isMainOwner = isMainEmailOwner || isMainPhoneOwner
        if (!user.phoneNumber.isNullOrBlank() && !isMainPhoneOwner) {
            return Result.failure(
                IllegalStateException("Unauthorized mobile number: Only Admin mobile $ADMIN_MOBILE_LOCAL can access the Admin Dashboard.")
            )
        }
        val businessId = DEFAULT_BUSINESS_ID
        val path = "businesses/$businessId"
        return try {
            val bizRef = db.collection("businesses").document(businessId)
            val snap = bizRef.get().await()
            if (snap.exists()) {
                val existingOwnerUid = snap.getString("ownerUid") ?: ""
                if (existingOwnerUid != uid && !isMainOwner) {
                    return Result.failure(
                        IllegalStateException("Unauthorized: Only Admin mobile $ADMIN_MOBILE_LOCAL or authorized Admin accounts can access the Admin Dashboard.")
                    )
                }
            } else {
                val payload = mapOf(
                    "ownerUid" to uid,
                    "businessName" to "MAHI WATER FILTER",
                    "tagline" to "Pure Mineral Water • Daily 20L Jar Delivery",
                    "address" to "Main RO Plant, Market Road",
                    "supportPhone" to "9860982535",
                    "whatsappNumber" to "9860982535",
                    "upiId" to "pravinharishchandra@ybl",
                    "upiQrBase64" to "",
                    "upiQrMimeType" to "image/png",
                    "defaultJarPrice" to 15.0,
                    "deliveryCharge" to 20.0,
                    "plantPickupPrice" to 15.0,
                    "homeDeliveryWaterCharge" to 15.0,
                    "homeDeliveryFee" to 20.0,
                    "workingDays" to "Mon - Sun (All 7 Days)",
                    "deliveryTimings" to "7:00 AM - 8:00 PM",
                    "invoiceFooter" to "Thank you for choosing MAHI WATER FILTER!",
                    "totalJarsOwned" to 200L,
                    "fullJarsAvailable" to 120L,
                    "emptyJarsAvailable" to 80L,
                    "damagedJars" to 0L,
                    "lostJars" to 0L,
                    "whatsappApiEnabled" to false,
                    "whatsappPhoneNumberId" to "",
                    "whatsappTemplateDaily" to Business.DEFAULT_DAILY_TEMPLATE,
                    "defaultLanguage" to "EN",
                    "publicStorefront" to true,
                    "customerLoginEnabled" to true,
                    "staffLoginEnabled" to true,
                    "voiceCommandsEnabled" to true,
                    "onlineBookingEnabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                bizRef.set(payload).await()
                val branchRef = bizRef.collection("branches").document("main")
                branchRef.set(
                    mapOf(
                        "ownerUid" to uid,
                        "name" to "Main Plant Branch",
                        "address" to "Main RO Plant, Market Road",
                        "phone" to "",
                        "area" to "Central Zone",
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            val profileRes = saveUserProfile(UserRole.OWNER, businessId)
            if (profileRes.isFailure) {
                return Result.failure(
                    profileRes.exceptionOrNull() ?: IllegalStateException("Failed to save Admin profile.")
                )
            }
            runCatching {
                functionsService.verifyAdminAndAssignRole(businessId, UserRole.OWNER.name)
            }
            Result.success(businessId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(IllegalStateException(mapAuthErrorMessage(e), e))
        }
    }

    suspend fun tryLinkExistingCustomerByEmailOrPhone(businessId: String): Result<String?> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Session expired. Please sign in again."))
        val uid = user.uid
        val path = "businesses/$businessId/customers"
        return try {
            val bizSnap = db.collection("businesses").document(businessId).get().await()
            if (!bizSnap.exists()) return Result.success(null)
            if (bizSnap.getBoolean("customerLoginEnabled") == false) {
                return Result.failure(IllegalStateException("Customer login is currently disabled by Admin."))
            }
            val custCol = db.collection("businesses").document(businessId).collection("customers")
            val byUid = custCol.whereEqualTo("customerUid", uid).get().await()
            var matchedDoc: DocumentSnapshot? = if (!byUid.isEmpty) byUid.documents.first() else null

            val userEmail = user.email?.trim()?.takeIf { it.isNotBlank() }
            if (matchedDoc == null && user.isEmailVerified && userEmail != null) {
                val lowerEmail = userEmail.lowercase(Locale.US)
                val qLower = runCatching { custCol.whereEqualTo("customerEmail", lowerEmail).get().await() }.getOrNull()
                matchedDoc = qLower?.documents?.firstOrNull()
                    ?: runCatching { custCol.whereEqualTo("customerEmail", userEmail).get().await().documents.firstOrNull() }.getOrNull()
            }

            val rawPhone = user.phoneNumber?.trim()?.takeIf { it.isNotBlank() }
            if (matchedDoc == null && rawPhone != null) {
                val e164 = normalizeIndianPhoneToE164(rawPhone) ?: rawPhone
                val tenDigit = extractTenDigitMobile(e164)
                matchedDoc = runCatching { custCol.whereEqualTo("mobileE164", e164).get().await().documents.firstOrNull() }.getOrNull()
                    ?: (if (tenDigit.length == 10) runCatching { custCol.whereEqualTo("mobile", tenDigit).get().await().documents.firstOrNull() }.getOrNull() else null)
                    ?: runCatching { custCol.whereEqualTo("mobile", e164).get().await().documents.firstOrNull() }.getOrNull()
            }

            if (matchedDoc == null) return Result.success(null)
            if (matchedDoc.getString("status") == CustomerStatus.INACTIVE.name) {
                return Result.failure(IllegalStateException("Account disabled by Admin. Please contact ${bizSnap.getString("supportPhone") ?: "Admin"}."))
            }
            if (matchedDoc.getString("customerUid") != uid) {
                matchedDoc.reference.update(
                    mapOf("customerUid" to uid, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
            }
            val profileRes = saveUserProfile(UserRole.CUSTOMER, businessId, linkedCustomerId = matchedDoc.id)
            if (profileRes.isFailure) {
                return Result.failure(
                    profileRes.exceptionOrNull() ?: IllegalStateException("Failed to save Customer profile.")
                )
            }
            runCatching {
                functionsService.verifyAdminAndAssignRole(businessId, UserRole.CUSTOMER.name)
            }
            Result.success(matchedDoc.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(IllegalStateException(mapAuthErrorMessage(e), e))
        }
    }

    suspend fun findAndJoinPublicStorefrontAsCustomer(
        businessId: String,
        name: String,
        mobile: String,
        address: String,
        area: String
    ): Result<String> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Session expired. Please sign in again."))
        val uid = user.uid
        val path = "businesses/$businessId/customers"
        return try {
            val bizSnap = db.collection("businesses").document(businessId).get().await()
            if (!bizSnap.exists()) return Result.failure(IllegalStateException("Account not found: Business workspace does not exist."))
            if (bizSnap.getBoolean("customerLoginEnabled") == false) {
                return Result.failure(IllegalStateException("Customer login is currently disabled by Admin."))
            }
            val ownerUid = bizSnap.getString("ownerUid") ?: return Result.failure(IllegalStateException("Owner configuration missing."))
            val defaultPrice = bizSnap.getDouble("defaultJarPrice") ?: 30.0
            val cleanEmail = user.email?.trim()?.lowercase(Locale.US) ?: ""

            val linkedExisting = tryLinkExistingCustomerByEmailOrPhone(businessId)
            val linkError = linkedExisting.exceptionOrNull()
            if (linkError != null) return Result.failure(linkError)
            linkedExisting.getOrNull()?.let { return Result.success(it) }

            val custRef = db.collection("businesses").document(businessId).collection("customers").document()
            val code = "MWF-${(100..999).random()}"
            val effectiveMobile = mobile.trim().ifBlank { extractTenDigitMobile(user.phoneNumber.orEmpty()) }
            val cleanPhone = effectiveMobile.filter { it.isDigit() }
            val e164 = normalizeIndianPhoneToE164(effectiveMobile).orEmpty()
            custRef.set(
                mapOf(
                    "ownerUid" to ownerUid,
                    "branchId" to "main",
                    "customerCode" to code,
                    "name" to name.trim(),
                    "mobile" to effectiveMobile,
                    "mobileE164" to e164,
                    "whatsappNumber" to cleanPhone,
                    "address" to address.trim(),
                    "area" to area.trim(),
                    "mapLocationUrl" to "",
                    "category" to CustomerCategory.HOME.name,
                    "deliverySchedule" to DeliverySchedule.DAILY.name,
                    "pricePerJar" to defaultPrice,
                    "openingBalance" to 0.0,
                    "currentBalance" to 0.0,
                    "pendingEmptyJars" to 0L,
                    "customerUid" to uid,
                    "customerEmail" to cleanEmail,
                    "notes" to "Self-registered via Customer Portal / Website",
                    "status" to CustomerStatus.ACTIVE.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            val profileRes = saveUserProfile(UserRole.CUSTOMER, businessId, linkedCustomerId = custRef.id)
            if (profileRes.isFailure) {
                return Result.failure(
                    profileRes.exceptionOrNull() ?: IllegalStateException("Failed to save Customer profile.")
                )
            }
            Result.success(custRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(IllegalStateException(mapAuthErrorMessage(e), e))
        }
    }

    suspend fun claimStaffInviteByEmailOrPhone(businessId: String): Result<String> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Session expired. Please sign in again."))
        val rawEmail = user.email?.trim()?.takeIf { user.isEmailVerified && it.isNotBlank() }
        val rawPhone = user.phoneNumber?.trim()?.takeIf { it.isNotBlank() }
        if (rawEmail == null && rawPhone == null) {
            return Result.failure(IllegalStateException("Verified Mobile Number or Google Email required to sign in as Staff."))
        }
        val path = "businesses/$businessId/staff"
        return try {
            val bizSnap = db.collection("businesses").document(businessId).get().await()
            if (!bizSnap.exists()) return Result.failure(IllegalStateException("Account not found: Business workspace missing."))
            if (bizSnap.getBoolean("staffLoginEnabled") == false) {
                return Result.failure(IllegalStateException("Staff login is currently disabled by Admin."))
            }
            val staffCol = db.collection("businesses").document(businessId).collection("staff")
            var staffDoc: DocumentSnapshot? = null

            if (rawPhone != null) {
                val e164 = normalizeIndianPhoneToE164(rawPhone) ?: rawPhone
                val tenDigit = extractTenDigitMobile(e164)
                staffDoc = runCatching { staffCol.whereEqualTo("mobileE164", e164).get().await().documents.firstOrNull() }.getOrNull()
                    ?: (if (tenDigit.length == 10) runCatching { staffCol.whereEqualTo("mobile", tenDigit).get().await().documents.firstOrNull() }.getOrNull() else null)
                    ?: runCatching { staffCol.whereEqualTo("mobile", e164).get().await().documents.firstOrNull() }.getOrNull()
            }

            if (staffDoc == null && rawEmail != null) {
                val lowerEmail = rawEmail.lowercase(Locale.US)
                val qLower = runCatching { staffCol.whereEqualTo("email", lowerEmail).get().await() }.getOrNull()
                staffDoc = qLower?.documents?.firstOrNull()
                    ?: runCatching { staffCol.whereEqualTo("email", rawEmail).get().await().documents.firstOrNull() }.getOrNull()
            }

            if (staffDoc == null) {
                val contact = rawPhone ?: rawEmail.orEmpty()
                return Result.failure(
                    IllegalStateException("Account not found: Mobile/Email ($contact) is not registered as Staff. Ask Admin to add this number in Staff Settings.")
                )
            }
            if (staffDoc.getBoolean("active") == false) {
                return Result.failure(
                    IllegalStateException("Account disabled by Admin. Please contact ${bizSnap.getString("supportPhone") ?: "Admin"}.")
                )
            }

            val ownerUid = staffDoc.getString("ownerUid") ?: ""
            val staffId = staffDoc.id
            @Suppress("UNCHECKED_CAST")
            val permsMap = (staffDoc.get("permissions") as? Map<String, Any>) ?: com.example.data.model.StaffPermissions().toMap()

            staffDoc.reference.update(
                mapOf("staffUid" to user.uid, "updatedAt" to FieldValue.serverTimestamp())
            ).await()

            db.collection("businesses").document(businessId)
                .collection("staff_access").document(user.uid)
                .set(
                    mapOf(
                        "ownerUid" to ownerUid,
                        "staffUid" to user.uid,
                        "staffId" to staffId,
                        "permissions" to permsMap,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()

            val profileRes = saveUserProfile(UserRole.DELIVERY_BOY, businessId, linkedStaffId = staffId)
            if (profileRes.isFailure) {
                return Result.failure(
                    profileRes.exceptionOrNull() ?: IllegalStateException("Failed to save Staff profile.")
                )
            }
            runCatching {
                functionsService.verifyAdminAndAssignRole(businessId, UserRole.DELIVERY_BOY.name)
            }
            Result.success(staffId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(IllegalStateException(mapAuthErrorMessage(e), e))
        }
    }

    // --- BUSINESS & STOREFRONT ---

    fun observeBusiness(businessId: String): Flow<Business?> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId"
        emitAll(
            db.collection("businesses").document(businessId)
                .snapshots()
                .map { it.toObject(Business::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .wrapFirestoreErrors(path, uid)
        )
    }

    fun observePublicBusinesses(): Flow<List<Business>> = flow {
        val uid = requireUserId()
        val path = "businesses"
        emitAll(
            db.collection("businesses")
                .whereEqualTo("publicStorefront", true)
                .snapshots()
                .map { it.toObjects(Business::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .wrapFirestoreErrors(path, uid)
        )
    }

    suspend fun updateBusinessSettings(businessId: String, updates: Map<String, Any>): Result<Unit> {
        val path = "businesses/$businessId"
        return try {
            requireUserId()
            val clean = updates.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            db.collection("businesses").document(businessId).update(clean).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeInventoryEntries(businessId: String, ownerUid: String, role: UserRole): Flow<List<InventoryEntry>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/inventory"
        val query = if (role == UserRole.OWNER) {
            db.collection("businesses").document(businessId).collection("inventory")
                .whereEqualTo("ownerUid", ownerUid)
        } else {
            db.collection("businesses").document(businessId).collection("inventory")
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(InventoryEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .wrapFirestoreErrors(path, uid)
        )
    }

    suspend fun adjustJarInventory(
        businessId: String,
        totalJarsOwned: Long,
        fullJarsAvailable: Long,
        emptyJarsAvailable: Long,
        damagedJars: Long,
        lostJars: Long
    ): Result<Unit> {
        val path = "businesses/$businessId/inventory"
        return try {
            val uid = requireUserId()
            val bizRef = db.collection("businesses").document(businessId)
            val snap = bizRef.get().await()
            val prevOwnerUid = snap.getString("ownerUid") ?: uid
            val prevFull = snap.getLong("fullJarsAvailable") ?: 0L
            val prevEmpty = snap.getLong("emptyJarsAvailable") ?: 0L
            val safeOwned = totalJarsOwned.coerceAtLeast(0L)
            val safeFull = fullJarsAvailable.coerceAtLeast(0L)
            val safeEmpty = emptyJarsAvailable.coerceAtLeast(0L)
            val safeDamaged = damagedJars.coerceAtLeast(0L)
            val safeLost = lostJars.coerceAtLeast(0L)

            val batch = db.batch()
            batch.update(
                bizRef,
                mapOf(
                    "totalJarsOwned" to safeOwned,
                    "fullJarsAvailable" to safeFull,
                    "emptyJarsAvailable" to safeEmpty,
                    "damagedJars" to safeDamaged,
                    "lostJars" to safeLost,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            val entryRef = bizRef.collection("inventory").document()
            val actorName = auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
                ?: auth.currentUser?.phoneNumber
                ?: auth.currentUser?.email
                ?: "Admin"
            batch.set(
                entryRef,
                mapOf(
                    "ownerUid" to prevOwnerUid,
                    "branchId" to "main",
                    "dateKey" to todayDateKey(),
                    "eventType" to "ADJUSTMENT",
                    "deltaFull" to (safeFull - prevFull),
                    "deltaEmpty" to (safeEmpty - prevEmpty),
                    "totalJarsOwnedAfter" to safeOwned,
                    "fullJarsAfter" to safeFull,
                    "emptyJarsAfter" to safeEmpty,
                    "damagedJarsAfter" to safeDamaged,
                    "lostJarsAfter" to safeLost,
                    "recordedByUid" to uid,
                    "recordedByName" to actorName,
                    "notes" to "Manual plant jar stock adjustment",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- BRANCHES & STAFF ---

    fun observeBranches(businessId: String, ownerUid: String): Flow<List<Branch>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/branches"
        emitAll(
            db.collection("businesses").document(businessId).collection("branches")
                .whereEqualTo("ownerUid", ownerUid)
                .snapshots()
                .map { it.toObjects(Branch::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .wrapFirestoreErrors(path, uid)
        )
    }

    suspend fun saveBranch(businessId: String, ownerUid: String, branch: Branch): Result<Unit> {
        val path = "businesses/$businessId/branches"
        return try {
            requireUserId()
            val col = db.collection("businesses").document(businessId).collection("branches")
            val docRef = if (branch.id.isBlank()) col.document() else col.document(branch.id)
            val payload = mutableMapOf<String, Any>(
                "ownerUid" to ownerUid,
                "name" to branch.name.trim(),
                "address" to branch.address.trim(),
                "phone" to branch.phone.trim(),
                "area" to branch.area.trim(),
                "active" to branch.active,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (branch.id.isBlank()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            } else {
                docRef.update(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeStaff(businessId: String, ownerUid: String, role: UserRole): Flow<List<StaffMember>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/staff"
        val query = if (role == UserRole.OWNER) {
            db.collection("businesses").document(businessId).collection("staff")
                .whereEqualTo("ownerUid", ownerUid)
        } else {
            db.collection("businesses").document(businessId).collection("staff")
                .whereEqualTo("staffUid", uid)
        }
        emitAll(
            query.snapshots()
                .map { it.toObjects(StaffMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .wrapFirestoreErrors(path, uid)
        )
    }

    suspend fun saveStaff(businessId: String, ownerUid: String, staff: StaffMember): Result<Unit> {
        val path = "businesses/$businessId/staff"
        return try {
            requireUserId()
            val col = db.collection("businesses").document(businessId).collection("staff")
            val docRef = if (staff.id.isBlank()) col.document() else col.document(staff.id)
            val permsMap = staff.permissions.toMap()
            val payload = mutableMapOf<String, Any>(
                "ownerUid" to ownerUid,
                "branchId" to staff.branchId.ifBlank { "main" },
                "staffUid" to staff.staffUid.trim(),
                "staffUsername" to staff.staffUsername.trim(),
                "name" to staff.name.trim(),
                "mobile" to staff.mobile.trim(),
                "mobileE164" to (normalizeIndianPhoneToE164(staff.mobile) ?: ""),
                "email" to staff.email.trim().lowercase(Locale.US),
                "vehicleNumber" to staff.vehicleNumber.trim(),
                "assignedArea" to staff.assignedArea.trim(),
                "active" to staff.active,
                "permissions" to permsMap,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (staff.id.isBlank()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            } else {
                docRef.update(payload).await()
            }
            // Mirror permission & active state into staff_access & permissions matrix collection
            if (staff.staffUid.isNotBlank()) {
                val accessRef = db.collection("businesses").document(businessId)
                    .collection("staff_access").document(staff.staffUid.trim())
                if (staff.active) {
                    accessRef.set(
                        mapOf(
                            "ownerUid" to ownerUid,
                            "staffUid" to staff.staffUid.trim(),
                            "staffId" to docRef.id,
                            "permissions" to permsMap,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    accessRef.delete().await()
                }
            }
            val permRef = db.collection("businesses").document(businessId)
                .collection("permissions").document(docRef.id)
            val existingPerm = permRef.get().await()
            val permPayload = mutableMapOf<String, Any>(
                "ownerUid" to ownerUid,
                "targetType" to "STAFF",
                "targetId" to docRef.id,
                "staffUid" to staff.staffUid.trim(),
                "role" to UserRole.DELIVERY_BOY.name,
                "permissions" to permsMap,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (existingPerm.exists()) {
                permRef.update(permPayload).await()
            } else {
                permPayload["createdAt"] = FieldValue.serverTimestamp()
                permRef.set(permPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observePermissions(businessId: String, ownerUid: String, role: UserRole): Flow<List<PermissionPolicy>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/permissions"
        val query = if (role == UserRole.OWNER) {
            db.collection("businesses").document(businessId).collection("permissions")
                .whereEqualTo("ownerUid", ownerUid)
        } else {
            db.collection("businesses").document(businessId).collection("permissions")
                .whereEqualTo("staffUid", uid)
        }
        emitAll(
            query.snapshots()
                .map { it.toObjects(PermissionPolicy::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .wrapFirestoreErrors(path, uid)
        )
    }

    suspend fun deleteStaff(businessId: String, staff: StaffMember): Result<Unit> {
        val path = "businesses/$businessId/staff/${staff.id}"
        return try {
            val uid = requireUserId()
            val bizRef = db.collection("businesses").document(businessId)
            if (staff.staffUid.isNotBlank()) {
                bizRef.collection("staff_access").document(staff.staffUid.trim()).delete().await()
            }
            bizRef.collection("permissions").document(staff.id).delete().await()
            bizRef.collection("staff").document(staff.id).delete().await()
            logActivity(businessId, staff.ownerUid, uid, "DELETE_STAFF", "Removed staff ${staff.name}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- CUSTOMERS ---

    fun observeCustomers(businessId: String, ownerUid: String, role: UserRole): Flow<List<Customer>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/customers"
        val query = when (role) {
            UserRole.OWNER -> db.collection("businesses").document(businessId).collection("customers")
                .whereEqualTo("ownerUid", ownerUid)
            UserRole.DELIVERY_BOY -> db.collection("businesses").document(businessId).collection("customers")
                .whereArrayContains("staffUids", uid)
            UserRole.CUSTOMER -> db.collection("businesses").document(businessId).collection("customers")
                .whereEqualTo("customerUid", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(Customer::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name.lowercase(Locale.US) }
                }
                .wrapFirestoreErrors(path, uid)
        )
    }

    suspend fun saveCustomer(businessId: String, ownerUid: String, customer: Customer): Result<String> {
        val path = "businesses/$businessId/customers"
        return try {
            val uid = requireUserId()
            val col = db.collection("businesses").document(businessId).collection("customers")
            val docRef = if (customer.id.isBlank()) col.document() else col.document(customer.id)
            val code = customer.customerCode.ifBlank { "MWF-${(1000..9999).random()}" }
            val payload = mutableMapOf<String, Any>(
                "ownerUid" to ownerUid,
                "branchId" to customer.branchId.ifBlank { "main" },
                "customerCode" to code,
                "name" to customer.name.trim(),
                "mobile" to customer.mobile.trim(),
                "mobileE164" to (normalizeIndianPhoneToE164(customer.mobile) ?: ""),
                "whatsappNumber" to customer.whatsappNumber.ifBlank { customer.mobile }.trim(),
                "address" to customer.address.trim(),
                "area" to customer.area.trim(),
                "mapLocationUrl" to customer.mapLocationUrl.trim(),
                "category" to customer.category,
                "deliverySchedule" to customer.deliverySchedule,
                "pricePerJar" to customer.pricePerJar.coerceAtLeast(0.0),
                "openingBalance" to customer.openingBalance,
                "currentBalance" to if (customer.id.isBlank()) customer.openingBalance else customer.currentBalance,
                "pendingEmptyJars" to customer.pendingEmptyJars.coerceAtLeast(0L),
                "assignedDeliveryBoyId" to customer.assignedDeliveryBoyId,
                "assignedDeliveryBoyName" to customer.assignedDeliveryBoyName,
                "staffUids" to customer.staffUids,
                "customerUid" to customer.customerUid,
                "customerEmail" to customer.customerEmail.trim().lowercase(Locale.US),
                "notes" to customer.notes.trim(),
                "status" to customer.status,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (customer.id.isBlank()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
                logActivity(businessId, ownerUid, uid, "ADD_CUSTOMER", "Added ${customer.name} ($code)")
            } else {
                docRef.update(payload).await()
                logActivity(businessId, ownerUid, uid, "UPDATE_CUSTOMER", "Updated ${customer.name}")
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomer(businessId: String, customerId: String): Result<Unit> {
        val path = "businesses/$businessId/customers/$customerId"
        return try {
            requireUserId()
            db.collection("businesses").document(businessId)
                .collection("customers").document(customerId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- DELIVERIES (OFFLINE SAFE DETERMINISTIC ID + ATOMIC BALANCE & JAR UPDATE) ---

    fun observeDeliveries(businessId: String, ownerUid: String, role: UserRole): Flow<List<Delivery>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/deliveries"
        val query = when (role) {
            UserRole.OWNER -> db.collection("businesses").document(businessId).collection("deliveries")
                .whereEqualTo("ownerUid", ownerUid)
            UserRole.DELIVERY_BOY -> db.collection("businesses").document(businessId).collection("deliveries")
                .whereArrayContains("staffUids", uid)
            UserRole.CUSTOMER -> db.collection("businesses").document(businessId).collection("deliveries")
                .whereEqualTo("customerUid", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(Delivery::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.dateKey }
                }
                .wrapFirestoreErrors(path, uid)
        )
    }

    data class BulkDeliveryItemInput(
        val customer: Customer,
        val fullJarsDelivered: Long,
        val emptyJarsReturned: Long,
        val cashCollected: Double,
        val onlineCollected: Double,
        val deliveryType: com.example.data.model.DeliveryType = com.example.data.model.DeliveryType.HOME_DELIVERY,
        val deliveryTimeSlot: String = com.example.data.model.DeliveryTimeSlot.MORNING.label,
        val existingDelivery: Delivery? = null
    )

    data class BulkDeliveryResult(
        val savedDeliveries: List<Delivery>,
        val totalFullJars: Long,
        val totalEmptyReturned: Long,
        val totalRupeesCollected: Double
    )

    /**
     * Records a daily water delivery atomically.
     * Uses deterministic ID (${branchId}_${customerId}_${dateKey}) to prevent duplicate entries
     * during offline synchronization.
     */
    suspend fun recordDelivery(
        businessId: String,
        business: Business,
        customer: Customer,
        dateKey: String,
        fullJarsDelivered: Long,
        emptyJarsReturned: Long,
        cashCollected: Double,
        onlineCollected: Double,
        deliveryStatus: DeliveryStatus,
        deliveryBoyId: String,
        deliveryBoyName: String,
        whatsappSent: Boolean,
        notes: String = "",
        deliveryType: com.example.data.model.DeliveryType = com.example.data.model.DeliveryType.HOME_DELIVERY,
        deliveryTimeSlot: String = com.example.data.model.DeliveryTimeSlot.MORNING.label,
        existingDelivery: Delivery? = null,
        includeDeliveryFee: Boolean = true
    ): Result<Delivery> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val branchId = customer.branchId.ifBlank { "main" }
        val deterministicId = "${branchId}_${customer.id}_${dateKey}"
        val path = "businesses/$businessId/deliveries/$deterministicId"

        return try {
            val rate = if (deliveryType == com.example.data.model.DeliveryType.PLANT_PICKUP) {
                business.plantPickupPrice.takeIf { it > 0.0 } ?: customer.pricePerJar
            } else {
                customer.pricePerJar
            }
            val delivFee = if (includeDeliveryFee && deliveryType == com.example.data.model.DeliveryType.HOME_DELIVERY && fullJarsDelivered > 0L) {
                business.homeDeliveryFee
            } else {
                0.0
            }
            val totalAmount = if (deliveryStatus == DeliveryStatus.SKIPPED) 0.0 else (fullJarsDelivered * rate) + delivFee
            val collectedTotal = cashCollected + onlineCollected
            val paymentStatus = when {
                collectedTotal >= totalAmount && totalAmount > 0.0 -> PaymentStatus.PAID
                collectedTotal > 0.0 -> PaymentStatus.PARTIAL
                totalAmount == 0.0 -> PaymentStatus.PAID
                else -> PaymentStatus.CREDIT
            }

            val prevFull = existingDelivery?.fullJarsDelivered ?: 0L
            val prevEmpty = existingDelivery?.emptyJarsReturned ?: 0L
            val prevTotalAmt = existingDelivery?.totalAmount ?: 0.0
            val prevCash = existingDelivery?.cashCollected ?: 0.0
            val prevOnline = existingDelivery?.onlineCollected ?: 0.0
            val prevCollected = prevCash + prevOnline

            val deltaFull = fullJarsDelivered - prevFull
            val deltaEmpty = emptyJarsReturned - prevEmpty
            val deltaBalance = (totalAmount - collectedTotal) - (prevTotalAmt - prevCollected)

            val newPendingEmpty = (customer.pendingEmptyJars + deltaFull - deltaEmpty).coerceAtLeast(0L)
            val newCustomerBalance = customer.currentBalance + deltaBalance

            val bizRef = db.collection("businesses").document(businessId)
            val custRef = bizRef.collection("customers").document(customer.id)
            val delivRef = bizRef.collection("deliveries").document(deterministicId)

            val staffList = (customer.staffUids + uid).distinct().take(10)

            val batch = db.batch()
            val delivPayload = mutableMapOf<String, Any>(
                "ownerUid" to business.ownerUid,
                "branchId" to branchId,
                "customerId" to customer.id,
                "customerUid" to customer.customerUid,
                "customerName" to customer.name,
                "customerMobile" to customer.mobile,
                "area" to customer.area,
                "dateKey" to dateKey,
                "deliveryType" to deliveryType.name,
                "deliveryTimeSlot" to deliveryTimeSlot,
                "fullJarsDelivered" to fullJarsDelivered,
                "emptyJarsReturned" to emptyJarsReturned,
                "pendingEmptyJarsAfter" to newPendingEmpty,
                "pricePerJar" to rate,
                "deliveryChargeApplied" to delivFee,
                "totalAmount" to totalAmount,
                "cashCollected" to cashCollected,
                "onlineCollected" to onlineCollected,
                "paymentStatus" to paymentStatus.name,
                "deliveryStatus" to deliveryStatus.name,
                "deliveryBoyId" to deliveryBoyId,
                "deliveryBoyName" to deliveryBoyName,
                "staffUids" to staffList,
                "whatsappSent" to whatsappSent,
                "notes" to notes,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (existingDelivery == null) {
                delivPayload["createdAt"] = FieldValue.serverTimestamp()
                batch.set(delivRef, delivPayload)
            } else {
                batch.update(delivRef, delivPayload)
            }

            batch.update(
                custRef,
                mapOf(
                    "currentBalance" to newCustomerBalance,
                    "pendingEmptyJars" to newPendingEmpty,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Update plant jar availability and append to inventory ledger
            val updatedFullAvail = (business.fullJarsAvailable - deltaFull).coerceAtLeast(0L)
            val updatedEmptyAvail = (business.emptyJarsAvailable + deltaEmpty).coerceAtLeast(0L)
            batch.update(
                bizRef,
                mapOf(
                    "fullJarsAvailable" to updatedFullAvail,
                    "emptyJarsAvailable" to updatedEmptyAvail,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            if (deltaFull != 0L || deltaEmpty != 0L) {
                batch.set(
                    bizRef.collection("inventory").document(),
                    mapOf(
                        "ownerUid" to business.ownerUid,
                        "branchId" to branchId,
                        "dateKey" to dateKey,
                        "eventType" to "DELIVERY_MOVEMENT",
                        "deltaFull" to (-deltaFull),
                        "deltaEmpty" to deltaEmpty,
                        "totalJarsOwnedAfter" to business.totalJarsOwned,
                        "fullJarsAfter" to updatedFullAvail,
                        "emptyJarsAfter" to updatedEmptyAvail,
                        "damagedJarsAfter" to business.damagedJars,
                        "lostJarsAfter" to business.lostJars,
                        "recordedByUid" to uid,
                        "recordedByName" to deliveryBoyName.ifBlank { "Staff" },
                        "notes" to "Delivery to ${customer.name} ($fullJarsDelivered full, $emptyJarsReturned empty)",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // Record instant cash/UPI payment if collected on delivery
            fun addPaymentCreate(docId: String, amount: Double, method: PaymentMethod, noteText: String) {
                if (amount <= 0.0) return
                val payRef = bizRef.collection("payments").document(docId)
                batch.set(
                    payRef,
                    mapOf(
                        "ownerUid" to business.ownerUid,
                        "branchId" to branchId,
                        "customerId" to customer.id,
                        "customerUid" to customer.customerUid,
                        "customerName" to customer.name,
                        "dateKey" to dateKey,
                        "amount" to amount,
                        "method" to method.name,
                        "paymentType" to if (amount >= totalAmount && totalAmount > 0.0) PaymentType.REGULAR.name else PaymentType.PARTIAL.name,
                        "status" to PaymentVerificationStatus.CONFIRMED.name,
                        "referenceId" to "DELIVERY-$dateKey",
                        "recordedByUid" to uid,
                        "recordedByName" to deliveryBoyName.ifBlank { "Staff" },
                        "whatsappSent" to whatsappSent,
                        "notes" to noteText,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (existingDelivery == null) {
                addPaymentCreate("deliv_cash_$deterministicId", cashCollected, PaymentMethod.CASH, "Collected during delivery")
                addPaymentCreate("deliv_online_$deterministicId", onlineCollected, PaymentMethod.UPI, "UPI collected during delivery")
            } else {
                val deltaCash = cashCollected - prevCash
                val deltaOnline = onlineCollected - prevOnline
                val tsSuffix = System.currentTimeMillis()
                if (deltaCash > 0.009) {
                    addPaymentCreate("deliv_cash_adj_${deterministicId}_$tsSuffix", deltaCash, PaymentMethod.CASH, "Additional cash on delivery update")
                }
                if (deltaOnline > 0.009) {
                    addPaymentCreate("deliv_upi_adj_${deterministicId}_$tsSuffix", deltaOnline, PaymentMethod.UPI, "Additional UPI on delivery update")
                }
            }

            batch.commit().await()

            val resultDelivery = Delivery(
                id = deterministicId,
                ownerUid = business.ownerUid,
                branchId = branchId,
                customerId = customer.id,
                customerUid = customer.customerUid,
                customerName = customer.name,
                customerMobile = customer.mobile,
                area = customer.area,
                dateKey = dateKey,
                deliveryType = deliveryType.name,
                deliveryTimeSlot = deliveryTimeSlot,
                fullJarsDelivered = fullJarsDelivered,
                emptyJarsReturned = emptyJarsReturned,
                pendingEmptyJarsAfter = newPendingEmpty,
                pricePerJar = rate,
                deliveryChargeApplied = delivFee,
                totalAmount = totalAmount,
                cashCollected = cashCollected,
                onlineCollected = onlineCollected,
                paymentStatus = paymentStatus.name,
                deliveryStatus = deliveryStatus.name,
                deliveryBoyId = deliveryBoyId,
                deliveryBoyName = deliveryBoyName,
                staffUids = staffList,
                whatsappSent = whatsappSent,
                notes = notes
            )
            Result.success(resultDelivery)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Submits multiple customer deliveries & payments from Bulk Delivery in atomic WriteBatches.
     */
    suspend fun recordBulkDeliveries(
        businessId: String,
        business: Business,
        dateKey: String,
        items: List<BulkDeliveryItemInput>,
        deliveryBoyId: String,
        deliveryBoyName: String,
        includeDeliveryFee: Boolean = false
    ): Result<BulkDeliveryResult> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (items.isEmpty()) {
            return Result.success(BulkDeliveryResult(emptyList(), 0L, 0L, 0.0))
        }
        val path = "businesses/$businessId/deliveries"
        return try {
            val bizRef = db.collection("businesses").document(businessId)
            val savedList = mutableListOf<Delivery>()
            var runningFullAvail = business.fullJarsAvailable
            var runningEmptyAvail = business.emptyJarsAvailable
            var totalFullSum = 0L
            var totalEmptySum = 0L
            var totalRupeesSum = 0.0
            val tsBase = System.currentTimeMillis()

            items.chunked(90).forEachIndexed { chunkIdx, chunk ->
                val batch = db.batch()
                var chunkDeltaFull = 0L
                var chunkDeltaEmpty = 0L

                chunk.forEachIndexed { idx, item ->
                    val customer = item.customer
                    val existingDelivery = item.existingDelivery
                    val branchId = customer.branchId.ifBlank { "main" }
                    val deterministicId = "${branchId}_${customer.id}_${dateKey}"
                    val rate = if (item.deliveryType == com.example.data.model.DeliveryType.PLANT_PICKUP) {
                        business.plantPickupPrice.takeIf { it > 0.0 } ?: customer.pricePerJar
                    } else {
                        customer.pricePerJar
                    }
                    val delivFee = if (includeDeliveryFee && item.deliveryType == com.example.data.model.DeliveryType.HOME_DELIVERY && item.fullJarsDelivered > 0L) {
                        business.homeDeliveryFee
                    } else {
                        0.0
                    }
                    val totalAmount = (item.fullJarsDelivered * rate) + delivFee
                    val collectedTotal = item.cashCollected + item.onlineCollected
                    val paymentStatus = when {
                        collectedTotal >= totalAmount && totalAmount > 0.0 -> PaymentStatus.PAID
                        collectedTotal > 0.0 -> PaymentStatus.PARTIAL
                        totalAmount == 0.0 -> PaymentStatus.PAID
                        else -> PaymentStatus.CREDIT
                    }

                    val prevFull = existingDelivery?.fullJarsDelivered ?: 0L
                    val prevEmpty = existingDelivery?.emptyJarsReturned ?: 0L
                    val prevTotalAmt = existingDelivery?.totalAmount ?: 0.0
                    val prevCash = existingDelivery?.cashCollected ?: 0.0
                    val prevOnline = existingDelivery?.onlineCollected ?: 0.0
                    val prevCollected = prevCash + prevOnline

                    val deltaFull = item.fullJarsDelivered - prevFull
                    val deltaEmpty = item.emptyJarsReturned - prevEmpty
                    val deltaBalance = (totalAmount - collectedTotal) - (prevTotalAmt - prevCollected)

                    chunkDeltaFull += deltaFull
                    chunkDeltaEmpty += deltaEmpty
                    totalFullSum += item.fullJarsDelivered
                    totalEmptySum += item.emptyJarsReturned
                    totalRupeesSum += collectedTotal

                    val newPendingEmpty = (customer.pendingEmptyJars + deltaFull - deltaEmpty).coerceAtLeast(0L)
                    val newCustomerBalance = customer.currentBalance + deltaBalance
                    val staffList = (customer.staffUids + uid).distinct().take(10)

                    val delivRef = bizRef.collection("deliveries").document(deterministicId)
                    val custRef = bizRef.collection("customers").document(customer.id)

                    val delivPayload = mutableMapOf<String, Any>(
                        "ownerUid" to business.ownerUid,
                        "branchId" to branchId,
                        "customerId" to customer.id,
                        "customerUid" to customer.customerUid,
                        "customerName" to customer.name,
                        "customerMobile" to customer.mobile,
                        "area" to customer.area,
                        "dateKey" to dateKey,
                        "deliveryType" to item.deliveryType.name,
                        "deliveryTimeSlot" to item.deliveryTimeSlot,
                        "fullJarsDelivered" to item.fullJarsDelivered,
                        "emptyJarsReturned" to item.emptyJarsReturned,
                        "pendingEmptyJarsAfter" to newPendingEmpty,
                        "pricePerJar" to rate,
                        "deliveryChargeApplied" to delivFee,
                        "totalAmount" to totalAmount,
                        "cashCollected" to item.cashCollected,
                        "onlineCollected" to item.onlineCollected,
                        "paymentStatus" to paymentStatus.name,
                        "deliveryStatus" to DeliveryStatus.COMPLETED.name,
                        "deliveryBoyId" to deliveryBoyId,
                        "deliveryBoyName" to deliveryBoyName,
                        "staffUids" to staffList,
                        "whatsappSent" to (existingDelivery?.whatsappSent ?: false),
                        "notes" to "Bulk delivery entry",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (existingDelivery == null) {
                        delivPayload["createdAt"] = FieldValue.serverTimestamp()
                        batch.set(delivRef, delivPayload)
                    } else {
                        batch.update(delivRef, delivPayload)
                    }

                    batch.update(
                        custRef,
                        mapOf(
                            "currentBalance" to newCustomerBalance,
                            "pendingEmptyJars" to newPendingEmpty,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )

                    fun addBulkPayment(docId: String, amount: Double, method: PaymentMethod, noteText: String) {
                        if (amount <= 0.0) return
                        val payRef = bizRef.collection("payments").document(docId)
                        batch.set(
                            payRef,
                            mapOf(
                                "ownerUid" to business.ownerUid,
                                "branchId" to branchId,
                                "customerId" to customer.id,
                                "customerUid" to customer.customerUid,
                                "customerName" to customer.name,
                                "dateKey" to dateKey,
                                "amount" to amount,
                                "method" to method.name,
                                "paymentType" to if (amount >= totalAmount && totalAmount > 0.0) PaymentType.REGULAR.name else PaymentType.PARTIAL.name,
                                "status" to PaymentVerificationStatus.CONFIRMED.name,
                                "referenceId" to "BULK-$dateKey",
                                "recordedByUid" to uid,
                                "recordedByName" to deliveryBoyName.ifBlank { "Staff" },
                                "whatsappSent" to false,
                                "notes" to noteText,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }

                    if (existingDelivery == null) {
                        addBulkPayment("deliv_cash_$deterministicId", item.cashCollected, PaymentMethod.CASH, "Bulk delivery cash received")
                        addBulkPayment("deliv_online_$deterministicId", item.onlineCollected, PaymentMethod.UPI, "Bulk delivery UPI received")
                    } else {
                        val deltaCash = item.cashCollected - prevCash
                        val deltaOnline = item.onlineCollected - prevOnline
                        if (deltaCash > 0.009) {
                            addBulkPayment("deliv_cash_adj_${deterministicId}_${tsBase}_${chunkIdx}_$idx", deltaCash, PaymentMethod.CASH, "Bulk delivery updated cash")
                        }
                        if (deltaOnline > 0.009) {
                            addBulkPayment("deliv_upi_adj_${deterministicId}_${tsBase}_${chunkIdx}_$idx", deltaOnline, PaymentMethod.UPI, "Bulk delivery updated UPI")
                        }
                    }

                    savedList += Delivery(
                        id = deterministicId,
                        ownerUid = business.ownerUid,
                        branchId = branchId,
                        customerId = customer.id,
                        customerUid = customer.customerUid,
                        customerName = customer.name,
                        customerMobile = customer.mobile,
                        area = customer.area,
                        dateKey = dateKey,
                        deliveryType = item.deliveryType.name,
                        deliveryTimeSlot = item.deliveryTimeSlot,
                        fullJarsDelivered = item.fullJarsDelivered,
                        emptyJarsReturned = item.emptyJarsReturned,
                        pendingEmptyJarsAfter = newPendingEmpty,
                        pricePerJar = rate,
                        deliveryChargeApplied = delivFee,
                        totalAmount = totalAmount,
                        cashCollected = item.cashCollected,
                        onlineCollected = item.onlineCollected,
                        paymentStatus = paymentStatus.name,
                        deliveryStatus = DeliveryStatus.COMPLETED.name,
                        deliveryBoyId = deliveryBoyId,
                        deliveryBoyName = deliveryBoyName,
                        staffUids = staffList,
                        whatsappSent = existingDelivery?.whatsappSent ?: false,
                        notes = "Bulk delivery entry"
                    )
                }

                runningFullAvail = (runningFullAvail - chunkDeltaFull).coerceAtLeast(0L)
                runningEmptyAvail = (runningEmptyAvail + chunkDeltaEmpty).coerceAtLeast(0L)
                batch.update(
                    bizRef,
                    mapOf(
                        "fullJarsAvailable" to runningFullAvail,
                        "emptyJarsAvailable" to runningEmptyAvail,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (chunkDeltaFull != 0L || chunkDeltaEmpty != 0L) {
                    batch.set(
                        bizRef.collection("inventory").document(),
                        mapOf(
                            "ownerUid" to business.ownerUid,
                            "branchId" to "main",
                            "dateKey" to dateKey,
                            "eventType" to "DELIVERY_MOVEMENT",
                            "deltaFull" to (-chunkDeltaFull),
                            "deltaEmpty" to chunkDeltaEmpty,
                            "totalJarsOwnedAfter" to business.totalJarsOwned,
                            "fullJarsAfter" to runningFullAvail,
                            "emptyJarsAfter" to runningEmptyAvail,
                            "damagedJarsAfter" to business.damagedJars,
                            "lostJarsAfter" to business.lostJars,
                            "recordedByUid" to uid,
                            "recordedByName" to deliveryBoyName.ifBlank { "Staff" },
                            "notes" to "Bulk delivery batch (${chunk.size} customers)",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }

            Result.success(
                BulkDeliveryResult(
                    savedDeliveries = savedList,
                    totalFullJars = totalFullSum,
                    totalEmptyReturned = totalEmptySum,
                    totalRupeesCollected = totalRupeesSum
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- PAYMENTS ---

    fun observePayments(businessId: String, ownerUid: String, role: UserRole): Flow<List<Payment>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/payments"
        val query = when (role) {
            UserRole.OWNER -> db.collection("businesses").document(businessId).collection("payments")
                .whereEqualTo("ownerUid", ownerUid)
            UserRole.DELIVERY_BOY -> db.collection("businesses").document(businessId).collection("payments")
                .whereEqualTo("recordedByUid", uid)
            UserRole.CUSTOMER -> db.collection("businesses").document(businessId).collection("payments")
                .whereEqualTo("customerUid", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(Payment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.dateKey }
                }
                .wrapFirestoreErrors(path, uid)
        )
    }

    suspend fun recordPayment(
        businessId: String,
        ownerUid: String,
        customer: Customer,
        amount: Double,
        method: PaymentMethod,
        paymentType: PaymentType,
        status: PaymentVerificationStatus,
        referenceId: String,
        dateKey: String,
        recordedByName: String,
        notes: String = ""
    ): Result<Payment> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "businesses/$businessId/payments"
        return try {
            require(amount > 0.0) { "Amount must be greater than zero" }
            val bizRef = db.collection("businesses").document(businessId)
            val payRef = bizRef.collection("payments").document()
            val custRef = bizRef.collection("customers").document(customer.id)

            val batch = db.batch()
            batch.set(
                payRef,
                mapOf(
                    "ownerUid" to ownerUid,
                    "branchId" to customer.branchId.ifBlank { "main" },
                    "customerId" to customer.id,
                    "customerUid" to customer.customerUid,
                    "customerName" to customer.name,
                    "dateKey" to dateKey,
                    "amount" to amount,
                    "method" to method.name,
                    "paymentType" to paymentType.name,
                    "status" to status.name,
                    "referenceId" to referenceId.trim(),
                    "recordedByUid" to uid,
                    "recordedByName" to recordedByName,
                    "whatsappSent" to false,
                    "notes" to notes.trim(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            // Only adjust customer balance when CONFIRMED (never auto-confirm customer QR scan!)
            if (status == PaymentVerificationStatus.CONFIRMED) {
                batch.update(
                    custRef,
                    mapOf(
                        "currentBalance" to (customer.currentBalance - amount),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(
                Payment(
                    id = payRef.id,
                    ownerUid = ownerUid,
                    branchId = customer.branchId.ifBlank { "main" },
                    customerId = customer.id,
                    customerUid = customer.customerUid,
                    customerName = customer.name,
                    dateKey = dateKey,
                    amount = amount,
                    method = method.name,
                    paymentType = paymentType.name,
                    status = status.name,
                    referenceId = referenceId.trim(),
                    recordedByUid = uid,
                    recordedByName = recordedByName
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun verifyCustomerPayment(
        businessId: String,
        payment: Payment,
        customer: Customer?,
        approve: Boolean
    ): Result<Unit> {
        val path = "businesses/$businessId/payments/${payment.id}"
        return try {
            requireUserId()
            val bizRef = db.collection("businesses").document(businessId)
            val payRef = bizRef.collection("payments").document(payment.id)
            val newStatus = if (approve) PaymentVerificationStatus.CONFIRMED else PaymentVerificationStatus.REJECTED

            val batch = db.batch()
            batch.update(
                payRef,
                mapOf("status" to newStatus.name, "updatedAt" to FieldValue.serverTimestamp())
            )
            if (approve && customer != null && payment.status != PaymentVerificationStatus.CONFIRMED.name) {
                batch.update(
                    bizRef.collection("customers").document(customer.id),
                    mapOf(
                        "currentBalance" to (customer.currentBalance - payment.amount),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- BILLS ---

    fun observeBills(businessId: String, ownerUid: String, role: UserRole): Flow<List<Bill>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/bills"
        val query = if (role == UserRole.OWNER) {
            db.collection("businesses").document(businessId).collection("bills")
                .whereEqualTo("ownerUid", ownerUid)
        } else {
            db.collection("businesses").document(businessId).collection("bills")
                .whereEqualTo("customerUid", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(Bill::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.endDate }
                }
                .wrapFirestoreErrors(path, uid)
        )
    }

    suspend fun generateBillForCustomer(
        businessId: String,
        ownerUid: String,
        customer: Customer,
        cycle: BillingCycle,
        startDate: String,
        endDate: String,
        deliveries: List<Delivery>,
        payments: List<Payment>
    ): Result<Bill> {
        val path = "businesses/$businessId/bills"
        return try {
            requireUserId()
            val periodDeliveries = deliveries.filter {
                it.customerId == customer.id && it.dateKey >= startDate && it.dateKey <= endDate
            }
            val periodPayments = payments.filter {
                it.customerId == customer.id &&
                    it.dateKey >= startDate &&
                    it.dateKey <= endDate &&
                    it.status == PaymentVerificationStatus.CONFIRMED.name
            }
            val totalJars = periodDeliveries.sumOf { it.fullJarsDelivered }
            val periodAmount = periodDeliveries.sumOf { it.totalAmount }
            val paidAmount = periodPayments.sumOf { it.amount }
            val closing = customer.currentBalance
            val previous = (closing - periodAmount + paidAmount)
            val billStatus = when {
                closing <= 0.0 -> BillStatus.PAID
                paidAmount > 0.0 -> BillStatus.PARTIAL
                else -> BillStatus.UNPAID
            }
            val billNumber = "INV-${endDate.replace("-", "")}-${customer.customerCode}"
            val docRef = db.collection("businesses").document(businessId).collection("bills").document()

            docRef.set(
                mapOf(
                    "ownerUid" to ownerUid,
                    "branchId" to customer.branchId.ifBlank { "main" },
                    "customerId" to customer.id,
                    "customerUid" to customer.customerUid,
                    "customerName" to customer.name,
                    "billNumber" to billNumber,
                    "billingCycle" to cycle.name,
                    "startDate" to startDate,
                    "endDate" to endDate,
                    "totalJars" to totalJars,
                    "totalAmount" to periodAmount,
                    "previousBalance" to previous,
                    "paymentsReceived" to paidAmount,
                    "closingBalance" to closing,
                    "status" to billStatus.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(
                Bill(
                    id = docRef.id,
                    ownerUid = ownerUid,
                    branchId = customer.branchId.ifBlank { "main" },
                    customerId = customer.id,
                    customerUid = customer.customerUid,
                    customerName = customer.name,
                    billNumber = billNumber,
                    billingCycle = cycle.name,
                    startDate = startDate,
                    endDate = endDate,
                    totalJars = totalJars,
                    totalAmount = periodAmount,
                    previousBalance = previous,
                    paymentsReceived = paidAmount,
                    closingBalance = closing,
                    status = billStatus.name
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- EXPENSES (OWNER ONLY) ---

    fun observeExpenses(businessId: String, ownerUid: String): Flow<List<Expense>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/expenses"
        emitAll(
            db.collection("businesses").document(businessId).collection("expenses")
                .whereEqualTo("ownerUid", ownerUid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Expense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.dateKey }
                }
                .wrapFirestoreErrors(path, uid)
        )
    }

    suspend fun addExpense(
        businessId: String,
        ownerUid: String,
        branchId: String,
        dateKey: String,
        category: ExpenseCategory,
        title: String,
        amount: Double,
        paymentMethod: String,
        notes: String
    ): Result<Unit> {
        val path = "businesses/$businessId/expenses"
        return try {
            requireUserId()
            require(amount > 0.0) { "Amount must be positive" }
            db.collection("businesses").document(businessId).collection("expenses").document()
                .set(
                    mapOf(
                        "ownerUid" to ownerUid,
                        "branchId" to branchId.ifBlank { "main" },
                        "dateKey" to dateKey,
                        "category" to category.name,
                        "title" to title.trim(),
                        "amount" to amount,
                        "paymentMethod" to paymentMethod,
                        "notes" to notes.trim(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteExpense(businessId: String, expenseId: String): Result<Unit> {
        val path = "businesses/$businessId/expenses/$expenseId"
        return try {
            requireUserId()
            db.collection("businesses").document(businessId)
                .collection("expenses").document(expenseId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- WHATSAPP LOGS ---

    fun observeWhatsAppLogs(businessId: String, ownerUid: String): Flow<List<WhatsAppLog>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/whatsapp_logs"
        emitAll(
            db.collection("businesses").document(businessId).collection("whatsapp_logs")
                .whereEqualTo("ownerUid", ownerUid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(WhatsAppLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.dateKey }
                }
                .wrapFirestoreErrors(path, uid)
        )
    }

    suspend fun logWhatsAppMessage(
        businessId: String,
        ownerUid: String,
        branchId: String,
        customer: Customer,
        messageType: WhatsAppMessageType,
        messageBody: String,
        qrAttached: Boolean,
        status: WhatsAppLogStatus,
        dateKey: String,
        errorMessage: String = ""
    ): Result<Unit> {
        val dedupeKey = "${customer.id}_${dateKey}_${messageType.name}"
        val docId = dedupeKey.take(120)
        val path = "businesses/$businessId/whatsapp_logs/$docId"
        return try {
            requireUserId()
            val ref = db.collection("businesses").document(businessId)
                .collection("whatsapp_logs").document(docId)
            val existing = ref.get().await()
            val payload = mutableMapOf<String, Any>(
                "ownerUid" to ownerUid,
                "branchId" to branchId.ifBlank { "main" },
                "customerId" to customer.id,
                "customerName" to customer.name,
                "phone" to customer.whatsappNumber.ifBlank { customer.mobile },
                "messageType" to messageType.name,
                "messageBody" to messageBody.take(3900),
                "qrAttached" to qrAttached,
                "status" to status.name,
                "dedupeKey" to dedupeKey,
                "errorMessage" to errorMessage.take(480),
                "dateKey" to dateKey,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (existing.exists()) {
                ref.update(payload).await()
            } else {
                payload["createdAt"] = FieldValue.serverTimestamp()
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- CUSTOMER REQUESTS & NOTIFICATIONS ---

    fun observeCustomerRequests(businessId: String, ownerUid: String, role: UserRole): Flow<List<CustomerRequest>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/customer_requests"
        val query = if (role == UserRole.OWNER) {
            db.collection("businesses").document(businessId).collection("customer_requests")
                .whereEqualTo("ownerUid", ownerUid)
        } else {
            db.collection("businesses").document(businessId).collection("customer_requests")
                .whereEqualTo("customerUid", uid)
        }
        emitAll(
            query.snapshots()
                .map { it.toObjects(CustomerRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .wrapFirestoreErrors(path, uid)
        )
    }

    suspend fun submitCustomerRequest(
        businessId: String,
        ownerUid: String,
        customer: Customer,
        type: CustomerRequestType,
        requestedJars: Long,
        message: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "businesses/$businessId/customer_requests"
        return try {
            db.collection("businesses").document(businessId).collection("customer_requests").document()
                .set(
                    mapOf(
                        "ownerUid" to ownerUid,
                        "branchId" to customer.branchId.ifBlank { "main" },
                        "customerId" to customer.id,
                        "customerUid" to uid,
                        "customerName" to customer.name,
                        "requestType" to type.name,
                        "requestedJars" to requestedJars.coerceAtLeast(0L),
                        "message" to message.trim(),
                        "status" to RequestStatus.OPEN.name,
                        "adminReply" to "",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCustomerRequestStatus(
        businessId: String,
        requestId: String,
        status: RequestStatus,
        adminReply: String
    ): Result<Unit> {
        val path = "businesses/$businessId/customer_requests/$requestId"
        return try {
            requireUserId()
            db.collection("businesses").document(businessId)
                .collection("customer_requests").document(requestId)
                .update(
                    mapOf(
                        "status" to status.name,
                        "adminReply" to adminReply.trim(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeNotifications(businessId: String, ownerUid: String, role: UserRole): Flow<List<NotificationItem>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/notifications"
        val query = if (role == UserRole.OWNER) {
            db.collection("businesses").document(businessId).collection("notifications")
                .whereEqualTo("ownerUid", ownerUid)
        } else {
            db.collection("businesses").document(businessId).collection("notifications")
                .whereEqualTo("targetAll", true)
        }
        emitAll(
            query.snapshots()
                .map { it.toObjects(NotificationItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .wrapFirestoreErrors(path, uid)
        )
    }

    suspend fun sendNotification(
        businessId: String,
        ownerUid: String,
        branchId: String,
        title: String,
        body: String,
        type: String,
        customer: Customer? = null
    ): Result<Unit> {
        val path = "businesses/$businessId/notifications"
        return try {
            requireUserId()
            db.collection("businesses").document(businessId).collection("notifications").document()
                .set(
                    mapOf(
                        "ownerUid" to ownerUid,
                        "branchId" to branchId.ifBlank { "main" },
                        "customerId" to (customer?.id ?: ""),
                        "customerUid" to (customer?.customerUid ?: ""),
                        "targetAll" to (customer == null),
                        "type" to type,
                        "title" to title.trim(),
                        "body" to body.trim(),
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- ACTIVITY LOGS & JSON BACKUP ---

    fun observeActivityLogs(businessId: String, ownerUid: String): Flow<List<ActivityLog>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/activity_logs"
        emitAll(
            db.collection("businesses").document(businessId).collection("activity_logs")
                .whereEqualTo("ownerUid", ownerUid)
                .snapshots()
                .map { it.toObjects(ActivityLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .wrapFirestoreErrors(path, uid)
        )
    }

    private suspend fun logActivity(
        businessId: String,
        ownerUid: String,
        actorUid: String,
        action: String,
        details: String
    ) {
        try {
            val actorName = auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
                ?: auth.currentUser?.email?.takeIf { it.isNotBlank() }
                ?: auth.currentUser?.phoneNumber
                ?: "User"
            db.collection("businesses").document(businessId).collection("activity_logs").document()
                .set(
                    mapOf(
                        "ownerUid" to ownerUid,
                        "actorUid" to actorUid,
                        "actorName" to actorName,
                        "action" to action,
                        "details" to details.take(580),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
        } catch (_: Exception) {
            // Non-blocking audit log
        }
    }

    fun buildBackupJson(
        business: Business,
        customers: List<Customer>,
        deliveries: List<Delivery>,
        payments: List<Payment>,
        expenses: List<Expense>
    ): String {
        val root = JSONObject()
        root.put("exportedAt", todayDateKey())
        root.put("businessName", business.businessName)
        root.put("upiId", business.upiId)
        root.put("customers", JSONArray(customers.map { c ->
            JSONObject().apply {
                put("code", c.customerCode)
                put("name", c.name)
                put("mobile", c.mobile)
                put("area", c.area)
                put("address", c.address)
                put("pricePerJar", c.pricePerJar)
                put("currentBalance", c.currentBalance)
                put("pendingEmptyJars", c.pendingEmptyJars)
            }
        }))
        root.put("deliveriesCount", deliveries.size)
        root.put("paymentsCount", payments.size)
        root.put("expensesCount", expenses.size)
        return root.toString(2)
    }

    // --- BOOKINGS ---

    fun observeBookings(businessId: String, ownerUid: String): Flow<List<com.example.data.model.BookingRequest>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/bookings"
        emitAll(
            db.collection("businesses").document(businessId).collection("bookings")
                .whereEqualTo("ownerUid", ownerUid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(com.example.data.model.BookingRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdDateKey }
                }
                .wrapFirestoreErrors(path, uid)
        )
    }

    suspend fun saveCloudBooking(
        businessId: String,
        ownerUid: String,
        booking: com.example.data.model.BookingRequest
    ): Result<Unit> {
        val docId = booking.bookingNumber.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "bk_${System.currentTimeMillis()}" }
        val path = "businesses/$businessId/bookings/$docId"
        return try {
            requireUserId()
            db.collection("businesses").document(businessId).collection("bookings").document(docId)
                .set(
                    mapOf(
                        "ownerUid" to ownerUid,
                        "bookingNumber" to booking.bookingNumber,
                        "customerName" to booking.customerName.trim(),
                        "mobile" to booking.mobile.trim(),
                        "whatsappNumber" to booking.whatsappNumber.ifBlank { booking.mobile }.trim(),
                        "address" to booking.address.trim(),
                        "area" to booking.area.trim(),
                        "landmark" to booking.landmark.trim(),
                        "requiredJars" to booking.requiredJars.coerceAtLeast(1L),
                        "deliveryType" to booking.deliveryType,
                        "preferredTime" to booking.preferredTime,
                        "instructions" to booking.instructions.trim(),
                        "status" to booking.status,
                        "createdDateKey" to booking.createdDateKey.ifBlank { todayDateKey() },
                        "syncedToCloud" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBookingStatus(
        businessId: String,
        bookingId: String,
        status: com.example.data.model.BookingStatus
    ): Result<Unit> {
        val path = "businesses/$businessId/bookings/$bookingId"
        return try {
            requireUserId()
            db.collection("businesses").document(businessId).collection("bookings").document(bookingId)
                .update(
                    mapOf(
                        "status" to status.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun convertBookingToCustomer(
        businessId: String,
        ownerUid: String,
        booking: com.example.data.model.BookingRequest,
        existingCustomers: List<Customer>,
        defaultPrice: Double
    ): Result<String> {
        val cleanNewMobile = booking.mobile.filter { it.isDigit() }.takeLast(10)
        val duplicate = existingCustomers.firstOrNull {
            it.mobile.filter { ch -> ch.isDigit() }.takeLast(10) == cleanNewMobile && cleanNewMobile.isNotBlank()
        }
        if (duplicate != null) {
            return Result.failure(IllegalStateException("Customer already registered with mobile ${booking.mobile} (${duplicate.name}, ${duplicate.customerCode})"))
        }
        val newCustomer = Customer(
            branchId = "main",
            name = booking.customerName,
            mobile = booking.mobile,
            whatsappNumber = booking.whatsappNumber.ifBlank { booking.mobile },
            address = listOf(booking.address, booking.landmark).filter { it.isNotBlank() }.joinToString(", "),
            area = booking.area,
            pricePerJar = defaultPrice,
            notes = "Converted from Booking ${booking.bookingNumber}. Prefers ${booking.deliveryType} (${booking.preferredTime}). ${booking.instructions}".trim()
        )
        val saveRes = saveCustomer(businessId, ownerUid, newCustomer)
        if (saveRes.isSuccess && booking.id.isNotBlank()) {
            updateBookingStatus(businessId, booking.id, com.example.data.model.BookingStatus.CONVERTED)
        }
        return saveRes
    }

    // --- ANDROID APK RELEASE & DOWNLOAD MANAGEMENT ---

    fun observeApkReleases(businessId: String, ownerUid: String, role: UserRole): Flow<List<com.example.data.model.ApkRelease>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/apk_releases"
        val query = if (role == UserRole.OWNER) {
            db.collection("businesses").document(businessId).collection("apk_releases")
                .whereEqualTo("ownerUid", ownerUid)
        } else {
            db.collection("businesses").document(businessId).collection("apk_releases")
                .whereEqualTo("published", true)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(com.example.data.model.ApkRelease::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.versionCode }
                }
                .wrapFirestoreErrors(path, uid)
        )
    }

    fun observeApkDownloadLogs(businessId: String, ownerUid: String): Flow<List<com.example.data.model.ApkDownloadLog>> = flow {
        val uid = requireUserId()
        val path = "businesses/$businessId/apk_downloads"
        emitAll(
            db.collection("businesses").document(businessId).collection("apk_downloads")
                .whereEqualTo("ownerUid", ownerUid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(com.example.data.model.ApkDownloadLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .wrapFirestoreErrors(path, uid)
        )
    }

    suspend fun saveApkRelease(
        businessId: String,
        ownerUid: String,
        release: com.example.data.model.ApkRelease,
        previousReleases: List<com.example.data.model.ApkRelease>
    ): Result<Unit> {
        val docRef = if (release.id.isNotBlank()) {
            db.collection("businesses").document(businessId).collection("apk_releases").document(release.id)
        } else {
            db.collection("businesses").document(businessId).collection("apk_releases").document()
        }
        val path = "businesses/$businessId/apk_releases/${docRef.id}"
        return try {
            val uid = requireUserId()
            val uploaderName = auth.currentUser?.displayName ?: auth.currentUser?.email ?: "Admin"
            val payload = hashMapOf<String, Any>(
                "ownerUid" to ownerUid,
                "versionName" to release.versionName.trim().ifBlank { "1.0" },
                "versionCode" to release.versionCode.coerceAtLeast(1L),
                "releaseDate" to release.releaseDate.ifBlank { todayDateKey() },
                "downloadUrl" to release.downloadUrl.trim(),
                "localFileName" to release.localFileName.trim(),
                "fileSizeBytes" to release.fileSizeBytes.coerceAtLeast(0L),
                "updateNotes" to release.updateNotes.trim(),
                "published" to release.published,
                "isBackup" to release.isBackup,
                "uploadedByName" to uploaderName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (release.id.isBlank()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(payload).await()
            } else {
                docRef.update(payload).await()
            }

            // Preserve previous non-backup releases marked as backup when a newer published release is saved
            if (release.published) {
                previousReleases
                    .filter { it.id != docRef.id && !it.isBackup }
                    .forEach { old ->
                        db.collection("businesses").document(businessId)
                            .collection("apk_releases").document(old.id)
                            .update(mapOf("isBackup" to true, "updatedAt" to FieldValue.serverTimestamp()))
                            .await()
                    }
                updateBusinessSettings(
                    businessId,
                    mapOf(
                        "latestApkVersion" to release.versionName.trim().ifBlank { "1.0" },
                        "latestApkCode" to release.versionCode.coerceAtLeast(1L),
                        "latestApkUrl" to release.downloadUrl.trim(),
                        "latestApkFileName" to release.localFileName.trim(),
                        "latestApkNotes" to release.updateNotes.trim(),
                        "latestApkReleaseDate" to release.releaseDate.ifBlank { todayDateKey() },
                        "latestApkPublished" to true
                    )
                )
            }
            logActivity(businessId, ownerUid, uid, "APK_RELEASE_SAVED", "v${release.versionName} (${release.versionCode}) • published=${release.published}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleApkPublished(
        businessId: String,
        release: com.example.data.model.ApkRelease,
        publish: Boolean
    ): Result<Unit> {
        val path = "businesses/$businessId/apk_releases/${release.id}"
        return try {
            requireUserId()
            db.collection("businesses").document(businessId).collection("apk_releases").document(release.id)
                .update(
                    mapOf(
                        "published" to publish,
                        "isBackup" to !publish,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            updateBusinessSettings(
                businessId,
                if (publish) {
                    mapOf(
                        "latestApkVersion" to release.versionName,
                        "latestApkCode" to release.versionCode,
                        "latestApkUrl" to release.downloadUrl,
                        "latestApkFileName" to release.localFileName,
                        "latestApkNotes" to release.updateNotes,
                        "latestApkReleaseDate" to release.releaseDate,
                        "latestApkPublished" to true
                    )
                } else {
                    mapOf("latestApkPublished" to false)
                }
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun logApkDownload(
        businessId: String,
        ownerUid: String,
        releaseId: String,
        versionName: String,
        versionCode: Long,
        role: String,
        source: String
    ): Result<Unit> {
        val path = "businesses/$businessId/apk_downloads"
        return try {
            val uid = requireUserId()
            val userName = auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
                ?: auth.currentUser?.email?.takeIf { it.isNotBlank() }
                ?: auth.currentUser?.phoneNumber
                ?: "User"
            db.collection("businesses").document(businessId).collection("apk_downloads").document()
                .set(
                    mapOf(
                        "ownerUid" to ownerUid,
                        "releaseId" to releaseId,
                        "versionName" to versionName.ifBlank { "1.0" },
                        "versionCode" to versionCode.coerceAtLeast(1L),
                        "downloadedByUid" to uid,
                        "downloadedByName" to userName,
                        "role" to role,
                        "source" to source,
                        "dateKey" to todayDateKey(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- FIREBASE STORAGE & CLOUD FUNCTIONS HELPERS ---

    suspend fun uploadOriginalUpiQrToStorage(
        businessId: String,
        ownerUid: String,
        file: java.io.File,
        mimeType: String
    ): Result<StorageUploadResult> = storageService.uploadOriginalUpiQr(businessId, ownerUid, file, mimeType)

    suspend fun uploadBusinessLogoToStorage(
        businessId: String,
        ownerUid: String,
        file: java.io.File,
        mimeType: String
    ): Result<StorageUploadResult> = storageService.uploadBusinessLogo(businessId, ownerUid, file, mimeType)

    suspend fun uploadAndAttachBillPdf(
        businessId: String,
        ownerUid: String,
        customerId: String,
        customerUid: String,
        billId: String,
        billNumber: String,
        pdfFile: java.io.File
    ): Result<StorageUploadResult> {
        val uploadRes = storageService.uploadBillPdf(
            businessId = businessId,
            ownerUid = ownerUid,
            customerId = customerId,
            customerUid = customerUid,
            billNumber = billNumber,
            pdfFile = pdfFile
        )
        if (uploadRes.isSuccess) {
            val uploaded = uploadRes.getOrThrow()
            runCatching {
                db.collection("businesses").document(businessId)
                    .collection("bills").document(billId)
                    .update(
                        mapOf(
                            "pdfStoragePath" to uploaded.storagePath,
                            "pdfDownloadUrl" to uploaded.downloadUrl,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            }
        }
        return uploadRes
    }

    suspend fun sendWhatsAppViaCloudFunction(
        region: String,
        businessId: String,
        customer: Customer,
        messageType: WhatsAppMessageType,
        messageBody: String,
        attachQr: Boolean,
        dateKey: String,
        phoneNumberId: String
    ): Result<String> {
        val fn = if (region.isBlank() || region == FirebaseFunctionsService.DEFAULT_REGION) {
            functionsService
        } else {
            FirebaseFunctionsService(region)
        }
        return fn.sendWhatsAppNotification(
            businessId = businessId,
            customerId = customer.id,
            customerName = customer.name,
            branchId = customer.branchId,
            recipientPhone = customer.whatsappNumber.ifBlank { customer.mobile },
            messageType = messageType.name,
            messageBody = messageBody,
            attachQr = attachQr,
            dateKey = dateKey,
            phoneNumberId = phoneNumberId
        )
    }
}

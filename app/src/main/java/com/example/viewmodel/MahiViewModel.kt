package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.MahiRepository
import com.example.data.model.ActivityLog
import com.example.data.model.ApkDownloadLog
import com.example.data.model.ApkRelease
import com.example.data.model.Bill
import com.example.data.model.BillingCycle
import com.example.data.model.BookingRequest
import com.example.data.model.BookingStatus
import com.example.data.model.Branch
import com.example.data.model.Business
import com.example.data.model.Customer
import com.example.data.model.CustomerRequest
import com.example.data.model.CustomerRequestType
import com.example.data.model.Delivery
import com.example.data.model.DeliveryStatus
import com.example.data.model.DeliveryTimeSlot
import com.example.data.model.DeliveryType
import com.example.data.model.Expense
import com.example.data.model.ExpenseCategory
import com.example.data.model.InventoryEntry
import com.example.data.model.NotificationItem
import com.example.data.model.Payment
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentType
import com.example.data.model.PaymentVerificationStatus
import com.example.data.model.PermissionPolicy
import com.example.data.model.RequestStatus
import com.example.data.model.StaffMember
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.model.WhatsAppLog
import com.example.data.model.WhatsAppLogStatus
import com.example.data.model.WhatsAppMessageType
import com.example.localization.AppLanguage
import com.example.services.LocalBookingStore
import com.example.services.LocalNotificationHelper
import com.example.services.ParsedVoiceCommand
import com.example.services.PdfAndExcelExporter
import com.example.services.QrCodeStorage
import com.example.services.VoiceCommandEngine
import com.example.services.WhatsAppEngine
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MahiViewModel(
    private val repository: MahiRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _selectedBranchId = MutableStateFlow("ALL")
    val selectedBranchId: StateFlow<String> = _selectedBranchId.asStateFlow()

    private val _actionStatus = MutableStateFlow<String?>(null)
    val actionStatus: StateFlow<String?> = _actionStatus.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    fun clearStatus() {
        _actionStatus.value = null
    }

    fun setSelectedBranch(branchId: String) {
        _selectedBranchId.value = branchId
    }

    private fun <T> Flow<T>.toUiStateFlow(tag: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w("MahiVM-$tag", "Stream error", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load $tag"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .toUiStateFlow("UserProfile")

    val publicBusinessesState: StateFlow<UiState<List<Business>>> =
        repository.observePublicBusinesses()
            .toUiStateFlow("PublicBusinesses")

    private val activeContextFlow: Flow<Triple<String, String, UserRole>?> =
        userProfileState.flatMapLatest { state ->
            val profile = (state as? UiState.Success)?.data
            if (profile == null || profile.businessId.isBlank()) {
                flowOf(null)
            } else {
                repository.observeBusiness(profile.businessId).map { biz ->
                    if (biz != null) Triple(profile.businessId, biz.ownerUid, profile.roleEnum()) else null
                }
            }
        }

    val businessState: StateFlow<UiState<Business?>> =
        userProfileState.flatMapLatest { state ->
            val profile = (state as? UiState.Success)?.data
            if (profile == null || profile.businessId.isBlank()) flowOf(null)
            else repository.observeBusiness(profile.businessId)
        }.toUiStateFlow("Business")

    val branchesState: StateFlow<UiState<List<Branch>>> =
        activeContextFlow.flatMapLatest { ctx ->
            if (ctx == null || ctx.third != UserRole.OWNER) flowOf(emptyList())
            else repository.observeBranches(ctx.first, ctx.second)
        }.toUiStateFlow("Branches")

    val staffState: StateFlow<UiState<List<StaffMember>>> =
        activeContextFlow.flatMapLatest { ctx ->
            if (ctx == null || ctx.third == UserRole.CUSTOMER) flowOf(emptyList())
            else repository.observeStaff(ctx.first, ctx.second, ctx.third)
        }.toUiStateFlow("Staff")

    val customersState: StateFlow<UiState<List<Customer>>> =
        activeContextFlow.flatMapLatest { ctx ->
            if (ctx == null) flowOf(emptyList())
            else repository.observeCustomers(ctx.first, ctx.second, ctx.third)
        }.toUiStateFlow("Customers")

    val deliveriesState: StateFlow<UiState<List<Delivery>>> =
        activeContextFlow.flatMapLatest { ctx ->
            if (ctx == null) flowOf(emptyList())
            else repository.observeDeliveries(ctx.first, ctx.second, ctx.third)
        }.toUiStateFlow("Deliveries")

    val paymentsState: StateFlow<UiState<List<Payment>>> =
        activeContextFlow.flatMapLatest { ctx ->
            if (ctx == null) flowOf(emptyList())
            else repository.observePayments(ctx.first, ctx.second, ctx.third)
        }.toUiStateFlow("Payments")

    val billsState: StateFlow<UiState<List<Bill>>> =
        activeContextFlow.flatMapLatest { ctx ->
            if (ctx == null || ctx.third == UserRole.DELIVERY_BOY) flowOf(emptyList())
            else repository.observeBills(ctx.first, ctx.second, ctx.third)
        }.toUiStateFlow("Bills")

    val expensesState: StateFlow<UiState<List<Expense>>> =
        activeContextFlow.flatMapLatest { ctx ->
            if (ctx == null || ctx.third != UserRole.OWNER) flowOf(emptyList())
            else repository.observeExpenses(ctx.first, ctx.second)
        }.toUiStateFlow("Expenses")

    val whatsappLogsState: StateFlow<UiState<List<WhatsAppLog>>> =
        activeContextFlow.flatMapLatest { ctx ->
            if (ctx == null || ctx.third != UserRole.OWNER) flowOf(emptyList())
            else repository.observeWhatsAppLogs(ctx.first, ctx.second)
        }.toUiStateFlow("WhatsAppLogs")

    val customerRequestsState: StateFlow<UiState<List<CustomerRequest>>> =
        activeContextFlow.flatMapLatest { ctx ->
            if (ctx == null || ctx.third == UserRole.DELIVERY_BOY) flowOf(emptyList())
            else repository.observeCustomerRequests(ctx.first, ctx.second, ctx.third)
        }.toUiStateFlow("CustomerRequests")

    val notificationsState: StateFlow<UiState<List<NotificationItem>>> =
        activeContextFlow.flatMapLatest { ctx ->
            if (ctx == null) flowOf(emptyList())
            else repository.observeNotifications(ctx.first, ctx.second, ctx.third)
        }.toUiStateFlow("Notifications")

    val activityLogsState: StateFlow<UiState<List<ActivityLog>>> =
        activeContextFlow.flatMapLatest { ctx ->
            if (ctx == null || ctx.third != UserRole.OWNER) flowOf(emptyList())
            else repository.observeActivityLogs(ctx.first, ctx.second)
        }.toUiStateFlow("ActivityLogs")

    val bookingsState: StateFlow<UiState<List<BookingRequest>>> =
        activeContextFlow.flatMapLatest { ctx ->
            if (ctx == null || ctx.third == UserRole.CUSTOMER) flowOf(emptyList())
            else repository.observeBookings(ctx.first, ctx.second)
        }.toUiStateFlow("Bookings")

    val apkReleasesState: StateFlow<UiState<List<ApkRelease>>> =
        activeContextFlow.flatMapLatest { ctx ->
            if (ctx == null) flowOf(emptyList())
            else repository.observeApkReleases(ctx.first, ctx.second, ctx.third)
        }.toUiStateFlow("ApkReleases")

    val apkDownloadLogsState: StateFlow<UiState<List<ApkDownloadLog>>> =
        activeContextFlow.flatMapLatest { ctx ->
            if (ctx == null || ctx.third != UserRole.OWNER) flowOf(emptyList())
            else repository.observeApkDownloadLogs(ctx.first, ctx.second)
        }.toUiStateFlow("ApkDownloads")

    val inventoryEntriesState: StateFlow<UiState<List<InventoryEntry>>> =
        activeContextFlow.flatMapLatest { ctx ->
            if (ctx == null || ctx.third == UserRole.CUSTOMER) flowOf(emptyList())
            else repository.observeInventoryEntries(ctx.first, ctx.second, ctx.third)
        }.toUiStateFlow("InventoryEntries")

    val permissionsState: StateFlow<UiState<List<PermissionPolicy>>> =
        activeContextFlow.flatMapLatest { ctx ->
            if (ctx == null || ctx.third == UserRole.CUSTOMER) flowOf(emptyList())
            else repository.observePermissions(ctx.first, ctx.second, ctx.third)
        }.toUiStateFlow("Permissions")

    private val _voiceUiState = MutableStateFlow<UiState<ParsedVoiceCommand?>>(UiState.Success(null))
    val voiceUiState: StateFlow<UiState<ParsedVoiceCommand?>> = _voiceUiState.asStateFlow()

    fun parseVoiceCommand(utterance: String, customers: List<Customer>) {
        viewModelScope.launch {
            _voiceUiState.value = UiState.Loading
            val res = VoiceCommandEngine.parseVoiceCommandWithAi(utterance, customers)
            _voiceUiState.value = res.fold(
                onSuccess = { UiState.Success(it) },
                onFailure = { UiState.Error(it.localizedMessage ?: "AI Voice parsing failed") }
            )
        }
    }

    fun clearVoiceState() {
        _voiceUiState.value = UiState.Success(null)
    }

    val currentLanguage: StateFlow<AppLanguage> =
        combine(userProfileState, businessState) { profState, bizState ->
            val profLang = (profState as? UiState.Success)?.data?.preferredLanguage
            val bizLang = (bizState as? UiState.Success)?.data?.defaultLanguage
            AppLanguage.fromCode(profLang ?: bizLang)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppLanguage.EN)

    // --- ONBOARDING ACTIONS ---

    private val _authGateFailure = MutableStateFlow<String?>(null)
    val authGateFailure: StateFlow<String?> = _authGateFailure.asStateFlow()

    fun clearAuthGateFailure() {
        _authGateFailure.value = null
    }

    fun setupOwnerWorkspace(signOutOnFailure: Boolean = false) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.bootstrapDefaultOwnerWorkspace()
            _isBusy.value = false
            res.fold(
                onSuccess = { _actionStatus.value = "Mahi Water Filter Admin Workspace ready" },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "Unauthorized: Failed to initialize Admin workspace"
                    _actionStatus.value = msg
                    if (signOutOnFailure) _authGateFailure.value = msg
                }
            )
        }
    }

    fun joinAsDeliveryBoy(businessId: String, signOutOnFailure: Boolean = false) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.claimStaffInviteByEmailOrPhone(businessId)
            _isBusy.value = false
            res.fold(
                onSuccess = { _actionStatus.value = "Staff / Delivery Boy workspace linked!" },
                onFailure = { err ->
                    val msg = err.localizedMessage ?: "Unable to link Delivery Boy account"
                    _actionStatus.value = msg
                    if (signOutOnFailure) _authGateFailure.value = msg
                }
            )
        }
    }

    fun tryAutoLinkCustomer(businessId: String, failIfUnregistered: Boolean = false) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.tryLinkExistingCustomerByEmailOrPhone(businessId)
            _isBusy.value = false
            res.onSuccess { linkedId ->
                if (!linkedId.isNullOrBlank()) {
                    _actionStatus.value = "Customer Portal connected!"
                } else if (failIfUnregistered) {
                    _actionStatus.value =
                        "Your verified contact is not linked to an existing customer yet. Complete your delivery details below to register, or tap Sign Out."
                }
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Customer sign in failed"
                _actionStatus.value = msg
                if (failIfUnregistered) _authGateFailure.value = msg
            }
        }
    }

    fun registerAsCustomer(businessId: String, name: String, mobile: String, address: String, area: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.findAndJoinPublicStorefrontAsCustomer(businessId, name, mobile, address, area)
            _isBusy.value = false
            _actionStatus.value = res.fold(
                onSuccess = { "Customer Portal connected!" },
                onFailure = { it.localizedMessage ?: "Customer registration failed" }
            )
        }
    }

    fun setLanguage(lang: AppLanguage) {
        viewModelScope.launch {
            repository.updatePreferredLanguage(lang.code)
        }
    }

    // --- BUSINESS SETTINGS, ORIGINAL QR & BUSINESS LOGO UPLOAD ---

    fun uploadOriginalUpiQr(context: Context, uri: Uri, businessId: String, ownerUid: String = currentUserId) {
        viewModelScope.launch {
            _isBusy.value = true
            val saved = QrCodeStorage.savePickedQrImage(context, uri)
            if (saved.isFailure) {
                _isBusy.value = false
                _actionStatus.value = saved.exceptionOrNull()?.localizedMessage ?: "QR upload failed"
                return@launch
            }
            val qrResult = saved.getOrThrow()
            val storageRes = repository.uploadOriginalUpiQrToStorage(
                businessId = businessId,
                ownerUid = ownerUid,
                file = qrResult.localFile,
                mimeType = qrResult.mimeType
            ).getOrNull()
            val updates = mutableMapOf<String, Any>(
                "upiQrBase64" to qrResult.base64,
                "upiQrMimeType" to qrResult.mimeType
            )
            if (storageRes != null) {
                updates["upiQrStoragePath"] = storageRes.storagePath
                updates["upiQrStorageUrl"] = storageRes.downloadUrl
            }
            val cloudRes = repository.updateBusinessSettings(businessId, updates)
            _isBusy.value = false
            _actionStatus.value = cloudRes.fold(
                onSuccess = {
                    if (storageRes != null) "Original UPI QR Code uploaded to Firebase Storage & synced!"
                    else "Original UPI QR Code saved & synced!"
                },
                onFailure = { it.localizedMessage ?: "Failed to sync QR to cloud" }
            )
        }
    }

    fun uploadBusinessLogo(context: Context, uri: Uri, businessId: String, ownerUid: String = currentUserId) {
        viewModelScope.launch {
            _isBusy.value = true
            val saved = QrCodeStorage.savePickedLogoImage(context, uri)
            if (saved.isFailure) {
                _isBusy.value = false
                _actionStatus.value = saved.exceptionOrNull()?.localizedMessage ?: "Business Logo upload failed"
                return@launch
            }
            val logoResult = saved.getOrThrow()
            val storageRes = repository.uploadBusinessLogoToStorage(
                businessId = businessId,
                ownerUid = ownerUid,
                file = logoResult.localFile,
                mimeType = logoResult.mimeType
            ).getOrNull()
            val updates = mutableMapOf<String, Any>(
                "businessLogoBase64" to logoResult.base64,
                "businessLogoMimeType" to logoResult.mimeType
            )
            if (storageRes != null) {
                updates["businessLogoStoragePath"] = storageRes.storagePath
                updates["businessLogoUrl"] = storageRes.downloadUrl
            }
            val cloudRes = repository.updateBusinessSettings(businessId, updates)
            _isBusy.value = false
            _actionStatus.value = cloudRes.fold(
                onSuccess = {
                    if (storageRes != null) "Business Logo uploaded to Firebase Storage & synced!"
                    else "Business Logo saved!"
                },
                onFailure = { it.localizedMessage ?: "Failed to sync Business Logo" }
            )
        }
    }

    fun saveBusinessSettings(businessId: String, updates: Map<String, Any>) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateBusinessSettings(businessId, updates)
            _isBusy.value = false
            _actionStatus.value = res.fold(
                onSuccess = { "Business settings saved" },
                onFailure = { it.localizedMessage ?: "Failed to save settings" }
            )
        }
    }

    fun adjustInventory(
        businessId: String,
        totalOwned: Long,
        fullAvail: Long,
        emptyAvail: Long,
        damaged: Long,
        lost: Long
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.adjustJarInventory(businessId, totalOwned, fullAvail, emptyAvail, damaged, lost)
            _isBusy.value = false
            _actionStatus.value = res.fold(
                onSuccess = { "Jar inventory updated" },
                onFailure = { it.localizedMessage ?: "Inventory update failed" }
            )
        }
    }

    // --- BRANCHES & STAFF ---

    fun saveBranch(businessId: String, ownerUid: String, branch: Branch) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveBranch(businessId, ownerUid, branch)
            _isBusy.value = false
            _actionStatus.value = res.fold(
                onSuccess = { "Branch saved" },
                onFailure = { it.localizedMessage ?: "Branch save failed" }
            )
        }
    }

    fun saveStaff(businessId: String, ownerUid: String, staff: StaffMember) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveStaff(businessId, ownerUid, staff)
            _isBusy.value = false
            _actionStatus.value = res.fold(
                onSuccess = { if (staff.active) "Staff account saved" else "Staff account disabled & access revoked" },
                onFailure = { it.localizedMessage ?: "Failed to save staff" }
            )
        }
    }

    fun deleteStaff(businessId: String, staff: StaffMember) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.deleteStaff(businessId, staff)
            _isBusy.value = false
            _actionStatus.value = res.fold(
                onSuccess = { "Staff account deleted & access revoked" },
                onFailure = { it.localizedMessage ?: "Failed to delete staff" }
            )
        }
    }

    // --- CUSTOMERS ---

    fun saveCustomer(businessId: String, ownerUid: String, customer: Customer) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveCustomer(businessId, ownerUid, customer)
            _isBusy.value = false
            _actionStatus.value = res.fold(
                onSuccess = { "Customer saved" },
                onFailure = { it.localizedMessage ?: "Customer save failed" }
            )
        }
    }

    fun deleteCustomer(businessId: String, customerId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.deleteCustomer(businessId, customerId)
            _isBusy.value = false
            _actionStatus.value = res.fold(
                onSuccess = { "Customer deleted" },
                onFailure = { it.localizedMessage ?: "Delete failed" }
            )
        }
    }

    // --- DELIVERIES & AUTO WHATSAPP ---

    fun recordDelivery(
        context: Context,
        businessId: String,
        business: Business,
        customer: Customer,
        dateKey: String,
        fullJars: Long,
        emptyReturned: Long,
        cashCollected: Double,
        onlineCollected: Double,
        deliveryStatus: DeliveryStatus,
        deliveryBoyId: String,
        deliveryBoyName: String,
        sendWhatsappNow: Boolean,
        notes: String = "",
        deliveryType: DeliveryType = DeliveryType.HOME_DELIVERY,
        deliveryTimeSlot: String = DeliveryTimeSlot.MORNING.label,
        existingDelivery: Delivery? = null
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val prevBalance = customer.currentBalance
            val res = repository.recordDelivery(
                businessId = businessId,
                business = business,
                customer = customer,
                dateKey = dateKey,
                fullJarsDelivered = fullJars,
                emptyJarsReturned = emptyReturned,
                cashCollected = cashCollected,
                onlineCollected = onlineCollected,
                deliveryStatus = deliveryStatus,
                deliveryBoyId = deliveryBoyId,
                deliveryBoyName = deliveryBoyName,
                whatsappSent = sendWhatsappNow,
                notes = notes,
                deliveryType = deliveryType,
                deliveryTimeSlot = deliveryTimeSlot,
                existingDelivery = existingDelivery
            )
            _isBusy.value = false
            res.fold(
                onSuccess = { delivery ->
                    LocalNotificationHelper.showNotification(
                        context,
                        "Delivery Logged: ${customer.name}",
                        "$fullJars full jars delivered • $emptyReturned empty returned"
                    )
                    if (sendWhatsappNow) {
                        val updatedCust = customer.copy(
                            currentBalance = prevBalance + delivery.totalAmount - cashCollected - onlineCollected,
                            pendingEmptyJars = delivery.pendingEmptyJarsAfter
                        )
                        val msg = WhatsAppEngine.buildDailyDeliveryMessage(business, updatedCust, delivery, prevBalance)
                        dispatchSingleWhatsApp(
                            context = context,
                            businessId = businessId,
                            business = business,
                            customer = updatedCust,
                            messageType = WhatsAppMessageType.DAILY_DELIVERY,
                            messageBody = msg,
                            attachQr = true,
                            dateKey = dateKey
                        )
                    } else {
                        _actionStatus.value = "Delivery saved & account updated"
                    }
                },
                onFailure = { e ->
                    _actionStatus.value = e.localizedMessage ?: "Delivery save failed"
                }
            )
        }
    }

    fun recordBulkDeliveries(
        context: Context,
        businessId: String,
        business: Business,
        dateKey: String,
        items: List<MahiRepository.BulkDeliveryItemInput>,
        deliveryBoyId: String,
        deliveryBoyName: String,
        includeDeliveryFee: Boolean = false,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.recordBulkDeliveries(
                businessId = businessId,
                business = business,
                dateKey = dateKey,
                items = items,
                deliveryBoyId = deliveryBoyId,
                deliveryBoyName = deliveryBoyName,
                includeDeliveryFee = includeDeliveryFee
            )
            _isBusy.value = false
            res.fold(
                onSuccess = { bulkRes ->
                    val count = bulkRes.savedDeliveries.size
                    val rupeesStr = WhatsAppEngine.formatCurrency(bulkRes.totalRupeesCollected)
                    LocalNotificationHelper.showNotification(
                        context,
                        "Bulk Delivery Saved ($count Customers)",
                        "${bulkRes.totalFullJars} jars delivered • ${bulkRes.totalEmptyReturned} empty returned • ₹$rupeesStr collected"
                    )
                    _actionStatus.value = "Saved $count deliveries • ${bulkRes.totalFullJars} jars • ₹$rupeesStr received"
                    onComplete()
                },
                onFailure = { e ->
                    _actionStatus.value = e.localizedMessage ?: "Bulk delivery save failed"
                }
            )
        }
    }

    fun dispatchSingleWhatsApp(
        context: Context,
        businessId: String,
        business: Business,
        customer: Customer,
        messageType: WhatsAppMessageType,
        messageBody: String,
        attachQr: Boolean,
        dateKey: String
    ) {
        viewModelScope.launch {
            if (business.whatsappApiEnabled && business.whatsappPhoneNumberId.isNotBlank()) {
                _isBusy.value = true
                val apiRes = repository.sendWhatsAppViaCloudFunction(
                    region = business.cloudFunctionsRegion,
                    businessId = businessId,
                    customer = customer,
                    messageType = messageType,
                    messageBody = messageBody,
                    attachQr = attachQr,
                    dateKey = dateKey,
                    phoneNumberId = business.whatsappPhoneNumberId
                )
                if (apiRes.isFailure) {
                    repository.logWhatsAppMessage(
                        businessId = businessId,
                        ownerUid = business.ownerUid,
                        branchId = customer.branchId,
                        customer = customer,
                        messageType = messageType,
                        messageBody = messageBody,
                        qrAttached = attachQr,
                        status = WhatsAppLogStatus.FAILED,
                        dateKey = dateKey,
                        errorMessage = apiRes.exceptionOrNull()?.message.orEmpty()
                    )
                }
                _isBusy.value = false
                _actionStatus.value = apiRes.fold(
                    onSuccess = { "WhatsApp sent via Firebase Cloud Function to ${customer.name}" },
                    onFailure = { "Cloud Function API failed (${it.message}); added to Failed Queue" }
                )
            } else {
                val shareRes = WhatsAppEngine.launchDeviceWhatsAppWithQr(
                    context = context,
                    phone = customer.whatsappNumber.ifBlank { customer.mobile },
                    message = messageBody,
                    qrCloudBase64 = business.upiQrBase64,
                    attachQr = attachQr
                )
                repository.logWhatsAppMessage(
                    businessId = businessId,
                    ownerUid = business.ownerUid,
                    branchId = customer.branchId,
                    customer = customer,
                    messageType = messageType,
                    messageBody = messageBody,
                    qrAttached = attachQr,
                    status = if (shareRes.isSuccess) WhatsAppLogStatus.SENT else WhatsAppLogStatus.FAILED,
                    dateKey = dateKey,
                    errorMessage = shareRes.exceptionOrNull()?.message.orEmpty()
                )
                _actionStatus.value = shareRes.fold(
                    onSuccess = { "Opened WhatsApp for ${customer.name} with Original UPI QR" },
                    onFailure = { it.localizedMessage ?: "Unable to launch WhatsApp" }
                )
            }
        }
    }

    fun sendBatchWhatsApp(
        context: Context,
        businessId: String,
        business: Business,
        customers: List<Customer>,
        deliveries: List<Delivery>,
        payments: List<Payment>,
        messageType: WhatsAppMessageType,
        attachQr: Boolean,
        dateKey: String,
        customNote: String,
        existingLogs: List<WhatsAppLog>,
        skipDuplicates: Boolean
    ) {
        viewModelScope.launch {
            if (!business.whatsappApiEnabled || business.whatsappPhoneNumberId.isBlank()) {
                _actionStatus.value = "Batch auto-send uses Firebase Cloud Functions. Enable Batch API & enter Meta Phone Number ID in Settings, or send individually via WhatsApp button."
                return@launch
            }
            _isBusy.value = true
            var sentCount = 0
            var failedCount = 0
            var skippedCount = 0
            val sentKeys = existingLogs.filter { it.status == WhatsAppLogStatus.SENT.name }.map { it.dedupeKey }.toSet()

            for (cust in customers) {
                val dedupeKey = "${cust.id}_${dateKey}_${messageType.name}"
                if (skipDuplicates && dedupeKey in sentKeys) {
                    skippedCount++
                    continue
                }
                val latestDeliv = deliveries.firstOrNull { it.customerId == cust.id && it.dateKey == dateKey }
                val latestPay = payments.firstOrNull { it.customerId == cust.id && it.status == PaymentVerificationStatus.CONFIRMED.name }
                val msg = WhatsAppEngine.buildAutomatedMessage(
                    type = messageType,
                    business = business,
                    customer = cust,
                    dateKey = dateKey,
                    latestDelivery = latestDeliv,
                    latestPayment = latestPay,
                    customNote = customNote
                )
                val res = repository.sendWhatsAppViaCloudFunction(
                    region = business.cloudFunctionsRegion,
                    businessId = businessId,
                    customer = cust,
                    messageType = messageType,
                    messageBody = msg,
                    attachQr = attachQr,
                    dateKey = dateKey,
                    phoneNumberId = business.whatsappPhoneNumberId
                )
                if (res.isSuccess) {
                    sentCount++
                } else {
                    failedCount++
                    repository.logWhatsAppMessage(
                        businessId = businessId,
                        ownerUid = business.ownerUid,
                        branchId = cust.branchId,
                        customer = cust,
                        messageType = messageType,
                        messageBody = msg,
                        qrAttached = attachQr,
                        status = WhatsAppLogStatus.FAILED,
                        dateKey = dateKey,
                        errorMessage = res.exceptionOrNull()?.message.orEmpty()
                    )
                }
            }
            _isBusy.value = false
            _actionStatus.value = "Batch complete: $sentCount sent, $failedCount failed, $skippedCount skipped (duplicates)"
        }
    }

    fun retryFailedWhatsApp(
        context: Context,
        businessId: String,
        business: Business,
        failedLog: WhatsAppLog,
        customers: List<Customer>
    ) {
        val customer = customers.firstOrNull { it.id == failedLog.customerId } ?: Customer(
            id = failedLog.customerId,
            branchId = failedLog.branchId,
            name = failedLog.customerName,
            mobile = failedLog.phone,
            whatsappNumber = failedLog.phone
        )
        val type = WhatsAppMessageType.entries.firstOrNull { it.name == failedLog.messageType }
            ?: WhatsAppMessageType.DAILY_DELIVERY
        dispatchSingleWhatsApp(
            context = context,
            businessId = businessId,
            business = business,
            customer = customer,
            messageType = type,
            messageBody = failedLog.messageBody,
            attachQr = failedLog.qrAttached,
            dateKey = failedLog.dateKey
        )
    }

    // --- PAYMENTS & BILLS ---

    fun recordPayment(
        context: Context,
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
        notes: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.recordPayment(
                businessId, ownerUid, customer, amount, method, paymentType,
                status, referenceId, dateKey, recordedByName, notes
            )
            _isBusy.value = false
            _actionStatus.value = res.fold(
                onSuccess = {
                    val msg = if (status == PaymentVerificationStatus.PENDING_VERIFICATION) {
                        "Payment claim submitted for Admin verification"
                    } else {
                        LocalNotificationHelper.showNotification(
                            context,
                            "Payment Received",
                            "₹${WhatsAppEngine.formatCurrency(amount)} from ${customer.name}"
                        )
                        "Payment confirmed & balance updated"
                    }
                    msg
                },
                onFailure = { it.localizedMessage ?: "Failed to record payment" }
            )
        }
    }

    fun verifyPayment(businessId: String, payment: Payment, customer: Customer?, approve: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.verifyCustomerPayment(businessId, payment, customer, approve)
            _isBusy.value = false
            _actionStatus.value = res.fold(
                onSuccess = { if (approve) "Payment verified & customer balance updated" else "Payment claim rejected" },
                onFailure = { it.localizedMessage ?: "Verification failed" }
            )
        }
    }

    fun generateBill(
        context: Context,
        business: Business,
        customer: Customer,
        cycle: BillingCycle,
        startDate: String,
        endDate: String,
        deliveries: List<Delivery>,
        payments: List<Payment>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.generateBillForCustomer(
                business.id, business.ownerUid, customer, cycle, startDate, endDate, deliveries, payments
            )
            if (res.isSuccess) {
                val bill = res.getOrThrow()
                val pdfFile = PdfAndExcelExporter.generateBillPdf(context, business, customer, bill)
                val uploadRes = repository.uploadAndAttachBillPdf(
                    businessId = business.id,
                    ownerUid = business.ownerUid,
                    customerId = customer.id,
                    customerUid = customer.customerUid,
                    billId = bill.id,
                    billNumber = bill.billNumber,
                    pdfFile = pdfFile
                )
                _isBusy.value = false
                _actionStatus.value = if (uploadRes.isSuccess) {
                    "Bill ${bill.billNumber} generated & PDF synced to Firebase Storage"
                } else {
                    "Bill ${bill.billNumber} generated"
                }
            } else {
                _isBusy.value = false
                _actionStatus.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to generate bill"
            }
        }
    }

    // --- EXPENSES ---

    fun addExpense(
        businessId: String,
        ownerUid: String,
        branchId: String,
        dateKey: String,
        category: ExpenseCategory,
        title: String,
        amount: Double,
        paymentMethod: String,
        notes: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.addExpense(businessId, ownerUid, branchId, dateKey, category, title, amount, paymentMethod, notes)
            _isBusy.value = false
            _actionStatus.value = res.fold(
                onSuccess = { "Expense recorded" },
                onFailure = { it.localizedMessage ?: "Failed to save expense" }
            )
        }
    }

    fun deleteExpense(businessId: String, expenseId: String) {
        viewModelScope.launch {
            repository.deleteExpense(businessId, expenseId)
        }
    }

    // --- CUSTOMER REQUESTS & NOTIFICATIONS ---

    fun submitCustomerRequest(
        businessId: String,
        ownerUid: String,
        customer: Customer,
        type: CustomerRequestType,
        requestedJars: Long,
        message: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.submitCustomerRequest(businessId, ownerUid, customer, type, requestedJars, message)
            _isBusy.value = false
            _actionStatus.value = res.fold(
                onSuccess = { "Request submitted to Mahi Water Filter" },
                onFailure = { it.localizedMessage ?: "Failed to submit request" }
            )
        }
    }

    fun updateCustomerRequest(businessId: String, requestId: String, status: RequestStatus, reply: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateCustomerRequestStatus(businessId, requestId, status, reply)
            _isBusy.value = false
            _actionStatus.value = res.fold(
                onSuccess = { "Request updated" },
                onFailure = { it.localizedMessage ?: "Failed to update request" }
            )
        }
    }

    fun sendAnnouncement(
        businessId: String,
        ownerUid: String,
        branchId: String,
        title: String,
        body: String,
        type: String,
        customer: Customer? = null
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.sendNotification(businessId, ownerUid, branchId, title, body, type, customer)
            _isBusy.value = false
            _actionStatus.value = res.fold(
                onSuccess = { "Notification published" },
                onFailure = { it.localizedMessage ?: "Failed to send notification" }
            )
        }
    }

    fun buildBackupJson(
        business: Business,
        customers: List<Customer>,
        deliveries: List<Delivery>,
        payments: List<Payment>,
        expenses: List<Expense>
    ): String = repository.buildBackupJson(business, customers, deliveries, payments, expenses)

    // --- BOOKINGS ---

    fun syncLocalBookingsToCloud(context: Context, businessId: String, ownerUid: String) {
        viewModelScope.launch {
            val local = LocalBookingStore.getLocalBookings(context).filter { !it.syncedToCloud }
            if (local.isEmpty()) return@launch
            local.forEach { bk ->
                repository.saveCloudBooking(businessId, ownerUid, bk)
            }
            LocalBookingStore.markAllSynced(context)
        }
    }

    fun submitBookingAuthenticated(
        context: Context,
        businessId: String,
        ownerUid: String,
        booking: BookingRequest
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveCloudBooking(businessId, ownerUid, booking)
            _isBusy.value = false
            _actionStatus.value = res.fold(
                onSuccess = {
                    LocalNotificationHelper.showNotification(
                        context,
                        "Booking Submitted: ${booking.bookingNumber}",
                        "${booking.customerName} • ${booking.requiredJars} jars"
                    )
                    "Booking ${booking.bookingNumber} saved!"
                },
                onFailure = { it.localizedMessage ?: "Failed to save booking" }
            )
        }
    }

    fun updateBookingStatus(businessId: String, bookingId: String, status: BookingStatus) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateBookingStatus(businessId, bookingId, status)
            _isBusy.value = false
            _actionStatus.value = res.fold(
                onSuccess = { "Booking marked ${status.name}" },
                onFailure = { it.localizedMessage ?: "Failed to update booking" }
            )
        }
    }

    fun convertBookingToCustomer(
        businessId: String,
        ownerUid: String,
        booking: BookingRequest,
        existingCustomers: List<Customer>,
        defaultPrice: Double
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.convertBookingToCustomer(businessId, ownerUid, booking, existingCustomers, defaultPrice)
            _isBusy.value = false
            _actionStatus.value = res.fold(
                onSuccess = { "Booking converted to Customer!" },
                onFailure = { it.localizedMessage ?: "Conversion blocked" }
            )
        }
    }

    // --- ANDROID APK MANAGEMENT & DOWNLOADS ---

    fun saveApkRelease(
        businessId: String,
        ownerUid: String,
        release: ApkRelease,
        previousReleases: List<ApkRelease>
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveApkRelease(businessId, ownerUid, release, previousReleases)
            _isBusy.value = false
            _actionStatus.value = res.fold(
                onSuccess = { "APK Release v${release.versionName} saved!" },
                onFailure = { it.localizedMessage ?: "Failed to save APK release" }
            )
        }
    }

    fun toggleApkPublished(businessId: String, release: ApkRelease, publish: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.toggleApkPublished(businessId, release, publish)
            _isBusy.value = false
            _actionStatus.value = res.fold(
                onSuccess = { if (publish) "APK v${release.versionName} published" else "APK unpublished" },
                onFailure = { it.localizedMessage ?: "Failed to update publish status" }
            )
        }
    }

    fun downloadOrExportApk(
        context: Context,
        business: Business,
        release: ApkRelease?,
        role: String,
        source: String
    ) {
        viewModelScope.launch {
            val url = release?.downloadUrl ?: business.latestApkUrl
            val verName = release?.versionName ?: business.latestApkVersion.ifBlank { com.example.BuildConfig.VERSION_NAME }
            val verCode = release?.versionCode ?: business.latestApkCode.coerceAtLeast(1L)
            val localFile = release?.localFileName ?: business.latestApkFileName
            val res = com.example.services.ApkManagerHelper.downloadOrExportApk(context, url, verName, localFile)
            _actionStatus.value = res.fold(
                onSuccess = { msg ->
                    if (business.id.isNotBlank() && business.ownerUid.isNotBlank()) {
                        repository.logApkDownload(
                            businessId = business.id,
                            ownerUid = business.ownerUid,
                            releaseId = release?.id.orEmpty(),
                            versionName = verName,
                            versionCode = verCode,
                            role = role,
                            source = source
                        )
                    }
                    msg
                },
                onFailure = { it.localizedMessage ?: "APK download failed" }
            )
        }
    }
}
